package net.redeorbit.custommenus.api;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.BiPredicate;

/** Public integration surface for other Rede Orbit plugins. */
public interface CustomMenusAPI {
    boolean openMenu(Player player, String menuId);
    boolean openSubmenu(Player player, String menuId);
    /** Re-renders the active menu in place, preserving its current inventory window. */
    boolean refreshMenu(Player player);
    void closeMenu(Player player);
    /** Creates a menu. Slot indices in the item methods are zero-based (0-53). */
    boolean createMenu(String menuId, String title, int rows);
    boolean hasMenu(String menuId);
    boolean hasItem(String menuId, int slot);
    boolean setMenuTitle(String menuId, String miniMessageTitle);
    /** Sets visible logical columns (1-9); unused chest slots remain inaccessible. */
    boolean setMenuColumns(String menuId, int columns);
    /** Sets a menu appearance: VANILLA, CLEAN, or CUSTOM. Requires a matching Orbit resource pack for visuals. */
    boolean setMenuAppearance(String menuId, String appearance);
    /** Sets one slot appearance: DEFAULT, FRAMELESS, FRAMED, or HIDDEN (zero-based slot). */
    boolean setSlotAppearance(String menuId, int slot, String appearance);
    boolean setItem(String menuId, int slot, String material, int amount, String miniMessageName, List<String> miniMessageLore);
    /** Stores a cloned, editable item stack (enchants, data and custom metadata) in this menu slot. */
    boolean setItemStack(String menuId, int slot, ItemStack stack, String miniMessageName, List<String> miniMessageLore, boolean showNativeInfo);
    boolean setItemShowNativeInfo(String menuId, int slot, boolean show);
    boolean setItemMaterial(String menuId, int slot, String material, int amount);
    boolean setItemName(String menuId, int slot, String miniMessageName);
    boolean setItemLore(String menuId, int slot, List<String> miniMessageLore);
    boolean setItemGlow(String menuId, int slot, boolean glow);
    boolean setItemHidden(String menuId, int slot, boolean hidden);
    boolean setItemConditions(String menuId, int slot, String permission, String world);
    boolean setItemCustomModelData(String menuId, int slot, Integer modelData);
    boolean addItemAction(String menuId, int slot, String clickType, String actionId, String value);
    boolean removeItem(String menuId, int slot);
    boolean deleteMenu(String menuId);
    boolean requestChatInput(Player player, String message, String actionId);
    void registerAction(String actionId, BiFunction<Player, String, Boolean> handler);
    /** Supplies per-player item data for menu items whose CUSTOM action uses this ID. */
    void registerDynamicItem(String actionId, BiFunction<Player, String, ItemStack> provider);
    /** Handles clicks on a rendered menu before its configured actions run. Return true when handled. */
    void registerMenuClickHandler(String menuId, BiPredicate<Player, InventoryClickEvent> handler);
    void registerPlaceholder(String placeholderId, Function<Player, String> provider);
}
