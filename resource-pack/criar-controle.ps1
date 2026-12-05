$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression
Add-Type -TypeDefinition @'
using System;
using System.IO;
using System.IO.Compression;
using System.Text;

public static class OrbitGamepadPng {
    const int W=32, H=32;
    static readonly byte[] Pixels=new byte[W*H*4];
    static void Set(int x,int y,uint c) {
        if(x<0||x>=W||y<0||y>=H)return;
        int i=(y*W+x)*4;
        Pixels[i]=(byte)(c>>16); Pixels[i+1]=(byte)(c>>8); Pixels[i+2]=(byte)c; Pixels[i+3]=(byte)(c>>24);
    }
    static void Rect(int x,int y,int w,int h,uint c) { for(int py=y;py<y+h;py++)for(int px=x;px<x+w;px++)Set(px,py,c); }
    static void Poly(int[,] p,uint color) {
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            bool inside=false;
            for(int i=0,j=p.GetLength(0)-1;i<p.GetLength(0);j=i++){
                int ax=p[i,0],ay=p[i,1],bx=p[j,0],by=p[j,1];
                if((ay>y)!=(by>y)&&x<(bx-ax)*(y-ay)/(double)(by-ay)+ax)inside=!inside;
            }
            if(inside)Set(x,y,color);
        }
    }
    static void U32(Stream s,uint n){s.WriteByte((byte)(n>>24));s.WriteByte((byte)(n>>16));s.WriteByte((byte)(n>>8));s.WriteByte((byte)n);}
    static uint Crc(byte[] bytes){uint c=0xffffffff;foreach(byte b in bytes){c^=b;for(int k=0;k<8;k++)c=(c&1)!=0?0xedb88320^(c>>1):c>>1;}return c^0xffffffff;}
    static void Chunk(Stream output,string name,byte[] data){byte[] type=Encoding.ASCII.GetBytes(name);U32(output,(uint)data.Length);output.Write(type,0,4);output.Write(data,0,data.Length);byte[] all=new byte[type.Length+data.Length];Buffer.BlockCopy(type,0,all,0,4);Buffer.BlockCopy(data,0,all,4,data.Length);U32(output,Crc(all));}
    public static void Create(string path){
        uint dark=0xff1b083e,purple=0xff6f1ddc,light=0xffbf84ff,white=0xfff4e7ff,cyan=0xff36e1f4,gold=0xffffcc3e,pink=0xffff51c9;
        Poly(new int[,]{{4,10},{8,7},{13,8},{19,8},{24,7},{28,10},{30,21},{26,27},{22,27},{18,23},{14,23},{10,27},{6,27},{2,21}},dark);
        Poly(new int[,]{{5,11},{9,9},{13,10},{19,10},{23,9},{27,11},{28,20},{25,25},{22,25},{18,21},{14,21},{10,25},{7,25},{4,20}},purple);
        Rect(7,6,5,3,dark);Rect(8,7,3,2,light);Rect(21,6,5,3,dark);Rect(22,7,3,2,light);
        Rect(7,14,3,11,dark);Rect(3,18,11,3,dark);Rect(8,15,2,9,white);Rect(5,18,9,2,white);
        Rect(21,13,3,3,cyan);Rect(25,17,3,3,gold);Rect(20,20,3,3,pink);Rect(16,14,2,2,light);Rect(16,18,2,2,light);
        byte[] raw=new byte[H*(1+W*4)];for(int y=0;y<H;y++)Buffer.BlockCopy(Pixels,y*W*4,raw,y*(1+W*4)+1,W*4);
        byte[] deflated;using(var ms=new MemoryStream()){using(var z=new DeflateStream(ms,CompressionMode.Compress,true))z.Write(raw,0,raw.Length);deflated=ms.ToArray();}
        byte[] compressed=new byte[deflated.Length+6];compressed[0]=0x78;compressed[1]=0x9c;Buffer.BlockCopy(deflated,0,compressed,2,deflated.Length);
        uint a=1,b=0;foreach(byte value in raw){a=(a+value)%65521;b=(b+a)%65521;}uint adler=(b<<16)|a;int tail=compressed.Length-4;compressed[tail]=(byte)(adler>>24);compressed[tail+1]=(byte)(adler>>16);compressed[tail+2]=(byte)(adler>>8);compressed[tail+3]=(byte)adler;
        using(var output=File.Create(path)){
            output.Write(new byte[]{137,80,78,71,13,10,26,10},0,8);
            byte[] header=new byte[13];header[0]=0;header[1]=0;header[2]=0;header[3]=W;header[4]=0;header[5]=0;header[6]=0;header[7]=H;header[8]=8;header[9]=6;
            Chunk(output,"IHDR",header);Chunk(output,"IDAT",compressed);Chunk(output,"IEND",Array.Empty<byte>());
        }
    }
}
'@
$asset = Join-Path $PSScriptRoot 'RedeOrbit-Tags/assets/orbit/textures/item/controller.png'
New-Item -ItemType Directory -Path (Split-Path $asset -Parent) -Force | Out-Null
[OrbitGamepadPng]::Create($asset)
