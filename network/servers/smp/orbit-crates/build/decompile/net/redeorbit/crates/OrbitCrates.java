/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.kyori.adventure.text.minimessage.MiniMessage
 *  org.bukkit.Bukkit
 *  org.bukkit.Material
 *  org.bukkit.NamespacedKey
 *  org.bukkit.Registry
 *  org.bukkit.command.Command
 *  org.bukkit.command.CommandExecutor
 *  org.bukkit.command.CommandSender
 *  org.bukkit.command.PluginCommand
 *  org.bukkit.command.TabCompleter
 *  org.bukkit.configuration.ConfigurationSection
 *  org.bukkit.enchantments.Enchantment
 *  org.bukkit.entity.Player
 *  org.bukkit.event.EventHandler
 *  org.bukkit.event.EventPriority
 *  org.bukkit.event.Listener
 *  org.bukkit.event.player.PlayerInteractEvent
 *  org.bukkit.inventory.Inventory
 *  org.bukkit.inventory.ItemStack
 *  org.bukkit.inventory.meta.ItemMeta
 *  org.bukkit.persistence.PersistentDataType
 *  org.bukkit.plugin.Plugin
 *  org.bukkit.plugin.java.JavaPlugin
 */
package net.redeorbit.crates;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

public final class OrbitCrates
extends JavaPlugin
implements Listener,
CommandExecutor,
TabCompleter {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final Map<String, Crate> crates = new LinkedHashMap<String, Crate>();
    private final Map<UUID, String> pendingSeason = new HashMap<UUID, String>();
    private NamespacedKey keyType;
    private NamespacedKey cosmeticId;
    private Object customMenus;
    private Object economy;
    private Object smpPlugin;
    private Class<?> menusType;

    public void onEnable() {
        this.saveDefaultConfig();
        this.keyType = new NamespacedKey((Plugin)this, "crate_key");
        this.cosmeticId = new NamespacedKey((Plugin)this, "cosmetic_id");
        Objects.requireNonNull(this.getCommand("caixas")).setExecutor((CommandExecutor)this);
        this.getCommand("caixas").setTabCompleter((TabCompleter)this);
        Bukkit.getPluginManager().registerEvents((Listener)this, (Plugin)this);
        this.reloadConfig();
        this.loadCrates();
        this.hookMenus();
        this.hookEconomy();
        this.hookKitCommand();
        this.getLogger().info("OrbitCrates carregado: " + this.crates.size() + " caixas; compras usam Lumens via EconomyService do OrbitSMP.");
    }

    private void hookKitCommand() {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("OrbitSMP");
        if (!(plugin instanceof JavaPlugin)) {
            return;
        }
        JavaPlugin javaPlugin = (JavaPlugin)plugin;
        PluginCommand pluginCommand = javaPlugin.getCommand("kit");
        if (pluginCommand == null) {
            return;
        }
        CommandExecutor commandExecutor = pluginCommand.getExecutor();
        pluginCommand.setExecutor((commandSender, command, string, stringArray) -> {
            if (stringArray.length == 3 && stringArray[0].equalsIgnoreCase("sazonal")) {
                if (!(commandSender instanceof Player)) {
                    commandSender.sendMessage("Use este comando dentro do jogo.");
                    return true;
                }
                Player player = (Player)commandSender;
                if (!player.hasPermission("orbitcrates.kit")) {
                    this.tell((CommandSender)player, "<red>Sem permiss\u00e3o para acessar kits sazonais.");
                    return true;
                }
                if (!stringArray[1].matches("[A-Za-z0-9_-]{1,24}") || !stringArray[2].matches("[0-9]{4}")) {
                    this.tell((CommandSender)player, "<red>Use /kit sazonal <tema> <ano>.");
                    return true;
                }
                this.showSeasonalKit(player, "sazonal/" + stringArray[1] + "/" + stringArray[2]);
                return true;
            }
            return commandExecutor != null && commandExecutor.onCommand(commandSender, command, string, stringArray);
        });
    }

    private void hookMenus() {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("CustomMenus");
        if (plugin == null || !plugin.isEnabled()) {
            return;
        }
        try {
            this.menusType = Class.forName("net.redeorbit.custommenus.api.CustomMenusAPI", true, plugin.getClass().getClassLoader());
            this.customMenus = Bukkit.getServicesManager().load(this.menusType);
        }
        catch (ReflectiveOperationException reflectiveOperationException) {
            this.getLogger().warning("CustomMenus API indispon\u00edvel: " + reflectiveOperationException.getMessage());
            return;
        }
        if (this.customMenus == null) {
            return;
        }
        this.registerAction("orbit.crates.open", (player, string) -> {
            this.openCrateWithKey(player, string);
            return true;
        });
        this.registerAction("orbit.crates.buy", (player, string) -> {
            this.buyKey(player, string);
            return true;
        });
        this.registerAction("orbit.crates.store", (player, string) -> {
            if (string.equalsIgnoreCase("back")) {
                this.open(player, "smp_orbit_crates_store");
            } else {
                this.openCrate(player, string);
            }
            return true;
        });
        this.registerAction("orbit.crates.kit", (player, string) -> {
            this.showSeasonalKit(player, string);
            return true;
        });
        this.registerAction("orbit.crates.reward", (player, string) -> true);
        this.registerRenderer("orbit.crates.key", (player, string) -> this.keyItem(string));
        this.registerRenderer("orbit.crates.reward", (player, string) -> {
            String[] stringArray = string.split("/", 2);
            Reward reward = stringArray.length == 2 ? this.reward(stringArray[0], stringArray[1]) : null;
            return reward == null ? new ItemStack(Material.BARRIER) : reward.item();
        });
        this.provisionMenus();
    }

    private void provisionMenus() {
        if (this.customMenus == null) {
            return;
        }
        if (!this.has("smp_orbit_crates_store") && this.create("smp_orbit_crates_store", "<dark_purple><bold>Caixas Orbit</bold>", 3)) {
            Object object = new int[]{10, 12, 14, 16, 22};
            int n = 0;
            for (Crate crate : this.crates.values()) {
                if (n >= ((Object)object).length) break;
                Object object2 = object[n++];
                this.set("smp_orbit_crates_store", (int)object2, crate.icon.name(), 1, crate.display, List.of("<gray>Chave: <white>" + crate.keyName(), "<yellow>Clique para ver a caixa e comprar chaves."));
                this.action("smp_orbit_crates_store", (int)object2, "left", "CUSTOM", "orbit.crates.store|" + crate.id);
            }
        }
        for (Crate crate : this.crates.values()) {
            String string = "smp_orbit_crate_" + crate.id;
            if (this.has(string) || !this.create(string, crate.display(), 3)) continue;
            this.set(string, 4, crate.icon.name(), 1, crate.display, List.of("<gray>Recompensas poss\u00edveis"));
            int n = 10;
            for (Reward reward : crate.rewards.values()) {
                if (n > 16) break;
                this.set(string, n, reward.material.name(), 1, reward.name, reward.lore);
                this.action(string, n, "left", "CUSTOM", "orbit.crates.reward|" + crate.id + "/" + reward.id);
                ++n;
            }
            this.set(string, 22, crate.keyMaterial.name(), 1, "<green><bold>Abrir caixa</bold>", List.of("<gray>Consome uma chave " + crate.keyName() + "."));
            this.action(string, 22, "left", "CUSTOM", "orbit.crates.open|" + crate.id);
            if (crate.purchaseEnabled) {
                this.set(string, 18, "GOLD_INGOT", 1, "<gold>Comprar chave", List.of("<gray>Pre\u00e7o: <white>" + this.formatPrice(crate.priceCents) + " Lumens"));
                this.action(string, 18, "left", "CUSTOM", "orbit.crates.buy|" + crate.id);
            }
            this.set(string, 26, "ARROW", 1, "<yellow>Voltar \u00e0s caixas", List.of());
            this.action(string, 26, "left", "CUSTOM", "orbit.crates.store|back");
        }
    }

    private void loadCrates() {
        this.crates.clear();
        ConfigurationSection configurationSection = this.getConfig().getConfigurationSection("crates");
        if (configurationSection == null) {
            return;
        }
        for (String string : configurationSection.getKeys(false)) {
            ConfigurationSection configurationSection2 = configurationSection.getConfigurationSection(string);
            if (configurationSection2 == null) continue;
            try {
                Material material = this.material(configurationSection2.getString("icon"), Material.CHEST);
                Material material2 = this.material(configurationSection2.getString("key.material"), Material.TRIPWIRE_HOOK);
                LinkedHashMap<String, Reward> linkedHashMap = new LinkedHashMap<String, Reward>();
                ConfigurationSection configurationSection3 = configurationSection2.getConfigurationSection("rewards");
                if (configurationSection3 != null) {
                    for (String string2 : configurationSection3.getKeys(false)) {
                        ConfigurationSection configurationSection4 = configurationSection3.getConfigurationSection(string2);
                        if (configurationSection4 == null) continue;
                        Material material3 = this.material(configurationSection4.getString("material"), Material.PAPER);
                        int n = Math.max(1, Math.min(material3.getMaxStackSize(), configurationSection4.getInt("amount", 1)));
                        double d = Math.max(0.0, configurationSection4.getDouble("weight", 1.0));
                        if (!(d > 0.0)) continue;
                        linkedHashMap.put(string2.toLowerCase(Locale.ROOT), new Reward(this, string2, material3, n, configurationSection4.getString("name", "<white>" + string2), configurationSection4.getStringList("lore"), configurationSection4.getString("item-model", ""), configurationSection4.getString("cosmetic-id", ""), d, configurationSection4.getConfigurationSection("enchants")));
                    }
                }
                if (linkedHashMap.isEmpty()) {
                    this.getLogger().warning("Caixa sem recompensas ignorada: " + string);
                    continue;
                }
                long l = BigDecimal.valueOf(configurationSection2.getDouble("purchase.price", 0.0)).movePointRight(2).longValue();
                this.crates.put(string.toLowerCase(Locale.ROOT), new Crate(string.toLowerCase(Locale.ROOT), configurationSection2.getString("display", "<light_purple>" + string), material, configurationSection2.getString("key.display", "<gold>Chave " + string), material2, configurationSection2.getStringList("key.lore"), configurationSection2.getBoolean("purchase.enabled", true), configurationSection2.getString("purchase.currency", "LUMENS"), Math.max(0L, l), linkedHashMap));
            }
            catch (RuntimeException runtimeException) {
                this.getLogger().warning("Caixa inv\u00e1lida " + string + ": " + runtimeException.getMessage());
            }
        }
    }

    private void hookEconomy() {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("OrbitSMP");
        if (plugin == null || !plugin.isEnabled()) {
            return;
        }
        this.smpPlugin = plugin;
        try {
            Class<?> clazz = Class.forName("net.redeorbit.smp.economy.EconomyService", true, plugin.getClass().getClassLoader());
            this.economy = Bukkit.getServicesManager().load(clazz);
        }
        catch (Exception exception) {
            this.getLogger().warning("Economia SMP indispon\u00edvel para compras: " + exception.getMessage());
        }
    }

    public boolean onCommand(CommandSender commandSender, Command command, String string, String[] stringArray) {
        Player player;
        if (stringArray.length == 0 || stringArray[0].equalsIgnoreCase("loja")) {
            if (!(commandSender instanceof Player)) {
                return true;
            }
            Player player2 = (Player)commandSender;
            if (!this.requireSmp(player2)) {
                return true;
            }
            if (!this.open(player2, "smp_orbit_crates_store")) {
                this.tell((CommandSender)player2, "<red>Menu de caixas indispon\u00edvel; confira se o CustomMenus est\u00e1 ativo.");
            }
            return true;
        }
        String string2 = stringArray[0].toLowerCase(Locale.ROOT);
        if (string2.equals("abrir") && stringArray.length == 2 && commandSender instanceof Player) {
            Player player3 = (Player)commandSender;
            this.openCrate(player3, stringArray[1]);
            return true;
        }
        if (string2.equals("reload") && commandSender.hasPermission("orbitcrates.admin")) {
            this.reloadConfig();
            this.loadCrates();
            this.hookMenus();
            this.provisionMenus();
            this.tell(commandSender, "<green>Caixas recarregadas: " + this.crates.size() + ".");
            return true;
        }
        if (string2.equals("chave") && stringArray.length >= 4 && stringArray[1].equalsIgnoreCase("dar") && commandSender.hasPermission("orbitcrates.admin")) {
            Player player4 = Bukkit.getPlayerExact((String)stringArray[2]);
            Crate crate = this.crates.get(stringArray[3].toLowerCase(Locale.ROOT));
            int n = 1;
            if (stringArray.length > 4) {
                try {
                    n = Integer.parseInt(stringArray[4]);
                }
                catch (NumberFormatException numberFormatException) {
                    n = 0;
                }
            }
            if (player4 == null) {
                this.tell(commandSender, "<red>Jogador precisa estar online.");
                return true;
            }
            if (crate == null) {
                this.tell(commandSender, "<red>Caixa n\u00e3o encontrada.");
                return true;
            }
            if (n < 1 || n > crate.keyMaterial.getMaxStackSize()) {
                this.tell(commandSender, "<red>Quantidade inv\u00e1lida. Use de 1 a " + crate.keyMaterial.getMaxStackSize() + ".");
                return true;
            }
            ItemStack itemStack = this.keyItem(crate.id);
            itemStack.setAmount(n);
            if (!this.fits((Inventory)player4.getInventory(), itemStack)) {
                this.tell(commandSender, "<red>Invent\u00e1rio de " + player4.getName() + " sem espa\u00e7o; nenhuma chave foi entregue.");
                return true;
            }
            player4.getInventory().addItem(new ItemStack[]{itemStack});
            this.tell(commandSender, "<green>Entregues " + n + " chave(s) de " + crate.id + " para " + player4.getName() + ".");
            return true;
        }
        if (string2.equals("kit") && stringArray.length >= 4 && commandSender instanceof Player) {
            Player player5 = (Player)commandSender;
            if (!player5.hasPermission("orbitcrates.kit")) {
                this.tell((CommandSender)player5, "<red>Sem permiss\u00e3o para acessar kits sazonais.");
                return true;
            }
            String string3 = stringArray[1].toLowerCase(Locale.ROOT) + "/" + stringArray[2] + "/" + stringArray[3];
            this.showSeasonalKit(player5, string3);
            return true;
        }
        if (string2.equals("sazonal") && stringArray.length >= 4 && stringArray[3].equalsIgnoreCase("adicionar") && commandSender instanceof Player && (player = (Player)commandSender).hasPermission("orbitcrates.admin")) {
            this.saveSeasonalItem(player, stringArray[1], stringArray[2], (String)(stringArray.length > 4 ? stringArray[4] : "item" + (int)(Math.random() * 10000.0)));
            return true;
        }
        if (string2.equals("ajuda") || string2.equals("help")) {
            this.tell(commandSender, "<light_purple>/caixas loja <gray>\u2022 /caixas abrir <caixa> \u2022 /caixas reload \u2022 /caixas sazonal <tema> <ano> adicionar [id]");
            this.tell(commandSender, "<gray>/kit sazonal <tema> <ano> abre a cole\u00e7\u00e3o sazonal (equipe). Exemplo: /kit sazonal natal 2026.");
            return true;
        }
        this.tell(commandSender, "<red>Comando inv\u00e1lido. Use /caixas ajuda.");
        return true;
    }

    private void openCrate(Player player, String string) {
        if (!this.requireSmp(player)) {
            return;
        }
        Crate crate = this.crates.get(string.toLowerCase(Locale.ROOT));
        if (crate == null) {
            this.tell((CommandSender)player, "<red>Caixa n\u00e3o encontrada.");
            return;
        }
        if (!this.open(player, "smp_orbit_crate_" + crate.id)) {
            this.tell((CommandSender)player, "<red>O menu desta caixa n\u00e3o foi carregado no CustomMenus.");
        }
    }

    private void buyKey(Player player, String string) {
        if (!this.requireSmp(player)) {
            return;
        }
        Crate crate = this.crates.get(string.toLowerCase(Locale.ROOT));
        if (crate == null || !crate.purchaseEnabled) {
            this.tell((CommandSender)player, "<red>Esta chave n\u00e3o est\u00e1 \u00e0 venda.");
            return;
        }
        if (!crate.currency.equalsIgnoreCase("LUMENS")) {
            this.tell((CommandSender)player, "<red>Moeda ainda n\u00e3o integrada \u00e0 economia do SMP: " + crate.currency);
            return;
        }
        if (this.economy == null || this.smpPlugin == null) {
            this.tell((CommandSender)player, "<red>Economia do SMP indispon\u00edvel no momento.");
            return;
        }
        if (!this.fits((Inventory)player.getInventory(), this.keyItem(crate.id))) {
            this.tell((CommandSender)player, "<yellow>Libere espa\u00e7o no invent\u00e1rio antes de comprar a chave.");
            return;
        }
        try {
            UUID uUID = (UUID)this.smpPlugin.getClass().getMethod("accountId", Player.class).invoke(this.smpPlugin, player);
            if (uUID == null) {
                this.tell((CommandSender)player, "<red>Entre na sua conta antes de comprar.");
                return;
            }
            Class<?> clazz = Class.forName("net.redeorbit.smp.economy.EconomyService", true, this.smpPlugin.getClass().getClassLoader());
            Method method = clazz.getMethod("adjust", UUID.class, String.class, Long.TYPE, String.class);
            Object object2 = method.invoke(this.economy, uUID, player.getName(), -crate.priceCents, "Compra de chave " + crate.id);
            ((CompletableFuture)object2).whenComplete((object, throwable) -> Bukkit.getScheduler().runTask((Plugin)this, () -> {
                if (throwable != null) {
                    this.tell((CommandSender)player, "<red>Compra n\u00e3o conclu\u00edda; tente novamente.");
                    return;
                }
                try {
                    boolean bl = (Boolean)object.getClass().getMethod("applied", new Class[0]).invoke(object, new Object[0]);
                    if (!bl) {
                        this.tell((CommandSender)player, "<red>Saldo insuficiente para esta chave.");
                        return;
                    }
                    if (!player.isOnline()) {
                        method.invoke(this.economy, uUID, player.getName(), crate.priceCents, "Estorno de chave " + crate.id);
                        return;
                    }
                    player.getInventory().addItem(new ItemStack[]{this.keyItem(crate.id)});
                    this.tell((CommandSender)player, "<green>Voc\u00ea comprou uma " + crate.keyName() + "<green>.");
                }
                catch (Exception exception) {
                    this.tell((CommandSender)player, "<red>N\u00e3o foi poss\u00edvel concluir a compra.");
                    this.getLogger().warning("Falha aplicando compra de chave: " + exception.getMessage());
                }
            }));
        }
        catch (Exception exception) {
            this.tell((CommandSender)player, "<red>Economia do SMP indispon\u00edvel para esta compra.");
            this.getLogger().warning("Erro no servi\u00e7o econ\u00f4mico: " + exception.getMessage());
        }
    }

    private void openCrateWithKey(Player player, String string) {
        if (!this.requireSmp(player)) {
            return;
        }
        Crate crate = this.crates.get(string);
        if (crate == null) {
            return;
        }
        int n = this.findKey(player, crate.id);
        if (n < 0) {
            this.tell((CommandSender)player, "<red>Voc\u00ea precisa de uma " + crate.keyName() + "<red> para abrir esta caixa.");
            return;
        }
        Reward reward = this.roll(crate);
        if (reward == null) {
            this.tell((CommandSender)player, "<red>Esta caixa est\u00e1 sem recompensa v\u00e1lida.");
            return;
        }
        ItemStack itemStack = reward.item();
        if (!this.fits((Inventory)player.getInventory(), itemStack)) {
            this.tell((CommandSender)player, "<yellow>Seu invent\u00e1rio est\u00e1 cheio. Libere espa\u00e7o antes de abrir a caixa.");
            return;
        }
        ItemStack itemStack2 = player.getInventory().getItem(n);
        if (itemStack2.getAmount() <= 1) {
            player.getInventory().setItem(n, null);
        } else {
            itemStack2.setAmount(itemStack2.getAmount() - 1);
        }
        player.getInventory().addItem(new ItemStack[]{itemStack});
        player.playSound(player.getLocation(), this.getConfig().getString("settings.open-sound", "BLOCK_CHEST_OPEN"), 1.0f, 1.0f);
        player.playSound(player.getLocation(), this.getConfig().getString("settings.win-sound", "ENTITY_PLAYER_LEVELUP"), 1.0f, 1.0f);
        this.tell((CommandSender)player, "<light_purple>Caixa aberta! Voc\u00ea recebeu " + reward.name + "<light_purple>.");
    }

    private Reward roll(Crate crate) {
        double d = crate.rewards.values().stream().mapToDouble(reward -> reward.weight).sum();
        double d2 = Math.random() * d;
        for (Reward reward2 : crate.rewards.values()) {
            if (!((d2 -= reward2.weight) < 0.0)) continue;
            return reward2;
        }
        return crate.rewards.values().stream().findFirst().orElse(null);
    }

    private ItemStack keyItem(String string) {
        Crate crate = this.crates.get(string.toLowerCase(Locale.ROOT));
        if (crate == null) {
            return new ItemStack(Material.BARRIER);
        }
        ItemStack itemStack = new ItemStack(crate.keyMaterial);
        ItemMeta itemMeta = itemStack.getItemMeta();
        itemMeta.displayName(MM.deserialize((Object)crate.keyName));
        if (!crate.keyLore.isEmpty()) {
            itemMeta.lore(crate.keyLore.stream().map(arg_0 -> ((MiniMessage)MM).deserialize(arg_0)).toList());
        }
        itemMeta.getPersistentDataContainer().set(this.keyType, PersistentDataType.STRING, (Object)crate.id);
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }

    private ItemStack findCosmetic(Reward reward) {
        ItemStack itemStack = new ItemStack(reward.material, reward.amount);
        ItemMeta itemMeta = itemStack.getItemMeta();
        itemMeta.displayName(MM.deserialize((Object)reward.name));
        if (!reward.lore.isEmpty()) {
            itemMeta.lore(reward.lore.stream().map(arg_0 -> ((MiniMessage)MM).deserialize(arg_0)).toList());
        }
        if (!reward.itemModel.isBlank()) {
            try {
                itemMeta.setItemModel(NamespacedKey.fromString((String)reward.itemModel));
            }
            catch (IllegalArgumentException illegalArgumentException) {
                // empty catch block
            }
        }
        if (!reward.cosmeticId.isBlank()) {
            itemMeta.getPersistentDataContainer().set(this.cosmeticId, PersistentDataType.STRING, (Object)reward.cosmeticId);
        }
        if (reward.enchants != null) {
            for (String string : reward.enchants.getKeys(false)) {
                try {
                    Enchantment enchantment = (Enchantment)Registry.ENCHANTMENT.get(NamespacedKey.minecraft((String)string.toLowerCase(Locale.ROOT)));
                    if (enchantment == null) continue;
                    itemMeta.addEnchant(enchantment, Math.max(1, reward.enchants.getInt(string, 1)), true);
                }
                catch (RuntimeException runtimeException) {}
            }
        }
        itemStack.setItemMeta(itemMeta);
        return itemStack;
    }

    private boolean fits(Inventory inventory, ItemStack itemStack) {
        int n = itemStack.getAmount();
        for (int i = 0; i < inventory.getStorageContents().length; ++i) {
            ItemStack itemStack2 = inventory.getItem(i);
            if (itemStack2 == null || itemStack2.getType().isAir()) {
                return true;
            }
            if (itemStack2.isSimilar(itemStack)) {
                n -= Math.max(0, itemStack2.getMaxStackSize() - itemStack2.getAmount());
            }
            if (n > 0) continue;
            return true;
        }
        return false;
    }

    private int findKey(Player player, String string) {
        for (int i = 0; i < player.getInventory().getStorageContents().length; ++i) {
            String string2;
            ItemStack itemStack = player.getInventory().getItem(i);
            if (itemStack == null || !string.equals(string2 = (String)itemStack.getItemMeta().getPersistentDataContainer().get(this.keyType, PersistentDataType.STRING))) continue;
            return i;
        }
        return -1;
    }

    private void saveSeasonalItem(Player player, String string, String string2, String string3) {
        if (!this.requireSmp(player)) {
            return;
        }
        ItemStack itemStack = player.getInventory().getItemInMainHand();
        if (itemStack.getType().isAir()) {
            this.tell((CommandSender)player, "<red>Segure o item que deseja salvar na cole\u00e7\u00e3o.");
            return;
        }
        String string4 = "seasonal-kits." + string.toLowerCase(Locale.ROOT) + "." + string2 + ".items." + string3.toLowerCase(Locale.ROOT);
        this.getConfig().set(string4, (Object)itemStack.clone());
        this.saveConfig();
        this.tell((CommandSender)player, "<green>Item salvo em /kit sazonal " + string + " " + string2 + ".");
    }

    /*
     * WARNING - void declaration
     */
    private void showSeasonalKit(Player player, String string) {
        void var11_18;
        boolean bl;
        Object object22;
        if (!this.requireSmp(player)) {
            return;
        }
        String[] stringArray = string.split("/");
        if (stringArray.length != 3) {
            this.tell((CommandSender)player, "<red>Use /kit sazonal <tema> <ano>.");
            return;
        }
        ConfigurationSection configurationSection = this.getConfig().getConfigurationSection("seasonal-kits." + stringArray[1] + "." + stringArray[2]);
        if (configurationSection == null) {
            this.tell((CommandSender)player, "<red>Cole\u00e7\u00e3o sazonal n\u00e3o encontrada.");
            return;
        }
        LinkedHashMap<Object, ItemStack> linkedHashMap = new LinkedHashMap<Object, ItemStack>();
        ConfigurationSection configurationSection2 = configurationSection.getConfigurationSection("items");
        if (configurationSection2 != null) {
            for (Object object22 : configurationSection2.getKeys(false)) {
                ItemStack object3 = configurationSection2.getItemStack((String)object22);
                if (object3 == null || object3.getType().isAir()) continue;
                linkedHashMap.put(object22, object3);
            }
        }
        String string2 = stringArray[1] + "." + stringArray[2] + ".";
        for (Crate crate : this.crates.values()) {
            for (Reward reward : crate.rewards.values()) {
                if (!reward.cosmeticId.startsWith(string2)) continue;
                linkedHashMap.putIfAbsent(reward.id, reward.item());
            }
        }
        if (linkedHashMap.isEmpty()) {
            this.tell((CommandSender)player, "<yellow>Esta cole\u00e7\u00e3o sazonal ainda n\u00e3o tem itens.");
            return;
        }
        if (this.customMenus == null) {
            this.tell((CommandSender)player, "<red>CustomMenus precisa estar ativo para exibir a cole\u00e7\u00e3o.");
            return;
        }
        object22 = "smp_season_" + stringArray[1] + "_" + stringArray[2];
        boolean bl2 = bl = !this.has((String)object22);
        if (bl && !this.create((String)object22, configurationSection.getString("display", "<light_purple>Cole\u00e7\u00e3o sazonal"), 6)) {
            this.tell((CommandSender)player, "<red>N\u00e3o foi poss\u00edvel criar o menu sazonal.");
            return;
        }
        int n = 0;
        for (ItemStack itemStack : linkedHashMap.values()) {
            if (n >= 45) break;
            this.setStack((String)object22, n++, itemStack, "", List.of(), true);
        }
        int n2 = n;
        while (var11_18 < 45) {
            this.call("removeItem", new Class[]{String.class, Integer.TYPE}, object22, (int)var11_18);
            ++var11_18;
        }
        this.set((String)object22, 49, "ARROW", 1, "<yellow>Voltar \u00e0s caixas", List.of());
        this.action((String)object22, 49, "left", "OPEN_MENU", "smp_orbit_crates_store");
        this.open(player, (String)object22);
    }

    @EventHandler(priority=EventPriority.HIGH, ignoreCancelled=true)
    public void useKey(PlayerInteractEvent playerInteractEvent) {
        if (playerInteractEvent.getItem() == null || !playerInteractEvent.getAction().isRightClick()) {
            return;
        }
        String string = (String)playerInteractEvent.getItem().getItemMeta().getPersistentDataContainer().get(this.keyType, PersistentDataType.STRING);
        if (string == null) {
            return;
        }
        playerInteractEvent.setCancelled(true);
        this.openCrate(playerInteractEvent.getPlayer(), string);
    }

    private boolean requireSmp(Player player) {
        if (this.smpPlugin == null) {
            this.tell((CommandSender)player, "<red>O OrbitSMP precisa estar ativo.");
            return false;
        }
        try {
            return (Boolean)this.smpPlugin.getClass().getMethod("isSmpWorld", String.class).invoke(this.smpPlugin, player.getWorld().getName()) != false || this.denyOutside(player);
        }
        catch (Exception exception) {
            return this.denyOutside(player);
        }
    }

    private boolean denyOutside(Player player) {
        this.tell((CommandSender)player, "<red>Caixas e cosm\u00e9ticos sazonais s\u00f3 funcionam nos mundos do SMP.");
        return false;
    }

    private Reward reward(String string, String string2) {
        Crate crate = this.crates.get(string.toLowerCase(Locale.ROOT));
        return crate == null ? null : crate.rewards.get(string2.toLowerCase(Locale.ROOT));
    }

    private Material material(String string, Material material) {
        Material material2 = string == null ? null : Material.matchMaterial((String)string);
        return material2 == null || !material2.isItem() ? material : material2;
    }

    private void tell(CommandSender commandSender, String string) {
        commandSender.sendMessage(MM.deserialize((Object)("<light_purple>Orbit Caixas \u00bb <reset>" + string)));
    }

    private String formatPrice(long l) {
        return BigDecimal.valueOf(l, 2).stripTrailingZeros().toPlainString();
    }

    private void registerAction(String string, Handler handler) {
        try {
            Object[] objectArray = new Object[2];
            objectArray[0] = string;
            objectArray[1] = handler::run;
            this.menusType.getMethod("registerAction", String.class, BiFunction.class).invoke(this.customMenus, objectArray);
        }
        catch (Exception exception) {
            this.getLogger().warning("Falha registrando a\u00e7\u00e3o de menu " + string + ": " + exception.getMessage());
        }
    }

    private void registerRenderer(String string, Renderer renderer) {
        try {
            Object[] objectArray = new Object[2];
            objectArray[0] = string;
            objectArray[1] = renderer::render;
            this.menusType.getMethod("registerDynamicItem", String.class, BiFunction.class).invoke(this.customMenus, objectArray);
        }
        catch (Exception exception) {
            this.getLogger().warning("Falha registrando item din\u00e2mico " + string + ": " + exception.getMessage());
        }
    }

    private Object call(String string, Class<?>[] classArray, Object ... objectArray) {
        try {
            return this.menusType.getMethod(string, classArray).invoke(this.customMenus, objectArray);
        }
        catch (Exception exception) {
            return null;
        }
    }

    private boolean has(String string) {
        return Boolean.TRUE.equals(this.call("hasMenu", new Class[]{String.class}, string));
    }

    private boolean create(String string, String string2, int n) {
        return Boolean.TRUE.equals(this.call("createMenu", new Class[]{String.class, String.class, Integer.TYPE}, string, string2, n));
    }

    private void set(String string, int n, String string2, int n2, String string3, List<String> list) {
        this.call("setItem", new Class[]{String.class, Integer.TYPE, String.class, Integer.TYPE, String.class, List.class}, string, n, string2, n2, string3, list);
    }

    private void setStack(String string, int n, ItemStack itemStack, String string2, List<String> list, boolean bl) {
        this.call("setItemStack", new Class[]{String.class, Integer.TYPE, ItemStack.class, String.class, List.class, Boolean.TYPE}, string, n, itemStack, string2, list, bl);
    }

    private void action(String string, int n, String string2, String string3, String string4) {
        this.call("addItemAction", new Class[]{String.class, Integer.TYPE, String.class, String.class, String.class}, string, n, string2, string3, string4);
    }

    private boolean open(Player player, String string) {
        return Boolean.TRUE.equals(this.call("openMenu", new Class[]{Player.class, String.class}, player, string));
    }

    public List<String> onTabComplete(CommandSender commandSender, Command command, String string2, String[] stringArray) {
        if (stringArray.length == 1) {
            return List.of("loja", "abrir", "kit", "sazonal", "chave", "reload", "ajuda").stream().filter(string -> string.startsWith(stringArray[0].toLowerCase(Locale.ROOT))).toList();
        }
        if (stringArray.length == 2 && stringArray[0].equalsIgnoreCase("abrir")) {
            return this.crates.keySet().stream().toList();
        }
        if (stringArray.length == 2 && stringArray[0].equalsIgnoreCase("chave")) {
            return List.of("dar");
        }
        if (stringArray.length == 3 && stringArray[0].equalsIgnoreCase("chave") && stringArray[1].equalsIgnoreCase("dar")) {
            return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        }
        if (stringArray.length == 4 && stringArray[0].equalsIgnoreCase("chave") && stringArray[1].equalsIgnoreCase("dar")) {
            return this.crates.keySet().stream().toList();
        }
        return List.of();
    }

    private static interface Handler {
        public boolean run(Player var1, String var2);
    }

    private static interface Renderer {
        public ItemStack render(Player var1, String var2);
    }

    private record Crate(String id, String display, Material icon, String keyName, Material keyMaterial, List<String> keyLore, boolean purchaseEnabled, String currency, long priceCents, Map<String, Reward> rewards) {
    }

    private final class Reward {
        final String id;
        final String name;
        final String itemModel;
        final String cosmeticId;
        final Material material;
        final int amount;
        final List<String> lore;
        final double weight;
        final ConfigurationSection enchants;
        final /* synthetic */ OrbitCrates this$0;

        Reward(OrbitCrates orbitCrates, String string, Material material, int n, String string2, List<String> list, String string3, String string4, double d, ConfigurationSection configurationSection) {
            OrbitCrates orbitCrates2 = orbitCrates;
            Objects.requireNonNull(orbitCrates2);
            this.this$0 = orbitCrates2;
            this.id = string;
            this.material = material;
            this.amount = n;
            this.name = string2;
            this.lore = List.copyOf(list);
            this.itemModel = string3;
            this.cosmeticId = string4;
            this.weight = d;
            this.enchants = configurationSection;
        }

        ItemStack item() {
            return this.this$0.findCosmetic(this);
        }
    }
}

