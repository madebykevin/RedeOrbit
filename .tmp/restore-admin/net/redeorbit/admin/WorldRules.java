/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.kyori.adventure.text.Component
 *  net.kyori.adventure.text.format.NamedTextColor
 *  net.kyori.adventure.text.format.TextColor
 *  org.bukkit.Bukkit
 *  org.bukkit.GameRule
 *  org.bukkit.World
 *  org.bukkit.command.CommandSender
 *  org.bukkit.configuration.ConfigurationSection
 *  org.bukkit.configuration.file.YamlConfiguration
 *  org.bukkit.entity.Entity
 *  org.bukkit.entity.HumanEntity
 *  org.bukkit.entity.Player
 *  org.bukkit.entity.Projectile
 *  org.bukkit.entity.TNTPrimed
 *  org.bukkit.entity.Tameable
 *  org.bukkit.event.EventHandler
 *  org.bukkit.event.EventPriority
 *  org.bukkit.event.Listener
 *  org.bukkit.event.block.BlockBreakEvent
 *  org.bukkit.event.block.BlockIgniteEvent
 *  org.bukkit.event.block.BlockPlaceEvent
 *  org.bukkit.event.entity.EntityDamageByEntityEvent
 *  org.bukkit.event.entity.EntityDamageEvent
 *  org.bukkit.event.entity.FoodLevelChangeEvent
 *  org.bukkit.event.player.PlayerBucketEmptyEvent
 *  org.bukkit.event.player.PlayerBucketFillEvent
 *  org.bukkit.event.player.PlayerChangedWorldEvent
 *  org.bukkit.event.player.PlayerJoinEvent
 *  org.bukkit.event.player.PlayerRespawnEvent
 *  org.bukkit.event.world.WorldLoadEvent
 *  org.bukkit.generator.WorldInfo
 *  org.bukkit.plugin.Plugin
 *  org.bukkit.potion.PotionEffect
 *  org.bukkit.potion.PotionEffectType
 *  org.bukkit.projectiles.ProjectileSource
 */
package net.redeorbit.admin;

import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.redeorbit.admin.OrbitAdmin;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Tameable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.generator.WorldInfo;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.projectiles.ProjectileSource;

final class WorldRules
implements Listener {
    private final OrbitAdmin plugin;
    private final File file;
    private final YamlConfiguration settings;
    private final Map<UUID, Boolean> personalLight = new HashMap<UUID, Boolean>();

    WorldRules(OrbitAdmin orbitAdmin) {
        this.plugin = orbitAdmin;
        this.file = new File(orbitAdmin.getDataFolder(), "world-rules.yml");
        this.settings = YamlConfiguration.loadConfiguration((File)this.file);
        ConfigurationSection configurationSection = this.settings.getConfigurationSection("players");
        if (configurationSection != null) {
            for (String string : configurationSection.getKeys(false)) {
                try {
                    this.personalLight.put(UUID.fromString(string), this.settings.getBoolean("players." + string + ".luz"));
                }
                catch (IllegalArgumentException illegalArgumentException) {}
            }
        }
        Bukkit.getPluginManager().registerEvents((Listener)this, (Plugin)orbitAdmin);
        for (String string : Bukkit.getWorlds()) {
            this.disableAdvancementAnnouncements((World)string);
            this.applyPvp((World)string);
            for (Player player : string.getPlayers()) {
                this.applyNightVision(player);
            }
        }
    }

    @EventHandler
    public void worldLoaded(WorldLoadEvent worldLoadEvent) {
        this.disableAdvancementAnnouncements(worldLoadEvent.getWorld());
    }

    private void disableAdvancementAnnouncements(World world) {
        world.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, (Object)false);
    }

    boolean setWorldOption(CommandSender commandSender, World world, String string, boolean bl) {
        String string2 = "worlds." + String.valueOf(world.getUID()) + "." + string;
        boolean bl2 = this.settings.getBoolean(string2, true);
        boolean bl3 = this.settings.contains(string2);
        this.settings.set(string2, (Object)bl);
        this.settings.set("worlds." + String.valueOf(world.getUID()) + ".name", (Object)world.getName());
        try {
            this.settings.save(this.file);
            if (string.equals("hunger") && !bl) {
                for (Player player : world.getPlayers()) {
                    this.restoreFood(player);
                }
            }
            if (string.equals("luz")) {
                for (Player player : world.getPlayers()) {
                    this.personalLight.remove(player.getUniqueId());
                    this.settings.set("players." + String.valueOf(player.getUniqueId()) + ".luz", null);
                    this.applyNightVision(player);
                }
            }
            if (string.equals("luz")) {
                this.settings.save(this.file);
            }
            return true;
        }
        catch (Exception exception) {
            this.settings.set(string2, (Object)(bl3 ? Boolean.valueOf(bl2) : null));
            commandSender.sendMessage("\u00a75Orbit \u00a78\u00bb \u00a7cN\u00e3o foi poss\u00edvel salvar as regras deste mundo. Altera\u00e7\u00e3o n\u00e3o aplicada.");
            return false;
        }
    }

    private boolean option(World world, String string) {
        return this.settings.getBoolean("worlds." + String.valueOf(world.getUID()) + "." + string, true);
    }

    private void restoreFood(Player player) {
        player.setFoodLevel(20);
        player.setSaturation(20.0f);
    }

    private void applyNightVision(Player player) {
        boolean bl = this.personalLight.getOrDefault(player.getUniqueId(), this.enabled(player.getWorld(), "luz"));
        if (bl) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, -1, 0, false, false, false), true);
            return;
        }
        PotionEffect potionEffect = player.getPotionEffect(PotionEffectType.NIGHT_VISION);
        if (potionEffect != null && potionEffect.getDuration() == -1 && potionEffect.getAmplifier() == 0 && !potionEffect.hasParticles() && !potionEffect.hasIcon()) {
            player.removePotionEffect(PotionEffectType.NIGHT_VISION);
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void damage(EntityDamageEvent entityDamageEvent) {
        Player player;
        Entity entity = entityDamageEvent.getEntity();
        if (entity instanceof Player && !this.option((player = (Player)entity).getWorld(), "damage")) {
            entityDamageEvent.setCancelled(true);
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void hunger(FoodLevelChangeEvent foodLevelChangeEvent) {
        Player player;
        HumanEntity humanEntity = foodLevelChangeEvent.getEntity();
        if (humanEntity instanceof Player && !this.option((player = (Player)humanEntity).getWorld(), "hunger")) {
            foodLevelChangeEvent.setCancelled(true);
            this.restoreFood(player);
        }
    }

    @EventHandler
    public void join(PlayerJoinEvent playerJoinEvent) {
        if (!this.option(playerJoinEvent.getPlayer().getWorld(), "hunger")) {
            this.restoreFood(playerJoinEvent.getPlayer());
        }
        this.applyNightVision(playerJoinEvent.getPlayer());
    }

    @EventHandler
    public void changedWorld(PlayerChangedWorldEvent playerChangedWorldEvent) {
        if (!this.option(playerChangedWorldEvent.getPlayer().getWorld(), "hunger")) {
            this.restoreFood(playerChangedWorldEvent.getPlayer());
        }
        this.applyNightVision(playerChangedWorldEvent.getPlayer());
    }

    @EventHandler
    public void respawn(PlayerRespawnEvent playerRespawnEvent) {
        Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> {
            if (playerRespawnEvent.getPlayer().isOnline()) {
                this.applyNightVision(playerRespawnEvent.getPlayer());
            }
        });
    }

    boolean command(CommandSender commandSender, String string, String[] stringArray) {
        World world;
        if (stringArray.length == 0 && string.equals("luz")) {
            if (!(commandSender instanceof Player)) {
                this.message(commandSender, "Este comando s\u00f3 pode ser usado por um jogador.");
                return true;
            }
            Player player = (Player)commandSender;
            boolean bl = this.personalLight.getOrDefault(player.getUniqueId(), this.enabled(player.getWorld(), "luz"));
            this.personalLight.put(player.getUniqueId(), !bl);
            this.settings.set("players." + String.valueOf(player.getUniqueId()) + ".luz", (Object)(!bl ? 1 : 0));
            try {
                this.settings.save(this.file);
            }
            catch (Exception exception) {
                this.personalLight.put(player.getUniqueId(), bl);
                this.settings.set("players." + String.valueOf(player.getUniqueId()) + ".luz", (Object)bl);
                this.message((CommandSender)player, "N\u00c3\u00a3o foi poss\u00c3\u00advel salvar sua prefer\u00c3\u00aancia de luz.");
                return true;
            }
            this.applyNightVision(player);
            this.message((CommandSender)player, "Vis\u00e3o noturna " + (!bl ? "ativada" : "desativada") + " s\u00f3 para voc\u00ea.");
            return true;
        }
        if (string.equals("luz") && stringArray.length != 2) {
            this.message(commandSender, "Use /luz para alternar sua vis\u00e3o noturna. Para configurar o mundo: /mundo <mundo> luz <on|off|status>.");
            return true;
        }
        if (!(string.equals("luz") || stringArray.length >= 1 && stringArray.length <= 2)) {
            this.message(commandSender, "Uso incorreto do comando.");
            return true;
        }
        if (string.equals("luz") && !commandSender.hasPermission("orbitadmin.worldrules")) {
            this.message(commandSender, "Voc\u00ea n\u00e3o tem permiss\u00e3o para alterar a luz do mundo.");
            return true;
        }
        String string2 = stringArray[0].toLowerCase(Locale.ROOT);
        if (!List.of("on", "off", "status").contains(string2)) {
            this.message(commandSender, "Use /" + string + " <on|off|status> [mundo].");
            return true;
        }
        if (stringArray.length == 2) {
            world = Bukkit.getWorld((String)stringArray[1]);
            if (world == null) {
                this.message(commandSender, "Mundo n\u00e3o carregado: " + stringArray[1] + ".");
                return true;
            }
        } else if (commandSender instanceof Player) {
            Player player = (Player)commandSender;
            world = player.getWorld();
        } else {
            this.message(commandSender, "No console, informe o mundo: /" + string + " <on|off|status> <mundo>.");
            return true;
        }
        String string3 = this.path(world, string);
        if (string2.equals("status")) {
            this.message(commandSender, string.toUpperCase(Locale.ROOT) + " em " + world.getName() + ": " + (this.enabled(world, string) ? "ON" : "OFF") + ".");
            return true;
        }
        boolean bl = string2.equals("on");
        boolean bl2 = this.enabled(world, string);
        boolean bl3 = this.settings.contains(string3);
        this.settings.set(string3, (Object)bl);
        this.settings.set("worlds." + String.valueOf(world.getUID()) + ".name", (Object)world.getName());
        if (string.equals("pvp")) {
            world.setPVP(bl);
        }
        try {
            this.settings.save(this.file);
        }
        catch (Exception exception) {
            this.message(commandSender, "N\u00e3o foi poss\u00edvel salvar world-rules.yml; altera\u00e7\u00e3o n\u00e3o aplicada.");
            this.settings.set(string3, (Object)(bl3 ? Boolean.valueOf(bl2) : null));
            if (string.equals("pvp")) {
                world.setPVP(bl2);
            }
            return true;
        }
        if (string.equals("luz")) {
            for (Player player : world.getPlayers()) {
                this.personalLight.remove(player.getUniqueId());
                this.settings.set("players." + String.valueOf(player.getUniqueId()) + ".luz", null);
                this.applyNightVision(player);
            }
            try {
                this.settings.save(this.file);
            }
            catch (Exception exception) {
                this.message(commandSender, "N\u00c3\u00a3o foi poss\u00c3\u00advel salvar as prefer\u00c3\u00aancias de luz.");
            }
        }
        this.message(commandSender, string.toUpperCase(Locale.ROOT) + " " + (bl ? "ativado" : "desativado") + " em " + world.getName() + ".");
        return true;
    }

    List<String> complete(CommandSender commandSender, String string3, String[] stringArray) {
        if (stringArray.length == 1) {
            return List.of("on", "off", "status").stream().filter(string -> string.startsWith(stringArray[0].toLowerCase(Locale.ROOT))).toList();
        }
        if (stringArray.length == 2 && List.of("on", "off", "status").contains(stringArray[0].toLowerCase(Locale.ROOT))) {
            String string4 = stringArray[1].toLowerCase(Locale.ROOT);
            return Bukkit.getWorlds().stream().map(WorldInfo::getName).filter(string2 -> string2.toLowerCase(Locale.ROOT).startsWith(string4)).toList();
        }
        return List.of();
    }

    private String path(World world, String string) {
        return "worlds." + String.valueOf(world.getUID()) + "." + string;
    }

    private boolean enabled(World world, String string) {
        return this.settings.getBoolean(this.path(world, string), string.equals("build") || string.equals("pvp") && world.getPVP());
    }

    private void applyPvp(World world) {
        String string = this.path(world, "pvp");
        if (this.settings.contains(string)) {
            world.setPVP(this.settings.getBoolean(string));
        }
    }

    private boolean canBuild(Player player, World world) {
        return this.enabled(world, "build") || player.hasPermission("orbitadmin.protected");
    }

    private void denyBuild(Player player) {
        this.message((CommandSender)player, "Constru\u00e7\u00e3o desativada neste mundo.");
    }

    private Player responsible(Entity entity) {
        Entity entity2;
        Projectile projectile;
        ProjectileSource projectileSource;
        if (entity instanceof Player) {
            Player player = (Player)entity;
            return player;
        }
        if (entity instanceof Projectile && (projectileSource = (projectile = (Projectile)entity).getShooter()) instanceof Player) {
            Player player = (Player)projectileSource;
            return player;
        }
        if (entity instanceof TNTPrimed && (entity2 = (projectile = (TNTPrimed)entity).getSource()) instanceof Player) {
            projectileSource = (Player)entity2;
            return projectileSource;
        }
        if (entity instanceof Tameable && (entity2 = (projectile = (Tameable)entity).getOwner()) instanceof Player) {
            projectileSource = (Player)entity2;
            return projectileSource;
        }
        return null;
    }

    private void message(CommandSender commandSender, String string) {
        commandSender.sendMessage(Component.text((String)"Orbit \u00bb ", (TextColor)NamedTextColor.DARK_PURPLE).append((Component)Component.text((String)string, (TextColor)NamedTextColor.WHITE)));
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void breakBlock(BlockBreakEvent blockBreakEvent) {
        if (!this.canBuild(blockBreakEvent.getPlayer(), blockBreakEvent.getBlock().getWorld())) {
            blockBreakEvent.setCancelled(true);
            this.denyBuild(blockBreakEvent.getPlayer());
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void placeBlock(BlockPlaceEvent blockPlaceEvent) {
        if (!this.canBuild(blockPlaceEvent.getPlayer(), blockPlaceEvent.getBlock().getWorld())) {
            blockPlaceEvent.setCancelled(true);
            this.denyBuild(blockPlaceEvent.getPlayer());
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void emptyBucket(PlayerBucketEmptyEvent playerBucketEmptyEvent) {
        if (!this.canBuild(playerBucketEmptyEvent.getPlayer(), playerBucketEmptyEvent.getBlock().getWorld())) {
            playerBucketEmptyEvent.setCancelled(true);
            this.denyBuild(playerBucketEmptyEvent.getPlayer());
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void fillBucket(PlayerBucketFillEvent playerBucketFillEvent) {
        if (!this.canBuild(playerBucketFillEvent.getPlayer(), playerBucketFillEvent.getBlock().getWorld())) {
            playerBucketFillEvent.setCancelled(true);
            this.denyBuild(playerBucketFillEvent.getPlayer());
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void igniteBlock(BlockIgniteEvent blockIgniteEvent) {
        Player player = blockIgniteEvent.getPlayer();
        if (player != null && !this.canBuild(player, blockIgniteEvent.getBlock().getWorld())) {
            blockIgniteEvent.setCancelled(true);
            this.denyBuild(player);
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void pvp(EntityDamageByEntityEvent entityDamageByEntityEvent) {
        Entity entity = entityDamageByEntityEvent.getEntity();
        if (!(entity instanceof Player)) {
            return;
        }
        Player player = (Player)entity;
        entity = this.responsible(entityDamageByEntityEvent.getDamager());
        if (entity != null && entity.getWorld().equals((Object)player.getWorld()) && !this.enabled(player.getWorld(), "pvp")) {
            entityDamageByEntityEvent.setCancelled(true);
        }
    }
}

