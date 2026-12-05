package net.redeorbit.admin;

import java.util.UUID;

/** Moeda premium compartilhada entre todos os lobby_modos da Rede Orbit. */
public interface EthersService {
    long balance(UUID playerId);
    boolean deposit(UUID playerId, long amount);
    boolean withdraw(UUID playerId, long amount);
    boolean transfer(UUID from, UUID to, long amount);
}
