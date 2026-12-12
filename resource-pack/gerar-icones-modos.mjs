// Gera os ícones 32x32 do menu de modos (draw orbit:modos): categorias e modos de jogo.
// Uso: node resource-pack/gerar-icones-modos.mjs  ->  resource-pack/icones-modos/*.png (+ previas ampliadas em previa/)
import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { fileURLToPath } from 'node:url';

const here = path.dirname(fileURLToPath(import.meta.url));
const outDir = path.join(here, 'icones-modos');
const previewDir = path.join(outDir, 'previa');
fs.mkdirSync(previewDir, { recursive: true });

const N = 32;
const rgb = (h) => [parseInt(h.slice(1, 3), 16), parseInt(h.slice(3, 5), 16), parseInt(h.slice(5, 7), 16)];
const mix = (a, b, t) => a.map((v, i) => Math.round(v + (b[i] - v) * t));
const shade = (c, f) => c.map((v) => Math.max(0, Math.min(255, Math.round(v * f))));
const hash = (x, y) => { let h = (x * 374761393 + y * 668265263) ^ 0x5bd1e995; h = (h ^ (h >>> 13)) * 1274126177; return ((h ^ (h >>> 16)) >>> 0) / 4294967295; };

class Canvas {
  constructor() { this.d = new Uint8Array(N * N * 4); }
  set(x, y, c, a = 255) { x = Math.round(x); y = Math.round(y); if (x < 0 || y < 0 || x >= N || y >= N) return; const i = (y * N + x) * 4; this.d[i] = c[0]; this.d[i + 1] = c[1]; this.d[i + 2] = c[2]; this.d[i + 3] = a; }
  get(x, y) { if (x < 0 || y < 0 || x >= N || y >= N) return null; const i = (y * N + x) * 4; return this.d[i + 3] ? [this.d[i], this.d[i + 1], this.d[i + 2]] : null; }
  rect(x, y, w, h, c) { for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) this.set(x + i, y + j, c); }
  disc(cx, cy, r, fn) { for (let y = Math.floor(cy - r); y <= Math.ceil(cy + r); y++) for (let x = Math.floor(cx - r); x <= Math.ceil(cx + r); x++) if ((x - cx) ** 2 + (y - cy) ** 2 <= r * r) this.set(x, y, typeof fn === 'function' ? fn(x, y) : fn); }
  line(x0, y0, x1, y1, c, w = 1) { const n = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)); for (let i = 0; i <= n; i++) { const x = x0 + ((x1 - x0) * i) / n, y = y0 + ((y1 - y0) * i) / n; for (let j = 0; j < w; j++) for (let k = 0; k < w; k++) this.set(x + j - (w - 1) / 2, y + k - (w - 1) / 2, c); } }
  poly(pts, fn) { const xs = pts.map((p) => p[0]), ys = pts.map((p) => p[1]); for (let y = Math.floor(Math.min(...ys)); y <= Math.ceil(Math.max(...ys)); y++) for (let x = Math.floor(Math.min(...xs)); x <= Math.ceil(Math.max(...xs)); x++) { let inside = false; for (let i = 0, j = pts.length - 1; i < pts.length; j = i++) { const [xi, yi] = pts[i], [xj, yj] = pts[j]; if (yi > y + 0.5 !== yj > y + 0.5 && x + 0.5 < ((xj - xi) * (y + 0.5 - yi)) / (yj - yi) + xi) inside = !inside; } if (inside) this.set(x, y, typeof fn === 'function' ? fn(x, y) : fn); } }
  /** Contorno de 1 px nos pixels vazios vizinhos de algo opaco (só dentro da área da arte). */
  outline(c, mask) { const add = []; for (let y = 0; y < N; y++) for (let x = 0; x < N; x++) { if (this.get(x, y)) continue; if (mask && !mask(x, y)) continue; if ([[1, 0], [-1, 0], [0, 1], [0, -1]].some(([dx, dy]) => this.get(x + dx, y + dy))) add.push([x, y]); } add.forEach(([x, y]) => this.set(x, y, c)); }
}

/** Fundo comum: azulejo arredondado com degradê vertical e borda escura. */
function tile(top, bottom, border) {
  const cv = new Canvas();
  const inTile = (x, y) => { const cx = Math.min(27, Math.max(4, x)), cy = Math.min(27, Math.max(4, y)); return (x - cx) ** 2 + (y - cy) ** 2 <= 17; };
  for (let y = 0; y < N; y++) for (let x = 0; x < N; x++) if (inTile(x, y)) cv.set(x, y, mix(rgb(top), rgb(bottom), y / (N - 1)));
  for (let y = 0; y < N; y++) for (let x = 0; x < N; x++) if (inTile(x, y) && [[1, 0], [-1, 0], [0, 1], [0, -1]].some(([dx, dy]) => !inTile(x + dx, y + dy))) cv.set(x, y, rgb(border));
  cv.inTile = inTile;
  return cv;
}
const inner = (x, y) => x >= 2 && x <= 29 && y >= 2 && y <= 29;

const icons = {};

// ---------- Categorias ----------
icons.aventura = () => {
  const cv = tile('#3b2a78', '#f08a5d', '#1a1033');
  for (const [x, y] of [[5, 5], [10, 4], [14, 7], [26, 5], [8, 9]]) cv.set(x, y, [255, 240, 220]);
  cv.disc(22, 12, 4, (x, y) => mix(rgb('#fff3b0'), rgb('#ffb347'), (y - 8) / 8));
  const far = (x) => 20 - Math.abs(((x + 6) % 14) - 7) * 0.9;
  for (let x = 2; x <= 29; x++) for (let y = Math.round(far(x)); y <= 29; y++) cv.set(x, y, mix(rgb('#6a4a9a'), rgb('#3a2a66'), (y - 14) / 14));
  const peak = (x) => 11 + Math.abs(x - 11) * 1.05;
  for (let x = 2; x <= 29; x++) { const t = Math.round(peak(x)); for (let y = t; y <= 29; y++) { const snow = y < t + 3 && Math.abs(x - 11) < 6; cv.set(x, y, snow ? [245, 245, 255] : mix(rgb('#2d2150'), rgb('#150f2b'), (y - 11) / 18)); } }
  const peak2 = (x) => 17 + Math.abs(x - 24) * 1.1;
  for (let x = 17; x <= 29; x++) for (let y = Math.round(peak2(x)); y <= 29; y++) cv.set(x, y, mix(rgb('#241a44'), rgb('#120c25'), (y - 17) / 12));
  cv.line(11, 4, 11, 11, [250, 250, 250]); cv.rect(12, 4, 4, 3, [255, 83, 97]);
  return cv;
};

icons.minigames = () => {
  const cv = tile('#6a35ff', '#251160', '#150a38');
  const body = new Canvas();
  body.rect(6, 12, 20, 9, [229, 231, 235]); body.disc(8, 18, 5, [229, 231, 235]); body.disc(24, 18, 5, [229, 231, 235]);
  body.rect(9, 10, 5, 3, [229, 231, 235]); body.rect(18, 10, 5, 3, [229, 231, 235]);
  body.outline([21, 17, 40]);
  for (let y = 0; y < N; y++) for (let x = 0; x < N; x++) { const c = body.get(x, y); if (c) cv.set(x, y, c[0] === 21 ? [21, 17, 40] : mix(rgb('#f3f4f6'), rgb('#9ca3af'), Math.max(0, (y - 10) / 14))); }
  cv.rect(9, 14, 5, 2, [55, 48, 90]); cv.rect(10, 13, 3, 4, [55, 48, 90]); cv.rect(11, 14, 1, 2, [95, 88, 140]);
  cv.rect(21, 13, 2, 2, [255, 214, 74]); cv.rect(24, 15, 2, 2, [255, 83, 97]); cv.rect(21, 17, 2, 2, [74, 222, 128]); cv.rect(18, 15, 2, 2, [96, 165, 250]);
  cv.rect(14, 16, 4, 2, [120, 113, 160]);
  cv.set(26, 7, [255, 255, 255]); cv.set(5, 8, [200, 180, 255]); cv.set(27, 26, [200, 180, 255]);
  return cv;
};

icons.sandbox = () => {
  const cv = tile('#58a8ff', '#c8e9ff', '#1b3a66');
  const T = [16, 6], R = [27, 11], B = [16, 16], L = [5, 11], BL = [5, 23], BB = [16, 28], BR = [27, 23];
  const dirt = (base, x, y) => shade(base, 0.82 + hash(x, y) * 0.36);
  cv.poly([L, B, BB, BL], (x, y) => (y < 11 + (x - 5) * 0.45 + 4 ? dirt(rgb('#4f9a3a'), x, y) : dirt(rgb('#8b5a2b'), x, y)));
  cv.poly([B, R, BR, BB], (x, y) => (y < 16 - (x - 16) * 0.45 + 4 ? dirt(rgb('#3d7a2d'), x, y) : dirt(rgb('#6a4320'), x, y)));
  cv.poly([T, R, B, L], (x, y) => dirt(rgb('#7ed957'), x, y));
  for (const [a, b] of [[T, R], [R, BR], [BR, BB], [BB, BL], [BL, L], [L, T], [L, B], [B, R], [B, BB]]) cv.line(a[0], a[1], b[0], b[1], [24, 40, 20]);
  return cv;
};

// ---------- Modos ----------
icons.randomkits = () => {
  const cv = tile('#e0561f', '#7a1620', '#3a0a10');
  const sword = (x0, y0, x1, y1) => {
    cv.line(x0, y0, x1, y1, [226, 232, 240], 2);
    const dx = x1 - x0, dy = y1 - y0, len = Math.hypot(dx, dy), ux = dx / len, uy = dy / len;
    const gx = x0 + ux * 7, gy = y0 + uy * 7;
    cv.line(gx - uy * 4, gy + ux * 4, gx + uy * 4, gy - ux * 4, [250, 204, 21], 2);
    cv.line(x0, y0, gx - ux * 1, gy - uy * 1, [124, 74, 36], 2);
    cv.disc(x0 - ux, y0 - uy, 1.5, [250, 204, 21]);
    cv.line(x0 + ux * 8, y0 + uy * 8, x1, y1, [150, 160, 180], 1);
  };
  sword(5, 26, 26, 5); sword(27, 26, 6, 5);
  cv.rect(11, 11, 11, 11, [24, 20, 30]); cv.rect(12, 12, 9, 9, [248, 248, 250]); cv.rect(12, 19, 9, 2, [200, 202, 210]); cv.rect(19, 12, 2, 9, [215, 217, 225]);
  for (const [x, y] of [[13, 13], [18, 13], [15, 16], [13, 19], [18, 19]]) cv.rect(x, y, 2, 2, [190, 24, 40]);
  return cv;
};

icons.bridge = () => {
  const cv = tile('#0a1a48', '#33237f', '#060d26');
  for (const [x, y] of [[6, 5], [12, 4], [20, 6], [25, 4], [9, 10], [27, 11], [3, 8]]) cv.set(x, y, [210, 220, 255]);
  cv.disc(16, 29, 7, (x, y) => mix(rgb('#a855f7'), rgb('#1a1050'), Math.min(1, Math.hypot(x - 16, (y - 29) * 1.6) / 9)));
  const plat = (x0, x1, top, side) => { cv.rect(x0, 16, x1 - x0 + 1, 2, top); cv.rect(x0, 18, x1 - x0 + 1, 8, side); for (let y = 18; y < 26; y++) for (let x = x0; x <= x1; x++) if (hash(x, y) > 0.7) cv.set(x, y, shade(side, 0.82)); cv.line(x0, 15, x1, 15, shade(top, 1.25)); };
  plat(3, 9, rgb('#ef4444'), rgb('#6b7280'));
  plat(22, 28, rgb('#3b82f6'), rgb('#6b7280'));
  for (let x = 10; x <= 18; x++) { cv.rect(x, 16, 1, 2, x % 2 ? rgb('#d9a05b') : rgb('#b9803f')); cv.set(x, 17, [110, 70, 30]); }
  cv.rect(19, 16, 3, 2, [10, 8, 40]);
  return cv;
};

icons.smp = () => {
  const cv = tile('#0a0a22', '#2a1560', '#05050f');
  for (const [x, y, c] of [[5, 5, '#ffffff'], [9, 24, '#ffd6a5'], [26, 5, '#bfd4ff'], [27, 25, '#ffffff'], [4, 19, '#bfd4ff'], [13, 4, '#ffffff'], [24, 9, '#ffd6a5'], [7, 12, '#ffffff'], [20, 27, '#bfd4ff']]) cv.set(x, y, rgb(c));
  const cx = 16, cy = 16, r = 7.5, th = (-22 * Math.PI) / 180, cos = Math.cos(th), sin = Math.sin(th);
  const ring = (front) => {
    for (let y = 0; y < N; y++) for (let x = 0; x < N; x++) {
      const dx = x - cx, dy = y - cy, rx = dx * cos + dy * sin, ry = -dx * sin + dy * cos;
      const e = Math.sqrt((rx / 15) ** 2 + (ry / 4.6) ** 2);
      if (e > 1 || e < 0.66) continue;
      if ((ry > 0) !== front) continue;
      const band = e > 0.93 || (e > 0.8 && e < 0.84) ? 0.7 : 1;
      cv.set(x, y, shade(mix(rgb('#f1e2b8'), rgb('#caa86a'), (e - 0.66) / 0.34), band));
    }
  };
  ring(false);
  const bands = ['#f4dca6', '#e9bf82', '#d9a05f', '#c98a4a', '#e2b57a', '#f1d39b', '#dcae72'].map(rgb);
  cv.disc(cx, cy, r, (x, y) => { const b = bands[Math.min(bands.length - 1, Math.max(0, Math.floor(((y - (cy - r)) / (2 * r)) * bands.length)))]; const t = Math.min(1, Math.hypot(x - (cx - 3), y - (cy - 3)) / (2 * r)); return shade(b, 1.08 - 0.62 * t ** 1.3); });
  ring(true);
  return cv;
};

icons.creativo = () => {
  const cv = tile('#12b8a6', '#0b4f6c', '#06242e');
  const wood = rgb('#d9a066');
  for (let y = 0; y < N; y++) for (let x = 0; x < N; x++) { const e = ((x - 14) / 12) ** 2 + ((y - 17) / 9.5) ** 2; if (e <= 1) cv.set(x, y, e > 0.8 ? shade(wood, 0.78) : shade(wood, 1.02 - (y - 8) * 0.01)); }
  cv.disc(10, 22, 2.2, (x, y) => cv.inTile(x, y) ? mix(rgb('#0f7f8a'), rgb('#0b4f6c'), 0.5) : [0, 0, 0]);
  for (const [x, y, c] of [[7, 15, '#ef4444'], [11, 11, '#fde047'], [17, 10, '#4ade80'], [22, 13, '#60a5fa'], [23, 19, '#c084fc']]) { cv.disc(x, y, 2, rgb(c)); cv.set(x - 1, y - 1, shade(rgb(c), 1.4)); }
  cv.line(21, 28, 28, 9, [124, 74, 36], 2);
  cv.line(24, 21, 25, 18, [200, 205, 215], 3);
  cv.line(26, 16, 28, 11, [239, 68, 68], 3);
  cv.line(28, 10, 28, 8, [190, 24, 40], 1);
  for (let y = 0; y < N; y++) for (let x = 0; x < N; x++) { /* contorno da paleta */ }
  return cv;
};

// ---------- PNG ----------
function crc32(buf) { let c, crc = 0xffffffff; for (let n = 0; n < buf.length; n++) { c = (crc ^ buf[n]) & 0xff; for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1; crc = (crc >>> 8) ^ c; } return (crc ^ 0xffffffff) >>> 0; }
function chunk(type, data) { const len = Buffer.alloc(4); len.writeUInt32BE(data.length); const td = Buffer.concat([Buffer.from(type), data]); const crc = Buffer.alloc(4); crc.writeUInt32BE(crc32(td)); return Buffer.concat([len, td, crc]); }
function png(w, h, rgba) {
  const raw = Buffer.alloc((w * 4 + 1) * h);
  for (let y = 0; y < h; y++) { raw[y * (w * 4 + 1)] = 0; Buffer.from(rgba.buffer, rgba.byteOffset + y * w * 4, w * 4).copy(raw, y * (w * 4 + 1) + 1); }
  const ihdr = Buffer.alloc(13); ihdr.writeUInt32BE(w, 0); ihdr.writeUInt32BE(h, 4); ihdr[8] = 8; ihdr[9] = 6;
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ihdr), chunk('IDAT', zlib.deflateSync(raw, { level: 9 })), chunk('IEND', Buffer.alloc(0))]);
}
function scaled(cv, k) { const out = new Uint8Array(N * k * N * k * 4); for (let y = 0; y < N * k; y++) for (let x = 0; x < N * k; x++) { const i = (Math.floor(y / k) * N + Math.floor(x / k)) * 4, o = (y * N * k + x) * 4; for (let j = 0; j < 4; j++) out[o + j] = cv.d[i + j]; } return out; }

const result = {};
for (const [name, make] of Object.entries(icons)) {
  const cv = make();
  const bytes = png(N, N, cv.d);
  fs.writeFileSync(path.join(outDir, `${name}.png`), bytes);
  fs.writeFileSync(path.join(previewDir, `${name}-x8.png`), png(N * 8, N * 8, scaled(cv, 8)));
  result[name] = bytes.toString('base64');
}
fs.writeFileSync(path.join(outDir, 'icones.json'), JSON.stringify(result, null, 2));
console.log('ok', Object.keys(result).join(', '));
