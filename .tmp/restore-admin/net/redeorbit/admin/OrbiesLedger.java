/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.configuration.file.YamlConfiguration
 *  org.bukkit.plugin.java.JavaPlugin
 */
package net.redeorbit.admin;

import java.io.File;
import java.io.IOException;
import java.util.UUID;
import net.redeorbit.admin.OrbiesService;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

final class OrbiesLedger
implements OrbiesService {
    private final JavaPlugin plugin;
    private final File file;
    private final YamlConfiguration data;

    OrbiesLedger(JavaPlugin javaPlugin) {
        this.plugin = javaPlugin;
        this.file = new File(javaPlugin.getDataFolder(), "economy/orbies.yml");
        this.data = YamlConfiguration.loadConfiguration((File)this.file);
    }

    @Override
    public synchronized long balance(UUID uUID) {
        return uUID == null ? 0L : Math.max(0L, this.data.getLong("balances." + String.valueOf(uUID), 0L));
    }

    @Override
    public synchronized boolean deposit(UUID uUID, long l) {
        if (uUID == null || l <= 0L) {
            return false;
        }
        long l2 = this.balance(uUID);
        if (Long.MAX_VALUE - l2 < l) {
            return false;
        }
        this.data.set("balances." + String.valueOf(uUID), (Object)(l2 + l));
        return this.save();
    }

    @Override
    public synchronized boolean withdraw(UUID uUID, long l) {
        if (uUID == null || l <= 0L) {
            return false;
        }
        long l2 = this.balance(uUID);
        if (l2 < l) {
            return false;
        }
        this.data.set("balances." + String.valueOf(uUID), (Object)(l2 - l));
        return this.save();
    }

    private boolean save() {
        try {
            File file = this.file.getParentFile();
            if (file != null && !file.exists() && !file.mkdirs()) {
                throw new IOException("N\u00e3o foi poss\u00edvel criar pasta de economia");
            }
            this.data.save(this.file);
            return true;
        }
        catch (IOException iOException) {
            this.plugin.getLogger().warning("Falha ao salvar saldo de Orbies: " + iOException.getMessage());
            return false;
        }
    }
}

