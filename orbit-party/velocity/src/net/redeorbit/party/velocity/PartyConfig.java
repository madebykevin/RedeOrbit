package net.redeorbit.party.velocity;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** Configuração única e global (não existe configuração de Party por modo). */
public final class PartyConfig {
    public static final String DEFAULT_FILE = """
            # Orbit Party - configuração global da rede. Reinicie o Velocity ou use /partyadmin reload.
            enabled=true
            maximum-members=4
            invite.expiration-seconds=60
            invite.cooldown-seconds=5
            permissions.members-can-invite=true
            permissions.members-can-start-queues=true
            # Tempo que um jogador desconectado continua na Party antes de ser removido.
            offline.grace-seconds=300
            teleport.enabled=true
            teleport.request-expiration-seconds=60
            teleport.allow-cross-server-meeting=true
            chat.rate-limit-millis=700
            chat.max-length=256
            # Regras de modos competitivos: bloquear o chat da Party de quem está em partida.
            chat.block-while-in-match=false
            chat.deliver-to-players-in-match=true
            gather.request-expiration-seconds=30
            queue.confirm-seconds=20
            queue.arrival-timeout-seconds=20
            # Servidores que não aceitam transferência por Party (manutenção). Separados por vírgula.
            follow.blocked-servers=
            # Servidores onde ninguém pode ser alvo de teleporte/seguir (ex.: arenas de partida).
            follow.match-servers=bridge
            # Modalidades de fila: servidor:modo:fila=vagas
            queue.modes=bridge:bridge:1v1=2,bridge:bridge:2v2=4
            hud.default=ON
            """;

    public record Mode(String server, String mode, String queue, int needed) {
        public String label() { return mode + " " + queue; }
    }

    private final Properties props = new Properties();

    public static PartyConfig load(Path file) throws IOException {
        if (!Files.exists(file)) {
            Files.createDirectories(file.getParent());
            Files.writeString(file, DEFAULT_FILE, StandardCharsets.UTF_8);
        }
        PartyConfig cfg = new PartyConfig();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) { cfg.props.load(reader); }
        return cfg;
    }

    public static PartyConfig defaults() {
        PartyConfig cfg = new PartyConfig();
        try { cfg.props.load(new java.io.StringReader(DEFAULT_FILE)); } catch (IOException ignored) { }
        return cfg;
    }

    private String str(String key, String fallback) { return props.getProperty(key, fallback).trim(); }
    private int integer(String key, int fallback) { try { return Integer.parseInt(str(key, String.valueOf(fallback))); } catch (NumberFormatException e) { return fallback; } }
    private boolean bool(String key, boolean fallback) { return Boolean.parseBoolean(str(key, String.valueOf(fallback))); }

    public boolean enabled() { return bool("enabled", true); }
    public int maxMembers() { return Math.max(2, Math.min(4, integer("maximum-members", 4))); }
    public boolean membersCanStartQueues() { return bool("permissions.members-can-start-queues", true); }
    public boolean teleportEnabled() { return bool("teleport.enabled", true); }
    public boolean allowCrossServerMeeting() { return bool("teleport.allow-cross-server-meeting", true); }
    public long teleportExpirationMs() { return integer("teleport.request-expiration-seconds", 60) * 1000L; }
    public long chatRateLimitMs() { return integer("chat.rate-limit-millis", 700); }
    public int chatMaxLength() { return Math.max(16, integer("chat.max-length", 256)); }
    public boolean chatBlockInMatch() { return bool("chat.block-while-in-match", false); }
    public boolean chatDeliverInMatch() { return bool("chat.deliver-to-players-in-match", true); }
    public long gatherExpirationMs() { return integer("gather.request-expiration-seconds", 30) * 1000L; }
    public long queueConfirmMs() { return integer("queue.confirm-seconds", 20) * 1000L; }
    public long arrivalTimeoutMs() { return integer("queue.arrival-timeout-seconds", 20) * 1000L; }
    public String hudDefault() { return str("hud.default", "ON").toUpperCase(java.util.Locale.ROOT); }

    public PartyService.Settings serviceSettings() {
        return new PartyService.Settings(maxMembers(), integer("invite.expiration-seconds", 60) * 1000L,
                integer("invite.cooldown-seconds", 5) * 1000L, bool("permissions.members-can-invite", true),
                integer("offline.grace-seconds", 300) * 1000L);
    }

    public List<String> list(String key) {
        List<String> out = new ArrayList<>();
        for (String s : str(key, "").split(",")) if (!s.isBlank()) out.add(s.trim().toLowerCase(java.util.Locale.ROOT));
        return out;
    }

    public List<Mode> modes() {
        List<Mode> out = new ArrayList<>();
        for (String entry : str("queue.modes", "").split(",")) {
            try {
                String[] eq = entry.trim().split("=");
                String[] parts = eq[0].split(":");
                out.add(new Mode(parts[0].trim().toLowerCase(java.util.Locale.ROOT), parts[1].trim().toLowerCase(java.util.Locale.ROOT),
                        parts[2].trim().toLowerCase(java.util.Locale.ROOT), Integer.parseInt(eq[1].trim())));
            } catch (RuntimeException ignored) { }
        }
        return out;
    }
}
