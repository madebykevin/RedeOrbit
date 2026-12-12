package net.redeorbit.custommenus;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;

final class MenuStore {
    private final File folder;
    private final File exports;
    private final File backups;
    private final MenuOverlayPackGenerator overlays;
    private final File packBuiltRevision;
    private final Map<String, MenuDefinition> menus = new TreeMap<>();

    MenuStore(File dataFolder) {
        folder = new File(dataFolder, "menus"); exports = new File(dataFolder, "exports"); backups = new File(dataFolder, "backups");
        folder.mkdirs(); exports.mkdirs(); backups.mkdirs(); overlays = new MenuOverlayPackGenerator(dataFolder);
        packBuiltRevision = new File(dataFolder, "pack-output/pack-built-revision.txt"); reload();
    }

    Collection<MenuDefinition> all() { return Collections.unmodifiableCollection(menus.values()); }
    MenuDefinition get(String id) { return menus.get(id.toLowerCase(Locale.ROOT)); }
    boolean contains(String id) { return get(id) != null; }
    String generatedPackRevision() { return overlays.revision(); }
    String builtPackRevision() {
        try { return Files.exists(packBuiltRevision.toPath()) ? Files.readString(packBuiltRevision.toPath(), java.nio.charset.StandardCharsets.UTF_8).trim() : ""; }
        catch (IOException ex) { return ""; }
    }

    void reload() {
        Map<String, MenuDefinition> loaded = new TreeMap<>();
        File[] files = folder.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (files == null) { menus.clear(); regenerateOverlays(); return; }
        Arrays.sort(files, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        for (File file : files) {
            String id = file.getName().substring(0, file.getName().length() - 4).toLowerCase(Locale.ROOT);
            if (!validId(id)) continue;
            try { loaded.put(id, read(file, id)); }
            catch (RuntimeException ex) { System.err.println("[CustomMenus] Ignoring invalid menu " + file.getName() + ": " + ex.getMessage()); }
        }
        menus.clear(); menus.putAll(loaded); regenerateOverlays();
    }

    MenuDefinition create(String id) {
        String key = id.toLowerCase(Locale.ROOT);
        if (!validId(key) || contains(key)) return null;
        MenuDefinition menu = new MenuDefinition(key);
        if (!save(menu)) return null;
        menus.put(key, menu); return menu;
    }

    boolean save(MenuDefinition menu) {
        if (!validId(menu.id) || menu.rows < 1 || menu.rows > 6 || menu.columns < 1 || menu.columns > 9) return false;
        try { write(menu, new File(folder, menu.id + ".yml")); menus.put(menu.id, menu); regenerateOverlays(); return true; }
        catch (IOException ex) { return false; }
    }

    boolean delete(String id) {
        MenuDefinition menu = get(id);
        if (menu == null) return false;
        File source = new File(folder, menu.id + ".yml");
        try {
            String stamp = Instant.now().toString().replace(':', '-');
            Files.move(source.toPath(), new File(backups, menu.id + "-" + stamp + ".yml").toPath(), StandardCopyOption.REPLACE_EXISTING);
            menus.remove(menu.id); regenerateOverlays(); return true;
        } catch (IOException ex) { return false; }
    }

    MenuDefinition duplicate(String sourceId, String targetId) {
        MenuDefinition source = get(sourceId);
        if (source == null || !validId(targetId) || contains(targetId)) return null;
        MenuDefinition copy = source.copyAs(targetId.toLowerCase(Locale.ROOT));
        copy.title = source.title + " <gray>(cópia)";
        return save(copy) ? copy : null;
    }

    boolean exportMenu(String id) {
        MenuDefinition menu = get(id);
        if (menu == null) return false;
        try { Files.copy(new File(folder, menu.id + ".yml").toPath(), new File(exports, menu.id + ".yml").toPath(), StandardCopyOption.REPLACE_EXISTING); return true; }
        catch (IOException ex) { return false; }
    }

    MenuDefinition importMenu(String id) {
        String key = id.toLowerCase(Locale.ROOT);
        File file = new File(exports, key + ".yml");
        if (!validId(key) || contains(key) || !file.isFile()) return null;
        try {
            MenuDefinition menu = read(file, key);
            return save(menu) ? menu : null;
        } catch (RuntimeException ex) { return null; }
    }

    private MenuDefinition read(File file, String id) {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        MenuDefinition menu = new MenuDefinition(id);
        menu.title = yaml.getString("title", menu.title);
        menu.rows = yaml.getInt("rows", 3);
        if (menu.rows < 1 || menu.rows > 6) throw new IllegalArgumentException("rows deve estar entre 1 e 6");
        menu.columns = yaml.getInt("columns", 9);
        if (menu.columns < 1 || menu.columns > 9) throw new IllegalArgumentException("columns deve estar entre 1 e 9");
        menu.permission = yaml.getString("permission", "");
        try { menu.appearance = MenuDefinition.Appearance.valueOf(yaml.getString("appearance.style", "VANILLA").toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException ex) { menu.appearance = MenuDefinition.Appearance.VANILLA; }
        menu.scope = normalizeScope(yaml.getString("scope", inferScope(id)));
        ConfigurationSection slotAppearances = yaml.getConfigurationSection("appearance.slots");
        if (slotAppearances != null) for (String key : slotAppearances.getKeys(false)) {
            try {
                int slot = Integer.parseInt(key);
                MenuDefinition.SlotAppearance value = MenuDefinition.SlotAppearance.valueOf(slotAppearances.getString(key, "DEFAULT").toUpperCase(Locale.ROOT));
                if (slot >= 0 && slot < menu.rows * 9 && value != MenuDefinition.SlotAppearance.DEFAULT) menu.slotAppearances.put(slot, value);
            } catch (IllegalArgumentException ignored) { }
        }
        ConfigurationSection items = yaml.getConfigurationSection("items");
        if (items == null) return menu;
        for (String rawSlot : items.getKeys(false)) {
            int slot;
            try { slot = Integer.parseInt(rawSlot); } catch (NumberFormatException ex) { continue; }
            if (slot < 0 || slot >= menu.rows * 9) continue;
            ConfigurationSection section = items.getConfigurationSection(rawSlot);
            if (section == null) continue;
            Material material = Material.matchMaterial(section.getString("material", "PAPER"));
            if (material == null || !material.isItem() || material.isAir()) material = Material.PAPER;
            MenuDefinition.MenuItem item = new MenuDefinition.MenuItem();
            item.material = material; item.amount = Math.max(1, Math.min(material.getMaxStackSize(), section.getInt("amount", 1)));
            item.name = section.getString("name", ""); item.lore = new ArrayList<>(section.getStringList("lore"));
            item.permission = section.getString("permission", ""); item.world = section.getString("world", "");
            item.glow = section.getBoolean("glow", false); item.hidden = section.getBoolean("hidden", false);
            item.useHeldItem = section.getBoolean("use-held-item", false);
            item.showNativeInfo = section.getBoolean("show-native-info", false);
            String heldItem = section.getString("held-item", "");
            if (!heldItem.isBlank()) try { item.heldItem = ItemStack.deserializeBytes(Base64.getDecoder().decode(heldItem)); }
            catch (RuntimeException ex) { System.err.println("[CustomMenus] Ignoring invalid held-item in " + file.getName() + " slot " + rawSlot); }
            if (item.heldItem == null) item.useHeldItem = false;
            if (section.contains("custom-model-data")) item.customModelData = section.getInt("custom-model-data");
            item.itemModel = section.getString("item-model", "").trim();
            ConfigurationSection actions = section.getConfigurationSection("actions");
            if (actions != null) for (String click : actions.getKeys(false)) {
                List<MenuDefinition.MenuAction> list = new ArrayList<>();
                for (Map<?, ?> raw : actions.getMapList(click)) {
                    Object type = raw.get("type"), value = raw.get("value");
                    if (type != null) list.add(new MenuDefinition.MenuAction(String.valueOf(type).toUpperCase(Locale.ROOT), value == null ? "" : String.valueOf(value)));
                }
                if (!list.isEmpty()) item.actions.put(click.toLowerCase(Locale.ROOT), list);
            }
            menu.items.put(slot, item);
        }
        return menu;
    }

    private void write(MenuDefinition menu, File target) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("id", menu.id); yaml.set("title", menu.title); yaml.set("rows", menu.rows); yaml.set("columns", menu.columns); yaml.set("scope", normalizeScope(menu.scope));
        yaml.set("appearance.style", menu.appearance.name());
        for (Map.Entry<Integer, MenuDefinition.SlotAppearance> slot : menu.slotAppearances.entrySet())
            if (slot.getValue() != MenuDefinition.SlotAppearance.DEFAULT && slot.getKey() >= 0 && slot.getKey() < menu.rows * 9)
                yaml.set("appearance.slots." + slot.getKey(), slot.getValue().name());
        yaml.set("permission", blankToNull(menu.permission));
        for (Map.Entry<Integer, MenuDefinition.MenuItem> entry : menu.items.entrySet()) {
            MenuDefinition.MenuItem item = entry.getValue();
            if (entry.getKey() < 0 || entry.getKey() >= menu.rows * 9) continue;
            String path = "items." + entry.getKey();
            yaml.set(path + ".material", item.material.name()); yaml.set(path + ".amount", item.amount);
            yaml.set(path + ".name", blankToNull(item.name)); yaml.set(path + ".lore", item.lore.isEmpty() ? null : item.lore);
            yaml.set(path + ".permission", blankToNull(item.permission)); yaml.set(path + ".world", blankToNull(item.world));
            yaml.set(path + ".glow", item.glow); yaml.set(path + ".hidden", item.hidden); if (item.customModelData != null) yaml.set(path + ".custom-model-data", item.customModelData);
            if (item.itemModel != null && !item.itemModel.isBlank()) yaml.set(path + ".item-model", item.itemModel);
            yaml.set(path + ".use-held-item", item.useHeldItem && item.heldItem != null);
            yaml.set(path + ".show-native-info", item.showNativeInfo);
            yaml.set(path + ".held-item", item.heldItem == null ? null : Base64.getEncoder().encodeToString(item.heldItem.serializeAsBytes()));
            for (Map.Entry<String, List<MenuDefinition.MenuAction>> actions : item.actions.entrySet()) {
                List<Map<String, String>> serialized = new ArrayList<>();
                for (MenuDefinition.MenuAction action : actions.getValue()) {
                    Map<String, String> data = new LinkedHashMap<>(); data.put("type", action.type()); data.put("value", action.value()); serialized.add(data);
                }
                yaml.set(path + ".actions." + actions.getKey(), serialized);
            }
        }
        Path destination = target.toPath();
        Path temporary = Files.createTempFile(destination.getParent(), menu.id, ".tmp");
        try {
            yaml.save(temporary.toFile());
            try { Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException ex) { Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temporary); }
    }

    private void regenerateOverlays() {
        try { overlays.generate(menus.values()); }
        catch (IOException ex) { System.err.println("[CustomMenus] Falha ao gerar texturas limpas: " + ex.getMessage()); }
    }

    static boolean validId(String id) { return id != null && id.matches("[a-z0-9_-]{1,32}"); }
    static String normalizeScope(String scope) { String value=scope==null?"global":scope.trim().toLowerCase(Locale.ROOT);return value.matches("[a-z0-9_-]{1,32}")?value:"global"; }
    static String inferScope(String id) {
        String key=id==null?"":id.toLowerCase(Locale.ROOT);
        if(key.equals("smp")||key.startsWith("smp_")||key.startsWith("orbit_smp")||key.startsWith("orbitm_"))return "smp";
        if(key.equals("randomkits")||key.startsWith("randomkits_")||key.startsWith("random_kits"))return "randomkits";
        if(key.equals("lobby")||key.startsWith("lobby_")||Set.of("modos","minigames","aventura").contains(key))return "lobby";
        return "global";
    }
    private static String blankToNull(String value) { return value == null || value.isBlank() ? null : value; }
}
