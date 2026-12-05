package net.redeorbit.creative;

import java.nio.file.Files;
import java.util.*;

public final class OrbitCreativeCoreProbe {
    public static void main(String[] args) throws Exception {
        check(CreativeGeometry.cellFor(-1,-1,71).equals(new CreativeGeometry.Cell(-1,-1)),"negative grid floor division");
        check(CreativeGeometry.insideCell(63,63,64,71),"plot interior");
        check(!CreativeGeometry.insideCell(64,63,64,71),"street excluded from unmerged plot");
        Set<CreativeGeometry.Cell> four=CreativeGeometry.cells(0,1,0,1);
        check(CreativeGeometry.rectangular(four),"2x2 merge geometry");
        check(CreativeGeometry.formation(four).equals("2x2"),"2x2 label");
        check(!CreativeGeometry.rectangular(Set.of(new CreativeGeometry.Cell(0,0),new CreativeGeometry.Cell(1,1))),"diagonal merge rejected");
        CreativeGeometry.Bounds bounds=CreativeGeometry.plotBounds(four,64,71);
        check(bounds.equals(new CreativeGeometry.Bounds(0,134,0,134)),"merged bounds include only internal roads");

        var file=Files.createTempFile("orbit-creative-test-",".db");UUID owner=UUID.randomUUID();
        try(PlotStore store=new PlotStore(file)){
            PlotStore.Plot free=store.ensureCell(9,-4);long freeId=free.id();
            check(store.ensureCell(9,-4).id()==freeId&&store.countOwned(owner)==0,"free sign keeps stable unclaimed plot id");
            PlotStore.Plot claimed=store.claim(9,-4,owner,"");
            check(claimed.id()==freeId&&store.countOwned(owner)==1,"claim converts sign reservation without changing plot id");
            List<PlotStore.Plot> plots=new ArrayList<>();
            for(CreativeGeometry.Cell c:four)plots.add(store.claim(c.x(),c.z(),owner,""));
            check(store.countOwned(owner)==5,"merged units still count individually");
            String mergeId=UUID.randomUUID().toString();store.merge(plots,mergeId,"2x2");
            check(store.merged(mergeId).size()==4,"merge retains source cells");
            check(store.byId(plots.getFirst().id()).mergeId().equals(mergeId),"merge id persists");
            store.unmerge(mergeId);
            check(store.merged(mergeId).isEmpty(),"unmerge removes live group");
            check(store.byId(plots.getFirst().id()).mergeId()==null,"unmerge retains cells and ownership");
            store.trust(plots,UUID.randomUUID(),"editor");
            check(store.membersEqual(plots),"consistent collaborators persist");
        } finally { Files.deleteIfExists(file);Files.deleteIfExists(file.resolveSibling(file.getFileName()+"-wal"));Files.deleteIfExists(file.resolveSibling(file.getFileName()+"-shm")); }
        System.out.println("OrbitCreative core probe: OK");
    }
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
}
