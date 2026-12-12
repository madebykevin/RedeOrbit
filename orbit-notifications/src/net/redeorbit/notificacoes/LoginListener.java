package net.redeorbit.notificacoes;

import fr.xephi.authme.events.LoginEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

/** Fica em classe própria para o plugin carregar mesmo sem o AuthMe. */
final class LoginListener implements Listener {
    private final OrbitNotificacoes plugin;

    LoginListener(OrbitNotificacoes plugin) { this.plugin = plugin; }

    @EventHandler
    public void aoAutenticar(LoginEvent e) { plugin.boasVindas(e.getPlayer()); }
}
