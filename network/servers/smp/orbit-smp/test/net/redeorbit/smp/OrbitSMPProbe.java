package net.redeorbit.smp;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public final class OrbitSMPProbe {
    public static void main(String[] args) {
        Instant created=Instant.parse("2026-01-01T00:00:00Z");
        UUID a=AccountIdentity.resolve(Optional.empty(),"Builder",created);
        UUID b=AccountIdentity.resolve(Optional.empty(),"builder",created);
        if(!a.equals(b)) throw new AssertionError("fallback account id must ignore name case");
        UUID changed=AccountIdentity.resolve(Optional.empty(),"Builder",created.plusSeconds(1));
        if(a.equals(changed)) throw new AssertionError("new account record must not inherit identity");
        UUID authoritative=UUID.randomUUID();
        if(!authoritative.equals(AccountIdentity.resolve(Optional.of(authoritative),"Builder",created))) throw new AssertionError("AuthMe UUID must be preferred");
        System.out.println("OrbitSMP identity probe: 3 checks passed");
    }
}
