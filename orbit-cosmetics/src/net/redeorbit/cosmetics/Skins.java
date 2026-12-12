package net.redeorbit.cosmetics;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Equippable;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

/**
 * Skins de arma e de armadura: o desbloqueio é global, mas a skin só é aplicada a um item que o jogador possui de verdade no
 * servidor onde está (os inventários continuam isolados). O modelo de item só muda com {@code skins.aplicar-modelo: true},
 * depois que o resource pack tiver os modelos {@code orbit:skin/<id>}; sem isso, a skin aparece na descrição do item.
 * Skin de armadura vale para o conjunto: vai para todas as peças vestidas, troca o ícone de cada peça e o visual vestido
 * (componente equippable com o equipment {@code orbit:<id>}).
 *
 * <p>Trava de dono: o item guarda o UUID de quem aplicou a skin. Se o item chega a outro jogador (pegar do chão, tirar
 * de baú, clicar, segurar, entrar no servidor), a skin sai e o item volta ao normal. Assim a skin não passa para ninguém.
 */
final class Skins implements Listener {
    private static final String PREFIX = "Skin: ";
    private static final String LOST = "<gray>A skin deste item pertence a outro jogador e foi removida.";
    private final OrbitCosmetics plugin;
    private final NamespacedKey key;
    private final NamespacedKey ownerKey;

    Skins(OrbitCosmetics plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "skin");
        this.ownerKey = new NamespacedKey(plugin, "skin-dono");
    }

    /** Skin de arma: o material é o da skin (BOW, MACE) ou termina com ele (DIAMOND_SWORD). CROSSBOW não casa com BOW. */
    private boolean fits(Catalog.Item item, ItemStack stack) {
        if (stack == null || stack.getType().isAir() || item.tool() == null || isArmor(item)) return false;
        String type = stack.getType().name();
        return type.equals(item.tool()) || type.endsWith("_" + item.tool());
    }

    static boolean isArmor(Catalog.Item item) { return item != null && "ARMOR".equals(item.tool()); }

    /** Sufixo do ícone da peça no resource pack (orbit:skin/<id><sufixo>); null se não for peça de armadura. */
    private static String pieceSuffix(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return null;
        String type = stack.getType().name();
        if (type.endsWith("_HELMET")) return "-capacete";
        if (type.endsWith("_CHESTPLATE")) return "";
        if (type.endsWith("_LEGGINGS")) return "-calca";
        if (type.endsWith("_BOOTS")) return "-botas";
        return null;
    }

    /** Aplica a skin: arma no item da mão principal; armadura em todas as peças vestidas. Devolve mensagem de erro ou {@code null}. */
    String apply(Player p, Catalog.Item item) {
        if (isArmor(item)) return applyArmor(p, item);
        ItemStack held = p.getInventory().getItemInMainHand();
        if (!fits(item, held)) return "Segure " + toolName(item.tool()) + " na mão principal para aplicar " + item.name() + ".";
        mark(held, p, item, "skin/" + item.id());
        return null;
    }

    private String applyArmor(Player p, Catalog.Item item) {
        PlayerInventory inv = p.getInventory();
        ItemStack[] worn = inv.getArmorContents();
        int applied = 0;
        for (int i = 0; i < worn.length; i++) {
            ItemStack piece = worn[i];
            String suffix = pieceSuffix(piece);
            if (suffix == null) continue;
            mark(piece, p, item, "skin/" + item.id() + suffix);
            if (plugin.getConfig().getBoolean("skins.aplicar-modelo", false)) wear(piece, item.id());
            applied++;
        }
        if (applied == 0) return "Vista pelo menos uma peça de armadura para aplicar " + item.name() + ".";
        inv.setArmorContents(worn);
        return null;
    }

    /** Grava a skin no item (PDC, dono, linha da descrição e, com skins.aplicar-modelo, o modelo do resource pack). */
    private void mark(ItemStack stack, Player owner, Catalog.Item item, String model) {
        ItemMeta meta = stack.getItemMeta();
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, item.id());
        meta.getPersistentDataContainer().set(ownerKey, PersistentDataType.STRING, owner.getUniqueId().toString());
        List<Component> lore = stripSkinLine(meta.lore());
        lore.add(MiniMessage.miniMessage().deserialize("<!italic><gray>" + PREFIX + "<light_purple>" + item.name()));
        meta.lore(lore);
        if (plugin.getConfig().getBoolean("skins.aplicar-modelo", false)) {
            try { meta.setItemModel(new NamespacedKey("orbit", model)); } catch (RuntimeException | LinkageError ignored) { }
        }
        stack.setItemMeta(meta);
    }

    /** Troca o visual vestido da peça (equipment orbit:<id>), mantendo slot, som e regras da peça vanilla. */
    private void wear(ItemStack stack, String id) {
        try {
            Equippable proto = stack.getType().getDefaultData(DataComponentTypes.EQUIPPABLE);
            if (proto == null) return;
            Equippable.Builder builder = Equippable.equippable(proto.slot())
                    .assetId(Key.key("orbit", id))
                    .dispensable(proto.dispensable()).swappable(proto.swappable()).damageOnHurt(proto.damageOnHurt())
                    .equipOnInteract(proto.equipOnInteract()).canBeSheared(proto.canBeSheared());
            if (proto.equipSound() != null) builder.equipSound(proto.equipSound());
            if (proto.cameraOverlay() != null) builder.cameraOverlay(proto.cameraOverlay());
            if (proto.allowedEntities() != null) builder.allowedEntities(proto.allowedEntities());
            if (proto.shearSound() != null) builder.shearSound(proto.shearSound());
            stack.setData(DataComponentTypes.EQUIPPABLE, builder.build());
        } catch (RuntimeException | LinkageError e) {
            plugin.getLogger().warning("Não consegui trocar o visual vestido de " + stack.getType() + ": " + e.getMessage());
        }
    }

    /** Tira a skin do item na mão principal ou, se ele não tiver skin, das peças de armadura vestidas. */
    String remove(Player p) {
        ItemStack held = p.getInventory().getItemInMainHand();
        if (hasSkin(held)) { strip(held); return null; }
        PlayerInventory inv = p.getInventory();
        ItemStack[] worn = inv.getArmorContents();
        boolean changed = false;
        for (ItemStack piece : worn) if (hasSkin(piece)) { strip(piece); changed = true; }
        if (!changed) return "Segure o item com skin ou vista a armadura com skin.";
        inv.setArmorContents(worn);
        return null;
    }

    private boolean hasSkin(ItemStack stack) {
        return stack != null && !stack.getType().isAir() && stack.hasItemMeta() && stack.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.STRING);
    }

    /** Tira a skin do item (PDC, linha da descrição, modelo e visual vestido). */
    private void strip(ItemStack stack) {
        ItemMeta meta = stack.getItemMeta();
        boolean armor = isArmor(Catalog.byId(meta.getPersistentDataContainer().get(key, PersistentDataType.STRING)));
        meta.getPersistentDataContainer().remove(key);
        meta.getPersistentDataContainer().remove(ownerKey);
        List<Component> lore = stripSkinLine(meta.lore());
        meta.lore(lore.isEmpty() ? null : lore);
        try { meta.setItemModel(null); } catch (RuntimeException | LinkageError ignored) { }
        stack.setItemMeta(meta);
        if (armor) {
            try { stack.resetData(DataComponentTypes.EQUIPPABLE); } catch (RuntimeException | LinkageError ignored) { }
        }
    }

    /** Item com skin de outro jogador (ou de versão antiga, sem dono gravado). */
    private boolean foreign(ItemStack stack, Player holder) {
        if (stack == null || stack.getType().isAir() || !stack.hasItemMeta()) return false;
        PersistentDataContainer pdc = stack.getItemMeta().getPersistentDataContainer();
        if (!pdc.has(key, PersistentDataType.STRING)) return false;
        return !holder.getUniqueId().toString().equals(pdc.get(ownerKey, PersistentDataType.STRING));
    }

    /** Tira a skin de todo item do inventário do jogador que pertence a outro. */
    private void sweep(Player p) {
        boolean changed = false;
        for (ItemStack stack : p.getInventory().getContents()) if (foreign(stack, p)) { strip(stack); changed = true; }
        ItemStack cursor = p.getItemOnCursor();
        if (foreign(cursor, p)) { strip(cursor); p.setItemOnCursor(cursor); changed = true; }
        if (changed) plugin.say(p, LOST);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        ItemStack stack = event.getItem().getItemStack();
        if (!foreign(stack, p)) return;
        strip(stack);
        event.getItem().setItemStack(stack);
        plugin.say(p, LOST);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        boolean changed = false;
        ItemStack current = event.getCurrentItem();
        if (foreign(current, p)) { strip(current); changed = true; }
        ItemStack cursor = event.getCursor();
        if (foreign(cursor, p)) { strip(cursor); changed = true; }
        if (event.getHotbarButton() >= 0) {
            ItemStack hotbar = p.getInventory().getItem(event.getHotbarButton());
            if (foreign(hotbar, p)) { strip(hotbar); changed = true; }
        }
        if (changed) plugin.say(p, LOST);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) { if (event.getPlayer() instanceof Player p) sweep(p); }

    @EventHandler(ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        Player p = event.getPlayer();
        ItemStack next = p.getInventory().getItem(event.getNewSlot());
        if (foreign(next, p)) { strip(next); plugin.say(p, LOST); }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) { sweep(event.getPlayer()); }

    private List<Component> stripSkinLine(List<Component> lore) {
        List<Component> out = new ArrayList<>();
        if (lore == null) return out;
        for (Component line : lore) if (!PlainTextComponentSerializer.plainText().serialize(line).startsWith(PREFIX)) out.add(line);
        return out;
    }

    static String toolName(String tool) {
        return switch (tool) {
            case "SWORD" -> "uma espada";
            case "AXE" -> "um machado";
            case "PICKAXE" -> "uma picareta";
            case "BOW" -> "um arco";
            case "MACE" -> "uma maça";
            default -> "a ferramenta correta";
        };
    }
}
