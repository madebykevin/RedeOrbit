import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';

const pack = 'resource-pack/RedeOrbit-Tags';
const source = 'resource-pack/rank-badges';
const ranks = [
  ['dono','DONO','A855F7',900,0xe001],
  ['gerente','GERENTE','00B86B',850,0xe02b],
  ['admin','ADMIN','FF4500',800,0xe002],
  ['mod','MODERADOR','195BFF',750,0xe029],
  ['suporte','SUPORTE','FF168A',700,0xe003],
  ['parceiro','PARCEIRO','FF7799',600,0xe004],
  ['oblivion','OBLIVION','D9A542',500,0xe005],
  ['quasar','QUASAR','39B4D0',400,0xe006],
  ['astral','ASTRAL','9562D8',300,0xe007],
  ['eclipse','ECLIPSE','DB536B',200,0xe008],
];
const provider = [];
const manifest = [];
const groups = {};
fs.mkdirSync(path.join(pack, 'assets/minecraft/textures/tags'), { recursive: true });

for (const [id, label, hex, priority, glyphCode] of ranks) {
  const image = path.join(source, `${id}.png`);
  if (!fs.existsSync(image)) throw new Error(`Emblema ausente: ${image}`);
  const png = fs.readFileSync(image);
  if (png.subarray(0, 8).toString('hex') !== '89504e470d0a1a0a') throw new Error(`PNG inválido: ${image}`);
  const width = png.readUInt32BE(16);
  const height = png.readUInt32BE(20);
  const glyph = String.fromCharCode(glyphCode);
  const displayHeight = 8;
  const displayAscent = 7;
  const displayWidth = Math.round(width * displayHeight / height);
  fs.copyFileSync(image, path.join(pack, 'assets/minecraft/textures/tags', `${id}.png`));
  provider.push({ type: 'bitmap', file: `tags/${id}.png`, ascent: displayAscent, height: displayHeight, chars: [glyph] });
  const alias = glyphCode === 0xe029 ? 0xe02a : glyphCode + 0x1f;
  provider.push({ type: 'bitmap', file: `tags/${id}.png`, ascent: displayAscent, height: displayHeight, chars: [String.fromCharCode(alias)] });
  const nodes = [{ type: 'prefix', key: `prefix.${priority + 1000}.&f${glyph} `, value: true }];
  const permissions = {
    dono: ['worldguard.*'],
    admin: ['worldguard.*'],
    mod: ['worldguard.notify','worldguard.region.wand','worldguard.region.list','worldguard.region.select.*','worldguard.region.info.*','worldguard.region.define','worldguard.region.redefine.*','worldguard.region.remove.*','worldguard.region.setpriority.*','worldguard.region.setparent.*','worldguard.region.flag.*','worldguard.region.addmember.*','worldguard.region.addowner.*','worldguard.region.removemember.*','worldguard.region.removeowner.*'],
    suporte: ['worldguard.notify','worldguard.region.wand','worldguard.region.list','worldguard.region.list.own','worldguard.region.info.own.*','worldguard.region.select.*'],
  }[id] ?? [];
  for (const permission of permissions) nodes.push({ type: 'permission', key: permission, value: true });
  groups[id] = { nodes };
  manifest.push({ id, label, hex: `#${hex}`, glyph, priority: priority + 1000, width: displayWidth, height: displayHeight });
}

const fontFile = path.join(pack, 'assets/minecraft/font/default.json');
const font = JSON.parse(fs.readFileSync(fontFile, 'utf8'));
const roleCodepoints = new Set(provider.flatMap((entry) => entry.chars.flatMap((row) => [...row].map((char) => char.codePointAt(0)))));
const roleImage = /^(?:minecraft:)?tags\/(dono|gerente|admin|mod|suporte|parceiro|oblivion|quasar|astral|eclipse)\.png$/;
const preserved = font.providers.filter((entry) => {
  if (roleImage.test(entry.file) || /^orbit:font\/(dono|gerente|admin|mod|suporte|parceiro|oblivion|quasar|astral|eclipse)\.png$/.test(entry.file)) return false;
  return !(entry.chars ?? []).some((row) => [...row].some((char) => roleCodepoints.has(char.codePointAt(0))));
});
font.providers = [...provider, ...preserved];
fs.writeFileSync(fontFile, `${JSON.stringify(font, null, 2)}\n`);
fs.writeFileSync('resource-pack/tags.json', `${JSON.stringify(manifest, null, 2)}\n`);
const lpPath = 'plugins/LuckPerms/orbit-tags-visuais.json.gz';
let data = { metadata: { generatedBy: 'Rede Orbit', generatedAt: new Date().toISOString() }, groups: {}, tracks: {}, users: {} };
if (fs.existsSync(lpPath)) {
  try { data = JSON.parse(zlib.gunzipSync(fs.readFileSync(lpPath)).toString('utf8')); } catch {}
}
data.groups = { ...(data.groups ?? {}), ...groups };
data.metadata = { ...(data.metadata ?? {}), generatedBy: 'Rede Orbit', generatedAt: new Date().toISOString() };
fs.writeFileSync(lpPath, zlib.gzipSync(JSON.stringify(data)));
fs.writeFileSync('resource-pack/reverter-tags-console.txt', manifest.map((rank) => `lp group ${rank.id} meta removeprefix ${rank.priority}`).join('\n') + '\n');
const visualPrefixCommands = ranks.map(([id, label, hex, priority, glyphCode]) => {
  const glyph = String.fromCharCode(glyphCode);
  return `lp group ${id} meta setprefix ${priority + 1000} "&f${glyph} "`;
});
fs.writeFileSync('resource-pack/atualizar-prefixos-tags-console.txt', `${visualPrefixCommands.join('\n')}\n`);
const migrationFile = 'migrar-cargos-premium-console.txt';
if (fs.existsSync(migrationFile)) {
  let migration = fs.readFileSync(migrationFile, 'utf8');
  migration = migration.replace(/# Importa prefixes bitmap novos em modo aditivo;[^\r\n]*\r?\nlp import orbit-tags-visuais/, '# Aplica prefixes bitmap sem importar nem sobrescrever dados do LuckPerms.\n' + visualPrefixCommands.join('\n'));
  fs.writeFileSync(migrationFile, migration);
}
console.log(`Fonte bitmap atualizada: ${ranks.length} cargos (inclui Gerente e Moderador); glifos alheios preservados.`);
