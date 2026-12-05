/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.bukkit.configuration.file.YamlConfiguration
 */
package net.redeorbit.admin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import net.redeorbit.admin.OrbitAdmin;
import org.bukkit.configuration.file.YamlConfiguration;

final class RankingHolograms {
    private RankingHolograms() {
    }

    static boolean seed(OrbitAdmin orbitAdmin) {
        File file = orbitAdmin.getDataFolder().getParentFile();
        File file2 = new File(file, "FancyHolograms");
        File file3 = new File(file2, "holograms.yml");
        if (!file2.isDirectory() || !file3.isFile()) {
            return false;
        }
        YamlConfiguration yamlConfiguration = YamlConfiguration.loadConfiguration((File)file3);
        boolean bl = false;
        bl |= RankingHolograms.addBoard(yamlConfiguration, "orbit_ranking_abates", "kills", "ABATES");
        bl |= RankingHolograms.addBoard(yamlConfiguration, "orbit_ranking_kd", "kd", "MAIOR KD");
        if (!(bl |= RankingHolograms.addBoard(yamlConfiguration, "orbit_ranking_streak", "streak", "MAIOR STREAK"))) {
            return false;
        }
        try {
            yamlConfiguration.save(file3);
            orbitAdmin.getLogger().info("Hologramas de ranking do RandomKits preparados no FancyHolograms.");
            return true;
        }
        catch (IOException iOException) {
            orbitAdmin.getLogger().severe("Falha preparando hologramas de ranking: " + iOException.getMessage());
            return false;
        }
    }

    private static boolean addBoard(YamlConfiguration yamlConfiguration, String string, String string2, String string3) {
        String string4 = "holograms." + string;
        if (yamlConfiguration.contains(string4)) {
            return false;
        }
        yamlConfiguration.set(string4 + ".type", (Object)"TEXT");
        yamlConfiguration.set(string4 + ".location.world", (Object)"randomkits");
        yamlConfiguration.set(string4 + ".location.x", (Object)0.0);
        yamlConfiguration.set(string4 + ".location.y", (Object)80.0);
        yamlConfiguration.set(string4 + ".location.z", (Object)0.0);
        yamlConfiguration.set(string4 + ".location.yaw", (Object)0.0);
        yamlConfiguration.set(string4 + ".location.pitch", (Object)0.0);
        yamlConfiguration.set(string4 + ".visibility_distance", (Object)80);
        yamlConfiguration.set(string4 + ".visibility", (Object)"ALL");
        yamlConfiguration.set(string4 + ".persistent", (Object)true);
        yamlConfiguration.set(string4 + ".scale_x", (Object)1.0);
        yamlConfiguration.set(string4 + ".scale_y", (Object)1.0);
        yamlConfiguration.set(string4 + ".scale_z", (Object)1.0);
        yamlConfiguration.set(string4 + ".translation_x", (Object)0.0);
        yamlConfiguration.set(string4 + ".translation_y", (Object)0.0);
        yamlConfiguration.set(string4 + ".translation_z", (Object)0.0);
        yamlConfiguration.set(string4 + ".shadow_radius", (Object)0.0);
        yamlConfiguration.set(string4 + ".shadow_strength", (Object)1.0);
        ArrayList<Object> arrayList = new ArrayList<Object>();
        arrayList.add("<#B273FF><bold>\u2726 " + string3 + " \u2726</bold></#B273FF>");
        arrayList.add("<gray>Posi\u00e7\u00e3o \u00b7 Jogador \u00b7 Quantidade</gray>");
        for (int i = 1; i <= 10; ++i) {
            arrayList.add("<light_purple>" + i + "\u00ba</light_purple> %orbit_rank_" + string2 + "_prefix_" + i + "%%orbit_rank_" + string2 + "_name_" + i + "% <dark_gray>|</dark_gray> <white>%orbit_rank_" + string2 + "_value_" + i + "%</white>");
        }
        yamlConfiguration.set(string4 + ".text", arrayList);
        yamlConfiguration.set(string4 + ".text_shadow", (Object)true);
        yamlConfiguration.set(string4 + ".see_through", (Object)false);
        yamlConfiguration.set(string4 + ".text_alignment", (Object)"center");
        yamlConfiguration.set(string4 + ".update_text_interval", (Object)100);
        yamlConfiguration.set(string4 + ".background", (Object)"transparent");
        yamlConfiguration.set(string4 + ".billboard", (Object)"fixed");
        return true;
    }
}

