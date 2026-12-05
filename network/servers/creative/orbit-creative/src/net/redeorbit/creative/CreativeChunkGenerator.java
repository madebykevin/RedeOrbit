package net.redeorbit.creative;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.generator.ChunkGenerator;

import java.util.Random;

final class CreativeChunkGenerator extends ChunkGenerator {
    private final int surfaceY;
    private final int plotSize;
    private final int roadWidth;
    private final Material floor;
    private final Material road;
    private final Material roadLine;
    private final Material plotBorder;
    private final int lineEvery;

    CreativeChunkGenerator(int surfaceY, int plotSize, int roadWidth, Material floor,
                           Material road, Material roadLine, Material plotBorder, int lineEvery) {
        this.surfaceY=surfaceY; this.plotSize=plotSize; this.roadWidth=roadWidth;
        this.floor=floor; this.road=road; this.roadLine=roadLine; this.plotBorder=plotBorder; this.lineEvery=Math.max(2,lineEvery);
    }

    @Override
    public ChunkData generateChunkData(World world, Random random, int chunkX, int chunkZ, BiomeGrid biome) {
        ChunkData data=createChunkData(world);
        for(int x=0;x<16;x++) for(int z=0;z<16;z++) {
            int worldX=(chunkX<<4)+x, worldZ=(chunkZ<<4)+z;
            data.setBlock(x,0,z,Material.BEDROCK);
            for(int y=1;y<surfaceY-2;y++) data.setBlock(x,y,z,Material.DIRT);
            data.setBlock(x,surfaceY-2,z,Material.DIRT);
            data.setBlock(x,surfaceY-1,z,Material.DIRT);
            Material top=floor;
            int pitch=plotSize+roadWidth;
            int rx=Math.floorMod(worldX,pitch), rz=Math.floorMod(worldZ,pitch);
            boolean roadX=rx>=plotSize, roadZ=rz>=plotSize;
            if(roadX||roadZ) {
                top=road;
                int middle=plotSize+roadWidth/2;
                if(roadX&&!roadZ&&rx==middle&&Math.floorMod(worldZ,lineEvery)<Math.max(1,lineEvery/2))top=roadLine;
                else if(roadZ&&!roadX&&rz==middle&&Math.floorMod(worldX,lineEvery)<Math.max(1,lineEvery/2))top=roadLine;
            }
            data.setBlock(x,surfaceY,z,top);
            if(!roadX&&!roadZ&&(rx==0||rx==plotSize-1||rz==0||rz==plotSize-1))
                data.setBlock(x,surfaceY+1,z,plotBorder);
        }
        return data;
    }

    @Override public boolean shouldGenerateNoise() { return false; }
    @Override public boolean shouldGenerateSurface() { return false; }
    @Override public boolean shouldGenerateCaves() { return false; }
    @Override public boolean shouldGenerateDecorations() { return false; }
    @Override public boolean shouldGenerateMobs() { return false; }
    @Override public boolean shouldGenerateStructures() { return false; }
}
