package net.redeorbit.board;

import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Lista lateral com cabeça + texto por linha (ex.: "Jogador 1 - vivo"), pensada para modos como BedWars.
 * Cada espectador recebe seu próprio Scoreboard; o anterior é restaurado ao sair.
 */
public final class SideBoard {
    /** Linha: jogador cuja cabeça aparece (opcional) e o texto. */
    public record Row(Player head, Component text) { }

    private static final int MAX_ROWS = 15;
    private final Component title;
    private final Map<UUID, Scoreboard> previous = new HashMap<>();
    private final Map<UUID, Scoreboard> own = new HashMap<>();
    private List<Row> rows = List.of();

    public SideBoard(Component title) { this.title = title; }

    public void show(Player player) {
        if (own.containsKey(player.getUniqueId())) return;
        OrbitBoard.suspendTab(player, true);
        previous.put(player.getUniqueId(), player.getScoreboard());
        Scoreboard board = Bukkit.getScoreboardManager().getNewScoreboard();
        own.put(player.getUniqueId(), board);
        player.setScoreboard(board);
        draw(player);
    }

    public void hide(Player player) {
        Scoreboard old = previous.remove(player.getUniqueId());
        own.remove(player.getUniqueId());
        if (old != null && player.isOnline()) player.setScoreboard(old);
        OrbitBoard.suspendTab(player, false);
    }

    public void close() {
        for (UUID id : new ArrayList<>(own.keySet())) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) hide(player);
        }
        own.clear();
        previous.clear();
    }

    public void update(List<Row> newRows) {
        this.rows = List.copyOf(newRows);
        for (UUID id : own.keySet()) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) draw(player);
        }
    }

    private void draw(Player player) {
        Scoreboard board = own.get(player.getUniqueId());
        if (board == null) return;
        Objective old = board.getObjective("orbitboard");
        if (old != null) old.unregister();
        Objective objective = board.registerNewObjective("orbitboard", org.bukkit.scoreboard.Criteria.DUMMY, title);
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        objective.numberFormat(NumberFormat.blank());
        int count = Math.min(rows.size(), MAX_ROWS);
        for (int i = 0; i < count; i++) {
            Row row = rows.get(i);
            Component line = row.head() == null ? row.text() : Heads.of(row.head()).append(Component.text(" ")).append(row.text());
            String entry = "§" + Integer.toHexString(i) + "§r"; // entrada única e invisível por linha
            var score = objective.getScore(entry);
            score.setScore(count - i);
            score.customName(line);
            score.numberFormat(NumberFormat.blank());
        }
    }
}
