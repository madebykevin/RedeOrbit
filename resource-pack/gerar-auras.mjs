// Gera os sprites das auras da loja de Éteres (128x128, com transparência) e os modelos/definições de item do resource pack.
// Uso: node resource-pack/gerar-auras.mjs   -> escreve em RedeOrbit-Tags/assets/orbit/{textures,models,items}/item/aura/...
// Cada sprite tem o seu modelo orbit:aura/<id>, usado só pelas entidades item_display do OrbitCosmetics. O modelo é um
// plano fino (sem extrusão de pixels), visível dos dois lados. Nenhuma textura de partícula do jogo é alterada.
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { fileURLToPath } from 'node:url';

const root = path.dirname(fileURLToPath(import.meta.url));
const assets = path.join(root, 'RedeOrbit-Tags/assets/orbit');
const K = 2;          // os desenhos usam coordenadas de 64 unidades; a imagem tem 128 px
const N = 64 * K;

// ---------- PNG ----------
const crcTable = new Uint32Array(256).map((_, n) => { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; return c >>> 0; });
const crc = (buf) => { let c = 0xffffffff; for (const b of buf) c = crcTable[(c ^ b) & 255] ^ (c >>> 8); return (c ^ 0xffffffff) >>> 0; };
function chunk(type, data) {
  const len = Buffer.alloc(4); len.writeUInt32BE(data.length);
  const body = Buffer.concat([Buffer.from(type), data]);
  const c = Buffer.alloc(4); c.writeUInt32BE(crc(body));
  return Buffer.concat([len, body, c]);
}
function png(pixels) {
  const header = Buffer.alloc(13); header.writeUInt32BE(N, 0); header.writeUInt32BE(N, 4); header[8] = 8; header[9] = 6;
  const raw = Buffer.alloc((N * 4 + 1) * N);
  for (let y = 0; y < N; y++) {
    raw[y * (N * 4 + 1)] = 0;
    for (let x = 0; x < N; x++) for (let k = 0; k < 4; k++) raw[y * (N * 4 + 1) + 1 + x * 4 + k] = Math.max(0, Math.min(255, Math.round(pixels[(y * N + x) * 4 + k])));
  }
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', header), chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]);
}

// ---------- desenho (acumula cor com alpha "over"; coordenadas em 64 unidades) ----------
const canvas = () => new Float32Array(N * N * 4);
function plot(img, x, y, r, g, b, a) {
  if (a <= 0.003) return;
  a = Math.min(1, a);
  const i = (y * N + x) * 4, da = img[i + 3] / 255, oa = a + da * (1 - a);
  if (oa <= 0) return;
  img[i] = (r * a + img[i] * da * (1 - a)) / oa;
  img[i + 1] = (g * a + img[i + 1] * da * (1 - a)) / oa;
  img[i + 2] = (b * a + img[i + 2] * da * (1 - a)) / oa;
  img[i + 3] = oa * 255;
}
const hex = (h) => [parseInt(h.slice(1, 3), 16), parseInt(h.slice(3, 5), 16), parseInt(h.slice(5, 7), 16)];
const mix = (a, b, k) => a.map((v, i) => v + (b[i] - v) * Math.max(0, Math.min(1, k)));
const clamp01 = (v) => Math.max(0, Math.min(1, v));
let seed = 7;
const rnd = () => { seed = (seed * 16807) % 2147483647; return seed / 2147483647; };

/** Aplica fn(x,y) a cada pixel de um retângulo (em unidades de 64) e acumula o resultado [r,g,b,a]. */
function each(img, x0, y0, x1, y1, fn) {
  const ax = Math.max(0, Math.floor(x0 * K)), bx = Math.min(N - 1, Math.ceil(x1 * K));
  const ay = Math.max(0, Math.floor(y0 * K)), by = Math.min(N - 1, Math.ceil(y1 * K));
  for (let y = ay; y <= by; y++) for (let x = ax; x <= bx; x++) {
    const c = fn((x + .5) / K, (y + .5) / K);
    if (c) plot(img, x, y, c[0], c[1], c[2], c[3]);
  }
}
/** Brilho suave: gaussiana de raio r, cor do centro para a borda. */
function glow(img, cx, cy, r, inner, outer, strength = 1) {
  each(img, cx - r * 2.2, cy - r * 2.2, cx + r * 2.2, cy + r * 2.2, (x, y) => {
    const d = Math.hypot(x - cx, y - cy) / r;
    const c = mix(inner, outer, d);
    return [c[0], c[1], c[2], Math.exp(-d * d * 2.2) * strength];
  });
}
/** Raio fino ao longo de um ângulo (centrado em cx,cy). */
function ray(img, cx, cy, ang, len, w, color, strength = 1) {
  const dx = Math.cos(ang), dy = Math.sin(ang);
  each(img, cx - len, cy - len, cx + len, cy + len, (x, y) => {
    const px = x - cx, py = y - cy;
    const along = px * dx + py * dy, across = Math.abs(-px * dy + py * dx);
    if (Math.abs(along) > len) return null;
    return [color[0], color[1], color[2], Math.exp(-(across * across) / (w * w)) * (1 - Math.abs(along) / len) ** 1.6 * strength];
  });
}
function ring(img, cx, cy, radius, width, color, strength = 1) {
  each(img, cx - radius - width * 3, cy - radius - width * 3, cx + radius + width * 3, cy + radius + width * 3, (x, y) => {
    const d = Math.abs(Math.hypot(x - cx, y - cy) - radius);
    return [color[0], color[1], color[2], Math.exp(-(d * d) / (width * width)) * strength];
  });
}
/** Elipse suave girada (pétala, pena): rx ao longo de ang, ry de lado; taper afina a ponta. */
function blob(img, cx, cy, rx, ry, ang, inner, outer, strength = 1, taper = 0) {
  const ca = Math.cos(ang), sa = Math.sin(ang), R = Math.max(rx, ry);
  each(img, cx - R, cy - R, cx + R, cy + R, (x, y) => {
    const px = x - cx, py = y - cy, u = px * ca + py * sa, v = -px * sa + py * ca;
    const k = 1 - taper * clamp01((u / rx + 1) / 2);
    const q = (u / rx) ** 2 + (v / (ry * k)) ** 2;
    if (q >= 1) return null;
    const c = mix(inner, outer, Math.sqrt(q));
    return [c[0], c[1], c[2], (1 - q) ** .6 * strength];
  });
}
/** Disco com borda suave. */
function disc(img, cx, cy, r, color, strength = 1, soft = 1.2) {
  each(img, cx - r - 3, cy - r - 3, cx + r + 3, cy + r + 3, (x, y) => {
    const d = Math.hypot(x - cx, y - cy);
    return d > r + soft ? null : [color[0], color[1], color[2], clamp01((r + soft - d) / (soft * 2)) * strength];
  });
}
const C = 32;

const sprites = {
  // fita vertical de luz: onda verde-água virando violeta, com núcleo claro e pontas que somem
  aurora() {
    const img = canvas();
    for (let y = 2; y <= 62; y += .5) {
      const t = (y - 2) / 60, x = C + Math.sin(y * .16) * 6 + Math.sin(y * .05) * 3;
      const fade = Math.min(1, Math.min(t * 5, (1 - t) * 5));
      const col = mix(hex('#6dffd0'), hex('#a46bff'), t);
      glow(img, x, y, 4.2, col, mix(col, hex('#3d2bd0'), .7), .34 * fade);
      glow(img, x, y, 1.4, hex('#f2fff9'), col, .8 * fade);
    }
    return img;
  },
  // nuvem de nebulosa: manchas rosa, roxas e azuis com poeira de estrelas
  nebulosa() {
    const img = canvas();
    const blobs = [[22, 26, 15, '#ff6ec4', '#7a3cff'], [41, 24, 14, '#5f8bff', '#9a4dff'], [29, 40, 16, '#c45cff', '#4f7dff'], [44, 41, 12, '#ff7fd0', '#6a6aff'], [19, 40, 11, '#7aa0ff', '#d060ff'], [34, 30, 12, '#ffa0e0', '#7a5cff']];
    for (const [x, y, r, a, b] of blobs) glow(img, x, y, r, hex(a), hex(b), .5);
    seed = 21;
    for (let i = 0; i < 26; i++) { const a = rnd() * Math.PI * 2, d = rnd() * 22; glow(img, C + Math.cos(a) * d, C + Math.sin(a) * d, 1.3 + rnd() * 1.4, hex('#ffffff'), hex('#cfd8ff'), .9); }
    glow(img, C, C, 7, hex('#ffffff'), hex('#ffc4f0'), .85);
    return img;
  },
  // estrela cadente: quatro pontas finas, núcleo branco e bokeh dourado
  'chuva-de-estrelas'() {
    const img = canvas();
    glow(img, C, C, 15, hex('#ffe58a'), hex('#ff9d3c'), .5);
    ray(img, C, C, Math.PI / 2, 30, 1.7, hex('#fff1a8'), 1);
    ray(img, C, C, 0, 22, 1.5, hex('#fff1a8'), .95);
    for (let k = 0; k < 4; k++) ray(img, C, C, Math.PI / 4 + k * Math.PI / 2, 11, 1.1, hex('#ffd36b'), .7);
    glow(img, C, C, 4.5, hex('#ffffff'), hex('#fff3b0'), 1);
    glow(img, 50, 14, 3.4, hex('#fff4c4'), hex('#ffc04a'), .7); glow(img, 13, 49, 2.6, hex('#fff4c4'), hex('#ffc04a'), .6);
    return img;
  },
  // anel de planeta (deitado): faixas lilás, branca e azul com borda de brilho
  'anel-orbital'() {
    const img = canvas();
    ring(img, C, C, 27, 3.2, hex('#8f6bff'), .55);
    ring(img, C, C, 25, 1.9, hex('#d9c4ff'), .9);
    ring(img, C, C, 21, 2.6, hex('#b49bff'), .7);
    ring(img, C, C, 17.5, 1.2, hex('#efe6ff'), .9);
    ring(img, C, C, 14, 2.2, hex('#6a88ff'), .5);
    ring(img, C, C, 26, 7, hex('#a98bff'), .18);
    return img;
  },
  // lua do anel: esfera lilás com luz de um lado
  'anel-orbital-lua'() {
    const img = canvas();
    glow(img, C, C, 21, hex('#c9a8ff'), hex('#5a3cff'), .5);
    disc(img, C, C, 11, hex('#7f66e8'), 1, 1.5);
    glow(img, C - 4, C - 4, 8, hex('#f4ecff'), hex('#a98bff'), .85);
    glow(img, C - 5, C - 5, 3, hex('#ffffff'), hex('#f4ecff'), 1);
    return img;
  },
  // emblema de sol (deitado): núcleo, raios longos e curtos, aro dourado
  'pulso-solar'() {
    const img = canvas();
    glow(img, C, C, 26, hex('#ffd56a'), hex('#ff7a1a'), .6);
    for (let k = 0; k < 12; k++) ray(img, C, C, k * Math.PI / 6, k % 2 ? 20 : 30, k % 2 ? 1.3 : 2, hex('#ffe9a0'), .95);
    ring(img, C, C, 15, 1.4, hex('#ffb347'), .8);
    ring(img, C, C, 22, .9, hex('#ffd36b'), .55);
    glow(img, C, C, 8, hex('#ffffff'), hex('#fff0b0'), 1);
    return img;
  },
  // anel de pulso (deitado): aro dourado fino com brilho
  'pulso-solar-anel'() {
    const img = canvas();
    ring(img, C, C, 28, 4, hex('#ff9a2e'), .35);
    ring(img, C, C, 28, 1.6, hex('#ffe9a0'), 1);
    return img;
  },
  // halo (deitado): dois aros dourados com pequenas estrelas
  'halo-celestial'() {
    const img = canvas();
    ring(img, C, C, 27, 5, hex('#ffd36b'), .28);
    ring(img, C, C, 27, 2, hex('#fff3c4'), 1);
    ring(img, C, C, 21, 1.1, hex('#ffe08a'), .8);
    for (let k = 0; k < 8; k++) { const a = k * Math.PI / 4; glow(img, C + Math.cos(a) * 27, C + Math.sin(a) * 27, 2.6, hex('#ffffff'), hex('#ffd36b'), .95); }
    return img;
  },
  // aro fino do halo (deitado)
  'halo-celestial-fino'() {
    const img = canvas();
    ring(img, C, C, 28, 3, hex('#fff0b0'), .35);
    ring(img, C, C, 28, 1, hex('#ffffff'), .95);
    return img;
  },
  // vaga-lume: brilho amarelo-esverdeado com cintilar em cruz
  'vaga-lumes'() {
    const img = canvas();
    glow(img, C, C, 16, hex('#d8ff7a'), hex('#4fd06a'), .75);
    ray(img, C, C, 0, 14, 1, hex('#f4ffc0'), .7); ray(img, C, C, Math.PI / 2, 14, 1, hex('#f4ffc0'), .7);
    glow(img, C, C, 5, hex('#ffffff'), hex('#f4ffc0'), 1);
    return img;
  },
  // flor de lótus (deitada): duas voltas de pétalas, rosa por fora e creme por dentro
  'lotus-lunar-flor'() {
    const img = canvas();
    glow(img, C, C, 28, hex('#ffd0ec'), hex('#a455ff'), .28);
    for (let k = 0; k < 8; k++) blob(img, C + Math.cos(k * Math.PI / 4) * 14, C + Math.sin(k * Math.PI / 4) * 14, 15, 6, k * Math.PI / 4, hex('#ffe6f6'), hex('#ff7fc4'), .9, .5);
    for (let k = 0; k < 8; k++) blob(img, C + Math.cos(k * Math.PI / 4 + Math.PI / 8) * 8, C + Math.sin(k * Math.PI / 4 + Math.PI / 8) * 8, 10, 4.5, k * Math.PI / 4 + Math.PI / 8, hex('#fff6fa'), hex('#ffb0dc'), .95, .5);
    glow(img, C, C, 5, hex('#fff6c8'), hex('#ffd36b'), 1);
    return img;
  },
  // lua crescente luminosa
  'lotus-lunar'() {
    const img = canvas();
    glow(img, C, C, 22, hex('#fff0c4'), hex('#9a7bff'), .4);
    each(img, 8, 8, 56, 56, (x, y) => {
      const inA = Math.hypot(x - C, y - C) < 16, inB = Math.hypot(x - C - 7, y - C - 3) < 14;
      if (!inA || inB) return null;
      const edge = clamp01((16 - Math.hypot(x - C, y - C)) / 3), c = mix(hex('#ffffff'), hex('#ffe9a0'), Math.hypot(x - C, y - C) / 16);
      return [c[0], c[1], c[2], .95 * edge];
    });
    return img;
  },
  // cometa: cabeça brilhante embaixo à direita e cauda longa com fagulhas
  cometas() {
    const img = canvas();
    const a = Math.PI * 1.25;
    for (let t = 0; t < 36; t++) glow(img, 45 + Math.cos(a) * t * .85, 45 + Math.sin(a) * t * .85, 2.4 + (36 - t) * .13, hex('#9fd8ff'), hex('#6a5dff'), .5 * (1 - t / 36));
    ray(img, 45, 45, a, 34, 1.5, hex('#e6f6ff'), .85);
    seed = 5; for (let i = 0; i < 8; i++) { const t = 6 + rnd() * 26; glow(img, 45 + Math.cos(a) * t * .85 + (rnd() - .5) * 8, 45 + Math.sin(a) * t * .85 + (rnd() - .5) * 8, 1.3, hex('#ffffff'), hex('#bfe4ff'), .8); }
    glow(img, 45, 45, 9, hex('#ffffff'), hex('#9fd8ff'), 1);
    return img;
  },
  // círculo mágico (deitado): aros, estrela de seis pontas e runas na borda
  'runas-arcanas-circulo'() {
    const img = canvas();
    glow(img, C, C, 30, hex('#b58cff'), hex('#6a3cff'), .22);
    ring(img, C, C, 29, 1.2, hex('#e0ccff'), .95);
    ring(img, C, C, 25, .8, hex('#c9a8ff'), .8);
    ring(img, C, C, 14, 1, hex('#d9c4ff'), .8);
    for (let k = 0; k < 6; k++) { const a = k * Math.PI / 3 - Math.PI / 2, b = a + Math.PI * 2 / 3;
      const x1 = C + Math.cos(a) * 23, y1 = C + Math.sin(a) * 23, x2 = C + Math.cos(b) * 23, y2 = C + Math.sin(b) * 23;
      for (let s = 0; s <= 1; s += .02) glow(img, x1 + (x2 - x1) * s, y1 + (y2 - y1) * s, 1.1, hex('#f2e8ff'), hex('#b58cff'), .5);
    }
    for (let k = 0; k < 12; k++) { const a = k * Math.PI / 6, x = C + Math.cos(a) * 27, y = C + Math.sin(a) * 27;
      ray(img, x, y, a, 2.6, .8, hex('#f2e8ff'), .95); ray(img, x, y, a + Math.PI / 2, 1.7 + (k % 3), .8, hex('#f2e8ff'), .9); }
    glow(img, C, C, 5, hex('#ffffff'), hex('#e6d6ff'), 1);
    return img;
  },
  // runa flutuante: aro, três traços e ponto central
  'runas-arcanas'() {
    const img = canvas();
    glow(img, C, C, 22, hex('#b58cff'), hex('#5a2cff'), .35);
    ring(img, C, C, 18, 1.4, hex('#e0ccff'), .95);
    for (const ang of [-Math.PI / 2, -Math.PI / 2 + Math.PI * 2 / 3, -Math.PI / 2 + Math.PI * 4 / 3]) ray(img, C + Math.cos(ang) * 6, C + Math.sin(ang) * 6, ang, 12, 1.4, hex('#f6efff'), 1);
    ray(img, C, C, 0, 9, 1.2, hex('#f6efff'), .8);
    glow(img, C, C, 4, hex('#ffffff'), hex('#e6d6ff'), 1);
    return img;
  },
  // cristal de gelo: losango com facetas e brilho
  'cristais-de-gelo'() {
    const img = canvas();
    glow(img, C, C, 20, hex('#bfe9ff'), hex('#4f9eff'), .45);
    each(img, 12, 2, 52, 62, (x, y) => {
      const dx = Math.abs(x - C) / 11, dy = Math.abs(y - C) / (y < C ? 27 : 20);
      const q = dx + dy;
      if (q >= 1) return null;
      const lit = x < C ? .85 : .55;
      const c = mix(hex('#e8f8ff'), hex('#6fb4ff'), q * .9 * (1.4 - lit));
      return [c[0], c[1], c[2], clamp01((1 - q) * 9) * .95];
    });
    ray(img, C, C, Math.PI / 2, 26, .7, hex('#ffffff'), .9);
    ray(img, C, C, 0, 9, .6, hex('#ffffff'), .6);
    glow(img, C - 3, C - 8, 3, hex('#ffffff'), hex('#dff4ff'), 1);
    return img;
  },
  // brasa: núcleo amarelo, miolo laranja, borda vermelha e fagulha
  'brasas-vivas'() {
    const img = canvas();
    glow(img, C, C, 18, hex('#ff8a2e'), hex('#c8201a'), .75);
    blob(img, C, C - 2, 8, 13, -Math.PI / 2, hex('#ffe08a'), hex('#ff6a1a'), .9, .6);
    glow(img, C, C + 3, 5, hex('#ffffff'), hex('#fff0b0'), 1);
    glow(img, 44, 14, 2, hex('#ffd36b'), hex('#ff8a1a'), .9);
    return img;
  },
  // eclipse: disco negro com coroa de fogo e raios
  eclipse() {
    const img = canvas();
    glow(img, C, C, 31, hex('#ffb347'), hex('#ff4a1a'), .55);
    for (let k = 0; k < 16; k++) ray(img, C, C, k * Math.PI / 8 + .1, k % 2 ? 24 : 31, k % 2 ? 1.2 : 1.8, hex('#ffd08a'), .7);
    ring(img, C, C, 16, 2.4, hex('#ffe9b0'), 1);
    ring(img, C, C, 16, 5, hex('#ff8a2a'), .5);
    disc(img, C, C, 15, [14, 8, 28], 1, 1);
    each(img, 14, 14, 50, 50, (x, y) => { const d = Math.hypot(x - C, y - C); return d < 15 ? [70, 30, 120, .25 * clamp01(1 - d / 15)] : null; });
    return img;
  },
  // bolha: aro turquesa, interior translúcido e dois reflexos
  'mare-cristalina'() {
    const img = canvas();
    glow(img, C, C, 18, hex('#a8f0ff'), hex('#4aa8ff'), .2);
    ring(img, C, C, 17, 1.6, hex('#c8f6ff'), .95);
    ring(img, C, C, 17, 4, hex('#6fd0ff'), .3);
    glow(img, C - 7, C - 7, 4.6, hex('#ffffff'), hex('#d8faff'), .95);
    glow(img, C + 8, C + 8, 2, hex('#ffffff'), hex('#d8faff'), .7);
    return img;
  },
  // estrela de constelação: quatro pontas finas e núcleo branco
  constelacao() {
    const img = canvas();
    glow(img, C, C, 13, hex('#cfe0ff'), hex('#6a8dff'), .6);
    for (let k = 0; k < 4; k++) ray(img, C, C, k * Math.PI / 2, 24, 1.2, hex('#e8f0ff'), 1);
    for (let k = 0; k < 4; k++) ray(img, C, C, Math.PI / 4 + k * Math.PI / 2, 9, 1, hex('#bcd0ff'), .7);
    glow(img, C, C, 4, hex('#ffffff'), hex('#e0ecff'), 1);
    return img;
  },
  // asa de penas (a da direita; a da esquerda é espelhada): penas longas em leque e coberturas menores
  'asas-celestiais'() {
    const img = canvas();
    const R = [8, 50];
    glow(img, 30, 30, 28, hex('#cfe6ff'), hex('#7a6bff'), .22);
    const long = [[-1.62, 52], [-1.42, 54], [-1.22, 52], [-1.02, 48], [-.82, 44], [-.62, 39], [-.42, 34], [-.24, 29]];
    long.forEach(([a, len], i) => {
      const col = mix(hex('#ffffff'), hex('#b7c8ff'), i / long.length);
      blob(img, R[0] + Math.cos(a) * len / 2, R[1] + Math.sin(a) * len / 2, len / 2, 3.8, a, col, mix(col, hex('#8a7bff'), .6), .95, .55);
    });
    const mid = [[-1.5, 34], [-1.28, 33], [-1.06, 31], [-.84, 28], [-.62, 25], [-.4, 21]];
    mid.forEach(([a, len]) => blob(img, R[0] + Math.cos(a) * len / 2, R[1] + Math.sin(a) * len / 2, len / 2, 3.4, a, hex('#ffffff'), hex('#cfe0ff'), .95, .5));
    const small = [[-1.4, 20], [-1.15, 19], [-.9, 17], [-.65, 15]];
    small.forEach(([a, len]) => blob(img, R[0] + Math.cos(a) * len / 2, R[1] + Math.sin(a) * len / 2, len / 2, 3, a, hex('#ffffff'), hex('#e6efff'), 1, .4));
    glow(img, R[0] + 2, R[1] - 2, 6, hex('#ffffff'), hex('#bcd0ff'), .9);
    return img;
  },
};

const write = (file, data) => { fs.mkdirSync(path.dirname(file), { recursive: true }); fs.writeFileSync(file, data); };
for (const dir of ['textures/item/aura', 'models/item/aura', 'items/aura']) fs.rmSync(path.join(assets, dir), { recursive: true, force: true });
for (const [id, draw] of Object.entries(sprites)) {
  write(path.join(assets, `textures/item/aura/${id}.png`), png(draw()));
  const face = { uv: [0, 0, 16, 16], texture: '#0' };
  write(path.join(assets, `models/item/aura/${id}.json`), JSON.stringify({
    textures: { '0': `orbit:item/aura/${id}`, particle: `orbit:item/aura/${id}` },
    elements: [{ from: [0, 0, 8], to: [16, 16, 8], shade: false, faces: { north: face, south: face } }],
  }, null, 2) + '\n');
  write(path.join(assets, `items/aura/${id}.json`), JSON.stringify({ model: { type: 'minecraft:model', model: `orbit:item/aura/${id}` } }, null, 2) + '\n');
}
console.log(`Sprites de aura gerados (${Object.keys(sprites).length}): ${Object.keys(sprites).join(', ')}`);
