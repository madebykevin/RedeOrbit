package net.redeorbit.admin;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.UUID;

final class OrbiesLedger implements OrbiesService, EthersService {
    private final JavaPlugin plugin;
    private final File file;
    private final YamlConfiguration data;

    OrbiesLedger(JavaPlugin plugin) {
        this.plugin = plugin;
        File primary = new File(plugin.getDataFolder(), "economy/ethers.yml");
        File legacy = new File(plugin.getDataFolder(), "economy/orbies.yml");
        this.file = !primary.exists() && legacy.exists() ? legacy : primary;
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    @Override public synchronized long balance(UUID playerId) {
        return playerId == null ? 0 : Math.max(0, data.getLong("balances." + playerId, 0));
    }

    @Override public synchronized boolean deposit(UUID playerId, long amount) {
        if (playerId == null || amount <= 0) return false;
        long current = balance(playerId);
        if (Long.MAX_VALUE - current < amount) return false;
        data.set("balances." + playerId, current + amount);
        return save();
    }

    @Override public synchronized boolean withdraw(UUID playerId, long amount) {
        if (playerId == null || amount <= 0) return false;
        long current = balance(playerId);
        if (current < amount) return false;
        data.set("balances." + playerId, current - amount);
        return save();
    }

    @Override public synchronized boolean transfer(UUID from, UUID to, long amount) {
        if (from == null || to == null || from.equals(to) || amount <= 0) return false;
        long source = balance(from), target = balance(to);
        if (source < amount || Long.MAX_VALUE - target < amount) return false;
        data.set("balances." + from, source - amount);
        data.set("balances." + to, target + amount);
        return save();
    }

    private boolean save() {
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) throw new IOException("Não foi possível criar pasta de economia");
            data.save(file);
            return true;
        } catch (IOException error) {
            plugin.getLogger().warning("Falha ao salvar saldo de Éteres: " + error.getMessage());
            return false;
        }
    }
}
