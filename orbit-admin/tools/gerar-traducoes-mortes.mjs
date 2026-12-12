// Gera orbit-admin/traducoes-ptbr.properties: mensagens de morte (revisadas para pt-BR) + nomes de mobs e itens,
// a partir do pt_br.json oficial do Minecraft. Uso: node gerar-traducoes-mortes.mjs <caminho do pt_br.json>
// O OrbitAdmin usa o arquivo para entregar a mensagem de morte já em português, mesmo com o cliente em outro idioma.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const source = JSON.parse(fs.readFileSync(process.argv[2], 'utf8'));
// Ajustes de português de Portugal para português do Brasil.
const fixes = {
  'death.attack.anvil': 'Uma bigorna esmagou %1$s',
  'death.attack.cactus': 'Um cacto espetou %1$s até a morte',
  'death.attack.cactus.player': '%1$s esbarrou em um cacto enquanto tentava fugir de %2$s',
  'death.attack.drown': '%1$s se afogou',
  'death.attack.drown.player': '%1$s se afogou enquanto tentava fugir de %2$s',
  'death.attack.fall': '%1$s se espatifou no chão',
  'death.attack.fall.player': '%1$s se espatifou no chão enquanto tentava fugir de %2$s',
  'death.attack.freeze': '%1$s congelou até a morte',
  'death.attack.freeze.player': '%2$s congelou %1$s até a morte',
  'death.attack.hotFloor.player': '%1$s entrou em uma zona de perigo por causa de %2$s',
  'death.attack.inFire': '%1$s pegou fogo',
  'death.attack.inWall': '%1$s sufocou dentro de uma parede',
  'death.attack.inWall.player': '%1$s sufocou dentro de uma parede enquanto lutava com %2$s',
  'death.attack.onFire': '%1$s queimou até a morte',
  'death.attack.onFire.item': '%1$s virou cinzas enquanto lutava com %2$s, que usava %3$s',
  'death.attack.onFire.player': '%1$s virou cinzas enquanto lutava com %2$s',
  'death.attack.outsideBorder': '%1$s saiu dos limites deste mundo',
  'death.attack.outsideBorder.player': '%1$s saiu dos limites deste mundo enquanto lutava com %2$s',
  'death.attack.sting': 'Uma abelha ferroou %1$s até a morte',
  'death.attack.sting.item': '%2$s ferroou %1$s até a morte com %3$s',
  'death.attack.sting.player': '%2$s ferroou %1$s até a morte',
  'death.attack.sweetBerryBush': 'Um arbusto de frutas doces espetou %1$s até a morte',
  'death.attack.sweetBerryBush.player': 'Um arbusto de frutas doces espetou %1$s até a morte enquanto tentava fugir de %2$s',
  'death.attack.fallingBlock.player': 'Um bloco esmagou %1$s enquanto lutava com %2$s',
};
const wanted = Object.entries(source).filter(([k]) => /^(death\.|entity\.minecraft\.|item\.minecraft\.)/.test(k));
// MessageFormat: %1$s -> {0}; %s -> {0}; apóstrofo vira '' (o MessageFormat usa ' como escape).
const toMessageFormat = (s) => s.replace(/'/g, "''").replace(/%(\d+)\$s/g, (_, n) => `{${n - 1}}`).replace(/%s/g, '{0}');
const escapeProperties = (s) => s.replace(/\\/g, '\\\\').replace(/\n/g, '\\n');
const lines = ['# Gerado por tools/gerar-traducoes-mortes.mjs. Não edite à mão: ajuste o script e gere de novo.'];
for (const [key, value] of wanted.sort(([a], [b]) => a.localeCompare(b))) {
  lines.push(`${key}=${escapeProperties(toMessageFormat(fixes[key] ?? value))}`);
}
const target = path.join(path.dirname(fileURLToPath(import.meta.url)), '..', 'traducoes-ptbr.properties');
fs.writeFileSync(target, lines.join('\n') + '\n', 'utf8');
console.log(`${wanted.length} chaves em ${target}`);
