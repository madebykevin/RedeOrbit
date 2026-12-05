package net.redeorbit.smp.teleport;

import java.nio.file.Files;
import java.util.UUID;

public final class TeleportStoreProbe {
    public static void main(String[] args)throws Exception{
        var dir=Files.createTempDirectory("orbitsmp-teleports");var file=dir.resolve("teleports.db").toFile();UUID player=UUID.randomUUID();
        try(TeleportStore store=new TeleportStore(file)){
            var home=new TeleportStore.Home("base","smp",10.5,70,12.5,90,0);
            check(store.setHome(player,home,1).get()==1,"cria casa");
            check(store.setHome(player,new TeleportStore.Home("mina","smp",20,70,20,0,0),1).get()==0,"limite de casas");
            check(store.setHome(player,new TeleportStore.Home("base","smp_nether",30,65,30,180,0),1).get()==1,"edita casa existente no limite");
            check(store.home(player,"BASE").get().orElseThrow().world().equals("smp_nether"),"nome sem diferenciar maiúsculas");
            check(store.toggleTpaAuto(player).get(),"ativa preferência TPA");
            check(store.tpaAuto(player).get(),"persiste preferência TPA");
            check(store.reserveCooldown(player,"rtp",60).get()==0,"primeiro uso sem espera");
            check(store.reserveCooldown(player,"rtp",60).get()>0,"cooldown repetido bloqueado");
        }
        try(TeleportStore reopened=new TeleportStore(file)){
            check(reopened.homes(player).get().equals(java.util.List.of("base")),"casas persistentes");
            check(reopened.tpaAuto(player).get(),"preferência persistente após reabrir");
            check(reopened.reserveCooldown(player,"rtp",60).get()>0,"cooldown persistente após reabrir");
            check(reopened.deleteHome(player,"base").get(),"remove casa");
        }
        System.out.println("OrbitSMP teleport probe: 12 checks passed");
    }
    private static void check(boolean result,String name){if(!result)throw new AssertionError(name);}
}
