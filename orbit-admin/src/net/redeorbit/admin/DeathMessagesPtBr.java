package net.redeorbit.admin;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.translation.GlobalTranslator;
import net.kyori.adventure.translation.TranslationStore;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.Locale;
import java.util.Properties;

/**
 * Mensagem de morte sempre em português. O jogo manda a mensagem como componente traduzível e cada cliente a mostra no
 * próprio idioma; aqui ela já sai renderizada em pt-BR (mensagem, nomes de mobs e itens sem nome próprio).
 * As traduções vêm de traducoes-ptbr.properties, gerado por tools/gerar-traducoes-mortes.mjs.
 * Chave que não estiver no arquivo continua traduzível e o cliente mostra no idioma dele.
 */
final class DeathMessagesPtBr implements Listener {
    private static final Locale PT_BR = Locale.of("pt", "BR");
    private final boolean ready;

    DeathMessagesPtBr(JavaPlugin plugin) {
        boolean loaded = false;
        try (InputStream in = plugin.getResource("traducoes-ptbr.properties")) {
            if (in == null) {
                plugin.getLogger().warning("traducoes-ptbr.properties ausente; mensagens de morte ficam no idioma do cliente.");
            } else {
                Properties values = new Properties();
                values.load(new InputStreamReader(in, StandardCharsets.UTF_8));
                TranslationStore.StringBased<MessageFormat> store = TranslationStore.messageFormat(Key.key("orbit", "mortes_ptbr"));
                for (String key : values.stringPropertyNames()) store.register(key, PT_BR, new MessageFormat(values.getProperty(key), PT_BR));
                GlobalTranslator.translator().addSource(store);
                loaded = true;
            }
        } catch (Exception error) {
            plugin.getLogger().warning("Não foi possível carregar as mensagens de morte em português: " + error.getMessage());
        }
        ready = loaded;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent event) {
        Component message = event.deathMessage();
        if (!ready || message == null) return;
        event.deathMessage(GlobalTranslator.render(message, PT_BR));
    }
}
