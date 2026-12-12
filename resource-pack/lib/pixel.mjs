// Biblioteca comum dos geradores de textura (gerar-skins.mjs, gerar-armaduras.mjs): PNG RGBA sem dependências,
// rampas de cor e ruído determinístico.
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';

// ---------- PNG ----------
const crcTable = new Uint32Array(256).map((_, n) => { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; return c >>> 0; });
const crc = (buf) => { let c = 0xffffffff; for (const b of buf) c = crcTable[(c ^ b) & 255] ^ (c >>> 8); return (c ^ 0xffffffff) >>> 0; };
function chunk(type, body) {
  const len = Buffer.alloc(4); len.writeUInt32BE(body.length);
  const t = Buffer.from(type, 'ascii');
  const c = Buffer.alloc(4); c.writeUInt32BE(crc(Buffer.concat([t, body])));
  return Buffer.concat([len, t, body, c]);
}

/** Codifica { w, h, px } (RGBA, 8 bits) em PNG. */
export function encode({ w, h, px }) {
  const header = Buffer.alloc(13);
  header.writeUInt32BE(w, 0); header.writeUInt32BE(h, 4); header[8] = 8; header[9] = 6;
  const raw = Buffer.alloc((w * 4 + 1) * h);
  for (let y = 0; y < h; y++) { raw[y * (w * 4 + 1)] = 0; px.copy(raw, y * (w * 4 + 1) + 1, y * w * 4, (y + 1) * w * 4); }
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', header), chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]);
}

/** Lê PNG não entrelaçado (paleta, RGB ou RGBA de 8 bits, paleta de 1 a 8 bits) e devolve { w, h, px } em RGBA. */
export function decode(file) {
  const buf = fs.readFileSync(file);
  let pos = 8, w = 0, h = 0, depth = 0, type = 0, palette = null, trns = null;
  const idat = [];
  while (pos < buf.length) {
    const len = buf.readUInt32BE(pos); const t = buf.toString('ascii', pos + 4, pos + 8); const body = buf.subarray(pos + 8, pos + 8 + len);
    if (t === 'IHDR') { w = body.readUInt32BE(0); h = body.readUInt32BE(4); depth = body[8]; type = body[9]; if (body[12]) throw new Error('PNG entrelaçado: ' + file); }
    else if (t === 'PLTE') palette = body;
    else if (t === 'tRNS') trns = body;
    else if (t === 'IDAT') idat.push(body);
    pos += 12 + len;
  }
  const channels = { 0: 1, 2: 3, 3: 1, 4: 2, 6: 4 }[type];
  const bpp = Math.max(1, (channels * depth) >> 3);
  const stride = Math.ceil((w * channels * depth) / 8);
  const data = zlib.inflateSync(Buffer.concat(idat));
  const lines = []; let prev = Buffer.alloc(stride);
  for (let y = 0; y < h; y++) {
    const f = data[y * (stride + 1)]; const line = Buffer.from(data.subarray(y * (stride + 1) + 1, (y + 1) * (stride + 1)));
    for (let i = 0; i < stride; i++) {
      const a = i >= bpp ? line[i - bpp] : 0, b = prev[i], c = i >= bpp ? prev[i - bpp] : 0;
      if (f === 1) line[i] = (line[i] + a) & 255;
      else if (f === 2) line[i] = (line[i] + b) & 255;
      else if (f === 3) line[i] = (line[i] + ((a + b) >> 1)) & 255;
      else if (f === 4) { const p = a + b - c, pa = Math.abs(p - a), pb = Math.abs(p - b), pc = Math.abs(p - c); line[i] = (line[i] + (pa <= pb && pa <= pc ? a : pb <= pc ? b : c)) & 255; }
    }
    lines.push(line); prev = line;
  }
  const px = Buffer.alloc(w * h * 4);
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    const o = (y * w + x) * 4; const line = lines[y];
    if (type === 3) {
      const idx = depth === 8 ? line[x] : (line[(x * depth) >> 3] >> (8 - depth - ((x * depth) & 7))) & ((1 << depth) - 1);
      px[o] = palette[idx * 3]; px[o + 1] = palette[idx * 3 + 1]; px[o + 2] = palette[idx * 3 + 2]; px[o + 3] = trns && idx < trns.length ? trns[idx] : 255;
    } else if (type === 6 && depth === 8) line.copy(px, o, x * 4, x * 4 + 4);
    else if (type === 2 && depth === 8) { px[o] = line[x * 3]; px[o + 1] = line[x * 3 + 1]; px[o + 2] = line[x * 3 + 2]; px[o + 3] = 255; }
    else throw new Error(`Formato de PNG não suportado (${type}/${depth}): ${file}`);
  }
  return { w, h, px };
}

/** Grava o arquivo criando as pastas. */
export function write(file, data) { fs.mkdirSync(path.dirname(file), { recursive: true }); fs.writeFileSync(file, data); }

/** Amplia { w, h, px } por um fator inteiro sobre um fundo opaco (prévias). */
export function enlarge({ w, h, px }, scale, background = '#292828') {
  const W = w * scale, H = h * scale, out = Buffer.alloc(W * H * 4), bg = hex(background);
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
    const o = (y * W + x) * 4, i = (Math.floor(y / scale) * w + Math.floor(x / scale)) * 4;
    if (px[i + 3] === 0) { out[o] = bg[0]; out[o + 1] = bg[1]; out[o + 2] = bg[2]; } else px.copy(out, o, i, i + 3);
    out[o + 3] = 255;
  }
  return { w: W, h: H, px: out };
}

// ---------- cor e ruído ----------
export const hex = (s) => [1, 3, 5].map((i) => parseInt(s.slice(i, i + 2), 16));
export const lerp = (a, b, t) => a.map((v, i) => Math.round(v + (b[i] - v) * t));
/** Cor da rampa (lista de '#rrggbb', do escuro ao claro) na posição t de 0 a 1. */
export function ramp(stops, t) {
  t = Math.min(1, Math.max(0, t));
  const n = stops.length - 1, i = Math.min(n - 1, Math.floor(t * n));
  return lerp(hex(stops[i]), hex(stops[i + 1]), t * n - i);
}
export const lum = (r, g, b) => (0.299 * r + 0.587 * g + 0.114 * b) / 255;
export function hash(x, y, k = 0) {
  let h = (Math.imul(x, 374761393) + Math.imul(y, 668265263) + Math.imul(k, 1442695041)) | 0;
  h = Math.imul(h ^ (h >>> 13), 1274126177);
  return ((h ^ (h >>> 16)) >>> 0) / 4294967296;
}
const smooth = (t) => t * t * (3 - 2 * t);
/** Ruído de valor suave, de 0 a 1. */
export function noise(x, y, k = 0) {
  const x0 = Math.floor(x), y0 = Math.floor(y), fx = smooth(x - x0), fy = smooth(y - y0);
  const a = hash(x0, y0, k), b = hash(x0 + 1, y0, k), c = hash(x0, y0 + 1, k), d = hash(x0 + 1, y0 + 1, k);
  return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy;
}
/** Linhas finas de rachadura: perto de 1 onde o ruído cruza o meio. */
export function cracks(x, y, k, width = 0.06) { return Math.max(0, 1 - Math.abs(noise(x, y, k) - 0.5) / width); }
/** Distância do ponto (x, y) ao segmento (ax, ay)-(bx, by). */
export function segDist(x, y, ax, ay, bx, by) {
  const dx = bx - ax, dy = by - ay, l = dx * dx + dy * dy;
  const t = l === 0 ? 0 : Math.max(0, Math.min(1, ((x - ax) * dx + (y - ay) * dy) / l));
  return Math.hypot(x - ax - t * dx, y - ay - t * dy);
}
