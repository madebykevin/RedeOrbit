package net.redeorbit.cosmetics;

import org.bukkit.Bukkit;

import java.lang.reflect.Method;
import java.util.UUID;

/** Ponte para o serviço de Éteres do OrbitAdmin, por reflexão (sem depender do JAR dele na compilação). */
final class Ethers {
    private Object service;
    private Method balance, withdraw, deposit;

    private boolean resolve() {
        if (service != null) return true;
        try {
            Class<?> type = Class.forName("net.redeorbit.admin.EthersService");
            Object found = Bukkit.getServicesManager().load(type);
            if (found == null) return false;
            balance = type.getMethod("balance", UUID.class);
            withdraw = type.getMethod("withdraw", UUID.class, long.class);
            deposit = type.getMethod("deposit", UUID.class, long.class);
            service = found;
            return true;
        } catch (ReflectiveOperationException | LinkageError e) { return false; }
    }

    boolean available() { return resolve(); }

    long balance(UUID id) {
        if (!resolve()) return 0;
        try { return ((Number) balance.invoke(service, id)).longValue(); } catch (ReflectiveOperationException e) { return 0; }
    }

    boolean withdraw(UUID id, long amount) {
        if (!resolve()) return false;
        try { return Boolean.TRUE.equals(withdraw.invoke(service, id, amount)); } catch (ReflectiveOperationException e) { return false; }
    }

    boolean deposit(UUID id, long amount) {
        if (!resolve()) return false;
        try { return Boolean.TRUE.equals(deposit.invoke(service, id, amount)); } catch (ReflectiveOperationException e) { return false; }
    }
}
