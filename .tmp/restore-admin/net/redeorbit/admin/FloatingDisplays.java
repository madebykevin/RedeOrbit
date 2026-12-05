/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  com.destroystokyo.paper.profile.PlayerProfile
 *  com.destroystokyo.paper.profile.ProfileProperty
 *  net.kyori.adventure.text.Component
 *  net.kyori.adventure.text.minimessage.MiniMessage
 *  org.bukkit.Bukkit
 *  org.bukkit.Chunk
 *  org.bukkit.Color
 *  org.bukkit.FluidCollisionMode
 *  org.bukkit.Location
 *  org.bukkit.Material
 *  org.bukkit.NamespacedKey
 *  org.bukkit.Particle
 *  org.bukkit.World
 *  org.bukkit.command.Command
 *  org.bukkit.command.CommandExecutor
 *  org.bukkit.command.CommandSender
 *  org.bukkit.command.TabCompleter
 *  org.bukkit.configuration.ConfigurationSection
 *  org.bukkit.configuration.file.YamlConfiguration
 *  org.bukkit.entity.Display$Billboard
 *  org.bukkit.entity.Entity
 *  org.bukkit.entity.EntityType
 *  org.bukkit.entity.Interaction
 *  org.bukkit.entity.ItemDisplay
 *  org.bukkit.entity.ItemDisplay$ItemDisplayTransform
 *  org.bukkit.entity.Player
 *  org.bukkit.entity.TextDisplay
 *  org.bukkit.entity.TextDisplay$TextAlignment
 *  org.bukkit.event.EventHandler
 *  org.bukkit.event.EventPriority
 *  org.bukkit.event.Listener
 *  org.bukkit.event.player.PlayerInteractAtEntityEvent
 *  org.bukkit.event.player.PlayerQuitEvent
 *  org.bukkit.event.world.ChunkLoadEvent
 *  org.bukkit.event.world.ChunkUnloadEvent
 *  org.bukkit.event.world.WorldLoadEvent
 *  org.bukkit.inventory.EquipmentSlot
 *  org.bukkit.inventory.ItemStack
 *  org.bukkit.inventory.meta.ItemMeta
 *  org.bukkit.inventory.meta.SkullMeta
 *  org.bukkit.persistence.PersistentDataType
 *  org.bukkit.plugin.Plugin
 *  org.bukkit.plugin.java.JavaPlugin
 *  org.bukkit.scheduler.BukkitTask
 *  org.bukkit.util.RayTraceResult
 *  org.bukkit.util.Transformation
 *  org.bukkit.util.Vector
 *  org.joml.AxisAngle4f
 *  org.joml.Vector3f
 *  org.joml.Vector3fc
 */
package net.redeorbit.admin;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

final class FloatingDisplays
implements Listener,
CommandExecutor,
TabCompleter {
    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private final JavaPlugin plugin;
    private final NamespacedKey markerKey;
    private final NamespacedKey idKey;
    private final NamespacedKey lineKey;
    private final File file;
    private final Map<String, Entry> entries = new TreeMap<String, Entry>(String.CASE_INSENSITIVE_ORDER);
    private final Map<String, List<Entity>> liveEntities = new HashMap<String, List<Entity>>();
    private final Map<String, BukkitTask> rotations = new HashMap<String, BukkitTask>();
    private final Map<String, float[]> animationState = new HashMap<String, float[]>();
    private final Map<UUID, BukkitTask> hitboxDebug = new HashMap<UUID, BukkitTask>();
    private final Map<String, PlayerProfile> skinCache = new ConcurrentHashMap<String, PlayerProfile>();
    private final Map<UUID, Long> clickCooldowns = new HashMap<UUID, Long>();

    FloatingDisplays(JavaPlugin javaPlugin) {
        this.plugin = javaPlugin;
        this.markerKey = new NamespacedKey((Plugin)javaPlugin, "floating_display");
        this.idKey = new NamespacedKey((Plugin)javaPlugin, "floating_display_id");
        this.lineKey = new NamespacedKey((Plugin)javaPlugin, "floating_display_line");
        this.file = new File(javaPlugin.getDataFolder(), "flutuantes.yml");
        this.load();
        Bukkit.getPluginManager().registerEvents((Listener)this, (Plugin)javaPlugin);
        Bukkit.getWorlds().forEach(this::spawnWorld);
    }

    void shutdown() {
        this.rotations.values().forEach(BukkitTask::cancel);
        this.rotations.clear();
        this.hitboxDebug.values().forEach(BukkitTask::cancel);
        this.hitboxDebug.clear();
    }

    private void load() {
        this.entries.clear();
        YamlConfiguration yamlConfiguration = YamlConfiguration.loadConfiguration((File)this.file);
        ConfigurationSection configurationSection = yamlConfiguration.getConfigurationSection("displays");
        if (configurationSection != null) {
            for (String string : configurationSection.getKeys(false)) {
                Number number;
                String string2 = "displays." + string;
                Entry entry = new Entry();
                entry.id = string;
                entry.world = yamlConfiguration.getString(string2 + ".world", "");
                entry.x = yamlConfiguration.getDouble(string2 + ".x");
                entry.y = yamlConfiguration.getDouble(string2 + ".y");
                entry.z = yamlConfiguration.getDouble(string2 + ".z");
                entry.yaw = (float)yamlConfiguration.getDouble(string2 + ".yaw");
                entry.pitch = (float)yamlConfiguration.getDouble(string2 + ".pitch");
                entry.item = yamlConfiguration.getString(string2 + ".item", "NETHER_STAR");
                entry.headOwner = yamlConfiguration.getString(string2 + ".cabeca-jogador", "");
                entry.title = yamlConfiguration.getString(string2 + ".texto", "<light_purple>Selecione um modo</light_purple>");
                entry.lineScales.clear();
                for (Object e : yamlConfiguration.getList(string2 + ".escala-linhas", List.of())) {
                    if (!(e instanceof Number)) continue;
                    number = (Number)e;
                    entry.lineScales.add(Float.valueOf(Math.max(0.5f, Math.min(3.0f, number.floatValue()))));
                }
                entry.scale = (float)yamlConfiguration.getDouble(string2 + ".escala", 1.5);
                entry.textScale = (float)yamlConfiguration.getDouble(string2 + ".escala-texto", 1.0);
                entry.rotating = yamlConfiguration.getBoolean(string2 + ".girando", true);
                entry.degrees = (float)yamlConfiguration.getDouble(string2 + ".graus-por-segundo", 45.0);
                entry.floating = yamlConfiguration.getBoolean(string2 + ".flutuando", true);
                entry.floatAmplitude = (float)Math.max(0.0, Math.min(0.3, yamlConfiguration.getDouble(string2 + ".amplitude-flutuacao", 0.08)));
                entry.glint = yamlConfiguration.getBoolean(string2 + ".brilho", false);
                entry.shadow = yamlConfiguration.getBoolean(string2 + ".sombra", true);
                entry.background = yamlConfiguration.getBoolean(string2 + ".fundo", false);
                entry.action = yamlConfiguration.getString(string2 + ".acao", "modos");
                entry.placed = yamlConfiguration.getBoolean(string2 + ".posicionado", true);
                entry.interaction = yamlConfiguration.getBoolean(string2 + ".interacao.ativada", true);
                entry.customHitbox = yamlConfiguration.getBoolean(string2 + ".interacao.personalizada", false);
                entry.hitboxWidth = (float)yamlConfiguration.getDouble(string2 + ".interacao.largura", 0.0);
                entry.hitboxHeight = (float)yamlConfiguration.getDouble(string2 + ".interacao.altura", 0.0);
                entry.hitboxDepth = (float)yamlConfiguration.getDouble(string2 + ".interacao.profundidade", 0.2);
                entry.hitboxTolerance = (float)yamlConfiguration.getDouble(string2 + ".interacao.tolerancia", 0.03);
                entry.maxClickDistance = (float)yamlConfiguration.getDouble(string2 + ".interacao.distancia-maxima", 4.5);
                entry.clickableText = yamlConfiguration.getBoolean(string2 + ".interacao.texto-clicavel", false);
                entry.textGap = yamlConfiguration.getDouble(string2 + ".posicionamento.distancia-item-texto", 0.12);
                entry.lineSpacing = yamlConfiguration.getDouble(string2 + ".posicionamento.espacamento-linhas", 0.08);
                entry.textOffsetX = yamlConfiguration.getDouble(string2 + ".posicionamento.offset-x", 0.0);
                entry.textOffsetY = yamlConfiguration.getDouble(string2 + ".posicionamento.offset-y", 0.0);
                entry.manualTextPosition = yamlConfiguration.getString(string2 + ".posicionamento.modo", "AUTO").equalsIgnoreCase("MANUAL");
                for (Object e : yamlConfiguration.getList(string2 + ".linhas-offset-y", List.of())) {
                    if (!(e instanceof Number)) continue;
                    number = (Number)e;
                    entry.lineOffsetsY.add(number.doubleValue());
                }
                for (Object e : yamlConfiguration.getList(string2 + ".linhas-offset-x", List.of())) {
                    if (!(e instanceof Number)) continue;
                    number = (Number)e;
                    entry.lineOffsetsX.add(number.doubleValue());
                }
                for (Object e : yamlConfiguration.getList(string2 + ".linhas-espacamento", List.of())) {
                    if (!(e instanceof Number)) continue;
                    number = (Number)e;
                    entry.lineGaps.add(number.doubleValue());
                }
                entry.lineAlignments.addAll(yamlConfiguration.getStringList(string2 + ".linhas-alinhamento"));
                entry.lineVisible.addAll(yamlConfiguration.getBooleanList(string2 + ".linhas-visiveis"));
                if (yamlConfiguration.contains(string2 + ".modelo")) {
                    entry.model = yamlConfiguration.getInt(string2 + ".modelo");
                }
                if (FloatingDisplays.isLeaderboardId(string) || !FloatingDisplays.validId(string) || entry.world.isBlank()) continue;
                this.entries.put(string, entry);
            }
        }
        if (configurationSection != null && configurationSection.getKeys(false).stream().anyMatch(FloatingDisplays::isLeaderboardId)) {
            this.save();
        }
    }

    private boolean save() {
        YamlConfiguration yamlConfiguration = new YamlConfiguration();
        for (Entry entry : this.entries.values()) {
            String string = "displays." + entry.id;
            yamlConfiguration.set(string + ".world", (Object)entry.world);
            yamlConfiguration.set(string + ".x", (Object)entry.x);
            yamlConfiguration.set(string + ".y", (Object)entry.y);
            yamlConfiguration.set(string + ".z", (Object)entry.z);
            yamlConfiguration.set(string + ".yaw", (Object)Float.valueOf(entry.yaw));
            yamlConfiguration.set(string + ".pitch", (Object)Float.valueOf(entry.pitch));
            yamlConfiguration.set(string + ".item", (Object)entry.item);
            yamlConfiguration.set(string + ".texto", (Object)entry.title);
            yamlConfiguration.set(string + ".cabeca-jogador", (Object)(entry.headOwner.isBlank() ? null : entry.headOwner));
            yamlConfiguration.set(string + ".escala", (Object)Float.valueOf(entry.scale));
            yamlConfiguration.set(string + ".escala-texto", (Object)Float.valueOf(entry.textScale));
            yamlConfiguration.set(string + ".girando", (Object)entry.rotating);
            yamlConfiguration.set(string + ".graus-por-segundo", (Object)Float.valueOf(entry.degrees));
            yamlConfiguration.set(string + ".flutuando", (Object)entry.floating);
            yamlConfiguration.set(string + ".amplitude-flutuacao", (Object)Float.valueOf(entry.floatAmplitude));
            yamlConfiguration.set(string + ".brilho", (Object)entry.glint);
            yamlConfiguration.set(string + ".escala-linhas", entry.lineScales);
            yamlConfiguration.set(string + ".sombra", (Object)entry.shadow);
            yamlConfiguration.set(string + ".fundo", (Object)entry.background);
            yamlConfiguration.set(string + ".acao", (Object)entry.action);
            yamlConfiguration.set(string + ".posicionado", (Object)entry.placed);
            yamlConfiguration.set(string + ".posicionamento.modo", (Object)(entry.manualTextPosition ? "MANUAL" : "AUTO"));
            yamlConfiguration.set(string + ".posicionamento.distancia-item-texto", (Object)entry.textGap);
            yamlConfiguration.set(string + ".posicionamento.espacamento-linhas", (Object)entry.lineSpacing);
            yamlConfiguration.set(string + ".posicionamento.offset-x", (Object)entry.textOffsetX);
            yamlConfiguration.set(string + ".posicionamento.offset-y", (Object)entry.textOffsetY);
            yamlConfiguration.set(string + ".linhas-offset-y", entry.lineOffsetsY);
            yamlConfiguration.set(string + ".linhas-offset-x", entry.lineOffsetsX);
            yamlConfiguration.set(string + ".linhas-espacamento", entry.lineGaps);
            yamlConfiguration.set(string + ".linhas-alinhamento", entry.lineAlignments);
            yamlConfiguration.set(string + ".linhas-visiveis", entry.lineVisible);
            yamlConfiguration.set(string + ".interacao.ativada", (Object)entry.interaction);
            yamlConfiguration.set(string + ".interacao.personalizada", (Object)entry.customHitbox);
            yamlConfiguration.set(string + ".interacao.largura", (Object)Float.valueOf(entry.hitboxWidth));
            yamlConfiguration.set(string + ".interacao.altura", (Object)Float.valueOf(entry.hitboxHeight));
            yamlConfiguration.set(string + ".interacao.profundidade", (Object)Float.valueOf(entry.hitboxDepth));
            yamlConfiguration.set(string + ".interacao.tolerancia", (Object)Float.valueOf(entry.hitboxTolerance));
            yamlConfiguration.set(string + ".interacao.distancia-maxima", (Object)Float.valueOf(entry.maxClickDistance));
            yamlConfiguration.set(string + ".interacao.texto-clicavel", (Object)entry.clickableText);
            if (entry.model == null) continue;
            yamlConfiguration.set(string + ".modelo", (Object)entry.model);
        }
        try {
            yamlConfiguration.save(this.file);
            return true;
        }
        catch (IOException iOException) {
            this.plugin.getLogger().severe("N\u00e3o foi poss\u00edvel salvar flutuantes.yml: " + iOException.getMessage());
            return false;
        }
    }

    private void spawnWorld(World world) {
        for (Entry entry : this.entries.values()) {
            if (!entry.placed || !entry.world.equals(world.getName())) continue;
            this.spawn(entry);
        }
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent worldLoadEvent) {
        this.spawnWorld(worldLoadEvent.getWorld());
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent chunkLoadEvent) {
        for (Entity entity : chunkLoadEvent.getChunk().getEntities()) {
            Entry entry;
            if (!Boolean.TRUE.equals(entity.getPersistentDataContainer().get(this.markerKey, PersistentDataType.BOOLEAN))) continue;
            String string = (String)entity.getPersistentDataContainer().get(this.idKey, PersistentDataType.STRING);
            Entry entry2 = entry = string == null ? null : this.entries.get(string);
            if (entry == null || !entry.world.equals(chunkLoadEvent.getWorld().getName())) {
                entity.remove();
                continue;
            }
            List<Entity> list = this.liveEntities.get(string);
            if (list == null || !list.stream().noneMatch(entity2 -> entity2.getUniqueId().equals(entity.getUniqueId()))) continue;
            entity.remove();
        }
        for (Entry entry : this.entries.values()) {
            if (!entry.placed || !entry.rotating && !entry.floating || !this.inChunk(entry, chunkLoadEvent.getChunk())) continue;
            Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> {
                if (chunkLoadEvent.getWorld().isChunkLoaded(chunkLoadEvent.getChunk().getX(), chunkLoadEvent.getChunk().getZ())) {
                    this.spawn(entry);
                }
            });
        }
    }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent chunkUnloadEvent) {
        for (Entry entry : this.entries.values()) {
            if (!this.inChunk(entry, chunkUnloadEvent.getChunk())) continue;
            BukkitTask bukkitTask = this.rotations.remove(entry.id);
            if (bukkitTask != null) {
                bukkitTask.cancel();
            }
            this.liveEntities.remove(entry.id);
        }
    }

    private boolean inChunk(Entry entry, Chunk chunk) {
        return entry.world.equals(chunk.getWorld().getName()) && (int)Math.floor(entry.x) >> 4 == chunk.getX() && (int)Math.floor(entry.z) >> 4 == chunk.getZ();
    }

    @EventHandler(priority=EventPriority.HIGHEST, ignoreCancelled=true)
    public void onClick(PlayerInteractAtEntityEvent playerInteractAtEntityEvent) {
        String string;
        Interaction interaction;
        Object object;
        block8: {
            block7: {
                object = playerInteractAtEntityEvent.getRightClicked();
                if (!(object instanceof Interaction)) break block7;
                interaction = (Interaction)object;
                if (playerInteractAtEntityEvent.getHand() == EquipmentSlot.HAND) break block8;
            }
            return;
        }
        object = (String)interaction.getPersistentDataContainer().get(this.idKey, PersistentDataType.STRING);
        if (object == null) {
            return;
        }
        Entry entry = this.entries.get(object);
        Player player = playerInteractAtEntityEvent.getPlayer();
        Integer n = (Integer)interaction.getPersistentDataContainer().get(this.lineKey, PersistentDataType.INTEGER);
        if (entry == null || !entry.interaction && n == null || (n == null ? !this.validItemClick(player, entry) : !entry.clickableText || !this.validTextClick(player, entry, n))) {
            return;
        }
        long l = System.currentTimeMillis();
        Long l2 = this.clickCooldowns.put(player.getUniqueId(), l);
        if (l2 != null && l - l2 < 250L) {
            return;
        }
        playerInteractAtEntityEvent.setCancelled(true);
        String string2 = string = entry.action.equalsIgnoreCase("modos") ? "modos" : entry.action.replace("%player%", player.getName());
        if (!string.isBlank()) {
            player.performCommand(string);
        }
    }

    private boolean validTextClick(Player player, Entry entry, int n) {
        List<String> list = this.lines(entry);
        if (n < 0 || n >= list.size() || !player.getWorld().getName().equals(entry.world)) {
            return false;
        }
        float f = this.lineValue(entry.lineScales, n, entry.textScale);
        Location location = this.lineLocation(entry, n, this.animationState.getOrDefault(entry.id, new float[]{0.0f, 0.0f})[1]);
        Vector vector = player.getEyeLocation().toVector();
        Vector vector2 = player.getEyeLocation().getDirection().normalize();
        Vector vector3 = location.toVector().subtract(vector);
        double d = vector3.dot(vector2);
        if (d <= 0.0 || d > (double)entry.maxClickDistance) {
            return false;
        }
        double d2 = Math.max(0.25, (double)list.get(n).length() * 0.1 * (double)f);
        double d3 = vector.add(vector2.multiply(d)).distance(location.toVector());
        if (d3 > Math.max(0.18, d2 / 2.0) + (double)entry.hitboxTolerance) {
            return false;
        }
        RayTraceResult rayTraceResult = player.getWorld().rayTraceBlocks(player.getEyeLocation(), vector2, d, FluidCollisionMode.NEVER, true);
        return rayTraceResult == null || rayTraceResult.getHitPosition().distanceSquared(player.getEyeLocation().toVector()) + 0.01 >= d * d;
    }

    private Location lineLocation(Entry entry, int n, float f) {
        List<String> list = this.lines(entry);
        float[] fArray = new float[list.size()];
        for (int i = 0; i < fArray.length; ++i) {
            fArray[i] = this.lineValue(entry.lineScales, i, entry.textScale);
        }
        double d = (double)entry.scale * 0.5 + entry.textGap + entry.textOffsetY;
        for (int i = fArray.length - 1; i > n; --i) {
            d += (0.28 + entry.lineSpacing + this.lineValue(entry.lineGaps, i - 1, 0.0)) * (double)Math.max(fArray[i], fArray[i - 1]);
        }
        double d2 = entry.manualTextPosition ? this.lineValue(entry.lineOffsetsX, n, 0.0) : 0.0;
        double d3 = entry.manualTextPosition ? this.lineValue(entry.lineOffsetsY, n, 0.0) : 0.0;
        return new Location(Bukkit.getWorld((String)entry.world), entry.x + entry.textOffsetX + d2, entry.y + d + d3 + (double)f, entry.z);
    }

    private List<String> lines(Entry entry) {
        return entry.title.isBlank() ? List.of() : Arrays.asList(entry.title.split("\\|", -1));
    }

    private boolean lineValue(List<Boolean> list, int n, boolean bl) {
        return n < list.size() ? list.get(n) : bl;
    }

    private double lineValue(List<Double> list, int n, double d) {
        return n < list.size() ? list.get(n) : d;
    }

    private float lineValue(List<Float> list, int n, float f) {
        return n < list.size() ? list.get(n).floatValue() : f;
    }

    private String lineValue(List<String> list, int n, String string) {
        return n < list.size() ? list.get(n) : string;
    }

    private TextDisplay.TextAlignment alignment(String string) {
        return switch (string.toUpperCase(Locale.ROOT)) {
            case "LEFT", "ESQUERDA" -> TextDisplay.TextAlignment.LEFT;
            case "RIGHT", "DIREITA" -> TextDisplay.TextAlignment.RIGHT;
            default -> TextDisplay.TextAlignment.CENTER;
        };
    }

    private void applyHeadOwner(ItemStack itemStack, Entry entry) {
        String string = entry.headOwner;
        Object object = itemStack.getItemMeta();
        if (!(object instanceof SkullMeta)) {
            return;
        }
        SkullMeta skullMeta = (SkullMeta)object;
        skullMeta.setOwner(string);
        itemStack.setItemMeta((ItemMeta)skullMeta);
        object = string.toLowerCase(Locale.ROOT);
        PlayerProfile playerProfile = this.skinCache.get(object);
        if (playerProfile != null) {
            this.setSkullProfile(itemStack, playerProfile);
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously((Plugin)this.plugin, () -> this.lambda$applyHeadOwner$0(string, (String)object, entry));
    }

    private void setSkullProfile(ItemStack itemStack, PlayerProfile playerProfile) {
        ItemMeta itemMeta = itemStack.getItemMeta();
        if (!(itemMeta instanceof SkullMeta)) {
            return;
        }
        SkullMeta skullMeta = (SkullMeta)itemMeta;
        skullMeta.setPlayerProfile(playerProfile.clone());
        itemStack.setItemMeta((ItemMeta)skullMeta);
    }

    @EventHandler
    public void onDebugQuit(PlayerQuitEvent playerQuitEvent) {
        BukkitTask bukkitTask = this.hitboxDebug.remove(playerQuitEvent.getPlayer().getUniqueId());
        if (bukkitTask != null) {
            bukkitTask.cancel();
        }
    }

    private void toggleHitboxDebug(Player player, String string) {
        BukkitTask bukkitTask = this.hitboxDebug.remove(player.getUniqueId());
        if (bukkitTask != null) {
            bukkitTask.cancel();
            this.tell((CommandSender)player, "Debug de hitboxes desativado.");
            return;
        }
        BukkitTask bukkitTask2 = Bukkit.getScheduler().runTaskTimer((Plugin)this.plugin, () -> {
            if (!player.isOnline()) {
                BukkitTask bukkitTask = this.hitboxDebug.remove(player.getUniqueId());
                if (bukkitTask != null) {
                    bukkitTask.cancel();
                }
                return;
            }
            for (Entry entry : this.entries.values()) {
                Location location;
                if (!entry.placed || !entry.world.equals(player.getWorld().getName()) || !string.isBlank() && !entry.id.equalsIgnoreCase(string) || (location = new Location(player.getWorld(), entry.x, entry.y, entry.z)).distanceSquared(player.getLocation()) > 576.0) continue;
                float[] fArray = this.itemShape(entry.item);
                double d = entry.customHitbox && entry.hitboxWidth > 0.0f ? (double)entry.hitboxWidth : (double)(fArray[0] * entry.scale);
                double d2 = entry.customHitbox && entry.hitboxHeight > 0.0f ? (double)entry.hitboxHeight : (double)(fArray[1] * entry.scale);
                player.spawnParticle(Particle.END_ROD, location, 1, 0.0, 0.0, 0.0, 0.0);
                double[][] dArrayArray = new double[][]{{-d / 2.0, -d2 / 2.0}, {d / 2.0, -d2 / 2.0}, {d / 2.0, d2 / 2.0}, {-d / 2.0, d2 / 2.0}};
                for (double[] dArray : dArrayArray) {
                    Vector vector = new Location(player.getWorld(), entry.x, entry.y, entry.z, entry.yaw, entry.pitch).getDirection();
                    Vector vector2 = vector.clone().crossProduct(new Vector(0, 1, 0)).normalize();
                    Location location2 = location.clone().add(vector2.multiply(dArray[0])).add(0.0, dArray[1], 0.0);
                    player.spawnParticle(Particle.END_ROD, location2, 1, 0.0, 0.0, 0.0, 0.0);
                }
                Object object = this.lines(entry);
                for (int i = 0; i < object.size(); ++i) {
                    if (!this.lineValue(entry.lineVisible, i, true)) continue;
                    player.spawnParticle(Particle.PORTAL, this.lineLocation(entry, i, 0.0f), 1, 0.0, 0.0, 0.0, 0.0);
                }
            }
        }, 1L, 5L);
        this.hitboxDebug.put(player.getUniqueId(), bukkitTask2);
        this.tell((CommandSender)player, "Debug de hitboxes ativo. Use /flutuante debug hitbox para desligar.");
    }

    private void removeLineSettings(Entry entry, int n) {
        if (n < entry.lineScales.size()) {
            entry.lineScales.remove(n);
        }
        if (n < entry.lineOffsetsY.size()) {
            entry.lineOffsetsY.remove(n);
        }
        if (n < entry.lineOffsetsX.size()) {
            entry.lineOffsetsX.remove(n);
        }
        if (n < entry.lineGaps.size()) {
            entry.lineGaps.remove(n);
        }
        if (n < entry.lineAlignments.size()) {
            entry.lineAlignments.remove(n);
        }
        if (n < entry.lineVisible.size()) {
            entry.lineVisible.remove(n);
        }
    }

    private void refreshHead(Entry entry, String string, PlayerProfile playerProfile) {
        if (this.entries.get(entry.id) != entry || !entry.headOwner.equalsIgnoreCase(string)) {
            return;
        }
        for (Entity entity : this.liveEntities.getOrDefault(entry.id, List.of())) {
            ItemStack itemStack;
            ItemDisplay itemDisplay;
            if (!(entity instanceof ItemDisplay) || !(itemDisplay = (ItemDisplay)entity).isValid() || (itemStack = itemDisplay.getItemStack()).getType() != Material.PLAYER_HEAD) continue;
            this.setSkullProfile(itemStack, playerProfile);
            itemDisplay.setItemStack(itemStack);
        }
    }

    private boolean validItemClick(Player player, Entry entry) {
        if (!player.getWorld().getName().equals(entry.world)) {
            return false;
        }
        Location location = new Location(player.getWorld(), entry.x, entry.y, entry.z);
        float f = this.animationState.getOrDefault(entry.id, new float[]{0.0f, 0.0f})[1];
        location.add(0.0, (double)f, 0.0);
        Location location2 = player.getEyeLocation();
        Vector vector = location2.getDirection().normalize();
        Vector vector2 = new Location(player.getWorld(), entry.x, entry.y, entry.z, entry.yaw, entry.pitch).getDirection().rotateAroundY(Math.toRadians(this.animationState.getOrDefault(entry.id, new float[]{0.0f, 0.0f})[0])).normalize();
        double d = vector.dot(vector2);
        if (Math.abs(d) < 1.0E-5) {
            return false;
        }
        double d2 = location.toVector().subtract(location2.toVector()).dot(vector2) / d;
        if (d2 <= 0.0 || d2 > (double)entry.maxClickDistance) {
            return false;
        }
        Vector vector3 = location2.toVector().add(vector.clone().multiply(d2));
        Vector vector4 = vector2.clone().crossProduct(new Vector(0, 1, 0)).normalize();
        if (vector4.lengthSquared() < 0.01) {
            vector4 = new Vector(1, 0, 0);
        }
        Vector vector5 = new Vector(0, 1, 0);
        Vector vector6 = vector3.subtract(location.toVector());
        float[] fArray = this.itemShape(entry.item);
        double d3 = entry.customHitbox && entry.hitboxWidth > 0.0f ? (double)entry.hitboxWidth : (double)(fArray[0] * entry.scale);
        double d4 = entry.customHitbox && entry.hitboxHeight > 0.0f ? (double)entry.hitboxHeight : (double)(fArray[1] * entry.scale);
        double d5 = entry.customHitbox ? Math.max(0.01, (double)entry.hitboxDepth) : (double)(fArray[2] * entry.scale);
        double d6 = Math.abs(vector6.dot(vector4));
        double d7 = Math.abs(vector6.dot(vector5));
        double d8 = Math.abs(vector6.dot(vector2));
        if (d6 > d3 / 2.0 + (double)entry.hitboxTolerance || d7 > d4 / 2.0 + (double)entry.hitboxTolerance || d8 > d5 / 2.0 + (double)entry.hitboxTolerance) {
            return false;
        }
        RayTraceResult rayTraceResult = player.getWorld().rayTraceBlocks(location2, vector, d2, FluidCollisionMode.NEVER, true);
        return rayTraceResult == null || rayTraceResult.getHitPosition().distanceSquared(location2.toVector()) + 0.01 >= d2 * d2;
    }

    private float[] itemShape(String string) {
        Material material = Material.matchMaterial((String)string);
        if (material == null) {
            return new float[]{0.55f, 0.55f, 0.18f};
        }
        String string2 = material.name();
        if (string2.endsWith("SWORD") || string2.endsWith("PICKAXE") || string2.endsWith("AXE") || string2.endsWith("SHOVEL") || string2.endsWith("HOE") || string2.contains("ROD") || string2.equals("TRIDENT")) {
            return new float[]{0.38f, 0.9f, 0.12f};
        }
        if (string2.endsWith("CHESTPLATE") || string2.endsWith("HELMET") || string2.endsWith("SKULL") || string2.endsWith("HEAD") || string2.equals("PLAYER_HEAD")) {
            return new float[]{0.62f, 0.62f, 0.5f};
        }
        return new float[]{0.68f, 0.68f, 0.24f};
    }

    private void removeLive(String string) {
        BukkitTask bukkitTask = this.rotations.remove(string);
        if (bukkitTask != null) {
            bukkitTask.cancel();
        }
        List<Entity> list = this.liveEntities.remove(string);
        this.animationState.remove(string);
        if (list != null) {
            list.forEach(Entity::remove);
        }
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (!string.equals(entity.getPersistentDataContainer().get(this.idKey, PersistentDataType.STRING)) || !Boolean.TRUE.equals(entity.getPersistentDataContainer().get(this.markerKey, PersistentDataType.BOOLEAN))) continue;
                entity.remove();
            }
        }
    }

    private void tag(Entity entity, Entry entry) {
        entity.getPersistentDataContainer().set(this.markerKey, PersistentDataType.BOOLEAN, (Object)true);
        entity.getPersistentDataContainer().set(this.idKey, PersistentDataType.STRING, (Object)entry.id);
        entity.setPersistent(true);
        entity.setInvulnerable(true);
        entity.setSilent(true);
        entity.setGravity(false);
    }

    private void spawn(Entry entry) {
        Object object;
        Location location;
        Object object2;
        Object object3;
        Object object4;
        int n;
        ItemMeta itemMeta;
        World world = Bukkit.getWorld((String)entry.world);
        if (world == null || !entry.placed) {
            return;
        }
        this.removeLive(entry.id);
        Location location2 = new Location(world, entry.x, entry.y, entry.z, entry.yaw, entry.pitch);
        Material material = Material.matchMaterial((String)entry.item);
        if (material == null || !material.isItem() || material.isAir()) {
            material = Material.NETHER_STAR;
        }
        ItemStack itemStack = new ItemStack(material);
        if (material == Material.PLAYER_HEAD && !entry.headOwner.isBlank()) {
            this.applyHeadOwner(itemStack, entry);
        }
        if (entry.glint && (itemMeta = itemStack.getItemMeta()) != null) {
            itemMeta.setEnchantmentGlintOverride(Boolean.valueOf(true));
            itemStack.setItemMeta(itemMeta);
        }
        if (entry.model != null && (itemMeta = itemStack.getItemMeta()) != null) {
            itemMeta.setCustomModelData(entry.model);
            itemStack.setItemMeta(itemMeta);
        }
        itemMeta = (ItemDisplay)world.spawnEntity(location2, EntityType.ITEM_DISPLAY);
        itemMeta.setItemStack(itemStack);
        itemMeta.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
        itemMeta.setBillboard(Display.Billboard.FIXED);
        itemMeta.setViewRange(1.0f);
        itemMeta.setShadowRadius(0.0f);
        itemMeta.setInterpolationDelay(0);
        itemMeta.setInterpolationDuration(2);
        itemMeta.setTransformation(this.transformation(entry, 0.0f, 0.0f));
        this.tag((Entity)itemMeta, entry);
        ArrayList arrayList = entry.title.isBlank() ? new ArrayList() : new ArrayList<String>(Arrays.asList(entry.title.split("\\|", -1)));
        ArrayList<TextDisplay> arrayList2 = new ArrayList<TextDisplay>();
        ArrayList<Location> arrayList3 = new ArrayList<Location>();
        float[] fArray = new float[arrayList.size()];
        for (int i = 0; i < arrayList.size(); ++i) {
            float f;
            fArray[i] = f = i < entry.lineScales.size() ? entry.lineScales.get(i).floatValue() : entry.textScale;
        }
        double d = (double)entry.scale * 0.5 + entry.textGap + entry.textOffsetY;
        double[] dArray = new double[arrayList.size()];
        for (n = arrayList.size() - 1; n >= 0; --n) {
            dArray[n] = d + this.lineValue(entry.lineOffsetsY, n, 0.0);
            if (n <= 0) continue;
            d += (0.28 + entry.lineSpacing + this.lineValue(entry.lineGaps, n - 1, 0.0)) * (double)Math.max(fArray[n], fArray[n - 1]);
        }
        for (n = 0; n < arrayList.size(); ++n) {
            if (!this.lineValue(entry.lineVisible, n, true)) continue;
            double d2 = entry.manualTextPosition ? this.lineValue(entry.lineOffsetsX, n, 0.0) : 0.0;
            double d3 = entry.manualTextPosition ? this.lineValue(entry.lineOffsetsY, n, 0.0) : 0.0;
            object4 = location2.clone().add(entry.textOffsetX + d2, dArray[n] + d3, 0.0);
            object3 = (TextDisplay)world.spawnEntity(object4, EntityType.TEXT_DISPLAY);
            object3.text(this.displayText(entry, (String)arrayList.get(n)));
            object3.setBillboard(Display.Billboard.CENTER);
            object3.setAlignment(this.alignment(this.lineValue(entry.lineAlignments, n, "CENTER")));
            object3.setLineWidth(300);
            object3.setShadowed(entry.shadow);
            object3.setSeeThrough(false);
            object3.setDefaultBackground(entry.background);
            object3.setBackgroundColor(entry.background ? Color.fromARGB((int)110, (int)12, (int)8, (int)22) : Color.fromARGB((int)0, (int)0, (int)0, (int)0));
            object3.setInterpolationDelay(0);
            object3.setInterpolationDuration(2);
            object3.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(fArray[n]), new AxisAngle4f()));
            object3.setViewRange(1.0f);
            object3.setShadowRadius(0.0f);
            this.tag((Entity)object3, entry);
            arrayList2.add((TextDisplay)object3);
            if (!entry.clickableText) continue;
            object2 = Math.max(0.25, Math.min(8.0, (double)((String)arrayList.get(n)).length() * 0.1 * (double)fArray[n]));
            location = (Interaction)world.spawnEntity(object4.clone().subtract(0.0, 0.12 * (double)fArray[n], 0.0), EntityType.INTERACTION);
            location.setInteractionWidth((float)object2);
            location.setInteractionHeight(Math.max(0.2f, 0.28f * fArray[n]));
            location.setResponsive(true);
            this.tag((Entity)location, entry);
            location.getPersistentDataContainer().set(this.lineKey, PersistentDataType.INTEGER, (Object)n);
            arrayList3.add(location);
        }
        Interaction interaction = null;
        if (entry.interaction) {
            float[] fArray2 = this.itemShape(entry.item);
            float f = entry.customHitbox && entry.hitboxWidth > 0.0f ? entry.hitboxWidth : fArray2[0] * entry.scale;
            float f2 = entry.customHitbox && entry.hitboxHeight > 0.0f ? entry.hitboxHeight : fArray2[1] * entry.scale;
            object = location2.clone().subtract(0.0, (double)f2 / 2.0, 0.0);
            interaction = (Interaction)world.spawnEntity(object, EntityType.INTERACTION);
            interaction.setInteractionWidth(Math.max(0.1f, f));
            interaction.setInteractionHeight(Math.max(0.1f, f2));
            interaction.setResponsive(true);
            this.tag((Entity)interaction, entry);
        }
        ArrayList<Object> arrayList4 = new ArrayList<Object>();
        if (itemMeta != null) {
            arrayList4.add(itemMeta);
        }
        arrayList4.addAll(arrayList2);
        arrayList4.addAll(arrayList3);
        if (interaction != null) {
            arrayList4.add(interaction);
        }
        this.liveEntities.put(entry.id, arrayList4);
        this.animationState.put(entry.id, new float[]{0.0f, 0.0f});
        if (entry.rotating || entry.floating) {
            ItemMeta itemMeta2 = itemMeta;
            Interaction interaction2 = interaction;
            object = new float[]{0.0f};
            object4 = new float[]{0.0f};
            object3 = this.itemShape(entry.item);
            object2 = entry.customHitbox && entry.hitboxHeight > 0.0f ? (reference)entry.hitboxHeight : object3[1] * entry.scale;
            location = interaction == null ? null : location2.clone().subtract(0.0, (double)object2 / 2.0, 0.0);
            this.rotations.put(entry.id, Bukkit.getScheduler().runTaskTimer((Plugin)this.plugin, () -> this.lambda$spawn$0((ItemDisplay)itemMeta2, entry, (float[])object, (float[])object4, arrayList2, interaction2, location), 1L, 1L));
        }
    }

    private Component displayText(Entry entry, String string) {
        return MINI.deserialize((Object)string);
    }

    private static boolean isLeaderboardId(String string) {
        return string.equalsIgnoreCase("rk-abates") || string.equalsIgnoreCase("rk-kd") || string.equalsIgnoreCase("rk-streak");
    }

    private Transformation transformation(Entry entry, float f, float f2) {
        return new Transformation(new Vector3f(0.0f, f2, 0.0f), new AxisAngle4f(f, 0.0f, 1.0f, 0.0f), new Vector3f(entry.scale, entry.scale, entry.scale), new AxisAngle4f());
    }

    private boolean manage(CommandSender commandSender) {
        if (commandSender.hasPermission("orbitdisplay.manage")) {
            return true;
        }
        commandSender.sendMessage("\u00a7dOrbit \u00a78\u00bb \u00a7cVoc\u00ea n\u00e3o tem permiss\u00e3o para editar displays.");
        return false;
    }

    private void tell(CommandSender commandSender, String string) {
        commandSender.sendMessage("\u00a7dOrbit \u00a78\u00bb \u00a7f" + string);
    }

    private static boolean validId(String string) {
        return string.matches("[a-zA-Z0-9_-]{1,32}");
    }

    private Entry find(CommandSender commandSender, String string) {
        Entry entry = this.entries.get(string);
        if (entry == null) {
            this.tell(commandSender, "Display n\u00e3o encontrado. Use /flutuante listar.");
        }
        return entry;
    }

    public boolean onCommand(CommandSender commandSender, Command command, String string, String[] stringArray) {
        String string2;
        block110: {
            Player player;
            block112: {
                block111: {
                    if (!this.manage(commandSender)) {
                        return true;
                    }
                    if (stringArray.length >= 2 && stringArray[0].equalsIgnoreCase("debug") && stringArray[1].equalsIgnoreCase("hitbox")) {
                        if (!(commandSender instanceof Player)) {
                            this.tell(commandSender, "Use dentro do jogo.");
                            return true;
                        }
                        Player player2 = (Player)commandSender;
                        this.toggleHitboxDebug(player2, stringArray.length >= 3 ? stringArray[2] : "");
                        return true;
                    }
                    if (stringArray.length == 0 || stringArray[0].equalsIgnoreCase("ajuda")) {
                        this.tell(commandSender, "/flutuante criar <id> <item> | texto <id> <MiniMessage; use | para quebrar linha>");
                        this.tell(commandSender, "item <id> <item> | modelo <id> <id-do-modelo> | escala <id> <0.2-5> | textoescala <id> <0.5-3> | girar <id> <on|off> [graus/s]");
                        this.tell(commandSender, "brilho <id> <on|off> | flutuar <id> <on|off> [amplitude 0-0.3]");
                        this.tell(commandSender, "linha <id> adicionar <texto> | remover <n> | mover <origem> <destino> | <n> <texto> | linhatamanho <id> <n> <0.5-3> | visibilidadelinha <id> <n> <on|off>");
                        this.tell(commandSender, "cabeca <id> <nick> | item <id> player_head skin <nick> | espacamento <id> <item-texto> <linhas> | linhaposicao <id> <n> <x> <y> | alinhamento <id> <n> <left|center|right>");
                        this.tell(commandSender, "hitbox <id> auto|<largura> <altura> <profundidade> | interacao <id> <on|off> | distancia <id> <blocos> | textoclicavel <id> <on|off> | debug hitbox [id]");
                        this.tell(commandSender, "acao <id> modos|<comando-sem-barra> | mover/movehere <id> | fundo <id> <on|off> | sombra <id> <on|off>");
                        this.tell(commandSender, "listar | remover <id>. Comandos executam como jogador que clicar.");
                        return true;
                    }
                    string2 = stringArray[0].toLowerCase(Locale.ROOT);
                    if (string2.equals("listar")) {
                        this.tell(commandSender, (String)(this.entries.isEmpty() ? "Nenhum display criado." : "Displays: " + String.join((CharSequence)", ", this.entries.keySet())));
                        return true;
                    }
                    if (!string2.equals("criar")) break block110;
                    if (!(commandSender instanceof Player)) break block111;
                    player = (Player)commandSender;
                    if (stringArray.length == 3) break block112;
                }
                this.tell(commandSender, "Use dentro do jogo: /flutuante criar <id> <item>.");
                return true;
            }
            String string3 = stringArray[1];
            Material material = Material.matchMaterial((String)stringArray[2]);
            if (!FloatingDisplays.validId(string3) || this.entries.containsKey(string3) || material == null || !material.isItem() || material.isAir()) {
                this.tell(commandSender, "ID inv\u00e1lido/repetido ou item desconhecido.");
                return true;
            }
            Location location = player.getLocation().clone().add(player.getLocation().getDirection().normalize().multiply(2.5)).add(0.0, 1.2, 0.0);
            Entry entry = new Entry();
            entry.id = string3;
            entry.world = location.getWorld().getName();
            entry.x = location.getX();
            entry.y = location.getY();
            entry.z = location.getZ();
            entry.yaw = location.getYaw();
            entry.pitch = 0.0f;
            entry.item = material.name();
            entry.title = "<gradient:#a855f7:#e879f9>SELECIONE UM MODO</gradient>|<gray>Clique para abrir o seletor</gray>";
            entry.scale = 1.5f;
            entry.textScale = 1.0f;
            entry.rotating = true;
            entry.degrees = 45.0f;
            entry.shadow = true;
            entry.background = false;
            entry.action = "modos";
            this.entries.put(string3, entry);
            if (this.save()) {
                this.spawn(entry);
                this.tell(commandSender, "Display '" + string3 + "' criado. Edite texto, item, escala, rota\u00e7\u00e3o e a\u00e7\u00e3o.");
            } else {
                this.entries.remove(string3);
            }
            return true;
        }
        if (string2.equals("remover") && stringArray.length == 2) {
            Entry entry = this.find(commandSender, stringArray[1]);
            if (entry != null) {
                this.entries.remove(entry.id);
                this.removeLive(entry.id);
                if (this.save()) {
                    this.tell(commandSender, "Display removido.");
                }
            }
            return true;
        }
        if ((string2.equals("mover") || string2.equals("movehere")) && stringArray.length == 2) {
            Entry entry = this.find(commandSender, stringArray[1]);
            if (entry == null) {
                return true;
            }
            if (!(commandSender instanceof Player)) {
                this.tell(commandSender, "Use dentro do jogo.");
                return true;
            }
            Player player = (Player)commandSender;
            Location location = player.getLocation();
            entry.world = location.getWorld().getName();
            entry.x = location.getX();
            entry.y = location.getY() + 1.2;
            entry.z = location.getZ();
            entry.yaw = location.getYaw();
            entry.pitch = 0.0f;
            entry.placed = true;
            if (this.save()) {
                this.spawn(entry);
                this.tell(commandSender, "Display movido para sua posi\u00e7\u00e3o.");
            }
            return true;
        }
        if (stringArray.length < 3) {
            this.tell(commandSender, "Argumentos incompletos. Use /flutuante ajuda.");
            return true;
        }
        Entry entry = this.find(commandSender, stringArray[1]);
        if (entry == null) {
            return true;
        }
        try {
            switch (string2) {
                case "texto": {
                    entry.title = String.join((CharSequence)" ", Arrays.copyOfRange(stringArray, 2, stringArray.length));
                    if (entry.title.length() <= 500) break;
                    this.tell(commandSender, "Texto excede 500 caracteres.");
                    return true;
                }
                case "linha": {
                    if (stringArray.length < 4) {
                        this.tell(commandSender, "Use linha <id> adicionar <texto>, remover <n> ou <n> <texto>.");
                        return true;
                    }
                    ArrayList<String> arrayList = new ArrayList<String>(entry.title.isBlank() ? List.of() : Arrays.asList(entry.title.split("\\|", -1)));
                    if (stringArray[2].equalsIgnoreCase("mover")) {
                        if (stringArray.length != 5) {
                            this.tell(commandSender, "Use linha <id> mover <origem> <destino>.");
                            return true;
                        }
                        int n = Integer.parseInt(stringArray[3]) - 1;
                        int n2 = Integer.parseInt(stringArray[4]) - 1;
                        if (n < 0 || n >= arrayList.size() || n2 < 0 || n2 >= arrayList.size()) {
                            this.tell(commandSender, "Linha inexistente.");
                            return true;
                        }
                        String string4 = (String)arrayList.remove(n);
                        arrayList.add(n2, string4);
                        this.moveLineSettings(entry, n, n2);
                        entry.title = String.join((CharSequence)"|", arrayList);
                        break;
                    }
                    if (stringArray[2].equalsIgnoreCase("remover")) {
                        int n = Integer.parseInt(stringArray[3]) - 1;
                        if (n < 0 || n >= arrayList.size()) {
                            this.tell(commandSender, "Linha inexistente.");
                            return true;
                        }
                        arrayList.remove(n);
                        this.removeLineSettings(entry, n);
                        entry.title = String.join((CharSequence)"|", arrayList);
                        break;
                    }
                    String string5 = String.join((CharSequence)" ", Arrays.copyOfRange(stringArray, 3, stringArray.length));
                    if (stringArray[2].equalsIgnoreCase("adicionar")) {
                        arrayList.add(string5);
                    } else {
                        int n = Integer.parseInt(stringArray[2]) - 1;
                        if (n < 0 || n >= arrayList.size()) {
                            this.tell(commandSender, "Linha inexistente.");
                            return true;
                        }
                        arrayList.set(n, string5);
                    }
                    entry.title = String.join((CharSequence)"|", arrayList);
                    if (entry.title.length() <= 500) break;
                    this.tell(commandSender, "Texto excede 500 caracteres.");
                    return true;
                }
                case "linhatamanho": {
                    if (stringArray.length != 4) {
                        this.tell(commandSender, "Use linhatamanho <id> <n> <0.5-3>.");
                        return true;
                    }
                    int n = Integer.parseInt(stringArray[2]) - 1;
                    List<String> list = Arrays.asList(entry.title.split("\\|", -1));
                    float f = Float.parseFloat(stringArray[3]);
                    if (n < 0 || n >= list.size()) {
                        this.tell(commandSender, "Linha inexistente.");
                        return true;
                    }
                    if (f < 0.5f || f > 3.0f) {
                        this.tell(commandSender, "Escala permitida: 0.5 a 3.");
                        return true;
                    }
                    while (entry.lineScales.size() < list.size()) {
                        entry.lineScales.add(Float.valueOf(entry.textScale));
                    }
                    entry.lineScales.set(n, Float.valueOf(f));
                    break;
                }
                case "fundotexto": {
                    entry.background = this.parseToggle(stringArray[2]);
                    break;
                }
                case "item": {
                    if (stringArray.length == 5 && stringArray[2].equalsIgnoreCase("player_head") && stringArray[3].equalsIgnoreCase("skin")) {
                        if (!stringArray[4].matches("[A-Za-z0-9_]{1,16}")) {
                            this.tell(commandSender, "Nick de skin inv\u00e1lido. Use um nome de jogador com at\u00e9 16 caracteres.");
                            return true;
                        }
                        entry.item = "PLAYER_HEAD";
                        entry.headOwner = stringArray[4];
                        entry.model = null;
                        break;
                    }
                    Material material = Material.matchMaterial((String)stringArray[2]);
                    if (material == null || !material.isItem() || material.isAir()) {
                        this.tell(commandSender, "Item desconhecido.");
                        return true;
                    }
                    entry.item = material.name();
                    entry.headOwner = "";
                    entry.model = null;
                    break;
                }
                case "cabeca": {
                    if (stringArray.length != 3 || !stringArray[2].matches("[A-Za-z0-9_]{1,16}")) {
                        this.tell(commandSender, "Use /flutuante cabeca <id> <nick> com nick v\u00e1lido.");
                        return true;
                    }
                    entry.item = "PLAYER_HEAD";
                    entry.headOwner = stringArray[2];
                    entry.model = null;
                    break;
                }
                case "espacamento": {
                    if (stringArray.length != 4) {
                        this.tell(commandSender, "Use espacamento <id> <distancia-item-texto> <espacamento-linhas>.");
                        return true;
                    }
                    entry.textGap = this.bounded(stringArray[2], -1.0, 5.0);
                    entry.lineSpacing = this.bounded(stringArray[3], -0.25, 2.0);
                    break;
                }
                case "linhaposicao": {
                    if (stringArray.length != 5) {
                        this.tell(commandSender, "Use linhaposicao <id> <linha> <offset-x> <offset-y>.");
                        return true;
                    }
                    int n = Integer.parseInt(stringArray[2]) - 1;
                    this.ensureLine(entry, n);
                    entry.lineOffsetsX.set(n, this.bounded(stringArray[3], -10.0, 10.0));
                    entry.lineOffsetsY.set(n, this.bounded(stringArray[4], -10.0, 10.0));
                    entry.manualTextPosition = true;
                    break;
                }
                case "alinhamento": {
                    if (stringArray.length != 4) {
                        this.tell(commandSender, "Use alinhamento <id> <linha> <left|center|right>.");
                        return true;
                    }
                    int n = Integer.parseInt(stringArray[2]) - 1;
                    this.ensureLine(entry, n);
                    String string6 = stringArray[3].toUpperCase(Locale.ROOT);
                    if (!Set.of("LEFT", "CENTER", "RIGHT", "ESQUERDA", "CENTRO", "DIREITA").contains(string6)) {
                        this.tell(commandSender, "Alinhamento: left, center ou right.");
                        return true;
                    }
                    entry.lineAlignments.set(n, string6);
                    break;
                }
                case "visibilidadelinha": {
                    if (stringArray.length != 4) {
                        this.tell(commandSender, "Use visibilidadelinha <id> <linha> <on|off>.");
                        return true;
                    }
                    int n = Integer.parseInt(stringArray[2]) - 1;
                    this.ensureLine(entry, n);
                    entry.lineVisible.set(n, this.parseToggle(stringArray[3]));
                    break;
                }
                case "posicionamentotexto": {
                    if (!Set.of("auto", "manual").contains(stringArray[2].toLowerCase(Locale.ROOT))) {
                        this.tell(commandSender, "Use auto ou manual.");
                        return true;
                    }
                    entry.manualTextPosition = stringArray[2].equalsIgnoreCase("manual");
                    break;
                }
                case "offsettexto": {
                    if (stringArray.length != 4) {
                        this.tell(commandSender, "Use offsettexto <id> <x> <y>.");
                        return true;
                    }
                    entry.textOffsetX = this.bounded(stringArray[2], -10.0, 10.0);
                    entry.textOffsetY = this.bounded(stringArray[3], -10.0, 10.0);
                    break;
                }
                case "interacao": {
                    entry.interaction = this.parseToggle(stringArray[2]);
                    break;
                }
                case "textoclicavel": {
                    entry.clickableText = this.parseToggle(stringArray[2]);
                    break;
                }
                case "distancia": {
                    float f = Float.parseFloat(stringArray[2]);
                    if (f < 1.0f || f > 8.0f) {
                        throw new IllegalArgumentException();
                    }
                    entry.maxClickDistance = f;
                    break;
                }
                case "hitbox": {
                    if (stringArray[2].equalsIgnoreCase("auto")) {
                        entry.customHitbox = false;
                        entry.hitboxWidth = 0.0f;
                        entry.hitboxHeight = 0.0f;
                        break;
                    }
                    if (stringArray.length != 5) {
                        this.tell(commandSender, "Use hitbox <id> auto ou hitbox <id> <largura> <altura> <profundidade>.");
                        return true;
                    }
                    entry.customHitbox = true;
                    entry.hitboxWidth = (float)this.bounded(stringArray[2], 0.1, 8.0);
                    entry.hitboxHeight = (float)this.bounded(stringArray[3], 0.1, 8.0);
                    entry.hitboxDepth = (float)this.bounded(stringArray[4], 0.01, 4.0);
                    break;
                }
                case "modelo": {
                    int n = Integer.parseInt(stringArray[2]);
                    if (n < 0) {
                        this.tell(commandSender, "ID de modelo deve ser positivo.");
                        return true;
                    }
                    entry.model = n;
                    break;
                }
                case "escala": {
                    float f = Float.parseFloat(stringArray[2]);
                    if (f < 0.2f || f > 5.0f) {
                        this.tell(commandSender, "Escala permitida: 0.2 a 5.");
                        return true;
                    }
                    entry.scale = f;
                    break;
                }
                case "textoescala": {
                    float f = Float.parseFloat(stringArray[2]);
                    if (f < 0.5f || f > 3.0f) {
                        this.tell(commandSender, "Escala do texto permitida: 0.5 a 3.");
                        return true;
                    }
                    entry.textScale = f;
                    break;
                }
                case "girar": {
                    boolean bl;
                    entry.rotating = bl = this.parseToggle(stringArray[2]);
                    if (stringArray.length < 4) break;
                    entry.degrees = Float.parseFloat(stringArray[3]);
                    if (!(entry.degrees < 1.0f) && !(entry.degrees > 360.0f)) break;
                    this.tell(commandSender, "Velocidade: 1 a 360 graus por segundo.");
                    return true;
                }
                case "brilho": {
                    entry.glint = this.parseToggle(stringArray[2]);
                    break;
                }
                case "flutuar": {
                    boolean bl = this.parseToggle(stringArray[2]);
                    float f = entry.floatAmplitude;
                    if (stringArray.length >= 4 && ((f = Float.parseFloat(stringArray[3])) < 0.0f || f > 0.3f)) {
                        this.tell(commandSender, "Amplitude permitida: 0 a 0.3 blocos.");
                        return true;
                    }
                    entry.floating = bl;
                    entry.floatAmplitude = f;
                    break;
                }
                case "acao": {
                    String string7 = String.join((CharSequence)" ", Arrays.copyOfRange(stringArray, 2, stringArray.length)).replaceFirst("^/", "");
                    if (!string7.matches("[A-Za-z0-9_:-]+(?: [A-Za-z0-9_:%.-]+)*")) {
                        this.tell(commandSender, "Comando inv\u00e1lido. N\u00e3o use barra inicial; exemplo: modos.");
                        return true;
                    }
                    entry.action = string7;
                    break;
                }
                case "fundo": {
                    entry.background = this.parseToggle(stringArray[2]);
                    break;
                }
                case "sombra": {
                    entry.shadow = this.parseToggle(stringArray[2]);
                    break;
                }
                default: {
                    this.tell(commandSender, "Subcomando desconhecido. Use /flutuante ajuda.");
                    return true;
                }
            }
            if (this.save()) {
                this.spawn(entry);
                this.tell(commandSender, "Display atualizado.");
            }
        }
        catch (IllegalArgumentException illegalArgumentException) {
            this.tell(commandSender, "Valor inv\u00e1lido. Confira o formato em /flutuante ajuda.");
        }
        return true;
    }

    private double bounded(String string, double d, double d2) {
        double d3 = Double.parseDouble(string);
        if (!Double.isFinite(d3) || d3 < d || d3 > d2) {
            throw new IllegalArgumentException();
        }
        return d3;
    }

    private void ensureLine(Entry entry, int n) {
        if (n < 0 || n >= this.lines(entry).size()) {
            throw new IllegalArgumentException();
        }
        while (entry.lineOffsetsX.size() <= n) {
            entry.lineOffsetsX.add(entry.textOffsetX);
        }
        while (entry.lineOffsetsY.size() <= n) {
            entry.lineOffsetsY.add(0.0);
        }
        while (entry.lineAlignments.size() <= n) {
            entry.lineAlignments.add("CENTER");
        }
        while (entry.lineVisible.size() <= n) {
            entry.lineVisible.add(true);
        }
    }

    private void moveLineSettings(Entry entry, int n, int n2) {
        this.move(entry.lineScales, n, n2);
        this.move(entry.lineOffsetsX, n, n2);
        this.move(entry.lineOffsetsY, n, n2);
        this.move(entry.lineGaps, n, n2);
        this.move(entry.lineAlignments, n, n2);
        this.move(entry.lineVisible, n, n2);
    }

    private <T> void move(List<T> list, int n, int n2) {
        if (n >= list.size()) {
            return;
        }
        T t = list.remove(n);
        if (n2 >= list.size()) {
            list.add(t);
        } else {
            list.add(n2, t);
        }
    }

    private boolean parseToggle(String string) {
        if (Set.of("on", "ligar", "sim").contains(string.toLowerCase(Locale.ROOT))) {
            return true;
        }
        if (Set.of("off", "desligar", "nao", "n\u00e3o").contains(string.toLowerCase(Locale.ROOT))) {
            return false;
        }
        throw new IllegalArgumentException("Use on/off.");
    }

    public List<String> onTabComplete(CommandSender commandSender, Command command, String string2, String[] stringArray) {
        if (!command.testPermissionSilent(commandSender)) {
            return List.of();
        }
        if (stringArray.length == 1) {
            return FloatingDisplays.starts(List.of("criar", "texto", "linha", "linhatamanho", "item", "cabeca", "modelo", "escala", "textoescala", "girar", "brilho", "flutuar", "acao", "mover", "movehere", "fundo", "fundotexto", "sombra", "espacamento", "linhaposicao", "alinhamento", "visibilidadelinha", "posicionamentotexto", "offsettexto", "interacao", "textoclicavel", "distancia", "hitbox", "debug", "listar", "remover", "ajuda"), stringArray[0]);
        }
        if (stringArray.length == 2 && stringArray[0].equalsIgnoreCase("criar")) {
            return List.of("seletor");
        }
        if (stringArray.length == 2) {
            return this.entries.keySet().stream().filter(string -> string.toLowerCase(Locale.ROOT).startsWith(stringArray[1].toLowerCase(Locale.ROOT))).toList();
        }
        if (stringArray.length == 3 && Set.of("girar", "brilho", "flutuar", "fundo", "fundotexto", "sombra").contains(stringArray[0].toLowerCase(Locale.ROOT))) {
            return FloatingDisplays.starts(List.of("on", "off"), stringArray[2]);
        }
        if (stringArray.length == 3 && stringArray[0].equalsIgnoreCase("acao")) {
            return FloatingDisplays.starts(List.of("modos", "lobby", "spawn"), stringArray[2]);
        }
        if (stringArray.length == 3 && Set.of("item", "criar").contains(stringArray[0].toLowerCase(Locale.ROOT))) {
            return FloatingDisplays.starts(Arrays.stream(Material.values()).filter(Material::isItem).filter(material -> !material.isAir()).map(material -> material.name().toLowerCase(Locale.ROOT)).toList(), stringArray[2]);
        }
        return List.of();
    }

    private static List<String> starts(Collection<String> collection, String string) {
        String string3 = string.toLowerCase(Locale.ROOT);
        return collection.stream().filter(string2 -> string2.toLowerCase(Locale.ROOT).startsWith(string3)).limit(100L).toList();
    }

    private /* synthetic */ void lambda$spawn$0(ItemDisplay itemDisplay, Entry entry, float[] fArray, float[] fArray2, List list, Interaction interaction, Location location) {
        if (!itemDisplay.isValid()) {
            return;
        }
        if (entry.rotating) {
            fArray[0] = (fArray[0] + Math.max(1.0f, entry.degrees) / 20.0f) % 360.0f;
        }
        if (entry.floating) {
            fArray2[0] = (fArray2[0] + 0.10471976f) % ((float)Math.PI * 2);
        }
        float f = entry.floating ? (float)Math.sin(fArray2[0]) * entry.floatAmplitude : 0.0f;
        this.animationState.put(entry.id, new float[]{fArray[0], f});
        itemDisplay.setTransformation(this.transformation(entry, (float)Math.toRadians(fArray[0]), f));
        for (TextDisplay textDisplay : list) {
            if (!textDisplay.isValid()) continue;
            textDisplay.setTransformation(new Transformation(new Vector3f(0.0f, f, 0.0f), new AxisAngle4f(), new Vector3f((Vector3fc)textDisplay.getTransformation().getScale()), new AxisAngle4f()));
        }
        if (interaction != null && interaction.isValid()) {
            interaction.teleport(location.clone().add(0.0, (double)f, 0.0));
        }
        for (TextDisplay textDisplay : this.liveEntities.getOrDefault(entry.id, List.of())) {
            Interaction interaction2;
            if (!(textDisplay instanceof Interaction) || (interaction2 = (Interaction)textDisplay) == interaction || !interaction2.getPersistentDataContainer().has(this.lineKey, PersistentDataType.INTEGER)) continue;
            int n = (Integer)interaction2.getPersistentDataContainer().get(this.lineKey, PersistentDataType.INTEGER);
            interaction2.teleport(this.lineLocation(entry, n, f).subtract(0.0, 0.12 * (double)this.lineValue(entry.lineScales, n, entry.textScale), 0.0));
        }
    }

    private /* synthetic */ void lambda$applyHeadOwner$0(String string, String string2, Entry entry) {
        try {
            Optional optional;
            if (Bukkit.getPluginManager().getPlugin("SkinsRestorer") == null) {
                return;
            }
            ClassLoader classLoader = Bukkit.getPluginManager().getPlugin("SkinsRestorer").getClass().getClassLoader();
            Class<?> clazz = Class.forName("net.skinsrestorer.api.SkinsRestorerProvider", true, classLoader);
            Object object = clazz.getMethod("get", new Class[0]).invoke(null, new Object[0]);
            Object object2 = Class.forName("net.skinsrestorer.api.SkinsRestorer", true, classLoader).getMethod("getPlayerStorage", new Class[0]).invoke(object, new Object[0]);
            UUID uUID = UUID.nameUUIDFromBytes(("OfflinePlayer:" + string).getBytes(StandardCharsets.UTF_8));
            Object object3 = Class.forName("net.skinsrestorer.api.storage.PlayerStorage", true, classLoader).getMethod("getSkinForPlayer", UUID.class, String.class, Boolean.TYPE).invoke(object2, uUID, string, true);
            if (!(object3 instanceof Optional) || (optional = (Optional)object3).isEmpty()) {
                return;
            }
            Object t = optional.get();
            String string3 = (String)t.getClass().getMethod("getValue", new Class[0]).invoke(t, new Object[0]);
            String string4 = (String)t.getClass().getMethod("getSignature", new Class[0]).invoke(t, new Object[0]);
            PlayerProfile playerProfile = Bukkit.createProfile((UUID)uUID, (String)string);
            playerProfile.setProperty(string4 == null || string4.isBlank() ? new ProfileProperty("textures", string3) : new ProfileProperty("textures", string3, string4));
            this.skinCache.put(string2, playerProfile);
            Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.refreshHead(entry, string, playerProfile));
        }
        catch (ReflectiveOperationException | RuntimeException exception) {
            // empty catch block
        }
    }

    private static final class Entry {
        String id;
        String world;
        String item;
        String title;
        String action;
        double x;
        double y;
        double z;
        float yaw;
        float pitch;
        float scale;
        float textScale;
        float degrees;
        final List<Float> lineScales = new ArrayList<Float>();
        final List<Double> lineOffsetsY = new ArrayList<Double>();
        final List<Double> lineOffsetsX = new ArrayList<Double>();
        final List<Double> lineGaps = new ArrayList<Double>();
        final List<String> lineAlignments = new ArrayList<String>();
        final List<Boolean> lineVisible = new ArrayList<Boolean>();
        boolean rotating;
        boolean floating = true;
        boolean glint;
        boolean shadow;
        boolean background;
        boolean placed = true;
        boolean interaction = true;
        boolean customHitbox;
        boolean clickableText;
        boolean manualTextPosition;
        float hitboxWidth;
        float hitboxHeight;
        float hitboxDepth;
        float hitboxTolerance = 0.03f;
        float maxClickDistance = 4.5f;
        double textGap = 0.12;
        double lineSpacing = 0.08;
        double textOffsetX;
        double textOffsetY;
        String headOwner = "";
        float floatAmplitude = 0.08f;
        Integer model;

        private Entry() {
        }
    }
}

