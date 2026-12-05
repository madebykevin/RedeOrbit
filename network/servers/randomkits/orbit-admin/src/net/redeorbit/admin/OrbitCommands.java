package net.redeorbit.admin;

import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;

import java.text.Normalizer;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/** Simplified, Portuguese-first utility commands for Rede Orbit. */
final class OrbitCommands implements CommandExecutor, TabCompleter {
    private final OrbitAdmin plugin;

    OrbitCommands(OrbitAdmin plugin) { this.plugin = plugin; }

    private void say(CommandSender sender, String message) { sender.sendMessage("§5Orbit §8» §f" + message); }
    private boolean allowed(CommandSender sender, String node) {
        if (sender.hasPermission("orbitadmin.open") && sender.hasPermission("orbitadmin." + node)) return true;
        say(sender, "Você não tem permissão para usar este comando.");
        return false;
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        return switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "dar" -> give(sender, args);
            case "speed" -> speed(sender, args);
            case "flyspeed" -> speed(sender, args, true);
            case "gfly" -> fly(sender, args);
            case "regra" -> gamerule(sender, args);
            case "fome" -> worldToggle(sender, "hunger", args);
            case "dano" -> worldToggle(sender, "damage", args);
            case "luz" -> plugin.worldRules().command(sender, "luz", args);
            case "curar" -> heal(sender, args);
            case "comida" -> feed(sender, args);
            case "hora" -> time(sender, args);
            case "clima" -> weather(sender, args);
            case "worldbarrier" -> worldBarrier(sender, args);
            case "reparar" -> repair(sender, args);
            case "encantar" -> enchant(sender, args);
            case "bauender" -> enderChest(sender, args);
            case "orbit" -> help(sender, args);
            default -> false;
        };
    }

    private boolean give(CommandSender sender, String[] args) {
        if (!allowed(sender, "give")) return true;
        if (args.length < 2 || args.length > 3) { say(sender, "Uso: /dar <jogador|@a|@p|@r|@s> <item> [quantidade]"); return true; }
        List<Player> targets = targets(sender, args[0]);
        if (targets.isEmpty()) { say(sender, "Não encontrei jogadores online para esse alvo."); return true; }
        Material material = material(args[1]);
        if (material == null || !material.isItem()) { say(sender, "Item inválido. Use o nome em português ou inglês; consulte /orbit ajuda dar."); return true; }
        int amount = 1;
        if (args.length == 3) try { amount = Integer.parseInt(args[2]); } catch (NumberFormatException ignored) { amount = 0; }
        if (amount < 1 || amount > 2304) { say(sender, "Quantidade deve ficar entre 1 e 2304."); return true; }
        int given = 0;
        for (Player target : targets) {
            int remaining = amount;
            while (remaining > 0) {
                int stack = Math.min(remaining, material.getMaxStackSize());
                Map<Integer, ItemStack> overflow = target.getInventory().addItem(new ItemStack(material, stack));
                for (ItemStack item : overflow.values()) target.getWorld().dropItemNaturally(target.getLocation(), item);
                remaining -= stack;
            }
            given += amount - remaining;
            say(target, "Você recebeu " + (amount - remaining) + "x " + displayItem(material) + ".");
        }
        say(sender, "Entregue " + given + " item(ns) de " + displayItem(material) + " para " + targets.size() + " jogador(es).");
        return true;
    }

    private boolean speed(CommandSender sender, String[] args) { return speed(sender, args, false); }
    private boolean speed(CommandSender sender, String[] args, boolean flying) {
        if (!allowed(sender, "fly")) return true;
        String command = flying ? "/flyspeed" : "/speed";
        if (args.length < 1 || args.length > 2) { say(sender, "Uso: " + command + " <percentual 1-500> [jogador|@a]"); return true; }
        if (!(sender instanceof Player) && args.length < 2) { say(sender, "Pelo console, informe o jogador: " + command + " <percentual> <jogador|@a>."); return true; }
        int percent;
        try { percent = Integer.parseInt(args[0]); } catch (NumberFormatException ex) { percent = -1; }
        if (percent < 1 || percent > 500) { say(sender, "Percentual inválido. Use um valor entre 1 e 500; 100 restaura a velocidade normal."); return true; }
        List<Player> targets = targets(sender, args.length == 2 ? args[1] : "@s");
        if (targets.isEmpty()) { say(sender, "Não encontrei jogadores online para esse alvo."); return true; }
        float movementSpeed = percent / 500.0f;
        for (Player target : targets) {
            if (flying) target.setFlySpeed(percent / 1000.0f); else target.setWalkSpeed(movementSpeed);
            say(target, "Velocidade de " + (flying ? "voo" : "caminhada") + " ajustada para " + percent + "%.");
        }
        if (!(sender instanceof Player) || targets.size() > 1 || !targets.getFirst().equals(sender)) say(sender, "Velocidade aplicada a " + targets.size() + " jogador(es).");
        return true;
    }

    private boolean heal(CommandSender sender, String[] args) {
        if (!allowed(sender, "heal")) return true;
        if (args.length > 1) { say(sender, "Uso: /curar [jogador|@a]"); return true; }
        List<Player> players = args.length == 0 ? (sender instanceof Player p ? List.of(p) : List.of()) : targets(sender, args[0]);
        if (players.isEmpty()) { say(sender, "Informe um jogador online ou use @a."); return true; }
        for (Player p : players) { p.setHealth(p.getMaxHealth()); p.setFireTicks(0); say(p, "Você foi curado."); }
        say(sender, "Curados: " + players.size() + " jogador(es)."); return true;
    }

    private boolean feed(CommandSender sender, String[] args) {
        if (!allowed(sender, "heal")) return true;
        if (args.length > 1) { say(sender, "Uso: /comida [jogador|@a]"); return true; }
        List<Player> players = args.length == 0 ? (sender instanceof Player p ? List.of(p) : List.of()) : targets(sender, args[0]);
        if (players.isEmpty()) { say(sender, "Informe um jogador online ou use @a."); return true; }
        for (Player p : players) { p.setFoodLevel(20); p.setSaturation(20); say(p, "Fome e saturação restauradas."); }
        say(sender, "Alimentados: " + players.size() + " jogador(es)."); return true;
    }

    private boolean time(CommandSender sender, String[] args) {
        if (!allowed(sender, "worldrules")) return true;
        if (args.length < 1 || args.length > 2) { say(sender, "Uso: /hora <dia|noite|amanhecer|meia-noite> [mundo]"); return true; }
        World world = args.length == 2 ? Bukkit.getWorld(args[1]) : sender instanceof Player p ? p.getWorld() : null;
        if (world == null) { say(sender, "Mundo não encontrado. Pelo console, informe o mundo."); return true; }
        String phase = fold(args[0]).toLowerCase(Locale.ROOT);
        long ticks = switch (phase) { case "dia" -> 1000; case "noite" -> 13000; case "amanhecer" -> 23000; case "meia-noite", "meianoite" -> 18000; default -> -1; };
        if (ticks < 0) { say(sender, "Horário inválido. Opções: dia, noite, amanhecer ou meia-noite."); return true; }
        world.setTime(ticks); say(sender, "Horário alterado no mundo " + world.getName() + "."); return true;
    }

    private boolean weather(CommandSender sender, String[] args) {
        if (!allowed(sender, "worldrules")) return true;
        if (args.length < 1 || args.length > 2) { say(sender, "Uso: /clima <limpo|chuva|trovao> [mundo]"); return true; }
        World world = args.length == 2 ? Bukkit.getWorld(args[1]) : sender instanceof Player p ? p.getWorld() : null;
        if (world == null) { say(sender, "Mundo não encontrado. Pelo console, informe o mundo."); return true; }
        String weather = fold(args[0]).toLowerCase(Locale.ROOT);
        if (!Set.of("limpo", "chuva", "trovao").contains(weather)) { say(sender, "Clima inválido. Use limpo, chuva ou trovao."); return true; }
        world.setStorm(!weather.equals("limpo")); world.setThundering(weather.equals("trovao")); world.setWeatherDuration(1_000_000); world.setThunderDuration(1_000_000);
        say(sender, "Clima definido como " + weather + " no mundo " + world.getName() + "."); return true;
    }

    private boolean repair(CommandSender sender, String[] args) {
        if (!allowed(sender, "repair")) return true;
        if (args.length > 1) { say(sender, "Uso: /reparar [jogador]. Sem alvo, repara o item na sua mão."); return true; }
        Player target;
        if (args.length == 1) { List<Player> players = targets(sender, args[0]); target = players.size() == 1 ? players.getFirst() : null; }
        else target = sender instanceof Player p ? p : null;
        if (target == null) { say(sender, "Jogador inválido. Informe um nick ou use o comando dentro do jogo."); return true; }
        ItemStack item = target.getInventory().getItemInMainHand();
        if (item.getType().isAir() || !(item.getItemMeta() instanceof Damageable damageable) || !damageable.hasDamage()) { say(sender, "O item na mão de " + target.getName() + " não precisa de reparo."); return true; }
        damageable.setDamage(0); item.setItemMeta(damageable); say(sender, "Item de " + target.getName() + " reparado."); return true;
    }

    private boolean enchant(CommandSender sender, String[] args) {
        if (!allowed(sender, "enchant")) return true;
        if (!(sender instanceof Player player)) { say(sender, "Use este comando dentro do jogo, segurando o item que deseja encantar."); return true; }
        if (args.length != 2) { say(sender, "Uso: /encantar <encantamento> <nível>. Exemplo: /encantar sharpness 10 ou /encantar afiação 10."); return true; }
        ItemStack item = player.getInventory().getItemInMainHand();
        if (item.getType().isAir()) { say(sender, "Segure um item na mão principal antes de usar /encantar."); return true; }
        Enchantment enchantment = findEnchantment(args[0]);
        if (enchantment == null) { say(sender, "Encantamento não encontrado. Use o nome em inglês ou português; veja as opções com /encantar <tab>."); return true; }
        int level;
        try { level = Integer.parseInt(args[1]); } catch (NumberFormatException ex) { level = -1; }
        if (level < 1 || level > 255) { say(sender, "O nível precisa estar entre 1 e 255."); return true; }
        item.addUnsafeEnchantment(enchantment, level);
        say(sender, "Encantamento " + enchantment.getKey().getKey() + " nível " + level + " aplicado ao item na sua mão.");
        return true;
    }

    private boolean worldBarrier(CommandSender sender, String[] args) {
        if (!allowed(sender, "worldrules")) return true;
        if (!(sender instanceof Player player)) { say(sender, "Use /worldbarrier dentro do jogo para centralizar a borda na sua posição."); return true; }
        if (args.length == 1 && args[0].equalsIgnoreCase("status")) {
            org.bukkit.WorldBorder border = player.getWorld().getWorldBorder();
            say(sender, "Borda de " + player.getWorld().getName() + ": raio " + String.format(Locale.ROOT, "%.1f", border.getSize() / 2.0)
                + " blocos; centro X " + String.format(Locale.ROOT, "%.1f", border.getCenter().getX())
                + ", Z " + String.format(Locale.ROOT, "%.1f", border.getCenter().getZ()) + ".");
            return true;
        }
        if (args.length != 1) { say(sender, "Uso: /worldbarrier <raio-em-blocos|status>. A borda será centralizada onde você está, neste mundo."); return true; }
        double radius;
        try { radius = Double.parseDouble(args[0]); } catch (NumberFormatException ex) { radius = -1; }
        if (!Double.isFinite(radius) || radius < 1 || radius > 29_999_984) {
            say(sender, "Raio inválido. Use um número entre 1 e 29999984 blocos."); return true;
        }
        org.bukkit.WorldBorder border = player.getWorld().getWorldBorder();
        border.setCenter(player.getLocation().getX(), player.getLocation().getZ());
        border.setSize(radius * 2);
        say(sender, "Borda definida neste mundo: raio de " + String.format(Locale.ROOT, "%.1f", radius)
            + " blocos a partir do centro; largura total " + String.format(Locale.ROOT, "%.1f", radius * 2) + " blocos.");
        return true;
    }

    private Enchantment findEnchantment(String input) {
        String key = fold(input).replace(' ', '_').replace('-', '_').toLowerCase(Locale.ROOT);
        if (key.startsWith("minecraft:")) key = key.substring("minecraft:".length());
        Map<String, String> aliases = Map.ofEntries(
            Map.entry("protecao", "protection"), Map.entry("protecao_contra_fogo", "fire_protection"), Map.entry("protecao_contra_explosoes", "blast_protection"), Map.entry("protecao_contra_projeteis", "projectile_protection"),
            Map.entry("queda_suave", "feather_falling"), Map.entry("passos_profundos", "depth_strider"), Map.entry("afinidade_aquatica", "aqua_affinity"), Map.entry("respiracao", "respiration"),
            Map.entry("espinhos", "thorns"), Map.entry("queda_de_pluma", "feather_falling"), Map.entry("afiação", "sharpness"), Map.entry("afiacao", "sharpness"), Map.entry("julgamento", "smite"),
            Map.entry("perdicao_dos_artropodes", "bane_of_arthropods"), Map.entry("repulsao", "knockback"), Map.entry("aspecto_flamejante", "fire_aspect"), Map.entry("saque", "looting"),
            Map.entry("eficiencia", "efficiency"), Map.entry("toque_suave", "silk_touch"), Map.entry("fortuna", "fortune"), Map.entry("inquebravel", "unbreaking"),
            Map.entry("poder", "power"), Map.entry("impacto", "punch"), Map.entry("chama", "flame"), Map.entry("infinidade", "infinity"), Map.entry("durabilidade", "unbreaking"),
            Map.entry("remendo", "mending"), Map.entry("maldição_da_ligação", "binding_curse"), Map.entry("maldicao_da_ligacao", "binding_curse"), Map.entry("maldição_do_desaparecimento", "vanishing_curse"), Map.entry("maldicao_do_desaparecimento", "vanishing_curse"),
            Map.entry("velocidade_das_almas", "soul_speed"), Map.entry("passos_gelados", "frost_walker"), Map.entry("iscas", "lure"), Map.entry("sorte_do_mar", "luck_of_the_sea"),
            Map.entry("tridente_impalacao", "impaling"), Map.entry("empalamento", "impaling"), Map.entry("canalizacao", "channeling"), Map.entry("correnteza", "riptide"),
            Map.entry("multitiro", "multishot"), Map.entry("tiro_rapido", "quick_charge"), Map.entry("perfuração", "piercing"), Map.entry("perfuracao", "piercing"),
            Map.entry("densidade", "density"), Map.entry("brecha", "breach"), Map.entry("rajada_de_vento", "wind_burst"), Map.entry("aspecto_de_fogo", "fire_aspect")
        );
        key = aliases.getOrDefault(key, key);
        if (key.contains(":")) try { return org.bukkit.Registry.ENCHANTMENT.get(org.bukkit.NamespacedKey.fromString(key)); }
            catch (IllegalArgumentException ignored) { return null; }
        try { return org.bukkit.Registry.ENCHANTMENT.get(org.bukkit.NamespacedKey.minecraft(key)); }
        catch (IllegalArgumentException ignored) { return null; }
    }

    private boolean enderChest(CommandSender sender, String[] args) {
        if (!allowed(sender, "inventory")) return true;
        if (args.length > 1) { say(sender, "Uso: /bauender [jogador]"); return true; }
        Player target;
        if (args.length == 1) { List<Player> players = targets(sender, args[0]); target = players.size() == 1 ? players.getFirst() : null; }
        else target = sender instanceof Player p ? p : null;
        if (target == null) { say(sender, "Jogador inválido. Informe um nick ou use o comando dentro do jogo."); return true; }
        if (sender instanceof Player viewer) { viewer.openInventory(target.getEnderChest()); say(viewer, "Baú do Ender de " + target.getName() + " aberto."); }
        else say(sender, "Este comando precisa ser usado por um jogador.");
        return true;
    }

    boolean flyFromAdmin(CommandSender sender, String[] args) { return fly(sender, args); }

    boolean teleport(Player sender, String[] args) {
        if (args.length < 1 || args.length > 2) { say(sender, "Uso: /tp <jogador> [jogador-destino]. Com um nome, você vai até ele; com dois, o primeiro vai até o segundo."); return true; }
        List<Player> moving = args.length == 2 ? targets(sender, args[0]) : List.of(sender);
        List<Player> destinations = targets(sender, args.length == 2 ? args[1] : args[0]);
        if (moving.isEmpty() || destinations.size() != 1) { say(sender, "Jogador não encontrado ou alvo ambíguo. Use um nick exato ou @a/@p/@r/@s."); return true; }
        Player destination = destinations.getFirst();
        int moved = 0;
        for (Player target : moving) if (plugin.queueAdminTeleport(target,destination)) {
            if (!target.equals(sender)) say(target, "Seu teleporte foi solicitado.");
            moved++;
        }
        say(sender, moved + " jogador(es) na fila para teleporte até " + destination.getName() + ". A fila atravessa lobby_modos e mundos.");
        return true;
    }

    private boolean fly(CommandSender sender, String[] args) {
        if (!allowed(sender, "fly")) return true;
        if (args.length < 1 || args.length > 2 || !Set.of("on", "off", "ligar", "desligar").contains(args[0].toLowerCase(Locale.ROOT))) {
            say(sender, "Uso: /gfly <on|off> [jogador|@a]"); return true;
        }
        if (!(sender instanceof Player) && args.length < 2) { say(sender, "Pelo console, informe o jogador: /gfly <on|off> <jogador|@a>."); return true; }
        boolean enable = Set.of("on", "ligar").contains(args[0].toLowerCase(Locale.ROOT));
        List<Player> targets = targets(sender, args.length == 2 ? args[1] : "@s");
        if (targets.isEmpty()) { say(sender, "Não encontrei jogadores online para esse alvo."); return true; }
        int changed = 0;
        for (Player target : targets) {
            if (target.getGameMode() == org.bukkit.GameMode.CREATIVE || target.getGameMode() == org.bukkit.GameMode.SPECTATOR) {
                say(target, "O voo é controlado pelo modo de jogo atual."); continue;
            }
            target.setAllowFlight(enable);
            if (!enable) target.setFlying(false);
            say(target, "Voo " + (enable ? "ativado" : "desativado") + ".");
            changed++;
        }
        if (!(sender instanceof Player) || targets.size() > 1 || !targets.getFirst().equals(sender)) say(sender, "Voo atualizado para " + changed + " jogador(es).");
        return true;
    }

    boolean gamerule(CommandSender sender, String[] args) {
        if (!allowed(sender, "worldrules")) return true;
        if (args.length == 1 && args[0].equalsIgnoreCase("listar")) { say(sender, "Regras disponíveis: " + String.join(", ", Arrays.stream(GameRule.values()).map(GameRule::getName).toList())); return true; }
        if (args.length < 2 || args.length > 3) { say(sender, "Uso: /regra <regra> <valor> [mundo]. Consulte as regras com /regra listar."); return true; }
        World world = args.length == 3 ? Bukkit.getWorld(args[2]) : sender instanceof Player p ? p.getWorld() : null;
        if (world == null) { say(sender, "Mundo não encontrado. Pelo console, informe o mundo no fim do comando."); return true; }
        GameRule<?> rule = findRule(args[0]);
        if (rule == null) { say(sender, "Regra desconhecida. Use /regra listar para ver as opções."); return true; }
        try {
            Object value = parseRuleValue(rule, args[1]);
            if (value == null) { say(sender, "Valor inválido para " + rule.getName() + ". Esperado: " + rule.getType().getSimpleName() + "."); return true; }
            setRule(world, rule, value);
            say(sender, rule.getName() + " definida como " + value + " no mundo " + world.getName() + ".");
        } catch (RuntimeException ex) { say(sender, "Não foi possível alterar essa regra neste servidor."); }
        return true;
    }

    private boolean worldToggle(CommandSender sender, String option, String[] args) {
        if (!allowed(sender, "worldrules")) return true;
        if (args.length < 1 || args.length > 2) { say(sender, "Uso: /" + (option.equals("hunger") ? "fome" : "dano") + " <on|off> [mundo]"); return true; }
        String action = args[0].toLowerCase(Locale.ROOT);
        if (!Set.of("on", "off", "ligar", "desligar").contains(action)) { say(sender, "Use on/off ou ligar/desligar."); return true; }
        World world = args.length == 2 ? Bukkit.getWorld(args[1]) : sender instanceof Player p ? p.getWorld() : null;
        if (world == null) { say(sender, "Mundo não encontrado. Pelo console, informe o mundo no fim do comando."); return true; }
        boolean enabled = Set.of("on", "ligar").contains(action);
        if (!plugin.worldRules().setWorldOption(sender, world, option, enabled)) return true;
        say(sender, (option.equals("hunger") ? "Fome" : "Dano") + " " + (enabled ? "ativado" : "desativado") + " no mundo " + world.getName() + ".");
        return true;
    }

    private boolean help(CommandSender sender, String[] args) {
        if (args.length == 0 || (args.length == 1 && args[0].equalsIgnoreCase("ajuda"))) {
            say(sender, "Comandos Orbit: /dar, /tp, /gfly, /speed, /flyspeed, /curar, /comida, /reparar, /encantar, /bauender.");
            say(sender, "Mundos: /regra, /fome, /dano, /luz, /hora, /clima, /mundo. Modos: /lobby_modos.");
            say(sender, "Use /orbit ajuda <comando> para consultar formato e permissões.");
            return true;
        }
        String key = (args[0].equalsIgnoreCase("ajuda") && args.length > 1 ? args[1] : args[0]).toLowerCase(Locale.ROOT).replaceFirst("^/", "");
        Map<String, String> help = Map.ofEntries(
            Map.entry("worldbarrier", "/worldbarrier <raio-em-blocos|status> - define ou consulta a borda do mundo atual, centralizada na sua posição. O raio é a distância até cada lado. Permissão: orbitadmin.worldrules."),
            Map.entry("barreira", "/barreira <raio-em-blocos|status> - alias em português de /worldbarrier. Permissão: orbitadmin.worldrules."),
            Map.entry("flyspeed", "/flyspeed <1-500> [jogador|@a] - ajusta velocidade de voo; 100 restaura padrão. Permissão: orbitadmin.fly."),
            Map.entry("curar", "/curar [jogador|@a] - restaura vida e apaga fogo. Permissão: orbitadmin.heal."),
            Map.entry("comida", "/comida [jogador|@a] - restaura fome e saturação. Permissão: orbitadmin.heal."),
            Map.entry("hora", "/hora <dia|noite|amanhecer|meia-noite> [mundo] - ajusta horário. Permissão: orbitadmin.worldrules."),
            Map.entry("clima", "/clima <limpo|chuva|trovao> [mundo] - ajusta clima. Permissão: orbitadmin.worldrules."),
            Map.entry("reparar", "/reparar [jogador] - repara item na mão. Permissão: orbitadmin.repair."),
            Map.entry("encantar", "/encantar <encantamento> <nível> - encanta o item na mão, inclusive com níveis acima do limite normal; aceita nomes em português ou inglês. Níveis: 1-255. Permissão: orbitadmin.enchant."),
            Map.entry("enchant", "/encantar <encantamento> <nível> - alias em inglês de /encantar. Permissão: orbitadmin.enchant."),
            Map.entry("bauender", "/bauender [jogador] - abre baú do Ender. Permissão: orbitadmin.inventory."),
            Map.entry("dar", "/dar <jogador|@a|@p|@r|@s> <item em português ou inglês> [quantidade] — entrega itens; limite 2304. Permissão: orbitadmin.give."),
            Map.entry("tp", "/tp <jogador> [jogador-destino] — teleporta você ou o primeiro jogador até o destino, inclusive entre lobby_modos e mundos; usa fila. Permissão: orbitadmin.teleport."),
            Map.entry("gfly", "/gfly <on|off> [jogador|@a] — liga ou desliga voo. Permissão: orbitadmin.fly."),
            Map.entry("speed", "/speed <1-500> [jogador|@a] — ajusta velocidade de caminhada em percentual; 100 restaura padrão. Permissão: orbitadmin.fly."),
            Map.entry("regra", "/regra <regra> <valor> [mundo] - consulta/define regra; /regra listar mostra nomes. Também funciona em /mundo <mundo> gamerule <regra> <valor>. Permissão: orbitadmin.worldrules."),
            Map.entry("gamerule", "/regra <regra> <valor> [mundo] - altera regras por mundo; no comando /mundo: /mundo <mundo> gamerule <regra> <valor>. Permissão: orbitadmin.worldrules."),
            Map.entry("fome", "/fome <on|off> [mundo] — permite ou bloqueia perda de fome. Permissão: orbitadmin.worldrules."),
            Map.entry("dano", "/dano <on|off> [mundo] — permite ou bloqueia dano aos jogadores. Permissão: orbitadmin.worldrules."),
            Map.entry("luz", "/luz — alterna sua visão noturna infinita. Use novamente para desligar. Para configurar todos no mundo: /mundo <mundo> luz <on|off|status>. Permissão de mundo: orbitadmin.worldrules."),
            Map.entry("mundo", "/mundo listar|criarnovo|sub|vincular|deletar|dimensao — administração de mundos. Permissão: orbitlobby.manage."),
            Map.entry("lobby_modos", "/lobby_modos [ir <id>|listar|bussola] — abre seletor ou escolhe modo. Permissão: orbitlobby.use.")
        );
        say(sender, help.getOrDefault(key, "Ajuda não encontrada. Use /orbit ajuda para ver os comandos."));
        return true;
    }

    private List<Player> targets(CommandSender sender, String selector) {
        String target = selector.toLowerCase(Locale.ROOT);
        if (target.equals("@s")) return sender instanceof Player p ? List.of(p) : List.of();
        if (target.equals("@a")) return Bukkit.getOnlinePlayers().stream().filter(p -> !(sender instanceof Player viewer) || viewer.canSee(p)).map(p -> (Player)p).toList();
        if (target.equals("@p") && sender instanceof Player p) return Bukkit.getOnlinePlayers().stream().map(candidate -> (Player)candidate).filter(p::canSee).min(Comparator.comparingDouble(candidate -> candidate.getLocation().distanceSquared(p.getLocation()))).map(List::of).orElse(List.of());
        if (target.equals("@r")) {
            List<Player> online = Bukkit.getOnlinePlayers().stream().filter(p -> !(sender instanceof Player viewer) || viewer.canSee(p)).map(p -> (Player)p).toList();
            return online.isEmpty() ? List.of() : List.of(online.get(ThreadLocalRandom.current().nextInt(online.size())));
        }
        Player exact = Bukkit.getPlayerExact(selector);
        return exact != null && (!(sender instanceof Player viewer) || viewer.canSee(exact)) ? List.of(exact) : List.of();
    }

    private Material material(String input) {
        String normalized = fold(input).replace(':', '_').replace(' ', '_').replace('-', '_').toUpperCase(Locale.ROOT);
        if (normalized.startsWith("MINECRAFT_")) normalized = normalized.substring("MINECRAFT_".length());
        Map<String, String> aliases = Map.ofEntries(
            Map.entry("GRAMA", "GRASS_BLOCK"), Map.entry("BLOCO_DE_GRAMA", "GRASS_BLOCK"),
            Map.entry("TERRA", "DIRT"), Map.entry("PEDRA", "STONE"), Map.entry("PEDREGULHO", "COBBLESTONE"),
            Map.entry("AREIA", "SAND"), Map.entry("AREIA_VERMELHA", "RED_SAND"), Map.entry("MADEIRA", "OAK_PLANKS"),
            Map.entry("TABUAS", "OAK_PLANKS"), Map.entry("TRONCO", "OAK_LOG"), Map.entry("FOLHAS", "OAK_LEAVES"),
            Map.entry("VIDRO", "GLASS"), Map.entry("LAPIS_LAZULI", "LAPIS_LAZULI"), Map.entry("FERRO", "IRON_INGOT"),
            Map.entry("OURO", "GOLD_INGOT"), Map.entry("DIAMANTE", "DIAMOND"), Map.entry("ESMERALDA", "EMERALD"),
            Map.entry("REDSTONE", "REDSTONE"), Map.entry("CARVAO", "COAL"), Map.entry("CARVAO_VEGETAL", "CHARCOAL"),
            Map.entry("BARRA_DE_FERRO", "IRON_INGOT"), Map.entry("BARRA_DE_OURO", "GOLD_INGOT"),
            Map.entry("MAÇA_DOURADA", "GOLDEN_APPLE"), Map.entry("MACA_DOURADA", "GOLDEN_APPLE"), Map.entry("MAÇA", "APPLE"), Map.entry("MACA", "APPLE"),
            Map.entry("PICARETA_DE_DIAMANTE", "DIAMOND_PICKAXE"), Map.entry("ESPADA_DE_DIAMANTE", "DIAMOND_SWORD"),
            Map.entry("PICARETA_DE_FERRO", "IRON_PICKAXE"), Map.entry("ESPADA_DE_FERRO", "IRON_SWORD"),
            Map.entry("BLOCO_DE_DIAMANTE", "DIAMOND_BLOCK"), Map.entry("BLOCO_DE_FERRO", "IRON_BLOCK"),
            Map.entry("TOCHA", "TORCH"), Map.entry("BAU", "CHEST"), Map.entry("BANCADA", "CRAFTING_TABLE"),
            Map.entry("BALDE_DE_AGUA", "WATER_BUCKET"), Map.entry("BALDE_DE_LAVA", "LAVA_BUCKET"),
            Map.entry("MADEIRA_DE_CARVALHO", "OAK_PLANKS"), Map.entry("BLOCO_DE_PEDRA", "STONE")
        );
        String candidate = aliases.getOrDefault(normalized, normalized);
        Material found = Material.matchMaterial(candidate);
        if (found != null) return found;
        String compact = candidate.replace("_", "");
        return Arrays.stream(Material.values()).filter(m -> m.isItem() && m.name().replace("_", "").equalsIgnoreCase(compact)).findFirst().orElse(null);
    }

    private String displayItem(Material material) {
        return switch (material) {
            case GRASS_BLOCK -> "bloco de grama"; case DIRT -> "terra"; case STONE -> "pedra"; case COBBLESTONE -> "pedregulho";
            case SAND -> "areia"; case RED_SAND -> "areia vermelha"; case OAK_PLANKS -> "tábuas de carvalho"; case OAK_LOG -> "tronco de carvalho";
            case DIAMOND -> "diamante"; case IRON_INGOT -> "barra de ferro"; case GOLD_INGOT -> "barra de ouro"; case EMERALD -> "esmeralda";
            case GOLDEN_APPLE -> "maçã dourada"; case APPLE -> "maçã"; case DIAMOND_SWORD -> "espada de diamante"; case DIAMOND_PICKAXE -> "picareta de diamante";
            case TORCH -> "tocha"; case CHEST -> "baú"; case CRAFTING_TABLE -> "bancada de trabalho"; case WATER_BUCKET -> "balde de água"; case LAVA_BUCKET -> "balde de lava";
            default -> material.name().toLowerCase(Locale.ROOT).replace('_', ' ');
        };
    }
    private String fold(String value) { return Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}+", ""); }
    private GameRule<?> findRule(String input) {
        String key = fold(input).replace("_", "").toLowerCase(Locale.ROOT);
        return Arrays.stream(GameRule.values()).filter(rule -> fold(rule.getName()).replace("_", "").equalsIgnoreCase(key)).findFirst().orElse(null);
    }
    private Object parseRuleValue(GameRule<?> rule, String value) {
        String normalized = value.toLowerCase(Locale.ROOT);
        if (rule.getType() == Boolean.class) return switch (normalized) { case "true", "on", "sim", "ligado" -> true; case "false", "off", "nao", "não", "desligado" -> false; default -> null; };
        if (rule.getType() == Integer.class) try { return Integer.valueOf(value); } catch (NumberFormatException ignored) { return null; }
        return null;
    }
    @SuppressWarnings({"rawtypes", "unchecked"}) private void setRule(World world, GameRule rule, Object value) { world.setGameRule(rule, value); }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (args.length == 1) return switch (name) {
            case "gfly", "fome", "dano" -> starts(List.of("on", "off", "status", "ligar", "desligar"), args[0]);
            case "orbit" -> starts(List.of("ajuda"), args[0]);
            case "dar", "curar", "comida", "reparar", "bauender" -> targetsForCompletion(sender, args[0]);
            case "encantar" -> starts(java.util.stream.StreamSupport.stream(org.bukkit.Registry.ENCHANTMENT.spliterator(), false).map(e -> e.getKey().getKey()).toList(), args[0]);
            case "speed", "flyspeed" -> starts(List.of("50", "100", "200", "400"), args[0]);
            case "regra" -> { List<String> options = new ArrayList<>(List.of("listar")); options.addAll(Arrays.stream(GameRule.values()).map(GameRule::getName).toList()); yield starts(options, args[0]); }
            case "hora" -> starts(List.of("dia", "noite", "amanhecer", "meia-noite"), args[0]);
            case "clima" -> starts(List.of("limpo", "chuva", "trovao"), args[0]);
            case "worldbarrier" -> starts(List.of("100", "500", "1000", "status"), args[0]);
            default -> List.of();
        };
        if (args.length == 2 && name.equals("dar")) {
            List<String> items = new ArrayList<>(List.of("bloco de grama", "grama", "terra", "pedra", "areia", "diamante", "ferro", "ouro", "espada de diamante", "picareta de diamante", "maçã dourada"));
            Arrays.stream(Material.values()).filter(Material::isItem).map(m -> m.name().toLowerCase(Locale.ROOT)).forEach(items::add);
            return starts(items, args[1]);
        }
        if (args.length == 3 && name.equals("dar")) return starts(List.of("1", "8", "16", "32", "64"), args[2]);
        if (args.length == 2 && name.equals("encantar")) return starts(List.of("1", "2", "3", "5", "10", "255"), args[1]);
        if (args.length == 2 && Set.of("speed", "flyspeed", "gfly", "curar", "comida", "reparar", "bauender").contains(name)) return targetsForCompletion(sender, args[1]);
        if (args.length == 2 && Set.of("fome", "dano", "luz", "hora", "clima").contains(name)) return starts(Bukkit.getWorlds().stream().map(World::getName).toList(), args[1]);
        if (args.length == 2 && name.equals("orbit")) return starts(List.of("dar", "tp", "gfly", "speed", "flyspeed", "regra", "fome", "dano", "luz", "curar", "comida", "hora", "clima", "worldbarrier", "reparar", "encantar", "bauender", "mundo", "lobby_modos"), args[1]);
        if (args.length == 2 && name.equals("regra")) return starts(List.of("true", "false", "on", "off", "sim", "não", "0", "1"), args[1]);
        if (args.length == 3 && name.equals("regra")) return starts(Bukkit.getWorlds().stream().map(World::getName).toList(), args[2]);
        return List.of();
    }
    private List<String> starts(Collection<String> values, String prefix) { return values.stream().filter(s -> fold(s).toLowerCase(Locale.ROOT).startsWith(fold(prefix).toLowerCase(Locale.ROOT))).distinct().toList(); }
    private List<String> targetsForCompletion(CommandSender sender, String prefix) {
        List<String> names = new ArrayList<>(List.of("@a", "@p", "@r", "@s"));
        Bukkit.getOnlinePlayers().stream().filter(p -> !(sender instanceof Player viewer) || viewer.canSee(p)).map(Player::getName).forEach(names::add);
        return names.stream().filter(s -> s.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT))).toList();
    }
}
