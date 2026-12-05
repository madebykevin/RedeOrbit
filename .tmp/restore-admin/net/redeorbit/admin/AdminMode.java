/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.luckperms.api.LuckPerms
 *  net.luckperms.api.LuckPermsProvider
 *  net.luckperms.api.context.ContextCalculator
 *  net.luckperms.api.model.group.Group
 *  net.luckperms.api.model.user.User
 *  net.luckperms.api.node.Node
 *  net.luckperms.api.node.NodeType
 *  net.luckperms.api.node.types.InheritanceNode
 *  net.luckperms.api.node.types.PermissionNode
 *  net.luckperms.api.node.types.PermissionNode$Builder
 *  net.luckperms.api.util.Tristate
 *  org.bukkit.Bukkit
 *  org.bukkit.GameMode
 *  org.bukkit.OfflinePlayer
 *  org.bukkit.command.CommandSender
 *  org.bukkit.configuration.file.YamlConfiguration
 *  org.bukkit.entity.Player
 *  org.bukkit.event.EventHandler
 *  org.bukkit.event.EventPriority
 *  org.bukkit.event.Listener
 *  org.bukkit.event.player.PlayerJoinEvent
 *  org.bukkit.event.player.PlayerQuitEvent
 *  org.bukkit.event.server.PluginEnableEvent
 *  org.bukkit.event.server.ServerCommandEvent
 *  org.bukkit.permissions.Permission
 *  org.bukkit.plugin.Plugin
 */
package net.redeorbit.admin;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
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
import net.redeorbit.admin.OrbitAdmin;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.event.server.ServerCommandEvent;
import org.bukkit.permissions.Permission;
import org.bukkit.plugin.Plugin;

final class AdminMode
implements Listener {
    private static final String MODE_CONTEXT = "orbit-admin-mode";
    private static final Set<String> STAFF = Set.of("dono", "admin", "mod");
    private static final Set<String> ECLIPSE = Set.of("eclipse", "astral", "quasar", "oblivion", "vip", "pro", "overlord", "shine");
    private static final Set<String> COMMON = Set.of("orbitlobby.use", "orbitcreative.use", "voicechat.speak", "voicechat.listen", "voicechat.groups");
    private final OrbitAdmin plugin;
    private final File file;
    private final Map<UUID, Boolean> disabled = new ConcurrentHashMap<UUID, Boolean>();
    private final Set<UUID> authorizedOps = new HashSet<UUID>();
    private final Map<UUID, Set<Node>> appliedNodes = new HashMap<UUID, Set<Node>>();
    private final ContextCalculator<Player> calculator;
    private YamlConfiguration data;
    private LuckPerms luckPerms;

    AdminMode(OrbitAdmin orbitAdmin) {
        this.plugin = orbitAdmin;
        this.file = new File(orbitAdmin.getDataFolder(), "admin-mode.yml");
        this.data = YamlConfiguration.loadConfiguration((File)this.file);
        for (String string : this.data.getStringList("disabled")) {
            try {
                this.disabled.put(UUID.fromString(string), true);
            }
            catch (IllegalArgumentException illegalArgumentException) {}
        }
        for (String string : this.data.getStringList("authorized-ops")) {
            try {
                this.authorizedOps.add(UUID.fromString(string));
            }
            catch (IllegalArgumentException illegalArgumentException) {}
        }
        if (!this.data.getBoolean("ops-imported", false)) {
            for (String string : Bukkit.getOperators()) {
                if (string.getUniqueId() == null) continue;
                this.authorizedOps.add(string.getUniqueId());
            }
            this.data.set("ops-imported", (Object)true);
            this.save();
        }
        if (Bukkit.getPluginManager().isPluginEnabled("LuckPerms")) {
            try {
                this.luckPerms = LuckPermsProvider.get();
                this.calculator = (player, contextConsumer) -> {
                    if (this.isDisabled(player.getUniqueId())) {
                        contextConsumer.accept(MODE_CONTEXT, "off");
                    }
                    for (String string : this.independentVipGroups((Player)player)) {
                        contextConsumer.accept("orbit-independent-eclipse", string);
                    }
                };
                this.luckPerms.getContextManager().registerCalculator(this.calculator);
            }
            catch (IllegalStateException illegalStateException) {
                throw new IllegalStateException("LuckPerms API indisponivel; Admin Mode nao pode iniciar com seguranca.", illegalStateException);
            }
        } else {
            this.calculator = null;
            orbitAdmin.getLogger().severe("LuckPerms ausente: Admin Mode falha fechado e nao libera privilegios.");
        }
        Bukkit.getPluginManager().registerEvents((Listener)this, (Plugin)orbitAdmin);
        for (String string : Bukkit.getOnlinePlayers()) {
            this.enforceOnJoin((Player)string);
        }
    }

    boolean isDisabled(UUID uUID) {
        return this.disabled.containsKey(uUID);
    }

    boolean isActive(Player player) {
        return !this.isDisabled(player.getUniqueId()) && this.authenticated(player) && this.currentlyAuthorized(player);
    }

    boolean handle(CommandSender commandSender, String string, String[] stringArray) {
        boolean bl;
        if (!(commandSender instanceof Player)) {
            commandSender.sendMessage("Use dentro do jogo.");
            return true;
        }
        Player player = (Player)commandSender;
        if (!this.authenticated(player) || !this.currentlyAuthorized(player)) {
            this.plugin.tell(player, "Voc\u00ea n\u00e3o possui autoriza\u00e7\u00e3o atual para utilizar o Admin Mode.");
            return true;
        }
        if (string.equalsIgnoreCase("god") && stringArray.length == 0) {
            bl = this.isDisabled(player.getUniqueId());
        } else {
            if (string.equalsIgnoreCase("adminmode") && stringArray.length == 0) {
                this.plugin.tell(player, "Admin Mode: " + (this.isDisabled(player.getUniqueId()) ? "desativado" : "ativado") + ". Use /adminmode <true|false>.");
                return true;
            }
            if (stringArray.length == 1 && (stringArray[0].equalsIgnoreCase("true") || stringArray[0].equalsIgnoreCase("false"))) {
                bl = Boolean.parseBoolean(stringArray[0]);
            } else {
                this.plugin.tell(player, "Use /adminmode <true|false> ou /god.");
                return true;
            }
        }
        if (bl == !this.isDisabled(player.getUniqueId())) {
            this.plugin.tell(player, bl ? "Admin Mode ja esta ativado." : "Admin Mode ja esta desativado.");
            return true;
        }
        if (bl) {
            this.activate(player);
        } else {
            this.deactivate(player);
        }
        return true;
    }

    private void activate(Player player) {
        if (!this.authenticated(player) || !this.currentlyAuthorized(player) || this.luckPerms == null) {
            this.plugin.tell(player, "N\u00e3o foi poss\u00edvel confirmar sua autoriza\u00e7\u00e3o. Nenhum privil\u00e9gio foi restaurado.");
            return;
        }
        if (!this.plugin.switchAdminModeInventory(player, true)) {
            return;
        }
        this.disabled.remove(player.getUniqueId());
        try {
            this.persistDisabled();
        }
        catch (RuntimeException runtimeException) {
            this.disabled.put(player.getUniqueId(), true);
            this.plugin.switchAdminModeInventory(player, false);
            this.plugin.tell(player, "N\u00e3o foi poss\u00edvel salvar o Admin Mode; altern\u00e2ncia cancelada.");
            return;
        }
        this.clearRestrictions(player);
        if (this.authorizedOps.contains(player.getUniqueId())) {
            player.setOp(true);
        }
        this.luckPerms.getContextManager().signalContextUpdate((Object)player);
        this.plugin.adminModeStarOn(player);
        this.plugin.audit(player, "adminmode", player.getName(), "true");
        this.plugin.tell(player, "Admin Mode ativado. Invent\u00e1rio administrativo carregado e estrela no slot 9.");
    }

    private void deactivate(Player player) {
        this.plugin.adminModeStarOff(player);
        if (!this.plugin.switchAdminModeInventory(player, false)) {
            this.plugin.adminModeStarOn(player);
            return;
        }
        this.plugin.adminModeStarOff(player);
        this.disabled.put(player.getUniqueId(), true);
        boolean bl = true;
        try {
            this.persistDisabled();
        }
        catch (RuntimeException runtimeException) {
            bl = false;
            this.plugin.getLogger().severe("Falha persistindo Admin Mode off para " + String.valueOf(player.getUniqueId()) + "; jogador continuara restrito nesta sessao.");
        }
        player.setOp(false);
        if (player.isFlying()) {
            player.setFlying(false);
        }
        player.setAllowFlight(false);
        player.setGameMode(GameMode.SURVIVAL);
        this.plugin.adminModeVanishOff(player);
        boolean bl2 = true;
        try {
            this.refreshRestrictions(player);
        }
        catch (RuntimeException runtimeException) {
            bl2 = false;
            this.plugin.getLogger().severe("Admin Mode off persistiu, mas falhou ao atualizar permiss\u00f5es de " + player.getName() + ": " + runtimeException.getMessage());
        }
        this.plugin.audit(player, "adminmode", player.getName(), "false");
        this.plugin.tell(player, !bl ? "Admin Mode desativado nesta sess\u00e3o, mas n\u00e3o foi poss\u00edvel salvar o estado. Avise o Dono antes de sair." : (!bl2 ? "Admin Mode desativado e OP removido, mas a atualiza\u00e7\u00e3o de permiss\u00f5es falhou. Avise o Dono." : "Admin Mode desativado. Agora voc\u00ea est\u00e1 jogando normalmente."));
    }

    private void enforceOnJoin(Player player) {
        if (!this.isDisabled(player.getUniqueId())) {
            return;
        }
        player.setOp(false);
        if (player.isFlying()) {
            player.setFlying(false);
        }
        player.setAllowFlight(false);
        player.setGameMode(GameMode.SURVIVAL);
        this.plugin.adminModeVanishOff(player);
        Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> {
            if (player.isOnline() && this.isDisabled(player.getUniqueId())) {
                this.refreshRestrictions(player);
            }
        });
    }

    private void refreshRestrictions(Player player) {
        Group group;
        Object object22;
        if (this.luckPerms == null) {
            return;
        }
        User user = this.luckPerms.getPlayerAdapter(Player.class).getUser((Object)player);
        this.clearRestrictions(player, user);
        TreeSet<Object> treeSet = new TreeSet<Object>(String.CASE_INSENSITIVE_ORDER);
        for (Object object22 : Bukkit.getPluginManager().getPermissions()) {
            treeSet.add(object22.getName().toLowerCase(Locale.ROOT));
        }
        treeSet.addAll(this.luckPerms.getPlayerAdapter(Player.class).getPermissionData((Object)player).getPermissionMap().keySet());
        for (Object object22 : user.resolveInheritedNodes(NodeType.PERMISSION, user.getQueryOptions())) {
            treeSet.add(object22.getPermission().toLowerCase(Locale.ROOT));
        }
        for (Object object22 : Bukkit.getCommandMap().getKnownCommands().values()) {
            if (object22.getPermission() == null || object22.getPermission().isBlank()) continue;
            treeSet.add(object22.getPermission().toLowerCase(Locale.ROOT));
        }
        treeSet.addAll(List.of("*", "minecraft.command.*", "worldedit.*", "worldguard.*", "worldguard.region.bypass.*", "orbitadmin.*", "orbitlobby.manage"));
        for (Object object22 : Bukkit.getWorlds()) {
            treeSet.add("worldguard.region.bypass." + object22.getName().toLowerCase(Locale.ROOT));
        }
        LinkedHashSet linkedHashSet = new LinkedHashSet();
        this.appliedNodes.put(player.getUniqueId(), linkedHashSet);
        object22 = this.independentVipGroups(user);
        HashMap<String, Group> hashMap = new HashMap<String, Group>();
        Iterator iterator = object22.iterator();
        while (iterator.hasNext()) {
            String string = (String)iterator.next();
            group = this.luckPerms.getGroupManager().getGroup(string);
            if (group == null) continue;
            hashMap.put(string, group);
        }
        for (String string : treeSet) {
            if (string == null || string.isBlank() || string.startsWith("group.") || COMMON.contains(string) || string.startsWith("orbit.nametag.")) continue;
            try {
                group = (PermissionNode)((PermissionNode.Builder)((PermissionNode.Builder)PermissionNode.builder((String)string).value(false)).withContext(MODE_CONTEXT, "off")).build();
            }
            catch (IllegalArgumentException illegalArgumentException) {
                this.plugin.getLogger().warning("Ignorando n\u00f3 que n\u00e3o \u00e9 permiss\u00e3o durante Admin Mode: " + string);
                continue;
            }
            user.transientData().add((Node)group);
            linkedHashSet.add(group);
            for (Map.Entry entry : hashMap.entrySet()) {
                if (this.isPrivilegedPermission(string) || ((Group)entry.getValue()).getCachedData().getPermissionData(((Group)entry.getValue()).getQueryOptions()).checkPermission(string) != Tristate.TRUE) continue;
                PermissionNode permissionNode = (PermissionNode)((PermissionNode.Builder)((PermissionNode.Builder)((PermissionNode.Builder)PermissionNode.builder((String)string).value(true)).withContext(MODE_CONTEXT, "off")).withContext("orbit-independent-eclipse", (String)entry.getKey())).build();
                user.transientData().add((Node)permissionNode);
                linkedHashSet.add(permissionNode);
            }
        }
        this.appliedNodes.put(player.getUniqueId(), linkedHashSet);
        this.luckPerms.getContextManager().signalContextUpdate((Object)player);
        this.luckPerms.getContextManager().invalidateCache((Object)player);
        player.recalculatePermissions();
    }

    private boolean isPrivilegedPermission(String string) {
        if (string.equals("*") || string.startsWith("orbitadmin.") || string.equals("orbitlobby.manage") || string.startsWith("minecraft.command.") || string.startsWith("worldguard.") || string.startsWith("worldedit.") || string.endsWith(".*")) {
            return true;
        }
        Permission permission = Bukkit.getPluginManager().getPermission(string);
        return permission != null && permission.getDefault().name().equalsIgnoreCase("OP");
    }

    private void clearRestrictions(Player player) {
        if (this.luckPerms == null) {
            return;
        }
        this.clearRestrictions(player, this.luckPerms.getPlayerAdapter(Player.class).getUser((Object)player));
        player.recalculatePermissions();
    }

    private void clearRestrictions(Player player, User user) {
        Set<Node> set = this.appliedNodes.remove(player.getUniqueId());
        if (set != null) {
            for (Node node : set) {
                user.transientData().remove(node);
            }
        }
    }

    private boolean currentlyAuthorized(Player player) {
        if (this.luckPerms == null) {
            return false;
        }
        User user = this.luckPerms.getPlayerAdapter(Player.class).getUser((Object)player);
        HashSet hashSet = new HashSet();
        user.getInheritedGroups(user.getQueryOptions()).forEach(group -> hashSet.add(group.getName().toLowerCase(Locale.ROOT)));
        boolean bl = hashSet.stream().anyMatch(STAFF::contains);
        return bl || !hashSet.contains("suporte") && this.authorizedOps.contains(player.getUniqueId());
    }

    private Set<String> independentVipGroups(Player player) {
        if (this.luckPerms == null) {
            return Set.of();
        }
        return this.independentVipGroups(this.luckPerms.getPlayerAdapter(Player.class).getUser((Object)player));
    }

    private Set<String> independentVipGroups(User user) {
        TreeSet<String> treeSet = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        for (InheritanceNode inheritanceNode : user.getNodes(NodeType.INHERITANCE)) {
            String string = inheritanceNode.getGroupName().toLowerCase(Locale.ROOT);
            if (!inheritanceNode.getValue() || !inheritanceNode.getContexts().isEmpty() || !ECLIPSE.contains(string)) continue;
            treeSet.add(string);
        }
        return treeSet;
    }

    private boolean authenticated(Player player) {
        if (Bukkit.getOnlineMode()) {
            return true;
        }
        Plugin plugin = Bukkit.getPluginManager().getPlugin("AuthMe");
        if (plugin == null || !plugin.isEnabled()) {
            return false;
        }
        try {
            Class<?> clazz = Class.forName("fr.xephi.authme.api.v3.AuthMeApi");
            Object object = clazz.getMethod("getInstance", new Class[0]).invoke(null, new Object[0]);
            Method method = clazz.getMethod("isAuthenticated", Player.class);
            return Boolean.TRUE.equals(method.invoke(object, player));
        }
        catch (LinkageError | ReflectiveOperationException throwable) {
            this.plugin.getLogger().warning("AuthMe nao confirmou autenticacao de " + String.valueOf(player.getUniqueId()) + "; Admin Mode bloqueado.");
            return false;
        }
    }

    private void persistDisabled() {
        this.data.set("disabled", this.disabled.keySet().stream().map(UUID::toString).sorted().toList());
        this.data.set("authorized-ops", this.authorizedOps.stream().map(UUID::toString).sorted().toList());
        this.save();
    }

    private void save() {
        try {
            this.data.save(this.file);
        }
        catch (IOException iOException) {
            throw new IllegalStateException("Falha salvando admin-mode.yml; alternancia cancelada.", iOException);
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void join(PlayerJoinEvent playerJoinEvent) {
        this.enforceOnJoin(playerJoinEvent.getPlayer());
    }

    @EventHandler
    public void quit(PlayerQuitEvent playerQuitEvent) {
        if (this.luckPerms != null) {
            this.clearRestrictions(playerQuitEvent.getPlayer());
        }
    }

    @EventHandler
    public void pluginEnable(PluginEnableEvent pluginEnableEvent) {
        if (this.luckPerms == null && pluginEnableEvent.getPlugin().getName().equalsIgnoreCase("LuckPerms")) {
            this.plugin.getLogger().severe("LuckPerms ativou apos OrbitAdmin; reinicie servidor para inicializar Admin Mode com seguranca.");
            return;
        }
        Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (!this.isDisabled(player.getUniqueId())) continue;
                this.refreshRestrictions(player);
            }
        });
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void serverCommand(ServerCommandEvent serverCommandEvent) {
        String[] stringArray = serverCommandEvent.getCommand().trim().split("\\s+");
        if (stringArray.length < 2) {
            return;
        }
        String string = stringArray[0].replaceFirst("^/", "").toLowerCase(Locale.ROOT);
        if (string.contains(":")) {
            string = string.substring(string.indexOf(58) + 1);
        }
        OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer((String)stringArray[1]);
        if (string.equals("deop")) {
            if (this.authorizedOps.remove(offlinePlayer.getUniqueId())) {
                this.persistDisabled();
            }
        } else if (string.equals("op")) {
            if (this.isDisabled(offlinePlayer.getUniqueId())) {
                serverCommandEvent.setCancelled(true);
                serverCommandEvent.getSender().sendMessage("Este jogador est\u00e1 com Admin Mode desativado. Ative o modo antes de conceder OP.");
                return;
            }
            Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> {
                if (offlinePlayer.isOp() && this.authorizedOps.add(offlinePlayer.getUniqueId())) {
                    this.persistDisabled();
                }
            });
        }
    }
}

