package net.redeorbit.velocity;

import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.connection.PostLoginEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Aviso de qualidade de vida para a rede inteira: quem fica conectado por muito tempo seguido recebe um aviso na tela
 * para fazer uma pausa. O tempo conta desde o login e não zera ao trocar de servidor.
 * Configuração em {@code rest.properties} (pasta de dados do plugin). Comando de teste: /descanso [minutos].
 */
final class RestReminder {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final Object plugin;
    private final ProxyServer proxy;
    private final Logger logger;
    private final Path file;
    private final Map<UUID, Long> loginAt = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastWarning = new ConcurrentHashMap<>();
    private volatile boolean enabled = true;
    private volatile long afterMinutes = 90;
    private volatile long repeatMinutes = 60;

    RestReminder(Object plugin, ProxyServer proxy, Logger logger, Path dataDirectory) {
        this.plugin = plugin;
        this.proxy = proxy;
        this.logger = logger;
        this.file = dataDirectory.resolve("rest.properties");
    }

    void start() {
        load();
        long now = System.currentTimeMillis();
        for (Player p : proxy.getAllPlayers()) loginAt.put(p.getUniqueId(), now);
        proxy.getEventManager().register(plugin, this);
        proxy.getScheduler().buildTask(plugin, this::check).delay(1, TimeUnit.MINUTES).repeat(1, TimeUnit.MINUTES).schedule();
        var commands = proxy.getCommandManager();
        commands.register(commands.metaBuilder("descanso").aliases("pausa", "rest", "break").plugin(plugin).build(), new TestCommand());
        logger.info("Aviso de pausa ativo: {} min seguidos, repete a cada {} min (enabled={}).", afterMinutes, repeatMinutes, enabled);
    }

    private void load() {
        Properties props = new Properties();
        try {
            if (Files.isRegularFile(file)) {
                try (InputStream in = Files.newInputStream(file)) { props.load(in); }
            } else {
                Files.createDirectories(file.getParent());
                props.setProperty("enabled", "true");
                props.setProperty("minutes", "90");
                props.setProperty("repeat-minutes", "60");
                try (OutputStream out = Files.newOutputStream(file)) {
                    props.store(out, "Aviso de pausa: minutos seguidos conectado ate o primeiro aviso e intervalo entre avisos.");
                }
            }
        } catch (IOException e) { logger.warn("Não consegui ler rest.properties; usando os padrões.", e); }
        enabled = Boolean.parseBoolean(props.getProperty("enabled", "true"));
        afterMinutes = number(props.getProperty("minutes"), 90);
        repeatMinutes = number(props.getProperty("repeat-minutes"), 60);
    }

    private static long number(String text, long fallback) {
        try { return Math.max(1, Long.parseLong(text.trim())); } catch (RuntimeException e) { return fallback; }
    }

    @Subscribe
    public void onLogin(PostLoginEvent event) {
        loginAt.put(event.getPlayer().getUniqueId(), System.currentTimeMillis());
        lastWarning.remove(event.getPlayer().getUniqueId());
    }

    @Subscribe
    public void onDisconnect(DisconnectEvent event) {
        loginAt.remove(event.getPlayer().getUniqueId());
        lastWarning.remove(event.getPlayer().getUniqueId());
    }

    private void check() {
        if (!enabled) return;
        long after = afterMinutes * 60_000L, every = repeatMinutes * 60_000L, now = System.currentTimeMillis();
        for (Player p : proxy.getAllPlayers()) {
            UUID id = p.getUniqueId();
            Long since = loginAt.get(id);
            if (since == null || now - since < after) continue;
            Long last = lastWarning.get(id);
            if (last != null && now - last < every) continue;
            lastWarning.put(id, now);
            warn(p, (now - since) / 1000);
        }
    }

    static String duration(long seconds) {
        long hours = seconds / 3600, minutes = (seconds % 3600) / 60;
        return hours > 0 ? hours + "h " + minutes + "min" : minutes + " min";
    }

    void warn(Player p, long seconds) {
        p.showTitle(Title.title(MM.deserialize("<yellow><bold>⏰ HORA DE UMA PAUSA"),
                MM.deserialize("<gray>Você está jogando há <white>" + duration(seconds)),
                Title.Times.times(Duration.ofMillis(400), Duration.ofSeconds(6), Duration.ofMillis(800))));
        p.sendMessage(MM.deserialize("<dark_gray>▪ <yellow>Cuide de você: <gray>beba água, alongue o corpo e descanse os olhos por alguns minutos."));
        p.sendMessage(MM.deserialize("<dark_gray>▪ <gray>A Rede Orbit continua aqui quando você voltar."));
        p.playSound(Sound.sound(Key.key("block.note_block.chime"), Sound.Source.MASTER, 1f, 1f));
    }

    /** /descanso [minutos]: mostra o aviso para quem digitou (teste). */
    private final class TestCommand implements SimpleCommand {
        @Override
        public void execute(Invocation invocation) {
            CommandSource source = invocation.source();
            if (!(source instanceof Player p)) { source.sendMessage(Component.text("Comando disponível somente para jogadores.")); return; }
            long minutes = 90;
            String[] args = invocation.arguments();
            if (args.length > 0) {
                try { minutes = Math.max(1, Math.min(1440, Long.parseLong(args[0]))); }
                catch (NumberFormatException e) { p.sendMessage(MM.deserialize("<red>Use: /descanso [minutos]")); return; }
            }
            warn(p, minutes * 60);
        }

        @Override public boolean hasPermission(Invocation invocation) { return invocation.source().hasPermission("orbit.descanso.testar"); }
        @Override public List<String> suggest(Invocation invocation) { return List.of(); }
    }
}
