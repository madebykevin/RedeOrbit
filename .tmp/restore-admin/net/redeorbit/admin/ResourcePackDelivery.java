/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.kyori.adventure.text.Component
 *  net.kyori.adventure.text.format.NamedTextColor
 *  net.kyori.adventure.text.format.TextColor
 *  org.bukkit.entity.Player
 *  org.bukkit.plugin.java.JavaPlugin
 */
package net.redeorbit.admin;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

final class ResourcePackDelivery {
    private static final UUID PACK_ID = UUID.fromString("ec9a9bfd-96b8-4bcc-812d-69e3c183c2b9");
    private static final String PACK_URL = "http://26.28.234.184:25566/RedeOrbit-Tags.zip";
    private static final UUID CLOUD_PACK_ID = UUID.fromString("3c8d5f65-761b-4ceb-9e12-862ae051c5a3");
    private static final String CLOUD_PACK_URL = "http://26.28.234.184:25566/Orbit-Cloudless.zip";
    private static final Component PROMPT = Component.text((String)"Aceite o pacote de recursos da Rede Orbit para ver a identidade visual. Recusar desconecta.", (TextColor)NamedTextColor.LIGHT_PURPLE);
    private final JavaPlugin plugin;
    private final Path packFile;
    private final Path cloudPackFile;
    private HttpServer httpServer;
    private ExecutorService executor;
    private String sha1;
    private byte[] cloudSha1;
    private final Set<UUID> cloudPackActive = new HashSet<UUID>();

    ResourcePackDelivery(JavaPlugin javaPlugin) {
        this.plugin = javaPlugin;
        this.packFile = javaPlugin.getDataFolder().getAbsoluteFile().toPath().getParent().getParent().resolve("resource-pack/RedeOrbit-Tags.zip");
        this.cloudPackFile = javaPlugin.getDataFolder().getAbsoluteFile().toPath().getParent().getParent().resolve("resource-pack/Orbit-Cloudless.zip");
    }

    void start() {
        try {
            if (!Files.isRegularFile(this.packFile, new LinkOption[0])) {
                throw new IOException("Arquivo n\u00e3o encontrado: " + String.valueOf(this.packFile));
            }
            this.sha1 = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(Files.readAllBytes(this.packFile)));
            if (Files.isRegularFile(this.cloudPackFile, new LinkOption[0])) {
                this.cloudSha1 = MessageDigest.getInstance("SHA-1").digest(Files.readAllBytes(this.cloudPackFile));
            }
            this.httpServer = HttpServer.create(new InetSocketAddress("0.0.0.0", 25566), 0);
            this.httpServer.createContext("/RedeOrbit-Tags.zip", this::servePack);
            this.httpServer.createContext("/Orbit-Cloudless.zip", this::serveCloudPack);
            this.executor = Executors.newFixedThreadPool(2, runnable -> {
                Thread thread = new Thread(runnable, "Orbit-ResourcePack-HTTP");
                thread.setDaemon(true);
                return thread;
            });
            this.httpServer.setExecutor(this.executor);
            this.httpServer.start();
            this.plugin.getLogger().info("Resource pack dispon\u00edvel em http://26.28.234.184:25566/RedeOrbit-Tags.zip (SHA-1 " + this.sha1 + ")");
        }
        catch (Exception exception) {
            this.stop();
            this.plugin.getLogger().log(Level.SEVERE, "N\u00e3o foi poss\u00edvel iniciar o servidor HTTP do resource pack na porta 25566", exception);
        }
    }

    private void servePack(HttpExchange httpExchange) throws IOException {
        this.serveFile(httpExchange, "/RedeOrbit-Tags.zip", this.packFile);
    }

    private void serveCloudPack(HttpExchange httpExchange) throws IOException {
        this.serveFile(httpExchange, "/Orbit-Cloudless.zip", this.cloudPackFile);
    }

    private void serveFile(HttpExchange httpExchange, String string, Path path) throws IOException {
        block15: {
            if (!httpExchange.getRequestURI().getPath().equals(string) || !Files.isRegularFile(path, new LinkOption[0])) {
                httpExchange.sendResponseHeaders(404, -1L);
                httpExchange.close();
                return;
            }
            String string2 = httpExchange.getRequestMethod();
            if (!string2.equals("GET") && !string2.equals("HEAD")) {
                httpExchange.getResponseHeaders().set("Allow", "GET, HEAD");
                httpExchange.sendResponseHeaders(405, -1L);
                httpExchange.close();
                return;
            }
            long l = Files.size(path);
            httpExchange.getResponseHeaders().set("Content-Type", "application/zip");
            httpExchange.getResponseHeaders().set("Content-Length", Long.toString(l));
            httpExchange.getResponseHeaders().set("Cache-Control", "no-cache");
            httpExchange.sendResponseHeaders(200, string2.equals("HEAD") ? -1L : l);
            if (string2.equals("GET")) {
                try (InputStream inputStream = Files.newInputStream(path, new OpenOption[0]);
                     OutputStream outputStream = httpExchange.getResponseBody();){
                    inputStream.transferTo(outputStream);
                    break block15;
                }
            }
            httpExchange.close();
        }
    }

    void setClouds(Player player, boolean bl) {
        if (bl) {
            if (this.cloudPackActive.remove(player.getUniqueId())) {
                player.removeResourcePack(CLOUD_PACK_ID);
            }
            return;
        }
        if (this.cloudPackActive.contains(player.getUniqueId())) {
            return;
        }
        if (this.cloudSha1 == null) {
            this.plugin.getLogger().warning("Pacote Orbit-Cloudless.zip ausente; nuvens n\u00e3o podem ser ocultadas por mundo.");
            return;
        }
        try {
            player.addResourcePack(CLOUD_PACK_ID, CLOUD_PACK_URL, this.cloudSha1, "Ocultar nuvens neste mundo", false);
            this.cloudPackActive.add(player.getUniqueId());
        }
        catch (IllegalArgumentException illegalArgumentException) {
            this.plugin.getLogger().warning("Falha ao enviar pacote de nuvens para " + player.getName() + ": " + illegalArgumentException.getMessage());
        }
    }

    void playerQuit(Player player) {
        this.cloudPackActive.remove(player.getUniqueId());
    }

    void send(Player player) {
        if (this.sha1 == null) {
            player.sendMessage((Component)Component.text((String)"Pacote indispon\u00edvel. Avise a equipe.", (TextColor)NamedTextColor.RED));
            return;
        }
        try {
            player.setResourcePack(PACK_ID, PACK_URL, this.sha1, PROMPT, true);
        }
        catch (IllegalArgumentException illegalArgumentException) {
            this.plugin.getLogger().log(Level.WARNING, "Falha ao enviar resource pack para " + player.getName(), illegalArgumentException);
            player.sendMessage((Component)Component.text((String)"N\u00e3o foi poss\u00edvel solicitar o pacote. Tente novamente em instantes.", (TextColor)NamedTextColor.RED));
        }
    }

    void stop() {
        if (this.httpServer != null) {
            this.httpServer.stop(0);
            this.httpServer = null;
        }
        if (this.executor != null) {
            this.executor.shutdownNow();
            this.executor = null;
        }
    }
}

