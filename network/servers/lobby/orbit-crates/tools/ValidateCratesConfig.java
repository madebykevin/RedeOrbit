import java.io.File;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

public final class ValidateCratesConfig {
    public static void main(String[] args) {
        YamlConfiguration config = YamlConfiguration.loadConfiguration(new File(args[0]));
        ConfigurationSection rewards = config.getConfigurationSection("crates.sazonal.rewards");
        if (rewards == null) throw new IllegalStateException("crates.sazonal.rewards ausente ou YAML inválido");
        List<String> invalid = new ArrayList<>();
        for (String id : rewards.getKeys(false)) {
            checkMaterial(rewards.getString(id + ".material"), "sazonal." + id, invalid);
            ConfigurationSection bundle = rewards.getConfigurationSection(id + ".items");
            if (bundle != null) for (String part : bundle.getKeys(false)) {
                checkMaterial(bundle.getString(part + ".material"), "sazonal." + id + "." + part, invalid);
            }
        }
        if (rewards.getKeys(false).size() != 40) invalid.add("catálogo sazonal tem " + rewards.getKeys(false).size() + " recompensas, esperado: 40");
        if (!invalid.isEmpty()) throw new IllegalStateException(String.join("\n", invalid));
        System.out.println("YAML válido; 40 recompensas sazonais e materiais reconhecidos.");
    }

    private static void checkMaterial(String name, String location, List<String> invalid) {
        if (name == null || Material.matchMaterial(name) == null) invalid.add(location + " usa material inválido: " + name);
    }
}
