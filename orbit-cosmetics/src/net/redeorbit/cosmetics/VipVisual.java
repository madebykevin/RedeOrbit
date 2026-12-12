package net.redeorbit.cosmetics;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Equippable;
import net.kyori.adventure.key.Key;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Visual dos kits VIP: troca só a aparência (ícone e armadura vestida) e mantém material, proteção, encantamentos e
 * durabilidade. Não usa a marca de skin da loja, então não tem trava de dono e passa junto com o item (é o visual do kit).
 * Capacete com coroa: o modelo do item vira orbit:vip/coroa-<vip> e o equippable fica sem asset, para o jogo desenhar a
 * coroa 3D na cabeça. Os itens guardam os componentes, então um kit salvo no editor do SMP já sai com o visual.
 * Armas: só o modelo muda, para orbit:vip/<vip>-<arma>. Todos têm espada, machado e escudo; a arma especial é de um VIP
 * só (SPECIAL): arco do Quasar e do Blazar, maça do Hypernova e cajado (tridente) do Astral.
 * Texturas: resource-pack/gerar-armaduras.mjs (conjuntos vip-*), gerar-coroas.mjs, gerar-skins.mjs (armas) e
 * gerar-escudos.mjs.
 * O RandomKits chama apply(ItemStack, String) por reflexão para os kits VIP: não mude nome nem assinatura sem ajustar lá.
 */
final class VipVisual {
    /** VIP -> tem coroa 3D no lugar do capacete. */
    static final Map<String, Boolean> VIPS = Map.of("eclipse", false, "astral", false, "quasar", false, "blazar", true, "hypernova", false, "oblivion", true);
    static final List<String> IDS = List.of("eclipse", "astral", "quasar", "blazar", "hypernova", "oblivion");
    /** Arma especial de cada VIP (nome do modelo). */
    static final Map<String, String> SPECIAL = Map.of("quasar", "arco", "blazar", "arco", "hypernova", "maca", "astral", "cajado");

    private VipVisual() { }

    private static String suffix(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return null;
        String type = stack.getType().name();
        if (type.endsWith("_HELMET")) return "-capacete";
        if (type.endsWith("_CHESTPLATE")) return "";
        if (type.endsWith("_LEGGINGS")) return "-calca";
        if (type.endsWith("_BOOTS")) return "-botas";
        return null;
    }

    /** Aplica nas peças vestidas e nos itens das duas mãos (o escudo costuma ficar na mão secundária). Devolve quantas peças mudaram. */
    static int applyWorn(Player p, String vip) {
        PlayerInventory inv = p.getInventory();
        ItemStack[] worn = inv.getArmorContents();
        int n = 0;
        for (ItemStack piece : worn) if (apply(piece, vip)) n++;
        inv.setArmorContents(worn);
        if (apply(inv.getItemInMainHand(), vip)) n++;
        if (apply(inv.getItemInOffHand(), vip)) n++;
        return n;
    }

    static int removeWorn(Player p) {
        PlayerInventory inv = p.getInventory();
        ItemStack[] worn = inv.getArmorContents();
        int n = 0;
        for (ItemStack piece : worn) if (reset(piece)) n++;
        inv.setArmorContents(worn);
        if (reset(inv.getItemInMainHand())) n++;
        if (reset(inv.getItemInOffHand())) n++;
        return n;
    }

    /** Arma que pode ter visual de VIP: "espada", "machado", "escudo", "arco", "maca", "cajado" ou null. */
    private static String weapon(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return null;
        String type = stack.getType().name();
        if (type.endsWith("_SWORD")) return "espada";
        if (type.endsWith("_AXE")) return "machado";
        return switch (type) {
            case "SHIELD" -> "escudo";
            case "BOW" -> "arco";
            case "MACE" -> "maca";
            case "TRIDENT" -> "cajado";
            default -> null;
        };
    }

    /** O VIP tem modelo para esta arma? Espada, machado e escudo: todos; as outras, só o dono da arma especial. */
    private static boolean has(String vip, String weapon) {
        return weapon.equals("espada") || weapon.equals("machado") || weapon.equals("escudo") || weapon.equals(SPECIAL.get(vip));
    }

    static boolean apply(ItemStack stack, String vip) {
        String weapon = weapon(stack);
        if (weapon != null && VIPS.containsKey(vip.toLowerCase(Locale.ROOT))) {
            if (!has(vip.toLowerCase(Locale.ROOT), weapon)) return false;
            ItemMeta meta = stack.getItemMeta();
            meta.setItemModel(new NamespacedKey("orbit", "vip/" + vip.toLowerCase(Locale.ROOT) + "-" + weapon));
            stack.setItemMeta(meta);
            return true;
        }
        String suffix = suffix(stack);
        Boolean crown = VIPS.get(vip.toLowerCase(Locale.ROOT));
        if (suffix == null || crown == null) return false;
        String id = "vip-" + vip.toLowerCase(Locale.ROOT);
        boolean head = suffix.equals("-capacete") && crown;
        ItemMeta meta = stack.getItemMeta();
        meta.setItemModel(new NamespacedKey("orbit", head ? "vip/coroa-" + vip.toLowerCase(Locale.ROOT) : "skin/" + id + suffix));
        stack.setItemMeta(meta);
        equip(stack, head ? null : Key.key("orbit", id));
        return true;
    }

    static boolean reset(ItemStack stack) {
        if (weapon(stack) != null) {
            ItemMeta meta = stack.getItemMeta();
            if (!meta.hasItemModel()) return false;
            meta.setItemModel(null);
            stack.setItemMeta(meta);
            return true;
        }
        if (suffix(stack) == null) return false;
        ItemMeta meta = stack.getItemMeta();
        meta.setItemModel(null);
        stack.setItemMeta(meta);
        stack.resetData(DataComponentTypes.EQUIPPABLE);
        return true;
    }

    /** Copia o equippable vanilla da peça trocando só o asset (null = sem armadura vestida, mostra o modelo do item). */
    private static void equip(ItemStack stack, Key asset) {
        Equippable proto = stack.getType().getDefaultData(DataComponentTypes.EQUIPPABLE);
        if (proto == null) return;
        Equippable.Builder builder = Equippable.equippable(proto.slot())
                .dispensable(proto.dispensable()).swappable(proto.swappable()).damageOnHurt(proto.damageOnHurt())
                .equipOnInteract(proto.equipOnInteract()).canBeSheared(proto.canBeSheared());
        if (asset != null) builder.assetId(asset);
        if (proto.equipSound() != null) builder.equipSound(proto.equipSound());
        if (proto.cameraOverlay() != null) builder.cameraOverlay(proto.cameraOverlay());
        if (proto.allowedEntities() != null) builder.allowedEntities(proto.allowedEntities());
        if (proto.shearSound() != null) builder.shearSound(proto.shearSound());
        stack.setData(DataComponentTypes.EQUIPPABLE, builder.build());
    }
}
