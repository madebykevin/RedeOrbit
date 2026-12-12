import { decode, encode, write, enlarge } from '../resource-pack/lib/pixel.mjs';
const dir = 'E:/RedeOrbit/resource-pack/RedeOrbit-Tags/assets/orbit/textures/item/vip/';
const names = process.argv.slice(3);
const W = 34 * names.length, H = 32, px = Buffer.alloc(W * H * 4);
names.forEach((n, i) => { const img = decode(dir + n + '.png'); for (let y = 0; y < 32; y++) img.px.copy(px, (y * W + i * 34) * 4, y * img.w * 4, (y * img.w + 32) * 4); });
write(process.argv[2], encode(enlarge({ w: W, h: H, px }, 6)));
