package net.redeorbit.smp;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Resolves to AuthMe's persistent identity; fallback is scoped to the registered account record. */
public final class AccountIdentity {
    private AccountIdentity() {}
    public static UUID resolve(Optional<UUID> authMeUuid, String registeredName, Instant registeredAt) {
        if (authMeUuid != null && authMeUuid.isPresent()) return authMeUuid.get();
        if (registeredName == null || registeredName.isBlank() || registeredAt == null)
            throw new IllegalArgumentException("Conta autenticada sem identificador estável");
        String key = "rede-orbit:smp:authme:" + registeredName.toLowerCase(java.util.Locale.ROOT) + ":" + registeredAt.toEpochMilli();
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
    }
}
