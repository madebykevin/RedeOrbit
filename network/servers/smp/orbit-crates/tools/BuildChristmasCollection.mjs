import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';

const project = 'E:/RedeOrbit/orbit-crates';
const pack = 'E:/RedeOrbit/resource-pack/RedeOrbit-Tags';
const rewards = [
  ['gorro_bom_velhinho','Gorro do Bom Velhinho','Rara','CARVED_PUMPKIN','accessory_head','gorro_bom_velhinho','gorro','Faixa branca, dobra lateral e pompom nevado.'],
  ['chifres_rudolph','Chifres de Rudolph','Épica','RABBIT_HIDE','accessory_head','chifres_rudolph','chifres','Par de galhos castanhos com folhas e nariz rubi.'],
  ['aurora_natal','Aurora de Natal','Lendária','NETHER_STAR','aura','aurora_natal','aurora','Flocos, estrelas douradas e partículas ciano ao redor.'],
  ['pegadas_polo_norte','Pegadas do Polo Norte','Rara','SNOWBALL','trail','pegadas_polo_norte','pegadas','Flocos breves acompanham seus passos sem alterar blocos.'],
  ['estrela_vespera','Estrela da Véspera','Épica','NETHER_STAR','accessory_head','estrela_vespera','estrela','Estrela dourada flutua junto à cabeça, sem emitir luz real.'],
  ['mini_boneco_neve','Mini Boneco de Neve','Lendária','SNOW_BLOCK','pet','mini_boneco_neve','boneco','Companheiro visual que segue você; não ataca nem coleta itens.'],
  ['duende_bolso','Duende de Bolso','Lendária','EMERALD','pet','duende_bolso','duende','Companheiro visual do Polo Norte; não interage com o mundo.'],
  ['treno_bolso','Trenó de Bolso','Épica','MINECART','companion','treno_bolso','treno','Mini trenó flutua atrás de você; não pode ser montado.'],
  ['explosao_natalina','Explosão Natalina','Épica','FIREWORK_STAR','kill_effect','explosao_natalina','explosao','Flocos, presentes visuais e estrelas em abates válidos; sem dano.'],
  ['nevasca_festiva','Nevasca Festiva','Lendária','SNOWFLAKE','win_effect','nevasca_festiva','nevasca','Nevasca visual para evento de vitória compatível.'],
  ['espirito_natalino','Espírito Natalino','Comum','NAME_TAG','title','espirito_natalino','espirito','Título verde e vermelho; não altera cargo nem permissões.'],
  ['guardiao_noite_feliz','Guardião da Noite Feliz','Rara','NAME_TAG','title','guardiao_noite_feliz','guardiao','Título dourado, branco e vermelho-escuro.'],
  ['sino_desejos','Sino dos Desejos','Rara','BELL','gadget','sino_desejos','sino','Toque de sino e estrelas; recarga configurável de 15 s.'],
  ['presente_misterioso','Presente Misterioso','Comum','CHEST','gadget','presente_misterioso','presente','Presente visual temporário; não gera itens nem abre caixas.'],
  ['cachecol_solsticio','Cachecol do Solstício','Rara','RABBIT_HIDE','accessory_body','cachecol_solsticio','cachecol','Faixas vermelhas e neve acompanham o tronco.'],
  ['tiara_flocos','Tiara dos Flocos','Comum','IRON_NUGGET','accessory_head','tiara_flocos','tiara','Tiara prateada com três flocos azul-gelo.'],
  ['coroa_vespera','Coroa da Véspera','Épica','GOLD_INGOT','accessory_head','coroa_vespera','coroa','Coroa simétrica dourada com rubis e detalhes de pinheiro.'],
  ['lanterna_polo','Lanterna do Polo','Rara','LANTERN','accessory_hand','lanterna_polo','lanterna','Acessório visual dourado e azul; não substitui item segurado.'],
  ['rastro_estrelas','Rastro de Estrelas','Épica','FIREWORK_STAR','trail','rastro_estrelas','rastro','Partículas douradas e brancas breves ao caminhar.'],
  ['teleporte_aurora','Teleporte da Aurora','Lendária','ENDER_EYE','teleport_effect','teleporte_aurora','teleporte','Ciano, flocos e estrelas em teleportes confirmados.'],
  ['raposinha_artica','Raposinha Ártica','Lendária','FOX_SPAWN_EGG','pet','raposinha_artica','raposa','Companheira visual branca; não ataca nem coleta itens.'],
  ['pinguim_neves','Pinguim das Neves','Lendária','TURTLE_EGG','pet','pinguim_neves','pinguim','Companheiro visual que segue você sem colisão ou drops.'],
];

const palettes = {
  red:['#861c28','#c62828','#f05b62','#f2f8ff'], green:['#163e30','#247447','#62bd74','#e5b751'], gold:['#7b4b16','#c89026','#f3d45c','#fff2b0'], ice:['#163c60','#277fa4','#70d8fa','#f2f8ff'], purple:['#32175d','#6c31b0','#a855f7','#ead6ff'], snow:['#557f93','#b9eafa','#f2f8ff','#ffffff'], ginger:['#512c1b','#9b5228','#d99b54','#fff0d0']
};
const colors = {gorro_bom_velhinho:'red',chifres_rudolph:'green',aurora_natal:'ice',pegadas_polo_norte:'snow',estrela_vespera:'gold',mini_boneco_neve:'snow',duende_bolso:'green',treno_bolso:'red',explosao_natalina:'red',nevasca_festiva:'ice',espirito_natalino:'green',guardiao_noite_feliz:'gold',sino_desejos:'gold',presente_misterioso:'red',cachecol_solsticio:'red',tiara_flocos:'ice',coroa_vespera:'gold',lanterna_polo:'gold',rastro_estrelas:'gold',teleporte_aurora:'purple',raposinha_artica:'snow',pinguim_neves:'snow'};

const size=64, rgba=Buffer.alloc(size*size*4);
function px(x,y,c,a=255){ if(x<0||y<0||x>=size||y>=size)return; const i=(y*size+x)*4; const h=c.replace('#',''); rgba[i]=parseInt(h.slice(0,2),16);rgba[i+1]=parseInt(h.slice(2,4),16);rgba[i+2]=parseInt(h.slice(4,6),16);rgba[i+3]=a; }
function rect(x,y,w,h,c){for(let yy=y;yy<y+h;yy++)for(let xx=x;xx<x+w;xx++)px(xx,yy,c);}
function line(x1,y1,x2,y2,c,t=2){let dx=Math.abs(x2-x1),sx=x1<x2?1:-1,dy=-Math.abs(y2-y1),sy=y1<y2?1:-1,err=dx+dy;while(true){rect(x1-Math.floor(t/2),y1-Math.floor(t/2),t,t,c);if(x1===x2&&y1===y2)break;let e=2*err;if(e>=dy){err+=dy;x1+=sx}if(e<=dx){err+=dx;y1+=sy}}}
function poly(points,c){const minY=Math.max(0,Math.min(...points.map(p=>p[1]))),maxY=Math.min(63,Math.max(...points.map(p=>p[1])));for(let y=minY;y<=maxY;y++){let xs=[];for(let i=0;i<points.length;i++){const [x1,y1]=points[i],[x2,y2]=points[(i+1)%points.length];if((y1<=y&&y2>y)||(y2<=y&&y1>y))xs.push(x1+(y-y1)*(x2-x1)/(y2-y1));}xs.sort((a,b)=>a-b);for(let i=0;i+1<xs.length;i+=2)for(let x=Math.ceil(xs[i]);x<=Math.floor(xs[i+1]);x++)px(x,y,c)}}
function circle(cx,cy,r,c){for(let y=-r;y<=r;y++)for(let x=-r;x<=r;x++)if(x*x+y*y<=r*r)px(cx+x,cy+y,c)}
function sparkle(cx,cy,r,c){poly([[cx,cy-r],[cx+2,cy-2],[cx+r,cy],[cx+2,cy+2],[cx,cy+r],[cx-2,cy+2],[cx-r,cy],[cx-2,cy-2]],c)}
function icon(id,p){
  const [dark,mid,light,white]=p;
  switch(id){
    case 'gorro_bom_velhinho': poly([[17,39],[22,21],[39,14],[47,18],[45,45],[20,46]],mid);poly([[21,39],[24,23],[38,17],[43,20],[42,39]],'#c62828');rect(19,39,26,7,white);circle(43,17,5,white);rect(17,46,30,4,dark);break;
    case 'chifres_rudolph': rect(27,35,10,16,'#70441f');line(30,38,18,25,'#70441f',5);line(20,27,15,17,'#70441f',4);line(21,28,26,18,'#70441f',4);line(34,38,46,25,'#70441f',5);line(44,27,39,17,'#70441f',4);line(44,27,50,18,'#70441f',4);circle(22,44,5,'#bd202e');rect(22,49,20,3,mid);break;
    case 'aurora_natal': for(let x=15;x<50;x+=8){for(let y=12;y<51;y++){const wave=Math.sin((y+x)*.18)*4;px(x+Math.round(wave),y,[light,white,mid][Math.floor((y+x)/8)%3]);}}for(let i=0;i<8;i++)sparkle(17+i*5,18+(i*11)%30,4,white);break;
    case 'pegadas_polo_norte': for(const [x,y] of [[23,23],[38,38]]){rect(x,y,12,18,white);rect(x+2,y+14,18,9,light);rect(x+1,y+2,10,12,mid);}sparkle(47,18,5,white);break;
    case 'estrela_vespera': poly([[32,10],[37,25],[53,25],[40,34],[45,51],[32,41],[19,51],[23,35],[11,25],[27,25]],dark);poly([[32,14],[36,27],[49,27],[39,34],[43,47],[32,39],[21,47],[25,34],[15,27],[28,27]],light);circle(32,32,5,white);break;
    case 'mini_boneco_neve': circle(32,23,13,white);circle(32,42,17,white);rect(26,25,3,3,dark);rect(36,25,3,3,dark);poly([[32,29],[42,32],[32,34]],'#ef8b25');rect(19,34,26,5,'#c62828');rect(23,10,18,4,dark);rect(26,4,12,8,dark);line(16,42,8,34,'#70441f',3);line(48,42,56,34,'#70441f',3);break;
    case 'duende_bolso': rect(21,27,22,24,mid);rect(18,34,28,5,'#c62828');rect(23,22,18,8,'#f1c89a');circle(31,20,10,'#f0c79d');poly([[20,16],[28,4],[42,16]],mid);circle(28,19,2,dark);circle(36,19,2,dark);rect(26,50,5,6,dark);rect(35,50,5,6,dark);rect(41,36,12,12,'#c62828');rect(44,33,6,4,goldFor(id));break;
    case 'treno_bolso': poly([[12,33],[50,33],[43,46],[19,46]],mid);rect(16,27,32,8,'#c62828');rect(20,24,9,9,white);rect(32,21,9,12,light);rect(13,47,39,4,light);circle(20,53,4,dark);circle(44,53,4,dark);break;
    case 'explosao_natalina': for(let i=0;i<12;i++){const a=i*Math.PI/6;line(32+Math.round(Math.cos(a)*8),32+Math.round(Math.sin(a)*8),32+Math.round(Math.cos(a)*25),32+Math.round(Math.sin(a)*25),i%3===0?white:(i%3===1?light:mid),3);}circle(32,32,9,white);rect(27,28,10,9,'#c62828');break;
    case 'nevasca_festiva': for(let i=0;i<7;i++){const x=16+(i*17)%34,y=15+(i*23)%35;line(x-6,y,x+6,y,white,2);line(x,y-6,x,y+6,light,2);line(x-4,y-4,x+4,y+4,white,1);line(x+4,y-4,x-4,y+4,light,1);}break;
    case 'espirito_natalino': circle(32,32,20,mid);rect(29,17,6,30,light);rect(17,29,30,6,white);sparkle(32,32,8,white);break;
    case 'guardiao_noite_feliz': poly([[32,9],[38,22],[53,24],[42,34],[45,50],[32,42],[19,50],[22,34],[11,24],[26,22]],light);circle(32,30,7,white);rect(30,39,4,9,dark);break;
    case 'sino_desejos': rect(23,20,18,5,light);poly([[22,25],[42,25],[46,43],[18,43]],goldFor(id));rect(16,43,32,5,dark);circle(32,49,5,mid);rect(28,14,8,6,white);sparkle(17,17,5,white);break;
    case 'presente_misterioso': rect(16,24,32,28,'#c62828');rect(13,20,38,8,light);rect(28,20,8,32,white);rect(13,33,38,6,greenFor());poly([[32,21],[21,16],[22,10],[30,13],[32,21],[34,13],[42,10],[43,16]],greenFor());break;
    case 'cachecol_solsticio': for(let i=0;i<5;i++)rect(18+i*6,18,5,27,i%2?'#f2f8ff':'#c62828');rect(18,42,28,8,mid);for(let x=20;x<46;x+=5)rect(x,50,2,7,white);break;
    case 'tiara_flocos': poly([[14,42],[17,25],[23,32],[31,18],[39,32],[47,24],[50,42]],light);rect(15,41,35,5,dark);for(const x of [23,32,41]){line(x,25,x,35,white,2);line(x-5,30,x+5,30,white,2);line(x-3,27,x+3,33,white,1);line(x+3,27,x-3,33,white,1);}break;
    case 'coroa_vespera': poly([[14,47],[14,25],[23,34],[31,15],[39,34],[50,23],[50,47]],light);rect(13,45,39,7,goldFor(id));rect(20,39,7,6,'#c62828');rect(29,39,7,6,mid);rect(38,39,7,6,'#c62828');for(const x of [16,31,48])circle(x,24,3,white);break;
    case 'lanterna_polo': rect(20,22,24,30,dark);rect(24,27,16,20,light);rect(27,31,10,12,white);rect(17,20,30,5,goldFor(id));rect(17,50,30,5,goldFor(id));line(23,20,26,12,goldFor(id),3);line(41,20,38,12,goldFor(id),3);line(26,12,38,12,goldFor(id),3);sparkle(32,37,5,white);break;
    case 'rastro_estrelas': for(let i=0;i<6;i++){const x=17+i*6,y=18+(i*13)%28;sparkle(x,y,5,i%2?white:light);}line(16,50,49,50,dark,2);break;
    case 'teleporte_aurora': for(let x=21;x<=43;x+=5){line(x,47,x+((x%2)?-4:4),17,light,3);}poly([[32,12],[47,31],[32,52],[17,31]],dark);poly([[32,17],[42,31],[32,47],[22,31]],purpleFor());circle(32,31,5,white);break;
    case 'raposinha_artica': poly([[15,28],[17,12],[28,20],[38,20],[49,12],[50,28],[47,46],[37,53],[25,51],[17,42]],white);poly([[18,19],[20,30],[27,23]],light);poly([[40,23],[47,19],[45,30]],light);rect(21,29,22,14,white);circle(25,30,2,dark);circle(39,30,2,dark);poly([[30,34],[34,34],[32,38]],'#85c7e8');rect(25,43,15,5,'#c62828');break;
    case 'pinguim_neves': circle(32,32,20,dark);rect(24,22,16,25,white);circle(32,20,14,dark);rect(20,12,25,5,'#c62828');rect(25,5,14,10,'#c62828');rect(28,14,8,5,white);circle(27,22,2,white);circle(37,22,2,white);poly([[29,26],[35,26],[32,31]],'#f28b20');rect(22,49,8,5,'#f28b20');rect(35,49,8,5,'#f28b20');rect(23,38,18,4,greenFor());break;
  }
  // pixel highlights and dark outline keep each sprite legible in inventory and roulette.
  for(let x=8;x<56;x++) { if(rgba[(10*size+x)*4+3]) px(x,10,dark); }
}
function goldFor(){return '#e5b751'} function greenFor(){return '#247447'} function purpleFor(){return '#a855f7'}
function crc32(buf){let c=~0;for(const b of buf){c^=b;for(let k=0;k<8;k++)c=(c>>>1)^((c&1)?0xedb88320:0)}return (~c)>>>0}
function png(){const rows=[];for(let y=0;y<size;y++){rows.push(0);for(let x=0;x<size;x++)for(let ch=0;ch<4;ch++)rows.push(rgba[(y*size+x)*4+ch]);}const chunk=(type,data)=>{const t=Buffer.from(type),len=Buffer.alloc(4);len.writeUInt32BE(data.length);const body=Buffer.concat([t,data]),crc=Buffer.alloc(4);crc.writeUInt32BE(crc32(body));return Buffer.concat([len,body,crc]);};const ih=Buffer.alloc(13);ih.writeUInt32BE(size,0);ih.writeUInt32BE(size,4);ih[8]=8;ih[9]=6;return Buffer.concat([Buffer.from([137,80,78,71,13,10,26,10]),chunk('IHDR',ih),chunk('IDAT',zlib.deflateSync(Buffer.from(rows))),chunk('IEND',Buffer.alloc(0))]);}

const itemRoot=path.join(pack,'assets/orbit/items/seasonal/cosmetics');
const modelRoot=path.join(pack,'assets/orbit/models/item/seasonal/cosmetics');
const textureRoot=path.join(pack,'assets/orbit/textures/item/seasonal/cosmetics');
for(const dir of [itemRoot,modelRoot,textureRoot])fs.mkdirSync(dir,{recursive:true});
for(const [id,name,rarity,material,type,model,motif,lore] of rewards){
  rgba.fill(0); icon(id,palettes[colors[id]]);
  const texture=`orbit:item/seasonal/cosmetics/${id}`;
  fs.writeFileSync(path.join(textureRoot,`${id}.png`),png());
  fs.writeFileSync(path.join(itemRoot,`${id}.json`),JSON.stringify({model:{type:'minecraft:model',model:`orbit:item/seasonal/cosmetics/${id}`}},null,2)+'\n');
  const modelJson={parent:'minecraft:block/block',textures:{particle:texture,layer0:texture},elements:[{from:[0,0,7],to:[16,16,9],faces:{north:{texture:'#layer0',uv:[0,0,16,16]},south:{texture:'#layer0',uv:[0,0,16,16]},east:{texture:'#layer0',uv:[0,0,1,16]},west:{texture:'#layer0',uv:[0,0,1,16]},up:{texture:'#layer0',uv:[0,0,16,1]},down:{texture:'#layer0',uv:[0,0,16,1]}}}],display:{gui:{rotation:[30,225,0],translation:[0,0,0],scale:[0.65,0.65,0.65]},ground:{translation:[0,3,0],scale:[0.35,0.35,0.35]},fixed:{rotation:[0,0,0],translation:[0,0,0],scale:[0.55,0.55,0.55]},thirdperson_righthand:{rotation:[0,90,-35],translation:[0,1,0],scale:[0.55,0.55,0.55]},firstperson_righthand:{rotation:[0,45,0],translation:[0,0,0],scale:[0.55,0.55,0.55]}}};
  fs.writeFileSync(path.join(modelRoot,`${id}.json`),JSON.stringify(modelJson,null,2)+'\n');
}

const configPath=path.join(project,'config.yml');
let config=fs.readFileSync(configPath,'utf8');
const missing=rewards.filter(([id])=>!new RegExp(`^      ${id}:`, 'm').test(config));
if(missing.length){
  const lines=['      # Coleção cosmética de Natal 2026; todos os desbloqueios persistem na coleção do jogador.'];
  for(const [id,name,rarity,material,type,model,motif,lore] of missing){
    const escapedName=name.replaceAll('"','\\"');
    const escapedLore=lore.replaceAll('"','\\"');
    const weight=rarity==='Comum'?2.4:rarity==='Rara'?1.6:rarity==='Épica'?1.0:0.65;
    const slot=({accessory_head:'accessory_head',accessory_body:'accessory_body',accessory_hand:'accessory_hand',pet:'pet',companion:'companion',aura:'aura',trail:'trail'})[type]??type;
    lines.push(`      ${id}: {weight: ${weight}, rarity: "${rarity}", material: ${material}, amount: 1, name: "<gradient:#c62828:#e5b751><bold>${escapedName}</bold></gradient>", lore: ["<gray>${escapedLore}"], item-model: "orbit:seasonal/cosmetics/${id}", cosmetic-id: "sazonal.natal.2026.${id}", cosmetic-type: "${type}", cosmetic-slot: "${slot}"}`);
  }
  const marker='  supernova:';
  const at=config.indexOf(marker);
  if(at<0)throw new Error('Não encontrei começo da próxima caixa para inserir cosméticos.');
  config=config.slice(0,at)+lines.join('\n')+'\n'+config.slice(at);
  fs.writeFileSync(configPath,config,'utf8');
}

console.log(`Coleção natalina: ${rewards.length} cosméticos. Novos registros YAML: ${missing.length}. PNGs e modelos: ${rewards.length} de cada.`);
