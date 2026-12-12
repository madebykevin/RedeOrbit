package net.redeorbit.velocity;

import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.command.CommandExecuteEvent;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.slf4j.Logger;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.HashMap;
import java.util.concurrent.TimeUnit;

public final class OrbitProxyCommands {
    private final ProxyServer proxy;
    private final Logger logger;
    private final RestReminder rest;
    private final MinecraftChannelIdentifier bridgeChannel = MinecraftChannelIdentifier.create("orbit", "bridge");
    private final MinecraftChannelIdentifier bridgeCommandChannel = MinecraftChannelIdentifier.create("orbit", "bridge-command");
    private final MinecraftChannelIdentifier dialogCommandChannel = MinecraftChannelIdentifier.create("orbit", "dialog-command");
    private final MinecraftChannelIdentifier bridgeStateChannel = MinecraftChannelIdentifier.create("orbit", "bridge-state");
    private final Map<UUID, String> bridgeStates = new HashMap<>();
    private final Map<UUID, String> pendingServerTargets = new HashMap<>();

    @Inject
    public OrbitProxyCommands(ProxyServer proxy, Logger logger, @DataDirectory java.nio.file.Path dataDirectory) {
        this.proxy = proxy;
        this.logger = logger;
        this.rest = new RestReminder(this, proxy, logger, dataDirectory);
    }

    @Subscribe
    public void onProxyInitialization(ProxyInitializeEvent event) {
        CommandManager commands = proxy.getCommandManager();
        proxy.getChannelRegistrar().register(bridgeChannel);
        proxy.getChannelRegistrar().register(bridgeCommandChannel);
        proxy.getChannelRegistrar().register(dialogCommandChannel);
        proxy.getChannelRegistrar().register(bridgeStateChannel);
        Map<String, String> routes = Map.of(
                "lobby", "lobby",
                "hub", "lobby",
                "smp", "smp",
                "random-kits", "randomkits",
                "randomkits", "randomkits",
                "bridge", "bridge",
                "criativo", "creative",
                "creative", "creative"
        );
        for (Map.Entry<String, String> route : routes.entrySet()) {
            commands.register(commands.metaBuilder(route.getKey()).plugin(this).build(), new RouteCommand(route.getValue()));
        }
        logger.info("Comandos de conexão Orbit registrados: {}", routes.keySet());
        rest.start();
    }

    @Subscribe
    public void onBridgeState(PluginMessageEvent event) {
        if (!bridgeStateChannel.equals(event.getIdentifier()) || !(event.getSource() instanceof ServerConnection connection)) return;
        try (DataInputStream input = new DataInputStream(event.dataAsInputStream())) {
            String state = input.readUTF();
            bridgeStates.put(connection.getPlayer().getUniqueId(), state);
            if ("CLEAR".equals(state)) pendingServerTargets.remove(connection.getPlayer().getUniqueId());
            event.setResult(PluginMessageEvent.ForwardResult.handled());
        } catch (IOException ignored) { }
    }

    @Subscribe
    public void onCommand(CommandExecuteEvent event) {
        if (!(event.getCommandSource() instanceof Player player)) return;
        String raw = event.getCommand().trim();
        if (raw.isBlank()) return;
        String[] parts = raw.split("\\s+");
        String label = parts[0].toLowerCase(java.util.Locale.ROOT);
        String state = bridgeStates.get(player.getUniqueId());
        if ("LOCKED".equals(state) && isExitCommand(label)) {
            event.setResult(CommandExecuteEvent.CommandResult.denied());
            player.sendMessage(Component.text("A fila está fechada: a partida está iniciando.", NamedTextColor.RED));
            return;
        }
        if (!"MATCH".equals(state) || !label.equals("server")) return;
        if (parts.length >= 2 && parts[1].equalsIgnoreCase("cancelar")) {
            pendingServerTargets.remove(player.getUniqueId());
            event.setResult(CommandExecuteEvent.CommandResult.denied());
            player.sendMessage(Component.text("Saída cancelada. Continue na partida.", NamedTextColor.YELLOW));
            return;
        }
        if (parts.length >= 2 && parts[1].equalsIgnoreCase("confirmar")) {
            String target = pendingServerTargets.remove(player.getUniqueId());
            RegisteredServer server = target == null ? null : proxy.getServer(target).orElse(null);
            if (server == null) {
                event.setResult(CommandExecuteEvent.CommandResult.denied());
                player.sendMessage(Component.text("Nenhum servidor aguardando confirmação.", NamedTextColor.YELLOW));
                return;
            }
            event.setResult(CommandExecuteEvent.CommandResult.denied());
            sendBridgeCommand(player, "bridge desistir");
            proxy.getScheduler().buildTask(this, () -> player.createConnectionRequest(server).connect())
                    .delay(200, TimeUnit.MILLISECONDS).schedule();
            return;
        }
        if (parts.length >= 2) {
            String target = parts[1].toLowerCase(java.util.Locale.ROOT);
            if (proxy.getServer(target).isEmpty()) return;
            pendingServerTargets.put(player.getUniqueId(), target);
            event.setResult(CommandExecuteEvent.CommandResult.denied());
            player.sendMessage(Component.text("Você está em uma partida. Sair contará como derrota.", NamedTextColor.RED));
            player.sendMessage(Component.text("Digite /server confirmar ou /server cancelar.", NamedTextColor.YELLOW));
        }
    }

    private boolean isExitCommand(String label) {
        return label.equals("lobby") || label.equals("hub") || label.equals("smp")
                || label.equals("random-kits") || label.equals("randomkits")
                || label.equals("creative") || label.equals("criativo") || label.equals("server");
    }

    private void sendBridgeCommand(Player player, String command) {
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream(); DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeUTF(command);
            boolean sent = player.getCurrentServer()
                    .map(connection -> connection.sendPluginMessage(bridgeCommandChannel, bytes.toByteArray()))
                    .orElse(false);
            logger.info("Comando Bridge encaminhado para {}: {} (enviado={})", player.getUsername(), command, sent);
        } catch (IOException ignored) { }
    }

    private final class RouteCommand implements SimpleCommand {
        private final String target;

        private RouteCommand(String target) { this.target = target; }

        @Override
        public void execute(Invocation invocation) {
            CommandSource source = invocation.source();
            if (!(source instanceof Player player)) {
                source.sendMessage(Component.text("Comando disponível somente para jogadores."));
                return;
            }
            Optional<RegisteredServer> server = proxy.getServer(target);
            if (server.isEmpty()) {
                player.sendMessage(Component.text("Servidor " + target + " não está configurado no proxy."));
                return;
            }
            String[] args = invocation.arguments();
            if (target.equals("bridge") && args.length == 0) {
                sendBridgeSelector(player);
                return;
            }
            String command = normalizeBridgeCommand(args);
            logger.info("Comando /{} recebido de {}: destino={}, argumentos={}",
                    routeLabel(invocation), player.getUsername(), target, command);
            boolean alreadyOnTarget = player.getCurrentServer()
                    .map(connection -> connection.getServerInfo().getName().equalsIgnoreCase(target))
                    .orElse(false);
            if (alreadyOnTarget && target.equals("bridge")) {
                if (isBridgeAdminCommand(args)) {
                    player.sendMessage(Component.text(
                            "Configuração do Bridge: use /bridgeadmin " + String.join(" ", args),
                            NamedTextColor.YELLOW
                    ));
                    return;
                }
                sendBridgeCommand(player, command);
                return;
            }
            player.sendMessage(Component.text(
                    "Você esta na fila de teleporte. Aguarde alguns segundos...",
                    NamedTextColor.YELLOW
            ));
            String origin = player.getCurrentServer().map(connection -> connection.getServerInfo().getName()).orElse("lobby");
            player.createConnectionRequest(server.get()).connect().thenAccept(result -> {
                if (!result.isSuccessful()) player.sendMessage(Component.text("Não foi possível conectar ao servidor " + target + "."));
                else if (target.equals("bridge")) {
                    try (java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream(); java.io.DataOutputStream out = new java.io.DataOutputStream(bytes)) {
                        out.writeUTF(origin);
                        player.sendPluginMessage(bridgeChannel, bytes.toByteArray());
                    } catch (java.io.IOException ignored) { }
                    if (args.length > 0) {
                        proxy.getScheduler().buildTask(OrbitProxyCommands.this,
                                () -> sendBridgeCommand(player, command))
                                .delay(100, TimeUnit.MILLISECONDS).schedule();
                    }
                }
            });
        }

        private String routeLabel(Invocation invocation) {
            return invocation.alias().isBlank() ? target : invocation.alias();
        }

        private boolean isBridgeAdminCommand(String[] args) {
            return args.length > 0 && (args[0].equalsIgnoreCase("arena")
                    || args[0].equalsIgnoreCase("espera")
                    || args[0].equalsIgnoreCase("waiting")
                    || args[0].equalsIgnoreCase("status"));
        }

        private void sendBridgeCommand(Player player, String command) {
            try (ByteArrayOutputStream bytes = new ByteArrayOutputStream(); DataOutputStream out = new DataOutputStream(bytes)) {
                out.writeUTF(command);
                boolean sent = player.getCurrentServer()
                        .map(connection -> connection.sendPluginMessage(bridgeCommandChannel, bytes.toByteArray()))
                        .orElse(false);
                logger.info("Comando Bridge encaminhado para {}: {} (enviado={})", player.getUsername(), command, sent);
            } catch (IOException ignored) { }
        }

        private void sendBridgeSelector(Player player) {
            try (ByteArrayOutputStream bytes = new ByteArrayOutputStream(); DataOutputStream out = new DataOutputStream(bytes)) {
                out.writeUTF("open-bridge-selector");
                boolean sent = player.getCurrentServer()
                        .map(connection -> connection.sendPluginMessage(dialogCommandChannel, bytes.toByteArray()))
                        .orElse(false);
                logger.info("Seletor Bridge solicitado por {} (enviado={})", player.getUsername(), sent);
                if (!sent) player.sendMessage(Component.text("O seletor do The Bridge ainda está carregando. Tente novamente.", NamedTextColor.YELLOW));
            } catch (IOException ignored) { }
        }

        private String normalizeBridgeCommand(String[] args) {
            if (args.length == 1 && (args[0].equalsIgnoreCase("solo") || args[0].equalsIgnoreCase("1v1"))) {
                return "bridge fila 1v1";
            }
            if (args.length == 1 && (args[0].equalsIgnoreCase("duo") || args[0].equalsIgnoreCase("2v2"))) {
                return "bridge fila 2v2";
            }
            return "bridge" + (args.length == 0 ? "" : " " + String.join(" ", args));
        }
    }
}
