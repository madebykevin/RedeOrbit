import fs from 'node:fs';
import zlib from 'node:zlib';
for (const file of process.argv.slice(2)) {
  const root = JSON.parse(zlib.gunzipSync(fs.readFileSync(file)).toString('utf8'));
  console.log(`FILE ${file}`);
  for (const [name, group] of Object.entries(root.groups ?? {})) {
    const parents=(group.nodes??[]).filter(n=>n.type==='inheritance').map(n=>n.key);
    const perms=(group.nodes??[]).filter(n=>n.type==='permission').map(n=>`${n.value===false?'-':''}${n.key}`);
    console.log(`${name}: parents=${parents.join(',')||'-'} perms=${perms.join(',')||'-'}`);
  }
  for (const [uuid, user] of Object.entries(root.users ?? {})) {
    const parents=(user.nodes??[]).filter(n=>n.type==='inheritance'&&n.value!==false).map(n=>n.key);
    if (parents.length) console.log(`USER ${user.username??uuid}: ${parents.join(',')}`);
  }
}
