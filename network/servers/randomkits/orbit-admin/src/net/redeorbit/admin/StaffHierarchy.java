package net.redeorbit.admin;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.model.group.Group;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.types.InheritanceNode;
import net.luckperms.api.node.types.MetaNode;
import net.luckperms.api.node.types.PermissionNode;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.concurrent.CompletableFuture;

/** Explicit staff authority policy. Visual prefixes and primary-group weights never grant authority. */
final class StaffHierarchy {
    static final List<String> ROLES = List.of("dono", "gerente", "admin", "mod", "suporte");
    private static final Map<String, Integer> LEVEL = Map.of("dono", 100, "gerente", 80, "admin", 60, "mod", 40, "suporte", 20);
    private static final Set<String> VIPS = Set.of("eclipse", "astral", "quasar", "blazar", "hypernova", "oblivion");
    private static final Map<String, String> VIP_PREFIXES = Map.of(
        "eclipse", "&f\uE008 ", "astral", "&f\uE007 ", "quasar", "&f\uE006 ",
        "blazar", "&f\uE02C ", "hypernova", "&f\uE02D ", "oblivion", "&f\uE005 "
    );
    private static final String PARTNER_PREFIX = "&f\uE004 ";
    private static final UUID OWNER = UUID.fromString("19bcb424-3df2-3fe3-a870-03cd251e3391");
    private static final Map<String, List<String>> ROLE_PERMISSIONS = Map.of(
        "suporte", List.of("open", "warn", "mute", "vanish"),
        "mod", List.of("open", "kick", "tempban", "teleport", "vanish", "warn", "mute"),
        "admin", List.of("open", "kick", "ban", "tempban", "unban", "teleport", "fly", "vanish", "gamemode", "warn", "mute", "stats.reset"),
        "gerente", List.of("open", "kick", "ban", "tempban", "unban", "teleport", "fly", "vanish", "gamemode", "warn", "mute", "stats.reset", "staff.manage", "partner.manage", "vip.manage", "worldrules", "give", "heal", "repair", "enchant", "inventory"),
        "dono", List.of("open", "kick", "ban", "tempban", "unban", "teleport", "fly", "vanish", "gamemode", "warn", "mute", "stats.reset", "staff.manage", "partner.manage", "vip.manage", "worldrules", "give", "heal", "repair", "enchant", "inventory", "override", "reload", "eters.manage")
    );
    private static final Set<String> REMOVE_EXACT = Set.of(
        "orbitlobby.manage", "orbitdisplay.manage", "minecraft.command.*", "worldedit.*", "worldguard.*",
        "worldguard.region.bypass.*", "orbitcreative.admin", "orbitcreative.worldedit.bypass", "networkguard.admin",
        "custommenus.admin", "custommenus.create", "custommenus.delete", "custommenus.reload",
        "orbitsmp.admin", "orbitsmp.admin.economy", "orbitsmp.admin.mundo", "orbitsmp.admin.world",
        "orbitsmp.admin.kit", "orbitsmp.admin.daily", "orbitsmp.admin.market", "orbitsmp.admin.quests", "orbitsmp.admin.bounty", "orbitkits.admin"
    );
    private static final Set<String> SAFE_WORLDGUARD = Set.of(
        "worldguard.notify", "worldguard.region.wand", "worldguard.region.list", "worldguard.region.list.own"
    );

    private final OrbitAdmin plugin;
    private final LuckPerms lp;

    StaffHierarchy(OrbitAdmin plugin) {
        this.plugin = plugin;
        this.lp = LuckPermsProvider.get();
    }

    void initialize() {
        CompletableFuture<Void> chain = CompletableFuture.completedFuture(null);
        for (String role : ROLES) chain = chain.thenCompose(ignored -> ensureGroup(role));
        for (String vip : VIPS) chain = chain.thenCompose(ignored -> ensureGroup(vip));
        chain.thenRun(() -> {
            List<CompletableFuture<Void>> updates = new ArrayList<>();
            for (String role : ROLES) updates.add(lp.getGroupManager().modifyGroup(role, group -> configureGroup(group, role)));
            updates.add(lp.getGroupManager().modifyGroup("parceiro", this::configurePartnerGroup));
            for (String vip : VIPS) updates.add(lp.getGroupManager().modifyGroup(vip, group -> configureVipGroup(group, vip)));
            CompletableFuture.allOf(updates.toArray(CompletableFuture[]::new)).join();
            plugin.getLogger().info("Hierarquia Orbit aplicada via LuckPerms: cargos separados, permissões administrativas explícitas e herança Default preservada.");
        }).exceptionally(error -> {
            plugin.getLogger().severe("Falha ao preparar hierarquia Orbit no LuckPerms: " + error.getMessage());
            return null;
        });
    }

    private CompletableFuture<Void> ensureGroup(String role) {
        return lp.getGroupManager().loadGroup(role).thenCompose(found -> {
            if (found.isPresent()) return CompletableFuture.completedFuture(null);
            return lp.getGroupManager().createAndLoadGroup(role).thenApply(group -> null);
        });
    }

    private void configureGroup(Group group, String role) {
        cleanRoleGroup(group, true);
        group.data().clear(node -> node instanceof PermissionNode permission
            && permission.getPermission().toLowerCase(Locale.ROOT).startsWith("orbit.nametag."));
        group.data().add(InheritanceNode.builder("default").build());
        for (String node : ROLE_PERMISSIONS.get(role)) group.data().add(PermissionNode.builder("orbitadmin." + node).value(true).build());
        if (role.equals("admin") || role.equals("gerente") || role.equals("dono")) {
            group.data().add(PermissionNode.builder("orbitchat.announce.network").value(true).build());
            group.data().add(PermissionNode.builder("orbitchat.announce.mode").value(true).build());
        }
        if (role.equals("gerente") || role.equals("dono"))
            group.data().add(PermissionNode.builder("orbitchat.announce.manage").value(true).build());
        if (role.equals("dono")) group.data().add(PermissionNode.builder("*").value(true).build());
        group.data().add(PermissionNode.builder("orbit.nametag." + role).value(true).build());
        if (role.equals("gerente") || role.equals("dono")) {
            group.data().add(PermissionNode.builder("orbitlobby.manage").value(true).build());
            group.data().add(PermissionNode.builder("orbitdisplay.manage").value(true).build());
        }
        if (role.equals("admin") || role.equals("gerente") || role.equals("dono"))
            group.data().add(PermissionNode.builder("networkguard.alerts").value(true).build());
        if (role.equals("admin") || role.equals("gerente") || role.equals("dono"))
            group.data().add(PermissionNode.builder("orbitsmp.admin.quests").value(true).build());
        if (role.equals("admin") || role.equals("gerente") || role.equals("dono")) {
            group.data().add(PermissionNode.builder("orbitsmp.events.admin").value(true).build());
            group.data().add(PermissionNode.builder("orbitsmp.boosts.admin").value(true).build());
        }
        if (role.equals("mod") || role.equals("admin") || role.equals("gerente") || role.equals("dono"))
            group.data().add(PermissionNode.builder("orbitadmin.mode").value(true).build());
        if (role.equals("admin") || role.equals("gerente") || role.equals("dono"))
            group.data().add(PermissionNode.builder("orbitsmp.admin.bounty").value(true).build());
        if (role.equals("gerente") || role.equals("dono")) {
            group.data().add(PermissionNode.builder("orbitcreative.admin").value(true).build());
            group.data().add(PermissionNode.builder("custommenus.edit").value(true).build());
        }
        if (role.equals("dono")) {
            for (String node : List.of("orbitsmp.admin.economy", "orbitsmp.admin.mundo", "orbitsmp.admin.world", "orbitsmp.admin.kit", "orbitsmp.admin.daily", "orbitsmp.admin.market", "orbitsmp.admin.quests", "orbitsmp.admin.bounty", "custommenus.admin", "custommenus.create", "custommenus.delete", "custommenus.reload", "networkguard.admin", "orbitcreative.worldedit.bypass"))
                group.data().add(PermissionNode.builder(node).value(true).build());
        }
    }

    private void configureVipGroup(Group group, String role) {
        cleanRoleGroup(group, false);
        group.data().clear(node -> node instanceof PermissionNode permission
            && permission.getPermission().equalsIgnoreCase("orbit.nametag." + role));
        group.data().clear(node -> node instanceof MetaNode meta && meta.getMetaKey().equals("prefix"));
        group.data().add(InheritanceNode.builder("default").build());
        group.data().add(PermissionNode.builder("orbit.nametag." + role).value(true).build());
        String prefix = VIP_PREFIXES.get(role);
        if (prefix != null) group.data().add(MetaNode.builder("prefix", prefix).build());
    }

    private void configurePartnerGroup(Group group) {
        cleanRoleGroup(group, false);
        group.data().clear(node -> node instanceof PermissionNode permission
            && permission.getPermission().equalsIgnoreCase("orbit.nametag.parceiro"));
        group.data().clear(node -> node instanceof MetaNode meta && meta.getMetaKey().equals("prefix"));
        group.data().add(InheritanceNode.builder("default").build());
        group.data().add(PermissionNode.builder("orbit.nametag.parceiro").value(true).build());
        group.data().add(MetaNode.builder("prefix", PARTNER_PREFIX).build());
    }

    private void cleanRoleGroup(Group group, boolean staff) {
        group.data().clear(node -> {
            if (node instanceof PermissionNode permission) {
                String key = permission.getPermission().toLowerCase(Locale.ROOT);
                if (staff) return key.equals("*") || key.endsWith(".*") || REMOVE_EXACT.contains(key)
                    || key.startsWith("orbitadmin.") || key.equals("networkguard.alerts") || key.startsWith("orbitcreative.admin")
                    || key.startsWith("worldguard.region.") && !SAFE_WORLDGUARD.contains(key);
                return key.equals("*") || key.equals("orbitadmin.*") || key.equals("minecraft.command.*")
                    || key.equals("worldedit.*") || key.equals("worldguard.*") || key.equals("worldguard.region.bypass.*");
            }
            // Preserve LuckPerms weights used by TAB and rank displays.
            return false;
        });
    }

    int authority(Player player) {
        try {
            User user = lp.getUserManager().getUser(player.getUniqueId());
            if (user == null) user = lp.getPlayerAdapter(Player.class).getUser(player);
            return user == null ? 0 : authority(user);
        } catch (RuntimeException unavailable) { return 0; }
    }
    String role(Player player) {
        try {
            User user = lp.getUserManager().getUser(player.getUniqueId());
            if (user == null) user = lp.getPlayerAdapter(Player.class).getUser(player);
            return user == null ? "default" : role(user);
        } catch (RuntimeException unavailable) { return "default"; }
    }

    private int authority(User user) {
        int rank = 0;
        for (Group group : user.getInheritedGroups(user.getQueryOptions()))
            rank = Math.max(rank, LEVEL.getOrDefault(group.getName().toLowerCase(Locale.ROOT), 0));
        return rank;
    }

    private String role(User user) {
        String best = "default";
        int rank = 0;
        for (Group group : user.getInheritedGroups(user.getQueryOptions())) {
            String name = group.getName().toLowerCase(Locale.ROOT);
            int candidate = LEVEL.getOrDefault(name, 0);
            if (candidate > rank) { rank = candidate; best = name; }
        }
        return best;
    }

    boolean canPunish(Player actor, Player target, String action) {
        return canPunish(actor, target.getUniqueId(), target.getName(), target.isOp(), target.hasPermission("orbitadmin.protected"), action);
    }

    private boolean canPunish(Player actor, UUID targetId, String name, boolean op, boolean protectedNode, String action) {
        if (targetId.equals(actor.getUniqueId())) { plugin.tell(actor, "Você não pode punir a si mesmo."); return false; }
        if (targetId.equals(OWNER)) { plugin.tell(actor, "A conta proprietária está protegida."); return false; }
        int actorRank = authority(actor);
        if (actorRank == 0) { plugin.tell(actor, "Você não tem autoridade de moderação."); return false; }
        User known = lp.getUserManager().getUser(targetId);
        if (known == null) { plugin.tell(actor, "Não foi possível confirmar o cargo de " + name + "; ação bloqueada."); return false; }
        int targetRank = authority(known);
        boolean staff = targetRank > 0 || op || protectedNode;
        if (staff && (actorRank < 60 || actorRank <= targetRank)) {
            plugin.tell(actor, "Hierarquia impede essa punição. Seu cargo precisa ser Admin ou superior e acima do alvo.");
            return false;
        }
        if (action.equals("warn") || action.equals("mute") || action.equals("unmute")) return true;
        if (action.equals("kick") || action.startsWith("ban")) {
            if (actorRank < 40) { plugin.tell(actor, "Suporte pode advertir e silenciar; kick e ban são restritos a Moderador ou superior."); return false; }
            if (action.equals("ban") && actorRank < 60) { plugin.tell(actor, "Banimento permanente é restrito a Admin ou superior."); return false; }
        }
        return true;
    }

    boolean targetAllowed(Player actor, Player target) { return canPunish(actor, target, "kick"); }

    boolean command(CommandSender sender, String[] args) {
        if (!(sender instanceof Player actor)) { sender.sendMessage("Use dentro do jogo."); return true; }
        if (args.length == 0 || args[0].equalsIgnoreCase("ajuda")) {
            sender.sendMessage("/staff cargo <jogador> <dono|gerente|admin|mod|suporte|remover>");
            sender.sendMessage("/staff parceiro <jogador> <on|off> | /staff vip <jogador> <eclipse|astral|quasar|blazar|hypernova|oblivion|remover>");
            return true;
        }
        String action = args[0].toLowerCase(Locale.ROOT);
        String needed = action.equals("cargo") ? "staff.manage" : action.equals("parceiro") ? "partner.manage" : action.equals("vip") ? "vip.manage" : "";
        if (needed.isEmpty() || !plugin.staffModeActive(actor) || !actor.hasPermission("orbitadmin." + needed)) { plugin.tell(actor, "Ação inválida, Admin Mode desligado ou sem permissão."); return true; }
        if (args.length != 3 && args.length != 4) { plugin.tell(actor, "Use /staff ajuda."); return true; }
        if (action.equals("cargo") && args.length != 3 || !action.equals("cargo") && args.length != 4) { plugin.tell(actor, "Use /staff ajuda."); return true; }
        String targetName = args[1];
        String value = args[action.equals("cargo") ? 2 : 3].toLowerCase(Locale.ROOT);
        lp.getUserManager().lookupUniqueId(targetName).thenCompose(id -> {
            if (id == null) return CompletableFuture.failedFuture(new IllegalArgumentException("Jogador desconhecido"));
            if (id.equals(actor.getUniqueId()) || id.equals(OWNER) && !role(actor).equals("dono")) return CompletableFuture.failedFuture(new IllegalArgumentException("Conta protegida ou alteração do próprio cargo"));
            return lp.getUserManager().loadUser(id, targetName).thenCompose(user -> {
                String targetRole = role(user);
                if (!role(actor).equals("dono") && LEVEL.getOrDefault(targetRole, 0) >= authority(actor))
                    return CompletableFuture.failedFuture(new IllegalArgumentException("O alvo não está abaixo do seu cargo"));
                if (action.equals("cargo")) {
                    if (!value.equals("remover") && !ROLES.contains(value)) return CompletableFuture.failedFuture(new IllegalArgumentException("Cargo inválido"));
                    if (!role(actor).equals("dono") && LEVEL.getOrDefault(value, 0) >= authority(actor)) return CompletableFuture.failedFuture(new IllegalArgumentException("Gerente não pode conceder cargo igual ou superior ao próprio"));
                    user.data().clear(node -> node instanceof InheritanceNode inheritance && ROLES.contains(inheritance.getGroupName().toLowerCase(Locale.ROOT)));
                    if (!value.equals("remover")) user.data().add(InheritanceNode.builder(value).build());
                } else if (action.equals("parceiro")) {
                    if (!value.equals("on") && !value.equals("off")) return CompletableFuture.failedFuture(new IllegalArgumentException("Use on ou off"));
                    if (value.equals("on")) user.data().add(InheritanceNode.builder("parceiro").build());
                    else user.data().clear(node -> node instanceof InheritanceNode inheritance && inheritance.getGroupName().equalsIgnoreCase("parceiro"));
                } else {
                    if (!value.equals("remover") && !VIPS.contains(value)) return CompletableFuture.failedFuture(new IllegalArgumentException("VIP inválido"));
                    user.data().clear(node -> node instanceof InheritanceNode inheritance && VIPS.contains(inheritance.getGroupName().toLowerCase(Locale.ROOT)));
                    if (!value.equals("remover")) user.data().add(InheritanceNode.builder(value).build());
                }
                return lp.getUserManager().saveUser(user).thenApply(ignored -> id);
            });
        }).whenComplete((id, error) -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (error != null) { plugin.tell(actor, "Alteração negada: " + Objects.toString(error.getCause() == null ? error.getMessage() : error.getCause().getMessage(), "falha")); return; }
            Player online = Bukkit.getPlayer(id);
            if (online != null) { online.recalculatePermissions(); lp.getContextManager().signalContextUpdate(online); }
            plugin.audit(actor, "staff-" + action, targetName, value);
            plugin.tell(actor, "Alteração salva para " + targetName + ".");
        }));
        return true;
    }

    List<String> complete(CommandSender sender, String[] args) {
        if (args.length == 1) return List.of("cargo", "parceiro", "vip").stream().filter(s -> sender.hasPermission("orbitadmin." + switch (s) { case "cargo" -> "staff.manage"; case "parceiro" -> "partner.manage"; default -> "vip.manage"; })).toList();
        if (args.length == 3 && args[0].equalsIgnoreCase("cargo")) return List.of("dono", "gerente", "admin", "mod", "suporte", "remover");
        if (args.length == 3 && args[0].equalsIgnoreCase("parceiro")) return List.of("on", "off");
        if (args.length == 3 && args[0].equalsIgnoreCase("vip")) return List.of("eclipse", "astral", "quasar", "blazar", "hypernova", "oblivion", "remover");
        if (args.length == 2) return Bukkit.getOnlinePlayers().stream().map(Player::getName).sorted().toList();
        return List.of();
    }
}
