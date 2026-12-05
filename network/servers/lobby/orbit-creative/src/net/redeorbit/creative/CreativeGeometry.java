package net.redeorbit.creative;

import java.util.*;

final class CreativeGeometry {
    record Cell(int x,int z) {}
    record Bounds(int minX,int maxX,int minZ,int maxZ) {
        boolean contains(int x,int z){return x>=minX&&x<=maxX&&z>=minZ&&z<=maxZ;}
    }
    private CreativeGeometry() {}

    static Cell cellFor(int blockX,int blockZ,int pitch){return new Cell(Math.floorDiv(blockX,pitch),Math.floorDiv(blockZ,pitch));}
    static boolean insideCell(int blockX,int blockZ,int plotSize,int pitch){return Math.floorMod(blockX,pitch)<plotSize&&Math.floorMod(blockZ,pitch)<plotSize;}
    static Bounds plotBounds(Collection<Cell> cells,int plotSize,int pitch){
        if(cells.isEmpty())throw new IllegalArgumentException("empty plots");
        int minX=cells.stream().mapToInt(Cell::x).min().orElseThrow();
        int maxX=cells.stream().mapToInt(Cell::x).max().orElseThrow();
        int minZ=cells.stream().mapToInt(Cell::z).min().orElseThrow();
        int maxZ=cells.stream().mapToInt(Cell::z).max().orElseThrow();
        return new Bounds(minX*pitch,maxX*pitch+plotSize-1,minZ*pitch,maxZ*pitch+plotSize-1);
    }
    static boolean rectangular(Collection<Cell> cells){
        if(cells.isEmpty())return false;
        int minX=cells.stream().mapToInt(Cell::x).min().orElseThrow(),maxX=cells.stream().mapToInt(Cell::x).max().orElseThrow();
        int minZ=cells.stream().mapToInt(Cell::z).min().orElseThrow(),maxZ=cells.stream().mapToInt(Cell::z).max().orElseThrow();
        return (long)(maxX-minX+1)*(maxZ-minZ+1)==cells.stream().distinct().count();
    }
    static String formation(Collection<Cell> cells){
        int width=cells.stream().mapToInt(Cell::x).max().orElseThrow()-cells.stream().mapToInt(Cell::x).min().orElseThrow()+1;
        int height=cells.stream().mapToInt(Cell::z).max().orElseThrow()-cells.stream().mapToInt(Cell::z).min().orElseThrow()+1;
        return Math.min(width,height)+"x"+Math.max(width,height);
    }
    static Set<Cell> cells(int minX,int maxX,int minZ,int maxZ){
        Set<Cell> cells=new LinkedHashSet<>();for(int x=minX;x<=maxX;x++)for(int z=minZ;z<=maxZ;z++)cells.add(new Cell(x,z));return cells;
    }
}
