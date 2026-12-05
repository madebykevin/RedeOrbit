package net.redeorbit.admin;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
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
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.projectiles.ProjectileSource;

import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

final class WorldRules implements Listener {
    private final OrbitAdmin plugin;
    private final File file;
    private final YamlConfiguration settings;
    private final Map<UUID, Boolean> personalLight = new HashMap<>();

    WorldRules(OrbitAdmin plugin) {
        this.plugin = plugin;
        file = new File(plugin.getDataFolder(), "world-rules.yml");
        settings = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection personal = settings.getConfigurationSection("players");
        if (personal != null) for (String id : personal.getKeys(false)) {
            try { personalLight.put(UUID.fromString(id), settings.getBoolean("players." + id + ".luz")); }
            catch (IllegalArgumentException ignored) { }
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
        for (World world : Bukkit.getWorlds()) {
            disableAdvancementAnnouncements(world);
            applyPvp(world);
            for (Player player : world.getPlayers()) applyNightVision(player);
        }
    }

    @EventHandler public void worldLoaded(WorldLoadEvent event) {
        disableAdvancementAnnouncements(event.getWorld());
    }

    private void disableAdvancementAnnouncements(World world) {
        world.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, false);
    }

    boolean setWorldOption(CommandSender sender, World world, String option, boolean enabled) {
        String path = "worlds." + world.getUID() + "." + option;
        boolean previous = settings.getBoolean(path, true);
        boolean hadValue = settings.contains(path);
        settings.set(path, enabled);
        settings.set("worlds." + world.getUID() + ".name", world.getName());
        try {
            settings.save(file);
            if (option.equals("hunger") && !enabled) for (Player player : world.getPlayers()) restoreFood(player);
            if (option.equals("luz")) for (Player player : world.getPlayers()) {
                personalLight.remove(player.getUniqueId());
                settings.set("players." + player.getUniqueId() + ".luz", null);
                applyNightVision(player);
            }
            if (option.equals("luz")) settings.save(file);
            return true;
        } catch (Exception ex) {
            settings.set(path, hadValue ? previous : null);
            sender.sendMessage("§5Orbit §8» §cNão foi possível salvar as regras deste mundo. Alteração não aplicada.");
            return false;
        }
    }

    private boolean option(World world, String option) {
        return settings.getBoolean("worlds." + world.getUID() + "." + option, true);
    }

    private void restoreFood(Player player) {
        player.setFoodLevel(20);
        player.setSaturation(20.0f);
    }

    private void applyNightVision(Player player) {
        boolean active=personalLight.getOrDefault(player.getUniqueId(),enabled(player.getWorld(), "luz"));
        if (active) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, PotionEffect.INFINITE_DURATION, 0, false, false, false), true);
            return;
        }
        PotionEffect current = player.getPotionEffect(PotionEffectType.NIGHT_VISION);
        if (current != null && current.getDuration() == PotionEffect.INFINITE_DURATION && current.getAmplifier() == 0
            && !current.hasParticles() && !current.hasIcon()) player.removePotionEffect(PotionEffectType.NIGHT_VISION);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void damage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && !option(player.getWorld(), "damage")) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void hunger(FoodLevelChangeEvent event) {
        if (event.getEntity() instanceof Player player && !option(player.getWorld(), "hunger")) {
            event.setCancelled(true);
            restoreFood(player);
        }
    }

    @EventHandler public void join(PlayerJoinEvent event) {
        if (!option(event.getPlayer().getWorld(), "hunger")) restoreFood(event.getPlayer());
        applyNightVision(event.getPlayer());
    }
    @EventHandler public void changedWorld(PlayerChangedWorldEvent event) {
        if (!option(event.getPlayer().getWorld(), "hunger")) restoreFood(event.getPlayer());
        applyNightVision(event.getPlayer());
    }
    @EventHandler public void respawn(PlayerRespawnEvent event) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (event.getPlayer().isOnline()) applyNightVision(event.getPlayer());
        });
    }

    boolean command(CommandSender sender, String command, String[] args) {
        if(args.length==0&&command.equals("luz")){
            if(!(sender instanceof Player player)){message(sender,"Este comando só pode ser usado por um jogador.");return true;}
            boolean active=personalLight.getOrDefault(player.getUniqueId(),enabled(player.getWorld(),"luz"));
            personalLight.put(player.getUniqueId(),!active);
            settings.set("players." + player.getUniqueId() + ".luz", !active);
            try { settings.save(file); }
            catch (Exception ex) {
                personalLight.put(player.getUniqueId(), active);
                settings.set("players." + player.getUniqueId() + ".luz", active);
                message(player, "NÃ£o foi possÃ­vel salvar sua preferÃªncia de luz.");
                return true;
            }
            applyNightVision(player);
            message(player,"Visão noturna "+(!active?"ativada":"desativada")+" só para você.");
            return true;
        }
        if(command.equals("luz")&&args.length!=2){message(sender,"Use /luz para alternar sua visão noturna. Para configurar o mundo: /mundo <mundo> luz <on|off|status>.");return true;}
        if (!command.equals("luz")&&(args.length < 1 || args.length > 2)) { message(sender, "Uso incorreto do comando."); return true; }
        if(command.equals("luz")&&!sender.hasPermission("orbitadmin.worldrules")){message(sender,"Você não tem permissão para alterar a luz do mundo.");return true;}
        String action = args[0].toLowerCase(Locale.ROOT);
        if (!List.of("on", "off", "status").contains(action)) {
            message(sender, "Use /" + command + " <on|off|status> [mundo].");
            return true;
        }
        World world;
        if (args.length == 2) {
            world = Bukkit.getWorld(args[1]);
            if (world == null) {
                message(sender, "Mundo não carregado: " + args[1] + ".");
                return true;
            }
        } else if (sender instanceof Player player) {
            world = player.getWorld();
        } else {
            message(sender, "No console, informe o mundo: /" + command + " <on|off|status> <mundo>.");
            return true;
        }

        String path = path(world, command);
        if (action.equals("status")) {
            message(sender, command.toUpperCase(Locale.ROOT) + " em " + world.getName() + ": " + (enabled(world, command) ? "ON" : "OFF") + ".");
            return true;
        }

        boolean enabled = action.equals("on");
        boolean previous = enabled(world, command);
        boolean hadOverride = settings.contains(path);
        settings.set(path, enabled);
        settings.set("worlds." + world.getUID() + ".name", world.getName());
        if (command.equals("pvp")) world.setPVP(enabled);
        try {
            settings.save(file);
        } catch (Exception ex) {
            message(sender, "Não foi possível salvar world-rules.yml; alteração não aplicada.");
            settings.set(path, hadOverride ? previous : null);
            if (command.equals("pvp")) world.setPVP(previous);
            return true;
        }
        if (command.equals("luz")) {
            for (Player player : world.getPlayers()) {
                personalLight.remove(player.getUniqueId());
                settings.set("players." + player.getUniqueId() + ".luz", null);
                applyNightVision(player);
            }
            try { settings.save(file); }
            catch (Exception ex) { message(sender, "NÃ£o foi possÃ­vel salvar as preferÃªncias de luz."); }
        }
        message(sender, command.toUpperCase(Locale.ROOT) + " " + (enabled ? "ativado" : "desativado") + " em " + world.getName() + ".");
        return true;
    }

    List<String> complete(CommandSender sender, String command, String[] args) {
        if (args.length == 1) return List.of("on", "off", "status").stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        if (args.length == 2 && List.of("on", "off", "status").contains(args[0].toLowerCase(Locale.ROOT))) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return Bukkit.getWorlds().stream().map(World::getName).filter(s -> s.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
        }
        return List.of();
    }

    private String path(World world, String command) {
        return "worlds." + world.getUID() + "." + command;
    }

    private boolean enabled(World world, String command) {
        return settings.getBoolean(path(world, command), command.equals("build") || (command.equals("pvp") && world.getPVP()));
    }

    private void applyPvp(World world) {
        String path = path(world, "pvp");
        if (settings.contains(path)) world.setPVP(settings.getBoolean(path));
    }

    private boolean canBuild(Player player, World world) {
        return enabled(world, "build") || player.hasPermission("orbitadmin.protected");
    }

    private void denyBuild(Player player) {
        message(player, "Construção desativada neste mundo.");
    }

    private Player responsible(Entity entity) {
        if (entity instanceof Player player) return player;
        if (entity instanceof Projectile projectile) {
            ProjectileSource shooter = projectile.getShooter();
            if (shooter instanceof Player player) return player;
        }
        if (entity instanceof TNTPrimed tnt && tnt.getSource() instanceof Player player) return player;
        if (entity instanceof Tameable tameable && tameable.getOwner() instanceof Player player) return player;
        return null;
    }

    private void message(CommandSender sender, String value) {
        sender.sendMessage(Component.text("Orbit » ", NamedTextColor.DARK_PURPLE).append(Component.text(value, NamedTextColor.WHITE)));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void breakBlock(BlockBreakEvent event) {
        if (!canBuild(event.getPlayer(), event.getBlock().getWorld())) {
            event.setCancelled(true);
            denyBuild(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void placeBlock(BlockPlaceEvent event) {
        if (!canBuild(event.getPlayer(), event.getBlock().getWorld())) {
            event.setCancelled(true);
            denyBuild(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void emptyBucket(PlayerBucketEmptyEvent event) {
        if (!canBuild(event.getPlayer(), event.getBlock().getWorld())) {
            event.setCancelled(true);
            denyBuild(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void fillBucket(PlayerBucketFillEvent event) {
        if (!canBuild(event.getPlayer(), event.getBlock().getWorld())) {
            event.setCancelled(true);
            denyBuild(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void igniteBlock(BlockIgniteEvent event) {
        Player player = event.getPlayer();
        if (player != null && !canBuild(player, event.getBlock().getWorld())) {
            event.setCancelled(true);
            denyBuild(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void pvp(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        Player attacker = responsible(event.getDamager());
        if (attacker != null && attacker.getWorld().equals(victim.getWorld()) && !enabled(victim.getWorld(), "pvp")) event.setCancelled(true);
    }
}
