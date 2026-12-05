/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.Bukkit
 *  org.bukkit.GameMode
 *  org.bukkit.GameRule
 *  org.bukkit.Material
 *  org.bukkit.NamespacedKey
 *  org.bukkit.Registry
 *  org.bukkit.World
 *  org.bukkit.WorldBorder
 *  org.bukkit.command.Command
 *  org.bukkit.command.CommandExecutor
 *  org.bukkit.command.CommandSender
 *  org.bukkit.command.TabCompleter
 *  org.bukkit.enchantments.Enchantment
 *  org.bukkit.entity.Player
 *  org.bukkit.generator.WorldInfo
 *  org.bukkit.inventory.ItemStack
 *  org.bukkit.inventory.meta.Damageable
 *  org.bukkit.inventory.meta.ItemMeta
 */
package net.redeorbit.admin;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.StreamSupport;
import net.redeorbit.admin.OrbitAdmin;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.GameRule;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.generator.WorldInfo;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;

final class OrbitCommands
implements CommandExecutor,
TabCompleter {
    private final OrbitAdmin plugin;

    OrbitCommands(OrbitAdmin orbitAdmin) {
        this.plugin = orbitAdmin;
    }

    private void say(CommandSender commandSender, String string) {
        commandSender.sendMessage("\u00a75Orbit \u00a78\u00bb \u00a7f" + string);
    }

    private boolean allowed(CommandSender commandSender, String string) {
        if (commandSender.hasPermission("orbitadmin.open") && commandSender.hasPermission("orbitadmin." + string)) {
            return true;
        }
        this.say(commandSender, "Voc\u00ea n\u00e3o tem permiss\u00e3o para usar este comando.");
        return false;
    }

    public boolean onCommand(CommandSender commandSender, Command command, String string, String[] stringArray) {
        return switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "dar" -> this.give(commandSender, stringArray);
            case "speed" -> this.speed(commandSender, stringArray);
            case "flyspeed" -> this.speed(commandSender, stringArray, true);
            case "gfly" -> this.fly(commandSender, stringArray);
            case "regra" -> this.gamerule(commandSender, stringArray);
            case "fome" -> this.worldToggle(commandSender, "hunger", stringArray);
            case "dano" -> this.worldToggle(commandSender, "damage", stringArray);
            case "luz" -> this.plugin.worldRules().command(commandSender, "luz", stringArray);
            case "curar" -> this.heal(commandSender, stringArray);
            case "comida" -> this.feed(commandSender, stringArray);
            case "hora" -> this.time(commandSender, stringArray);
            case "clima" -> this.weather(commandSender, stringArray);
            case "worldbarrier" -> this.worldBarrier(commandSender, stringArray);
            case "reparar" -> this.repair(commandSender, stringArray);
            case "encantar" -> this.enchant(commandSender, stringArray);
            case "bauender" -> this.enderChest(commandSender, stringArray);
            case "orbit" -> this.help(commandSender, stringArray);
            default -> false;
        };
    }

    private boolean give(CommandSender commandSender, String[] stringArray) {
        if (!this.allowed(commandSender, "give")) {
            return true;
        }
        if (stringArray.length < 2 || stringArray.length > 3) {
            this.say(commandSender, "Uso: /dar <jogador|@a|@p|@r|@s> <item> [quantidade]");
            return true;
        }
        List<Player> list = this.targets(commandSender, stringArray[0]);
        if (list.isEmpty()) {
            this.say(commandSender, "N\u00e3o encontrei jogadores online para esse alvo.");
            return true;
        }
        Material material = this.material(stringArray[1]);
        if (material == null || !material.isItem()) {
            this.say(commandSender, "Item inv\u00e1lido. Use o nome em portugu\u00eas ou ingl\u00eas; consulte /orbit ajuda dar.");
            return true;
        }
        int n = 1;
        if (stringArray.length == 3) {
            try {
                n = Integer.parseInt(stringArray[2]);
            }
            catch (NumberFormatException numberFormatException) {
                n = 0;
            }
        }
        if (n < 1 || n > 2304) {
            this.say(commandSender, "Quantidade deve ficar entre 1 e 2304.");
            return true;
        }
        int n2 = 0;
        for (Player player : list) {
            int n3;
            int n4;
            for (n3 = n; n3 > 0; n3 -= n4) {
                n4 = Math.min(n3, material.getMaxStackSize());
                HashMap hashMap = player.getInventory().addItem(new ItemStack[]{new ItemStack(material, n4)});
                for (ItemStack itemStack : hashMap.values()) {
                    player.getWorld().dropItemNaturally(player.getLocation(), itemStack);
                }
            }
            n2 += n - n3;
            this.say((CommandSender)player, "Voc\u00ea recebeu " + (n - n3) + "x " + this.displayItem(material) + ".");
        }
        this.say(commandSender, "Entregue " + n2 + " item(ns) de " + this.displayItem(material) + " para " + list.size() + " jogador(es).");
        return true;
    }

    private boolean speed(CommandSender commandSender, String[] stringArray) {
        return this.speed(commandSender, stringArray, false);
    }

    private boolean speed(CommandSender commandSender, String[] stringArray, boolean bl) {
        int n;
        String string;
        if (!this.allowed(commandSender, "fly")) {
            return true;
        }
        String string2 = string = bl ? "/flyspeed" : "/speed";
        if (stringArray.length < 1 || stringArray.length > 2) {
            this.say(commandSender, "Uso: " + string + " <percentual 1-500> [jogador|@a]");
            return true;
        }
        if (!(commandSender instanceof Player) && stringArray.length < 2) {
            this.say(commandSender, "Pelo console, informe o jogador: " + string + " <percentual> <jogador|@a>.");
            return true;
        }
        try {
            n = Integer.parseInt(stringArray[0]);
        }
        catch (NumberFormatException numberFormatException) {
            n = -1;
        }
        if (n < 1 || n > 500) {
            this.say(commandSender, "Percentual inv\u00e1lido. Use um valor entre 1 e 500; 100 restaura a velocidade normal.");
            return true;
        }
        List<Player> list = this.targets(commandSender, stringArray.length == 2 ? stringArray[1] : "@s");
        if (list.isEmpty()) {
            this.say(commandSender, "N\u00e3o encontrei jogadores online para esse alvo.");
            return true;
        }
        float f = (float)n / 500.0f;
        for (Player player : list) {
            if (bl) {
                player.setFlySpeed((float)n / 1000.0f);
            } else {
                player.setWalkSpeed(f);
            }
            this.say((CommandSender)player, "Velocidade de " + (bl ? "voo" : "caminhada") + " ajustada para " + n + "%.");
        }
        if (!(commandSender instanceof Player) || list.size() > 1 || !list.getFirst().equals((Object)commandSender)) {
            this.say(commandSender, "Velocidade aplicada a " + list.size() + " jogador(es).");
        }
        return true;
    }

    private boolean heal(CommandSender commandSender, String[] stringArray) {
        List<Player> list;
        if (!this.allowed(commandSender, "heal")) {
            return true;
        }
        if (stringArray.length > 1) {
            this.say(commandSender, "Uso: /curar [jogador|@a]");
            return true;
        }
        if (stringArray.length == 0) {
            if (commandSender instanceof Player) {
                Player player = (Player)commandSender;
                v0 = List.of(player);
            } else {
                v0 = List.of();
            }
        } else {
            v0 = list = this.targets(commandSender, stringArray[0]);
        }
        if (list.isEmpty()) {
            this.say(commandSender, "Informe um jogador online ou use @a.");
            return true;
        }
        for (Player player : list) {
            player.setHealth(player.getMaxHealth());
            player.setFireTicks(0);
            this.say((CommandSender)player, "Voc\u00ea foi curado.");
        }
        this.say(commandSender, "Curados: " + list.size() + " jogador(es).");
        return true;
    }

    private boolean feed(CommandSender commandSender, String[] stringArray) {
        List<Player> list;
        if (!this.allowed(commandSender, "heal")) {
            return true;
        }
        if (stringArray.length > 1) {
            this.say(commandSender, "Uso: /comida [jogador|@a]");
            return true;
        }
        if (stringArray.length == 0) {
            if (commandSender instanceof Player) {
                Player player = (Player)commandSender;
                v0 = List.of(player);
            } else {
                v0 = List.of();
            }
        } else {
            v0 = list = this.targets(commandSender, stringArray[0]);
        }
        if (list.isEmpty()) {
            this.say(commandSender, "Informe um jogador online ou use @a.");
            return true;
        }
        for (Player player : list) {
            player.setFoodLevel(20);
            player.setSaturation(20.0f);
            this.say((CommandSender)player, "Fome e satura\u00e7\u00e3o restauradas.");
        }
        this.say(commandSender, "Alimentados: " + list.size() + " jogador(es).");
        return true;
    }

    private boolean time(CommandSender commandSender, String[] stringArray) {
        long l;
        World world;
        Object object;
        if (!this.allowed(commandSender, "worldrules")) {
            return true;
        }
        if (stringArray.length < 1 || stringArray.length > 2) {
            this.say(commandSender, "Uso: /hora <dia|noite|amanhecer|meia-noite> [mundo]");
            return true;
        }
        if (stringArray.length == 2) {
            v0 = Bukkit.getWorld((String)stringArray[1]);
        } else if (commandSender instanceof Player) {
            object = (Player)commandSender;
            v0 = object.getWorld();
        } else {
            v0 = world = null;
        }
        if (world == null) {
            this.say(commandSender, "Mundo n\u00e3o encontrado. Pelo console, informe o mundo.");
            return true;
        }
        switch (object = this.fold(stringArray[0]).toLowerCase(Locale.ROOT)) {
            case "dia": {
                long l2 = 1000L;
                break;
            }
            case "noite": {
                long l2 = 13000L;
                break;
            }
            case "amanhecer": {
                long l2 = 23000L;
                break;
            }
            case "meia-noite": 
            case "meianoite": {
                long l2 = 18000L;
                break;
            }
            default: {
                long l2 = l = -1L;
            }
        }
        if (l < 0L) {
            this.say(commandSender, "Hor\u00e1rio inv\u00e1lido. Op\u00e7\u00f5es: dia, noite, amanhecer ou meia-noite.");
            return true;
        }
        world.setTime(l);
        this.say(commandSender, "Hor\u00e1rio alterado no mundo " + world.getName() + ".");
        return true;
    }

    private boolean weather(CommandSender commandSender, String[] stringArray) {
        World world;
        Object object;
        if (!this.allowed(commandSender, "worldrules")) {
            return true;
        }
        if (stringArray.length < 1 || stringArray.length > 2) {
            this.say(commandSender, "Uso: /clima <limpo|chuva|trovao> [mundo]");
            return true;
        }
        if (stringArray.length == 2) {
            v0 = Bukkit.getWorld((String)stringArray[1]);
        } else if (commandSender instanceof Player) {
            object = (Player)commandSender;
            v0 = object.getWorld();
        } else {
            v0 = world = null;
        }
        if (world == null) {
            this.say(commandSender, "Mundo n\u00e3o encontrado. Pelo console, informe o mundo.");
            return true;
        }
        object = this.fold(stringArray[0]).toLowerCase(Locale.ROOT);
        if (!Set.of("limpo", "chuva", "trovao").contains(object)) {
            this.say(commandSender, "Clima inv\u00e1lido. Use limpo, chuva ou trovao.");
            return true;
        }
        world.setStorm(!((String)object).equals("limpo"));
        world.setThundering(((String)object).equals("trovao"));
        world.setWeatherDuration(1000000);
        world.setThunderDuration(1000000);
        this.say(commandSender, "Clima definido como " + (String)object + " no mundo " + world.getName() + ".");
        return true;
    }

    private boolean repair(CommandSender commandSender, String[] stringArray) {
        ItemMeta itemMeta;
        Player player;
        Player player2;
        Damageable damageable;
        if (!this.allowed(commandSender, "repair")) {
            return true;
        }
        if (stringArray.length > 1) {
            this.say(commandSender, "Uso: /reparar [jogador]. Sem alvo, repara o item na sua m\u00e3o.");
            return true;
        }
        if (stringArray.length == 1) {
            damageable = this.targets(commandSender, stringArray[0]);
            player2 = damageable.size() == 1 ? damageable.getFirst() : null;
        } else {
            Player player3 = player2 = commandSender instanceof Player ? (player = (Player)commandSender) : null;
        }
        if (player2 == null) {
            this.say(commandSender, "Jogador inv\u00e1lido. Informe um nick ou use o comando dentro do jogo.");
            return true;
        }
        player = player2.getInventory().getItemInMainHand();
        if (player.getType().isAir() || !((itemMeta = player.getItemMeta()) instanceof Damageable) || !(damageable = (Damageable)itemMeta).hasDamage()) {
            this.say(commandSender, "O item na m\u00e3o de " + player2.getName() + " n\u00e3o precisa de reparo.");
            return true;
        }
        damageable.setDamage(0);
        player.setItemMeta((ItemMeta)damageable);
        this.say(commandSender, "Item de " + player2.getName() + " reparado.");
        return true;
    }

    private boolean enchant(CommandSender commandSender, String[] stringArray) {
        int n;
        if (!this.allowed(commandSender, "enchant")) {
            return true;
        }
        if (!(commandSender instanceof Player)) {
            this.say(commandSender, "Use este comando dentro do jogo, segurando o item que deseja encantar.");
            return true;
        }
        Player player = (Player)commandSender;
        if (stringArray.length != 2) {
            this.say(commandSender, "Uso: /encantar <encantamento> <n\u00edvel>. Exemplo: /encantar sharpness 10 ou /encantar afia\u00e7\u00e3o 10.");
            return true;
        }
        ItemStack itemStack = player.getInventory().getItemInMainHand();
        if (itemStack.getType().isAir()) {
            this.say(commandSender, "Segure um item na m\u00e3o principal antes de usar /encantar.");
            return true;
        }
        Enchantment enchantment = this.findEnchantment(stringArray[0]);
        if (enchantment == null) {
            this.say(commandSender, "Encantamento n\u00e3o encontrado. Use o nome em ingl\u00eas ou portugu\u00eas; veja as op\u00e7\u00f5es com /encantar <tab>.");
            return true;
        }
        try {
            n = Integer.parseInt(stringArray[1]);
        }
        catch (NumberFormatException numberFormatException) {
            n = -1;
        }
        if (n < 1 || n > 255) {
            this.say(commandSender, "O n\u00edvel precisa estar entre 1 e 255.");
            return true;
        }
        itemStack.addUnsafeEnchantment(enchantment, n);
        this.say(commandSender, "Encantamento " + enchantment.getKey().getKey() + " n\u00edvel " + n + " aplicado ao item na sua m\u00e3o.");
        return true;
    }

    private boolean worldBarrier(CommandSender commandSender, String[] stringArray) {
        double d;
        if (!this.allowed(commandSender, "worldrules")) {
            return true;
        }
        if (!(commandSender instanceof Player)) {
            this.say(commandSender, "Use /worldbarrier dentro do jogo para centralizar a borda na sua posi\u00e7\u00e3o.");
            return true;
        }
        Player player = (Player)commandSender;
        if (stringArray.length == 1 && stringArray[0].equalsIgnoreCase("status")) {
            WorldBorder worldBorder = player.getWorld().getWorldBorder();
            this.say(commandSender, "Borda de " + player.getWorld().getName() + ": raio " + String.format(Locale.ROOT, "%.1f", worldBorder.getSize() / 2.0) + " blocos; centro X " + String.format(Locale.ROOT, "%.1f", worldBorder.getCenter().getX()) + ", Z " + String.format(Locale.ROOT, "%.1f", worldBorder.getCenter().getZ()) + ".");
            return true;
        }
        if (stringArray.length != 1) {
            this.say(commandSender, "Uso: /worldbarrier <raio-em-blocos|status>. A borda ser\u00e1 centralizada onde voc\u00ea est\u00e1, neste mundo.");
            return true;
        }
        try {
            d = Double.parseDouble(stringArray[0]);
        }
        catch (NumberFormatException numberFormatException) {
            d = -1.0;
        }
        if (!Double.isFinite(d) || d < 1.0 || d > 2.9999984E7) {
            this.say(commandSender, "Raio inv\u00e1lido. Use um n\u00famero entre 1 e 29999984 blocos.");
            return true;
        }
        WorldBorder worldBorder = player.getWorld().getWorldBorder();
        worldBorder.setCenter(player.getLocation().getX(), player.getLocation().getZ());
        worldBorder.setSize(d * 2.0);
        this.say(commandSender, "Borda definida neste mundo: raio de " + String.format(Locale.ROOT, "%.1f", d) + " blocos a partir do centro; largura total " + String.format(Locale.ROOT, "%.1f", d * 2.0) + " blocos.");
        return true;
    }

    private Enchantment findEnchantment(String string) {
        Map map;
        String string2 = this.fold(string).replace(' ', '_').replace('-', '_').toLowerCase(Locale.ROOT);
        if (string2.startsWith("minecraft:")) {
            string2 = string2.substring("minecraft:".length());
        }
        if ((string2 = (map = Map.ofEntries(Map.entry("protecao", "protection"), Map.entry("protecao_contra_fogo", "fire_protection"), Map.entry("protecao_contra_explosoes", "blast_protection"), Map.entry("protecao_contra_projeteis", "projectile_protection"), Map.entry("queda_suave", "feather_falling"), Map.entry("passos_profundos", "depth_strider"), Map.entry("afinidade_aquatica", "aqua_affinity"), Map.entry("respiracao", "respiration"), Map.entry("espinhos", "thorns"), Map.entry("queda_de_pluma", "feather_falling"), Map.entry("afia\u00e7\u00e3o", "sharpness"), Map.entry("afiacao", "sharpness"), Map.entry("julgamento", "smite"), Map.entry("perdicao_dos_artropodes", "bane_of_arthropods"), Map.entry("repulsao", "knockback"), Map.entry("aspecto_flamejante", "fire_aspect"), Map.entry("saque", "looting"), Map.entry("eficiencia", "efficiency"), Map.entry("toque_suave", "silk_touch"), Map.entry("fortuna", "fortune"), Map.entry("inquebravel", "unbreaking"), Map.entry("poder", "power"), Map.entry("impacto", "punch"), Map.entry("chama", "flame"), Map.entry("infinidade", "infinity"), Map.entry("durabilidade", "unbreaking"), Map.entry("remendo", "mending"), Map.entry("maldi\u00e7\u00e3o_da_liga\u00e7\u00e3o", "binding_curse"), Map.entry("maldicao_da_ligacao", "binding_curse"), Map.entry("maldi\u00e7\u00e3o_do_desaparecimento", "vanishing_curse"), Map.entry("maldicao_do_desaparecimento", "vanishing_curse"), Map.entry("velocidade_das_almas", "soul_speed"), Map.entry("passos_gelados", "frost_walker"), Map.entry("iscas", "lure"), Map.entry("sorte_do_mar", "luck_of_the_sea"), Map.entry("tridente_impalacao", "impaling"), Map.entry("empalamento", "impaling"), Map.entry("canalizacao", "channeling"), Map.entry("correnteza", "riptide"), Map.entry("multitiro", "multishot"), Map.entry("tiro_rapido", "quick_charge"), Map.entry("perfura\u00e7\u00e3o", "piercing"), Map.entry("perfuracao", "piercing"), Map.entry("densidade", "density"), Map.entry("brecha", "breach"), Map.entry("rajada_de_vento", "wind_burst"), Map.entry("aspecto_de_fogo", "fire_aspect"))).getOrDefault(string2, string2)).contains(":")) {
            try {
                return (Enchantment)Registry.ENCHANTMENT.get(NamespacedKey.fromString((String)string2));
            }
            catch (IllegalArgumentException illegalArgumentException) {
                return null;
            }
        }
        try {
            return (Enchantment)Registry.ENCHANTMENT.get(NamespacedKey.minecraft((String)string2));
        }
        catch (IllegalArgumentException illegalArgumentException) {
            return null;
        }
    }

    private boolean enderChest(CommandSender commandSender, String[] stringArray) {
        Player player;
        Player player2;
        if (!this.allowed(commandSender, "inventory")) {
            return true;
        }
        if (stringArray.length > 1) {
            this.say(commandSender, "Uso: /bauender [jogador]");
            return true;
        }
        if (stringArray.length == 1) {
            List<Player> list = this.targets(commandSender, stringArray[0]);
            player2 = list.size() == 1 ? list.getFirst() : null;
        } else {
            Player player3 = player2 = commandSender instanceof Player ? (player = (Player)commandSender) : null;
        }
        if (player2 == null) {
            this.say(commandSender, "Jogador inv\u00e1lido. Informe um nick ou use o comando dentro do jogo.");
            return true;
        }
        if (commandSender instanceof Player) {
            player = (Player)commandSender;
            player.openInventory(player2.getEnderChest());
            this.say((CommandSender)player, "Ba\u00fa do Ender de " + player2.getName() + " aberto.");
        } else {
            this.say(commandSender, "Este comando precisa ser usado por um jogador.");
        }
        return true;
    }

    boolean flyFromAdmin(CommandSender commandSender, String[] stringArray) {
        return this.fly(commandSender, stringArray);
    }

    boolean teleport(Player player, String[] stringArray) {
        if (stringArray.length < 1 || stringArray.length > 2) {
            this.say((CommandSender)player, "Uso: /tp <jogador> [jogador-destino]. Com um nome, voc\u00ea vai at\u00e9 ele; com dois, o primeiro vai at\u00e9 o segundo.");
            return true;
        }
        List<Player> list = stringArray.length == 2 ? this.targets((CommandSender)player, stringArray[0]) : List.of(player);
        List<Player> list2 = this.targets((CommandSender)player, stringArray.length == 2 ? stringArray[1] : stringArray[0]);
        if (list.isEmpty() || list2.size() != 1) {
            this.say((CommandSender)player, "Jogador n\u00e3o encontrado ou alvo amb\u00edguo. Use um nick exato ou @a/@p/@r/@s.");
            return true;
        }
        Player player2 = list2.getFirst();
        int n = 0;
        for (Player player3 : list) {
            if (!this.plugin.queueAdminTeleport(player3, player2)) continue;
            if (!player3.equals((Object)player)) {
                this.say((CommandSender)player3, "Seu teleporte foi solicitado.");
            }
            ++n;
        }
        this.say((CommandSender)player, n + " jogador(es) na fila para teleporte at\u00e9 " + player2.getName() + ". A fila atravessa modos e mundos.");
        return true;
    }

    private boolean fly(CommandSender commandSender, String[] stringArray) {
        if (!this.allowed(commandSender, "fly")) {
            return true;
        }
        if (stringArray.length < 1 || stringArray.length > 2 || !Set.of("on", "off", "ligar", "desligar").contains(stringArray[0].toLowerCase(Locale.ROOT))) {
            this.say(commandSender, "Uso: /gfly <on|off> [jogador|@a]");
            return true;
        }
        if (!(commandSender instanceof Player) && stringArray.length < 2) {
            this.say(commandSender, "Pelo console, informe o jogador: /gfly <on|off> <jogador|@a>.");
            return true;
        }
        boolean bl = Set.of("on", "ligar").contains(stringArray[0].toLowerCase(Locale.ROOT));
        List<Player> list = this.targets(commandSender, stringArray.length == 2 ? stringArray[1] : "@s");
        if (list.isEmpty()) {
            this.say(commandSender, "N\u00e3o encontrei jogadores online para esse alvo.");
            return true;
        }
        int n = 0;
        for (Player player : list) {
            if (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) {
                this.say((CommandSender)player, "O voo \u00e9 controlado pelo modo de jogo atual.");
                continue;
            }
            player.setAllowFlight(bl);
            if (!bl) {
                player.setFlying(false);
            }
            this.say((CommandSender)player, "Voo " + (bl ? "ativado" : "desativado") + ".");
            ++n;
        }
        if (!(commandSender instanceof Player) || list.size() > 1 || !list.getFirst().equals((Object)commandSender)) {
            this.say(commandSender, "Voo atualizado para " + n + " jogador(es).");
        }
        return true;
    }

    boolean gamerule(CommandSender commandSender, String[] stringArray) {
        World world;
        GameRule<?> gameRule;
        if (!this.allowed(commandSender, "worldrules")) {
            return true;
        }
        if (stringArray.length == 1 && stringArray[0].equalsIgnoreCase("listar")) {
            this.say(commandSender, "Regras dispon\u00edveis: " + String.join((CharSequence)", ", Arrays.stream(GameRule.values()).map(GameRule::getName).toList()));
            return true;
        }
        if (stringArray.length < 2 || stringArray.length > 3) {
            this.say(commandSender, "Uso: /regra <regra> <valor> [mundo]. Consulte as regras com /regra listar.");
            return true;
        }
        if (stringArray.length == 3) {
            v0 = Bukkit.getWorld((String)stringArray[2]);
        } else if (commandSender instanceof Player) {
            gameRule = (GameRule<?>)commandSender;
            v0 = gameRule.getWorld();
        } else {
            v0 = world = null;
        }
        if (world == null) {
            this.say(commandSender, "Mundo n\u00e3o encontrado. Pelo console, informe o mundo no fim do comando.");
            return true;
        }
        gameRule = this.findRule(stringArray[0]);
        if (gameRule == null) {
            this.say(commandSender, "Regra desconhecida. Use /regra listar para ver as op\u00e7\u00f5es.");
            return true;
        }
        try {
            Object object = this.parseRuleValue(gameRule, stringArray[1]);
            if (object == null) {
                this.say(commandSender, "Valor inv\u00e1lido para " + gameRule.getName() + ". Esperado: " + gameRule.getType().getSimpleName() + ".");
                return true;
            }
            this.setRule(world, gameRule, object);
            this.say(commandSender, gameRule.getName() + " definida como " + String.valueOf(object) + " no mundo " + world.getName() + ".");
        }
        catch (RuntimeException runtimeException) {
            this.say(commandSender, "N\u00e3o foi poss\u00edvel alterar essa regra neste servidor.");
        }
        return true;
    }

    private boolean worldToggle(CommandSender commandSender, String string, String[] stringArray) {
        World world;
        if (!this.allowed(commandSender, "worldrules")) {
            return true;
        }
        if (stringArray.length < 1 || stringArray.length > 2) {
            this.say(commandSender, "Uso: /" + (string.equals("hunger") ? "fome" : "dano") + " <on|off> [mundo]");
            return true;
        }
        String string2 = stringArray[0].toLowerCase(Locale.ROOT);
        if (!Set.of("on", "off", "ligar", "desligar").contains(string2)) {
            this.say(commandSender, "Use on/off ou ligar/desligar.");
            return true;
        }
        if (stringArray.length == 2) {
            v0 = Bukkit.getWorld((String)stringArray[1]);
        } else if (commandSender instanceof Player) {
            Player player = (Player)commandSender;
            v0 = player.getWorld();
        } else {
            v0 = world = null;
        }
        if (world == null) {
            this.say(commandSender, "Mundo n\u00e3o encontrado. Pelo console, informe o mundo no fim do comando.");
            return true;
        }
        boolean bl = Set.of("on", "ligar").contains(string2);
        if (!this.plugin.worldRules().setWorldOption(commandSender, world, string, bl)) {
            return true;
        }
        this.say(commandSender, (string.equals("hunger") ? "Fome" : "Dano") + " " + (bl ? "ativado" : "desativado") + " no mundo " + world.getName() + ".");
        return true;
    }

    private boolean help(CommandSender commandSender, String[] stringArray) {
        if (stringArray.length == 0 || stringArray.length == 1 && stringArray[0].equalsIgnoreCase("ajuda")) {
            this.say(commandSender, "Comandos Orbit: /dar, /tp, /gfly, /speed, /flyspeed, /curar, /comida, /reparar, /encantar, /bauender.");
            this.say(commandSender, "Mundos: /regra, /fome, /dano, /luz, /hora, /clima, /mundo. Modos: /modos.");
            this.say(commandSender, "Use /orbit ajuda <comando> para consultar formato e permiss\u00f5es.");
            return true;
        }
        String string = (stringArray[0].equalsIgnoreCase("ajuda") && stringArray.length > 1 ? stringArray[1] : stringArray[0]).toLowerCase(Locale.ROOT).replaceFirst("^/", "");
        Map map = Map.ofEntries(Map.entry("worldbarrier", "/worldbarrier <raio-em-blocos|status> - define ou consulta a borda do mundo atual, centralizada na sua posi\u00e7\u00e3o. O raio \u00e9 a dist\u00e2ncia at\u00e9 cada lado. Permiss\u00e3o: orbitadmin.worldrules."), Map.entry("barreira", "/barreira <raio-em-blocos|status> - alias em portugu\u00eas de /worldbarrier. Permiss\u00e3o: orbitadmin.worldrules."), Map.entry("flyspeed", "/flyspeed <1-500> [jogador|@a] - ajusta velocidade de voo; 100 restaura padr\u00e3o. Permiss\u00e3o: orbitadmin.fly."), Map.entry("curar", "/curar [jogador|@a] - restaura vida e apaga fogo. Permiss\u00e3o: orbitadmin.heal."), Map.entry("comida", "/comida [jogador|@a] - restaura fome e satura\u00e7\u00e3o. Permiss\u00e3o: orbitadmin.heal."), Map.entry("hora", "/hora <dia|noite|amanhecer|meia-noite> [mundo] - ajusta hor\u00e1rio. Permiss\u00e3o: orbitadmin.worldrules."), Map.entry("clima", "/clima <limpo|chuva|trovao> [mundo] - ajusta clima. Permiss\u00e3o: orbitadmin.worldrules."), Map.entry("reparar", "/reparar [jogador] - repara item na m\u00e3o. Permiss\u00e3o: orbitadmin.repair."), Map.entry("encantar", "/encantar <encantamento> <n\u00edvel> - encanta o item na m\u00e3o, inclusive com n\u00edveis acima do limite normal; aceita nomes em portugu\u00eas ou ingl\u00eas. N\u00edveis: 1-255. Permiss\u00e3o: orbitadmin.enchant."), Map.entry("enchant", "/encantar <encantamento> <n\u00edvel> - alias em ingl\u00eas de /encantar. Permiss\u00e3o: orbitadmin.enchant."), Map.entry("bauender", "/bauender [jogador] - abre ba\u00fa do Ender. Permiss\u00e3o: orbitadmin.inventory."), Map.entry("dar", "/dar <jogador|@a|@p|@r|@s> <item em portugu\u00eas ou ingl\u00eas> [quantidade] \u2014 entrega itens; limite 2304. Permiss\u00e3o: orbitadmin.give."), Map.entry("tp", "/tp <jogador> [jogador-destino] \u2014 teleporta voc\u00ea ou o primeiro jogador at\u00e9 o destino, inclusive entre modos e mundos; usa fila. Permiss\u00e3o: orbitadmin.teleport."), Map.entry("gfly", "/gfly <on|off> [jogador|@a] \u2014 liga ou desliga voo. Permiss\u00e3o: orbitadmin.fly."), Map.entry("speed", "/speed <1-500> [jogador|@a] \u2014 ajusta velocidade de caminhada em percentual; 100 restaura padr\u00e3o. Permiss\u00e3o: orbitadmin.fly."), Map.entry("regra", "/regra <regra> <valor> [mundo] - consulta/define regra; /regra listar mostra nomes. Tamb\u00e9m funciona em /mundo <mundo> gamerule <regra> <valor>. Permiss\u00e3o: orbitadmin.worldrules."), Map.entry("gamerule", "/regra <regra> <valor> [mundo] - altera regras por mundo; no comando /mundo: /mundo <mundo> gamerule <regra> <valor>. Permiss\u00e3o: orbitadmin.worldrules."), Map.entry("fome", "/fome <on|off> [mundo] \u2014 permite ou bloqueia perda de fome. Permiss\u00e3o: orbitadmin.worldrules."), Map.entry("dano", "/dano <on|off> [mundo] \u2014 permite ou bloqueia dano aos jogadores. Permiss\u00e3o: orbitadmin.worldrules."), Map.entry("luz", "/luz \u2014 alterna sua vis\u00e3o noturna infinita. Use novamente para desligar. Para configurar todos no mundo: /mundo <mundo> luz <on|off|status>. Permiss\u00e3o de mundo: orbitadmin.worldrules."), Map.entry("mundo", "/mundo listar|criarnovo|sub|vincular|deletar|dimensao \u2014 administra\u00e7\u00e3o de mundos. Permiss\u00e3o: orbitlobby.manage."), Map.entry("modos", "/modos [ir <id>|listar|bussola] \u2014 abre seletor ou escolhe modo. Permiss\u00e3o: orbitlobby.use."));
        this.say(commandSender, map.getOrDefault(string, "Ajuda n\u00e3o encontrada. Use /orbit ajuda para ver os comandos."));
        return true;
    }

    private List<Player> targets(CommandSender commandSender, String string) {
        Player player3;
        String string2 = string.toLowerCase(Locale.ROOT);
        if (string2.equals("@s")) {
            List<Player> list;
            if (commandSender instanceof Player) {
                Player player4 = (Player)commandSender;
                list = List.of(player4);
            } else {
                list = List.of();
            }
            return list;
        }
        if (string2.equals("@a")) {
            return Bukkit.getOnlinePlayers().stream().filter(player -> {
                Player player2;
                return !(commandSender instanceof Player) || (player2 = (Player)commandSender).canSee(player);
            }).map(player -> player).toList();
        }
        if (string2.equals("@p") && commandSender instanceof Player) {
            Player player5 = (Player)commandSender;
            return Bukkit.getOnlinePlayers().stream().map(player -> player).filter(arg_0 -> ((Player)player5).canSee(arg_0)).min(Comparator.comparingDouble(player2 -> player2.getLocation().distanceSquared(player5.getLocation()))).map(List::of).orElse(List.of());
        }
        if (string2.equals("@r")) {
            List<Player> list = Bukkit.getOnlinePlayers().stream().filter(player -> {
                Player player2;
                return !(commandSender instanceof Player) || (player2 = (Player)commandSender).canSee(player);
            }).map(player -> player).toList();
            return list.isEmpty() ? List.of() : List.of(list.get(ThreadLocalRandom.current().nextInt(list.size())));
        }
        Player player6 = Bukkit.getPlayerExact((String)string);
        return player6 != null && (!(commandSender instanceof Player) || (player3 = (Player)commandSender).canSee(player6)) ? List.of(player6) : List.of();
    }

    private Material material(String string) {
        Map map;
        String string2;
        Material material2;
        String string3 = this.fold(string).replace(':', '_').replace(' ', '_').replace('-', '_').toUpperCase(Locale.ROOT);
        if (string3.startsWith("MINECRAFT_")) {
            string3 = string3.substring("MINECRAFT_".length());
        }
        if ((material2 = Material.matchMaterial((String)(string2 = (map = Map.ofEntries(Map.entry("GRAMA", "GRASS_BLOCK"), Map.entry("BLOCO_DE_GRAMA", "GRASS_BLOCK"), Map.entry("TERRA", "DIRT"), Map.entry("PEDRA", "STONE"), Map.entry("PEDREGULHO", "COBBLESTONE"), Map.entry("AREIA", "SAND"), Map.entry("AREIA_VERMELHA", "RED_SAND"), Map.entry("MADEIRA", "OAK_PLANKS"), Map.entry("TABUAS", "OAK_PLANKS"), Map.entry("TRONCO", "OAK_LOG"), Map.entry("FOLHAS", "OAK_LEAVES"), Map.entry("VIDRO", "GLASS"), Map.entry("LAPIS_LAZULI", "LAPIS_LAZULI"), Map.entry("FERRO", "IRON_INGOT"), Map.entry("OURO", "GOLD_INGOT"), Map.entry("DIAMANTE", "DIAMOND"), Map.entry("ESMERALDA", "EMERALD"), Map.entry("REDSTONE", "REDSTONE"), Map.entry("CARVAO", "COAL"), Map.entry("CARVAO_VEGETAL", "CHARCOAL"), Map.entry("BARRA_DE_FERRO", "IRON_INGOT"), Map.entry("BARRA_DE_OURO", "GOLD_INGOT"), Map.entry("MA\u00c7A_DOURADA", "GOLDEN_APPLE"), Map.entry("MACA_DOURADA", "GOLDEN_APPLE"), Map.entry("MA\u00c7A", "APPLE"), Map.entry("MACA", "APPLE"), Map.entry("PICARETA_DE_DIAMANTE", "DIAMOND_PICKAXE"), Map.entry("ESPADA_DE_DIAMANTE", "DIAMOND_SWORD"), Map.entry("PICARETA_DE_FERRO", "IRON_PICKAXE"), Map.entry("ESPADA_DE_FERRO", "IRON_SWORD"), Map.entry("BLOCO_DE_DIAMANTE", "DIAMOND_BLOCK"), Map.entry("BLOCO_DE_FERRO", "IRON_BLOCK"), Map.entry("TOCHA", "TORCH"), Map.entry("BAU", "CHEST"), Map.entry("BANCADA", "CRAFTING_TABLE"), Map.entry("BALDE_DE_AGUA", "WATER_BUCKET"), Map.entry("BALDE_DE_LAVA", "LAVA_BUCKET"), Map.entry("MADEIRA_DE_CARVALHO", "OAK_PLANKS"), Map.entry("BLOCO_DE_PEDRA", "STONE"))).getOrDefault(string3, string3)))) != null) {
            return material2;
        }
        String string4 = string2.replace("_", "");
        return Arrays.stream(Material.values()).filter(material -> material.isItem() && material.name().replace("_", "").equalsIgnoreCase(string4)).findFirst().orElse(null);
    }

    private String displayItem(Material material) {
        return switch (material) {
            case Material.GRASS_BLOCK -> "bloco de grama";
            case Material.DIRT -> "terra";
            case Material.STONE -> "pedra";
            case Material.COBBLESTONE -> "pedregulho";
            case Material.SAND -> "areia";
            case Material.RED_SAND -> "areia vermelha";
            case Material.OAK_PLANKS -> "t\u00e1buas de carvalho";
            case Material.OAK_LOG -> "tronco de carvalho";
            case Material.DIAMOND -> "diamante";
            case Material.IRON_INGOT -> "barra de ferro";
            case Material.GOLD_INGOT -> "barra de ouro";
            case Material.EMERALD -> "esmeralda";
            case Material.GOLDEN_APPLE -> "ma\u00e7\u00e3 dourada";
            case Material.APPLE -> "ma\u00e7\u00e3";
            case Material.DIAMOND_SWORD -> "espada de diamante";
            case Material.DIAMOND_PICKAXE -> "picareta de diamante";
            case Material.TORCH -> "tocha";
            case Material.CHEST -> "ba\u00fa";
            case Material.CRAFTING_TABLE -> "bancada de trabalho";
            case Material.WATER_BUCKET -> "balde de \u00e1gua";
            case Material.LAVA_BUCKET -> "balde de lava";
            default -> material.name().toLowerCase(Locale.ROOT).replace('_', ' ');
        };
    }

    private String fold(String string) {
        return Normalizer.normalize(string, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    }

    private GameRule<?> findRule(String string) {
        String string2 = this.fold(string).replace("_", "").toLowerCase(Locale.ROOT);
        return Arrays.stream(GameRule.values()).filter(gameRule -> this.fold(gameRule.getName()).replace("_", "").equalsIgnoreCase(string2)).findFirst().orElse(null);
    }

    private Object parseRuleValue(GameRule<?> gameRule, String string) {
        String string2 = string.toLowerCase(Locale.ROOT);
        if (gameRule.getType() == Boolean.class) {
            return switch (string2) {
                case "true", "on", "sim", "ligado" -> true;
                case "false", "off", "nao", "n\u00e3o", "desligado" -> false;
                default -> null;
            };
        }
        if (gameRule.getType() == Integer.class) {
            try {
                return Integer.valueOf(string);
            }
            catch (NumberFormatException numberFormatException) {
                return null;
            }
        }
        return null;
    }

    private void setRule(World world, GameRule gameRule, Object object) {
        world.setGameRule(gameRule, object);
    }

    public List<String> onTabComplete(CommandSender commandSender, Command command, String string, String[] stringArray) {
        String string2 = command.getName().toLowerCase(Locale.ROOT);
        if (stringArray.length == 1) {
            return switch (string2) {
                case "gfly", "fome", "dano" -> this.starts(List.of("on", "off", "status", "ligar", "desligar"), stringArray[0]);
                case "orbit" -> this.starts(List.of("ajuda"), stringArray[0]);
                case "dar", "curar", "comida", "reparar", "bauender" -> this.targetsForCompletion(commandSender, stringArray[0]);
                case "encantar" -> this.starts(StreamSupport.stream(Registry.ENCHANTMENT.spliterator(), false).map(enchantment -> enchantment.getKey().getKey()).toList(), stringArray[0]);
                case "speed", "flyspeed" -> this.starts(List.of("50", "100", "200", "400"), stringArray[0]);
                case "regra" -> {
                    ArrayList<String> var8_9 = new ArrayList<String>(List.of("listar"));
                    var8_9.addAll(Arrays.stream(GameRule.values()).map(GameRule::getName).toList());
                    yield this.starts(var8_9, stringArray[0]);
                }
                case "hora" -> this.starts(List.of("dia", "noite", "amanhecer", "meia-noite"), stringArray[0]);
                case "clima" -> this.starts(List.of("limpo", "chuva", "trovao"), stringArray[0]);
                case "worldbarrier" -> this.starts(List.of("100", "500", "1000", "status"), stringArray[0]);
                default -> List.of();
            };
        }
        if (stringArray.length == 2 && string2.equals("dar")) {
            ArrayList<String> arrayList = new ArrayList<String>(List.of("bloco de grama", "grama", "terra", "pedra", "areia", "diamante", "ferro", "ouro", "espada de diamante", "picareta de diamante", "ma\u00e7\u00e3 dourada"));
            Arrays.stream(Material.values()).filter(Material::isItem).map(material -> material.name().toLowerCase(Locale.ROOT)).forEach(arrayList::add);
            return this.starts(arrayList, stringArray[1]);
        }
        if (stringArray.length == 3 && string2.equals("dar")) {
            return this.starts(List.of("1", "8", "16", "32", "64"), stringArray[2]);
        }
        if (stringArray.length == 2 && string2.equals("encantar")) {
            return this.starts(List.of("1", "2", "3", "5", "10", "255"), stringArray[1]);
        }
        if (stringArray.length == 2 && Set.of("speed", "flyspeed", "gfly", "curar", "comida", "reparar", "bauender").contains(string2)) {
            return this.targetsForCompletion(commandSender, stringArray[1]);
        }
        if (stringArray.length == 2 && Set.of("fome", "dano", "luz", "hora", "clima").contains(string2)) {
            return this.starts(Bukkit.getWorlds().stream().map(WorldInfo::getName).toList(), stringArray[1]);
        }
        if (stringArray.length == 2 && string2.equals("orbit")) {
            return this.starts(List.of("dar", "tp", "gfly", "speed", "flyspeed", "regra", "fome", "dano", "luz", "curar", "comida", "hora", "clima", "worldbarrier", "reparar", "encantar", "bauender", "mundo", "modos"), stringArray[1]);
        }
        if (stringArray.length == 2 && string2.equals("regra")) {
            return this.starts(List.of("true", "false", "on", "off", "sim", "n\u00e3o", "0", "1"), stringArray[1]);
        }
        if (stringArray.length == 3 && string2.equals("regra")) {
            return this.starts(Bukkit.getWorlds().stream().map(WorldInfo::getName).toList(), stringArray[2]);
        }
        return List.of();
    }

    private List<String> starts(Collection<String> collection, String string) {
        return collection.stream().filter(string2 -> this.fold((String)string2).toLowerCase(Locale.ROOT).startsWith(this.fold(string).toLowerCase(Locale.ROOT))).distinct().toList();
    }

    private List<String> targetsForCompletion(CommandSender commandSender, String string) {
        ArrayList<String> arrayList = new ArrayList<String>(List.of("@a", "@p", "@r", "@s"));
        Bukkit.getOnlinePlayers().stream().filter(player -> {
            Player player2;
            return !(commandSender instanceof Player) || (player2 = (Player)commandSender).canSee(player);
        }).map(Player::getName).forEach(arrayList::add);
        return arrayList.stream().filter(string2 -> string2.toLowerCase(Locale.ROOT).startsWith(string.toLowerCase(Locale.ROOT))).toList();
    }
}

