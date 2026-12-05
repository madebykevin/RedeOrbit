import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.dirname(fileURLToPath(import.meta.url));
const pack = path.join(root, 'RedeOrbit-Tags');
const configPath = path.join(root, 'bitmap-glyphs.json');
const fontPath = path.join(pack, 'assets/minecraft/font/default.json');
const config = JSON.parse(fs.readFileSync(configPath, 'utf8'));
const font = JSON.parse(fs.readFileSync(fontPath, 'utf8'));

if (!Array.isArray(config.providers) || !Array.isArray(font.providers)) {
  throw new Error('bitmap-glyphs.json e default.json precisam ter uma lista providers.');
}

const ids = new Set();
const codepoints = new Set();
const generated = config.providers.map((entry) => {
  if (!entry.id || ids.has(entry.id)) throw new Error(`ID de glifo ausente ou repetido: ${entry.id ?? '(vazio)'}`);
  ids.add(entry.id);
  if (!entry.file || !Array.isArray(entry.chars) || entry.chars.length === 0) {
    throw new Error(`Glifo ${entry.id} precisa de file e chars.`);
  }
  if (!Number.isInteger(entry.height) || !Number.isInteger(entry.ascent) || entry.height < entry.ascent) {
    throw new Error(`Glifo ${entry.id}: height/ascent inválidos; height deve ser >= ascent.`);
  }

  const chars = entry.chars.map((value) => {
    const isHexCodepoint = /^[0-9A-F]{4,6}$/i.test(value);
    const point = isHexCodepoint ? Number.parseInt(value, 16) : [...value].length === 1 ? value.codePointAt(0) : NaN;
    if (!Number.isInteger(point)) throw new Error(`Use codepoint hexadecimal ou caractere único em ${entry.id}: ${value}`);
    if (point > 0x10ffff || (point >= 0xd800 && point <= 0xdfff)) {
      throw new Error(`Codepoint Unicode inválido em ${entry.id}: ${value}`);
    }
    if (codepoints.has(point)) throw new Error(`Codepoint repetido: U+${point.toString(16).toUpperCase()}`);
    codepoints.add(point);
    return String.fromCodePoint(point);
  }).join('');

  const [, namespace = 'minecraft', assetPath] = entry.file.match(/^(?:([a-z0-9_.-]+):)?([a-z0-9_./-]+\.png)$/i) ?? [];
  if (!assetPath || assetPath.split('/').includes('..')) throw new Error(`Caminho de textura inválido em ${entry.id}: ${entry.file}`);
  const imagePath = path.join(pack, 'assets', namespace, 'textures', assetPath);
  if (!fs.existsSync(imagePath)) throw new Error(`Imagem não encontrada para ${entry.id}: ${imagePath}`);

  return { type: 'bitmap', file: entry.file, ascent: entry.ascent, height: entry.height, chars: [chars] };
});

const managedFiles = new Set(config.providers.map((entry) => entry.file));
let removedProviders = 0;
font.providers = font.providers.filter((provider) => {
  const fileIsManaged = managedFiles.has(provider.file);
  const charsCollide = (provider.chars ?? []).some((row) =>
    [...row].some((char) => codepoints.has(char.codePointAt(0))),
  );
  if (fileIsManaged || charsCollide) {
    removedProviders += 1;
    return false;
  }
  return true;
});
font.providers.push(...generated);
for (const point of codepoints) {
  const owners = font.providers.filter((provider) =>
    (provider.chars ?? []).some((row) => [...row].some((char) => char.codePointAt(0) === point)),
  );
  if (owners.length !== 1) throw new Error(`Codepoint U+${point.toString(16).toUpperCase()} aparece em ${owners.length} providers.`);
}
fs.writeFileSync(fontPath, `${JSON.stringify(font, null, 2)}\n`, 'utf8');
console.log(`Glifos gerados: ${generated.length}; providers substituídos: ${removedProviders}; codepoints: ${[...codepoints].map((point) => `U+${point.toString(16).toUpperCase()}`).join(', ')}`);
