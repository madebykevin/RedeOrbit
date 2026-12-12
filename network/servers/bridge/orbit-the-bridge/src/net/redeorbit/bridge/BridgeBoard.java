package net.redeorbit.bridge;

import net.kyori.adventure.text.format.NamedTextColor;
import net.redeorbit.board.TopBar;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.List;

/** Ponte com o OrbitBoard. Isolada para só carregar quando o plugin existe (softdepend). */
final class BridgeBoard {
    private BridgeBoard() { }

    static boolean available() { return Bukkit.getPluginManager().isPluginEnabled("OrbitBoard"); }

    /** Cria o placar na primeira chamada e o atualiza nas seguintes. Retorna o objeto para guardar na partida. */
    static Object update(Object existing, List<Player> viewers, List<Player> red, List<Player> blue, int redScore, int blueScore, double progress) {
        TopBar bar = existing instanceof TopBar t ? t : new TopBar();
        for (Player viewer : viewers) bar.show(viewer);
        bar.update(new TopBar.Side("VERMELHO", NamedTextColor.RED, redScore, red), new TopBar.Side("AZUL", NamedTextColor.BLUE, blueScore, blue), progress);
        return bar;
    }

    static void close(Object board) { if (board instanceof TopBar bar) bar.close(); }
}
