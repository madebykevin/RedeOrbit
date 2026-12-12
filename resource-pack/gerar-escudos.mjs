// Gera os escudos dos VIPs (orbit:vip/<vip>-escudo). O escudo vanilla é desenhado por código (modelo especial); aqui ele
// vira um modelo de blocos com a mesma geometria (placa 12x22x1 e alça 2x6x6) e as mesmas poses do vanilla
// (models/item/shield.json e shield_blocking.json do client 26.3), trocando de pose quando o jogador defende.
// Coordenadas: as do escudo vanilla depois da inversão (1, -1, -1) da definição do item; frente da placa em z = 2.
// Textura 32x32: frente 12x22 em (0, 0), verso 12x22 em (12, 0), beiradas em (24, 0) e alça em (26, 0).
// Também gera o cajado 3D do Astral (tridente): mesma ideia, com a geometria e as poses do tridente vanilla.
// Uso: node resource-pack/gerar-escudos.mjs [pasta-da-previa]   e depois resource-pack/compactar.ps1
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { encode, write, enlarge, hex, ramp, hash, noise, cracks } from './lib/pixel.mjs';

const root = path.dirname(fileURLToPath(import.meta.url));
const assets = path.join(root, 'RedeOrbit-Tags/assets/orbit');
const previewDir = process.argv[2] ? path.resolve(process.argv[2]) : null;

// Cores iguais às da armadura e das armas de cada VIP. emblem(x, y) desenha o centro da frente (x de 0 a 11, y de 0 a 21).
const SHIELDS = {
  eclipse: {
    field: ['#060608', '#14141a', '#26262f', '#40404e'], rim: ['#3d0008', '#8a0014', '#e0142e', '#ff6b7a'],
    emblem(x, y) { const d1 = Math.hypot(x - 5.5, y - 9.5), d2 = Math.hypot(x - 7, y - 8.5); return d1 < 4.4 && d2 > 3.6 ? ramp(this.rim, 0.55 + 0.4 * (1 - d1 / 4.4)) : null; },
  },
  astral: {
    field: ['#14052b', '#3d0f73', '#6b2fc4', '#a86bff'], rim: ['#5a3a00', '#b07a10', '#f0c030', '#fff0a0'], stars: true,
    emblem(x, y) {
      const dx = x - 5.5, dy = y - 9.5, r = Math.hypot(dx, dy), ang = Math.atan2(dy, dx);
      if (r < 1.2 + 3.6 * Math.max(0, Math.cos(ang * 2)) ** 8 || r < 1.2 + 3.6 * Math.max(0, Math.cos(ang * 2 + Math.PI)) ** 8) return ramp(this.rim, 0.7 + 0.3 * (1 - r / 4.8));
      if (Math.hypot(x - 5.5, y - 16.5) < 2.2 && Math.hypot(x - 6.6, y - 16) > 1.8) return ramp(this.rim, 0.85);
      return null;
    },
  },
  quasar: {
    field: ['#0b1418', '#17262c', '#243a42', '#36525c'], rim: ['#003a4a', '#00809a', '#25d0f0', '#b8f6ff'], cracks: true,
    emblem(x, y) {
      const dx = Math.abs(x - 5.5), dy = Math.abs(y - 9.5);
      if (dx / 2.6 + dy / 5 < 1) return ramp(this.rim, 0.55 + 0.45 * (1 - dx / 2.6 - dy / 5));
      if ((dx < 0.6 && dy < 8.5) || (dy < 0.6 && dx < 5)) return ramp(this.rim, 0.45);
      return null;
    },
  },
  blazar: {
    field: ['#3a0620', '#6e1240', '#b02a6e', '#e05a9e'], rim: ['#4a0028', '#a3105a', '#ff3d9a', '#ffc2e2'], cracks: true,
    emblem(x, y) {
      for (const [cx, cy, h] of [[5.5, 14, 10], [2.9, 16, 6], [8.1, 16, 6]]) {
        const dx = Math.abs(x - cx), dy = y - cy;
        if (dy < 0 ? dx / 1.5 + -dy / h < 1 : dx / 1.5 + dy / 2.5 < 1) return ramp(this.rim, (x < cx ? 0.85 : 0.55) - 0.1 * (y / 22));
      }
      return null;
    },
  },
  hypernova: {
    field: ['#03140a', '#0a2a14', '#14401f', '#205a2e'], rim: ['#00401a', '#00a040', '#3dff8a', '#c8ffdc'],
    emblem(x, y) {
      const dx = Math.abs(x - 5.5), dy = Math.abs(y - 9.5);
      if (dx + dy < 3.6) return (x === 4 && y === 8) ? hex('#ffffff') : ramp(this.rim, 0.5 + 0.45 * (1 - (dx + dy) / 3.6));
      if (dx + dy < 4.6) return ramp(['#010d06', '#073a1c', '#1f8a48', '#4fd07a'], 0.7);
      return null;
    },
  },
  oblivion: {
    field: ['#4a2a00', '#9a6a08', '#e0a815', '#ffe066'], rim: ['#1a0633', '#6b2fc4', '#b273ff', '#e9ccff'],
    emblem(x, y) {
      const dx = Math.abs(x - 5.5);
      // Coroa no alto e gema roxa no centro.
      if (y >= 4 && y <= 6 && dx < 4) return ramp(this.rim, 0.55);
      if (y >= 1 && y < 4 && dx < 4 && (Math.round(dx) % 2 === 0 || dx < 0.6) && y >= 1 + Math.abs(dx - 2) * 0.4) return ramp(this.rim, 0.75);
      const d = Math.abs(x - 5.5) + Math.abs(y - 12);
      if (d < 3.4) return ramp(this.rim, 0.55 + 0.45 * (1 - d / 3.4));
      return null;
    },
  },
};

function texture(id, def) {
  const px = Buffer.alloc(32 * 32 * 4);
  const put = (x, y, c) => { const o = (y * 32 + x) * 4; px[o] = c[0]; px[o + 1] = c[1]; px[o + 2] = c[2]; px[o + 3] = 255; };
  for (let y = 0; y < 22; y++) for (let x = 0; x < 12; x++) {
    // Frente: aro na cor de destaque, campo com sombra de cima para baixo e o emblema do VIP.
    const edge = x === 0 || x === 11 || y === 0 || y === 21;
    const inner = x === 1 || x === 10 || y === 1 || y === 20;
    let c;
    if (edge) c = ramp(def.rim, 0.35 + 0.35 * (1 - y / 22));
    else if (inner) c = ramp(def.field, 0.15);
    else {
      c = def.emblem(x, y);
      if (!c && def.stars && hash(x, y, 171) < 0.07) c = hex('#fff0a0');
      if (!c && def.cracks && cracks(x * 0.35, y * 0.35, 172, 0.09) > 0.45) c = ramp(def.rim, 0.5);
      if (!c) c = ramp(def.field, 0.35 + 0.35 * (1 - y / 22) + 0.1 * noise(x * 0.4, y * 0.4, 173));
    }
    put(x, y, c);
    // Verso: campo escuro com o aro, sem emblema.
    put(12 + x, y, edge ? ramp(def.rim, 0.3) : ramp(def.field, 0.12 + 0.08 * (1 - y / 22)));
  }
  for (let y = 0; y < 22; y++) { put(24, y, ramp(def.rim, 0.4)); put(25, y, ramp(def.rim, 0.55)); }
  for (let y = 0; y < 6; y++) for (let x = 26; x < 28; x++) put(x, y, ramp(def.field, 0.1 + 0.05 * (y % 2)));
  return { w: 32, h: 32, px };
}

const face = (uv) => ({ north: { uv: uv.n, texture: '#escudo' }, south: { uv: uv.s, texture: '#escudo' }, east: { uv: uv.e, texture: '#escudo' }, west: { uv: uv.e, texture: '#escudo' }, up: { uv: uv.u, texture: '#escudo' }, down: { uv: uv.u, texture: '#escudo' } });
const ELEMENTS = [
  { from: [-6, -11, 1], to: [6, 11, 2], faces: face({ s: [0, 0, 6, 11], n: [6, 0, 12, 11], e: [12, 0, 12.5, 11], u: [12.5, 0, 13, 6] }) },
  { from: [-1, -3, -5], to: [1, 3, 1], faces: face({ s: [13, 0, 14, 3], n: [13, 0, 14, 3], e: [13, 0, 14, 3], u: [13, 0, 14, 3] }) },
];
const DISPLAY = {
  thirdperson_righthand: { rotation: [0, 90, 0], translation: [10, 6, -4], scale: [1, 1, 1] },
  thirdperson_lefthand: { rotation: [0, 90, 0], translation: [10, 6, 12], scale: [1, 1, 1] },
  firstperson_righthand: { rotation: [0, 180, 5], translation: [-10, 1.75, -10], scale: [1.25, 1.25, 1.25] },
  firstperson_lefthand: { rotation: [0, 180, 5], translation: [10, 0, -10], scale: [1.25, 1.25, 1.25] },
  gui: { rotation: [15, -25, -5], translation: [2, 3, 0], scale: [0.65, 0.65, 0.65] },
  fixed: { rotation: [0, 180, 0], translation: [-4.5, 4.5, -5], scale: [0.55, 0.55, 0.55] },
  ground: { rotation: [0, 0, 0], translation: [2, 4, 2], scale: [0.25, 0.25, 0.25] },
};
const BLOCKING = {
  thirdperson_righthand: { rotation: [45, 155, 0], translation: [-3.49, 11, -2], scale: [1, 1, 1] },
  thirdperson_lefthand: { rotation: [45, 155, 0], translation: [11.51, 7, 2.5], scale: [1, 1, 1] },
  firstperson_righthand: { rotation: [0, 180, -5], translation: [-15, 3.25, -11], scale: [1.25, 1.25, 1.25] },
  firstperson_lefthand: { rotation: [0, 180, -5], translation: [5, 5, -11], scale: [1.25, 1.25, 1.25] },
};

const json = (v) => JSON.stringify(v, null, 2) + '\n';
const previews = [];
for (const [vip, def] of Object.entries(SHIELDS)) {
  const name = `${vip}-escudo`, img = texture(vip, def);
  write(path.join(assets, `textures/item/vip/${name}.png`), encode(img));
  write(path.join(assets, `models/item/vip/${name}.json`), json({ gui_light: 'front', textures: { escudo: `orbit:item/vip/${name}`, particle: `orbit:item/vip/${name}` }, elements: ELEMENTS, display: DISPLAY }));
  write(path.join(assets, `models/item/vip/${name}_defendendo.json`), json({ parent: `orbit:item/vip/${name}`, display: { ...DISPLAY, ...BLOCKING } }));
  write(path.join(assets, `items/vip/${name}.json`), json({ model: { type: 'minecraft:condition', property: 'minecraft:using_item', on_false: { type: 'minecraft:model', model: `orbit:item/vip/${name}` }, on_true: { type: 'minecraft:model', model: `orbit:item/vip/${name}_defendendo` } } }));
  previews.push(img);
}
// ---------- cajado 3D do Astral ----------
// Coordenadas do tridente vanilla depois da inversão (haste de y -27 a -2, ponta de 0 a 4), aqui com a cabeça própria
// (lua crescente e estrela). Tudo vai pela metade, porque o modelo não aceita coordenadas abaixo de -16, e as poses
// usam escala 2. O modelo "voando" (contexto none, display do OrbitCosmetics) fica centrado em 8 para girar no meio.
const STAFF_UV = { roxo: [0, 0, 16, 4], ouro: [0, 4, 16, 8], brilho: [0, 8, 16, 12], ouroClaro: [0, 12, 16, 16] };
const STAFF_BOXES = [
  ['roxo', [-0.5, -27, -0.5], [0.5, -2, 0.5]],
  ['ouro', [-0.8, -26, -0.8], [0.8, -24.5, 0.8]], ['ouro', [-0.8, -18, -0.8], [0.8, -16.5, 0.8]], ['ouro', [-0.8, -10, -0.8], [0.8, -8.5, 0.8]],
  ['ouro', [-1.5, -2, -0.8], [1.5, 0, 0.8]],
  // Lua crescente aberta para a direita.
  ['ouroClaro', [-3.5, 1, -0.5], [-2.5, 7, 0.5]], ['ouroClaro', [-2.5, 7, -0.5], [1, 8, 0.5]], ['ouroClaro', [-2.5, 0, -0.5], [1, 1, 0.5]],
  ['ouro', [1, 7.5, -0.5], [2, 8.5, 0.5]], ['ouro', [1, -0.5, -0.5], [2, 0.5, 0.5]],
  // Estrela no meio da lua.
  ['brilho', [-0.6, 2.9, -0.6], [1.6, 5.1, 0.6]], ['brilho', [-1.6, 3.7, -0.3], [2.6, 4.3, 0.3]], ['brilho', [0.2, 1.8, -0.3], [0.8, 6.2, 0.3]],
];
function staffElements(shift = [0, 0, 0]) {
  return STAFF_BOXES.map(([mat, a, b]) => {
    const uv = STAFF_UV[mat], faces = {};
    for (const k of ['north', 'south', 'east', 'west', 'up', 'down']) faces[k] = { uv, texture: '#cajado' };
    return { from: a.map((v, i) => Math.round((v / 2 + shift[i]) * 1000) / 1000), to: b.map((v, i) => Math.round((v / 2 + shift[i]) * 1000) / 1000), faces };
  });
}
function staffTexture() {
  const px = Buffer.alloc(16 * 16 * 4), rows = [['#14052b', '#3d0f73', '#6b2fc4', '#a86bff'], ['#5a3a00', '#b07a10', '#f0c030', '#fff0a0'], ['#b07a10', '#f0c030', '#fff0a0', '#ffffff'], ['#b07a10', '#f0c030', '#ffe680', '#fffbe0']];
  for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
    const c = ramp(rows[y >> 2], 0.35 + 0.4 * (1 - (y % 4) / 3) + (hash(x, y, 181) < 0.1 ? 0.15 : 0)), o = (y * 16 + x) * 4;
    px[o] = c[0]; px[o + 1] = c[1]; px[o + 2] = c[2]; px[o + 3] = 255;
  }
  return { w: 16, h: 16, px };
}
const x2 = (d) => Object.fromEntries(Object.entries(d).map(([k, v]) => [k, { ...v, scale: v.scale.map((s) => s * 2) }]));
const STAFF_HAND = x2({
  thirdperson_righthand: { rotation: [0, 60, 0], translation: [11, 17, -2], scale: [1, 1, 1] },
  thirdperson_lefthand: { rotation: [0, 60, 0], translation: [3, 17, 12], scale: [1, 1, 1] },
  firstperson_righthand: { rotation: [0, -90, 25], translation: [-3, 17, 1], scale: [1, 1, 1] },
  firstperson_lefthand: { rotation: [0, 90, -25], translation: [13, 17, 1], scale: [1, 1, 1] },
});
const STAFF_AIM = x2({
  thirdperson_righthand: { rotation: [0, 90, 180], translation: [8, -17, 9], scale: [1, 1, 1] },
  thirdperson_lefthand: { rotation: [0, 90, 180], translation: [8, -17, -7], scale: [1, 1, 1] },
  firstperson_righthand: { rotation: [0, -90, 25], translation: [-3, 17, 1], scale: [1, 1, 1] },
  firstperson_lefthand: { rotation: [0, 90, -25], translation: [13, 17, 1], scale: [1, 1, 1] },
});
{
  const name = 'astral-cajado3d', tex = { cajado: `orbit:item/vip/${name}`, particle: `orbit:item/vip/${name}` };
  write(path.join(assets, `textures/item/vip/${name}.png`), encode(staffTexture()));
  write(path.join(assets, `models/item/vip/${name}_mao.json`), json({ textures: tex, elements: staffElements(), display: STAFF_HAND }));
  write(path.join(assets, `models/item/vip/${name}_mirando.json`), json({ textures: tex, elements: staffElements(), display: STAFF_AIM }));
  write(path.join(assets, `models/item/vip/${name}_voando.json`), json({ textures: tex, elements: staffElements([8, 12.75, 8]) }));
}

if (previewDir) {
  const W = 34 * previews.length, px = Buffer.alloc(W * 24 * 4);
  previews.forEach((img, i) => { for (let y = 0; y < 22; y++) img.px.copy(px, (y * W + i * 34) * 4, y * 32 * 4, (y * 32 + 26) * 4); });
  write(path.join(previewDir, 'escudos-vip.png'), encode(enlarge({ w: W, h: 24, px }, 8)));
}
console.log(`Escudos gerados: ${Object.keys(SHIELDS).join(', ')}`);
