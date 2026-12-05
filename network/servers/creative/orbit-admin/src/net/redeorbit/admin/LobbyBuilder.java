package net.redeorbit.admin;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.data.type.Wall;
import org.bukkit.block.data.type.Lantern;
import org.bukkit.util.Vector;
import java.util.*;

/** Builds a one-shot, medieval fantasy hub in the configured lobby world. */
final class LobbyBuilder {
    private final World w;
    private final int ground;
    private final Random random = new Random(82417);
    private LobbyBuilder(World world, int ground) { this.w=world; this.ground=ground; }

    static Location build(World world) {
        // Raised hub gives the island open sky and a clear silhouette above the flat lobby generator.
        int y=Math.max(world.getMinHeight()+24,80);
        LobbyBuilder b=new LobbyBuilder(world,y);
        b.clearArea(); b.island(); b.plaza(); b.fountain(); b.portal(); b.houses(); b.market(); b.lamps(); b.trees(); b.parkour();
        Location spawn=new Location(world,0.5,y+1,7.5,180,0);
        world.setSpawnLocation(spawn);
        return spawn;
    }
    private void put(int x,int y,int z,Material m){w.getBlockAt(x,y,z).setType(m,false);}
    private void put(int x,int z,Material m){put(x,ground,z,m);}
    private void fill(int x1,int y1,int z1,int x2,int y2,int z2,Material m){
        for(int x=Math.min(x1,x2);x<=Math.max(x1,x2);x++)for(int y=Math.min(y1,y2);y<=Math.max(y1,y2);y++)for(int z=Math.min(z1,z2);z<=Math.max(z1,z2);z++)put(x,y,z,m);
    }
    private void clearArea(){
        for(int x=-58;x<=58;x++)for(int z=-58;z<=58;z++)if(x*x+z*z<=58*58)
            for(int y=ground+1;y<=ground+28;y++)put(x,y,z,Material.AIR);
    }
    private void island(){
        for(int x=-57;x<=57;x++)for(int z=-57;z<=57;z++){
            double r=Math.sqrt(x*x+z*z);if(r>57)continue;
            put(x,ground-1,z,r<53?Material.GRASS_BLOCK:Material.MOSS_BLOCK);
            put(x,ground-2,z,Material.DIRT);put(x,ground-3,z,Material.DIRT);
            int depth=4+(int)Math.max(0,(r-19)/2.2);
            for(int d=4;d<=depth;d++)put(x,ground-d,z,d>12?Material.DEEPSLATE:Material.STONE);
        }
        // Jagged underside makes island read as a floating landmass, not a flat plate.
        for(int i=0;i<16;i++){
            double a=2*Math.PI*i/16;int x=(int)(Math.cos(a)*38),z=(int)(Math.sin(a)*38),len=5+random.nextInt(7);
            for(int d=1;d<=len;d++)for(int dx=-Math.max(0,2-d/3);dx<=Math.max(0,2-d/3);dx++)
                for(int dz=-Math.max(0,2-d/3);dz<=Math.max(0,2-d/3);dz++)put(x+dx,ground-8-d,z+dz,Material.STONE);
        }
    }
    private void plaza(){
        for(int x=-30;x<=30;x++)for(int z=-30;z<=30;z++){
            int r=Math.max(Math.abs(x),Math.abs(z));
            Material m=Material.STONE_BRICKS;
            int pattern=Math.floorMod(x*7+z*11,19);
            if(pattern==0)m=Material.MOSSY_STONE_BRICKS;
            else if(pattern==1)m=Material.COBBLESTONE;
            else if(pattern==2)m=Material.POLISHED_ANDESITE;
            if(r>=28)m=(r==30?Material.DEEPSLATE_BRICKS:(r==29?Material.POLISHED_ANDESITE:Material.STONE_BRICKS));
            if(Math.abs(x)<=2||Math.abs(z)<=2)m=((Math.floorDiv(x,3)+Math.floorDiv(z,3))%2==0)?Material.POLISHED_ANDESITE:Material.STONE_BRICKS;
            put(x,z,m);
        }
        for(int s=-1;s<=1;s+=2){
            for(int n=-10;n<=10;n++){
                put(s*4,ground,n,Material.DEEPSLATE_TILES); put(n,ground,s*4,Material.DEEPSLATE_TILES);
                if(Math.floorMod(n,4)==0){put(s*5,ground,n,Material.MOSSY_STONE_BRICKS);put(n,ground,s*5,Material.MOSSY_STONE_BRICKS);}
            }
        }
        // Low retaining edge and four stair approaches.
        for(int x=-30;x<=30;x++)for(int z=-30;z<=30;z++)if(Math.max(Math.abs(x),Math.abs(z))==30){
            put(x,ground+1,z,Material.STONE_BRICK_WALL);
            if((x+z)%4==0)put(x,ground+2,z,Material.LANTERN);
        }
        for(int n=-3;n<=3;n++)for(int d=0;d<4;d++){
            int x=d==0?n:d==1?n:d==2?-32:32, z=d==0?-32:d==1?32:d==2?n:n;
            put(x,ground,z,Material.STONE_BRICKS);put(x,ground-1,z,Material.COBBLED_DEEPSLATE);
        }
        // Decorative radial inlays around central fountain.
        for(int r=9;r<=10;r++)for(int x=-r;x<=r;x++)for(int z=-r;z<=r;z++)if(x*x+z*z>=r*r-2&&x*x+z*z<=r*r+2)put(x,z,Material.POLISHED_ANDESITE);
    }
    private void fountain(){
        for(int x=-6;x<=6;x++)for(int z=-6;z<=6;z++)if(x*x+z*z<=36){put(x,ground,z,Material.STONE_BRICKS);if(x*x+z*z<=16)put(x,ground,z,Material.WATER);}
        for(int r=5;r<=6;r++)for(int x=-r;x<=r;x++)for(int z=-r;z<=r;z++)if(x*x+z*z>=r*r-2&&x*x+z*z<=r*r+2)put(x,ground+1,z,Material.STONE_BRICK_WALL);
        fill(-1,ground+1,-1,1,ground+3,1,Material.POLISHED_DIORITE);
        put(0,ground+4,0,Material.WATER);put(0,ground+3,0,Material.WATER);
        for(int[] p:new int[][]{{-3,-3},{3,-3},{-3,3},{3,3}}){
            put(p[0],ground+1,p[1],Material.CHISELED_STONE_BRICKS);put(p[0],ground+2,p[1],Material.WALL_TORCH);
        }
        for(int[] p:new int[][]{{-8,0},{8,0},{0,-8},{0,8}}){put(p[0],ground+1,p[1],Material.LANTERN);}
    }
    private void portal(){
        int z=-25;
        // Purple crystal gateway, framed in dark stone and amethyst.
        fill(-1,ground+1,z-1,1,ground+10,z+1,Material.CRYING_OBSIDIAN);
        fill(-2,ground+1,z,-2,ground+9,z,Material.PURPUR_PILLAR);fill(2,ground+1,z,2,ground+9,z,Material.PURPUR_PILLAR);
        fill(-3,ground+9,z,3,ground+10,z,Material.DEEPSLATE_BRICKS);
        fill(-1,ground+2,z,1,ground+8,z,Material.PURPLE_STAINED_GLASS);
        for(int y=ground+2;y<=ground+8;y++){
            put(-4,y,z,Material.AMETHYST_BLOCK);put(4,y,z,Material.AMETHYST_BLOCK);
            put(-5,y,z,Material.PURPUR_BLOCK);put(5,y,z,Material.PURPUR_BLOCK);
        }
        for(int x=-6;x<=6;x++){put(x,ground,z,Material.POLISHED_BLACKSTONE_BRICKS);put(x,ground+1,z,Material.PURPUR_BLOCK);}
        for(int x=-2;x<=2;x++)for(int y=ground+11;y<=ground+14;y++)if(Math.abs(x)+y-ground-11<4)put(x,y,z,Material.AMETHYST_CLUSTER);
        for(int side:new int[]{-1,1}){
            fill(side*7,ground+1,z-2,side*7,ground+6,z+2,Material.POLISHED_BLACKSTONE_BRICKS);
            put(side*7,ground+7,z,Material.LANTERN);
            for(int h=0;h<4;h++)put(side*(8+h),ground+5-h,z,Material.AMETHYST_BLOCK);
        }
    }
    private void houses(){
        house(-21,-21,15,15,true);house(21,-21,15,15,false);house(-21,21,15,15,false);house(21,21,15,15,true);
    }
    private void house(int cx,int cz,int width,int depth,boolean purple){
        int x1=cx-width/2,x2=cx+width/2,z1=cz-depth/2,z2=cz+depth/2;
        fill(x1,ground+1,z1,x2,ground+2,z2,Material.COBBLED_DEEPSLATE);
        fill(x1+1,ground+3,z1+1,x2-1,ground+8,z2-1,Material.SPRUCE_PLANKS);
        for(int x=x1;x<=x2;x++)for(int y=ground+3;y<=ground+9;y++){
            put(x,y,z1,Material.DARK_OAK_LOG);put(x,y,z2,Material.DARK_OAK_LOG);
        }
        for(int z=z1;z<=z2;z++)for(int y=ground+3;y<=ground+9;y++){
            put(x1,y,z,Material.DARK_OAK_LOG);put(x2,y,z,Material.DARK_OAK_LOG);
        }
        for(int y=ground+4;y<=ground+7;y++)for(int x=x1+2;x<=x2-2;x++){
            put(x,y,z1,Material.SPRUCE_PLANKS);put(x,y,z2,Material.SPRUCE_PLANKS);
        }
        for(int x:new int[]{cx-4,cx,cx+4})for(int z:new int[]{cz-4,cz+4})fill(x,ground+3,z,x,ground+9,z,Material.DARK_OAK_LOG);
        // Warm windows and upper gallery.
        for(int side:new int[]{-1,1})for(int x:new int[]{cx-3,cx+3}){
            put(x,ground+5,cz+side*7,Material.YELLOW_STAINED_GLASS);put(x,ground+6,cz+side*7,Material.YELLOW_STAINED_GLASS);
            put(x,ground+5,cz+side*8,Material.SPRUCE_TRAPDOOR);
        }
        for(int z:new int[]{cz-3,cz+3}){put(cx-7,ground+5,z,Material.YELLOW_STAINED_GLASS);put(cx+7,ground+5,z,Material.YELLOW_STAINED_GLASS);}
        // Stepped red/brown roof with contrasting ridge.
        Material roof=purple?Material.PURPLE_TERRACOTTA:Material.RED_TERRACOTTA;
        for(int layer=0;layer<5;layer++){
            int y=ground+10+layer, inset=layer;
            for(int x=x1-inset;x<=x2+inset;x++)for(int z=z1-inset;z<=z2+inset;z++)
                if(x==x1-inset||x==x2+inset||z==z1-inset||z==z2+inset||layer==4)put(x,y,z,roof);
            for(int x=x1-inset;x<=x2+inset;x++){put(x,y,z1-inset,Material.DARK_OAK_PLANKS);put(x,y,z2+inset,Material.DARK_OAK_PLANKS);}
        }
        fill(cx-1,ground+14,cz-1,cx+1,ground+15,cz+1,Material.DARK_OAK_LOG);
        // Lit doorway facing the central courtyard.
        int face=cz<0?1:-1;
        fill(cx-1,ground+3,cz+face*7,cx+1,ground+5,cz+face*7,Material.AIR);
        put(cx-2,ground+5,cz+face*7,Material.LANTERN);put(cx+2,ground+5,cz+face*7,Material.LANTERN);
        for(int n=1;n<=6;n++){put(cx,ground,cz+face*(7+n),Material.COBBLESTONE);if(n<4)put(cx,ground+1,cz+face*(7+n),Material.STONE_BRICKS);}
        fill(cx-1,ground+1,cz-1,cx+1,ground+2,cz+1,Material.SPRUCE_PLANKS);
    }
    private void market(){
        booth(-13,0,Material.PURPLE_WOOL);booth(13,0,Material.MAGENTA_WOOL);booth(0,14,Material.WHITE_WOOL);
        for(int[] p:new int[][]{{-13,0},{13,0},{0,14}}){
            fill(p[0]-2,ground+1,p[1]-2,p[0]+2,ground+1,p[1]+2,Material.SPRUCE_PLANKS);
            for(int dx:new int[]{-2,2})for(int dz:new int[]{-2,2})fill(p[0]+dx,ground+2,p[1]+dz,p[0]+dx,ground+5,p[1]+dz,Material.STRIPPED_SPRUCE_LOG);
        }
    }
    private void booth(int x,int z,Material color){
        for(int dx=-3;dx<=3;dx++)for(int dz=-3;dz<=3;dz++)if(Math.abs(dx)==3||Math.abs(dz)==3)put(x+dx,ground+6,z+dz,color);
        for(int dx:new int[]{-3,3})for(int dz:new int[]{-3,3})fill(x+dx,ground+2,z+dz,x+dx,ground+5,z+dz,Material.SPRUCE_FENCE);
        fill(x-2,ground+2,z-1,x+2,ground+2,z+1,Material.BARREL);
        put(x,ground+3,z,Material.FLOWER_POT);put(x-2,ground+3,z-2,Material.LANTERN);
    }
    private void lamps(){
        for(int[] p:new int[][]{{-17,-12},{17,-12},{-17,12},{17,12},{-11,-17},{11,-17},{-11,17},{11,17},{-27,0},{27,0},{0,-28},{0,28}}){
            fill(p[0],ground+1,p[1],p[0],ground+4,p[1],Material.SPRUCE_FENCE);
            put(p[0],ground+5,p[1],Material.IRON_BARS);put(p[0],ground+6,p[1],Material.LANTERN);
            put(p[0]-1,ground+4,p[1],Material.SPRUCE_FENCE);put(p[0]+1,ground+4,p[1],Material.SPRUCE_FENCE);
        }
    }
    private void trees(){
        for(int i=0;i<48;i++){
            double a=2*Math.PI*i/48.0;int radius=37+random.nextInt(10),x=(int)Math.round(Math.cos(a)*radius),z=(int)Math.round(Math.sin(a)*radius);
            tree(x,z,5+random.nextInt(4));
        }
        // Ground cover, flowers, and mossy ruins in the woodland ring.
        for(int i=0;i<90;i++){
            double a=random.nextDouble()*Math.PI*2;int r=34+random.nextInt(12),x=(int)(Math.cos(a)*r),z=(int)(Math.sin(a)*r);
            Material plant=new Material[]{Material.FERN,Material.SHORT_GRASS,Material.AZURE_BLUET,Material.ALLIUM,Material.LILAC}[random.nextInt(5)];
            put(x,ground+1,z,plant);
        }
    }
    private void tree(int x,int z,int height){
        for(int y=1;y<=height;y++)put(x,ground+y,z,Material.DARK_OAK_LOG);
        for(int dy=-2;dy<=2;dy++)for(int dx=-3;dx<=3;dx++)for(int dz=-3;dz<=3;dz++){
            int d=dx*dx+dz*dz+Math.abs(dy)*2;
            if(d<=12&&!(Math.abs(dx)==3&&Math.abs(dz)==3))put(x+dx,ground+height+dy,z+dz,Material.OAK_LEAVES);
        }
        put(x,ground+height+3,z,Material.OAK_LEAVES);
    }
    private void parkour(){
        int[][] pads={{17,18,2},{20,21,3},{24,23,4},{28,22,5},{31,18,6},{30,13,7},{26,10,8},{21,8,9}};
        for(int[] p:pads){
            int y=ground+p[2];
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)put(p[0]+dx,y,p[1]+dz,(dx==0&&dz==0)?Material.AMETHYST_BLOCK:Material.PURPUR_BLOCK);
            put(p[0],y+1,p[1],Material.AMETHYST_CLUSTER);
        }
        for(int x=15;x<=19;x++){put(x,ground,20,Material.PURPUR_BLOCK);put(x,ground+1,20,Material.IRON_BARS);}
    }
}
