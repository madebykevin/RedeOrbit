import fs from 'node:fs';
import path from 'node:path';

const project = 'E:/RedeOrbit/orbit-crates';
const pack = 'E:/RedeOrbit/resource-pack/RedeOrbit-Tags';
const config = fs.readFileSync(path.join(project, 'config.yml'), 'utf8');
const errors = [];

const seasonal = config.split(/^  supernova:/m, 1)[0].split(/^    rewards:\s*$/m).at(-1);
const ids = [...seasonal.matchAll(/^      ([a-z0-9_]+):/gm)].map((m) => m[1]);
const cosmeticIds = [...seasonal.matchAll(/^      [a-z0-9_]+:.*cosmetic-type:/gm)];
if (ids.length !== 40) errors.push(`Esperadas 40 recompensas sazonais; encontradas ${ids.length}.`);
if (new Set(ids).size !== ids.length) errors.push('IDs duplicados no catálogo sazonal.');
if (cosmeticIds.length !== 22) errors.push(`Esperados 22 cosméticos novos; encontrados ${cosmeticIds.length}.`);

const itemModels = [...config.matchAll(/item-model:\s*"?(orbit:[a-z0-9_./-]+)/g)].map((m) => m[1]);
for (const id of itemModels) {
  const definition = path.join(pack, 'assets/orbit/items', id.slice(id.indexOf(':') + 1)) + '.json';
  if (!fs.existsSync(definition)) { errors.push(`Definição de item ausente: ${id}`); continue; }
  try {
    const item = JSON.parse(fs.readFileSync(definition, 'utf8'));
    const modelId = item.model?.model;
    if (!modelId?.startsWith('orbit:')) { errors.push(`Modelo inválido em ${definition}`); continue; }
    const modelFile = path.join(pack, 'assets/orbit/models/item', modelId.slice(modelId.indexOf(':') + 1).replace(/^item\//, '')) + '.json';
    if (!fs.existsSync(modelFile)) { errors.push(`Modelo ausente: ${modelId}`); continue; }
    const model = JSON.parse(fs.readFileSync(modelFile, 'utf8'));
    for (const texture of Object.values(model.textures ?? {})) {
      if (typeof texture !== 'string' || !texture.startsWith('orbit:')) continue;
      const png = path.join(pack, 'assets/orbit/textures/item', texture.slice(texture.indexOf(':') + 1).replace(/^item\//, '')) + '.png';
      if (!fs.existsSync(png)) errors.push(`Textura ausente: ${texture}`);
    }
  } catch (error) { errors.push(`JSON inválido em ${definition}: ${error.message}`); }
}

const cosmeticRoot = path.join(pack, 'assets/orbit/textures/item/seasonal/cosmetics');
for (const id of ids.filter((name) => seasonal.includes(`cosmetic-id: "sazonal.natal.2026.${name}"`))) {
  const file = path.join(cosmeticRoot, `${id}.png`);
  if (!fs.existsSync(file)) continue;
  const png = fs.readFileSync(file);
  if (png.subarray(0, 8).toString('hex') !== '89504e470d0a1a0a' || png.readUInt32BE(16) !== 64 || png.readUInt32BE(20) !== 64) {
    errors.push(`PNG inválido ou fora de 64x64: ${file}`);
  }
}

const keys = ['natalina', 'nebulosa', 'singularidade', 'antimateria', 'supernova'];
for (const key of keys) {
  const id = `orbit:crates/keys/${key}`;
  if (!itemModels.includes(id)) errors.push(`Chave sem item-model configurado: ${key}`);
}

if (errors.length) {
  console.error(errors.join('\n'));
  process.exitCode = 1;
} else {
  console.log(`OK: ${ids.length} recompensas, ${cosmeticIds.length} cosméticos, ${new Set(itemModels).size} item-models referenciados e cinco chaves.`);
}
