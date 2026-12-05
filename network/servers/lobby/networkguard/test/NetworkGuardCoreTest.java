package net.redeorbit.networkguard;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

public final class NetworkGuardCoreTest {
    public static void main(String[] args) throws Exception {
        Path dir=Files.createTempDirectory("networkguard-test");
        Path policyPath=dir.resolve("worlds.yml");
        PolicyStore policies=new PolicyStore(policyPath.toFile());
        policies.ensureWorld("survival");
        policies.rule("survival","reach",PolicyStore.Rule.BLOCK);
        policies.rule("randomkits","combat",PolicyStore.Rule.MONITOR);
        policies.save();
        PolicyStore reloaded=new PolicyStore(policyPath.toFile());
        check(reloaded.rule("survival","reach")==PolicyStore.Rule.BLOCK,"world rule persisted");
        check(reloaded.rule("randomkits","combat")==PolicyStore.Rule.MONITOR,"second world is isolated");
        check(reloaded.profile("survival").equals("survival"),"world profile persisted");

        Path vlPath=dir.resolve("violations.yml"); UUID id=UUID.randomUUID();
        ViolationStore vl=new ViolationStore(vlPath.toFile(),3,100,30,5,1,30); long start=System.currentTimeMillis();
        vl.record(id,"Probe","survival","Reach","flag one",start);
        vl.record(id,"Probe","survival","Reach","flag two",start+1);
        vl.record(id,"Probe","survival","Speed","speed flag",start+2);
        check(vl.levels(id,start+3).get("reach")==2.0,"VL increments by category");
        check(vl.levels(id,start+3).get("speed")==1.0,"checks have separate VL");
        check(vl.levels(id,start+41_000).get("reach")==0.0,"VL decay reaches zero");
        vl.record(id,"Probe","survival","Reach","third",start+4);
        vl.record(id,"Probe","survival","Reach","fourth",start+5);
        check(vl.snapshotHistory().size()==3,"history retention limit");
        vl.save();
        ViolationStore restored=new ViolationStore(vlPath.toFile(),3,100,30,5,1,30);
        check(restored.snapshotHistory().size()==3,"history survives restart");
        check(restored.history(id,10).size()==3,"history binds UUID");
        System.out.println("NetworkGuardCoreTest: 9 assertions passed");
    }
    private static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
}
