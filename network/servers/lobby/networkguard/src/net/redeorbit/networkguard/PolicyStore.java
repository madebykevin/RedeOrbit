package net.redeorbit.networkguard;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

final class PolicyStore {
    enum Rule { ALLOW, MONITOR, BLOCK }
    private final File file;
    private YamlConfiguration yaml;

    PolicyStore(File file) { this.file = file; reload(); }
    synchronized void reload() { yaml = YamlConfiguration.loadConfiguration(file); }
    synchronized void save() throws IOException { yaml.save(file); }
    synchronized Set<String> worlds() {
        ConfigurationSection section = yaml.getConfigurationSection("worlds");
        return section == null ? Set.of() : new TreeSet<>(String.CASE_INSENSITIVE_ORDER) {{ addAll(section.getKeys(false)); }};
    }
    synchronized void ensureWorld(String world) {
        String path = "worlds." + world;
        if (yaml.contains(path)) return;
        yaml.set(path + ".profile", profileFor(world));
        yaml.set(path + ".rules.combat", "ALLOW");
        yaml.set(path + ".rules.movement", "ALLOW");
        yaml.set(path + ".rules.invalid-packets", "ALLOW");
        yaml.set(path + ".esp.players", false);
        yaml.set(path + ".esp.chests", false);
        yaml.set(path + ".xray.enabled", false);
        yaml.set(path + ".xray.engine", 1);
    }
    synchronized String profile(String world) { return yaml.getString("worlds." + world + ".profile", "custom"); }
    synchronized void profile(String world, String profile) { yaml.set("worlds." + world + ".profile", profile.toLowerCase(Locale.ROOT)); }
    synchronized Rule rule(String world, String check) {
        ensureWorld(world);
        try { return Rule.valueOf(yaml.getString("worlds." + world + ".rules." + check, "MONITOR").toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException ex) { return Rule.MONITOR; }
    }
    synchronized void rule(String world, String check, Rule value) { ensureWorld(world); yaml.set("worlds." + world + ".rules." + check, value.name()); }
    synchronized boolean esp(String world, String kind) { ensureWorld(world); return yaml.getBoolean("worlds." + world + ".esp." + kind, false); }
    synchronized void esp(String world, String kind, boolean enabled) { ensureWorld(world); yaml.set("worlds." + world + ".esp." + kind, enabled); }
    synchronized boolean xray(String world) { ensureWorld(world); return yaml.getBoolean("worlds." + world + ".xray.enabled", false); }
    synchronized int xrayEngine(String world) { ensureWorld(world); return yaml.getInt("worlds." + world + ".xray.engine", 1); }
    synchronized void xray(String world, boolean enabled, int engine) { ensureWorld(world); yaml.set("worlds." + world + ".xray.enabled", enabled); yaml.set("worlds." + world + ".xray.engine", engine); }
    private static String profileFor(String world) {
        String lower = world.toLowerCase(Locale.ROOT);
        if (lower.startsWith("lobby")) return "lobby";
        if (lower.equals("randomkits")) return "randomkits";
        return "survival";
    }
}
