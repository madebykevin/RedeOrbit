package net.redeorbit.admin;

import java.util.UUID;

/** Legacy compatibility API for the former Orbies name. */
public interface OrbiesService {
    long balance(UUID playerId);
    boolean deposit(UUID playerId, long amount);
    boolean withdraw(UUID playerId, long amount);
}
