// Gera as texturas, modelos e definições de item das skins de arma (orbit:skin/<id>).
// Cada skin tem silhueta própria, desenhada por código em 32x32, e é animada (tira vertical de quadros + .png.mcmeta).
// A forma é descrita ao longo do eixo diagonal do item (s = do cabo até a ponta, t = de lado; t negativo fica para cima e à
// esquerda, lado da luz) ou direto em pixels (cx, cy), como no arco. Depois vêm o sombreamento por vizinhança, o contorno
// escuro e os efeitos de cada quadro. O arco tem quatro texturas (parado e puxando 0, 1 e 2).
// As skins de armadura ficam em gerar-armaduras.mjs.
// Uso: node resource-pack/gerar-skins.mjs [pasta-da-previa]   e depois resource-pack/compactar.ps1
// Com a pasta, grava também uma prévia ampliada de todas as skins (quatro quadros de cada) para conferir o desenho.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { encode, write, enlarge, hex, lerp, ramp, hash, noise, cracks, segDist } from './lib/pixel.mjs';

const root = path.dirname(fileURLToPath(import.meta.url));
const assets = path.join(root, 'RedeOrbit-Tags/assets/orbit');
const previewDir = process.argv[2] ? path.resolve(process.argv[2]) : null;

const SIZE = 32;
const FRAMES = 20;
const FRAMETIME = 2;
const TAU = Math.PI * 2;
const R2 = Math.SQRT1_2;

// Eixo do item: do cabo (canto inferior esquerdo) à ponta (canto superior direito).
const OX = 2.5, OY = 29.5;
function axis(x, y) { const dx = x + 0.5 - OX, dy = y + 0.5 - OY; return { s: (dx - dy) * R2, t: (dx + dy) * R2 }; }

// Estrela que pisca: posição fixa, fase própria. Devolve o brilho (0 a 1) no quadro.
const twinkle = (x, y, seed, phase) => 0.5 + 0.5 * Math.sin(phase + hash(x, y, seed + 1) * TAU);
// Faixa de brilho que passa por uma coordenada (c é o centro da faixa no quadro).
const band = (value, c, width, amount) => { const d = Math.abs(value - c); return d < width ? amount * (1 - d / width) : 0; };
// Diferença entre dois ângulos, de 0 a PI.
const angDiff = (a, b) => { const d = Math.abs(((a - b) % TAU + TAU) % TAU); return Math.min(d, TAU - d); };
// Cabo com faixas (anéis de metal) nas posições dadas.
function handle(s, a, from, to, bands = [], width = 1.3) {
  if (s < from || s > to || a >= width) return null;
  for (const [b0, b1] of bands) if (s > b0 && s < b1) return { m: 'band', v: 0.55 };
  return { m: 'wood', v: 0.45 };
}
// Cabo trançado da espada.
function wrappedGrip(s, t, from, to) {
  if (s < from || s >= to || Math.abs(t) >= 1.3) return null;
  const k = Math.round(s / R2) + Math.round(t / R2);
  return { m: 'grip', v: Math.floor(k / 2) % 2 ? 0.3 : 0.6 };
}

// ---------- skins ----------
// Mesmos ids do Catalog.java do OrbitCosmetics. A skin vale para qualquer material da arma.
// shape(s, t, cx, cy, variante) devolve { m: material, v: tom base, ... } ou null.
// fx(p, f, phase) devolve { dt: ajuste de tom, color: '#rrggbb' fixa, rgb: [r, g, b] fixo, palette: outra paleta }.
// parent: modelo vanilla que dá a pose na mão (padrão minecraft:item/handheld).
const SKINS = {
  // Espada com guarda em anel orbital, núcleo dourado, lâmina de nebulosa roxa com estrelas e um fio de energia no centro.
  'espada-cosmica': {
    outline: '#0d0718',
    spark: '#fff6c2',
    palettes: {
      gem: ['#2a0a52', '#6b2fc4', '#b273ff', '#f0dcff'],
      grip: ['#120a1f', '#2a1a45', '#4a2f7a', '#6e4fa8'],
      guard: ['#1c1030', '#4b3580', '#9a7fd8', '#ece2ff'],
      core: ['#3d2200', '#c27a10', '#ffd34d', '#fff6c2'],
      blade: ['#1a0638', '#3f1680', '#6b2fc4', '#b273ff', '#e9ccff'],
      fuller: ['#6b2fc4', '#c9a0ff', '#f2e6ff', '#ffffff'],
    },
    shape(s, t) {
      const a = Math.abs(t);
      if (Math.hypot(s - 1.4, t) < 1.9) return { m: 'gem', v: 0.55 };
      const grip = wrappedGrip(s, t, 2.2, 11.2); if (grip) return grip;
      if (Math.hypot(s - 12.4, t) < 2.1) return { m: 'core', v: 0.6 };
      if (((s - 12.4) / 1.6) ** 2 + (t / 6.6) ** 2 <= 1) return a > 5.2 ? { m: 'gem', v: 0.7 } : { m: 'guard', v: 0.5 };
      if (s >= 13.6 && s <= 37.8) {
        const w = s < 30 ? 2.2 : 2.2 * (37.8 - s) / 7.8;
        if (a <= w + 0.01) {
          if (a < 0.4 && s < 34) return { m: 'fuller', v: 0.55 };
          return { m: 'blade', v: 0.12 + 0.62 * noise(s * 0.45, t * 0.7, 3) };
        }
      }
      return null;
    },
    fx(p, f, phase) {
      let dt = 0;
      // Brilho que corre da guarda até a ponta.
      if (p.m === 'blade' || p.m === 'fuller') dt += band(p.s, 10 + 32 * (f / FRAMES), 2.2, 0.38);
      if (p.m === 'fuller') dt += 0.12 * Math.sin(phase * 2 - p.s * 0.5);
      if (p.m === 'core') dt += 0.15 * Math.sin(phase * 2);
      if (p.m === 'blade' && p.inner && hash(p.x, p.y, 7) < 0.09) {
        const b = twinkle(p.x, p.y, 7, phase * 2);
        if (b > 0.8) return { color: this.spark };
        dt += 0.2 * b;
      }
      return { dt };
    },
  },

  // Machado de lâmina dupla, cabeça de nebulosa rosa e azul girando, fio azul gelo com reflexo que atravessa a lâmina.
  'machado-nebuloso': {
    outline: '#0c0816',
    spark: '#ffffff',
    palettes: {
      gem: ['#3a0f3f', '#a12f8a', '#ff6fc8', '#ffd6f0'],
      wood: ['#0f0b1f', '#211a3d', '#3a2d63', '#54448a'],
      band: ['#1c1830', '#4b4570', '#9a93c8', '#e6e2ff'],
      head: ['#2b0f3f', '#5a1f6e', '#8a2f8f', '#e05fb4', '#7fb8ff'],
      edge: ['#3b6fb0', '#7fb8ff', '#c4e2ff', '#ffffff'],
    },
    shape(s, t) {
      const a = Math.abs(t), ds = s - 23.5;
      if (Math.hypot(s - 1.2, t) < 1.7) return { m: 'gem', v: 0.55 };
      if (s > 30.5 && s < 34.5 && a < (34.5 - s) * 0.55 + 0.3) return { m: 'edge', v: 0.6 };
      if (Math.hypot(ds, t) < 2) return { m: 'gem', v: 0.6 };
      if (Math.abs(ds) < 2.4 && a < 1.9) return { m: 'band', v: 0.5 };
      const reach = 7.4 - 0.08 * ds * ds;
      if (a >= 1 && a <= reach && Math.abs(ds) <= 1.8 + 0.75 * (a - 1)) {
        return a > reach - 1.5 ? { m: 'edge', v: 0.5 } : { m: 'head', v: 0.5 };
      }
      return handle(s, a, 2, 31, [[8.5, 10.5], [15.5, 17.5]]);
    },
    fx(p, f, phase) {
      if (p.m === 'head') {
        // Nebulosa girando: o ruído anda em círculo e volta ao início no último quadro.
        const v = 0.15 + 0.75 * noise(p.s * 0.3 + 1.6 * Math.cos(phase), p.t * 0.4 + 1.6 * Math.sin(phase), 11);
        let dt = v - p.v;
        if (p.inner && hash(p.x, p.y, 5) < 0.07) {
          const b = twinkle(p.x, p.y, 5, phase * 3);
          if (b > 0.82) return { color: this.spark };
          dt += 0.2 * b;
        }
        return { dt };
      }
      if (p.m === 'edge') return { dt: band(p.s - 23.5, -10 + 20 * (f / FRAMES), 2, 0.4) };
      if (p.m === 'gem') return { dt: 0.15 * Math.sin(phase * 2) };
      return { dt: 0 };
    },
  },

  // Picareta com cabeça em arco de ouro, cristais azuis nas pontas e uma estrela no centro; um reflexo percorre o arco.
  'picareta-estelar': {
    outline: '#140d05',
    spark: '#ffffff',
    palettes: {
      gem: ['#0a2a3d', '#1f7fb0', '#5fd0ff', '#e0f8ff'],
      wood: ['#0b0e1f', '#1a1f3a', '#2e3763', '#47528a'],
      band: ['#3d2200', '#a8620a', '#ffb52e', '#ffe58a'],
      head: ['#3d2200', '#a8620a', '#ffb52e', '#ffe58a', '#fffbe6'],
      crystal: ['#0a2a3d', '#1f7fb0', '#5fd0ff', '#bff0ff', '#ffffff'],
      core: ['#0a2a3d', '#5fd0ff', '#e0f8ff', '#ffffff'],
    },
    shape(s, t) {
      const a = Math.abs(t);
      if (Math.hypot(s - 1.2, t) < 1.7) return { m: 'gem', v: 0.55 };
      if (Math.hypot(s - 29.4, t) < 1.25) return { m: 'core', v: 0.55 };
      const r = Math.hypot(s - 17, t), half = 1.9 * (1 - (a / 10.8) ** 2) + 0.45;
      if (a <= 10.8 && s > 17 && Math.abs(r - 12.4) <= half) {
        return a > 7.6 ? { m: 'crystal', v: 0.5 } : { m: 'head', v: 0.45 + 0.2 * noise(s * 0.5, t * 0.5, 9) };
      }
      return handle(s, a, 2, 28, [[7.5, 9.5], [18.5, 20.5]]);
    },
    fx(p, f, phase) {
      if (p.m === 'head' || p.m === 'crystal') {
        // Reflexo que vai de uma ponta à outra do arco.
        let dt = band(p.t, -14 + 28 * (f / FRAMES), 2.2, 0.35);
        if (p.m === 'crystal') {
          const b = twinkle(p.x, p.y, 13, phase * 2);
          if (b > 0.9 && hash(p.x, p.y, 13) < 0.35) return { color: this.spark };
          dt += 0.12 * b;
        }
        return { dt };
      }
      if (p.m === 'core') {
        const b = 0.5 + 0.5 * Math.sin(phase * 2);
        return Math.round(p.t / R2) === 0 && Math.abs(p.s - 29.4) < 0.8 && b > 0.6 ? { color: this.spark } : { dt: 0.25 * b - 0.05 };
      }
      return { dt: 0 };
    },
  },

  // Espada de fogo estelar: lâmina laranja com borda em chamas, guarda em estrela e ondas de luz saindo do núcleo.
  'lamina-supernova': {
    outline: '#170500',
    spark: '#fffbe6',
    palettes: {
      gem: ['#5a1a00', '#ff7a1a', '#ffd34d', '#fffbe6'],
      grip: ['#1a0505', '#3d0f0a', '#6b1f12', '#9a3a1e'],
      guard: ['#3d1a00', '#a8520a', '#ffb52e', '#ffe58a'],
      core: ['#ffb52e', '#ffe58a', '#fffbe6', '#ffffff'],
      blade: ['#3a0a00', '#8a1f05', '#e0500f', '#ff9a2e', '#ffe08a'],
      fuller: ['#ffb52e', '#ffe08a', '#fff6d6', '#ffffff'],
    },
    shape(s, t) {
      const a = Math.abs(t);
      if (Math.hypot(s - 1.4, t) < 1.9) return { m: 'gem', v: 0.55 };
      const grip = wrappedGrip(s, t, 2.2, 10.6); if (grip) return grip;
      if (Math.hypot(s - 12.6, t) < 2.2) return { m: 'core', v: 0.5 };
      if (a <= 6.8 && Math.abs(s - 12.6) <= 1.6 * (1 - a / 7.2) + 0.3) return { m: 'guard', v: 0.5 };
      if (s >= 13.8 && s <= 38) {
        // Borda em chamas: a largura muda de um pixel para o outro.
        let w = s < 16 ? 1.8 + (s - 13.8) * 0.3 : s < 31 ? 2.4 : 2.4 * (38 - s) / 7;
        if (s < 33 && hash(Math.round(s * 2), t > 0 ? 1 : 0, 21) < 0.35) w += 0.75;
        if (a <= w + 0.01) {
          if (a < 0.4 && s < 34) return { m: 'fuller', v: 0.5 };
          return { m: 'blade', v: 0.3 + 0.4 * noise(s * 0.5, t * 0.8, 23) };
        }
      }
      return null;
    },
    fx(p, f, phase) {
      let dt = 0;
      // Ondas de calor que saem do núcleo em direção à ponta.
      if (p.m === 'blade' || p.m === 'fuller') dt += 0.32 * Math.max(0, Math.sin(phase * 2 - p.s * 0.45));
      if (p.m === 'core' || p.m === 'gem') dt += 0.2 * Math.sin(phase * 2);
      if (p.m === 'guard') dt += 0.15 * Math.sin(phase * 2 - 1);
      if (p.m === 'blade' && p.inner && hash(p.x, p.y, 25) < 0.06) {
        const b = twinkle(p.x, p.y, 25, phase * 3);
        if (b > 0.85) return { color: this.spark };
      }
      return { dt };
    },
  },

  // Lâmina preta como o vazio, contorno roxo pulsando e um disco de acreção girando em volta de um buraco negro na guarda.
  'gume-buraco-negro': {
    outline: '#000000',
    spark: '#e9ccff',
    palettes: {
      gem: ['#120a1f', '#3a1a6b', '#8a4fff', '#e0ccff'],
      grip: ['#050308', '#0f0a16', '#1f1530', '#33244d'],
      void: ['#000000', '#050308', '#0d0815', '#1a1028'],
      disk: ['#3d0a00', '#a8320a', '#ff8a2e', '#ffd98a', '#ffffff'],
      blade: ['#020104', '#0a0612', '#160d24', '#261840', '#3d2a66'],
      rim: ['#3a1a6b', '#6b2fc4', '#b273ff', '#e9ccff'],
    },
    shape(s, t) {
      if (Math.hypot(s - 1.4, t) < 1.9) return { m: 'gem', v: 0.5 };
      const grip = wrappedGrip(s, t, 2.2, 10.4); if (grip) return grip;
      if (((s - 12.6) / 2.3) ** 2 + (t / 7.2) ** 2 <= 1) return Math.hypot(s - 12.6, t) < 1.8 ? { m: 'void', v: 0.3 } : { m: 'disk', v: 0.5 };
      if (s >= 14.6 && s <= 37.8) {
        const w = s < 30 ? 2.2 : 2.2 * (37.8 - s) / 7.8;
        if (Math.abs(t) <= w + 0.01) return { m: 'blade', v: 0.35 + 0.3 * noise(s * 0.4, t * 0.6, 27) };
      }
      return null;
    },
    fx(p, f, phase) {
      if (p.m === 'disk') {
        // Disco girando: listras claras correm em volta do buraco negro.
        const ang = Math.atan2(p.t / 7.2, (p.s - 12.6) / 2.3);
        return { dt: 0.35 * Math.sin(ang * 2 + phase) };
      }
      if (p.m === 'blade') {
        if (p.lit || p.shade) return { palette: 'rim', dt: 0.15 * Math.sin(phase * 2 - p.s * 0.3) };
        if (hash(p.x, p.y, 29) < 0.05) {
          const b = twinkle(p.x, p.y, 29, phase * 2);
          if (b > 0.88) return { color: this.spark };
        }
      }
      if (p.m === 'gem') return { dt: 0.15 * Math.sin(phase * 2) };
      return { dt: 0 };
    },
  },

  // Sabre curvo de aurora boreal: ondas verdes, ciano e violeta correm pela lâmina; guarda em lua crescente.
  'sabre-aurora': {
    outline: '#03120d',
    spark: '#e0fff6',
    palettes: {
      gem: ['#06302a', '#12a08a', '#5ff0d0', '#e0fff6'],
      grip: ['#05141a', '#0c2a33', '#164552', '#2a6675'],
      guard: ['#0c2a33', '#2a6675', '#7fd8e0', '#e0fbff'],
      blade: ['#04261c', '#0f7a55', '#2ee6a0', '#7ff7ff', '#d6b8ff'],
    },
    shape(s, t) {
      if (Math.hypot(s - 1.4, t) < 1.8) return { m: 'gem', v: 0.55 };
      const grip = wrappedGrip(s, t, 2.2, 11); if (grip) return grip;
      if (Math.hypot(s - 12.4, t) < 1.3) return { m: 'gem', v: 0.6 };
      if (((s - 12.4) / 1.3) ** 2 + (t / 4.4) ** 2 <= 1 && ((s - 11.3) / 1.3) ** 2 + (t / 3.7) ** 2 > 1) return { m: 'guard', v: 0.5 };
      if (s >= 13.2 && s <= 35) {
        const tc = -0.0095 * (s - 13) ** 2, w = s < 29 ? 1.6 : 1.6 * (35 - s) / 6;
        if (Math.abs(t - tc) <= w + 0.01) return { m: 'blade', v: 0.5, tc };
      }
      return null;
    },
    fx(p, f, phase) {
      if (p.m === 'blade') {
        const v = 0.5 + 0.38 * Math.sin(p.s * 0.35 + (p.t - p.tc) * 0.9 - phase);
        if (p.inner && hash(p.x, p.y, 31) < 0.05 && twinkle(p.x, p.y, 31, phase * 2) > 0.85) return { color: this.spark };
        return { dt: v - p.v };
      }
      if (p.m === 'gem') return { dt: 0.15 * Math.sin(phase * 2) };
      return { dt: 0 };
    },
  },

  // Lâmina negra com fio dourado e um eclipse na guarda: sol negro com coroa de raios que giram.
  'espada-eclipse': {
    outline: '#000000',
    spark: '#fff6c2',
    palettes: {
      gem: ['#3d2200', '#c27a10', '#ffd34d', '#fff6c2'],
      grip: ['#08070a', '#17141c', '#2a2530', '#403a48'],
      void: ['#000000', '#060508', '#0e0c12', '#16131c'],
      corona: ['#5a1a00', '#c2500f', '#ffb52e', '#ffe58a', '#ffffff'],
      blade: ['#050407', '#0f0d13', '#1d1a24', '#2e2a38'],
      rim: ['#5a3a00', '#c28a10', '#ffd34d', '#fff6c2'],
    },
    shape(s, t) {
      if (Math.hypot(s - 1.4, t) < 1.8) return { m: 'gem', v: 0.55 };
      const grip = wrappedGrip(s, t, 2.2, 9.6); if (grip) return grip;
      const r = Math.hypot(s - 12.8, t), ang = Math.atan2(t, s - 12.8);
      if (r < 2.4) return { m: 'void', v: 0.3 };
      if (r < 3.7 + 1.1 * Math.max(0, Math.cos(ang * 4))) return { m: 'corona', v: 0.5, ang };
      if (s >= 15.5 && s <= 37.8) {
        const w = s < 30 ? 2 : 2 * (37.8 - s) / 7.8;
        if (Math.abs(t) <= w + 0.01) return { m: 'blade', v: 0.4 };
      }
      return null;
    },
    fx(p, f, phase) {
      if (p.m === 'corona') return { dt: 0.35 * Math.sin(p.ang * 4 - phase) };
      if (p.m === 'blade') {
        if (p.lit || p.shade) return { palette: 'rim', dt: band(p.s, 12 + 30 * (f / FRAMES), 2.5, 0.35) - 0.1 };
        if (hash(p.x, p.y, 33) < 0.05) return { palette: 'rim', dt: 0.3 * twinkle(p.x, p.y, 33, phase * 2) - 0.3 };
      }
      if (p.m === 'gem') return { dt: 0.15 * Math.sin(phase * 2) };
      return { dt: 0 };
    },
  },

  // Machado de rocha de meteoro com rachaduras de lava pulsando e brasas acendendo na pedra.
  'machado-meteoro': {
    outline: '#0a0402',
    spark: '#ffd04d',
    palettes: {
      wood: ['#0a0605', '#1f1410', '#3a2820', '#54402f'],
      band: ['#1a1010', '#3d2a22', '#6b5040', '#9a7a60'],
      rock: ['#120c0a', '#2a1e1a', '#45342c', '#62504a', '#7d6a60'],
      lava: ['#5a0f00', '#c2300a', '#ff7a1a', '#ffd04d', '#fff2c2'],
    },
    shape(s, t) {
      const a = Math.abs(t), ds = s - 24, tt = -t;
      if (Math.hypot(s - 1.2, t) < 1.8) return { m: 'rock', v: 0.5 };
      if (s > 31 && s < 33.6 && a < 1.6) return { m: 'rock', v: 0.5 };
      const reach = 9 - 0.09 * ds * ds;
      const bit = tt >= 0.8 && tt <= reach && Math.abs(ds) <= 2.4 + 0.65 * (tt - 0.8);
      const spike = t > 0.8 && t < 4.5 && Math.abs(ds) < 1.6 * (1 - (t - 0.8) / 3.7) + 0.2;
      if (bit || spike || (Math.abs(ds) < 2.6 && a < 1.9)) {
        if (bit && tt > reach - 1.2) return { m: 'lava', v: 0.55 };
        if (cracks(s * 0.35, t * 0.35, 31, 0.08) > 0.3) return { m: 'lava', v: 0.45 };
        return { m: 'rock', v: 0.25 + 0.4 * noise(s * 0.5, t * 0.5, 33) };
      }
      return handle(s, a, 2, 31.5, [[9, 10.8], [17, 18.8]]);
    },
    fx(p, f, phase) {
      if (p.m === 'lava') return { dt: 0.3 * Math.sin(phase * 2 - (p.s + p.t) * 0.5) };
      if (p.m === 'rock' && p.inner && hash(p.x, p.y, 35) < 0.06) {
        const b = twinkle(p.x, p.y, 35, phase * 2);
        if (b > 0.7) return { palette: 'lava', dt: (b - 0.7) * 1.5 };
      }
      return { dt: 0 };
    },
  },

  // Machado barbado de gelo de Europa: lâmina azul com rachaduras que brilham, fio branco e cristais no topo.
  'machado-europa': {
    outline: '#041020',
    spark: '#ffffff',
    palettes: {
      wood: ['#060d1a', '#0f1f36', '#1c3352', '#2e4d73'],
      band: ['#1f5f9a', '#5fb0e8', '#bfe8ff', '#ffffff'],
      ice: ['#0a2a4a', '#1f5f9a', '#5fb0e8', '#a8dcff', '#e6f6ff'],
      edge: ['#5fb0e8', '#bfe8ff', '#ffffff', '#ffffff'],
    },
    shape(s, t) {
      const a = Math.abs(t), ds = s - 24, tt = -t;
      if (Math.hypot(s - 1.2, t) < 1.7) return { m: 'ice', v: 0.6 };
      if (s > 30.5 && s < 34.6 && a < (34.6 - s) * 0.5 + 0.3) return { m: 'edge', v: 0.5 };
      const reach = 8.4 - 0.06 * (ds + 1.5) ** 2;
      if (tt >= 0.8 && tt <= reach && ds <= 2.2 + 0.3 * tt && ds >= -(2.2 + 0.9 * tt)) {
        if (tt > reach - 1.3) return { m: 'edge', v: 0.45 };
        return { m: 'ice', v: 0.3 + 0.35 * noise(s * 0.45, t * 0.45, 37), crack: cracks(s * 0.4, t * 0.4, 39, 0.07) > 0.35 };
      }
      if (Math.abs(ds) < 2.4 && a < 1.9) return { m: 'band', v: 0.45 };
      return handle(s, a, 2, 31, [[8.5, 10.3], [16, 17.8]]);
    },
    fx(p, f, phase) {
      if (p.m === 'ice') {
        let dt = p.crack ? 0.35 : 0;
        dt += band(p.s - 24, -10 + 20 * (f / FRAMES), 2.2, 0.3);
        if (p.inner && hash(p.x, p.y, 41) < 0.06 && twinkle(p.x, p.y, 41, phase * 2) > 0.85) return { color: this.spark };
        return { dt };
      }
      if (p.m === 'edge') return { dt: band(p.s - 24, -10 + 20 * (f / FRAMES), 2.2, 0.3) };
      return { dt: 0 };
    },
  },

  // Picareta de asteroide: rocha cinza com crateras e minérios coloridos que piscam dentro da pedra.
  'picareta-asteroide': {
    outline: '#060608',
    ores: ['#5fe8ff', '#ffd34d', '#3dff8a', '#c77dff'],
    palettes: {
      wood: ['#0d0d10', '#1d1d22', '#2f2f37', '#45454f'],
      band: ['#2a2a30', '#55555f', '#8a8a96', '#c8c8d4'],
      rock: ['#141418', '#2a2a31', '#45454e', '#65656f', '#8c8c98'],
    },
    shape(s, t, cx, cy) {
      const a = Math.abs(t);
      if (Math.hypot(s - 1.2, t) < 1.8) return { m: 'rock', v: 0.5 };
      const r = Math.hypot(s - 16, t), half = 2.3 * (1 - 0.5 * (a / 11) ** 2);
      if (a <= 10.5 && s > 16 && Math.abs(r - 13) <= half) {
        const crater = noise(s * 0.6, t * 0.6, 43);
        if (hash(Math.floor(cx), Math.floor(cy), 45) < 0.11) return { m: 'ore', v: 0.5 };
        return { m: 'rock', v: crater < 0.32 ? 0.15 : 0.35 + 0.35 * crater };
      }
      return handle(s, a, 2, 28.5, [[7.5, 9.3], [18.5, 20.3]]);
    },
    fx(p, f, phase) {
      if (p.m === 'ore') {
        const ore = this.ores[Math.floor(hash(p.x, p.y, 47) * this.ores.length)];
        const b = twinkle(p.x, p.y, 47, phase * 2);
        return { rgb: lerp(hex('#2a2a31'), hex(ore), 0.35 + 0.65 * b) };
      }
      return { dt: 0 };
    },
  },

  // Picareta de quasar: cabeça azul escura com núcleo branco no topo e jatos de energia pulsando nas pontas.
  'picareta-quasar': {
    outline: '#04031a',
    palettes: {
      wood: ['#07061a', '#120f33', '#221d55', '#363080'],
      band: ['#1f3fb0', '#5f8fff', '#bfd8ff', '#ffffff'],
      head: ['#0a0820', '#1a1650', '#2e2a80', '#4a46b8', '#7a78e8'],
      core: ['#5f8fff', '#bfd8ff', '#ffffff', '#ffffff'],
      jet: ['#1f3fb0', '#5f8fff', '#bfd8ff', '#ffffff'],
    },
    shape(s, t) {
      const a = Math.abs(t);
      if (Math.hypot(s - 1.2, t) < 1.7) return { m: 'band', v: 0.5 };
      if (Math.hypot(s - 28.8, t) < 1.8) return { m: 'core', v: 0.5 };
      const r = Math.hypot(s - 17, t);
      if (s > 17 && a <= 9 && Math.abs(r - 12) <= 1.7 * (1 - (a / 10) ** 2) + 0.4) return { m: 'head', v: 0.4 + 0.3 * noise(s * 0.5, t * 0.5, 49) };
      if (s > 17 && a > 9 && a <= 12.2 && Math.abs(r - 12) <= 0.6) return { m: 'jet', v: 0.5, a };
      return handle(s, a, 2, 28, [[7.5, 9.3], [18.5, 20.3]]);
    },
    fx(p, f, phase) {
      if (p.m === 'jet') return { dt: 0.45 * Math.max(0, Math.sin(phase * 2 - p.a * 1.2)) - 0.15 };
      if (p.m === 'core') return { dt: 0.2 * Math.sin(phase * 4) };
      if (p.m === 'head') {
        // Matéria girando em volta do núcleo.
        const v = 0.25 + 0.55 * noise(p.s * 0.35 + 1.4 * Math.cos(phase), p.t * 0.35 + 1.4 * Math.sin(phase), 51);
        return { dt: v - p.v };
      }
      return { dt: 0 };
    },
  },

  // Arco de constelação: estrelas nos braços ligadas por linhas que acendem em sequência, corda de luz e flecha estelar.
  'arco-constelacao': {
    outline: '#03040f',
    parent: 'minecraft:item/bow',
    bow: true,
    // Parado e puxando: ponto em que a corda é puxada (null = corda reta).
    variants: [
      { name: '', pull: null },
      { name: 'pulling_0', pull: 17.5 },
      { name: 'pulling_1', pull: 19.5 },
      { name: 'pulling_2', pull: 21.5 },
    ],
    palettes: {
      limb: ['#070a1f', '#121a3d', '#1f2d66', '#33479a', '#6b85e0'],
      grip: ['#1a0f3d', '#3a2a80', '#6b5fd0', '#a89aff'],
      node: ['#3a5fd0', '#8fb0ff', '#e0ebff', '#ffffff'],
      string: ['#3a7fd0', '#7fd0ff', '#d6f3ff', '#ffffff'],
      arrow: ['#2a2f55', '#4a5288', '#7a84c0', '#b0b8e8'],
      head: ['#3a5fd0', '#8fb0ff', '#e0ebff', '#ffffff'],
      fletch: ['#3a1a6b', '#6b2fc4', '#b273ff', '#e9ccff'],
    },
    shape(s, t, cx, cy, variant) {
      const C = 26, R = 22.5, A = [26, 3.8], B = [3.8, 26];
      const pull = variant.pull;
      if (pull !== null) {
        const P = [pull, pull], T = [pull - 14, pull - 14];
        if (Math.hypot(cx - T[0], cy - T[1]) < 1.3 || segDist(cx, cy, T[0] - 1.8, T[1] + 0.6, T[0] + 0.6, T[1] - 1.8) < 0.6) return { m: 'head', v: 0.6 };
        if (segDist(cx, cy, P[0] - 2.5, P[1] - 2.5, P[0], P[1]) < 1.3) return { m: 'fletch', v: 0.5 };
        if (segDist(cx, cy, P[0], P[1], T[0], T[1]) < 0.6) return { m: 'arrow', v: 0.5 };
      }
      let ang = Math.atan2(cy - C, cx - C);
      if (ang > 0) ang -= TAU;
      const u = (ang + Math.PI / 2) / (-Math.PI / 2), d = Math.hypot(cx - C, cy - C);
      if (u >= -0.02 && u <= 1.02) {
        for (const nu of [0.12, 0.3, 0.7, 0.88]) {
          const na = -Math.PI / 2 - nu * Math.PI / 2;
          if (Math.hypot(cx - C - R * Math.cos(na), cy - C - R * Math.sin(na)) < 1.6) return { m: 'node', v: 0.55, u: nu };
        }
        const halfw = 0.6 + 1.0 * Math.sin(Math.max(0, Math.min(1, u)) * Math.PI);
        if (u > 0.42 && u < 0.58 && Math.abs(d - R) <= halfw + 0.45) return { m: 'grip', v: 0.5, u };
        if (Math.abs(d - R) <= halfw) return { m: 'limb', v: 0.35, u };
      }
      const string = pull === null ? segDist(cx, cy, A[0], A[1], B[0], B[1])
        : Math.min(segDist(cx, cy, A[0], A[1], pull, pull), segDist(cx, cy, pull, pull, B[0], B[1]));
      if (string < 0.55) return { m: 'string', v: 0.45 };
      return null;
    },
    fx(p, f, phase) {
      // As linhas entre as estrelas acendem do topo para baixo.
      if (p.m === 'limb') return { dt: band(p.u, -0.2 + 1.4 * (f / FRAMES), 0.14, 0.45) };
      if (p.m === 'node') return { dt: 0.25 * Math.sin(phase * 2 + p.u * 9) };
      if (p.m === 'string') return { dt: 0.2 * Math.sin(phase * 2 - (p.x + p.y) * 0.3) };
      if (p.m === 'head') return { dt: 0.2 * Math.sin(phase * 2) };
      return { dt: 0 };
    },
  },

  // Maça de pulsar: esfera de nêutrons com espinhos, um anel com um ponto de luz girando e um feixe que pisca no topo.
  'maca-pulsar': {
    outline: '#03030f',
    parent: 'minecraft:item/handheld_mace',
    palettes: {
      wood: ['#07061a', '#14112e', '#241f4d', '#383070'],
      band: ['#2a6675', '#5fd0e0', '#bff6ff', '#ffffff'],
      head: ['#0a2a3d', '#1f6f9a', '#5fc8f0', '#bff0ff', '#ffffff'],
      spike: ['#1a1a3d', '#3a3a80', '#7a7ad0', '#c0c0ff'],
      ring: ['#3a1a6b', '#8a4fff', '#c9a0ff', '#ffffff'],
      beam: ['#1f3f6b', '#5fc8f0', '#bff0ff', '#ffffff'],
    },
    shape(s, t) {
      const a = Math.abs(t), ds = s - 27.2, r = Math.hypot(ds, t), ang = Math.atan2(t, ds);
      if (Math.hypot(s - 1.2, t) < 1.7) return { m: 'band', v: 0.5 };
      if (r < 3.6) return { m: 'head', v: 0.35 + 0.3 * noise(s * 0.7, t * 0.7, 53) };
      if (r < 5.8) {
        for (const dir of [0, Math.PI / 4, -Math.PI / 4, Math.PI / 2, -Math.PI / 2]) {
          if (angDiff(ang, dir) < 0.42 * (5.8 - r) / 2.2) return { m: 'spike', v: 0.5 };
        }
      }
      const e = (ds / 2.2) ** 2 + (t / 6.6) ** 2;
      if (e >= 0.7 && e <= 1.05) return { m: 'ring', v: 0.4, ang: Math.atan2(t / 6.6, ds / 2.2) };
      if (s > 32.6 && s < 35.6 && a < 0.6) return { m: 'beam', v: 0.5 };
      return handle(s, a, 2, 24, [[7, 8.8], [15, 16.8], [22, 24]]);
    },
    fx(p, f, phase) {
      if (p.m === 'ring') return angDiff(p.ang, phase) < 0.55 ? { color: '#ffffff' } : { dt: 0.15 * Math.cos(p.ang - phase) };
      if (p.m === 'beam') return { dt: 0.55 * Math.max(0, Math.sin(phase * 2)) ** 3 - 0.25 };
      if (p.m === 'head') return { dt: 0.15 * Math.sin(phase * 4) };
      return { dt: 0 };
    },
  },
};

// ---------- armas dos VIPs ----------
// Espada e machado de cada VIP, na cor do tema (as mesmas da armadura vip-* de gerar-armaduras.mjs). Não são vendidas na
// /eterloja e são diferentes das skins da loja. Ficam em orbit:vip/<vip>-<arma> (pasta vip, junto das coroas), e o
// OrbitCosmetics aplica com /visualvip.
// Guarda da espada por VIP: crescent (lua), star (estrela de 4 pontas), wing (asas para trás), crystal (losango de
// cristal), gem (oval com esmeralda) e crown (coroa com pontas).
// Arma especial (special): arco (Quasar e Blazar), maca (Hypernova) e cajado (Astral, no tridente). O Oblivion (great)
// tem a espada maior: lâmina mais larga e o modelo 25% maior na mão. Os escudos ficam em gerar-escudos.mjs.
const VIP_THEMES = {
  eclipse: {
    outline: '#0a0002', spark: '#ffd0d5', guard: 'crescent',
    palettes: {
      gem: ['#3d0008', '#8a0014', '#e0142e', '#ff9aa5'], grip: ['#050506', '#121218', '#22222c', '#3a3a48'],
      guard: ['#060608', '#1c1c24', '#3a3a48', '#6a6a80'], blade: ['#060608', '#14141a', '#26262f', '#40404e', '#60607a'],
      glow: ['#5c000e', '#e0142e', '#ff6b7a', '#ffd0d5'], wood: ['#050506', '#121218', '#22222c', '#3a3a48'], band: ['#3d0008', '#8a0014', '#e0142e', '#ff6b7a'],
    },
  },
  astral: {
    outline: '#0c0418', spark: '#fff6c2', guard: 'star', stars: true, special: 'cajado',
    palettes: {
      gem: ['#3a2400', '#b07a10', '#f0c030', '#fff0a0'], grip: ['#14052b', '#2a0f50', '#3d0f73', '#5a2aa0'],
      guard: ['#5a3a00', '#b07a10', '#f0c030', '#fff0a0'], blade: ['#14052b', '#3d0f73', '#6b2fc4', '#a86bff', '#e0ccff'],
      glow: ['#b07a10', '#f0c030', '#fff0a0', '#ffffff'], wood: ['#14052b', '#2a0f50', '#3d0f73', '#5a2aa0'], band: ['#5a3a00', '#b07a10', '#f0c030', '#fff0a0'],
    },
  },
  quasar: {
    outline: '#020a0c', spark: '#e6fdff', guard: 'wing', cracks: true, special: 'arco',
    palettes: {
      gem: ['#003a4a', '#00809a', '#25d0f0', '#b8f6ff'], grip: ['#0b1418', '#17262c', '#243a42', '#36525c'],
      guard: ['#0b1418', '#243a42', '#36525c', '#6a8a96'], blade: ['#0b1418', '#17262c', '#243a42', '#36525c', '#5a7a86'],
      glow: ['#00809a', '#25d0f0', '#b8f6ff', '#ffffff'], wood: ['#0b1418', '#17262c', '#243a42', '#36525c'], band: ['#003a4a', '#00809a', '#25d0f0', '#b8f6ff'],
    },
  },
  blazar: {
    outline: '#1a000c', spark: '#ffffff', guard: 'crystal', cracks: true, special: 'arco',
    palettes: {
      gem: ['#4a0028', '#a3105a', '#ff3d9a', '#ffc2e2'], grip: ['#2a0018', '#4a0a2c', '#6e1240', '#93205a'],
      guard: ['#4a0028', '#a3105a', '#ff3d9a', '#ffc2e2'], blade: ['#3a0620', '#6e1240', '#b02a6e', '#e05a9e', '#ffb0d6'],
      glow: ['#ff3d9a', '#ff8cc6', '#ffe6f3', '#ffffff'], wood: ['#2a0018', '#4a0a2c', '#6e1240', '#93205a'], band: ['#4a0028', '#a3105a', '#ff3d9a', '#ffc2e2'],
    },
  },
  hypernova: {
    outline: '#010603', spark: '#d6ffe4', guard: 'gem', special: 'maca',
    palettes: {
      gem: ['#00401a', '#00a040', '#3dff8a', '#c8ffdc'], grip: ['#010d06', '#03200f', '#073a1c', '#0f5c2e'],
      guard: ['#03200f', '#0f5c2e', '#1f8a48', '#4fd07a'], blade: ['#03140a', '#0a2a14', '#14401f', '#205a2e', '#3f9a5c'],
      glow: ['#00a040', '#3dff8a', '#a8ffc8', '#ffffff'], wood: ['#010d06', '#03200f', '#073a1c', '#0f5c2e'], band: ['#03200f', '#0f5c2e', '#1f8a48', '#4fd07a'],
    },
  },
  oblivion: {
    outline: '#1a0e00', spark: '#ffffff', guard: 'crown', double: true, great: true,
    palettes: {
      gem: ['#1a0633', '#6b2fc4', '#b273ff', '#e9ccff'], grip: ['#1a0633', '#2e0f5c', '#4a1a8a', '#6b2fc4'],
      guard: ['#4a2a00', '#9a6a08', '#e0a815', '#ffe066', '#fff6c2'], blade: ['#4a2a00', '#9a6a08', '#e0a815', '#ffe066', '#fff6c2'],
      glow: ['#3d0f73', '#6b2fc4', '#b273ff', '#e9ccff'], wood: ['#1a0633', '#2e0f5c', '#4a1a8a', '#6b2fc4'], band: ['#4a2a00', '#9a6a08', '#e0a815', '#ffe066'],
    },
  },
};

function vipGuard(style, s, t) {
  const ds = s - 12, a = Math.abs(t), r = Math.hypot(ds, t), ang = Math.atan2(t, ds);
  switch (style) {
    case 'crescent': return r < 4.6 && Math.hypot(ds - 1.8, t) > 3.6;
    case 'star': return r < 1.8 + 4.6 * Math.max(0, Math.cos(ang * 2)) ** 8 || r < 1.8 + 4.6 * Math.max(0, Math.cos(ang * 2 + Math.PI)) ** 8 || r < 2.4;
    case 'wing': return ((ds + 0.45 * a) / 1.2) ** 2 + (t / 6.4) ** 2 <= 1;
    case 'crystal': return Math.abs(ds) / 2.2 + a / 6.2 < 1;
    case 'gem': return (ds / 1.8) ** 2 + (t / 5.6) ** 2 <= 1;
    case 'crown': return (ds / 1.3) ** 2 + (t / 6.2) ** 2 <= 1 || (a > 3.2 && a < 6.2 && ds > 0 && ds < 3 - Math.abs(a - 4.7) * 1.6);
    default: return false;
  }
}

// Pose da espada grande: a mesma do item/handheld vanilla, 25% maior.
const GREAT_DISPLAY = {
  thirdperson_righthand: { rotation: [0, -90, 55], translation: [0, 5.5, 0.5], scale: [1.06, 1.06, 1.06] },
  thirdperson_lefthand: { rotation: [0, 90, -55], translation: [0, 5.5, 0.5], scale: [1.06, 1.06, 1.06] },
  firstperson_righthand: { rotation: [0, -90, 25], translation: [1.13, 4.2, 1.13], scale: [0.85, 0.85, 0.85] },
  firstperson_lefthand: { rotation: [0, 90, -25], translation: [1.13, 4.2, 1.13], scale: [0.85, 0.85, 0.85] },
};

function vipSword(theme) {
  return {
    outline: theme.outline, spark: theme.spark, palettes: theme.palettes, display: theme.great ? GREAT_DISPLAY : undefined,
    shape(s, t) {
      const a = Math.abs(t);
      if (Math.hypot(s - 1.4, t) < 1.8) return { m: 'gem', v: 0.55 };
      const grip = wrappedGrip(s, t, 2.2, 10.4); if (grip) return grip;
      if (Math.hypot(s - 12, t) < 1.5) return { m: 'gem', v: 0.65 };
      if (vipGuard(theme.guard, s, t)) return { m: 'guard', v: 0.5 };
      if (s >= 13.2 && s <= 37.8) {
        const bw = theme.great ? 3.1 : 2.3, w = s < 30 ? bw : bw * (37.8 - s) / 7.8;
        if (a <= w + 0.01) {
          if (a < 0.5 && s > 14 && s < 33) return { m: 'glow', v: 0.45 };
          if (theme.cracks && cracks(s * 0.4, t * 0.6, 151, 0.07) > 0.35) return { m: 'glow', v: 0.35 };
          return { m: 'blade', v: 0.3 + 0.4 * noise(s * 0.4, t * 0.6, 152) };
        }
      }
      return null;
    },
    fx(p, f, phase) { return vipFx(this, theme, p, f, phase); },
  };
}

function vipAxe(theme) {
  return {
    outline: theme.outline, spark: theme.spark, palettes: theme.palettes,
    shape(s, t) {
      const a = Math.abs(t), ds = s - 24, tt = -t;
      if (Math.hypot(s - 1.2, t) < 1.7) return { m: 'gem', v: 0.55 };
      if (Math.hypot(ds, t) < 1.6) return { m: 'gem', v: 0.65 };
      if (Math.abs(ds) < 2.6 && a < 1.9) return { m: 'guard', v: 0.5 };
      // Lâmina principal (para cima e à esquerda) e, no Oblivion, uma segunda lâmina do outro lado.
      const bit = (u) => { const reach = 8.6 - 0.085 * ds * ds; return u >= 1 && u <= reach && Math.abs(ds) <= 2.2 + 0.75 * (u - 1) ? (u > reach - 1.4 ? 'edge' : 'head') : null; };
      const b1 = bit(tt);
      if (b1) return { m: b1 === 'edge' ? 'glow' : (theme.cracks && cracks(s * 0.4, t * 0.4, 153, 0.08) > 0.35 ? 'glow' : 'blade'), v: b1 === 'edge' ? 0.5 : 0.25 + 0.4 * noise(s * 0.5, t * 0.5, 154) };
      const b2 = theme.double ? bit(t) : null;
      if (b2) return { m: b2 === 'edge' ? 'glow' : 'blade', v: b2 === 'edge' ? 0.5 : 0.3 };
      // Espigão de trás nos machados de uma lâmina só.
      if (!theme.double && t > 1 && t < 4.6 && Math.abs(ds) < 1.5 * (1 - (t - 1) / 3.6) + 0.2) return { m: 'guard', v: 0.45 };
      if (s > 30.6 && s < 33.8 && a < (33.8 - s) * 0.5 + 0.4) return { m: 'gem', v: 0.6 };
      return handle(s, a, 2, 31, [[8.5, 10.5], [15.5, 17.5]]);
    },
    fx(p, f, phase) { return vipFx(this, theme, p, f, phase); },
  };
}

function vipBow(theme) {
  return {
    outline: theme.outline, spark: theme.spark, palettes: theme.palettes, parent: 'minecraft:item/bow', bow: true,
    variants: [{ name: '', pull: null }, { name: 'pulling_0', pull: 17.5 }, { name: 'pulling_1', pull: 19.5 }, { name: 'pulling_2', pull: 21.5 }],
    shape(s, t, cx, cy, variant) {
      const C = 26, R = 22.5, A = [26, 3.8], B = [3.8, 26], pull = variant.pull;
      if (pull !== null) {
        const P = [pull, pull], T = [pull - 14, pull - 14];
        if (Math.hypot(cx - T[0], cy - T[1]) < 1.3 || segDist(cx, cy, T[0] - 1.8, T[1] + 0.6, T[0] + 0.6, T[1] - 1.8) < 0.6) return { m: 'glow', v: 0.6, s };
        if (segDist(cx, cy, P[0] - 2.5, P[1] - 2.5, P[0], P[1]) < 1.3) return { m: 'gem', v: 0.5 };
        if (segDist(cx, cy, P[0], P[1], T[0], T[1]) < 0.6) return { m: 'wood', v: 0.6 };
      }
      let ang = Math.atan2(cy - C, cx - C);
      if (ang > 0) ang -= TAU;
      const u = (ang + Math.PI / 2) / (-Math.PI / 2), d = Math.hypot(cx - C, cy - C);
      if (u >= -0.02 && u <= 1.02) {
        // Pontas com cristal e o meio com gema, na cor do VIP.
        for (const nu of [0.04, 0.96]) { const na = -Math.PI / 2 - nu * Math.PI / 2; if (Math.hypot(cx - C - R * Math.cos(na), cy - C - R * Math.sin(na)) < 1.8) return { m: 'gem', v: 0.6 }; }
        const halfw = 0.7 + 1.1 * Math.sin(Math.max(0, Math.min(1, u)) * Math.PI);
        if (u > 0.42 && u < 0.58 && Math.abs(d - R) <= halfw + 0.45) return { m: u > 0.47 && u < 0.53 ? 'gem' : 'grip', v: 0.5 };
        if (Math.abs(d - R) <= halfw) return theme.cracks && cracks(cx * 0.3, cy * 0.3, 157, 0.09) > 0.4 ? { m: 'glow', v: 0.45, s: u * 30 } : { m: 'blade', v: 0.35 + 0.3 * Math.abs(d - R) / 2 };
      }
      const string = pull === null ? segDist(cx, cy, A[0], A[1], B[0], B[1]) : Math.min(segDist(cx, cy, A[0], A[1], pull, pull), segDist(cx, cy, pull, pull, B[0], B[1]));
      if (string < 0.55) return { m: 'glow', v: 0.55, s: cx + cy };
      return null;
    },
    fx(p, f, phase) { return vipFx(this, theme, p, f, phase); },
  };
}

function vipMace(theme) {
  return {
    outline: theme.outline, spark: theme.spark, palettes: theme.palettes, parent: 'minecraft:item/handheld_mace',
    shape(s, t) {
      const a = Math.abs(t), ds = s - 27, r = Math.hypot(ds, t), ang = Math.atan2(t, ds);
      if (Math.hypot(s - 1.2, t) < 1.7) return { m: 'gem', v: 0.55 };
      // Cabeça: esmeralda lapidada no centro, coroa de placas e espinhos.
      if (r < 2.2) return { m: 'glow', v: 0.55 };
      if (r < 4) return { m: 'guard', v: 0.45 + 0.2 * Math.cos(ang * 6) };
      if (r < 6.4) for (const dir of [0, Math.PI / 4, -Math.PI / 4, Math.PI / 2, -Math.PI / 2, 3 * Math.PI / 4, -3 * Math.PI / 4]) {
        if (angDiff(ang, dir) < 0.45 * (6.4 - r) / 2.4) return { m: angDiff(ang, dir) < 0.12 ? 'glow' : 'blade', v: 0.5, s };
      }
      return handle(s, a, 2, 23, [[7, 8.8], [14, 15.8], [21, 23]]);
    },
    fx(p, f, phase) { return vipFx(this, theme, p, f, phase); },
  };
}

// Cajado do Astral (tridente): haste longa com anéis dourados e, no topo, lua crescente envolvendo uma estrela.
// Este desenho plano é só o ícone (inventário, chão, moldura); na mão e no voo o cajado é o modelo 3D de gerar-escudos.mjs.
function vipStaff(theme) {
  return {
    outline: theme.outline, spark: theme.spark, palettes: theme.palettes, parent: 'minecraft:item/generated', trident: true,
    shape(s, t) {
      const a = Math.abs(t), ds = s - 31.5, r = Math.hypot(ds, t), ang = Math.atan2(t, ds);
      if (Math.hypot(s - 1.2, t) < 1.6) return { m: 'gem', v: 0.55 };
      if (r < 1.6 + 2.2 * Math.max(0, Math.cos(ang * 2)) ** 6 || r < 1.6 + 2.2 * Math.max(0, Math.cos(ang * 2 + Math.PI)) ** 6) return { m: 'glow', v: 0.6 };
      if (r < 5.6 && r > 4.4 && Math.hypot(ds + 2.2, t) > 4.6) return { m: 'guard', v: 0.6 };
      if (s > 24 && s < 26.4 && a < 2.2) return { m: 'guard', v: 0.5 };
      return handle(s, a, 2, 26, [[8, 9.6], [15, 16.6], [21, 22.6]], 1.1);
    },
    fx(p, f, phase) {
      if (p.m === 'glow') return { dt: 0.25 * Math.sin(phase * 2) + (hash(p.x, p.y, 159) < 0.2 ? 0.2 : 0) };
      return vipFx(this, theme, p, f, phase);
    },
  };
}

function vipFx(def, theme, p, f, phase) {
  // Brilho que corre pelo fio e pelo centro da lâmina e volta ao começo no último quadro.
  if (p.m === 'glow') return { dt: 0.25 * Math.sin(phase * 2 - p.s * 0.35) };
  if (p.m === 'blade') {
    if (theme.stars && p.inner && hash(p.x, p.y, 155) < 0.08) {
      const b = twinkle(p.x, p.y, 155, phase * 2);
      if (b > 0.8) return { color: def.spark };
      return { dt: 0.25 * b };
    }
    if (p.lit) return { dt: band(p.s, 8 + 32 * (f / FRAMES), 3, 0.35) };
  }
  if (p.m === 'gem') return { dt: 0.15 * Math.sin(phase * 2) };
  return { dt: 0 };
}

for (const [vip, theme] of Object.entries(VIP_THEMES)) {
  SKINS[`vip-${vip}-espada`] = vipSword(theme);
  SKINS[`vip-${vip}-machado`] = vipAxe(theme);
  if (theme.special === 'arco') SKINS[`vip-${vip}-arco`] = vipBow(theme);
  if (theme.special === 'maca') SKINS[`vip-${vip}-maca`] = vipMace(theme);
  if (theme.special === 'cajado') SKINS[`vip-${vip}-cajado`] = vipStaff(theme);
}

// ---------- desenho ----------
function render(def, variant) {
  const map = new Array(SIZE * SIZE).fill(null);
  for (let y = 0; y < SIZE; y++) for (let x = 0; x < SIZE; x++) {
    const { s, t } = axis(x, y);
    const m = def.shape(s, t, x + 0.5, y + 0.5, variant);
    if (m) map[y * SIZE + x] = { ...m, s, t, x, y };
  }
  const filled = (x, y) => x >= 0 && y >= 0 && x < SIZE && y < SIZE && map[y * SIZE + x] !== null;
  for (const p of map) if (p) {
    p.lit = !filled(p.x - 1, p.y) || !filled(p.x, p.y - 1);
    p.shade = !filled(p.x + 1, p.y) || !filled(p.x, p.y + 1);
    p.inner = !p.lit && !p.shade;
  }
  const outline = hex(def.outline);
  const px = Buffer.alloc(SIZE * SIZE * FRAMES * 4);
  for (let f = 0; f < FRAMES; f++) {
    const phase = TAU * f / FRAMES;
    for (let y = 0; y < SIZE; y++) for (let x = 0; x < SIZE; x++) {
      const o = ((f * SIZE + y) * SIZE + x) * 4, p = map[y * SIZE + x];
      let c = null;
      if (p) {
        const e = def.fx(p, f, phase);
        if (e.rgb) c = e.rgb;
        else if (e.color) c = hex(e.color);
        else c = ramp(def.palettes[e.palette || p.m], p.v + (p.lit ? 0.22 : 0) - (p.shade ? 0.22 : 0) + (e.dt || 0));
      } else if (filled(x - 1, y) || filled(x + 1, y) || filled(x, y - 1) || filled(x, y + 1)) c = outline;
      if (c) { px[o] = c[0]; px[o + 1] = c[1]; px[o + 2] = c[2]; px[o + 3] = 255; }
    }
  }
  return { w: SIZE, h: SIZE * FRAMES, px };
}

// Definição do item do tridente (cajado): ícone plano no inventário, no chão e na moldura; modelo 3D na mão (parado e
// mirando) e no display que acompanha o tridente lançado (contexto none, usado pelo OrbitCosmetics).
function tridentItem(id, dir) {
  const model = (name) => ({ type: 'minecraft:model', model: `orbit:item/${dir}/${name}` });
  return {
    model: {
      type: 'minecraft:select',
      property: 'minecraft:display_context',
      cases: [
        { when: ['gui', 'ground', 'fixed', 'on_shelf'], model: model(id) },
        { when: 'none', model: model(`${id}3d_voando`) },
      ],
      fallback: { type: 'minecraft:condition', property: 'minecraft:using_item', on_false: model(`${id}3d_mao`), on_true: model(`${id}3d_mirando`) },
    },
  };
}

// Definição do item do arco: mesma lógica do vanilla (usando o item e tempo de uso), com as texturas da skin.
function bowItem(id, dir = 'skin') {
  const model = (name) => ({ type: 'minecraft:model', model: `orbit:item/${dir}/${name}` });
  return {
    model: {
      type: 'minecraft:condition',
      property: 'minecraft:using_item',
      on_false: model(id),
      on_true: {
        type: 'minecraft:range_dispatch',
        property: 'minecraft:use_duration',
        scale: 0.05,
        entries: [{ threshold: 0.65, model: model(`${id}_pulling_1`) }, { threshold: 0.9, model: model(`${id}_pulling_2`) }],
        fallback: model(`${id}_pulling_0`),
      },
    },
  };
}

const json = (value) => JSON.stringify(value, null, 2) + '\n';
for (const dir of ['textures/item/skin', 'models/item/skin', 'items/skin']) {
  // Apaga só as skins de arma: as de armadura (gerar-armaduras.mjs) usam as mesmas pastas.
  const full = path.join(assets, dir);
  if (!fs.existsSync(full)) continue;
  for (const file of fs.readdirSync(full)) if (!file.startsWith('armadura-') && !file.startsWith('vip-')) fs.rmSync(path.join(full, file), { recursive: true, force: true });
}
// Armas dos VIPs: só os arquivos de arma da pasta vip (as coroas de gerar-coroas.mjs ficam).
for (const dir of ['textures/item/vip', 'models/item/vip', 'items/vip']) {
  const full = path.join(assets, dir);
  if (!fs.existsSync(full)) continue;
  for (const file of fs.readdirSync(full)) if (/-(espada|machado|arco|maca|cajado)(_|\.)/.test(file)) fs.rmSync(path.join(full, file), { force: true });
}
// orbit:skin/<id> para as skins da loja; orbit:vip/<vip>-<arma> para as armas dos VIPs.
const where = (id) => id.startsWith('vip-') ? { dir: 'vip', name: id.slice(4) } : { dir: 'skin', name: id };
const sheet = [];
for (const [id, def] of Object.entries(SKINS)) {
  const { dir, name: base } = where(id);
  for (const variant of def.variants || [{ name: '' }]) {
    const name = variant.name ? `${base}_${variant.name}` : base;
    const img = render(def, variant);
    write(path.join(assets, `textures/item/${dir}/${name}.png`), encode(img));
    write(path.join(assets, `textures/item/${dir}/${name}.png.mcmeta`), json({ animation: { frametime: FRAMETIME, interpolate: true } }));
    write(path.join(assets, `models/item/${dir}/${name}.json`), json({ parent: def.parent || 'minecraft:item/handheld', textures: { layer0: `orbit:item/${dir}/${name}` }, ...(def.display ? { display: def.display } : {}) }));
    sheet.push(img);
  }
  write(path.join(assets, `items/${dir}/${base}.json`), json(def.bow ? bowItem(base, dir) : def.trident ? tridentItem(base, dir) : { model: { type: 'minecraft:model', model: `orbit:item/${dir}/${base}` } }));
}

// Prévia: uma linha por textura, com os quadros 0, 5, 10 e 15.
if (previewDir) {
  const cols = [0, 5, 10, 15], cell = SIZE + 2, w = cell * cols.length, h = cell * sheet.length;
  const px = Buffer.alloc(w * h * 4);
  sheet.forEach((img, row) => cols.forEach((f, col) => {
    for (let y = 0; y < SIZE; y++) img.px.copy(px, ((row * cell + y) * w + col * cell) * 4, (f * SIZE + y) * SIZE * 4, (f * SIZE + y + 1) * SIZE * 4);
  }));
  write(path.join(previewDir, 'skins-armas.png'), encode(enlarge({ w, h, px }, 4)));
  console.log(`Prévia em ${path.join(previewDir, 'skins-armas.png')}`);
}
console.log(`Skins de arma geradas (${SIZE}x${SIZE}, ${FRAMES} quadros): ${Object.keys(SKINS).join(', ')}`);
