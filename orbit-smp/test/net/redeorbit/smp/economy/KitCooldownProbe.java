package net.redeorbit.smp.economy;

import java.nio.file.Files;
import java.util.List;
import java.util.UUID;

public final class KitCooldownProbe {
    public static void main(String[] args) throws Exception {
        var dir=Files.createTempDirectory("orbit-kits-probe");
        var file=dir.resolve("economy.db").toFile();
        UUID account=UUID.randomUUID();
        try(EconomyStore store=new EconomyStore(file,0)) {
            var claim=store.beginKitClaim(account,"eclipse",60_000,List.of(new byte[]{1})).get();
            if(claim.orderId()==null)throw new AssertionError("legacy kit claim should be accepted");
            long before=store.kitCooldownRemaining(account,"eclipse",60_000).get();
            if(before<=0||before>60_000)throw new AssertionError("cooldown query should return remaining millis");
            int migrated=store.migrateLegacyKitCooldowns().get();
            if(migrated!=1)throw new AssertionError("legacy cooldown should migrate once");
            long namespaced=store.kitCooldownRemaining(account,"smp:eclipse",60_000).get();
            if(namespaced<=0||namespaced>60_000)throw new AssertionError("namespaced SMP cooldown should preserve remaining time");
            var skywars=store.beginKitClaim(account,"skywars:eclipse",30_000,List.of(new byte[]{2})).get();
            if(skywars.orderId()==null)throw new AssertionError("different mode should have independent kit claim");
            long skywarsRemaining=store.kitCooldownRemaining(account,"skywars:eclipse",30_000).get();
            if(skywarsRemaining<=0||skywarsRemaining>30_000)throw new AssertionError("mode-scoped cooldown should persist independently");
            if(store.migrateLegacyKitCooldowns().get()!=0)throw new AssertionError("cooldown migration should be idempotent");
        }
        try(var paths=Files.newDirectoryStream(dir)){for(var path:paths)Files.deleteIfExists(path);}
        Files.deleteIfExists(dir);
        System.out.println("OrbitKits cooldown probe: 6 checks passed");
    }
}
