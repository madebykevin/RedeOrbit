import fs from 'node:fs';
import path from 'node:path';
const root=process.cwd(), repl=new Map([['vip','eclipse'],['pro','astral'],['overlord','quasar'],['shine','oblivion']]);
const exts=new Set(['.yml','.yaml','.java','.json','.md','.mjs','.ps1','.txt','.properties']);
const skip=new Set(['.git','build','target','logs','world','world_nether','world_the_end','backups','backup','cache','.paper','.orbit-test']);
const roots=['plugins','orbit-admin','orbit-smp','randomkits-plugin','better-nametags','resource-pack','orbit-creative']; let changed=0;
function walk(dir){for(const e of fs.readdirSync(dir,{withFileTypes:true})){if(e.isDirectory()){if(!skip.has(e.name))walk(path.join(dir,e.name));continue;}const f=path.join(dir,e.name);if(!exts.has(path.extname(e.name).toLowerCase()))continue;let s;try{s=fs.readFileSync(f,'utf8')}catch{continue}const n=s.replace(/\b(vip|pro|overlord|shine)\b/gi,m=>{const r=repl.get(m.toLowerCase());if(m===m.toUpperCase())return r.toUpperCase();if(m[0]===m[0].toUpperCase())return r[0].toUpperCase()+r.slice(1);return r});if(n!==s){fs.writeFileSync(f,n,'utf8');changed++;}}}
for(const d of roots)walk(path.join(root,d));
for(const f of ['cargos-console.txt','configurar-cargos.mjs','testar-tags.mjs','REDE-ORBIT.md','WORLDGUARD.md']){
 const file=path.join(root,f);let s=fs.readFileSync(file,'utf8');const n=s.replace(/\b(vip|pro|overlord|shine)\b/gi,m=>{const r=repl.get(m.toLowerCase());if(m===m.toUpperCase())return r.toUpperCase();if(m[0]===m[0].toUpperCase())return r[0].toUpperCase()+r.slice(1);return r});if(n!==s){fs.writeFileSync(file,n,'utf8');changed++;}
}
console.log('Updated rank references in '+changed+' text files.');
