package net.redeorbit.admin;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Seeds missing FancyHolograms text boards before FancyHolograms loads its data. */
final class RankingHolograms {
    private RankingHolograms() {}

    static boolean seed(OrbitAdmin plugin) {
        File pluginsFolder = plugin.getDataFolder().getParentFile();
        File hologramsFolder = new File(pluginsFolder, "FancyHolograms");
        File file = new File(hologramsFolder, "holograms.yml");
        if (!hologramsFolder.isDirectory() || !file.isFile()) return false;

        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        boolean changed = false;
        changed |= addBoard(yaml, "orbit_ranking_abates", "kills", "ABATES");
        changed |= addBoard(yaml, "orbit_ranking_kd", "kd", "MAIOR KD");
        changed |= addBoard(yaml, "orbit_ranking_streak", "streak", "MAIOR STREAK");
        if (!changed) return false;
        try {
            yaml.save(file);
            plugin.getLogger().info("Hologramas de ranking do RandomKits preparados no FancyHolograms.");
            return true;
        } catch (IOException exception) {
            plugin.getLogger().severe("Falha preparando hologramas de ranking: " + exception.getMessage());
            return false;
        }
    }

    private static boolean addBoard(YamlConfiguration yaml, String id, String kind, String title) {
        String root = "holograms." + id;
        if (yaml.contains(root)) return false;
        yaml.set(root + ".type", "TEXT");
        yaml.set(root + ".location.world", "randomkits");
        yaml.set(root + ".location.x", 0.0);
        yaml.set(root + ".location.y", 80.0);
        yaml.set(root + ".location.z", 0.0);
        yaml.set(root + ".location.yaw", 0.0);
        yaml.set(root + ".location.pitch", 0.0);
        yaml.set(root + ".visibility_distance", 80);
        yaml.set(root + ".visibility", "ALL");
        yaml.set(root + ".persistent", true);
        yaml.set(root + ".scale_x", 1.0);
        yaml.set(root + ".scale_y", 1.0);
        yaml.set(root + ".scale_z", 1.0);
        yaml.set(root + ".translation_x", 0.0);
        yaml.set(root + ".translation_y", 0.0);
        yaml.set(root + ".translation_z", 0.0);
        yaml.set(root + ".shadow_radius", 0.0);
        yaml.set(root + ".shadow_strength", 1.0);
        List<String> lines = new ArrayList<>();
        lines.add("<#B273FF><bold>✦ " + title + " ✦</bold></#B273FF>");
        lines.add("<gray>Posição · Jogador · Quantidade</gray>");
        for (int position = 1; position <= 10; position++) {
            lines.add("<light_purple>" + position + "º</light_purple> %orbit_rank_" + kind + "_prefix_" + position
                    + "%%orbit_rank_" + kind + "_name_" + position + "% <dark_gray>|</dark_gray> <white>%orbit_rank_"
                    + kind + "_value_" + position + "%</white>");
        }
        yaml.set(root + ".text", lines);
        yaml.set(root + ".text_shadow", true);
        yaml.set(root + ".see_through", false);
        yaml.set(root + ".text_alignment", "center");
        yaml.set(root + ".update_text_interval", 100);
        yaml.set(root + ".background", "transparent");
        yaml.set(root + ".billboard", "fixed");
        return true;
    }
}
