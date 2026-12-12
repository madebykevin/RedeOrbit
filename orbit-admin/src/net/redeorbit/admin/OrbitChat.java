/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  io.papermc.paper.chat.ChatRenderer
 *  io.papermc.paper.event.player.AsyncChatEvent
 *  net.kyori.adventure.text.Component
 *  net.kyori.adventure.text.TextComponent
 *  net.kyori.adventure.text.event.ClickEvent
 *  net.kyori.adventure.text.event.HoverEvent
 *  net.kyori.adventure.text.event.HoverEventSource
 *  net.kyori.adventure.text.format.NamedTextColor
 *  net.kyori.adventure.text.format.TextColor
 *  net.kyori.adventure.text.format.TextDecoration
 *  net.kyori.adventure.text.minimessage.MiniMessage
 *  net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
 *  net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
 *  net.luckperms.api.LuckPermsProvider
 *  org.bukkit.Bukkit
 *  org.bukkit.World
 *  org.bukkit.command.Command
 *  org.bukkit.command.CommandExecutor
 *  org.bukkit.command.CommandSender
 *  org.bukkit.command.TabCompleter
 *  org.bukkit.configuration.ConfigurationSection
 *  org.bukkit.configuration.file.YamlConfiguration
 *  org.bukkit.entity.Player
 *  org.bukkit.event.EventHandler
 *  org.bukkit.event.EventPriority
 *  org.bukkit.event.Listener
 *  org.bukkit.event.player.PlayerChangedWorldEvent
 *  org.bukkit.event.player.PlayerJoinEvent
 *  org.bukkit.event.player.PlayerQuitEvent
 *  org.bukkit.generator.WorldInfo
 *  org.bukkit.plugin.Plugin
 */
package net.redeorbit.admin;

import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import java.io.File;
import java.lang.invoke.CallSite;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.event.HoverEventSource;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.luckperms.api.LuckPermsProvider;
import net.redeorbit.admin.ModerationService;
import net.redeorbit.admin.OrbitAdmin;
import net.redeorbit.admin.OrbitLobby;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.generator.WorldInfo;
import org.bukkit.plugin.Plugin;

final class OrbitChat
implements Listener,
CommandExecutor,
TabCompleter {
    private final OrbitAdmin plugin;
    private final OrbitLobby lobby;
    private final ModerationService moderation;
    private final File file;
    private final Map<UUID, Presence> presence = new ConcurrentHashMap<UUID, Presence>();
    private final Map<UUID, UUID> replies = new ConcurrentHashMap<UUID, UUID>();
    private final Map<UUID, Integer> selectedAnnouncement = new ConcurrentHashMap<UUID, Integer>();
    private final Map<UUID, String> selectedTemplate = new ConcurrentHashMap<UUID, String>();
    private final Map<UUID, String> selectedTemplateField = new ConcurrentHashMap<UUID, String>();
    private YamlConfiguration config;
    private long nextAutomaticAt;
    private String apiMenuId = "orbit_chat_announcements";

    OrbitChat(OrbitAdmin orbitAdmin, OrbitLobby orbitLobby, ModerationService moderationService) {
        this.plugin = orbitAdmin;
        this.lobby = orbitLobby;
        this.moderation = moderationService;
        this.file = new File(orbitAdmin.getDataFolder(), "chat.yml");
        this.load();
        this.refreshPresence();
        Bukkit.getPluginManager().registerEvents((Listener)this, (Plugin)orbitAdmin);
        Bukkit.getScheduler().runTaskTimer((Plugin)orbitAdmin, this::refreshPresence, 1L, 10L);
        this.scheduleAutomatic();
    }

    private void load() {
        if (!this.file.exists() && this.plugin.getResource("chat.yml") != null) {
            this.plugin.saveResource("chat.yml", false);
        }
        if (!this.file.exists()) {
            this.file.getParentFile().mkdirs();
            this.config = new YamlConfiguration();
            this.config.set("enabled", (Object)true);
            this.config.set("smp.local.enabled", (Object)true);
            this.config.set("smp.local.radius", (Object)100.0);
            this.config.set("smp.local.same-world-only", (Object)true);
            this.config.set("smp.global.enabled", (Object)true);
            this.config.set("private.enabled", (Object)true);
            this.config.set("private.cross-mode", (Object)false);
            this.config.set("announcements.enabled", (Object)true);
            this.config.set("announcements.interval-minutes", (Object)10);
            this.config.set("announcements.quiet-hours.enabled", (Object)false);
            this.config.set("announcements.quiet-hours.start", (Object)"23:00");
            this.config.set("announcements.quiet-hours.end", (Object)"08:00");
            this.config.set("announcements.last-sent", (Object)0L);
            this.config.set("announcements.last-index", (Object)-1);
            this.config.set("announcements.messages", List.of("Explore os modos da Rede Orbit com /modos.", "Precisa de ajuda? Converse com a equipe de suporte.", "Aproveite sua jornada na Rede Orbit!"));
            this.save();
        } else {
            this.config = YamlConfiguration.loadConfiguration((File)this.file);
        }
        this.installAnnouncementDefaults();
        if (!this.config.contains("announcements.last-sent") || this.config.getLong("announcements.last-sent", 0L) <= 0L) {
            this.config.set("announcements.last-sent", (Object)System.currentTimeMillis());
            this.save();
        }
        long l = Math.max(1L, this.config.getLong("announcements.interval-minutes", 10L)) * 60000L;
        this.nextAutomaticAt = Math.max(System.currentTimeMillis() + l, this.config.getLong("announcements.last-sent", 0L) + l);
    }

    private void installAnnouncementDefaults() {
        this.config.addDefault("announcements.enabled", (Object)true);
        this.config.addDefault("announcements.interval-minutes", (Object)10);
        this.config.addDefault("announcements.rotation", (Object)"sequential");
        this.config.addDefault("announcements.quiet-hours.enabled", (Object)false);
        this.config.addDefault("announcements.quiet-hours.start", (Object)"23:00");
        this.config.addDefault("announcements.quiet-hours.end", (Object)"08:00");
        this.config.addDefault("announcements.layout.reference-width", (Object)320);
        this.config.addDefault("announcements.layout.max-line-width", (Object)280);
        this.config.addDefault("announcements.layout.horizontal-offset", (Object)0);
        this.config.addDefault("announcements.layout.blank-lines", (Object)1);
        this.config.addDefault("announcements.urls.store", (Object)"");
        this.config.addDefault("announcements.urls.discord", (Object)"");
        this.seedTemplate("orbit_support", true, "<gradient:#A855F7:#F7D16A><bold>APOIE NOSSA COMUNIDADE</bold></gradient>", List.of("<white>Ajude a manter a Orbit online</white>", "<white>e em constante evolucao!</white>", "<green><bold>CONHECA NOSSA LOJA OFICIAL</bold></green>", "{link:store|Acessar loja oficial}"));
        this.seedTemplate("orbit_discord", false, "<gradient:#A855F7:#C084FC><bold>FA\u00c7A PARTE DA COMUNIDADE</bold></gradient>", List.of("<white>Converse com outros jogadores e acompanhe novidades.", "<aqua><bold>\u2726 ENTRE NO NOSSO DISCORD \u2726</bold></aqua>", "Discord: {link:discord|abrir convite}"));
        this.seedTemplate("orbit_events", true, "<gradient:#A855F7:#F7D16A><bold>\u2727 EVENTOS ESPECIAIS \u2727</bold></gradient>", List.of("<white>Fique de olho nos proximos eventos</white>", "<white>e desafios da Orbit!</white>", "<gold><bold>\u2726 N\u00c3O PERCA AS NOVIDADES \u2726</bold></gold>"));
        this.seedTemplate("orbit_modes", true, "<gradient:#A855F7:#67E8F9><bold>\u2727 DESCUBRA NOVAS AVENTURAS \u2727</bold></gradient>", List.of("<white>Explore os diferentes modos de jogo</white>", "<white>e encontre sua proxima aventura!</white>", "<aqua><bold>\u2726 VISITE NOSSO MENU DE MODOS \u2726</bold></aqua>"));
        this.seedTemplate("orbit_updates", true, "<gradient:#A855F7:#F7D16A><bold>\u2727 A ORBIT EST\u00c1 EVOLUINDO \u2727</bold></gradient>", List.of("<white>Estamos trabalhando em melhorias, conteudos</white>", "<white>e novas experiencias para a comunidade!</white>", "<gold><bold>\u2726 ACOMPANHE AS ATUALIZA\u00c7\u00d5ES \u2726</bold></gold>"));
        this.config.options().copyDefaults(true);
        this.save();
    }

    private void seedTemplate(String string, boolean bl, String string2, List<String> list) {
        String string3 = "announcements.templates." + string;
        this.config.addDefault(string3 + ".enabled", (Object)bl);
        this.config.addDefault(string3 + ".scope", (Object)"global");
        this.config.addDefault(string3 + ".title", (Object)string2);
        this.config.addDefault(string3 + ".header", (Object)"<gradient:#7C3AED:#C084FC><bold>ORBIT</bold></gradient>");
        this.config.addDefault(string3 + ".priority", (Object)100);
        this.config.addDefault(string3 + ".spacing.before", (Object)1);
        this.config.addDefault(string3 + ".spacing.after", (Object)1);
        this.config.addDefault(string3 + ".lines", list);
    }

    private void save() {
        try {
            this.config.save(this.file);
        }
        catch (Exception exception) {
            this.plugin.getLogger().severe("Falha salvando chat.yml: " + exception.getMessage());
        }
    }

    private void refreshPresence() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            this.presence.put(player.getUniqueId(), this.snapshot(player));
        }
    }

    private Presence snapshot(Player player) {
        World world = player.getWorld();
        String string = this.lobby.gameMode(world);
        String string2 = this.lobby.chatGroup(world);
        String string3 = string == null ? (string2.equals("lobby") ? "lobby" : "world:" + string2) : string.toLowerCase(Locale.ROOT);
        return new Presence(string2, string3, world.getUID(), player.getX(), player.getY(), player.getZ());
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void join(PlayerJoinEvent playerJoinEvent) {
        this.presence.put(playerJoinEvent.getPlayer().getUniqueId(), this.snapshot(playerJoinEvent.getPlayer()));
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void worldChange(PlayerChangedWorldEvent playerChangedWorldEvent) {
        this.presence.put(playerChangedWorldEvent.getPlayer().getUniqueId(), this.snapshot(playerChangedWorldEvent.getPlayer()));
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void quit(PlayerQuitEvent playerQuitEvent) {
        this.presence.remove(playerQuitEvent.getPlayer().getUniqueId());
        this.replies.remove(playerQuitEvent.getPlayer().getUniqueId());
        this.replies.values().removeIf(uUID -> uUID.equals(playerQuitEvent.getPlayer().getUniqueId()));
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void routeChat(AsyncChatEvent asyncChatEvent) {
        if (!this.config.getBoolean("enabled", true)) {
            return;
        }
        UUID uUID = asyncChatEvent.getPlayer().getUniqueId();
        Presence presence = this.presence.get(uUID);
        asyncChatEvent.viewers().add(asyncChatEvent.getPlayer());
        if (presence == null) {
            asyncChatEvent.viewers().removeIf(audience -> {
                Player player;
                return audience instanceof Player && !(player = (Player)audience).getUniqueId().equals(uUID);
            });
            return;
        }
        boolean bl = presence.mode().equals("smp");
        double d = Math.max(1.0, this.config.getDouble("smp.local.radius", 100.0));
        asyncChatEvent.viewers().removeIf(audience -> {
            double d2;
            double d3;
            if (!(audience instanceof Player)) {
                return false;
            }
            Player player = (Player)audience;
            Presence presence2 = this.presence.get(player.getUniqueId());
            if (presence2 == null || !(!bl ? presence.group().equals(presence2.group()) : presence2.mode().equals("smp"))) {
                return true;
            }
            if (!bl || !this.config.getBoolean("smp.local.enabled", true)) {
                return false;
            }
            if (this.config.getBoolean("smp.local.same-world-only", true) && !presence.world().equals(presence2.world())) {
                return true;
            }
            double d4 = presence.x() - presence2.x();
            return d4 * d4 + (d3 = presence.y() - presence2.y()) * d3 + (d2 = presence.z() - presence2.z()) * d2 > d * d;
        });
        if (bl && this.config.getBoolean("smp.local.enabled", true)) {
            asyncChatEvent.renderer(ChatRenderer.viewerUnaware((player, component, component2) -> this.formatted(player, component2, "[PERTO] ")));
        } else {
            asyncChatEvent.renderer(ChatRenderer.viewerUnaware((player, component, component2) -> this.formatted(player, component2, "")));
        }
    }

    private Component formatted(Player player, Component component, String string) {
        String string2;
        Object object;
        String string3 = "default";
        String string4 = "";
        try {
            object = LuckPermsProvider.get().getUserManager().getUser(player.getUniqueId());
            if (object != null) {
                if (object.getPrimaryGroup() != null) {
                    string3 = object.getPrimaryGroup().toLowerCase(Locale.ROOT);
                }
                if ((string2 = object.getCachedData().getMetaData().getPrefix()) != null) {
                    string4 = string2;
                }
            }
        }
        catch (IllegalStateException illegalStateException) {
            // empty catch block
        }
        object = this.lobby.gameMode(player.getWorld());
        if (object != null && (string2 = this.config.getString("chat.prefixes." + ((String)object).toLowerCase(Locale.ROOT), "")) != null && !string2.isBlank()) {
            string4 = string2;
        }
        string2 = string4.isBlank() ? Component.empty() : (string4.indexOf(167) >= 0 ? LegacyComponentSerializer.legacySection().deserialize(string4) : LegacyComponentSerializer.legacyAmpersand().deserialize(string4));
        String string5 = MiniMessage.miniMessage().escapeTags(player.getName());
        String string6 = OrbitChat.gradient(string3);
        TextComponent textComponent = string6 == null ? Component.text((String)string5, (TextColor)TextColor.fromHexString((String)"#D0D0D0")) : MiniMessage.miniMessage().deserialize((Object)("<gradient:" + string6 + ">" + string5 + "</gradient>"));
        TextComponent textComponent2 = string.isEmpty() ? Component.empty() : Component.text((String)string, (TextColor)TextColor.fromHexString((String)"#B273FF")).decorate(TextDecoration.BOLD);
        return textComponent2.append((Component)string2).append((Component)textComponent).append((Component)Component.text((String)" \u00bb ", (TextColor)NamedTextColor.DARK_GRAY)).append(component.color((TextColor)NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false));
    }

    private static String gradient(String string) {
        return switch (string) {
            case "dono" -> "#A855F7:#D45CFF:#F0ABFC";
            case "gerente" -> "#00B86B:#00E995:#79FFC3";
            case "admin" -> "#FF4500:#FF7A00:#FFB347";
            case "mod" -> "#195BFF:#3485FF:#73C5FF";
            case "suporte" -> "#FF168A:#FF4DB8:#FF99D7";
            case "parceiro" -> "#FFAAAA:#FF7799:#CC2222";
            case "eclipse", "vip" -> "#B83B55:#DB536B:#F28A9B";
            case "astral", "pro" -> "#7043B8:#9562D8:#BF91F0";
            case "quasar", "overlord" -> "#167F9F:#39B4D0:#81D8E8";
            case "oblivion", "shine" -> "#AD7929:#D9A542:#F5D17B";
            default -> null;
        };
    }

    public boolean onCommand(CommandSender commandSender, Command command, String string, String[] stringArray) {
        String string2 = command.getName().toLowerCase(Locale.ROOT);
        if (Set.of("g", "global", "geral").contains(string2)) {
            return this.global(commandSender, stringArray);
        }
        if (Set.of("tell", "msg", "w", "mensagem", "sussurrar").contains(string2)) {
            return this.privateMessage(commandSender, stringArray);
        }
        if (Set.of("r", "reply", "responder").contains(string2)) {
            return this.reply(commandSender, stringArray);
        }
        if (Set.of("anunciar", "announce", "broadcast").contains(string2)) {
            return this.announce(commandSender, stringArray);
        }
        if (string2.equals("anuncios")) {
            return this.announcementsCommand(commandSender, stringArray);
        }
        if (string2.equals("orbit") && stringArray.length > 0 && stringArray[0].equalsIgnoreCase("anuncios")) {
            return this.announcementsCommand(commandSender, Arrays.copyOfRange(stringArray, 1, stringArray.length));
        }
        if (string2.equals("orbitchat")) {
            return this.openAdminMenu(commandSender);
        }
        return false;
    }

    private boolean global(CommandSender commandSender, String[] stringArray) {
        if (!(commandSender instanceof Player)) {
            commandSender.sendMessage("Use este comando dentro do jogo.");
            return true;
        }
        Player player = (Player)commandSender;
        Presence presence = this.presence.get(player.getUniqueId());
        if (presence == null || !presence.mode().equals("smp")) {
            player.sendMessage((Component)Component.text((String)"O chat global s\u00f3 funciona no SMP.", (TextColor)NamedTextColor.RED));
            return true;
        }
        if (!this.config.getBoolean("smp.global.enabled", true)) {
            player.sendMessage((Component)Component.text((String)"O chat global do SMP est\u00e1 desativado.", (TextColor)NamedTextColor.RED));
            return true;
        }
        if (stringArray.length == 0) {
            player.sendMessage((Component)Component.text((String)"Use: /g <mensagem>", (TextColor)NamedTextColor.YELLOW));
            return true;
        }
        if (this.muted(player)) {
            return true;
        }
        TextComponent textComponent = Component.text((String)String.join((CharSequence)" ", stringArray), (TextColor)NamedTextColor.WHITE);
        for (Player player2 : Bukkit.getOnlinePlayers()) {
            Presence presence2 = this.presence.get(player2.getUniqueId());
            if (presence2 == null || !presence2.mode().equals("smp")) continue;
            player2.sendMessage(this.formatted(player, (Component)textComponent, "[GLOBAL] "));
        }
        return true;
    }

    private boolean privateMessage(CommandSender commandSender, String[] stringArray) {
        if (!(commandSender instanceof Player)) {
            commandSender.sendMessage("Use este comando dentro do jogo.");
            return true;
        }
        Player player = (Player)commandSender;
        if (!this.config.getBoolean("private.enabled", true)) {
            player.sendMessage((Component)Component.text((String)"Mensagens privadas est\u00e3o desativadas.", (TextColor)NamedTextColor.RED));
            return true;
        }
        if (stringArray.length < 2) {
            player.sendMessage((Component)Component.text((String)"Use: /mensagem <jogador> <mensagem>", (TextColor)NamedTextColor.YELLOW));
            return true;
        }
        if (this.muted(player)) {
            return true;
        }
        Player player2 = Bukkit.getPlayerExact((String)stringArray[0]);
        if (player2 == null) {
            player.sendMessage((Component)Component.text((String)"Jogador n\u00e3o encontrado ou desconectado.", (TextColor)NamedTextColor.RED));
            return true;
        }
        if (player2.equals((Object)player)) {
            player.sendMessage((Component)Component.text((String)"Voc\u00ea n\u00e3o pode enviar mensagem para si mesmo.", (TextColor)NamedTextColor.RED));
            return true;
        }
        if (!this.sameMode(player, player2)) {
            player.sendMessage((Component)Component.text((String)"Esse jogador est\u00e1 em outro modo e n\u00e3o pode receber mensagens privadas daqui.", (TextColor)NamedTextColor.RED));
            return true;
        }
        String string = String.join((CharSequence)" ", Arrays.copyOfRange(stringArray, 1, stringArray.length));
        player.sendMessage(Component.text((String)("[PARA " + player2.getName() + "] "), (TextColor)TextColor.fromHexString((String)"#B273FF")).append((Component)Component.text((String)string, (TextColor)NamedTextColor.WHITE)));
        player2.sendMessage(Component.text((String)("[DE " + player.getName() + "] "), (TextColor)TextColor.fromHexString((String)"#B273FF")).append((Component)Component.text((String)string, (TextColor)NamedTextColor.WHITE)));
        this.replies.put(player.getUniqueId(), player2.getUniqueId());
        this.replies.put(player2.getUniqueId(), player.getUniqueId());
        return true;
    }

    private boolean reply(CommandSender commandSender, String[] stringArray) {
        Player player;
        if (!(commandSender instanceof Player)) {
            commandSender.sendMessage("Use este comando dentro do jogo.");
            return true;
        }
        Player player2 = (Player)commandSender;
        if (stringArray.length == 0) {
            player2.sendMessage((Component)Component.text((String)"Use: /responder <mensagem>", (TextColor)NamedTextColor.YELLOW));
            return true;
        }
        if (this.muted(player2)) {
            return true;
        }
        UUID uUID = this.replies.get(player2.getUniqueId());
        Player player3 = player = uUID == null ? null : Bukkit.getPlayer((UUID)uUID);
        if (player == null) {
            player2.sendMessage((Component)Component.text((String)"Voc\u00ea n\u00e3o tem uma conversa ativa para responder.", (TextColor)NamedTextColor.RED));
            return true;
        }
        if (!this.sameMode(player2, player)) {
            this.replies.remove(player2.getUniqueId());
            player2.sendMessage((Component)Component.text((String)"O jogador est\u00e1 em outro modo; a conversa foi encerrada.", (TextColor)NamedTextColor.RED));
            return true;
        }
        String string = String.join((CharSequence)" ", stringArray);
        player2.sendMessage(Component.text((String)("[PARA " + player.getName() + "] "), (TextColor)TextColor.fromHexString((String)"#B273FF")).append((Component)Component.text((String)string, (TextColor)NamedTextColor.WHITE)));
        player.sendMessage(Component.text((String)("[DE " + player2.getName() + "] "), (TextColor)TextColor.fromHexString((String)"#B273FF")).append((Component)Component.text((String)string, (TextColor)NamedTextColor.WHITE)));
        return true;
    }

    private boolean sameMode(Player player, Player player2) {
        Presence presence = this.presence.get(player.getUniqueId());
        Presence presence2 = this.presence.get(player2.getUniqueId());
        return presence != null && presence2 != null && (presence.mode().equals(presence2.mode()) || this.config.getBoolean("private.cross-mode", false));
    }

    private boolean muted(Player player) {
        if (this.moderation != null && this.moderation.isMuted(player.getUniqueId())) {
            player.sendMessage((Component)Component.text((String)"Voc\u00ea est\u00e1 silenciado e n\u00e3o pode enviar mensagens.", (TextColor)NamedTextColor.RED));
            return true;
        }
        return false;
    }

    private boolean announce(CommandSender commandSender, String[] stringArray) {
        String string;
        String string3;
        boolean bl = stringArray.length >= 3 && stringArray[0].equalsIgnoreCase("modo");
        String string4 = null;
        int n = 0;
        if (bl) {
            string4 = stringArray[1].toLowerCase(Locale.ROOT);
            n = 2;
        }
        if (stringArray.length <= n) {
            commandSender.sendMessage("Uso: /anunciar <mensagem> | /anunciar modo <modo> <mensagem>");
            return true;
        }
        if (commandSender instanceof Player) {
            string3 = (Player)commandSender;
            String string5 = string = bl ? "orbitchat.announce.mode" : "orbitchat.announce.network";
            if (!string3.hasPermission(string)) {
                string3.sendMessage((Component)Component.text((String)"Permiss\u00e3o e Admin Mode ativo s\u00e3o necess\u00e1rios.", (TextColor)NamedTextColor.RED));
                return true;
            }
        }
        string3 = string4;
        if (bl && !string3.equals("lobby") && this.lobby.modeIds().stream().noneMatch(string2 -> string2.equalsIgnoreCase(string3))) {
            commandSender.sendMessage("Modo inv\u00e1lido. Consulte /mundo listar.");
            return true;
        }
        string = String.join((CharSequence)" ", Arrays.copyOfRange(stringArray, n, stringArray.length));
        this.sendAnnouncement(bl ? "MODE" : "NETWORK", string3, string);
        if (commandSender instanceof Player) {
            Player player = (Player)commandSender;
            this.plugin.audit(player, "orbit-announcement", bl ? string3 : "NETWORK", string);
        }
        return true;
    }

    private void sendAnnouncement(String string, String string2, String string3) {
        ArrayList<CallSite> arrayList = new ArrayList<CallSite>(this.config.getStringList("announcements.history"));
        arrayList.add(0, (CallSite)((Object)(LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM HH:mm")) + " | " + (string2 == null ? string : string2) + " | " + string3)));
        if (arrayList.size() > 20) {
            arrayList = new ArrayList(arrayList.subList(0, 20));
        }
        this.config.set("announcements.history", arrayList);
        this.config.set("announcements.sent-count", (Object)(this.config.getInt("announcements.sent-count", 0) + 1));
        this.save();
        Component component = ((TextComponent)Component.text((String)"[ORBIT] ", (TextColor)TextColor.fromHexString((String)"#B273FF")).decorate(TextDecoration.BOLD)).append((Component)Component.text((String)string3, (TextColor)NamedTextColor.WHITE));
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!string.equals("NETWORK") && !this.modeFor(player).equalsIgnoreCase(string2)) continue;
            player.sendMessage(component);
        }
        Bukkit.getConsoleSender().sendMessage("[ORBIT] " + string3);
    }

    private Set<String> templateIds() {
        ConfigurationSection configurationSection = this.config.getConfigurationSection("announcements.templates");
        if (configurationSection == null) {
            return Set.of();
        }
        TreeSet<String> treeSet = new TreeSet<String>(Comparator.comparingInt(string -> this.config.getInt("announcements.templates." + string + ".priority", 100)).thenComparing(String.CASE_INSENSITIVE_ORDER));
        treeSet.addAll(configurationSection.getKeys(false));
        return treeSet;
    }

    private boolean hasValidUrl(String string) {
        return this.safeUrl(this.config.getString("announcements.urls." + string, "")) != null;
    }

    private URI safeUrl(String string) {
        if (string == null || string.isBlank()) {
            return null;
        }
        try {
            URI uRI = new URI(string.trim());
            String string2 = uRI.getScheme();
            if (string2 == null || !string2.equalsIgnoreCase("https") && !string2.equalsIgnoreCase("http") || uRI.getHost() == null || uRI.getUserInfo() != null) {
                return null;
            }
            return uRI;
        }
        catch (URISyntaxException uRISyntaxException) {
            return null;
        }
    }

    private boolean templateReady(String string2) {
        String string3 = "announcements.templates." + string2;
        if (!this.config.getBoolean(string3 + ".enabled", false)) {
            return false;
        }
        return !this.config.getString(string3 + ".title", "").isBlank() || this.config.getStringList(string3 + ".lines").stream().anyMatch(string -> !string.isBlank());
    }

    private Component templateLine(String string) {
        MiniMessage miniMessage = MiniMessage.miniMessage();
        TextComponent textComponent = Component.empty();
        Matcher matcher = Pattern.compile("\\{link:(store|discord)\\|([^}]+)}").matcher(string);
        int n = 0;
        while (matcher.find()) {
            URI uRI;
            if (matcher.start() > n) {
                textComponent = textComponent.append(miniMessage.deserialize((Object)string.substring(n, matcher.start())));
            }
            if ((uRI = this.safeUrl(this.config.getString("announcements.urls." + matcher.group(1), ""))) != null) {
                Component component = miniMessage.deserialize((Object)matcher.group(2)).color(TextColor.fromHexString((String)"#67E8F9")).clickEvent(ClickEvent.openUrl((String)uRI.toString())).hoverEvent((HoverEventSource)HoverEvent.showText((Component)Component.text((String)"Abrir link configurado", (TextColor)TextColor.fromHexString((String)"#C084FC"))));
                textComponent = textComponent.append(component);
            }
            n = matcher.end();
        }
        if (n < string.length()) {
            textComponent = textComponent.append(miniMessage.deserialize((Object)string.substring(n)));
        }
        return textComponent;
    }

    /** Largura (em pixels da GUI) de um caractere na fonte padrão do Minecraft, sem negrito. */
    private int glyphWidth(char c) {
        switch (c) {
            case ' ': return 4;
            case '!': case '\'': case ',': case '.': case ':': case ';': case 'i': case '|': return 2;
            case 'l': case '`': case 'í': case 'ì': return 3;
            case 'I': case '[': case ']': case 't': case 'î': case 'ï': return 4;
            case 'f': case 'k': case '<': case '>': case '(': case ')': case '{': case '}': case '"': case '*': return 5;
            case '@': case '~': return 7;
            default: break;
        }
        if (c >= 0x2190) {
            return 9; // símbolos (✦ ✧ ◉ ★ ...) vêm da fonte unicode: caractere largo
        }
        return 6;
    }

    private int walkWidth(Component component, boolean inheritedBold) {
        TextDecoration.State state = component.style().decoration(TextDecoration.BOLD);
        boolean bold = state == TextDecoration.State.NOT_SET ? inheritedBold : state == TextDecoration.State.TRUE;
        int total = 0;
        if (component instanceof TextComponent text) {
            String content = text.content();
            for (int i = 0; i < content.length(); ++i) {
                total += this.glyphWidth(content.charAt(i)) + (bold ? 1 : 0);
            }
        }
        for (Component child : component.children()) {
            total += this.walkWidth(child, bold);
        }
        return total;
    }

    private int visualWidth(Component component, String string) {
        String lower = string.toLowerCase(Locale.ROOT);
        boolean forced = lower.contains("<bold>") || lower.contains("<b>");
        return this.walkWidth(component, forced);
    }

    /** Preenche à esquerda com espaços normais (4px) e em negrito (5px) para acertar o pixel exato. */
    private Component centered(Component component, String string) {
        int reference = Math.max(80, this.config.getInt("announcements.layout.reference-width", 320));
        int offset = this.config.getInt("announcements.layout.horizontal-offset", 0);
        int pad = Math.max(0, (reference - this.visualWidth(component, string)) / 2 + offset);
        int bold = pad % 4;
        int normal = (pad - 5 * bold) / 4;
        if (normal < 0) {
            normal = pad / 4;
            bold = 0;
        }
        Component padding = Component.text(" ".repeat(Math.min(80, normal)));
        if (bold > 0) {
            padding = padding.append(Component.text(" ".repeat(Math.min(8, bold)), Style.style(TextDecoration.BOLD)));
        }
        return padding.append(component);
    }

    private List<String> wrapLine(String string) {
        int n = Math.max(80, this.config.getInt("announcements.layout.max-line-width", 280));
        if (this.visualWidth(this.templateLine(string), string) <= n) {
            return List.of(string);
        }
        ArrayList<String> arrayList = new ArrayList<String>();
        StringBuilder stringBuilder = new StringBuilder();
        int n2 = 0;
        boolean bl = false;
        for (String string2 : string.split("(?<=\\s)|(?=\\s)")) {
            int n3;
            for (char c : string2.toCharArray()) {
                if (c == '<') {
                    bl = true;
                }
                if (c != '>') continue;
                bl = false;
            }
            int n4 = n3 = bl ? 0 : this.visualWidth(this.templateLine(string2), string2);
            if (!(stringBuilder.isEmpty() || bl || n2 + n3 <= n || string2.isBlank())) {
                arrayList.add(stringBuilder.toString().stripTrailing());
                stringBuilder.setLength(0);
                n2 = 0;
                if (string2.isBlank()) continue;
            }
            stringBuilder.append(string2);
            n2 += n3;
        }
        if (!stringBuilder.isEmpty()) {
            arrayList.add(stringBuilder.toString().stripTrailing());
        }
        return arrayList.isEmpty() ? List.of(string) : arrayList;
    }

    private List<Component> renderTemplate(String string) {
        String string2 = "announcements.templates." + string;
        ArrayList<Component> arrayList = new ArrayList<Component>();
        int n = Math.max(0, Math.min(2, this.config.getInt("announcements.layout.blank-lines", 1)));
        int n2 = Math.max(0, Math.min(2, this.config.getInt(string2 + ".spacing.before", n)));
        int n3 = Math.max(0, Math.min(2, this.config.getInt(string2 + ".spacing.after", n)));
        for (int i = 0; i < n2; ++i) {
            arrayList.add((Component)Component.empty());
        }
        String string3 = this.config.getString(string2 + ".header", "<gradient:#7C3AED:#C084FC><bold>\u2726  O R B I T  \u2726</bold></gradient>");
        arrayList.add(this.centered(this.templateLine(string3), string3));
        arrayList.add((Component)Component.empty());
        String string4 = this.config.getString(string2 + ".title", "");
        if (!string4.isBlank()) {
            arrayList.add(this.centered(this.templateLine(string4), string4));
        }
        for (String string5 : this.config.getStringList(string2 + ".lines")) {
            if (string5.contains("{link:store|") && !this.hasValidUrl("store") || string5.contains("{link:discord|") && !this.hasValidUrl("discord")) continue;
            for (String string6 : this.wrapLine(string5)) {
                arrayList.add(this.centered(this.templateLine(string6), string6));
            }
        }
        for (int i = 0; i < n3; ++i) {
            arrayList.add((Component)Component.empty());
        }
        return arrayList;
    }

    private void sendTemplate(String string) {
        String string2 = this.config.getString("announcements.templates." + string + ".scope", "global");
        String string3 = this.config.getString("announcements.templates." + string + ".mode", "");
        String string4 = this.config.getString("announcements.templates." + string + ".server", "");
        List<Component> list = this.renderTemplate(string);
        if (list.isEmpty()) {
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            boolean bl;
            if (!(bl = (switch (string2.toLowerCase(Locale.ROOT)) {
                case "mode" -> this.modeFor(player).equalsIgnoreCase(string3);
                case "server" -> {
                    if (string4.isBlank() || Bukkit.getServer().getName().equalsIgnoreCase(string4)) {
                        yield true;
                    }
                    yield false;
                }
                default -> true;
            }))) continue;
            list.forEach(arg_0 -> ((Player)player).sendMessage(arg_0));
        }
        Bukkit.getConsoleSender().sendMessage("[ORBIT] Anuncio oficial enviado: " + string);
        ArrayList<CallSite> arrayList = new ArrayList(this.config.getStringList("announcements.history"));
        arrayList.add(0, (CallSite)((Object)(LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM HH:mm")) + " | " + string2 + " | " + string)));
        if (arrayList.size() > 20) {
            arrayList = new ArrayList<CallSite>(arrayList.subList(0, 20));
        }
        this.config.set("announcements.history", (Object)arrayList);
        this.config.set("announcements.sent-count", (Object)(this.config.getInt("announcements.sent-count", 0) + 1));
        this.config.set("announcements.last-id", (Object)string);
        this.save();
    }

    private void previewTemplate(Player player, String string) {
        this.renderTemplate(string).forEach(arg_0 -> ((Player)player).sendMessage(arg_0));
    }

    private String modeFor(Player player) {
        Presence presence = this.presence.get(player.getUniqueId());
        return presence == null ? "unknown" : presence.mode();
    }

    private void scheduleAutomatic() {
        Bukkit.getScheduler().runTaskTimer((Plugin)this.plugin, () -> {
            String string;
            if (!this.config.getBoolean("announcements.enabled", true) || System.currentTimeMillis() < this.nextAutomaticAt || this.quietHours()) {
                return;
            }
            List<String> list = this.templateIds().stream().filter(this::templateReady).toList();
            if (list.isEmpty()) {
                return;
            }
            String string3 = this.config.getString("announcements.last-id", "");
            if (this.config.getString("announcements.rotation", "sequential").equalsIgnoreCase("random")) {
                List<String> list2 = list.stream().filter(string2 -> list.size() == 1 || !string2.equals(string3)).toList();
                string = list2.get(new Random().nextInt(list2.size()));
            } else {
                int n = list.indexOf(string3);
                string = list.get((n + 1 + list.size()) % list.size());
            }
            this.sendTemplate(string);
            this.config.set("announcements.last-sent", (Object)System.currentTimeMillis());
            this.save();
            this.nextAutomaticAt = System.currentTimeMillis() + Math.max(1L, this.config.getLong("announcements.interval-minutes", 10L)) * 60000L;
        }, 20L, 600L);
    }

    private boolean quietHours() {
        if (!this.config.getBoolean("announcements.quiet-hours.enabled", false)) {
            return false;
        }
        try {
            LocalTime localTime = LocalTime.now();
            LocalTime localTime2 = LocalTime.parse(this.config.getString("announcements.quiet-hours.start", "23:00"));
            LocalTime localTime3 = LocalTime.parse(this.config.getString("announcements.quiet-hours.end", "08:00"));
            return localTime2.isAfter(localTime3) ? !localTime.isBefore(localTime2) || localTime.isBefore(localTime3) : !localTime.isBefore(localTime2) && localTime.isBefore(localTime3);
        }
        catch (RuntimeException runtimeException) {
            return false;
        }
    }

    private boolean announcementsCommand(CommandSender commandSender, String[] stringArray) {
        Player player;
        Object object;
        if (commandSender instanceof Player) {
            object = (Player)commandSender;
            v0 = object;
        } else {
            v0 = player = null;
        }
        if (!commandSender.hasPermission("orbitchat.announce.manage")) {
            commandSender.sendMessage("Sem permissao para gerenciar anuncios.");
            return true;
        }
        if (stringArray.length == 0 || stringArray[0].equalsIgnoreCase("ajuda")) {
            commandSender.sendMessage("/orbit anuncios status | listar | testar <modelo> | transmitir <modelo> | ativar <modelo> <on|off>");
            commandSender.sendMessage("/orbit anuncios criar <id> | editar <id> <cabecalho|titulo|numero-da-linha> <MiniMessage> | linha <id> <numero> <texto>");
            commandSender.sendMessage("/orbit anuncios escopo <id> <global|modo|servidor> [alvo] | ordem <id> <prioridade>");
            commandSender.sendMessage("/orbit anuncios espacamento <id> <antes> <depois> | removerlinha <id> <numero>");
            commandSender.sendMessage("/orbit anuncios url <loja|discord> <https://...> | intervalo <min> | rotacao <sequencial|aleatoria>");
            commandSender.sendMessage("/orbit anuncios automaticos <on|off> | recarregar | painel");
            return true;
        }
        object = stringArray[0].toLowerCase(Locale.ROOT);
        if (((String)object).equals("status")) {
            this.showAnnouncementStatus(commandSender);
            return true;
        }
        if (((String)object).equals("painel")) {
            return this.openAdminMenu(commandSender);
        }
        if (((String)object).equals("recarregar")) {
            this.config = YamlConfiguration.loadConfiguration((File)this.file);
            this.installAnnouncementDefaults();
            this.nextAutomaticAt = System.currentTimeMillis() + (long)Math.max(1, this.config.getInt("announcements.interval-minutes", 10)) * 60000L;
            commandSender.sendMessage("Configuracao de anuncios recarregada. O ciclo aguarda um intervalo completo.");
            if (player != null) {
                this.plugin.audit(player, "orbit-announcement-config", "recarregar", "chat.yml");
            }
            return true;
        }
        if (((String)object).equals("criar")) {
            if (stringArray.length != 2 || !stringArray[1].matches("[a-z0-9_-]{2,32}")) {
                commandSender.sendMessage("Uso: /anuncios criar <id-minusculo>");
                return true;
            }
            String string = "announcements.templates." + stringArray[1];
            if (this.config.contains(string)) {
                commandSender.sendMessage("Ja existe um anuncio com esse ID.");
                return true;
            }
            this.config.set(string + ".enabled", (Object)false);
            this.config.set(string + ".scope", (Object)"global");
            this.config.set(string + ".header", (Object)"<gradient:#7C3AED:#C084FC><bold>ORBIT</bold></gradient>");
            this.config.set(string + ".title", (Object)"<light_purple><bold>NOVO ANUNCIO</bold></light_purple>");
            this.config.set(string + ".lines", List.of("<white>Edite este texto em chat.yml ou pelo comando linha.</white>"));
            this.config.set(string + ".priority", (Object)100);
            this.config.set(string + ".spacing.before", (Object)1);
            this.config.set(string + ".spacing.after", (Object)1);
            this.save();
            commandSender.sendMessage("Anuncio " + stringArray[1] + " criado desativado. Edite e teste antes de ativar.");
            if (player != null) {
                this.plugin.audit(player, "orbit-announcement-config", "criar", stringArray[1]);
            }
            return true;
        }
        if (((String)object).equals("espacamento")) {
            if (stringArray.length != 4) {
                commandSender.sendMessage("Uso: /anuncios espacamento <id> <linhas-antes> <linhas-depois>");
                return true;
            }
            String string = stringArray[1].toLowerCase(Locale.ROOT);
            String string2 = "announcements.templates." + string;
            if (!this.templateIds().contains(string)) {
                commandSender.sendMessage("Modelo inexistente.");
                return true;
            }
            try {
                int n = Integer.parseInt(stringArray[2]);
                int n2 = Integer.parseInt(stringArray[3]);
                if (n < 0 || n > 2 || n2 < 0 || n2 > 2) {
                    throw new NumberFormatException();
                }
                this.config.set(string2 + ".spacing.before", (Object)n);
                this.config.set(string2 + ".spacing.after", (Object)n2);
                this.save();
                commandSender.sendMessage("Espacamento atualizado.");
                this.auditAnnouncement(player, "config", "espacamento", string + " " + n + " " + n2);
            }
            catch (NumberFormatException numberFormatException) {
                commandSender.sendMessage("Use valores de 0 a 2 para cada lado.");
            }
            return true;
        }
        if (((String)object).equals("escopo")) {
            if (stringArray.length < 3 || stringArray.length > 4) {
                commandSender.sendMessage("Uso: /anuncios escopo <id> <global|modo|servidor> [modo|nome-servidor]");
                return true;
            }
            String string = stringArray[1].toLowerCase(Locale.ROOT);
            String string3 = "announcements.templates." + string;
            if (!this.templateIds().contains(string)) {
                commandSender.sendMessage("Modelo inexistente.");
                return true;
            }
            String string4 = stringArray[2].toLowerCase(Locale.ROOT);
            if (!Set.of("global", "network", "modo", "mode", "servidor", "server").contains(string4)) {
                commandSender.sendMessage("Escopos: global, modo ou servidor.");
                return true;
            }
            if ((string4.equals("modo") || string4.equals("mode") || string4.equals("servidor") || string4.equals("server")) && stringArray.length != 4) {
                commandSender.sendMessage("Informe o modo ou nome do servidor para esse escopo.");
                return true;
            }
            String string5 = switch (string4) {
                case "network" -> "global";
                case "modo" -> "mode";
                case "servidor" -> "server";
                default -> string4;
            };
            this.config.set(string3 + ".scope", (Object)string5);
            if (string5.equals("mode")) {
                this.config.set(string3 + ".mode", (Object)stringArray[3]);
            }
            if (string5.equals("server")) {
                this.config.set(string3 + ".server", (Object)stringArray[3]);
            }
            this.save();
            commandSender.sendMessage("Escopo do anuncio " + string + " definido como " + string5 + (String)(stringArray.length == 4 ? " (" + stringArray[3] + ")" : "") + ".");
            if (player != null) {
                this.plugin.audit(player, "orbit-announcement-config", "escopo", string + " " + string5);
            }
            return true;
        }
        if (((String)object).equals("ordem")) {
            if (stringArray.length != 3 || !this.templateIds().contains(stringArray[1].toLowerCase(Locale.ROOT))) {
                commandSender.sendMessage("Uso: /anuncios ordem <id> <numero>");
                return true;
            }
            try {
                int n = Integer.parseInt(stringArray[2]);
                if (n < 0 || n > 10000) {
                    throw new NumberFormatException();
                }
                this.config.set("announcements.templates." + stringArray[1].toLowerCase(Locale.ROOT) + ".priority", (Object)n);
                this.save();
                commandSender.sendMessage("Prioridade salva. Numeros menores aparecem primeiro na rotacao.");
            }
            catch (NumberFormatException numberFormatException) {
                commandSender.sendMessage("Prioridade deve estar entre 0 e 10000.");
            }
            return true;
        }
        if (((String)object).equals("linha")) {
            if (stringArray.length < 4) {
                commandSender.sendMessage("Uso: /anuncios linha <id> <numero> <texto MiniMessage>");
                return true;
            }
            String string = stringArray[1].toLowerCase(Locale.ROOT);
            String string6 = "announcements.templates." + string;
            if (!this.templateIds().contains(string)) {
                commandSender.sendMessage("Modelo inexistente.");
                return true;
            }
            try {
                int n = Integer.parseInt(stringArray[2]) - 1;
                if (n < 0 || n > 39) {
                    throw new NumberFormatException();
                }
                ArrayList<String> arrayList = new ArrayList<String>(this.config.getStringList(string6 + ".lines"));
                while (arrayList.size() <= n) {
                    arrayList.add("");
                }
                arrayList.set(n, String.join((CharSequence)" ", Arrays.copyOfRange(stringArray, 3, stringArray.length)));
                this.config.set(string6 + ".lines", arrayList);
                this.save();
                commandSender.sendMessage("Linha " + (n + 1) + " salva em " + string + ".");
            }
            catch (NumberFormatException numberFormatException) {
                commandSender.sendMessage("Numero da linha invalido (1-40).");
            }
            return true;
        }
        if (((String)object).equals("removerlinha")) {
            if (stringArray.length != 3) {
                commandSender.sendMessage("Uso: /anuncios removerlinha <id> <numero>");
                return true;
            }
            String string = stringArray[1].toLowerCase(Locale.ROOT);
            String string7 = "announcements.templates." + string;
            if (!this.templateIds().contains(string)) {
                commandSender.sendMessage("Modelo inexistente.");
                return true;
            }
            try {
                int n = Integer.parseInt(stringArray[2]) - 1;
                ArrayList arrayList = new ArrayList(this.config.getStringList(string7 + ".lines"));
                if (n < 0 || n >= arrayList.size()) {
                    throw new NumberFormatException();
                }
                arrayList.remove(n);
                this.config.set(string7 + ".lines", arrayList);
                this.save();
                commandSender.sendMessage("Linha removida.");
            }
            catch (NumberFormatException numberFormatException) {
                commandSender.sendMessage("Numero de linha inexistente.");
            }
            return true;
        }
        if (((String)object).equals("listar")) {
            Iterator<String> iterator = this.templateIds().iterator();
            while (iterator.hasNext()) {
                String string;
                String string8 = "announcements.templates." + (string = iterator.next());
                commandSender.sendMessage(string + " | " + (this.config.getBoolean(string8 + ".enabled") ? "ativo" : "pausado") + " | " + this.config.getString(string8 + ".scope", "global") + " | " + this.config.getString(string8 + ".title", ""));
            }
            commandSender.sendMessage("Rotacao: " + this.config.getString("announcements.rotation", "sequential") + " | intervalo: " + this.config.getInt("announcements.interval-minutes", 10) + " min.");
            return true;
        }
        if (((String)object).equals("testar") || ((String)object).equals("teste")) {
            if (player == null) {
                commandSender.sendMessage("A previa privada so pode ser aberta dentro do jogo.");
                return true;
            }
            if (stringArray.length != 2) {
                commandSender.sendMessage("Uso: /anuncios testar <modelo>");
                return true;
            }
            String string = stringArray[1].toLowerCase(Locale.ROOT);
            if (this.templateIds().contains(string)) {
                this.previewTemplate(player, string);
                commandSender.sendMessage("Previa privada; nenhum jogador recebeu o anuncio.");
            } else {
                try {
                    int n = Integer.parseInt(stringArray[1]) - 1;
                    List list = this.config.getStringList("announcements.messages");
                    if (n < 0 || n >= list.size()) {
                        throw new NumberFormatException();
                    }
                    player.sendMessage(Component.text((String)"[PREVIA ORBIT] ", (TextColor)TextColor.fromHexString((String)"#B273FF")).append(MiniMessage.miniMessage().deserialize((Object)((String)list.get(n)))));
                    commandSender.sendMessage("Previa privada; nenhum jogador recebeu o anuncio.");
                }
                catch (NumberFormatException numberFormatException) {
                    commandSender.sendMessage("Modelo/posicao inexistente. Use /anuncios listar.");
                }
            }
            return true;
        }
        if (((String)object).equals("transmitir")) {
            if (!commandSender.hasPermission("orbitchat.announce.network")) {
                commandSender.sendMessage("Sem permissao para transmitir globalmente.");
                return true;
            }
            if (stringArray.length != 2) {
                commandSender.sendMessage("Uso: /anuncios transmitir <modelo>");
                return true;
            }
            String string = stringArray[1].toLowerCase(Locale.ROOT);
            if (!this.templateIds().contains(string) || !this.templateReady(string)) {
                commandSender.sendMessage("Modelo invalido, pausado ou com links ainda nao configurados.");
                return true;
            }
            this.sendTemplate(string);
            this.config.set("announcements.last-sent", (Object)System.currentTimeMillis());
            this.nextAutomaticAt = System.currentTimeMillis() + (long)Math.max(1, this.config.getInt("announcements.interval-minutes", 10)) * 60000L;
            this.save();
            this.auditAnnouncement(player, "manual", "template-global", string);
            commandSender.sendMessage("Modelo transmitido para jogadores elegiveis neste servidor Paper.");
            return true;
        }
        if (((String)object).equals("ativar")) {
            if (stringArray.length != 3 || !Set.of("on", "off").contains(stringArray[2].toLowerCase(Locale.ROOT))) {
                commandSender.sendMessage("Uso: /anuncios ativar <modelo> <on|off>");
                return true;
            }
            String string = stringArray[1].toLowerCase(Locale.ROOT);
            if (!this.templateIds().contains(string)) {
                commandSender.sendMessage("Modelo inexistente. Use /anuncios listar.");
                return true;
            }
            this.config.set("announcements.templates." + string + ".enabled", (Object)stringArray[2].equalsIgnoreCase("on"));
            this.save();
            this.auditAnnouncement(player, "config", "ativar", string + " " + stringArray[2]);
            commandSender.sendMessage("Modelo " + string + " " + (stringArray[2].equalsIgnoreCase("on") ? "ativado." : "pausado."));
            return true;
        }
        if (((String)object).equals("editar")) {
            if (stringArray.length < 4) {
                commandSender.sendMessage("Uso: /anuncios editar <modelo> <cabecalho|titulo|numero-da-linha> <texto>");
                return true;
            }
            String string = stringArray[1].toLowerCase(Locale.ROOT);
            String string9 = "announcements.templates." + string;
            if (!this.templateIds().contains(string)) {
                commandSender.sendMessage("Modelo inexistente. Use /anuncios listar.");
                return true;
            }
            String string10 = String.join((CharSequence)" ", Arrays.copyOfRange(stringArray, 3, stringArray.length));
            if (stringArray[2].equalsIgnoreCase("cabecalho")) {
                this.config.set(string9 + ".header", (Object)string10);
            } else if (stringArray[2].equalsIgnoreCase("titulo")) {
                this.config.set(string9 + ".title", (Object)string10);
            } else {
                try {
                    int n = Integer.parseInt(stringArray[2]) - 1;
                    ArrayList<String> arrayList = new ArrayList<String>(this.config.getStringList(string9 + ".lines"));
                    if (n < 0 || n >= arrayList.size()) {
                        throw new NumberFormatException();
                    }
                    arrayList.set(n, string10);
                    this.config.set(string9 + ".lines", arrayList);
                }
                catch (NumberFormatException numberFormatException) {
                    commandSender.sendMessage("Linha inexistente. Confira as linhas em chat.yml.");
                    return true;
                }
            }
            this.save();
            this.auditAnnouncement(player, "config", "editar", string + " " + stringArray[2]);
            commandSender.sendMessage("Modelo atualizado.");
            return true;
        }
        if (((String)object).equals("url")) {
            String string;
            if (stringArray.length != 3 || !Set.of("loja", "store", "discord").contains(stringArray[1].toLowerCase(Locale.ROOT))) {
                commandSender.sendMessage("Uso: /anuncios url <loja|discord> <https://...>");
                return true;
            }
            String string11 = string = stringArray[1].equalsIgnoreCase("loja") ? "store" : stringArray[1].toLowerCase(Locale.ROOT);
            if (this.safeUrl(stringArray[2]) == null) {
                commandSender.sendMessage("Informe um link HTTP/HTTPS valido, sem usuario ou senha na URL.");
                return true;
            }
            this.config.set("announcements.urls." + string, (Object)stringArray[2]);
            this.save();
            this.auditAnnouncement(player, "config", "url", string);
            commandSender.sendMessage("Link " + string + " salvo.");
            return true;
        }
        if (((String)object).equals("automaticos")) {
            if (stringArray.length != 2 || !Set.of("on", "off").contains(stringArray[1].toLowerCase(Locale.ROOT))) {
                commandSender.sendMessage("Uso: /anuncios automaticos <on|off>");
                return true;
            }
            this.config.set("announcements.enabled", (Object)stringArray[1].equalsIgnoreCase("on"));
            this.save();
            commandSender.sendMessage("Ciclo automatico " + (this.config.getBoolean("announcements.enabled") ? "ativado." : "pausado."));
            this.auditAnnouncement(player, "config", (String)object, stringArray[1]);
            return true;
        }
        if (((String)object).equals("intervalo")) {
            if (stringArray.length != 2) {
                commandSender.sendMessage("Uso: /anuncios intervalo <minutos>");
                return true;
            }
            try {
                int n = Integer.parseInt(stringArray[1]);
                if (n < 1 || n > 1440) {
                    throw new NumberFormatException();
                }
                this.config.set("announcements.interval-minutes", (Object)n);
                this.save();
                this.nextAutomaticAt = System.currentTimeMillis() + (long)n * 60000L;
                commandSender.sendMessage("Intervalo atualizado: " + n + " minutos.");
                this.auditAnnouncement(player, "config", (String)object, stringArray[1]);
            }
            catch (NumberFormatException numberFormatException) {
                commandSender.sendMessage("Informe um valor entre 1 e 1440 minutos.");
            }
            return true;
        }
        if (((String)object).equals("rotacao")) {
            if (stringArray.length != 2 || !Set.of("sequencial", "aleatoria").contains(stringArray[1].toLowerCase(Locale.ROOT))) {
                commandSender.sendMessage("Uso: /anuncios rotacao <sequencial|aleatoria>");
                return true;
            }
            this.config.set("announcements.rotation", (Object)(stringArray[1].equalsIgnoreCase("aleatoria") ? "random" : "sequential"));
            this.save();
            commandSender.sendMessage("Rotacao atualizada.");
            this.auditAnnouncement(player, "config", (String)object, stringArray[1]);
            return true;
        }
        commandSender.sendMessage("Subcomando invalido. Use /anuncios ajuda.");
        return true;
    }

    private void auditAnnouncement(Player player, String string, String string2, String string3) {
        if (player != null) {
            this.plugin.audit(player, "orbit-announcement-" + string, string2, string3);
        }
    }

    private void showAnnouncementStatus(CommandSender commandSender) {
        long l = System.currentTimeMillis();
        long l2 = this.config.getLong("announcements.last-sent", 0L);
        int n = Math.max(1, this.config.getInt("announcements.interval-minutes", 10));
        long l3 = Math.max(this.nextAutomaticAt, l);
        long l4 = this.templateIds().stream().filter(this::templateReady).count();
        commandSender.sendMessage("An\u00fancios oficiais Orbit");
        commandSender.sendMessage("Automa\u00e7\u00e3o: " + (this.config.getBoolean("announcements.enabled", true) ? "ativa" : "pausada") + " | rota\u00e7\u00e3o: " + this.config.getString("announcements.rotation", "sequential") + " | intervalo: " + n + " min");
        commandSender.sendMessage("Modelos ativos: " + l4 + "/" + this.templateIds().size() + " | envios registrados: " + this.config.getInt("announcements.sent-count", 0));
        commandSender.sendMessage("\u00daltimo envio: " + this.formatAnnouncementTime(l2));
        commandSender.sendMessage("Pr\u00f3ximo envio: " + (this.config.getBoolean("announcements.enabled", true) ? this.formatAnnouncementTime(l3) : "automa\u00e7\u00e3o pausada"));
        commandSender.sendMessage("Transmiss\u00e3o global: jogadores conectados neste servidor Paper; ponte Velocity n\u00e3o detectada.");
    }

    private String formatAnnouncementTime(long l) {
        if (l <= 0L) {
            return "nenhum";
        }
        return Instant.ofEpochMilli(l).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"));
    }

    private boolean openAdminMenu(CommandSender commandSender) {
        Player player2;
        if (!(commandSender instanceof Player) || !(player2 = (Player)commandSender).hasPermission("orbitchat.announce.manage")) {
            commandSender.sendMessage("Acesso restrito: permiss\u00e3o de gerenciamento de an\u00fancios necess\u00e1ria.");
            return true;
        }
        Plugin plugin = Bukkit.getPluginManager().getPlugin("CustomMenus");
        if (plugin == null || !plugin.isEnabled()) {
            player2.sendMessage("CustomMenus n\u00e3o est\u00e1 carregado. Use /anuncios ajuda.");
            return true;
        }
        try {
            Class<?> clazz = Class.forName("net.redeorbit.custommenus.api.CustomMenusAPI", true, plugin.getClass().getClassLoader());
            Object object = Bukkit.getServicesManager().load(clazz);
            if (object == null) {
                player2.sendMessage("A API do CustomMenus n\u00e3o est\u00e1 dispon\u00edvel.");
                return true;
            }
            boolean bl = (Boolean)clazz.getMethod("hasMenu", String.class).invoke(object, this.apiMenuId);
            if (!bl) {
                clazz.getMethod("createMenu", String.class, String.class, Integer.TYPE).invoke(object, this.apiMenuId, "<gradient:#8B35FF:#CF79FF><bold>An\u00fancios Orbit</bold></gradient>", 3);
                clazz.getMethod("setMenuAppearance", String.class, String.class).invoke(object, this.apiMenuId, "VANILLA");
            }
            clazz.getMethod("setMenuTitle", String.class, String.class).invoke(object, this.apiMenuId, "<gradient:#8B35FF:#CF79FF><bold>Painel administrativo Orbit</bold></gradient>");
            clazz.getMethod("setMenuAppearance", String.class, String.class).invoke(object, this.apiMenuId, "VANILLA");
            clazz.getMethod("removeItem", String.class, Integer.TYPE).invoke(object, this.apiMenuId, 26);
            this.putMenuItem(clazz, object, 10, "PAPER", "<light_purple>An\u00fancios ativos", List.of("<gray>Consultar e gerenciar mensagens"), "orbit.chat.menu", "manage");
            this.putMenuItem(clazz, object, 11, "WRITABLE_BOOK", "<green>Modelos oficiais", List.of("<gray>Editar titulo, linhas e rotacao"), "orbit.chat.menu", "manage");
            this.putMenuItem(clazz, object, 12, "BOOK", "<yellow>Gerenciar anuncios", List.of("<gray>Previa privada e estado dos modelos"), "orbit.chat.menu", "manage");
            this.putMenuItem(clazz, object, 13, "BELL", "<gold>Anunciar agora", List.of("<gray>Escolha mensagem e alcance"), "orbit.chat.menu", "announce");
            this.putMenuItem(clazz, object, 14, "CLOCK", "<aqua>Programa\u00e7\u00e3o autom\u00e1tica", List.of("<gray>Intervalo, ativa\u00e7\u00e3o e hor\u00e1rio silencioso"), "orbit.chat.menu", "automation");
            this.putMenuItem(clazz, object, 15, "COMPARATOR", "<aqua>Configura\u00e7\u00f5es de chat", List.of("<gray>Raio, canais, prefixos e permiss\u00f5es"), "orbit.chat.menu", "settings");
            this.putMenuItem(clazz, object, 16, "WRITABLE_BOOK", "<gray>Hist\u00f3rico", List.of("<gray>\u00daltimos an\u00fancios enviados"), "orbit.chat.menu", "history");
            this.putMenuItem(clazz, object, 17, "GOLD_INGOT", "<gold>Estat\u00edsticas", List.of("<gray>Total enviado e mensagens ativas"), "orbit.chat.menu", "stats");
            this.putMenuItem(clazz, object, 18, "ENDER_EYE", "<light_purple>Pr\u00e9-visualiza\u00e7\u00e3o", List.of("<gray>Teste mensagens sem enviar ao p\u00fablico"), "orbit.chat.menu", "preview");
            this.putMenuItem(clazz, object, 22, "BOOK", "<yellow>Auditoria de modos", List.of("<gray>Comandos, mundos, aliases e proxy"), "orbit.chat.menu", "status");
            this.putMenuItem(clazz, object, 20, "WRITABLE_BOOK", "<green>Criar modelo", List.of("<gray>Cria um modelo desativado pelo ID"), "orbit.chat.menu", "create");
            this.putMenuItem(clazz, object, 24, "REPEATER", "<aqua>Recarregar an\u00fancios", List.of("<gray>Rel\u00ea chat.yml sem disparar an\u00fancios"), "orbit.chat.menu", "reload");
            clazz.getMethod("registerAction", String.class, BiFunction.class).invoke(object, "orbit.chat.menu", (player, string) -> {
                if (!this.canManageAnnouncements((Player)player)) {
                    return false;
                }
                if (string.equals("toggle")) {
                    this.config.set("announcements.enabled", (Object)(!this.config.getBoolean("announcements.enabled") ? 1 : 0));
                    this.save();
                    player.sendMessage("An\u00fancios autom\u00e1ticos " + (this.config.getBoolean("announcements.enabled") ? "ativados" : "pausados") + ".");
                    Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openAdminMenu((CommandSender)player));
                } else if (string.equals("add") || string.equals("listar")) {
                    Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openTemplateList(clazz, object, (Player)player));
                } else if (string.equals("manage") || string.equals("announce") || string.equals("preview")) {
                    Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openTemplateList(clazz, object, (Player)player));
                } else if (string.equals("create")) {
                    try {
                        clazz.getMethod("requestChatInput", Player.class, String.class, String.class).invoke(object, player, "Digite o ID do novo modelo (a-z, 0-9, _ ou -):", "orbit.chat.template.create");
                    }
                    catch (ReflectiveOperationException reflectiveOperationException) {
                        player.sendMessage("Use /orbit anuncios criar <id>.");
                    }
                } else if (string.equals("reload")) {
                    this.config = YamlConfiguration.loadConfiguration((File)this.file);
                    this.installAnnouncementDefaults();
                    this.nextAutomaticAt = System.currentTimeMillis() + (long)Math.max(1, this.config.getInt("announcements.interval-minutes", 10)) * 60000L;
                    player.sendMessage("An\u00fancios recarregados. O ciclo autom\u00e1tico aguardar\u00e1 um intervalo completo.");
                    this.auditAnnouncement((Player)player, "config", "recarregar", "chat.yml");
                    Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openAdminMenu((CommandSender)player));
                } else if (string.equals("automation")) {
                    Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openAutomationMenu(clazz, object, (Player)player));
                } else if (string.equals("history")) {
                    this.showAnnouncementHistory((Player)player);
                } else if (string.equals("stats")) {
                    this.showAnnouncementStats((Player)player);
                } else if (string.equals("settings")) {
                    Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openChatSettings(clazz, object, (Player)player));
                } else if (string.equals("status")) {
                    this.showChatStatus((Player)player);
                } else if (string.equals("back")) {
                    Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openAdminMenu((CommandSender)player));
                }
                return true;
            });
            clazz.getMethod("registerAction", String.class, BiFunction.class).invoke(object, "orbit.chat.input", (player, string) -> {
                if (string == null || string.isBlank() || string.length() > 240) {
                    player.sendMessage("Texto inv\u00e1lido. M\u00e1ximo de 240 caracteres.");
                    return false;
                }
                ArrayList<String> arrayList = new ArrayList<String>(this.config.getStringList("announcements.messages"));
                arrayList.add((String)string);
                this.config.set("announcements.messages", arrayList);
                this.save();
                this.plugin.audit((Player)player, "orbit-announcement-config", "adicionar", (String)string);
                player.sendMessage("An\u00fancio salvo.");
                Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openAdminMenu((CommandSender)player));
                return true;
            });
            clazz.getMethod("registerAction", String.class, BiFunction.class).invoke(object, "orbit.chat.template.create", (player, string) -> {
                if (!this.canManageAnnouncements((Player)player) || string == null) {
                    return false;
                }
                String string2 = string.trim().toLowerCase(Locale.ROOT);
                if (!string2.matches("[a-z0-9_-]{2,32}") || this.config.contains("announcements.templates." + string2)) {
                    player.sendMessage("ID inv\u00e1lido ou j\u00e1 usado. Use 2-32 caracteres: a-z, 0-9, _ e -.");
                    return false;
                }
                String string3 = "announcements.templates." + string2;
                this.config.set(string3 + ".enabled", (Object)false);
                this.config.set(string3 + ".scope", (Object)"global");
                this.config.set(string3 + ".header", (Object)"<gradient:#7C3AED:#C084FC><bold>\u2726  O R B I T  \u2726</bold></gradient>");
                this.config.set(string3 + ".title", (Object)"<light_purple><bold>NOVO AN\u00daNCIO</bold></light_purple>");
                this.config.set(string3 + ".lines", List.of("<white>Edite esta mensagem pelo chat.yml ou /orbit anuncios linha " + string2 + " 1 <texto>.</white>"));
                this.config.set(string3 + ".priority", (Object)100);
                this.config.set(string3 + ".spacing.before", (Object)1);
                this.config.set(string3 + ".spacing.after", (Object)1);
                this.save();
                this.auditAnnouncement((Player)player, "config", "criar", string2);
                player.sendMessage("Modelo " + string2 + " criado pausado.");
                Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openTemplateList(clazz, object, (Player)player));
                return true;
            });
            clazz.getMethod("openMenu", Player.class, String.class).invoke(object, player2, this.apiMenuId);
        }
        catch (ReflectiveOperationException | RuntimeException exception) {
            this.plugin.getLogger().warning("Falha integrando painel de chat com CustomMenus: " + exception.getMessage());
            player2.sendMessage("N\u00e3o foi poss\u00edvel abrir o painel CustomMenus. Use /anuncios ajuda.");
        }
        return true;
    }

    private void openTemplateList(Class<?> clazz, Object object, Player player2) {
        try {
            int n;
            String string2 = "orbit_chat_template_list";
            if (!((Boolean)clazz.getMethod("hasMenu", String.class).invoke(object, string2)).booleanValue()) {
                clazz.getMethod("createMenu", String.class, String.class, Integer.TYPE).invoke(object, string2, "<light_purple>Modelos oficiais</light_purple>", 3);
            }
            clazz.getMethod("setMenuTitle", String.class, String.class).invoke(object, string2, "<gradient:#A855F7:#D45CFF><bold>Anuncios oficiais Orbit</bold></gradient>");
            clazz.getMethod("setMenuAppearance", String.class, String.class).invoke(object, string2, "VANILLA");
            for (n = 0; n < 27; ++n) {
                clazz.getMethod("removeItem", String.class, Integer.TYPE).invoke(object, string2, n);
            }
            n = 10;
            for (String string3 : this.templateIds()) {
                String string4 = "announcements.templates." + string3;
                String string5 = this.config.getBoolean(string4 + ".enabled") ? "<green>Ativo" : "<red>Pausado";
                List<String> list = List.of(string5, "<gray>Alcance: " + this.config.getString(string4 + ".scope", "global"), "<white>" + this.config.getString(string4 + ".title", ""), "<yellow>Clique para gerenciar");
                this.putMenuItem(clazz, object, string2, n++, "PAPER", "<light_purple>" + string3, list, "orbit.chat.template.select", string3);
            }
            this.putMenuItem(clazz, object, string2, 22, "CLOCK", "<aqua>Automacao", List.of("<gray>Intervalo e horario silencioso"), "orbit.chat.menu", "automation");
            this.putMenuItem(clazz, object, string2, 23, "WRITABLE_BOOK", "<green>Criar modelo", List.of("<gray>Novo an\u00fancio configur\u00e1vel"), "orbit.chat.menu", "create");
            this.putMenuItem(clazz, object, string2, 24, "REPEATER", "<aqua>Recarregar", List.of("<gray>Rel\u00ea configura\u00e7\u00f5es sem anunciar"), "orbit.chat.menu", "reload");
            this.putMenuItem(clazz, object, string2, 26, "ARROW", "<gray>Voltar", List.of(), "orbit.chat.menu", "back");
            clazz.getMethod("registerAction", String.class, BiFunction.class).invoke(object, "orbit.chat.template.select", (player, string) -> {
                if (!this.canManageAnnouncements((Player)player) || !this.templateIds().contains(string)) {
                    return false;
                }
                this.selectedTemplate.put(player.getUniqueId(), (String)string);
                Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openTemplateDetail(clazz, object, (Player)player));
                return true;
            });
            clazz.getMethod("openMenu", Player.class, String.class).invoke(object, player2, string2);
        }
        catch (ReflectiveOperationException | RuntimeException exception) {
            player2.sendMessage("Nao foi possivel abrir a lista de modelos.");
        }
    }

    private void openTemplateDetail(Class<?> clazz, Object object, Player player2) {
        try {
            int n;
            String string2 = this.selectedTemplate.get(player2.getUniqueId());
            if (string2 == null || !this.templateIds().contains(string2)) {
                this.openTemplateList(clazz, object, player2);
                return;
            }
            String string3 = "announcements.templates." + string2;
            String string4 = "orbit_chat_template_detail";
            if (!((Boolean)clazz.getMethod("hasMenu", String.class).invoke(object, string4)).booleanValue()) {
                clazz.getMethod("createMenu", String.class, String.class, Integer.TYPE).invoke(object, string4, "<light_purple>Editar modelo</light_purple>", 3);
            }
            clazz.getMethod("setMenuTitle", String.class, String.class).invoke(object, string4, "<gradient:#A855F7:#D45CFF><bold>Modelo: " + string2 + "</bold></gradient>");
            clazz.getMethod("setMenuAppearance", String.class, String.class).invoke(object, string4, "VANILLA");
            for (n = 0; n < 27; ++n) {
                clazz.getMethod("removeItem", String.class, Integer.TYPE).invoke(object, string4, n);
            }
            n = this.config.getBoolean(string3 + ".enabled") ? 1 : 0;
            this.putMenuItem(clazz, object, string4, 10, n != 0 ? "LIME_DYE" : "GRAY_DYE", n != 0 ? "<green>Desativar modelo" : "<yellow>Ativar modelo", List.of("<gray>Altera a participacao na rotacao"), "orbit.chat.template.action", "toggle");
            this.putMenuItem(clazz, object, string4, 11, "ENDER_EYE", "<aqua>Pre-visualizar", List.of("<gray>Somente voce vera a mensagem"), "orbit.chat.template.action", "preview");
            this.putMenuItem(clazz, object, string4, 12, "BELL", "<gold>Transmitir agora", List.of("<gray>Envia para jogadores deste Paper", "<yellow>Exige permissao de transmissao"), "orbit.chat.template.action", "transmit");
            this.putMenuItem(clazz, object, string4, 13, "NAME_TAG", "<light_purple>Editar cabe\u00e7alho", List.of("<gray>Suporta MiniMessage e gradientes"), "orbit.chat.template.action", "header");
            this.putMenuItem(clazz, object, string4, 14, "NAME_TAG", "<light_purple>Editar titulo", List.of("<gray>MiniMessage e gradientes aceitos"), "orbit.chat.template.action", "title");
            this.putMenuItem(clazz, object, string4, 15, "WRITABLE_BOOK", "<yellow>Editar linha 1", List.of("<gray>Outras linhas: /anuncios editar " + string2 + " <numero> <texto>"), "orbit.chat.template.action", "line1");
            this.putMenuItem(clazz, object, string4, 16, "BOOK", "<white>Conteudo atual", List.of("<gray>" + this.config.getString(string3 + ".title", ""), "<gray>Linhas: " + this.config.getStringList(string3 + ".lines").size(), "<gray>Links: /anuncios url <loja|discord> <https://...>"), "orbit.chat.template.action", "info");
            this.putMenuItem(clazz, object, string4, 20, "COMPASS", "<aqua>Escopo: " + this.config.getString(string3 + ".scope", "global"), List.of("<gray>Clique para alternar network/mode/server"), "orbit.chat.template.action", "scope");
            this.putMenuItem(clazz, object, string4, 21, "PAPER", "<yellow>Espa\u00e7amento", List.of("<gray>Linhas antes/depois: " + this.config.getInt(string3 + ".spacing.before", 1) + "/" + this.config.getInt(string3 + ".spacing.after", 1), "<gray>Clique para alternar 0, 1 ou 2"), "orbit.chat.template.action", "spacing");
            this.putMenuItem(clazz, object, string4, 22, "CLOCK", "<gold>Prioridade: " + this.config.getInt(string3 + ".priority", 100), List.of("<gray>Clique para aumentar; menor vem antes"), "orbit.chat.template.action", "priority");
            this.putMenuItem(clazz, object, string4, 23, "ENDER_PEARL", "<aqua>Configurar link", List.of("<gray>Escolhe Loja/Discord e pede a URL"), "orbit.chat.template.action", "url");
            this.putMenuItem(clazz, object, string4, 26, "ARROW", "<gray>Voltar", List.of(), "orbit.chat.template.action", "back");
            clazz.getMethod("registerAction", String.class, BiFunction.class).invoke(object, "orbit.chat.template.action", (player, string) -> {
                if (!this.canManageAnnouncements((Player)player)) {
                    return false;
                }
                String string2 = this.selectedTemplate.get(player.getUniqueId());
                if (string2 == null || !this.templateIds().contains(string2)) {
                    return false;
                }
                String string3 = "announcements.templates." + string2;
                if (string.equals("toggle")) {
                    this.config.set(string3 + ".enabled", (Object)(!this.config.getBoolean(string3 + ".enabled") ? 1 : 0));
                    this.save();
                    this.plugin.audit((Player)player, "orbit-announcement-config", "toggle", string2);
                    Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openTemplateDetail(clazz, object, (Player)player));
                } else if (string.equals("preview")) {
                    this.previewTemplate((Player)player, string2);
                } else if (string.equals("transmit")) {
                    if (!player.hasPermission("orbitchat.announce.network")) {
                        player.sendMessage("Sem permissao para transmitir globalmente.");
                        return false;
                    }
                    if (!this.templateReady(string2)) {
                        player.sendMessage("Modelo pausado ou com links ainda nao configurados.");
                        return false;
                    }
                    this.sendTemplate(string2);
                    this.config.set("announcements.last-sent", (Object)System.currentTimeMillis());
                    this.nextAutomaticAt = System.currentTimeMillis() + (long)Math.max(1, this.config.getInt("announcements.interval-minutes", 10)) * 60000L;
                    this.save();
                    this.plugin.audit((Player)player, "orbit-announcement", "template-global", string2);
                    player.sendMessage("Modelo transmitido aos jogadores deste servidor Paper.");
                } else if (string.equals("scope")) {
                    String string4;
                    String string5 = switch (string4 = this.config.getString(string3 + ".scope", "global").toLowerCase(Locale.ROOT)) {
                        case "global", "network" -> "mode";
                        case "mode" -> "server";
                        default -> "global";
                    };
                    this.config.set(string3 + ".scope", (Object)string5);
                    if (string5.equals("mode")) {
                        this.config.set(string3 + ".mode", (Object)this.modeFor((Player)player));
                    }
                    if (string5.equals("server")) {
                        this.config.set(string3 + ".server", (Object)Bukkit.getServer().getName());
                    }
                    this.save();
                    player.sendMessage("Escopo: " + string5 + (String)(string5.equals("mode") ? " (" + this.modeFor((Player)player) + ")" : ""));
                    Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openTemplateDetail(clazz, object, (Player)player));
                } else if (string.equals("spacing")) {
                    int n = (this.config.getInt(string3 + ".spacing.before", 1) + 1) % 3;
                    int n2 = (this.config.getInt(string3 + ".spacing.after", 1) + 1) % 3;
                    this.config.set(string3 + ".spacing.before", (Object)n);
                    this.config.set(string3 + ".spacing.after", (Object)n2);
                    this.save();
                    Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openTemplateDetail(clazz, object, (Player)player));
                } else if (string.equals("priority")) {
                    this.config.set(string3 + ".priority", (Object)((this.config.getInt(string3 + ".priority", 100) + 10) % 1000));
                    this.save();
                    Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openTemplateDetail(clazz, object, (Player)player));
                } else if (string.equals("url")) {
                    this.selectedTemplateField.put(player.getUniqueId(), "url:" + string2);
                    try {
                        clazz.getMethod("requestChatInput", Player.class, String.class, String.class).invoke(object, player, "Digite loja|https://... ou discord|https://...:", "orbit.chat.template.url");
                    }
                    catch (ReflectiveOperationException reflectiveOperationException) {
                        player.sendMessage("Use /orbit anuncios url <loja|discord> <https://...>.");
                    }
                } else if (string.equals("title") || string.equals("header") || string.equals("line1")) {
                    this.selectedTemplateField.put(player.getUniqueId(), (String)string);
                    String string6 = string.equals("title") ? "Digite o t\u00edtulo MiniMessage:" : (string.equals("header") ? "Digite o cabe\u00e7alho MiniMessage:" : "Digite o texto da primeira linha:");
                    try {
                        clazz.getMethod("requestChatInput", Player.class, String.class, String.class).invoke(object, player, string6, "orbit.chat.template.input");
                    }
                    catch (ReflectiveOperationException reflectiveOperationException) {
                        player.sendMessage("Use /anuncios editar " + string2 + " " + (string.equals("title") ? "titulo" : "1") + " <texto>.");
                    }
                } else if (string.equals("back")) {
                    Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openTemplateList(clazz, object, (Player)player));
                }
                return true;
            });
            clazz.getMethod("registerAction", String.class, BiFunction.class).invoke(object, "orbit.chat.template.input", (player, string) -> {
                if (!this.canManageAnnouncements((Player)player) || string == null || string.isBlank() || string.length() > 300) {
                    return false;
                }
                String string2 = this.selectedTemplate.get(player.getUniqueId());
                String string3 = this.selectedTemplateField.remove(player.getUniqueId());
                if (string2 == null || string3 == null || !this.templateIds().contains(string2)) {
                    return false;
                }
                String string4 = "announcements.templates." + string2;
                if (string3.equals("title")) {
                    this.config.set(string4 + ".title", string);
                } else if (string3.equals("header")) {
                    this.config.set(string4 + ".header", string);
                } else {
                    ArrayList<String> arrayList = new ArrayList<String>(this.config.getStringList(string4 + ".lines"));
                    if (arrayList.isEmpty()) {
                        arrayList.add((String)string);
                    } else {
                        arrayList.set(0, (String)string);
                    }
                    this.config.set(string4 + ".lines", arrayList);
                }
                this.save();
                this.plugin.audit((Player)player, "orbit-announcement-config", "editar", string2 + " " + string3);
                player.sendMessage("Modelo atualizado.");
                Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openTemplateDetail(clazz, object, (Player)player));
                return true;
            });
            clazz.getMethod("registerAction", String.class, BiFunction.class).invoke(object, "orbit.chat.template.url", (player, string) -> {
                if (!this.canManageAnnouncements((Player)player) || string == null) {
                    return false;
                }
                String[] stringArray = string.trim().split("\\|", 2);
                if (stringArray.length != 2 || !Set.of("loja", "store", "discord").contains(stringArray[0].toLowerCase(Locale.ROOT)) || this.safeUrl(stringArray[1]) == null) {
                    player.sendMessage("Formato inv\u00e1lido. Use loja|https://... ou discord|https://...");
                    return false;
                }
                String string2 = stringArray[0].equalsIgnoreCase("loja") ? "store" : stringArray[0].toLowerCase(Locale.ROOT);
                this.config.set("announcements.urls." + string2, (Object)stringArray[1].trim());
                this.save();
                this.auditAnnouncement((Player)player, "config", "url", string2);
                player.sendMessage("URL " + string2 + " configurada.");
                Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openTemplateDetail(clazz, object, (Player)player));
                return true;
            });
            clazz.getMethod("openMenu", Player.class, String.class).invoke(object, player2, string4);
        }
        catch (ReflectiveOperationException | RuntimeException exception) {
            player2.sendMessage("Nao foi possivel abrir o modelo selecionado.");
        }
    }

    private boolean canManageAnnouncements(Player player) {
        return player.hasPermission("orbitchat.announce.manage");
    }

    private void openAnnouncementList(Class<?> clazz, Object object, Player player2) {
        try {
            String string2 = "orbit_chat_announcement_list";
            if (!((Boolean)clazz.getMethod("hasMenu", String.class).invoke(object, string2)).booleanValue()) {
                clazz.getMethod("createMenu", String.class, String.class, Integer.TYPE).invoke(object, string2, "<light_purple>An\u00fancios salvos</light_purple>", 6);
            }
            clazz.getMethod("setMenuTitle", String.class, String.class).invoke(object, string2, "<light_purple>An\u00fancios salvos</light_purple>");
            clazz.getMethod("setMenuAppearance", String.class, String.class).invoke(object, string2, "VANILLA");
            for (int i = 0; i < 54; ++i) {
                clazz.getMethod("removeItem", String.class, Integer.TYPE).invoke(object, string2, i);
            }
            List list = this.config.getStringList("announcements.messages");
            for (int i = 0; i < Math.min(45, list.size()); ++i) {
                this.putMenuItem(clazz, object, string2, i, "PAPER", "<yellow>An\u00fancio #" + (i + 1), List.of("<white>" + (String)list.get(i), "<gray>Clique para gerenciar"), "orbit.chat.announcement.select", Integer.toString(i));
            }
            if (list.isEmpty()) {
                this.putMenuItem(clazz, object, string2, 22, "BARRIER", "<red>Nenhum an\u00fancio salvo", List.of("<gray>Use Criar an\u00fancio no menu anterior"), "orbit.chat.announcement.select", "-1");
            }
            this.putMenuItem(clazz, object, string2, 49, "ARROW", "<gray>Voltar", List.of(), "orbit.chat.menu", "back");
            clazz.getMethod("registerAction", String.class, BiFunction.class).invoke(object, "orbit.chat.announcement.select", (player, string) -> {
                int n;
                try {
                    n = Integer.parseInt(string);
                }
                catch (NumberFormatException numberFormatException) {
                    return false;
                }
                if (n < 0 || n >= this.config.getStringList("announcements.messages").size()) {
                    return false;
                }
                this.selectedAnnouncement.put(player.getUniqueId(), n);
                Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openTemplateDetail(clazz, object, (Player)player));
                return true;
            });
            clazz.getMethod("openMenu", Player.class, String.class).invoke(object, player2, string2);
        }
        catch (ReflectiveOperationException | RuntimeException exception) {
            player2.sendMessage("N\u00e3o foi poss\u00edvel abrir an\u00fancios salvos.");
        }
    }

    private void openAnnouncementDetail(Class<?> clazz, Object object, Player player2) {
        try {
            String string2 = "orbit_chat_announcement_detail";
            if (!((Boolean)clazz.getMethod("hasMenu", String.class).invoke(object, string2)).booleanValue()) {
                clazz.getMethod("createMenu", String.class, String.class, Integer.TYPE).invoke(object, string2, "<light_purple>Gerenciar an\u00fancio</light_purple>", 3);
            }
            clazz.getMethod("setMenuTitle", String.class, String.class).invoke(object, string2, "<light_purple>Gerenciar an\u00fancio</light_purple>");
            clazz.getMethod("setMenuAppearance", String.class, String.class).invoke(object, string2, "VANILLA");
            for (int i = 0; i < 27; ++i) {
                clazz.getMethod("removeItem", String.class, Integer.TYPE).invoke(object, string2, i);
            }
            List list = this.config.getStringList("announcements.messages");
            int n = this.selectedAnnouncement.getOrDefault(player2.getUniqueId(), -1);
            if (n < 0 || n >= list.size()) {
                this.openTemplateList(clazz, object, player2);
                return;
            }
            this.putMenuItem(clazz, object, string2, 10, "BOOK", "<yellow>Pr\u00e9-visualizar", List.of("<gray>Exibe texto no chat"), "orbit.chat.announcement.detail", "preview");
            this.putMenuItem(clazz, object, string2, 12, "BELL", "<gold>Anunciar para o servidor", List.of("<gray>Envia agora para todos neste Paper"), "orbit.chat.announcement.detail", "network");
            this.putMenuItem(clazz, object, string2, 14, "ENDER_EYE", "<aqua>Anunciar no modo atual", List.of("<gray>Modo: " + this.modeFor(player2)), "orbit.chat.announcement.detail", "mode");
            this.putMenuItem(clazz, object, string2, 16, "WRITABLE_BOOK", "<green>Editar texto", List.of("<gray>Nova mensagem ser\u00e1 solicitada"), "orbit.chat.announcement.detail", "edit");
            this.putMenuItem(clazz, object, string2, 22, "TNT", "<red>Remover an\u00fancio", List.of("<gray>Abre confirma\u00e7\u00e3o"), "orbit.chat.announcement.detail", "remove");
            this.putMenuItem(clazz, object, string2, 26, "ARROW", "<gray>Voltar", List.of(), "orbit.chat.announcement.detail", "back");
            clazz.getMethod("registerAction", String.class, BiFunction.class).invoke(object, "orbit.chat.announcement.detail", (player, string) -> {
                if (!player.hasPermission("orbitchat.announce.manage")) {
                    return false;
                }
                List list = this.config.getStringList("announcements.messages");
                int n = this.selectedAnnouncement.getOrDefault(player.getUniqueId(), -1);
                if (n < 0 || n >= list.size()) {
                    return false;
                }
                String string2 = (String)list.get(n);
                if (string.equals("preview")) {
                    player.sendMessage((Component)Component.text((String)("Pr\u00e9via: " + string2), (TextColor)NamedTextColor.LIGHT_PURPLE));
                } else if (string.equals("network")) {
                    Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openAnnouncementConfirmNetwork(clazz, object, (Player)player));
                } else if (string.equals("mode")) {
                    Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openAnnouncementModes(clazz, object, (Player)player));
                } else if (string.equals("edit")) {
                    try {
                        clazz.getMethod("requestChatInput", Player.class, String.class, String.class).invoke(object, player, "Digite o novo texto do an\u00fancio:", "orbit.chat.announcement.edit");
                    }
                    catch (ReflectiveOperationException reflectiveOperationException) {
                        player.sendMessage("Use /anuncios para editar o texto.");
                    }
                } else if (string.equals("remove")) {
                    Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openAnnouncementConfirm(clazz, object, (Player)player));
                } else if (string.equals("back")) {
                    Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openTemplateList(clazz, object, (Player)player));
                }
                return true;
            });
            clazz.getMethod("registerAction", String.class, BiFunction.class).invoke(object, "orbit.chat.announcement.edit", (player, string) -> {
                int n = this.selectedAnnouncement.getOrDefault(player.getUniqueId(), -1);
                ArrayList<String> arrayList = new ArrayList<String>(this.config.getStringList("announcements.messages"));
                if (!player.hasPermission("orbitchat.announce.manage") || string == null || string.isBlank() || string.length() > 240 || n < 0 || n >= arrayList.size()) {
                    return false;
                }
                arrayList.set(n, (String)string);
                this.config.set("announcements.messages", arrayList);
                this.save();
                this.plugin.audit((Player)player, "orbit-announcement-config", "editar", Integer.toString(n + 1));
                player.sendMessage("An\u00fancio atualizado.");
                Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openTemplateList(clazz, object, (Player)player));
                return true;
            });
            clazz.getMethod("openMenu", Player.class, String.class).invoke(object, player2, string2);
        }
        catch (ReflectiveOperationException | RuntimeException exception) {
            player2.sendMessage("N\u00e3o foi poss\u00edvel abrir o an\u00fancio selecionado.");
        }
    }

    private void openAnnouncementConfirm(Class<?> clazz, Object object, Player player2) {
        try {
            String string2 = "orbit_chat_announcement_confirm";
            if (!((Boolean)clazz.getMethod("hasMenu", String.class).invoke(object, string2)).booleanValue()) {
                clazz.getMethod("createMenu", String.class, String.class, Integer.TYPE).invoke(object, string2, "<red>Confirmar remo\u00e7\u00e3o</red>", 3);
            }
            clazz.getMethod("setMenuTitle", String.class, String.class).invoke(object, string2, "<red>Confirmar remo\u00e7\u00e3o</red>");
            clazz.getMethod("setMenuAppearance", String.class, String.class).invoke(object, string2, "VANILLA");
            for (int i = 0; i < 27; ++i) {
                clazz.getMethod("removeItem", String.class, Integer.TYPE).invoke(object, string2, i);
            }
            this.putMenuItem(clazz, object, string2, 11, "LIME_STAINED_GLASS", "<green>Confirmar", List.of(), "orbit.chat.announcement.delete", "yes");
            this.putMenuItem(clazz, object, string2, 15, "RED_STAINED_GLASS", "<red>Cancelar", List.of(), "orbit.chat.announcement.delete", "no");
            clazz.getMethod("registerAction", String.class, BiFunction.class).invoke(object, "orbit.chat.announcement.delete", (player, string) -> {
                int n = this.selectedAnnouncement.getOrDefault(player.getUniqueId(), -1);
                ArrayList arrayList = new ArrayList(this.config.getStringList("announcements.messages"));
                if (!player.hasPermission("orbitchat.announce.manage")) {
                    return false;
                }
                if (string.equals("yes") && n >= 0 && n < arrayList.size()) {
                    arrayList.remove(n);
                    this.config.set("announcements.messages", arrayList);
                    this.config.set("announcements.last-index", (Object)-1);
                    this.save();
                    this.plugin.audit((Player)player, "orbit-announcement-config", "remover", Integer.toString(n + 1));
                    player.sendMessage("An\u00fancio removido.");
                }
                Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openTemplateList(clazz, object, (Player)player));
                return true;
            });
            clazz.getMethod("openMenu", Player.class, String.class).invoke(object, player2, string2);
        }
        catch (ReflectiveOperationException | RuntimeException exception) {
            player2.sendMessage("N\u00e3o foi poss\u00edvel confirmar a remo\u00e7\u00e3o.");
        }
    }

    private void openAnnouncementConfirmNetwork(Class<?> clazz, Object object, Player player2) {
        if (!player2.hasPermission("orbitchat.announce.network")) {
            player2.sendMessage("Permiss\u00e3o de an\u00fancio para todos necess\u00e1ria.");
            return;
        }
        try {
            int n;
            String string2 = "orbit_chat_network_confirm";
            if (!((Boolean)clazz.getMethod("hasMenu", String.class).invoke(object, string2)).booleanValue()) {
                clazz.getMethod("createMenu", String.class, String.class, Integer.TYPE).invoke(object, string2, "<red>Confirmar an\u00c3\u00bancio global</red>", 3);
            }
            clazz.getMethod("setMenuTitle", String.class, String.class).invoke(object, string2, "<red>Confirmar an\u00c3\u00bancio global</red>");
            clazz.getMethod("setMenuAppearance", String.class, String.class).invoke(object, string2, "VANILLA");
            for (n = 0; n < 27; ++n) {
                clazz.getMethod("removeItem", String.class, Integer.TYPE).invoke(object, string2, n);
            }
            n = this.selectedAnnouncement.getOrDefault(player2.getUniqueId(), -1);
            List list = this.config.getStringList("announcements.messages");
            if (n < 0 || n >= list.size()) {
                this.openTemplateList(clazz, object, player2);
                return;
            }
            this.putMenuItem(clazz, object, string2, 13, "PAPER", "<yellow>Mensagem selecionada", List.of("<white>" + (String)list.get(n), "<gray>Alcance: todos conectados neste Paper"), "orbit.chat.network.confirm", "preview");
            this.putMenuItem(clazz, object, string2, 11, "LIME_STAINED_GLASS", "<green>Confirmar envio", List.of(), "orbit.chat.network.confirm", "yes");
            this.putMenuItem(clazz, object, string2, 15, "RED_STAINED_GLASS", "<red>Cancelar", List.of(), "orbit.chat.network.confirm", "no");
            clazz.getMethod("registerAction", String.class, BiFunction.class).invoke(object, "orbit.chat.network.confirm", (player, string) -> {
                if (!player.hasPermission("orbitchat.announce.network")) {
                    return false;
                }
                int n = this.selectedAnnouncement.getOrDefault(player.getUniqueId(), -1);
                List list = this.config.getStringList("announcements.messages");
                if (string.equals("preview") && n >= 0 && n < list.size()) {
                    player.sendMessage((Component)Component.text((String)("Pr\u00c3\u00a9via: " + (String)list.get(n)), (TextColor)NamedTextColor.LIGHT_PURPLE));
                    Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openAnnouncementConfirmNetwork(clazz, object, (Player)player));
                    return true;
                }
                if (string.equals("yes") && n >= 0 && n < list.size()) {
                    this.sendAnnouncement("NETWORK", null, (String)list.get(n));
                    this.plugin.audit((Player)player, "orbit-announcement", "NETWORK", "menu");
                }
                Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openTemplateList(clazz, object, (Player)player));
                return true;
            });
            clazz.getMethod("openMenu", Player.class, String.class).invoke(object, player2, string2);
        }
        catch (ReflectiveOperationException | RuntimeException exception) {
            player2.sendMessage("N\u00c3\u00a3o foi poss\u00c3\u00advel abrir a confirma\u00c3\u00a7\u00c3\u00a3o global.");
        }
    }

    private void openAnnouncementModes(Class<?> clazz, Object object, Player player2) {
        if (!player2.hasPermission("orbitchat.announce.mode")) {
            player2.sendMessage("Permiss\u00e3o de an\u00fancio por modo necess\u00e1ria.");
            return;
        }
        try {
            String string2 = "orbit_chat_announcement_modes";
            if (!((Boolean)clazz.getMethod("hasMenu", String.class).invoke(object, string2)).booleanValue()) {
                clazz.getMethod("createMenu", String.class, String.class, Integer.TYPE).invoke(object, string2, "<aqua>Escolher modo</aqua>", 6);
            }
            clazz.getMethod("setMenuTitle", String.class, String.class).invoke(object, string2, "<aqua>Escolher modo</aqua>");
            clazz.getMethod("setMenuAppearance", String.class, String.class).invoke(object, string2, "VANILLA");
            for (int i = 0; i < 54; ++i) {
                clazz.getMethod("removeItem", String.class, Integer.TYPE).invoke(object, string2, i);
            }
            ArrayList<String> arrayList = new ArrayList<String>(this.lobby.modeIds());
            arrayList.add("lobby");
            for (int i = 0; i < arrayList.size() && i < 45; ++i) {
                this.putMenuItem(clazz, object, string2, i, "ENDER_EYE", "<aqua>" + (String)arrayList.get(i), List.of("<gray>Anunciar somente neste modo"), "orbit.chat.mode.select", (String)arrayList.get(i));
            }
            this.putMenuItem(clazz, object, string2, 49, "ARROW", "<gray>Voltar", List.of(), "orbit.chat.announcement.detail", "back");
            clazz.getMethod("registerAction", String.class, BiFunction.class).invoke(object, "orbit.chat.mode.select", (player, string) -> {
                if (!player.hasPermission("orbitchat.announce.mode") || string == null) {
                    return false;
                }
                boolean bl = string.equalsIgnoreCase("lobby") || this.lobby.modeIds().stream().anyMatch(string2 -> string2.equalsIgnoreCase((String)string));
                int n = this.selectedAnnouncement.getOrDefault(player.getUniqueId(), -1);
                List list = this.config.getStringList("announcements.messages");
                if (!bl || n < 0 || n >= list.size()) {
                    return false;
                }
                this.sendAnnouncement("MODE", (String)string, (String)list.get(n));
                this.plugin.audit((Player)player, "orbit-announcement", (String)string, "menu");
                Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openTemplateList(clazz, object, (Player)player));
                return true;
            });
            clazz.getMethod("openMenu", Player.class, String.class).invoke(object, player2, string2);
        }
        catch (ReflectiveOperationException | RuntimeException exception) {
            player2.sendMessage("N\u00c3\u00a3o foi poss\u00c3\u00advel listar modos para o an\u00c3\u00bancio.");
        }
    }

    private void putMenuItem(Class<?> clazz, Object object, int n, String string, String string2, List<String> list, String string3, String string4) throws ReflectiveOperationException {
        this.putMenuItem(clazz, object, this.apiMenuId, n, string, string2, list, string3, string4);
    }

    private void putMenuItem(Class<?> clazz, Object object, String string, int n, String string2, String string3, List<String> list, String string4, String string5) throws ReflectiveOperationException {
        clazz.getMethod("removeItem", String.class, Integer.TYPE).invoke(object, string, n);
        clazz.getMethod("setItem", String.class, Integer.TYPE, String.class, Integer.TYPE, String.class, List.class).invoke(object, string, n, string2, 1, string3, list);
        clazz.getMethod("addItemAction", String.class, Integer.TYPE, String.class, String.class, String.class).invoke(object, string, n, "left", "CUSTOM", string4 + "|" + string5);
    }

    private boolean canManageChatSettings(Player player) {
        return player.hasPermission("orbitchat.settings.manage") && this.plugin.staffModeActive(player);
    }

    private void openChatSettings(Class<?> clazz, Object object, Player player2) {
        if (!this.canManageChatSettings(player2)) {
            player2.sendMessage("Permiss\u00e3o especial de configura\u00e7\u00e3o de chat necess\u00e1ria.");
            return;
        }
        try {
            String string2 = "orbit_chat_settings";
            if (!((Boolean)clazz.getMethod("hasMenu", String.class).invoke(object, string2)).booleanValue()) {
                clazz.getMethod("createMenu", String.class, String.class, Integer.TYPE).invoke(object, string2, "<gradient:#8B35FF:#CF79FF><bold>Configura\u00e7\u00f5es de chat</bold></gradient>", 3);
            }
            clazz.getMethod("setMenuTitle", String.class, String.class).invoke(object, string2, "<gradient:#8B35FF:#CF79FF><bold>Configura\u00e7\u00f5es de chat</bold></gradient>");
            clazz.getMethod("setMenuAppearance", String.class, String.class).invoke(object, string2, "VANILLA");
            for (int i = 0; i < 27; ++i) {
                clazz.getMethod("removeItem", String.class, Integer.TYPE).invoke(object, string2, i);
            }
            this.putMenuItem(clazz, object, string2, 10, "ENDER_PEARL", "<aqua>Raio local: " + (int)this.config.getDouble("smp.local.radius", 100.0) + " blocos", List.of("<gray>Clique para alternar"), "orbit.chat.settings", "radius");
            this.putMenuItem(clazz, object, string2, 11, "BEACON", "<light_purple>Chat global SMP: " + this.state(this.config.getBoolean("smp.global.enabled", true)), List.of(), "orbit.chat.settings", "global");
            this.putMenuItem(clazz, object, string2, 12, "COMPASS", "<yellow>Mesmo mundo no chat local: " + this.state(this.config.getBoolean("smp.local.same-world-only", true)), List.of(), "orbit.chat.settings", "same-world");
            this.putMenuItem(clazz, object, string2, 13, "BOOK", "<green>Privadas entre modos: " + this.state(this.config.getBoolean("private.cross-mode", false)), List.of(), "orbit.chat.settings", "cross-mode");
            this.putMenuItem(clazz, object, string2, 14, "NAME_TAG", "<gold>Editar prefixo deste modo", List.of("<gray>Modo atual: " + this.modeFor(player2)), "orbit.chat.settings", "prefix");
            this.putMenuItem(clazz, object, string2, 15, "CLOCK", "<aqua>Intervalo autom\u00e1tico: " + this.config.getInt("announcements.interval-minutes", 10) + " min", List.of("<gray>Clique para alterar"), "orbit.chat.settings", "interval");
            this.putMenuItem(clazz, object, string2, 22, "PAPER", "<yellow>Diagn\u00f3stico e hist\u00f3rico", List.of("<gray>Modos, aliases, proxy e an\u00fancios recentes"), "orbit.chat.menu", "status");
            this.putMenuItem(clazz, object, string2, 26, "ARROW", "<gray>Voltar", List.of(), "orbit.chat.menu", "back");
            clazz.getMethod("registerAction", String.class, BiFunction.class).invoke(object, "orbit.chat.settings", (player, string) -> {
                if (!this.canManageChatSettings((Player)player)) {
                    return false;
                }
                if (string.equals("global")) {
                    this.config.set("smp.global.enabled", (Object)(!this.config.getBoolean("smp.global.enabled", true) ? 1 : 0));
                } else if (string.equals("same-world")) {
                    this.config.set("smp.local.same-world-only", (Object)(!this.config.getBoolean("smp.local.same-world-only", true) ? 1 : 0));
                } else if (string.equals("cross-mode")) {
                    this.config.set("private.cross-mode", (Object)(!this.config.getBoolean("private.cross-mode", false) ? 1 : 0));
                } else if (string.equals("radius")) {
                    double[] dArray = new double[]{25.0, 50.0, 100.0, 150.0, 250.0};
                    double d = this.config.getDouble("smp.local.radius", 100.0);
                    int n = 0;
                    for (int i = 0; i < dArray.length; ++i) {
                        if (!(dArray[i] > d)) continue;
                        n = i;
                        break;
                    }
                    this.config.set("smp.local.radius", (Object)dArray[n]);
                } else {
                    if (string.equals("prefix")) {
                        try {
                            clazz.getMethod("requestChatInput", Player.class, String.class, String.class).invoke(object, player, "Digite o prefixo deste modo (c\u00f3digos &):", "orbit.chat.prefix");
                        }
                        catch (ReflectiveOperationException reflectiveOperationException) {
                            player.sendMessage("N\u00e3o foi poss\u00edvel abrir a entrada de prefixo.");
                        }
                        return true;
                    }
                    if (string.equals("interval")) {
                        try {
                            clazz.getMethod("requestChatInput", Player.class, String.class, String.class).invoke(object, player, "Intervalo autom\u00e1tico em minutos (1-1440):", "orbit.chat.interval");
                        }
                        catch (ReflectiveOperationException reflectiveOperationException) {
                            player.sendMessage("Use /anuncios intervalo <minutos>.");
                        }
                        return true;
                    }
                }
                this.save();
                this.plugin.audit((Player)player, "orbit-chat-settings", (String)string, "atualizado");
                Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openChatSettings(clazz, object, (Player)player));
                return true;
            });
            clazz.getMethod("registerAction", String.class, BiFunction.class).invoke(object, "orbit.chat.prefix", (player, string) -> {
                if (!this.canManageChatSettings((Player)player) || string == null || string.length() > 48) {
                    return false;
                }
                String string2 = this.modeFor((Player)player);
                if (string2.isBlank() || string2.equals("unknown")) {
                    return false;
                }
                this.config.set("chat.prefixes." + string2.toLowerCase(Locale.ROOT), string);
                this.save();
                this.plugin.audit((Player)player, "orbit-chat-settings", "prefix", string2);
                player.sendMessage("Prefixo atualizado.");
                Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openChatSettings(clazz, object, (Player)player));
                return true;
            });
            clazz.getMethod("registerAction", String.class, BiFunction.class).invoke(object, "orbit.chat.interval", (player, string) -> {
                if (!this.canManageChatSettings((Player)player)) {
                    return false;
                }
                try {
                    int n = Integer.parseInt(string.trim());
                    if (n < 1 || n > 1440) {
                        throw new NumberFormatException();
                    }
                    this.config.set("announcements.interval-minutes", (Object)n);
                    this.nextAutomaticAt = System.currentTimeMillis() + (long)n * 60000L;
                    this.save();
                    player.sendMessage("Intervalo atualizado: " + n + " min.");
                }
                catch (NumberFormatException numberFormatException) {
                    player.sendMessage("Informe um n\u00famero entre 1 e 1440.");
                }
                Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openChatSettings(clazz, object, (Player)player));
                return true;
            });
            clazz.getMethod("openMenu", Player.class, String.class).invoke(object, player2, string2);
        }
        catch (ReflectiveOperationException | RuntimeException exception) {
            this.plugin.getLogger().warning("Falha abrindo configura\u00e7\u00f5es de chat: " + exception.getMessage());
            player2.sendMessage("Falha ao abrir configura\u00e7\u00f5es de chat.");
        }
    }

    private String state(boolean bl) {
        return bl ? "<green>ligado" : "<red>desligado";
    }

    private void openAutomationMenu(Class<?> clazz, Object object, Player player2) {
        if (!player2.hasPermission("orbitchat.announce.manage")) {
            return;
        }
        try {
            String string2 = "orbit_chat_automation";
            if (!((Boolean)clazz.getMethod("hasMenu", String.class).invoke(object, string2)).booleanValue()) {
                clazz.getMethod("createMenu", String.class, String.class, Integer.TYPE).invoke(object, string2, "<aqua>Programa\u00c3\u00a7\u00c3\u00a3o de an\u00c3\u00bancios</aqua>", 3);
            }
            clazz.getMethod("setMenuTitle", String.class, String.class).invoke(object, string2, "<aqua>Programa\u00c3\u00a7\u00c3\u00a3o de an\u00c3\u00bancios</aqua>");
            clazz.getMethod("setMenuAppearance", String.class, String.class).invoke(object, string2, "VANILLA");
            for (int i = 0; i < 27; ++i) {
                clazz.getMethod("removeItem", String.class, Integer.TYPE).invoke(object, string2, i);
            }
            this.putMenuItem(clazz, object, string2, 10, "PAPER", "<light_purple>In\u00c3\u00adcio e fim do hor\u00c3\u00a1rio silencioso", List.of("<gray>In\u00c3\u00adcio: " + this.config.getString("announcements.quiet-hours.start", "23:00"), "<gray>Fim: " + this.config.getString("announcements.quiet-hours.end", "08:00")), "orbit.chat.automation", "times");
            this.putMenuItem(clazz, object, string2, 12, "CLOCK", "<aqua>Intervalo global: " + this.config.getInt("announcements.interval-minutes", 10) + " min", List.of("<gray>Clique para editar (1-1440)"), "orbit.chat.automation", "interval");
            this.putMenuItem(clazz, object, string2, 14, "LIME_DYE", "<green>Rotatividade: " + this.state(this.config.getBoolean("announcements.enabled", true)), List.of("<gray>Ativa/desativa o ciclo autom\u00c3\u00a1tico"), "orbit.chat.automation", "enabled");
            this.putMenuItem(clazz, object, string2, 16, "CLOCK", "<gold>Hor\u00c3\u00a1rio silencioso: " + this.state(this.config.getBoolean("announcements.quiet-hours.enabled", false)), List.of("<gray>Bloqueia an\u00fancios autom\u00e1ticos no intervalo"), "orbit.chat.automation", "quiet");
            this.putMenuItem(clazz, object, string2, 26, "ARROW", "<gray>Voltar", List.of(), "orbit.chat.menu", "back");
            clazz.getMethod("registerAction", String.class, BiFunction.class).invoke(object, "orbit.chat.automation", (player, string) -> {
                if (!player.hasPermission("orbitchat.announce.manage")) {
                    return false;
                }
                if (string.equals("enabled")) {
                    this.config.set("announcements.enabled", (Object)(!this.config.getBoolean("announcements.enabled", true) ? 1 : 0));
                    this.save();
                } else if (string.equals("quiet")) {
                    this.config.set("announcements.quiet-hours.enabled", (Object)(!this.config.getBoolean("announcements.quiet-hours.enabled", false) ? 1 : 0));
                    this.save();
                } else {
                    if (string.equals("interval")) {
                        try {
                            clazz.getMethod("requestChatInput", Player.class, String.class, String.class).invoke(object, player, "Intervalo autom\u00c3\u00a1tico em minutos (1-1440):", "orbit.chat.interval");
                        }
                        catch (ReflectiveOperationException reflectiveOperationException) {
                            player.sendMessage("Use /anuncios intervalo <minutos>.");
                        }
                        return true;
                    }
                    if (string.equals("times")) {
                        try {
                            clazz.getMethod("requestChatInput", Player.class, String.class, String.class).invoke(object, player, "Hor\u00c3\u00a1rio silencioso: digite in\u00c3\u00adcio e fim HH:mm separados por espa\u00c3\u00a7o:", "orbit.chat.quiet-hours");
                        }
                        catch (ReflectiveOperationException reflectiveOperationException) {
                            player.sendMessage("Edite announcements.quiet-hours.start/end em chat.yml.");
                        }
                        return true;
                    }
                }
                this.plugin.audit((Player)player, "orbit-announcement-schedule", (String)string, "atualizado");
                this.save();
                Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openAutomationMenu(clazz, object, (Player)player));
                return true;
            });
            clazz.getMethod("registerAction", String.class, BiFunction.class).invoke(object, "orbit.chat.interval", (player, string) -> {
                if (!player.hasPermission("orbitchat.announce.manage")) {
                    return false;
                }
                try {
                    int n = Integer.parseInt(string.trim());
                    if (n < 1 || n > 1440) {
                        throw new NumberFormatException();
                    }
                    this.config.set("announcements.interval-minutes", (Object)n);
                    this.config.set("announcements.last-sent", (Object)System.currentTimeMillis());
                    this.nextAutomaticAt = System.currentTimeMillis() + (long)n * 60000L;
                    this.save();
                    player.sendMessage("Intervalo atualizado: " + n + " min.");
                }
                catch (RuntimeException runtimeException) {
                    player.sendMessage("Informe um n\u00c3\u00bamero entre 1 e 1440.");
                }
                Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openAutomationMenu(clazz, object, (Player)player));
                return true;
            });
            clazz.getMethod("registerAction", String.class, BiFunction.class).invoke(object, "orbit.chat.quiet-hours", (player, string) -> {
                if (!player.hasPermission("orbitchat.announce.manage") || string == null) {
                    return false;
                }
                String[] stringArray = string.trim().split("\\s+");
                try {
                    if (stringArray.length != 2) {
                        throw new DateTimeParseException("expected start/end", (CharSequence)string, 0);
                    }
                    LocalTime.parse(stringArray[0]);
                    LocalTime.parse(stringArray[1]);
                    this.config.set("announcements.quiet-hours.start", (Object)stringArray[0]);
                    this.config.set("announcements.quiet-hours.end", (Object)stringArray[1]);
                    this.config.set("announcements.quiet-hours.enabled", (Object)true);
                    this.save();
                    player.sendMessage("Hor\u00c3\u00a1rio silencioso salvo.");
                }
                catch (RuntimeException runtimeException) {
                    player.sendMessage("Formato inv\u00c3\u00a1lido. Use HH:mm HH:mm, por exemplo 23:00 08:00.");
                }
                Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.openAutomationMenu(clazz, object, (Player)player));
                return true;
            });
            clazz.getMethod("openMenu", Player.class, String.class).invoke(object, player2, string2);
        }
        catch (ReflectiveOperationException | RuntimeException exception) {
            player2.sendMessage("N\u00c3\u00a3o foi poss\u00c3\u00advel abrir programa\u00c3\u00a7\u00c3\u00a3o autom\u00c3\u00a1tica.");
        }
    }

    private void showAnnouncementHistory(Player player) {
        player.sendMessage(Component.text((String)"Hist\u00c3\u00b3rico recente de an\u00c3\u00bancios", (TextColor)TextColor.fromHexString((String)"#B273FF")).decorate(TextDecoration.BOLD));
        List list = this.config.getStringList("announcements.history");
        if (list.isEmpty()) {
            player.sendMessage("Nenhum envio registrado.");
        } else {
            list.stream().limit(10L).forEach(string -> player.sendMessage((Component)Component.text((String)string, (TextColor)NamedTextColor.GRAY)));
        }
    }

    private void showAnnouncementStats(Player player) {
        player.sendMessage(Component.text((String)"Estat\u00c3\u00adsticas de an\u00c3\u00bancios Orbit", (TextColor)TextColor.fromHexString((String)"#B273FF")).decorate(TextDecoration.BOLD));
        player.sendMessage("Envios registrados: " + this.config.getInt("announcements.sent-count", 0));
        player.sendMessage("Modelos no ciclo: " + this.templateIds().stream().filter(this::templateReady).count());
        player.sendMessage("Automacao: " + (this.config.getBoolean("announcements.enabled", true) ? "ativa" : "pausada") + " | intervalo " + this.config.getInt("announcements.interval-minutes", 10) + " min.");
    }

    private void showChatStatus(Player player) {
        player.sendMessage(Component.text((String)"Diagn\u00f3stico do chat Orbit", (TextColor)TextColor.fromHexString((String)"#B273FF")).decorate(TextDecoration.BOLD));
        player.sendMessage("Modos carregados: " + String.join((CharSequence)", ", this.lobby.modeIds()));
        player.sendMessage("Modo atual: " + this.modeFor(player) + " | Raio local: " + (int)this.config.getDouble("smp.local.radius", 100.0) + " | Global SMP: " + (this.config.getBoolean("smp.global.enabled", true) ? "ligado" : "desligado"));
        player.sendMessage("Velocity: n\u00e3o detectado; isolamento usa mundos do Paper atual.");
        player.sendMessage("Atalhos: /smp, /random-kits, /criativo; universal: /jogar <modo>.");
        for (String string2 : this.lobby.modeIds()) {
            List<String> list = Bukkit.getWorlds().stream().filter(world -> string2.equalsIgnoreCase(Objects.toString(this.lobby.gameMode((World)world), ""))).map(WorldInfo::getName).sorted().toList();
            player.sendMessage("Mundos " + string2 + ": " + (list.isEmpty() ? "nenhum carregado/mapeado" : String.join((CharSequence)", ", list)));
        }
        this.plugin.modeCommandAudit().forEach(string -> player.sendMessage((Component)Component.text((String)string, (TextColor)NamedTextColor.GRAY)));
        for (String string2 : this.config.getStringList("announcements.history").stream().limit(5L).toList()) {
            player.sendMessage((Component)Component.text((String)string2, (TextColor)NamedTextColor.GRAY));
        }
    }

    void showModeAudit(Player player) {
        player.sendMessage(Component.text((String)"Auditoria de comandos por modo", (TextColor)TextColor.fromHexString((String)"#B273FF")).decorate(TextDecoration.BOLD));
        player.sendMessage("O filtro cobre comandos e aliases declarados pelos plugins de modo configurados.");
        player.sendMessage("Comandos do OrbitAdmin e plugins globais continuam dispon\u00edveis em todos os modos.");
        player.sendMessage("Atalhos r\u00e1pidos: /smp, /random-kits, /criativo e /jogar <modo>.");
        for (String string2 : this.lobby.modeIds()) {
            List<String> list = Bukkit.getWorlds().stream().filter(world -> string2.equalsIgnoreCase(Objects.toString(this.lobby.gameMode((World)world), ""))).map(WorldInfo::getName).sorted().toList();
            player.sendMessage((Component)Component.text((String)("Mundos " + string2 + ": " + (list.isEmpty() ? "nenhum carregado/mapeado" : String.join((CharSequence)", ", list))), (TextColor)NamedTextColor.GRAY));
        }
        this.plugin.modeCommandAudit().forEach(string -> player.sendMessage((Component)Component.text((String)string, (TextColor)NamedTextColor.GRAY)));
    }

    public List<String> onTabComplete(CommandSender commandSender, Command command, String string, String[] stringArray) {
        String string2 = command.getName().toLowerCase(Locale.ROOT);
        if (Set.of("g", "global", "geral", "tell", "msg", "w", "mensagem", "sussurrar", "r", "reply", "responder").contains(string2)) {
            return stringArray.length == 1 && Set.of("tell", "msg", "w", "mensagem", "sussurrar").contains(string2) ? Bukkit.getOnlinePlayers().stream().map(Player::getName).sorted().toList() : List.of();
        }
        if (Set.of("anunciar", "announce", "broadcast").contains(string2) && stringArray.length == 1) {
            return List.of("modo");
        }
        if (!commandSender.hasPermission("orbitchat.announce.manage")) {
            return List.of();
        }
        if (string2.equals("anuncios") && stringArray.length == 1) {
            return List.of("ajuda", "status", "listar", "testar", "transmitir", "ativar", "criar", "editar", "linha", "removerlinha", "espacamento", "escopo", "ordem", "url", "automaticos", "intervalo", "rotacao", "painel", "recarregar");
        }
        if (string2.equals("anuncios") && stringArray.length == 2 && Set.of("testar", "teste", "transmitir", "ativar", "editar").contains(stringArray[0].toLowerCase(Locale.ROOT))) {
            return new ArrayList<String>(this.templateIds());
        }
        if (string2.equals("anuncios") && stringArray.length == 2 && Set.of("automaticos", "ativar").contains(stringArray[0].toLowerCase(Locale.ROOT))) {
            return List.of("on", "off");
        }
        if (string2.equals("anuncios") && stringArray.length == 2 && stringArray[0].equalsIgnoreCase("rotacao")) {
            return List.of("sequencial", "aleatoria");
        }
        if (string2.equals("anuncios") && stringArray.length == 2 && stringArray[0].equalsIgnoreCase("url")) {
            return List.of("loja", "discord");
        }
        if (string2.equals("anuncios") && stringArray.length == 3 && stringArray[0].equalsIgnoreCase("editar")) {
            return List.of("cabecalho", "titulo", "1", "2", "3", "4");
        }
        return List.of();
    }

    private record Presence(String group, String mode, UUID world, double x, double y, double z) {
    }
}
