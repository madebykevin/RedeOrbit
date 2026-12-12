// Gera as telas desenhadas da loja de Éteres: uma por banner e por dia da loja rotativa (eterloja_b<banner>_d<dia>).
// O DialogEngine desenha a tela como imagem fixa (só o texto com %placeholder% muda ao vivo), então cada combinação de
// banner e dia tem a sua tela, com as imagens dos itens daquele dia. O plugin abre a tela de hoje.
//
// Base visual: resources/drawn/eterloja.template.yml (o draw que o dono ajustou no Studio, com marcadores
// #@BANNER@, #@CARDS@ e #@IMAGES@). Ajuste o visual no modelo e rode de novo.
// Rotação: combo.rotacao e diario.rotacao do config.yml. Imagens: texturas das auras e das skins do resource pack.
//
// Uso: node orbit-cosmetics/tools/gerar-loja.mjs   (saída em resources/drawn/eterloja_b*_d*/dialog.yml)
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { fileURLToPath } from 'node:url';

const root = path.join(path.dirname(fileURLToPath(import.meta.url)), '..');
const textures = path.join(root, '../resource-pack/RedeOrbit-Tags/assets/orbit/textures/item');

// ---------- catálogo e config ----------
const catalog = {};
for (const m of fs.readFileSync(path.join(root, 'src/net/redeorbit/cosmetics/Catalog.java'), 'utf8')
  .matchAll(/new Item\("([^"]+)", Cat\.(\w+), "([^"]+)", "([^"]+)", (\d+), (?:true|false), (?:null|"\w+")\)/g)) {
  catalog[m[1]] = { id: m[1], cat: m[2], name: m[3], desc: m[4], price: +m[5] };
}
const config = fs.readFileSync(path.join(root, 'config.yml'), 'utf8').replace(/\r\n/g, '\n');
function rotation(section) {
  const block = config.split('\n' + section + ':\n')[1];
  if (!block) throw new Error('Seção ausente no config.yml: ' + section);
  const body = block.split(/\n(?=\S)/)[0];
  const rot = body.split('\n  rotacao:\n')[1];
  if (!rot) throw new Error(section + '.rotacao ausente no config.yml');
  return rot.split('\n').filter((l) => /^ {4}- \[/.test(l)).map((l) => l.replace(/^ {4}- \[|\]\s*$/g, '').split(',').map((s) => s.trim()).filter(Boolean));
}
const banners = rotation('combo');
const days = rotation('diario');
for (const id of [...banners.flat(), ...days.flat()]) if (!catalog[id]) throw new Error('Item da rotação não existe no catálogo: ' + id);

// ---------- PNG ----------
const crcTable = new Uint32Array(256).map((_, n) => { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; return c >>> 0; });
const crc = (buf) => { let c = 0xffffffff; for (const b of buf) c = crcTable[(c ^ b) & 255] ^ (c >>> 8); return (c ^ 0xffffffff) >>> 0; };
function chunk(type, body) {
  const len = Buffer.alloc(4); len.writeUInt32BE(body.length);
  const t = Buffer.from(type, 'ascii');
  const c = Buffer.alloc(4); c.writeUInt32BE(crc(Buffer.concat([t, body])));
  return Buffer.concat([len, t, body, c]);
}
function encode(w, h, px) {
  const header = Buffer.alloc(13);
  header.writeUInt32BE(w, 0); header.writeUInt32BE(h, 4); header[8] = 8; header[9] = 6;
  const raw = Buffer.alloc((w * 4 + 1) * h);
  for (let y = 0; y < h; y++) { raw[y * (w * 4 + 1)] = 0; px.copy(raw, y * (w * 4 + 1) + 1, y * w * 4, (y + 1) * w * 4); }
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', header), chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]);
}
/** Lê PNG RGBA 8 bits sem entrelaçamento (o formato que os geradores da Orbit gravam). */
function decode(file) {
  const buf = fs.readFileSync(file);
  let pos = 8, w = 0, h = 0; const idat = [];
  while (pos < buf.length) {
    const len = buf.readUInt32BE(pos); const t = buf.toString('ascii', pos + 4, pos + 8); const body = buf.subarray(pos + 8, pos + 8 + len);
    if (t === 'IHDR') { w = body.readUInt32BE(0); h = body.readUInt32BE(4); if (body[8] !== 8 || body[9] !== 6 || body[12]) throw new Error('PNG fora do formato RGBA 8 bits: ' + file); }
    else if (t === 'IDAT') idat.push(body);
    pos += 12 + len;
  }
  const stride = w * 4, data = zlib.inflateSync(Buffer.concat(idat)), px = Buffer.alloc(w * h * 4);
  let prev = Buffer.alloc(stride);
  for (let y = 0; y < h; y++) {
    const f = data[y * (stride + 1)], line = Buffer.from(data.subarray(y * (stride + 1) + 1, (y + 1) * (stride + 1)));
    for (let i = 0; i < stride; i++) {
      const a = i >= 4 ? line[i - 4] : 0, b = prev[i], c = i >= 4 ? prev[i - 4] : 0;
      if (f === 1) line[i] = (line[i] + a) & 255;
      else if (f === 2) line[i] = (line[i] + b) & 255;
      else if (f === 3) line[i] = (line[i] + ((a + b) >> 1)) & 255;
      else if (f === 4) { const p = a + b - c, pa = Math.abs(p - a), pb = Math.abs(p - b), pc = Math.abs(p - c); line[i] = (line[i] + (pa <= pb && pa <= pc ? a : pb <= pc ? b : c)) & 255; }
    }
    line.copy(px, y * stride); prev = line;
  }
  return { w, h, px };
}
/** Redimensiona para size x size: média (com alfa) ao reduzir, vizinho mais próximo ao ampliar (pixel art). */
function resize({ w, h, px }, size) {
  const out = Buffer.alloc(size * size * 4);
  for (let y = 0; y < size; y++) for (let x = 0; x < size; x++) {
    const o = (y * size + x) * 4;
    if (w <= size) { const i = (Math.floor(y * h / size) * w + Math.floor(x * w / size)) * 4; px.copy(out, o, i, i + 4); continue; }
    const k = w / size; let r = 0, g = 0, b = 0, a = 0, n = 0;
    for (let sy = Math.floor(y * k); sy < Math.floor((y + 1) * k); sy++) for (let sx = Math.floor(x * k); sx < Math.floor((x + 1) * k); sx++) {
      const i = (sy * w + sx) * 4, al = px[i + 3]; r += px[i] * al; g += px[i + 1] * al; b += px[i + 2] * al; a += al; n++;
    }
    if (a > 0) { out[o] = Math.round(r / a); out[o + 1] = Math.round(g / a); out[o + 2] = Math.round(b / a); out[o + 3] = Math.round(a / n); }
  }
  return encode(size, size, out);
}
const imageId = (id) => 'loja' + id.replace(/[^a-z]/g, '');
const imageCache = {};
function image(id) {
  if (imageCache[id]) return imageCache[id];
  const item = catalog[id];
  // Sprite que melhor representa a aura no card (algumas têm mais de um).
  const icon = { 'lotus-lunar': 'lotus-lunar-flor' }[id] || id;
  const file = path.join(textures, item.cat === 'SKIN' ? 'skin' : 'aura', icon + '.png');
  if (!fs.existsSync(file)) throw new Error('Textura ausente para ' + id + ': ' + file + ' (rode os geradores do resource pack)');
  // Textura animada é uma tira vertical de quadros: o card usa só o primeiro quadro (quadrado do topo).
  const img = decode(file);
  if (img.h > img.w) { img.px = img.px.subarray(0, img.w * img.w * 4); img.h = img.w; }
  return (imageCache[id] = resize(img, 64).toString('base64'));
}

// ---------- YAML ----------
const q = (s) => `'${String(s).replace(/'/g, "''")}'`;
function tier(item) {
  if (item.cat === 'SKIN') return item.id.startsWith('armadura-') ? 'Skin de armadura' : 'Skin de arma';
  if (item.cat === 'EMOTE') return 'Emote';
  return item.price <= 500 ? 'Aura básica' : item.price <= 900 ? 'Aura intermediária' : item.price <= 1800 ? 'Aura elaborada' : 'Aura de prestígio';
}
function bannerBlock(ids) {
  let s = '    - row:\n';
  ids.forEach((id, i) => {
    if (i > 0) s += '      - space: 6\n';
    s += `      - image: ${imageId(id)}\n        w: fit\n        h: fit\n`;
  });
  return s + '      w: grow\n      h: fit\n      gap: 4\n      pad: 0\n      align: center\n      cross: center\n';
}
function card(id, n) {
  const item = catalog[id];
  return `    - column:
      - image: ${imageId(id)}
        w: fit
        h: fit
      - text: ${q(item.name)}
        style: body
        align: center
        scale: 1
        w: grow
      - text: ${q(tier(item))}
        style: accent
        color: '#c27dff'
        align: center
        scale: 1
        w: grow
      - button: '%orbitloja_daily_${n}_price%'
        icon: ui:coin
        look: light
        w: grow
        tooltip: |-
          ${item.name}

          ⏵ ${item.desc}

          Clique para adquirir
        onClick:
          action: run_command
          value: '[player] eterloja diario ${n}'
      w: 96
      h: fit
      gap: 2
      pad: 4
      align: start
      cross: center
      surface: sheet
`;
}
function cardsBlock(ids) {
  let s = '';
  for (let r = 0; r < ids.length; r += 3) {
    s += '  - row:\n';
    ids.slice(r, r + 3).forEach((id, k) => { s += card(id, r + k + 1); });
    s += '    w: grow\n    h: fit\n    gap: 4\n    pad: 0\n    align: center\n    cross: center\n';
  }
  return s;
}
function imagesBlock(ids) {
  return 'studioImages:\n' + [...new Set(ids)].map((id) => `- id: ${imageId(id)}\n  name: loja-${id}\n  png: ${image(id)}\n`).join('');
}

const template = fs.readFileSync(path.join(root, 'resources/drawn/eterloja.template.yml'), 'utf8').replace(/\r\n/g, '\n');
for (const mark of ['#@BANNER@', '#@CARDS@', '#@IMAGES@']) if (!template.includes(mark + '\n')) throw new Error('Marcador ausente no modelo: ' + mark);
const outDir = path.join(root, 'resources/drawn');
for (const old of fs.readdirSync(outDir)) if (/^eterloja_b\d+_d\d+$/.test(old)) fs.rmSync(path.join(outDir, old), { recursive: true, force: true });
const made = [];
banners.forEach((banner, b) => days.forEach((day, d) => {
  const id = `eterloja_b${b}_d${d}`;
  const yml = template
    .replace('#@BANNER@\n', bannerBlock(banner))
    .replace('#@CARDS@\n', cardsBlock(day))
    .replace('#@IMAGES@\n', imagesBlock([...banner, ...day]));
  fs.mkdirSync(path.join(outDir, id), { recursive: true });
  fs.writeFileSync(path.join(outDir, id, 'dialog.yml'), yml, 'utf8');
  made.push(id);
}));
console.log(`Telas da loja geradas: ${made.length} (${banners.length} banners x ${days.length} dias). Copie resources/drawn/eterloja_b*_d* para plugins/DialogEngine/drawn/orbit/ de cada servidor e rode /de reload.`);
