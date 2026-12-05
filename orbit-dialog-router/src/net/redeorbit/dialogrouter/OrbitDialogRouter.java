package net.redeorbit.dialogrouter;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;

public final class OrbitDialogRouter extends JavaPlugin {
    private static final String CHANNEL = "orbit:dialog-command";

    @Override
    public void onEnable() {
        getServer().getMessenger().registerIncomingPluginChannel(this, CHANNEL, (channel, player, bytes) -> {
            if (!CHANNEL.equals(channel)) return;
            try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(bytes))) {
                String command = input.readUTF();
                if (!"open-bridge-selector".equals(command)) return;
                Bukkit.getScheduler().runTask(this, () -> {
                    if (Bukkit.getPluginManager().isPluginEnabled("DialogEngine")) {
                        // Use the Drawn command so every server opens the card-based selector.
                        Bukkit.dispatchCommand(player, "bridge-drawn");
                    } else {
                        player.sendMessage("§cO seletor do The Bridge está indisponível neste servidor.");
                    }
                });
            } catch (IOException ignored) {
                getLogger().warning("Mensagem inválida recebida no canal " + CHANNEL + ".");
            }
        });
        getLogger().info("OrbitDialogRouter ativo.");
    }

    @Override
    public void onDisable() {
        getServer().getMessenger().unregisterIncomingPluginChannel(this, CHANNEL);
    }
}
