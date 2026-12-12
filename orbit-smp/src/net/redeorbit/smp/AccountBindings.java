package net.redeorbit.smp;

import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Keeps the SMP account id fixed per player name. The id derived from the AuthMe registration
 * date changes when a player is registered again, which orphaned balances and progress. The first
 * id seen for a name is saved and reused from then on, so the account survives a new registration.
 */
final class AccountBindings {
    private final File file;
    private final Map<String, UUID> bound = new ConcurrentHashMap<>();

    AccountBindings(File file) {
        this.file = file;
        if (!file.isFile()) return;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        for (String name : yaml.getKeys(false)) {
            try { bound.put(name.toLowerCase(Locale.ROOT), UUID.fromString(yaml.getString(name, ""))); }
            catch (IllegalArgumentException ignored) { }
        }
    }

    /** Returns the id bound to the name, binding {@code derived} when the name is new. */
    UUID bind(String name, UUID derived) {
        String key = name.toLowerCase(Locale.ROOT);
        UUID existing = bound.get(key);
        if (existing != null) return existing;
        UUID previous = bound.putIfAbsent(key, derived);
        if (previous != null) return previous;
        save();
        return derived;
    }

    private synchronized void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<String, UUID> entry : bound.entrySet()) yaml.set(entry.getKey(), entry.getValue().toString());
        try { yaml.save(file); } catch (IOException ignored) { }
    }
}
