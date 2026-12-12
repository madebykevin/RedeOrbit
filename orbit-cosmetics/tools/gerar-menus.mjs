// Gera o draw principal do DialogEngine e os menus do CustomMenus da loja de Éteres (modo escuro da Orbit).
// Auras e skins, por enquanto, só têm a versão CustomMenus (sem draw).
// Uso: node tools/gerar-menus.mjs   (saída em resources/drawn/eterloja/dialog.yml e resources/custommenus/<id>.yml)
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.join(path.dirname(fileURLToPath(import.meta.url)), '..');
const CATS = {
  auras: { cmd: 'auras', titulo: 'AURAS', placeholder: 'aura', total: 16, material: 'BLAZE_POWDER', nota: ['Clique para comprar, ativar', 'ou remover. Só uma aura por vez.'] },
  skins: {
    cmd: 'skins', titulo: 'SKINS DE ARMAS E ARMADURAS', placeholder: 'skin', total: 16,
    nota: ['Segure a arma (ou vista a', 'armadura) e clique na skin.', '', 'Armas: espadas, machados,', 'picaretas, arco e maça.', 'Armaduras: vale para o conjunto.'],
  },
};
// Auras por número do catálogo (ordem de Catalog.java): o ícone usa o sprite da aura no resource pack (item-model
// orbit:aura/<id>); sem o pack, aparece o material.
const AURA_IDS = ['aurora', 'nebulosa', 'chuva-de-estrelas', 'anel-orbital', 'pulso-solar', 'halo-celestial', 'vaga-lumes', 'lotus-lunar',
  'cometas', 'runas-arcanas', 'cristais-de-gelo', 'brasas-vivas', 'eclipse', 'mare-cristalina', 'constelacao', 'asas-celestiais'];
// Skins por número do catálogo (Catalog.java): [slot, material do ícone, id da skin, é armadura]. Linhas: espadas;
// machados e picaretas; arco e maça; armaduras. O ícone usa o modelo da skin no resource pack (item-model
// orbit:skin/<id>); sem o pack, aparece o material.
const SKIN_LAYOUT = [
  [11, 'DIAMOND_SWORD', 'espada-cosmica'], [19, 'DIAMOND_AXE', 'machado-nebuloso'], [23, 'DIAMOND_PICKAXE', 'picareta-estelar'],
  [12, 'GOLDEN_SWORD', 'lamina-supernova'], [13, 'NETHERITE_SWORD', 'gume-buraco-negro'], [14, 'IRON_SWORD', 'sabre-aurora'],
  [15, 'NETHERITE_SWORD', 'espada-eclipse'], [20, 'NETHERITE_AXE', 'machado-meteoro'], [21, 'IRON_AXE', 'machado-europa'],
  [24, 'STONE_PICKAXE', 'picareta-asteroide'], [25, 'NETHERITE_PICKAXE', 'picareta-quasar'], [30, 'BOW', 'arco-constelacao'],
  [32, 'MACE', 'maca-pulsar'], [38, 'DIAMOND_CHESTPLATE', 'armadura-nebulosa', true],
  [40, 'IRON_CHESTPLATE', 'armadura-astronauta', true], [42, 'NETHERITE_CHESTPLATE', 'armadura-supernova', true],
];

const header = `# A drawn dialog: Studio's dialog editor document, as YAML.
# Edit it with /de edit, or by hand here and run /de reload: a changed
# file is redrawn by Studio (resourcepack.ai), which needs the internet.
# A clickable piece's command can be Dialog Engine actions, e.g.
#   value: "[console] give {player} diamond; [message] <green>Here you go"
title: ' '
hideTitle: true
tooltipStyle:
  background: '#292828f2'
  border: '#101010'
  borderBottom: '#101010'
  title: '#b273ff'
  text: '#aeadad'
style: dialog
document:
  column:
`;
const tail = `  w: fit
  h: grow
  gap: 3
  pad: 4
  align: start
  cross: center
  surface: dark
  theme:
    face: '#292828'
    accent: '#b273ff'
contentWidth: 360
columns: 1
hideFooter: true
canCloseWithEscape: true
pause: false
showWarning: false
afterAction: seamless
drawButtons: false
buttonPlacement: footer
nudge:
  x: 0
  y: 0
buttons:
- id: close
  label: ''
  width: 48
  action: none
  value: ''
inputs: []
`;
const q = (s) => `'${s.replace(/'/g, "''")}'`;
const text = (t, style = 'body', align = 'center') => `  - text: ${q(t)}\n    style: ${style}\n    align: ${align}\n    scale: 1\n    w: grow\n`;
const space = (n) => `  - space: ${n}\n`;
const button = (label, cmd, color = '#b273ff') => `  - button: ${q(label)}\n    look: light\n    skin: pill\n    color: '${color}'\n    w: grow\n    onClick:\n      action: run_command\n      value: ${q('[player] ' + cmd)}\n`;
const row = (buttons) => `  - row:\n${buttons.map((b) => b.replace(/^  /gm, '      ').replace(/^      - /, '    - ')).join('')}    w: grow\n    h: fit\n    gap: 2\n    pad: 0\n    align: start\n    cross: center\n`;

function drawMain() {
  let s = header;
  s += text('LOJA DE ÉTERES', 'heading');
  s += text('Saldo: %orbitloja_balance% Éteres', 'muted');
  s += space(4);
  s += text('COMBO', 'muted');
  s += text('%orbitloja_combo_items%', 'body');
  s += button('%orbitloja_combo_label%', 'eterloja combo', '#2dbe5b');
  s += space(4);
  s += text('OFERTAS DO DIA', 'muted');
  s += text('%orbitloja_daily_reset%', 'muted');
  for (let i = 1; i <= 6; i++) s += button(`%orbitloja_daily_${i}_label%`, `eterloja diario ${i}`);
  s += space(4);
  s += text('CATEGORIAS', 'muted');
  const cats = Object.values(CATS).map((c) => `  - button: ${q(c.cmd === 'skins' ? 'Skins' : c.titulo[0] + c.titulo.slice(1).toLowerCase())}\n    look: light\n    w: grow\n    onClick:\n      action: run_command\n      value: ${q('[player] eterloja cat ' + c.cmd)}\n`);
  s += `  - row:\n${cats.map((b) => b.replace(/^  - /, '    - ').replace(/\n    /g, '\n      ')).join('')}    w: grow\n    h: fit\n    gap: 2\n    pad: 0\n    align: start\n    cross: center\n`;
  return s + tail;
}

const menuTitle = (t) => `'<shadow:#000000:0.8><bold><gradient:#6B00B5:#D580EA>${t}</gradient></bold></shadow>'`;
// right: comando do clique direito (o menu fecha antes, para o jogador ver o efeito).
function menuItem(slot, material, name, lore, cmd, model = '', right = '') {
  return `  '${slot}':\n    material: ${material}\n${model ? `    item-model: ${model.startsWith('%') ? q(model) : model}\n` : ''}    amount: 1\n    name: ${q(name)}\n    lore:\n${lore.map((l) => `    - ${q(l)}`).join('\n')}\n    hidden: false\n    use-held-item: false\n    show-native-info: false\n    actions:\n      left:\n      - type: PLAYER_COMMAND\n        value: ${cmd}\n${right ? `      right:\n      - type: CLOSE\n        value: ''\n      - type: PLAYER_COMMAND\n        value: ${right}\n` : ''}`;
}
const menuHead = (id, title) => `id: ${id}\ntitle: ${menuTitle(title)}\nrows: 6\ncolumns: 9\nscope: global\nappearance:\n  style: CLEAN\nitems:\n`;

function menuMain() {
  let s = menuHead('eterloja', 'LOJA DE ÉTERES');
  s += menuItem(4, 'NETHER_STAR', '<white><bold>Saldo: %orbitloja_balance% Éteres', ['<gray>Éteres compram cosméticos permanentes.'], 'eterloja saldo');
  s += menuItem(13, 'CHEST', '<green><bold>COMBO', ['<white>%orbitloja_combo_items_lines%', '', '<yellow>%orbitloja_combo_label%'], 'eterloja combo');
  [19, 20, 21, 23, 24, 25].forEach((slot, i) => {
    s += menuItem(slot, 'AMETHYST_SHARD', `<white>%orbitloja_daily_${i + 1}_label%`, ['<gray>%orbitloja_daily_' + (i + 1) + '_desclines%', '<dark_gray>%orbitloja_daily_reset%'], `eterloja diario ${i + 1}`);
  });
  s += menuItem(39, 'BLAZE_POWDER', '<light_purple><bold>Auras', ['<yellow>Clique para abrir'], 'eterloja cat auras', '%orbitloja_aura_icon%');
  s += menuItem(41, 'DIAMOND_SWORD', '<light_purple><bold>Skins de armas e armaduras', ['<yellow>Clique para abrir'], 'eterloja cat skins', '%orbitloja_skin_icon%');
  return s;
}

function menuCategory(key) {
  const c = CATS[key];
  let s = menuHead('eterloja_' + key, c.titulo);
  const slots = [10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29];
  for (let i = 1; i <= c.total; i++) {
    const [slot, material, id, armor] = key === 'skins' ? SKIN_LAYOUT[i - 1] : [slots[i - 1], c.material, key === 'auras' ? AURA_IDS[i - 1] : null, false];
    const hint = armor ? ['<yellow>Clique esquerdo: comprar ou usar', '<gray>(vai para as peças vestidas)'] : ['<yellow>Clique esquerdo: comprar ou usar'];
    const preview = key === 'auras';
    const lore = [`<gray>%orbitloja_${c.placeholder}_${i}_desclines%`, '', ...hint];
    if (preview) lore.push('<aqua>Clique direito: prévia de 15 s', '<gray>(só você vê)');
    s += menuItem(slot, material, `<white>%orbitloja_${c.placeholder}_${i}_label%`, lore, `eterloja item ${c.placeholder} ${i}`, id ? `orbit:${key === 'auras' ? 'aura' : 'skin'}/${id}` : '', preview ? `aura previa ${i}` : '');
  }
  s += menuItem(4, 'NETHER_STAR', '<white><bold>Saldo: %orbitloja_balance% Éteres', c.nota.map((line) => (line ? '<gray>' + line : '')), 'eterloja saldo');
  s += menuItem(49, 'ARROW', '<red><bold>Voltar', ['<gray>Volta à loja'], 'eterloja');
  return s;
}

function write(file, content) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, content, 'utf8');
}

write(path.join(root, 'resources/drawn/eterloja/dialog.yml'), drawMain());
write(path.join(root, 'resources/custommenus/eterloja.yml'), menuMain());
for (const key of Object.keys(CATS)) {
  write(path.join(root, `resources/custommenus/eterloja_${key}.yml`), menuCategory(key));
}
console.log('Menus gerados: draw principal e 3 menus CustomMenus (emotes desligados; auras e skins sem draw).');
