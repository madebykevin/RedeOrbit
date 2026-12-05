import fs from 'node:fs';
import {spawn} from 'node:child_process';
fs.copyFileSync('orbit-admin/promocoes.yml','.orbit-test/plugins/OrbitAdmin/promocoes.yml');
const log=fs.createWriteStream('.orbit-test/orbit-admin-validation.log');
const p=spawn('java',['-Xms512M','-Xmx1G','-jar','paper.jar','--nogui'],{cwd:'.orbit-test',windowsHide:true});
let passed=false,started=false;
const timer=setTimeout(()=>{p.stdin.write('stop\n');process.exitCode=1},90000);
for(const stream of [p.stdout,p.stderr])stream.on('data',b=>{
 log.write(b);const s=b.toString();
 if(/OrbitAdmin|ERROR|Exception/.test(s))console.log(s.trim());
 if(s.includes('ORBIT_PROBE_PASS'))passed=true;
 if(!started&&s.includes('Done (')){started=true;setTimeout(()=>p.stdin.write('lp export orbit-admin-verificado\n'),4000);setTimeout(()=>p.stdin.write('stop\n'),7000);}
});
p.on('exit',code=>{clearTimeout(timer);log.end();console.log('Provas:',passed?'PASS':'FAIL','Exit:',code);if(!passed||code)process.exitCode=1;});
