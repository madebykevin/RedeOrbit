import fs from 'node:fs';
import {spawn} from 'node:child_process';
const p=spawn('java',['-Xms512M','-Xmx1G','-jar','paper.jar','--nogui'],{cwd:'.orbit-test',windowsHide:true});
const out=fs.createWriteStream('.orbit-test/tags-visuais.log');
let ready=false;
const timer=setTimeout(()=>{p.stdin.write('stop\n');process.exitCode=1},120000);
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
async function check(){
 p.stdin.write('lp import orbit-tags-visuais\n');await sleep(3000);
 for(const id of ['dono','admin','suporte','parceiro','oblivion','quasar','astral','eclipse']){p.stdin.write(`lp group ${id} meta info\n`);await sleep(200)}
 p.stdin.write('lp export orbit-tags-verificado\n');await sleep(1500);p.stdin.write('stop\n');
}
for(const s of [p.stdout,p.stderr])s.on('data',b=>{out.write(b);if(/ERROR|Exception/.test(b.toString()))console.log(b.toString());if(!ready&&b.toString().includes('Done (')){ready=true;check()}});
p.on('exit',code=>{clearTimeout(timer);out.end();console.log('Teste finalizado:',code);if(code)process.exitCode=1});
