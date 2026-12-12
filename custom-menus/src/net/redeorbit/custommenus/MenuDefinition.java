package net.redeorbit.custommenus;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.*;

final class MenuDefinition {
    final String id;
    String title = "<dark_purple>Menu Orbit";
    int rows = 3;
    int columns = 9;
    Appearance appearance = Appearance.VANILLA;
    String permission = "";
    String scope = "global";
    final Map<Integer, MenuItem> items = new TreeMap<>();
    final Map<Integer, SlotAppearance> slotAppearances = new TreeMap<>();

    MenuDefinition(String id) { this.id = id; }

    MenuDefinition copyAs(String newId) {
        MenuDefinition copy = new MenuDefinition(newId);
        copy.title = title; copy.rows = rows; copy.columns = columns; copy.appearance = appearance; copy.permission = permission; copy.scope = scope;
        items.forEach((slot, item) -> copy.items.put(slot, item.copy()));
        copy.slotAppearances.putAll(slotAppearances);
        return copy;
    }

    enum Appearance { VANILLA, CLEAN, CUSTOM }
    enum SlotAppearance { DEFAULT, FRAMELESS, FRAMED, HIDDEN }

    static final class MenuItem {
        Material material = Material.PAPER;
        int amount = 1;
        String name = "";
        List<String> lore = new ArrayList<>();
        String permission = "";
        String world = "";
        boolean glow;
        boolean hidden;
        boolean useHeldItem;
        boolean showNativeInfo;
        ItemStack heldItem;
        Integer customModelData;
        /** Modelo de item do resource pack (ex.: orbit:skin/espada-cosmica); vazio usa o do material. */
        String itemModel = "";
        final Map<String, List<MenuAction>> actions = new LinkedHashMap<>();

        MenuItem copy() {
            MenuItem result = new MenuItem();
            result.material = material; result.amount = amount; result.name = name;
            result.lore = new ArrayList<>(lore); result.permission = permission; result.world = world;
            result.glow = glow; result.hidden = hidden; result.customModelData = customModelData; result.itemModel = itemModel;
            result.useHeldItem = useHeldItem; result.showNativeInfo = showNativeInfo;
            result.heldItem = heldItem == null ? null : heldItem.clone();
            actions.forEach((click, list) -> result.actions.put(click, new ArrayList<>(list)));
            return result;
        }
    }

    record MenuAction(String type, String value) {}
}
