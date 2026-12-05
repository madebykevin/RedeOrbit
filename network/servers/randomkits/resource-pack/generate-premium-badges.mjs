// Gera badges compactas de cargos; altura preservada em 11 px.
import fs from 'node:fs';
import zlib from 'node:zlib';

const font = {
  H:['10001','10001','10001','11111','10001','10001','10001'],
  A:['01110','10001','10001','11111','10001','10001','10001'],
  B:['11110','10001','10001','11110','10001','10001','11110'],
  C:['01111','10000','10000','10000','10000','10000','01111'],
  D:['11110','10001','10001','10001','10001','10001','11110'],
  E:['11111','10000','10000','11110','10000','10000','11111'],
  G:['01111','10000','10000','10111','10001','10001','01110'],
  I:['111','010','010','010','010','010','111'],
  L:['10000','10000','10000','10000','10000','10000','11111'],
  M:['10001','11011','10101','10101','10001','10001','10001'],
  N:['10001','11001','10101','10011','10001','10001','10001'],
  O:['01110','10001','10001','10001','10001','10001','01110'],
  P:['11110','10001','10001','11110','10000','10000','10000'],
  Q:['01110','10001','10001','10001','10101','10010','01101'],
  R:['11110','10001','10001','11110','10100','10010','10001'],
  S:['01111','10000','10000','01110','00001','00001','11110'],
  T:['11111','00100','00100','00100','00100','00100','00100'],
  U:['10001','10001','10001','10001','10001','10001','01110'],
  V:['10001','10001','10001','10001','10001','01010','00100'],
  Y:['10001','10001','01010','00100','00100','00100','00100'],
  Z:['11111','00001','00010','00100','01000','10000','11111'],
};

const badges = [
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

const rgb = hex => [1,3,5].map(i => parseInt(hex.slice(i, i + 2), 16));
const mix = (a, b, t) => a.map((v, i) => Math.round(v + (b[i] - v) * t));
const gradient = (stops, t) => {
  const scaled = t * (stops.length - 1);
  const index = Math.min(stops.length - 2, Math.floor(scaled));
  return mix(stops[index], stops[index + 1], scaled - index);
};
const crcTable = Array.from({length:256},(_,n)=>{let c=n;for(let k=0;k<8;k++)c=(c&1)?0xedb88320^(c>>>1):c>>>1;return c>>>0;});
const crc = b => {let c=0xffffffff;for(const v of b)c=crcTable[(c^v)&255]^(c>>>8);return(c^0xffffffff)>>>0;};
const chunk = (type,data) => {const name=Buffer.from(type),len=Buffer.alloc(4),sum=Buffer.alloc(4);len.writeUInt32BE(data.length);sum.writeUInt32BE(crc(Buffer.concat([name,data])));return Buffer.concat([len,name,data,sum]);};

function makeBadge(label, colors) {
  const widths = [...label].map(ch => {
    if (!font[ch]) throw new Error(`Fonte sem glifo: ${ch}`);
    return font[ch][0].length;
  });
  const width = 2 + 4 + widths.reduce((sum, value) => sum + value + 1, 0) - 1 + 4 + 2;
  const height = 11;
  const pixels = Buffer.alloc(width * height * 4);
  const stops = colors.map(rgb);
  const put = (x,y,color) => pixels.set(color,(y*width+x)*4);
  for (let y=0;y<height;y++) for (let x=0;x<width;x++) {
    if ((x===0||x===width-1)&&(y===0||y===height-1)) continue;
    const edge=x===1||x===width-2||y===1||y===height-2;
    const c=gradient(stops,Math.max(0,Math.min(1,(y-2)/(height-5))));
    let shaded=c;
    if (edge&&(x===1||y===1)) shaded=mix(c,[255,255,255],.4);
    if (edge&&(x===width-2||y===height-2)) shaded=mix(c,[0,0,0],.35);
    put(x,y,[...shaded,255]);
  }
  let x=6;
  for (const ch of label) {
    const rows=font[ch];
    for (let y=0;y<7;y++) for (let dx=0;dx<rows[y].length;dx++) if (rows[y][dx]==='1') {
      put(x+dx+1,y+3,[0,0,0,100]);
      put(x+dx,y+2,[255,255,255,255]);
    }
    x+=rows[0].length+1;
  }
  const header=Buffer.alloc(13);header.writeUInt32BE(width);header.writeUInt32BE(height,4);header[8]=8;header[9]=6;
  const raw=Buffer.alloc(height*(1+width*4));for(let y=0;y<height;y++)pixels.copy(raw,y*(1+width*4)+1,y*width*4,(y+1)*width*4);
  return Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',header),chunk('IDAT',zlib.deflateSync(raw)),chunk('IEND',Buffer.alloc(0))]);
}

fs.mkdirSync('resource-pack/rank-badges',{recursive:true});
for (const [id,label,colors] of badges) fs.writeFileSync(`resource-pack/rank-badges/${id}.png`,makeBadge(label,colors));
console.log(`Geradas ${badges.length} tags em gradiente; imagem 11 px de altura preservada.`);
