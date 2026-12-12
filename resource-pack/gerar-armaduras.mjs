// Gera as skins de armadura (conjuntos de 4 peças) para o OrbitCosmetics.
// Para cada conjunto: equipment/<id>.json, as duas camadas vestidas (humanoid e humanoid_leggings) em 128x64 (o dobro do
// vanilla) e os ícones das peças em 32x32, com modelos e definições de item orbit:skin/<id>[-peça].
// Base: camadas e ícones vanilla de diamante em source-originals/armor-base (extraídos do client 26.3). Da base vêm só o
// formato (quais pixels existem) e o sombreamento; as cores, os padrões, o visor e o emblema são desenhados aqui.
// Armadura vestida não tem animação no jogo; só a forma e as cores mudam.
// Uso: node resource-pack/gerar-armaduras.mjs [pasta-da-previa]   e depois resource-pack/compactar.ps1
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { decode, encode, write, enlarge, hex, lerp, ramp, lum, hash, noise, cracks } from './lib/pixel.mjs';

const root = path.dirname(fileURLToPath(import.meta.url));
const base = path.join(root, 'source-originals/armor-base');
const assets = path.join(root, 'RedeOrbit-Tags/assets/orbit');
const previewDir = process.argv[2] ? path.resolve(process.argv[2]) : null;
const SCALE = 2;

// Faces do modelo humanoide na textura 64x32: [parte, face, x, y, largura, altura].
const FACES = [
  ['head', 'top', 8, 0, 8, 8], ['head', 'bottom', 16, 0, 8, 8],
  ['head', 'right', 0, 8, 8, 8], ['head', 'front', 8, 8, 8, 8], ['head', 'left', 16, 8, 8, 8], ['head', 'back', 24, 8, 8, 8],
  ['body', 'top', 20, 16, 8, 4], ['body', 'bottom', 28, 16, 8, 4],
  ['body', 'right', 16, 20, 4, 12], ['body', 'front', 20, 20, 8, 12], ['body', 'left', 28, 20, 4, 12], ['body', 'back', 32, 20, 8, 12],
  ['arm', 'top', 44, 16, 4, 4], ['arm', 'bottom', 48, 16, 4, 4],
  ['arm', 'right', 40, 20, 4, 12], ['arm', 'front', 44, 20, 4, 12], ['arm', 'left', 48, 20, 4, 12], ['arm', 'back', 52, 20, 4, 12],
  ['leg', 'top', 4, 16, 4, 4], ['leg', 'bottom', 8, 16, 4, 4],
  ['leg', 'right', 0, 20, 4, 12], ['leg', 'front', 4, 20, 4, 12], ['leg', 'left', 8, 20, 4, 12], ['leg', 'back', 12, 20, 4, 12],
];
function faceAt(x, y) {
  for (const [part, face, fx, fy, fw, fh] of FACES) if (x >= fx && x < fx + fw && y >= fy && y < fy + fh) return { part, face, fx, fy, fw, fh };
  return null;
}

// Peças: sufixo do arquivo do ícone (o peitoral usa o id puro, que também é a imagem da loja) e ícone vanilla de base.
const PIECES = [
  { suffix: '-capacete', icon: 'diamond_helmet.png' },
  { suffix: '', icon: 'diamond_chestplate.png' },
  { suffix: '-calca', icon: 'diamond_leggings.png' },
  { suffix: '-botas', icon: 'diamond_boots.png' },
];

const shade = (stops, t) => ramp(stops, t);
const mix = (a, b, t) => lerp(a, b, Math.max(0, Math.min(1, t)));

// ---------- cabeças especiais dos VIPs ----------
// Faces da cabeça (16x16 depois de ampliar): na lateral direita a frente fica em u alto; na esquerda, em u baixo.
const frontness = (p) => p.face === 'right' ? p.u / 15 : p.face === 'left' ? 1 - p.u / 15 : p.face === 'top' ? 1 - p.v / 15 : p.face === 'front' ? 1 : 0;

/** Capuz de pano: abertura em arco no rosto (transparente), borda bordada só em volta da abertura, dobras macias. */
function hood(p, cloth, trim) {
  if (p.face === 'bottom') return null;
  const fold = (k) => 0.12 * Math.sin(k);
  if (p.face === 'front') {
    const open = p.u >= 2 && p.u <= 13 && p.v >= 3 + 3.2 * ((p.u - 7.5) / 5.5) ** 2;
    if (open) return null;
    const nearOpen = p.u >= 1 && p.u <= 14 && p.v >= 1.6 + 3.2 * ((p.u - 7.5) / 6.5) ** 2;
    if (nearOpen) return ramp(trim, 0.55 + 0.35 * (1 - p.v / 16));
    return ramp(cloth, 0.45 + 0.3 * (1 - p.v / 16) + fold(p.u * 0.9));
  }
  if (p.face === 'top') {
    // Dobras que correm da testa para a nuca e se juntam atrás.
    const k = (p.u - 7.5) * (1.2 - 0.5 * p.v / 15);
    return ramp(cloth, 0.5 + 0.25 * (1 - p.v / 15) + fold(k * 1.4));
  }
  if (p.face === 'back') {
    // Ponta do capuz caindo no meio da nuca.
    const center = 1 - Math.min(1, Math.abs(p.u - 7.5) / 8);
    return ramp(cloth, 0.2 + 0.25 * center + 0.15 * (1 - p.v / 16) + fold(p.u * 1.1 + p.v * 0.3) - (p.v > 13 ? 0.1 : 0));
  }
  // Laterais: dobras diagonais, mais escuras atrás, barra bordada na beira da frente.
  const fr = frontness(p);
  if (fr > 0.9) return ramp(trim, 0.45 + 0.3 * (1 - p.v / 16));
  return ramp(cloth, 0.2 + 0.35 * fr + 0.15 * (1 - p.v / 16) + fold((p.u + p.v * 0.7) * 0.8) - (p.v > 13 ? 0.08 : 0));
}

/**
 * Capacete fechado do Hypernova, no estilo de elmo coríntio: abertura em T (fenda dos olhos e fenda da boca), protetor
 * de nariz, sobrancelha em relevo, bochechas arredondadas com brilho e crista de penas verde do testa à nuca.
 * Tudo em tons de verde (metal esmeralda); o brilho vem de uma luz "de cúpula" calculada por pixel.
 */
function hyperHelmet(p) {
  const metal = ['#010d06', '#03200f', '#073a1c', '#0f5c2e', '#1f8a48', '#4fd07a', '#b8ffd0'];
  const plume = ['#00200a', '#005a22', '#14a048', '#5dff95'];
  const dark = hex('#010603');
  // Luz de cúpula: mais clara no alto e à esquerda, escurece nas bordas.
  const dome = (u, v) => 0.62 - 0.5 * (((u - 6) / 9) ** 2 + ((v - 5) / 12) ** 2);
  const m = (k) => ramp(metal, Math.max(0, Math.min(1, k)));
  if (p.face === 'bottom') return m(0.1);
  if (p.face === 'front') {
    const dx = Math.abs(p.u - 7.5);
    // Olhos amendoados e inclinados (sobem para fora), bem perto do nariz.
    const eye = (q) => { const ex = (q - 4.1) / 3.1, ey = (p.v - (6.8 - (q - 1.5) * 0.12)) / 1.35; return Math.abs(ex) ** 1.6 + Math.abs(ey) ** 1.6; };
    const e = dx > 0.6 && dx < 6.2 ? eye(dx) : 9;
    // Fenda da boca: as bochechas quase se encostam e abrem só perto do queixo.
    const slit = p.v >= 10 ? 0.6 + Math.max(0, p.v - 12) * 0.45 : -1;
    if (e < 1) return (e < 0.3) ? ramp(plume, 0.55) : dark;
    if (dx < slit) return dark;
    // Borda moldada: beirada escura e, logo dentro, uma linha de brilho no alto e à esquerda.
    if (p.u === 0 || p.u === 15 || p.v === 0 || p.v === 15) return m(0.08);
    if (p.u === 1 || p.v === 1) return m(0.62);
    if (p.u === 14 || p.v === 14) return m(0.2);
    // Brilho da beira das bochechas encostadas na fenda.
    if (dx < slit + 1 && p.v >= 10) return m(p.u < 8 ? 0.72 : 0.5);
    // Contorno do olho: brilho em cima (sobrancelha), vinco escuro embaixo.
    if (e < 1.6) return p.v < 6.8 - (dx - 1.5) * 0.12 ? m(0.74) : m(0.16);
    // Protetor do nariz afinando até a ponta, com gema no topo.
    if (dx < 1 && p.v >= 2 && p.v <= 9) return p.v <= 3 ? ramp(plume, p.u === 7 && p.v === 2 ? 1 : 0.75) : m(p.u === 7 ? 0.82 : 0.55);
    // Bochechas arredondadas: brilho na maçã do rosto, sombra embaixo e para fora.
    if (p.v >= 9) return m(0.48 - 0.3 * Math.hypot((dx - 3.5) / 4, (p.v - 10) / 5) - (p.v >= 13 ? 0.08 : 0));
    // Testa em cúpula com um sulco central fino.
    if (dx < 0.6 && p.v < 2) return m(0.2);
    return m(dome(p.u, p.v) + 0.04 * noise(p.X * 0.4, p.Y * 0.4, 141));
  }
  if (p.face === 'top') {
    // Crista de penas: faixa central com fios alternados.
    const dc = Math.abs(p.u - 7.5);
    if (dc < 2.5) return ramp(plume, 0.35 + 0.45 * (1 - dc / 2.5) + (p.v % 2 === 0 ? 0.12 : -0.05));
    if (dc < 3.2) return m(0.15);
    return m(0.55 - 0.25 * (dc / 8) + 0.1 * (1 - p.v / 15));
  }
  if (p.face === 'right' || p.face === 'left') {
    const fr = frontness(p);
    if (p.v <= 1) return ramp(plume, 0.45 + (p.u % 2 === 0 ? 0.15 : 0));
    // Linha que separa a bochecha do resto do capacete, descendo na diagonal.
    if (Math.abs((1 - fr) * 15 - (p.v - 6) * 0.9 - 5) < 0.6 && p.v >= 6) return m(0.1);
    // Gema na têmpora.
    if (Math.hypot(p.u - (p.face === 'right' ? 11 : 4), p.v - 5) < 1.3) return ramp(plume, 0.8);
    if (p.v >= 14) return m(0.2);
    return m(0.5 - 0.25 * (1 - fr) - 0.2 * (p.v / 16) + 0.15 * (p.v < 5 ? 1 : 0) + 0.04 * noise(p.X * 0.4, p.Y * 0.4, 142));
  }
  // Nuca: cúpula, ponta da crista no alto e aba do pescoço abrindo embaixo.
  const dc = Math.abs(p.u - 7.5);
  if (p.v <= 3 && dc < 2.5 - p.v * 0.5) return ramp(plume, 0.5 + (p.v % 2 === 0 ? 0.12 : 0));
  if (p.v === 12) return m(0.12);
  if (p.v >= 13) return m(0.55 - dc * 0.03);
  return m(0.45 - 0.3 * (dc / 8) - 0.15 * (p.v / 12));
}

// ---------- conjuntos ----------
// paint(p) devolve [r, g, b] para um pixel vestido. p: X, Y (128x64), part, face, u, v (pixels dentro da face, já
// ampliados), fw, fh, light (0 a 1, do sombreamento vanilla), edge (borda da face), layer.
// icon(p) faz o mesmo para os ícones (X, Y em 32x32, light, edge, piece).
const SETS = {
  // Nebulosa: placas roxas com nuvens rosadas e azuis, estrelas, acabamento prateado e visor rosa brilhante.
  'armadura-nebulosa': {
    closed: true,
    paint(p) {
      if (p.part === 'head' && p.face === 'front' && p.v >= 6 && p.v < 10 && p.u >= 2 && p.u < 14) {
        return mix(hex('#ff6fc8'), hex('#ffe6f6'), 1 - Math.abs(p.u - 7.5) / 6);
      }
      if (p.part === 'body' && p.face === 'front') {
        const d = Math.hypot(p.u - 7.5, p.v - 8.5);
        if (d < 1.2) return hex('#ffffff');
        if (Math.abs(d - 3) < 0.7) return hex('#e9ccff');
      }
      if (p.edge) return shade(['#2b2645', '#6b6596', '#b8b2e0', '#ece8ff'], 0.25 + 0.7 * p.light);
      if (hash(p.X, p.Y, 61) < 0.022) return hex(hash(p.X, p.Y, 62) < 0.5 ? '#fff6c2' : '#ffffff');
      const n = noise(p.X * 0.11, p.Y * 0.11, 63);
      return shade(['#14062b', '#3a1170', '#6b2fc4', '#c25fd8', '#7fb8ff'], 0.1 + 0.5 * n + 0.4 * p.light);
    },
    icon(p) {
      if (p.edge) return shade(['#2b2645', '#6b6596', '#b8b2e0', '#ece8ff'], 0.2 + 0.75 * p.light);
      if (hash(p.X, p.Y, 64) < 0.05) return hex('#fff6c2');
      return shade(['#14062b', '#3a1170', '#6b2fc4', '#c25fd8', '#7fb8ff'], 0.15 + 0.4 * noise(p.X * 0.25, p.Y * 0.25, 63) + 0.45 * p.light);
    },
  },

  // Astronauta Orbit: traje branco com painéis, faixas roxas, visor escuro com reflexo e o anel da Orbit no peito.
  'armadura-astronauta': {
    closed: true,
    paint(p) {
      const accent = ['#3a1a6b', '#6b2fc4', '#b273ff', '#e9ccff'];
      if (p.part === 'head' && p.face === 'front' && p.v >= 4 && p.v < 12 && p.u >= 2 && p.u < 14) {
        const streak = Math.abs((p.u - p.v) - 2) < 1.2 || Math.abs((p.u - p.v) - 5) < 0.6;
        return streak ? hex('#9fd0ff') : shade(['#05050f', '#10102a', '#1e1a4a', '#3a2a80'], (p.v - 4) / 8 * 0.7);
      }
      if ((p.part === 'head' && p.face !== 'front' && p.face !== 'bottom' && p.v >= 4 && p.v < 12 && p.face !== 'top' && p.face !== 'back')) {
        if (p.v === 4 || p.v === 11) return shade(accent, 0.6);
      }
      if (p.part === 'body' && p.face === 'front') {
        const d = Math.hypot(p.u - 7.5, p.v - 8.5);
        if (Math.abs(d - 3.2) < 0.8) return shade(accent, 0.75);
        if (d < 1.3) return hex('#ffffff');
        if (p.v === 17 && (p.u === 4 || p.u === 6 || p.u === 9 || p.u === 11)) return hex(['#3dff8a', '#ffd34d', '#ff5361', '#5fd0ff'][[4, 6, 9, 11].indexOf(p.u)]);
        if (p.v >= 15 && p.v < 20 && p.u >= 3 && p.u < 13) return shade(['#2a2d36', '#3d414d', '#555a68'], p.light);
      }
      if ((p.part === 'arm' || p.part === 'leg') && (p.face === 'front' || p.face === 'back' || p.face === 'right' || p.face === 'left')) {
        if (p.u >= p.fw / 2 - 1 && p.u < p.fw / 2 + 1 && p.face !== 'right' && p.face !== 'left') return shade(accent, 0.45 + 0.3 * p.light);
        if (p.part === 'leg' && p.layer === 'humanoid' && p.v >= p.fh - 3) return shade(['#1a1c22', '#2a2d36', '#3d414d'], p.light);
      }
      if (p.edge) return shade(accent, 0.35 + 0.4 * p.light);
      const panel = p.v % 8 === 7 || (p.face !== 'top' && p.face !== 'bottom' && p.u % 8 === 7);
      return shade(['#4a4f5c', '#8c93a3', '#c9cfdb', '#f2f4f8'], 0.2 + 0.75 * p.light - (panel ? 0.25 : 0));
    },
    icon(p) {
      if (p.edge) return shade(['#3a1a6b', '#6b2fc4', '#b273ff', '#e9ccff'], 0.3 + 0.6 * p.light);
      // Capacete: o interior escuro vira o visor. Peitoral: anel da Orbit. Calça e botas: faixa roxa no meio de cada perna.
      if (p.piece === '-capacete' && p.light < 0.45) return (p.X - p.Y) % 7 === 0 ? hex('#9fd0ff') : shade(['#05050f', '#10102a', '#1e1a4a', '#3a2a80'], p.light);
      if (p.piece === '-peitoral' && Math.abs(Math.hypot(p.X - 15.5, p.Y - 14) - 3.2) < 0.8) return hex('#b273ff');
      if ((p.piece === '-calca' || p.piece === '-botas') && (p.X === 9 || p.X === 22)) return hex('#8a4fff');
      return shade(['#4a4f5c', '#8c93a3', '#c9cfdb', '#f2f4f8', '#ffffff'], 0.15 + 0.85 * p.light);
    },
  },

  // Supernova: placas de carvão com rachaduras de lava, acabamento dourado, visor em fenda acesa e estrela no peito.
  'armadura-supernova': {
    closed: true,
    paint(p) {
      const lava = ['#7a1500', '#ff5a0f', '#ffb52e', '#fff2c2'];
      if (p.part === 'head' && p.face === 'front' && p.v >= 6 && p.v < 8 && p.u >= 2 && p.u < 14) return shade(lava, 0.55 + 0.45 * (1 - Math.abs(p.u - 7.5) / 6));
      if (p.part === 'body' && p.face === 'front') {
        const dx = p.u - 7.5, dy = p.v - 8.5, d = Math.hypot(dx, dy), ang = Math.atan2(dy, dx);
        if (d < 1.4) return hex('#fff2c2');
        if (d < 2.2 + 2.6 * Math.max(0, Math.cos(ang * 4)) ** 4) return shade(lava, 0.9 - d * 0.12);
      }
      if (p.edge) return shade(['#3d2600', '#8a5a08', '#c28a10', '#ffd34d'], 0.25 + 0.7 * p.light);
      const c = cracks(p.X * 0.08, p.Y * 0.08, 71, 0.07);
      if (c > 0.25) return shade(lava, 0.25 + 0.7 * c);
      return shade(['#0d0909', '#1e1616', '#332626', '#4a3838'], 0.15 + 0.3 * noise(p.X * 0.2, p.Y * 0.2, 73) + 0.5 * p.light);
    },
    icon(p) {
      if (p.edge) return shade(['#3d2600', '#8a5a08', '#c28a10', '#ffd34d'], 0.25 + 0.7 * p.light);
      const c = cracks(p.X * 0.18, p.Y * 0.18, 71, 0.08);
      if (c > 0.3) return shade(['#7a1500', '#ff5a0f', '#ffb52e', '#fff2c2'], 0.3 + 0.7 * c);
      return shade(['#0d0909', '#1e1616', '#332626', '#4a3838', '#62504a'], 0.1 + 0.85 * p.light);
    },
  },

  // ---------- visuais de VIP (só para os kits dos VIPs; nunca vender na /eterloja) ----------
  // Eclipse: elmo aberto (rosto à mostra) de placas pretas com moldura vermelha no rosto, chifres vermelhos, lua
  // crescente vermelha no peito.
  'vip-eclipse': {
    paint(p) {
      const red = ['#3d0008', '#8a0014', '#e0142e', '#ff6b7a'];
      const plate = ['#060608', '#121218', '#22222c', '#3a3a48'];
      if (p.part === 'head' && p.face === 'front') return shade(red, 0.45 + 0.4 * p.light);
      // Chifres curtos desenhados no alto das laterais do elmo.
      if (p.part === 'head' && (p.face === 'right' || p.face === 'left') && p.v < 5 && Math.abs(p.u - (p.face === 'right' ? 4 : 11)) < 2 - p.v * 0.3) return shade(red, 0.5 + 0.1 * p.v);
      if (p.part === 'body' && p.face === 'front') {
        // Lua crescente: disco grande menos um disco deslocado.
        const d1 = Math.hypot(p.u - 7.5, p.v - 8.5), d2 = Math.hypot(p.u - 9, p.v - 7.5);
        if (d1 < 3.6 && d2 > 3) return shade(red, 0.55 + 0.4 * (1 - d1 / 3.6));
      }
      if (p.edge) return shade(red, 0.3 + 0.55 * p.light);
      const seam = p.v % 8 === 7;
      return shade(plate, 0.15 + 0.75 * p.light - (seam ? 0.2 : 0) + 0.1 * noise(p.X * 0.2, p.Y * 0.2, 81));
    },
    icon(p) {
      if (p.edge) return shade(['#3d0008', '#8a0014', '#e0142e', '#ff6b7a'], 0.25 + 0.6 * p.light);
      if (p.piece === '-peitoral') {
        const d1 = Math.hypot(p.X - 15.5, p.Y - 13), d2 = Math.hypot(p.X - 17, p.Y - 12);
        if (d1 < 4 && d2 > 3.3) return hex('#e0142e');
      }
      return shade(['#060608', '#121218', '#22222c', '#3a3a48', '#55556a'], 0.1 + 0.85 * p.light);
    },
  },

  // Oblivion: placas douradas com gemas roxas. Sem capacete vestido: a cabeça usa a
  // coroa 3D (gerar-coroas.mjs), então a camada da cabeça fica transparente.
  'vip-oblivion': {
    paint(p) {
      if (p.part === 'head') return null;
      const gold = ['#4a2a00', '#9a6a08', '#e0a815', '#ffe066', '#fff6c2'];
      const purple = ['#1a0633', '#3d0f73', '#6b2fc4', '#b273ff'];
      if (p.part === 'body' && p.face === 'front') {
        const dx = Math.abs(p.u - 7.5), dy = Math.abs(p.v - 8.5);
        if (dx + dy < 2.2) return shade(purple, 0.75 + 0.25 * (1 - (dx + dy) / 2.2));
        if (Math.abs(dx + dy - 3.4) < 0.6) return shade(gold, 0.95);
      }
      if ((p.part === 'arm' || p.part === 'leg') && p.face === 'front' && Math.abs(p.v - p.fh / 2) < 1 && Math.abs(p.u - p.fw / 2 + 0.5) < 1) return hex('#b273ff');
      if (p.edge) return shade(gold, 0.55 + 0.45 * p.light);
      const seam = p.v % 8 === 7;
      return shade(gold, 0.15 + 0.7 * p.light - (seam ? 0.25 : 0) + 0.1 * noise(p.X * 0.2, p.Y * 0.2, 93));
    },
    icon(p) {
      if (p.edge) return shade(['#4a2a00', '#9a6a08', '#e0a815', '#ffe066'], 0.4 + 0.6 * p.light);
      if (p.piece === '-peitoral' && Math.abs(p.X - 15.5) + Math.abs(p.Y - 13) < 3) return hex('#b273ff');
      return shade(['#4a2a00', '#9a6a08', '#e0a815', '#ffe066', '#fff6c2'], 0.1 + 0.85 * p.light);
    },
  },
  // Astral: capuz roxo de mago com acabamento dourado, túnica roxa com estrelas e lua e estrela douradas no peito.
  'vip-astral': {
    closed: true,
    paint(p) {
      const cloth = ['#14052b', '#3d0f73', '#6b2fc4', '#a86bff'];
      const gold = ['#5a3a00', '#b07a10', '#f0c030', '#fff0a0'];
      if (p.part === 'head') return hood(p, cloth, gold);
      if (p.part === 'body' && p.face === 'front') {
        const d1 = Math.hypot(p.u - 6, p.v - 8), d2 = Math.hypot(p.u - 7.3, p.v - 7);
        if (d1 < 3.2 && d2 > 2.6) return shade(gold, 0.9);
        if (Math.abs(p.u - 11) + Math.abs(p.v - 12) < 1.6) return hex('#fff0a0');
      }
      if (p.edge) return shade(gold, 0.35 + 0.5 * p.light);
      if (hash(p.X, p.Y, 103) < 0.025) return hex('#fff0a0');
      return shade(cloth, 0.15 + 0.65 * p.light + 0.1 * noise(p.X * 0.15, p.Y * 0.15, 104));
    },
    icon(p) {
      if (p.edge) return shade(['#5a3a00', '#b07a10', '#f0c030', '#fff0a0'], 0.3 + 0.6 * p.light);
      if (p.piece === '-capacete' && p.light < 0.45) return hex('#1f0840');
      if (hash(p.X, p.Y, 105) < 0.06) return hex('#fff0a0');
      return shade(['#14052b', '#3d0f73', '#6b2fc4', '#a86bff', '#d9b8ff'], 0.1 + 0.85 * p.light);
    },
  },

  // Quasar: capuz ciano de arqueiro, armadura de ardósia com veios de cristal ciano acesos e cristal no peito.
  'vip-quasar': {
    closed: true,
    paint(p) {
      const cyan = ['#003a4a', '#00809a', '#25d0f0', '#b8f6ff'];
      const slate = ['#0b1418', '#17262c', '#243a42', '#36525c'];
      if (p.part === 'head') return hood(p, ['#04303a', '#086070', '#109aaf', '#3fcfe6'], cyan);
      if (p.part === 'body' && p.face === 'front') {
        const dx = Math.abs(p.u - 7.5), dy = Math.abs(p.v - 8.5);
        if (dx * 1.6 + dy < 3.6) return shade(cyan, 0.6 + 0.4 * (1 - (dx * 1.6 + dy) / 3.6));
      }
      if (p.edge) return shade(cyan, 0.35 + 0.5 * p.light);
      const c = cracks(p.X * 0.09, p.Y * 0.09, 111, 0.06);
      if (c > 0.3) return shade(cyan, 0.4 + 0.6 * c);
      return shade(slate, 0.15 + 0.7 * p.light);
    },
    icon(p) {
      if (p.edge) return shade(['#003a4a', '#00809a', '#25d0f0', '#b8f6ff'], 0.3 + 0.6 * p.light);
      if (p.piece === '-capacete' && p.light < 0.45) return hex('#06242c');
      const c = cracks(p.X * 0.2, p.Y * 0.2, 111, 0.08);
      if (c > 0.35) return shade(['#00809a', '#25d0f0', '#b8f6ff'], c);
      return shade(['#0b1418', '#17262c', '#243a42', '#36525c', '#4f707c'], 0.1 + 0.85 * p.light);
    },
  },

  // Blazar: placas de cristal rosa com fissuras brilhantes e cristal no peito. Sem capacete
  // vestido: a cabeça usa a coroa rosa pequena (gerar-coroas.mjs).
  'vip-blazar': {
    paint(p) {
      if (p.part === 'head') return null;
      const pink = ['#4a0028', '#a3105a', '#ff3d9a', '#ffc2e2'];
      if (p.part === 'body' && p.face === 'front') {
        const dx = Math.abs(p.u - 7.5), dy = Math.abs(p.v - 8.5);
        if (dx * 1.5 + dy < 3.8) return shade(pink, 0.55 + 0.45 * (1 - (dx * 1.5 + dy) / 3.8));
      }
      if (p.edge) return shade(pink, 0.45 + 0.5 * p.light);
      const c = cracks(p.X * 0.09, p.Y * 0.09, 121, 0.06);
      if (c > 0.3) return shade(['#ff3d9a', '#ff8cc6', '#ffe6f3'], c);
      return shade(['#3a0620', '#6e1240', '#b02a6e', '#e05a9e'], 0.15 + 0.7 * p.light + 0.1 * noise(p.X * 0.2, p.Y * 0.2, 122));
    },
    icon(p) {
      if (p.edge) return shade(['#4a0028', '#a3105a', '#ff3d9a', '#ffc2e2'], 0.35 + 0.6 * p.light);
      const c = cracks(p.X * 0.2, p.Y * 0.2, 121, 0.08);
      if (c > 0.35) return shade(['#ff3d9a', '#ff8cc6', '#ffe6f3'], c);
      return shade(['#3a0620', '#6e1240', '#b02a6e', '#e05a9e', '#ff9ccc'], 0.1 + 0.85 * p.light);
    },
  },

  // Hypernova: armadura pesada verde-escura, capacete fechado com visor esmeralda aceso, gemas esmeralda e acabamento
  // verde claro.
  'vip-hypernova': {
    closed: true,
    paint(p) {
      const emerald = ['#00401a', '#00a040', '#3dff8a', '#c8ffdc'];
      const plate = ['#03140a', '#0a2a14', '#14401f', '#205a2e'];
      if (p.part === 'head') return hyperHelmet(p);
      if (p.part === 'body' && p.face === 'front') {
        const dx = Math.abs(p.u - 7.5), dy = Math.abs(p.v - 8.5);
        if (dx + dy < 3) return shade(emerald, 0.55 + 0.45 * (1 - (dx + dy) / 3));
        if (Math.abs(dx + dy - 4.2) < 0.6) return shade(['#00401a', '#1f8a48', '#7dffa8'], 0.7);
      }
      if ((p.part === 'arm' || p.part === 'leg') && p.face === 'front' && Math.abs(p.v - p.fh / 3) < 1 && Math.abs(p.u - p.fw / 2 + 0.5) < 1) return hex('#3dff8a');
      if (p.edge) return shade(emerald, 0.3 + 0.5 * p.light);
      const seam = p.v % 8 === 7 || p.u % 8 === 7;
      return shade(plate, 0.15 + 0.75 * p.light - (seam ? 0.2 : 0) + 0.1 * noise(p.X * 0.2, p.Y * 0.2, 131));
    },
    icon(p) {
      if (p.edge) return shade(['#00401a', '#00a040', '#3dff8a', '#c8ffdc'], 0.3 + 0.6 * p.light);
      if (p.piece === '-capacete' && p.light < 0.45) return (p.Y % 4 < 2) ? hex('#3dff8a') : hex('#0a2a14');
      if (p.piece === '-peitoral' && Math.abs(p.X - 15.5) + Math.abs(p.Y - 13) < 3) return hex('#3dff8a');
      return shade(['#03140a', '#0a2a14', '#14401f', '#205a2e', '#2f7a42'], 0.1 + 0.85 * p.light);
    },
  },
};

// ---------- desenho ----------
/** Luz relativa (0 a 1) de cada pixel da base, normalizada pelo menor e maior brilho da própria imagem. */
function lightMap(img) {
  let lo = 1, hi = 0;
  const l = new Float32Array(img.w * img.h);
  for (let i = 0; i < img.w * img.h; i++) {
    if (img.px[i * 4 + 3] === 0) continue;
    l[i] = lum(img.px[i * 4], img.px[i * 4 + 1], img.px[i * 4 + 2]); lo = Math.min(lo, l[i]); hi = Math.max(hi, l[i]);
  }
  for (let i = 0; i < l.length; i++) l[i] = hi > lo ? (l[i] - lo) / (hi - lo) : 0.5;
  return l;
}

function layer(set, file, layerName) {
  const src = decode(path.join(base, file)), light = lightMap(src);
  const W = src.w * SCALE, H = src.h * SCALE, px = Buffer.alloc(W * H * 4);
  for (let Y = 0; Y < H; Y++) for (let X = 0; X < W; X++) {
    const x = Math.floor(X / SCALE), y = Math.floor(Y / SCALE), i = y * src.w + x;
    const f = faceAt(x, y);
    if (!f) continue;
    // O capacete vanilla deixa o rosto aberto; aqui a frente da cabeça é preenchida para caber o visor.
    const visor = set.closed && layerName === 'humanoid' && f.part === 'head' && f.face === 'front';
    if (src.px[i * 4 + 3] === 0 && !visor) continue;
    const u = X - f.fx * SCALE, v = Y - f.fy * SCALE, fw = f.fw * SCALE, fh = f.fh * SCALE;
    const edge = u === 0 || v === 0 || u === fw - 1 || v === fh - 1;
    const c = set.paint({ X, Y, part: f.part, face: f.face, u, v, fw, fh, light: src.px[i * 4 + 3] === 0 ? 0.5 : light[i], edge, layer: layerName });
    if (!c) continue;
    const o = (Y * W + X) * 4;
    px[o] = c[0]; px[o + 1] = c[1]; px[o + 2] = c[2]; px[o + 3] = 255;
  }
  return { w: W, h: H, px };
}

function icon(set, file, piece) {
  const src = decode(path.join(base, file)), light = lightMap(src);
  const W = src.w * SCALE, H = src.h * SCALE, px = Buffer.alloc(W * H * 4);
  const solid = (x, y) => x >= 0 && y >= 0 && x < src.w && y < src.h && src.px[(y * src.w + x) * 4 + 3] > 0;
  for (let Y = 0; Y < H; Y++) for (let X = 0; X < W; X++) {
    const x = Math.floor(X / SCALE), y = Math.floor(Y / SCALE), i = y * src.w + x;
    if (!solid(x, y)) continue;
    // O contorno escuro do vanilla continua escuro; dentro dele, a borda ganha o acabamento do conjunto.
    const outline = light[i] < 0.12 && (!solid(x - 1, y) || !solid(x + 1, y) || !solid(x, y - 1) || !solid(x, y + 1));
    const edge = !outline && (!solid(x - 1, y) || !solid(x + 1, y) || !solid(x, y - 1) || !solid(x, y + 1) || light[i] < 0.12);
    const c = outline ? hex('#0a0810') : set.icon({ X, Y, light: light[i], edge, piece });
    const o = (Y * W + X) * 4;
    px[o] = c[0]; px[o + 1] = c[1]; px[o + 2] = c[2]; px[o + 3] = 255;
  }
  return { w: W, h: H, px };
}

const json = (value) => JSON.stringify(value, null, 2) + '\n';
// Apaga só os arquivos de armadura: as skins de arma (gerar-skins.mjs) usam as mesmas pastas de item.
for (const dir of ['textures/item/skin', 'models/item/skin', 'items/skin', 'equipment', 'textures/entity/equipment/humanoid', 'textures/entity/equipment/humanoid_leggings']) {
  const full = path.join(assets, dir);
  if (!fs.existsSync(full)) continue;
  for (const file of fs.readdirSync(full)) if (file.startsWith('armadura-') || (file.startsWith('vip-') && !/-(espada|machado|arco|maca|cajado|escudo)(_|\.)/.test(file))) fs.rmSync(path.join(full, file), { force: true });
}
const previews = [];
for (const [id, set] of Object.entries(SETS)) {
  const top = layer(set, 'humanoid.png', 'humanoid'), legs = layer(set, 'humanoid_leggings.png', 'humanoid_leggings');
  write(path.join(assets, `textures/entity/equipment/humanoid/${id}.png`), encode(top));
  write(path.join(assets, `textures/entity/equipment/humanoid_leggings/${id}.png`), encode(legs));
  write(path.join(assets, `equipment/${id}.json`), json({ layers: { humanoid: [{ texture: `orbit:${id}` }], humanoid_leggings: [{ texture: `orbit:${id}` }] } }));
  const icons = [];
  for (const piece of PIECES) {
    const name = id + piece.suffix, img = icon(set, piece.icon, piece.suffix || '-peitoral');
    write(path.join(assets, `textures/item/skin/${name}.png`), encode(img));
    write(path.join(assets, `models/item/skin/${name}.json`), json({ parent: 'minecraft:item/generated', textures: { layer0: `orbit:item/skin/${name}` } }));
    write(path.join(assets, `items/skin/${name}.json`), json({ model: { type: 'minecraft:model', model: `orbit:item/skin/${name}` } }));
    icons.push(img);
  }
  previews.push({ id, top, legs, icons });
}

// Prévia: por conjunto, as duas camadas e os quatro ícones.
if (previewDir) {
  for (const { id, top, legs, icons } of previews) {
    const w = top.w + 2 + legs.w + 2 + 34 * 2, h = Math.max(top.h, 68), px = Buffer.alloc(w * h * 4);
    const put = (img, ox, oy) => { for (let y = 0; y < img.h; y++) img.px.copy(px, ((oy + y) * w + ox) * 4, y * img.w * 4, (y + 1) * img.w * 4); };
    put(top, 0, 0); put(legs, top.w + 2, 0);
    icons.forEach((img, n) => put(img, top.w + legs.w + 4 + (n % 2) * 34, Math.floor(n / 2) * 34));
    write(path.join(previewDir, `${id}.png`), encode(enlarge({ w, h, px }, 4)));
  }
  console.log(`Prévias em ${previewDir}`);
}
console.log(`Skins de armadura geradas: ${Object.keys(SETS).join(', ')}`);
