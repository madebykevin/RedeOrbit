import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const root = path.dirname(fileURLToPath(import.meta.url));
const template = JSON.parse(fs.readFileSync(path.join(root, 'tag-style-template.json'), 'utf8'));
const output = path.join(root, 'tag-configs');
const roles = [
  ['dono','DONO',['#A855F7','#D45CFF','#F0ABFC']],
  ['gerente','GERENTE',['#00B86B','#00E995','#79FFC3']],
  ['admin','ADMIN',['#FF4500','#FF7A00','#FFB347']],
  ['mod','MODERADOR',['#195BFF','#3485FF','#73C5FF']],
  ['suporte','SUPORTE',['#FF168A','#FF4DB8','#FF99D7']],
  ['parceiro','PARCEIRO',['#A72244','#D14E72','#FF7799']],
  ['eclipse','ECLIPSE',['#5B0010','#A20E25','#E5394F']],
  ['astral','ASTRAL',['#7043B8','#9562D8','#BF91F0']],
  ['quasar','QUASAR',['#167F9F','#39B4D0','#81D8E8']],
  ['blazar','BLAZAR',['#A81D68','#F04497','#FFB5D7']],
  ['hypernova','HYPERNOVA',['#073B29','#176B46','#8CE6B0']],
  ['oblivion','OBLIVION',['#AD7929','#D9A542','#F5D17B']],
];

fs.mkdirSync(output, { recursive: true });
const legacyDir = path.join(output, 'legacy');
fs.mkdirSync(legacyDir, { recursive: true });
for (const oldId of ['vip', 'pro', 'overlord', 'shine']) {
  const oldFile = path.join(output, `${oldId}.json`);
  if (fs.existsSync(oldFile)) fs.renameSync(oldFile, path.join(legacyDir, `${oldId}.json`));
}
for (const [id, content, colors] of roles) {
  const config = structuredClone(template);
  config.text.content = content;
  config.text.bold = true;
  config.text.colors.list = [{ hex: '#ffffff', opacity: 1, stop: 0 }];
  config.background.colors.list = colors.map((hex, index) => ({ hex, opacity: 1, stop: index / (colors.length - 1) }));
  fs.writeFileSync(path.join(output, `${id}.json`), `${JSON.stringify(config, null, 2)}\n`);
}

console.log(`Geradas ${roles.length} configurações; texto branco bold e fundo em gradiente de três cores.`);
