import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
const root=process.cwd(), test=path.join(root,'.orbit-test');
const source=path.join(test,'plugins'), dest=path.join(root,'plugins');
const downloads=JSON.parse(fs.readFileSync(path.join(test,'downloads.json'),'utf8'));
for(const name of ['LuckPerms','TAB','LPC',...downloads.map(f=>f.filename)])if(fs.existsSync(path.join(dest,name)))throw Error(`Destino ja existe: ${name}; nao sobrescrever configuracao ativa.`);
const log=fs.readFileSync(path.join(test,'persistence.log'),'utf8');
if(!log.includes('Test exit')&&!log.includes('All RegionFile I/O tasks to complete'))throw Error('Teste ainda nao terminou');
if(/ERROR|Exception/.test(log))throw Error('Revisar erros no teste');
for(const f of downloads){const bytes=fs.readFileSync(path.join(source,f.filename));if(f.hashes?.sha512&&crypto.createHash('sha512').update(bytes).digest('hex')!==f.hashes.sha512)throw Error(`Hash invalido: ${f.filename}`)}
for(const name of ['LuckPerms','TAB','LPC',...downloads.map(f=>f.filename)])fs.cpSync(path.join(source,name),path.join(dest,name),{recursive:true,errorOnExist:true,force:false});
const backup=path.join(root,'backups','antes-cargos');fs.mkdirSync(backup,{recursive:true});
fs.copyFileSync(path.join(root,'server.properties'),path.join(backup,'server.properties'),fs.constants.COPYFILE_EXCL);
const properties=fs.readFileSync(path.join(root,'server.properties'),'utf8').replace(/^motd=.*$/m,'motd=\\u00a75\\u00a7lRede Orbit\\u00a7r\\u00a7f | Multimodos');
fs.writeFileSync(path.join(root,'server.properties'),properties);
console.log('Instalados:',downloads.map(f=>f.filename).join(', '));
console.log('Banco de cargos persistido, configuracoes copiadas e MOTD atualizado. Ativacao no proximo inicio.');
