package net.redeorbit.migration;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

public final class OfflineIdentityMigration extends JavaPlugin {
    private record Identity(String name, String oldId, String newId) {}
    private static final List<Identity> IDENTITIES = List.of(
        new Identity("Crownlez", "b8e2aac4-fe6a-41a1-9a0c-028c3b374e3b", "19bcb424-3df2-3fe3-a870-03cd251e3391"),
        new Identity("Drayzxc", "ea65965a-3bdc-495a-93fc-d7c859ff76f2", "3d63f558-0ef8-3972-9d9e-f4aa33c79d4a")
    );

    @Override public void onEnable() {
        Path marker = getDataFolder().toPath().resolve("migration-complete");
        if (Files.exists(marker)) return;
        try {
            Path players = Bukkit.getWorlds().getFirst().getWorldFolder().toPath().resolve("players");
            for (String folder : List.of("data", "stats", "advancements")) {
                Path dir = players.resolve(folder);
                for (Identity id : IDENTITIES) {
                    String extension = folder.equals("data") ? ".dat" : ".json";
                    copyIfPresent(dir.resolve(id.oldId + extension), dir.resolve(id.newId + extension));
                    if (folder.equals("data")) copyIfPresent(dir.resolve(id.oldId + ".dat_old"), dir.resolve(id.newId + ".dat_old"));
                }
            }
            Bukkit.getLogger().info("[OrbitIdentityMigration] Dados de inventário, estatísticas e progresso copiados para UUIDs offline.");
        } catch (Exception ex) {
            getLogger().severe("Falha ao preservar dados de jogador: " + ex.getMessage());
            return;
        }
        if (Bukkit.getPluginManager().getPlugin("LuckPerms") == null) {
            getLogger().severe("LuckPerms não carregou; migração de cargos ainda pendente.");
            return;
        }
        boolean ok = true;
        for (Identity id : IDENTITIES) {
            boolean accepted = Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "lp user " + id.oldId + " clone " + id.newId);
            if (!accepted) { getLogger().severe("LuckPerms não aceitou a cópia dos dados de " + id.name + "."); ok = false; }
        }
        if (ok) {
            try { Files.createDirectories(getDataFolder().toPath()); Files.writeString(marker, "UUID offline migration completed\n", java.nio.charset.StandardCharsets.UTF_8); }
            catch (Exception ex) { getLogger().severe("Migração feita, mas não marcou conclusão: " + ex.getMessage()); }
        }
    }

    private static void copyIfPresent(Path source, Path target) throws Exception {
        if (Files.exists(source) && !Files.exists(target)) {
            Files.createDirectories(target.getParent());
            Files.copy(source, target, StandardCopyOption.COPY_ATTRIBUTES);
        }
    }
}
