package net.redeorbit.board;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Placar de topo de dois lados (ex.: VERMELHO x AZUL), com as cabeças dos jogadores de cada lado.
 * Usa a barra de chefe do cliente: o fundo escuro translúcido/blur depende do resource pack do servidor.
 */
public final class TopBar {
    /** Um lado do placar: nome, cor, pontos e os jogadores cujas cabeças aparecem. */
    public record Side(String name, TextColor color, int score, List<Player> players) { }

    private final BossBar bar = BossBar.bossBar(Component.empty(), 0f, BossBar.Color.PURPLE, BossBar.Overlay.PROGRESS);
    private final List<Player> viewers = new ArrayList<>();

    public void show(Player player) {
        if (!viewers.contains(player)) { viewers.add(player); player.showBossBar(bar); }
    }

    public void hide(Player player) {
        if (viewers.remove(player)) player.hideBossBar(bar);
    }

    public void close() {
        for (Player player : new ArrayList<>(viewers)) player.hideBossBar(bar);
        viewers.clear();
    }

    public void update(Side left, Side right, double progress) {
        bar.name(side(left, false).append(Component.text("   ")).append(side(right, true)));
        bar.progress((float) Math.max(0.0, Math.min(1.0, progress)));
    }

    private static Component side(Side side, boolean rightSide) {
        Component heads = Heads.row(side.players());
        Component name = Component.text(side.name(), side.color(), TextDecoration.BOLD);
        Component score = Component.text(" " + side.score() + " ", NamedTextColor.WHITE, TextDecoration.BOLD);
        return rightSide ? score.append(name).append(Component.text(" ")).append(heads)
                : heads.append(name).append(score);
    }
}
