package net.redeorbit.admin;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.context.ContextCalculator;
import net.luckperms.api.model.group.Group;
import net.luckperms.api.model.user.User;
import net.luckperms.api.node.Node;
import net.luckperms.api.node.NodeType;
import net.luckperms.api.node.types.InheritanceNode;
import net.luckperms.api.node.types.PermissionNode;
import net.luckperms.api.util.Tristate;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.event.server.ServerCommandEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Persistent, fail-closed player/admin mode switch. */
final class AdminMode implements Listener {
    private static final String MODE_CONTEXT = "orbit-admin-mode";
    private static final Set<String> STAFF = Set.of("dono", "gerente", "admin", "mod", "suporte");
    private static final Set<String> MODE_AUTHORIZED = Set.of("dono", "gerente", "admin", "mod");
    private static final String MODE_PERMISSION = "orbitadmin.mode";
    private static final Set<String> ECLIPSE = Set.of("eclipse", "astral", "quasar", "blazar", "hypernova", "oblivion", "vip", "pro", "overlord", "shine");
    private static final Set<String> COMMON = Set.of("orbitlobby.use", "orbitcreative.use", "voicechat.speak", "voicechat.listen", "voicechat.groups");

    private final OrbitAdmin plugin;
    private final File file;
    private final Map<UUID, Boolean> disabled = new ConcurrentHashMap<>();
    private final Map<UUID, Set<Node>> appliedNodes = new HashMap<>();
    private final Set<UUID> operatorAccounts = ConcurrentHashMap.newKeySet();
    private final ContextCalculator<Player> calculator;
    private YamlConfiguration data;
    private LuckPerms luckPerms;

    AdminMode(OrbitAdmin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "admin-mode.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
        for (String raw : data.getStringList("disabled")) try { disabled.put(UUID.fromString(raw), true); } catch (IllegalArgumentException ignored) {}
        for (String raw : data.getStringList("operator-accounts")) try { operatorAccounts.add(UUID.fromString(raw)); } catch (IllegalArgumentException ignored) {}
        for (OfflinePlayer operator : Bukkit.getOperators()) if (operator.getUniqueId() != null) operatorAccounts.add(operator.getUniqueId());
        persistOperatorAccounts();
        if (Bukkit.getPluginManager().isPluginEnabled("LuckPerms")) {
            try {
                luckPerms = LuckPermsProvider.get();
                calculator = (player, context) -> {
                    if (isDisabled(player.getUniqueId())) context.accept(MODE_CONTEXT, "off");
                    for (String group : independentVipGroups(player)) context.accept("orbit-independent-eclipse", group);
                };
                luckPerms.getContextManager().registerCalculator(calculator);
            } catch (IllegalStateException ex) {
                throw new IllegalStateException("LuckPerms API indisponivel; Admin Mode nao pode iniciar com seguranca.", ex);
            }
        } else {
            calculator = null;
            plugin.getLogger().severe("LuckPerms ausente: Admin Mode falha fechado e nao libera privilegios.");
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
        for (Player player : Bukkit.getOnlinePlayers()) enforceOnJoin(player);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) if (isDisabled(player.getUniqueId())) refreshRestrictions(player);
        }, 100L, 100L);
    }

    boolean isDisabled(UUID id) { return disabled.containsKey(id); }

    boolean isActive(Player player) {
        return !isDisabled(player.getUniqueId()) && authenticated(player) && currentlyAuthorized(player);
    }

    boolean handle(CommandSender sender, String command, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("Use dentro do jogo."); return true; }
        if (!authenticated(player) || !currentlyAuthorized(player)) {
            plugin.tell(player, "Você não possui autorização atual para utilizar o Admin Mode.");
            return true;
        }
        boolean enable;
        if (command.equalsIgnoreCase("god") && args.length == 0) enable = isDisabled(player.getUniqueId());
        else if (command.equalsIgnoreCase("adminmode") && args.length == 0) {
            plugin.tell(player, "Admin Mode: " + (isDisabled(player.getUniqueId()) ? "desativado" : "ativado") + ". Use /adminmode <true|false>.");
            return true;
        } else if (args.length == 1 && (args[0].equalsIgnoreCase("true") || args[0].equalsIgnoreCase("false"))) enable = Boolean.parseBoolean(args[0]);
        else { plugin.tell(player, "Use /adminmode <true|false> ou /god."); return true; }
        if (enable == !isDisabled(player.getUniqueId())) {
            plugin.tell(player, enable ? "Admin Mode ja esta ativado." : "Admin Mode ja esta desativado.");
            return true;
        }
        if (enable) activate(player); else deactivate(player);
        return true;
    }

    private void activate(Player player) {
        // Authorization is checked again immediately before any privilege restoration.
        if (!authenticated(player) || !currentlyAuthorized(player) || luckPerms == null) {
            plugin.tell(player, "Não foi possível confirmar sua autorização. Nenhum privilégio foi restaurado.");
            return;
        }
        if(!plugin.switchAdminModeInventory(player,true))return;
        disabled.remove(player.getUniqueId());
        try{persistDisabled();}catch(RuntimeException ex){disabled.put(player.getUniqueId(),true);plugin.switchAdminModeInventory(player,false);plugin.tell(player,"Não foi possível salvar o Admin Mode; alternância cancelada.");return;}
        clearRestrictions(player);
        luckPerms.getContextManager().signalContextUpdate(player);
        luckPerms.getContextManager().invalidateCache(player);
        if (operatorAccounts.contains(player.getUniqueId())) player.setOp(true);
        player.recalculatePermissions();
        plugin.adminModeStarOn(player);
        plugin.audit(player, "adminmode", player.getName(), "true");
        plugin.tell(player, "Admin Mode ativado. Inventário administrativo carregado e estrela no slot 9.");
    }

    private void deactivate(Player player) {
        plugin.adminModeStarOff(player);
        if(!plugin.switchAdminModeInventory(player,false)){plugin.adminModeStarOn(player);return;}
        plugin.adminModeStarOff(player);
        // Persist first: a crash during cleanup must recover in restricted mode.
        disabled.put(player.getUniqueId(), true);
        boolean saved = true;
        try { persistDisabled(); }
        catch (RuntimeException ex) { saved = false; plugin.getLogger().severe("Falha persistindo Admin Mode off para " + player.getUniqueId() + "; jogador continuara restrito nesta sessao."); }
        player.setOp(false);
        if (player.isFlying()) player.setFlying(false);
        player.setAllowFlight(false);
        player.setGameMode(GameMode.SURVIVAL);
        plugin.adminModeVanishOff(player);
        boolean restrictionsRefreshed=true;
        try { refreshRestrictions(player); }
        catch (RuntimeException ex) { restrictionsRefreshed=false;plugin.getLogger().severe("Admin Mode off persistiu, mas falhou ao atualizar permissões de "+player.getName()+": "+ex.getMessage()); }
        plugin.audit(player, "adminmode", player.getName(), "false");
        plugin.tell(player, !saved ? "Admin Mode desativado nesta sessão, mas não foi possível salvar o estado. Avise o Dono antes de sair." : !restrictionsRefreshed ? "Admin Mode desativado e OP removido, mas a atualização de permissões falhou. Avise o Dono." : "Admin Mode desativado. Agora você está jogando normalmente.");
    }

    private void enforceOnJoin(Player player) {
        if (player.isOp()) { operatorAccounts.add(player.getUniqueId()); persistOperatorAccounts(); }
        if (!isDisabled(player.getUniqueId())) return;
        // OP is stripped synchronously before delayed permission reconciliation.
        player.setOp(false);
        if (player.isFlying()) player.setFlying(false);
        player.setAllowFlight(false);
        player.setGameMode(GameMode.SURVIVAL);
        plugin.adminModeVanishOff(player);
        Bukkit.getScheduler().runTask(plugin, () -> { if (player.isOnline() && isDisabled(player.getUniqueId())) refreshRestrictions(player); });
    }

    private void refreshRestrictions(Player player) {
        if (luckPerms == null) return;
        User user = luckPerms.getPlayerAdapter(Player.class).getUser(player);
        clearRestrictions(player, user);
        Set<String> permissions = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Group group : user.getInheritedGroups(user.getQueryOptions())) {
            if (!STAFF.contains(group.getName().toLowerCase(Locale.ROOT))) continue;
            for (Node raw : group.getNodes(NodeType.PERMISSION)) {
                if (!(raw instanceof PermissionNode node) || !node.getValue()) continue;
                String name = node.getPermission().toLowerCase(Locale.ROOT);
                if (!name.equals(MODE_PERMISSION)) permissions.add(name);
            }
        }
        Set<Node> added = new LinkedHashSet<>();
        appliedNodes.put(player.getUniqueId(), added);
        permissions.remove(MODE_PERMISSION);
        for (String permission : permissions) {
            if(permission==null||permission.isBlank())continue;
            PermissionNode deny;
            try { deny = PermissionNode.builder(permission).value(false).withContext(MODE_CONTEXT, "off").build(); }
            catch (IllegalArgumentException invalidNode) {
                plugin.getLogger().warning("Ignorando nó que não é permissão durante Admin Mode: " + permission);
                continue;
            }
            user.transientData().add(deny);
            added.add(deny);
        }
        PermissionNode toggle = PermissionNode.builder(MODE_PERMISSION).value(true).withContext(MODE_CONTEXT, "off").build();
        user.transientData().add(toggle);
        added.add(toggle);
        appliedNodes.put(player.getUniqueId(), added);
        luckPerms.getContextManager().signalContextUpdate(player);
        luckPerms.getContextManager().invalidateCache(player);
        player.recalculatePermissions();
    }

    private void clearRestrictions(Player player) {
        if (luckPerms == null) return;
        clearRestrictions(player, luckPerms.getPlayerAdapter(Player.class).getUser(player));
        player.recalculatePermissions();
    }

    private void clearRestrictions(Player player, User user) {
        Set<Node> old = appliedNodes.remove(player.getUniqueId());
        if (old != null) for (Node node : old) user.transientData().remove(node);
    }

    private boolean currentlyAuthorized(Player player) {
        if (luckPerms == null) return false;
        User user = luckPerms.getUserManager().getUser(player.getUniqueId());
        if (user == null) {
            try { user = luckPerms.getPlayerAdapter(Player.class).getUser(player); }
            catch (RuntimeException unavailable) { return false; }
        }
        if (user == null) return false;
        Set<String> roles=new HashSet<>();
        user.getInheritedGroups(user.getQueryOptions()).forEach(group->roles.add(group.getName().toLowerCase(Locale.ROOT)));
        return roles.stream().anyMatch(MODE_AUTHORIZED::contains) || operatorAccounts.contains(player.getUniqueId());
    }

    private Set<String> independentVipGroups(Player player) {
        if (luckPerms == null) return Set.of();
        return independentVipGroups(luckPerms.getPlayerAdapter(Player.class).getUser(player));
    }

    private Set<String> independentVipGroups(User user) {
        Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (InheritanceNode node : user.getNodes(NodeType.INHERITANCE)) {
            String name = node.getGroupName().toLowerCase(Locale.ROOT);
            if (node.getValue() && node.getContexts().isEmpty() && ECLIPSE.contains(name)) names.add(name);
        }
        return names;
    }

    private boolean authenticated(Player player) {
        if (Bukkit.getOnlineMode()) return true;
        Plugin authMe = Bukkit.getPluginManager().getPlugin("AuthMe");
        if (authMe == null || !authMe.isEnabled()) return false;
        try {
            Class<?> api = Class.forName("fr.xephi.authme.api.v3.AuthMeApi");
            Object instance = api.getMethod("getInstance").invoke(null);
            Method method = api.getMethod("isAuthenticated", Player.class);
            return Boolean.TRUE.equals(method.invoke(instance, player));
        } catch (ReflectiveOperationException | LinkageError ex) {
            plugin.getLogger().warning("AuthMe nao confirmou autenticacao de " + player.getUniqueId() + "; Admin Mode bloqueado.");
            return false;
        }
    }

    private void persistDisabled() {
        data.set("disabled", disabled.keySet().stream().map(UUID::toString).sorted().toList());
        save();
    }

    private void persistOperatorAccounts() {
        data.set("operator-accounts", operatorAccounts.stream().map(UUID::toString).sorted().toList());
        save();
    }

    private void save() {
        try { data.save(file); } catch (IOException ex) { throw new IllegalStateException("Falha salvando admin-mode.yml; alternancia cancelada.", ex); }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void join(PlayerJoinEvent event) { enforceOnJoin(event.getPlayer()); }

    @EventHandler public void quit(PlayerQuitEvent event) {
        if (luckPerms != null) clearRestrictions(event.getPlayer());
    }

    @EventHandler public void pluginEnable(PluginEnableEvent event) {
        if (luckPerms == null && event.getPlugin().getName().equalsIgnoreCase("LuckPerms")) {
            plugin.getLogger().severe("LuckPerms ativou apos OrbitAdmin; reinicie servidor para inicializar Admin Mode com seguranca.");
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) if (isDisabled(player.getUniqueId())) refreshRestrictions(player);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void serverCommand(ServerCommandEvent event) {
        String[] parts = event.getCommand().trim().split("\\s+");
        if (parts.length < 2) return;
        String label = parts[0].replaceFirst("^/", "").toLowerCase(Locale.ROOT);
        if (label.contains(":")) label = label.substring(label.indexOf(':') + 1);
        if (!label.equals("op") && !label.equals("deop")) return;
        OfflinePlayer target = Bukkit.getOfflinePlayer(parts[1]);
        UUID owner=UUID.fromString("19bcb424-3df2-3fe3-a870-03cd251e3391");
        if ((label.equals("op") && !owner.equals(target.getUniqueId())) || (label.equals("deop") && owner.equals(target.getUniqueId()))) {
            event.setCancelled(true);
            event.getSender().sendMessage("OP reservado à conta proprietária; use os comandos de cargo para a equipe.");
        }
    }
}
