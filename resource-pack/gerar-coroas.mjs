// Gera as coroas 3D dos VIPs (Oblivion e Blazar). A coroa é o modelo de item de um capacete normal com
// equippable sem asset: o jogo então desenha o modelo do item na cabeça (como uma abóbora) e o capacete mantém
// proteção, encantamentos e durabilidade. Modelo e textura: orbit:vip/coroa-<id>.
// Coordenadas: com o modelo na cabeça, a cabeça do jogador ocupa x e z de 1.6 a 14.4 e vai até y 14.4.
// Uso: node resource-pack/gerar-coroas.mjs   e depois resource-pack/compactar.ps1
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { encode, write, hex, ramp, hash } from './lib/pixel.mjs';

const root = path.dirname(fileURLToPath(import.meta.url));
const assets = path.join(root, 'RedeOrbit-Tags/assets/orbit');

const CROWNS = {
  // Coroa grande dourada com gemas roxas: aro alto e cinco pontas por lado, a do meio mais alta.
  oblivion: { metal: ['#4a2a00', '#9a6a08', '#e0a815', '#ffe066', '#fff6c2'], gem: ['#1a0633', '#6b2fc4', '#b273ff', '#e9ccff'], band: 3.2, spikes: [2.4, 4, 6.4, 4, 2.4], out: 0.9, back: 0 },
  // Coroa rosa menor: aro baixo e três pontas curtas por lado, com gemas rosa claro.
  blazar: { metal: ['#4a0028', '#a3105a', '#ff3d9a', '#ff8cc6', '#ffe6f3'], gem: ['#3a0020', '#ff3d9a', '#ffc2e2', '#ffffff'], band: 2.2, spikes: [1.8, 3, 1.8], out: 0.8, back: 0 },
};

// Textura 16x16: metade de cima é metal (aro e pontas), quadrante de baixo à esquerda é gema, à direita metal claro.
function texture(c) {
  const px = Buffer.alloc(16 * 16 * 4);
  for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
    let col;
    if (y < 8) col = ramp(c.metal, 0.35 + 0.45 * (1 - y / 8) + (y === 0 || y === 7 ? -0.25 : 0) + (hash(x, y, 7) < 0.08 ? 0.2 : 0));
    else if (x < 8) col = ramp(c.gem, 0.3 + 0.6 * (1 - Math.hypot(x - 3, y - 11) / 6));
    else col = ramp(c.metal, 0.6 + 0.35 * (1 - (y - 8) / 8));
    const o = (y * 16 + x) * 4; px[o] = col[0]; px[o + 1] = col[1]; px[o + 2] = col[2]; px[o + 3] = 255;
  }
  return { w: 16, h: 16, px };
}

const METAL = [0, 0, 16, 8], LIGHT = [8, 8, 16, 16], GEM = [0, 8, 8, 16];
const r = (n) => Math.round(n * 100) / 100;
function box(from, to, uv) {
  const faces = {};
  for (const f of ['north', 'south', 'east', 'west', 'up', 'down']) faces[f] = { uv, texture: '#coroa' };
  return { from: from.map(r), to: to.map(r), faces };
}

function model(c) {
  // x: lados; z: frente (z baixo) e nuca (z alto). A nuca recebe c.back a mais porque a cabeça avança para trás.
  const x0 = 1.6 - c.out, x1 = 14.4 + c.out, z0 = 1.6 - c.out, z1 = 14.4 + c.out + c.back, t = 0.8, y1 = 15, y0 = y1 - c.band;
  const el = [
    box([x0, y0, z0], [x1, y1, z0 + t], METAL), box([x0, y0, z1 - t], [x1, y1, z1], METAL),
    box([x0, y0, z0 + t], [x0 + t, y1, z1 - t], METAL), box([x1 - t, y0, z0 + t], [x1, y1, z1 - t], METAL),
  ];
  // Pontas: distribuídas ao longo de cada lado.
  const n = c.spikes.length, w = 1.2;
  for (let i = 0; i < n; i++) {
    const h = c.spikes[i], ax = x0 + (x1 - x0) * (i + 0.5) / n - w / 2, az = z0 + (z1 - z0) * (i + 0.5) / n - w / 2;
    el.push(box([ax, y1, z0], [ax + w, y1 + h, z0 + t], METAL), box([ax, y1, z1 - t], [ax + w, y1 + h, z1], METAL));
    el.push(box([x0, y1, az], [x0 + t, y1 + h, az + w], METAL), box([x1 - t, y1, az], [x1, y1 + h, az + w], METAL));
  }
  // Gemas no meio de cada lado do aro e no alto da ponta central da frente.
  const mx = (x0 + x1) / 2, mz = (z0 + z1) / 2, g = 1, gy = y0 + Math.min(0.8, c.band / 2 - g);
  el.push(box([mx - g, gy, z0 - 0.3], [mx + g, gy + 2 * g, z0 + 0.2], GEM));
  el.push(box([mx - g, gy, z1 - 0.2], [mx + g, gy + 2 * g, z1 + 0.3], GEM));
  el.push(box([x0 - 0.3, gy, mz - g], [x0 + 0.2, gy + 2 * g, mz + g], GEM));
  el.push(box([x1 - 0.2, gy, mz - g], [x1 + 0.3, gy + 2 * g, mz + g], GEM));
  const top = Math.max(...c.spikes);
  el.push(box([mx - 0.7, y1 + top, z0 - 0.1], [mx + 0.7, y1 + top + 1.4, z0 + t + 0.1], GEM));
  return el;
}

const json = (v) => JSON.stringify(v, null, 2) + '\n';
for (const [id, c] of Object.entries(CROWNS)) {
  const name = `coroa-${id}`;
  write(path.join(assets, `textures/item/vip/${name}.png`), encode(texture(c)));
  write(path.join(assets, `models/item/vip/${name}.json`), json({
    parent: 'minecraft:block/block',
    textures: { coroa: `orbit:item/vip/${name}`, particle: `orbit:item/vip/${name}` },
    elements: model(c),
    display: {
      gui: { rotation: [25, 45, 0], translation: [0, -4.5, 0], scale: [0.75, 0.75, 0.75] },
      ground: { translation: [0, -2, 0], scale: [0.5, 0.5, 0.5] },
      fixed: { translation: [0, -4, 0], scale: [0.75, 0.75, 0.75] },
    },
  }));
  write(path.join(assets, `items/vip/${name}.json`), json({ model: { type: 'minecraft:model', model: `orbit:item/vip/${name}` } }));
}
console.log(`Coroas geradas: ${Object.keys(CROWNS).join(', ')}`);
