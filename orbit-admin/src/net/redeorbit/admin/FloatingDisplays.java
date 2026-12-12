package net.redeorbit.admin;

import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.*;

/** Configurable floating item displays with a native hitbox and player-command actions. */
final class FloatingDisplays implements Listener, CommandExecutor, TabCompleter {
    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private final JavaPlugin plugin;
    private final NamespacedKey markerKey;
    private final NamespacedKey idKey;
    private final NamespacedKey lineKey;
    private final File file;
    private final Map<String, Entry> entries = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    private final Map<String, List<Entity>> liveEntities = new HashMap<>();
    private final Map<String, BukkitTask> rotations = new HashMap<>();
    private final Map<String, float[]> animationState = new HashMap<>();
    private final Map<UUID, BukkitTask> hitboxDebug = new HashMap<>();
    private final Map<String, PlayerProfile> skinCache = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<UUID, Long> clickCooldowns = new HashMap<>();

    private static final class Entry {
        String id, world, item, title, action;
        double x, y, z;
        float yaw, pitch, scale, textScale, degrees;
        final List<Float> lineScales = new ArrayList<>();
        final List<Double> lineOffsetsY = new ArrayList<>(), lineOffsetsX = new ArrayList<>(), lineGaps = new ArrayList<>();
        final List<String> lineAlignments = new ArrayList<>();
        final List<Boolean> lineVisible = new ArrayList<>();
        boolean rotating, floating = true, glint, shadow, background, placed = true;
        boolean interaction = true, customHitbox, clickableText, manualTextPosition;
        float hitboxWidth, hitboxHeight, hitboxDepth, hitboxTolerance = 0.03f, maxClickDistance = 4.5f;
        double textGap = 0.12, lineSpacing = 0.08, textOffsetX, textOffsetY;
        String headOwner = "";
        float floatAmplitude = 0.08f;
        Integer model;
    }

    FloatingDisplays(JavaPlugin plugin) {
        this.plugin = plugin;
        this.markerKey = new NamespacedKey(plugin, "floating_display");
        this.idKey = new NamespacedKey(plugin, "floating_display_id");
        this.lineKey = new NamespacedKey(plugin, "floating_display_line");
        this.file = new File(plugin.getDataFolder(), "flutuantes.yml");
        load();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        Bukkit.getWorlds().forEach(this::spawnWorld);
    }

    void shutdown() {
        rotations.values().forEach(BukkitTask::cancel);
        rotations.clear();
        hitboxDebug.values().forEach(BukkitTask::cancel);
        hitboxDebug.clear();
    }

    private void load() {
        entries.clear();
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yaml.getConfigurationSection("displays");
        if (root != null) for (String id : root.getKeys(false)) {
            String path = "displays." + id;
            Entry e = new Entry();
            e.id = id;
            e.world = yaml.getString(path + ".world", "");
            e.x = yaml.getDouble(path + ".x"); e.y = yaml.getDouble(path + ".y"); e.z = yaml.getDouble(path + ".z");
            e.yaw = (float) yaml.getDouble(path + ".yaw"); e.pitch = (float) yaml.getDouble(path + ".pitch");
            e.item = yaml.getString(path + ".item", "NETHER_STAR");
            e.headOwner = yaml.getString(path + ".cabeca-jogador", "");
            e.title = yaml.getString(path + ".texto", "<light_purple>Selecione um modo</light_purple>");
            e.lineScales.clear();
            for (Object raw : yaml.getList(path + ".escala-linhas", List.of())) {
                if (raw instanceof Number number) e.lineScales.add(Math.max(0.5f, Math.min(3f, number.floatValue())));
            }
            e.scale = (float) yaml.getDouble(path + ".escala", 1.5);
            e.textScale = (float) yaml.getDouble(path + ".escala-texto", 1.0);
            e.rotating = yaml.getBoolean(path + ".girando", true);
            e.degrees = (float) yaml.getDouble(path + ".graus-por-segundo", 45);
            e.floating = yaml.getBoolean(path + ".flutuando", true);
            e.floatAmplitude = (float) Math.max(0, Math.min(0.3, yaml.getDouble(path + ".amplitude-flutuacao", 0.08)));
            e.glint = yaml.getBoolean(path + ".brilho", false);
            e.shadow = yaml.getBoolean(path + ".sombra", true);
            e.background = yaml.getBoolean(path + ".fundo", false);
            e.action = yaml.getString(path + ".acao", "modos");
            e.placed = yaml.getBoolean(path + ".posicionado", true);
            e.interaction = yaml.getBoolean(path + ".interacao.ativada", true);
            e.customHitbox = yaml.getBoolean(path + ".interacao.personalizada", false);
            e.hitboxWidth = (float) yaml.getDouble(path + ".interacao.largura", 0);
            e.hitboxHeight = (float) yaml.getDouble(path + ".interacao.altura", 0);
            e.hitboxDepth = (float) yaml.getDouble(path + ".interacao.profundidade", 0.2);
            e.hitboxTolerance = (float) yaml.getDouble(path + ".interacao.tolerancia", 0.03);
            e.maxClickDistance = (float) yaml.getDouble(path + ".interacao.distancia-maxima", 4.5);
            e.clickableText = yaml.getBoolean(path + ".interacao.texto-clicavel", false);
            e.textGap = yaml.getDouble(path + ".posicionamento.distancia-item-texto", 0.12);
            e.lineSpacing = yaml.getDouble(path + ".posicionamento.espacamento-linhas", 0.08);
            e.textOffsetX = yaml.getDouble(path + ".posicionamento.offset-x", 0);
            e.textOffsetY = yaml.getDouble(path + ".posicionamento.offset-y", 0);
            e.manualTextPosition = yaml.getString(path + ".posicionamento.modo", "AUTO").equalsIgnoreCase("MANUAL");
            for (Object raw : yaml.getList(path + ".linhas-offset-y", List.of())) if (raw instanceof Number n) e.lineOffsetsY.add(n.doubleValue());
            for (Object raw : yaml.getList(path + ".linhas-offset-x", List.of())) if (raw instanceof Number n) e.lineOffsetsX.add(n.doubleValue());
            for (Object raw : yaml.getList(path + ".linhas-espacamento", List.of())) if (raw instanceof Number n) e.lineGaps.add(n.doubleValue());
            e.lineAlignments.addAll(yaml.getStringList(path + ".linhas-alinhamento"));
            e.lineVisible.addAll(yaml.getBooleanList(path + ".linhas-visiveis"));
            if (yaml.contains(path + ".modelo")) e.model = yaml.getInt(path + ".modelo");
            // Remove rankings accidentally created as item displays in the earlier implementation.
            if (!isLeaderboardId(id) && validId(id) && !e.world.isBlank()) entries.put(id, e);
        }
        if (root != null && root.getKeys(false).stream().anyMatch(FloatingDisplays::isLeaderboardId)) save();
    }

    private boolean save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Entry e : entries.values()) {
            String p = "displays." + e.id;
            yaml.set(p + ".world", e.world); yaml.set(p + ".x", e.x); yaml.set(p + ".y", e.y); yaml.set(p + ".z", e.z);
            yaml.set(p + ".yaw", e.yaw); yaml.set(p + ".pitch", e.pitch); yaml.set(p + ".item", e.item); yaml.set(p + ".texto", e.title);
            yaml.set(p + ".cabeca-jogador", e.headOwner.isBlank() ? null : e.headOwner);
            yaml.set(p + ".escala", e.scale); yaml.set(p + ".escala-texto", e.textScale); yaml.set(p + ".girando", e.rotating); yaml.set(p + ".graus-por-segundo", e.degrees);
            yaml.set(p + ".flutuando", e.floating); yaml.set(p + ".amplitude-flutuacao", e.floatAmplitude); yaml.set(p + ".brilho", e.glint);
            yaml.set(p + ".escala-linhas", e.lineScales);
            yaml.set(p + ".sombra", e.shadow); yaml.set(p + ".fundo", e.background); yaml.set(p + ".acao", e.action);
            yaml.set(p + ".posicionado", e.placed);
            yaml.set(p + ".posicionamento.modo", e.manualTextPosition ? "MANUAL" : "AUTO");
            yaml.set(p + ".posicionamento.distancia-item-texto", e.textGap); yaml.set(p + ".posicionamento.espacamento-linhas", e.lineSpacing);
            yaml.set(p + ".posicionamento.offset-x", e.textOffsetX); yaml.set(p + ".posicionamento.offset-y", e.textOffsetY);
            yaml.set(p + ".linhas-offset-y", e.lineOffsetsY); yaml.set(p + ".linhas-offset-x", e.lineOffsetsX); yaml.set(p + ".linhas-espacamento", e.lineGaps);
            yaml.set(p + ".linhas-alinhamento", e.lineAlignments); yaml.set(p + ".linhas-visiveis", e.lineVisible);
            yaml.set(p + ".interacao.ativada", e.interaction); yaml.set(p + ".interacao.personalizada", e.customHitbox);
            yaml.set(p + ".interacao.largura", e.hitboxWidth); yaml.set(p + ".interacao.altura", e.hitboxHeight); yaml.set(p + ".interacao.profundidade", e.hitboxDepth);
            yaml.set(p + ".interacao.tolerancia", e.hitboxTolerance); yaml.set(p + ".interacao.distancia-maxima", e.maxClickDistance); yaml.set(p + ".interacao.texto-clicavel", e.clickableText);
            if (e.model != null) yaml.set(p + ".modelo", e.model);
        }
        try { yaml.save(file); return true; }
        catch (IOException ex) { plugin.getLogger().severe("Não foi possível salvar flutuantes.yml: " + ex.getMessage()); return false; }
    }

    private void spawnWorld(World world) {
        for (Entry e : entries.values()) if (e.placed && e.world.equals(world.getName())) spawn(e);
    }

    @EventHandler public void onWorldLoad(WorldLoadEvent event) { spawnWorld(event.getWorld()); }

    @EventHandler public void onChunkLoad(ChunkLoadEvent event) {
        for (Entity entity : event.getChunk().getEntities()) {
            if (!Boolean.TRUE.equals(entity.getPersistentDataContainer().get(markerKey, PersistentDataType.BOOLEAN))) continue;
            String id = entity.getPersistentDataContainer().get(idKey, PersistentDataType.STRING);
            Entry entry = id == null ? null : entries.get(id);
            if (entry == null || !entry.world.equals(event.getWorld().getName())) { entity.remove(); continue; }
            List<Entity> tracked = liveEntities.get(id);
            if (tracked != null && tracked.stream().noneMatch(current -> current.getUniqueId().equals(entity.getUniqueId()))) entity.remove();
        }
        for (Entry entry : entries.values()) {
            if (!entry.placed || !(entry.rotating || entry.floating) || !inChunk(entry, event.getChunk())) continue;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (event.getWorld().isChunkLoaded(event.getChunk().getX(), event.getChunk().getZ())) spawn(entry);
            });
        }
    }

    @EventHandler public void onChunkUnload(ChunkUnloadEvent event) {
        for (Entry entry : entries.values()) {
            if (!inChunk(entry, event.getChunk())) continue;
            BukkitTask task = rotations.remove(entry.id);
            if (task != null) task.cancel();
            liveEntities.remove(entry.id);
        }
    }

    private boolean inChunk(Entry entry, Chunk chunk) {
        return entry.world.equals(chunk.getWorld().getName())
                && (int) Math.floor(entry.x) >> 4 == chunk.getX()
                && (int) Math.floor(entry.z) >> 4 == chunk.getZ();
    }

    // ignoreCancelled = false: em região com build: deny o WorldGuard cancela a interação de quem não é OP. A hitbox é
    // do próprio OrbitAdmin e só roda a ação configurada, então o clique vale mesmo cancelado por proteção.
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(PlayerInteractAtEntityEvent event) {
        if (!(event.getRightClicked() instanceof Interaction hitbox) || event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return;
        String id = hitbox.getPersistentDataContainer().get(idKey, PersistentDataType.STRING);
        if (id == null) return;
        Entry e = entries.get(id);
        Player player = event.getPlayer();
        Integer line = hitbox.getPersistentDataContainer().get(lineKey, PersistentDataType.INTEGER);
        if (e == null || (!e.interaction && line == null) || (line == null ? !validItemClick(player, e) : !e.clickableText || !validTextClick(player, e, line))) return;
        long now = System.currentTimeMillis();
        Long previous = clickCooldowns.put(player.getUniqueId(), now);
        if (previous != null && now - previous < 250) return;
        event.setCancelled(true);
        String command = e.action.equalsIgnoreCase("modos") ? "modos" : e.action.replace("%player%", player.getName());
        if (!command.isBlank()) player.performCommand(command);
    }

    private boolean validTextClick(Player player, Entry e, int line) {
        List<String> lines = lines(e);
        if (line < 0 || line >= lines.size() || !player.getWorld().getName().equals(e.world)) return false;
        float size = lineValue(e.lineScales, line, e.textScale);
        Location center = lineLocation(e, line, animationState.getOrDefault(e.id, new float[]{0,0})[1]);
        org.bukkit.util.Vector eye = player.getEyeLocation().toVector(), direction = player.getEyeLocation().getDirection().normalize();
        org.bukkit.util.Vector toCenter = center.toVector().subtract(eye);
        double along = toCenter.dot(direction);
        if (along <= 0 || along > e.maxClickDistance) return false;
        double lineWidth = Math.max(0.25, lines.get(line).length() * 0.1 * size);
        double miss = eye.add(direction.multiply(along)).distance(center.toVector());
        if (miss > Math.max(0.18, lineWidth / 2) + e.hitboxTolerance) return false;
        var obstruction = player.getWorld().rayTraceBlocks(player.getEyeLocation(), direction, along, FluidCollisionMode.NEVER, true);
        return obstruction == null || obstruction.getHitPosition().distanceSquared(player.getEyeLocation().toVector()) + 0.01 >= along * along;
    }

    private Location lineLocation(Entry e, int index, float bob) {
        List<String> lines = lines(e);
        float[] heights = new float[lines.size()];
        for (int i=0;i<heights.length;i++) heights[i]=lineValue(e.lineScales,i,e.textScale);
        double y=e.scale*0.5+e.textGap+e.textOffsetY;
        for(int i=heights.length-1;i>index;i--) y+=(0.28+e.lineSpacing+lineValue(e.lineGaps,i-1,0))*Math.max(heights[i],heights[i-1]);
        double customX=e.manualTextPosition?lineValue(e.lineOffsetsX,index,0):0;
        double customY=e.manualTextPosition?lineValue(e.lineOffsetsY,index,0):0;
        return new Location(Bukkit.getWorld(e.world),e.x+e.textOffsetX+customX,e.y+y+customY+bob,e.z);
    }

    private List<String> lines(Entry e) { return e.title.isBlank()?List.of():Arrays.asList(e.title.split("\\|",-1)); }

    private boolean lineValue(List<Boolean> list,int index,boolean fallback){return index<list.size()?list.get(index):fallback;}
    private double lineValue(List<Double> list,int index,double fallback){return index<list.size()?list.get(index):fallback;}
    private float lineValue(List<Float> list,int index,float fallback){return index<list.size()?list.get(index):fallback;}
    private String lineValue(List<String> list,int index,String fallback){return index<list.size()?list.get(index):fallback;}
    private TextDisplay.TextAlignment alignment(String value) {
        return switch(value.toUpperCase(Locale.ROOT)){case "LEFT","ESQUERDA"->TextDisplay.TextAlignment.LEFT;case "RIGHT","DIREITA"->TextDisplay.TextAlignment.RIGHT;default->TextDisplay.TextAlignment.CENTER;};
    }

    private void applyHeadOwner(ItemStack stack, Entry entry) {
        String owner = entry.headOwner;
        if (!(stack.getItemMeta() instanceof SkullMeta skull)) return;
        skull.setOwner(owner); // Fast fallback; replaced by the cached SkinsRestorer profile when available.
        stack.setItemMeta(skull);
        String key=owner.toLowerCase(Locale.ROOT);
        PlayerProfile cached=skinCache.get(key);
        if(cached!=null){setSkullProfile(stack,cached);return;}
        Bukkit.getScheduler().runTaskAsynchronously(plugin,()->{
            try {
                if(Bukkit.getPluginManager().getPlugin("SkinsRestorer")==null)return;
                ClassLoader skinLoader=Bukkit.getPluginManager().getPlugin("SkinsRestorer").getClass().getClassLoader();
                Class<?> provider=Class.forName("net.skinsrestorer.api.SkinsRestorerProvider",true,skinLoader);
                Object api=provider.getMethod("get").invoke(null);
                Object storage=Class.forName("net.skinsrestorer.api.SkinsRestorer",true,skinLoader).getMethod("getPlayerStorage").invoke(api);
                UUID uuid=UUID.nameUUIDFromBytes(("OfflinePlayer:"+owner).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                Object optional=Class.forName("net.skinsrestorer.api.storage.PlayerStorage",true,skinLoader).getMethod("getSkinForPlayer",UUID.class,String.class,boolean.class).invoke(storage,uuid,owner,true);
                if(!(optional instanceof Optional<?> result)||result.isEmpty())return;
                Object property=result.get();
                String texture=(String)property.getClass().getMethod("getValue").invoke(property);
                String signature=(String)property.getClass().getMethod("getSignature").invoke(property);
                PlayerProfile profile=Bukkit.createProfile(uuid,owner);
                profile.setProperty(signature==null||signature.isBlank()?new ProfileProperty("textures",texture):new ProfileProperty("textures",texture,signature));
                skinCache.put(key,profile);
                Bukkit.getScheduler().runTask(plugin,()->refreshHead(entry,owner,profile));
            } catch (ReflectiveOperationException | RuntimeException ignored) { }
        });
    }

    private void setSkullProfile(ItemStack stack, PlayerProfile profile) {
        if (!(stack.getItemMeta() instanceof SkullMeta skull)) return;
        skull.setPlayerProfile(profile.clone()); stack.setItemMeta(skull);
    }

    @EventHandler public void onDebugQuit(PlayerQuitEvent event) {
        BukkitTask task=hitboxDebug.remove(event.getPlayer().getUniqueId());if(task!=null)task.cancel();
    }

    private void toggleHitboxDebug(Player player,String onlyId) {
        BukkitTask previous=hitboxDebug.remove(player.getUniqueId());
        if(previous!=null){previous.cancel();tell(player,"Debug de hitboxes desativado.");return;}
        BukkitTask task=Bukkit.getScheduler().runTaskTimer(plugin,()->{
            if(!player.isOnline()){BukkitTask current=hitboxDebug.remove(player.getUniqueId());if(current!=null)current.cancel();return;}
            for(Entry e:entries.values()) {
                if(!e.placed||!e.world.equals(player.getWorld().getName())||(!onlyId.isBlank()&&!e.id.equalsIgnoreCase(onlyId)))continue;
                Location center=new Location(player.getWorld(),e.x,e.y,e.z);
                if(center.distanceSquared(player.getLocation())>24*24)continue;
                float[] shape=itemShape(e.item);double w=e.customHitbox&&e.hitboxWidth>0?e.hitboxWidth:shape[0]*e.scale;double h=e.customHitbox&&e.hitboxHeight>0?e.hitboxHeight:shape[1]*e.scale;
                player.spawnParticle(Particle.END_ROD,center,1,0,0,0,0);
                double[][] corners={{-w/2,-h/2},{w/2,-h/2},{w/2,h/2},{-w/2,h/2}};
                for(double[] corner:corners){
                    org.bukkit.util.Vector normal=new Location(player.getWorld(),e.x,e.y,e.z,e.yaw,e.pitch).getDirection();
                    org.bukkit.util.Vector right=normal.clone().crossProduct(new org.bukkit.util.Vector(0,1,0)).normalize();
                    Location point=center.clone().add(right.multiply(corner[0])).add(0,corner[1],0);
                    player.spawnParticle(Particle.END_ROD,point,1,0,0,0,0);
                }
                List<String> ls=lines(e);for(int i=0;i<ls.size();i++)if(lineValue(e.lineVisible,i,true))player.spawnParticle(Particle.PORTAL,lineLocation(e,i,0),1,0,0,0,0);
            }
        },1L,5L);
        hitboxDebug.put(player.getUniqueId(),task);tell(player,"Debug de hitboxes ativo. Use /flutuante debug hitbox para desligar.");
    }

    private void removeLineSettings(Entry e,int line) {
        if(line<e.lineScales.size())e.lineScales.remove(line);if(line<e.lineOffsetsY.size())e.lineOffsetsY.remove(line);if(line<e.lineOffsetsX.size())e.lineOffsetsX.remove(line);
        if(line<e.lineGaps.size())e.lineGaps.remove(line);if(line<e.lineAlignments.size())e.lineAlignments.remove(line);if(line<e.lineVisible.size())e.lineVisible.remove(line);
    }

    private void refreshHead(Entry e,String owner,PlayerProfile profile) {
        if(entries.get(e.id)!=e || !e.headOwner.equalsIgnoreCase(owner))return;
        for(Entity entity:liveEntities.getOrDefault(e.id,List.of())) if(entity instanceof ItemDisplay display && display.isValid()) {
            ItemStack current=display.getItemStack();
            if(current.getType()!=Material.PLAYER_HEAD)continue;
            setSkullProfile(current,profile);display.setItemStack(current);
        }
    }

    private boolean validItemClick(Player player, Entry e) {
        if (!player.getWorld().getName().equals(e.world)) return false;
        Location base = new Location(player.getWorld(), e.x, e.y, e.z);
        float bob = animationState.getOrDefault(e.id, new float[]{0, 0})[1];
        base.add(0, bob, 0);
        Location eye = player.getEyeLocation();
        org.bukkit.util.Vector direction = eye.getDirection().normalize();
        org.bukkit.util.Vector normal = new Location(player.getWorld(),e.x,e.y,e.z,e.yaw,e.pitch).getDirection().rotateAroundY(Math.toRadians(animationState.getOrDefault(e.id, new float[]{0,0})[0])).normalize();
        double denominator = direction.dot(normal);
        if (Math.abs(denominator) < 1.0e-5) return false;
        double distance = base.toVector().subtract(eye.toVector()).dot(normal) / denominator;
        if (distance <= 0 || distance > e.maxClickDistance) return false;
        org.bukkit.util.Vector hit = eye.toVector().add(direction.clone().multiply(distance));
        org.bukkit.util.Vector right = normal.clone().crossProduct(new org.bukkit.util.Vector(0, 1, 0)).normalize();
        if (right.lengthSquared() < 0.01) right = new org.bukkit.util.Vector(1, 0, 0);
        org.bukkit.util.Vector up = new org.bukkit.util.Vector(0, 1, 0);
        org.bukkit.util.Vector delta = hit.subtract(base.toVector());
        float[] shape = itemShape(e.item);
        double width = e.customHitbox && e.hitboxWidth > 0 ? e.hitboxWidth : shape[0] * e.scale;
        double height = e.customHitbox && e.hitboxHeight > 0 ? e.hitboxHeight : shape[1] * e.scale;
        double depth = e.customHitbox ? Math.max(0.01, e.hitboxDepth) : shape[2] * e.scale;
        double across = Math.abs(delta.dot(right));
        double vertical = Math.abs(delta.dot(up));
        double thickness = Math.abs(delta.dot(normal));
        if (across > width / 2 + e.hitboxTolerance || vertical > height / 2 + e.hitboxTolerance || thickness > depth / 2 + e.hitboxTolerance) return false;
        var obstruction = player.getWorld().rayTraceBlocks(eye, direction, distance, FluidCollisionMode.NEVER, true);
        return obstruction == null || obstruction.getHitPosition().distanceSquared(eye.toVector()) + 0.01 >= distance * distance;
    }

    private float[] itemShape(String key) {
        Material material = Material.matchMaterial(key);
        if (material == null) return new float[]{0.55f, 0.55f, 0.18f};
        String n = material.name();
        if (n.endsWith("SWORD") || n.endsWith("PICKAXE") || n.endsWith("AXE") || n.endsWith("SHOVEL") || n.endsWith("HOE") || n.contains("ROD") || n.equals("TRIDENT")) return new float[]{0.38f, 0.9f, 0.12f};
        if (n.endsWith("CHESTPLATE") || n.endsWith("HELMET") || n.endsWith("SKULL") || n.endsWith("HEAD") || n.equals("PLAYER_HEAD")) return new float[]{0.62f, 0.62f, 0.5f};
        return new float[]{0.68f, 0.68f, 0.24f};
    }

    private void removeLive(String id) {
        BukkitTask task = rotations.remove(id);
        if (task != null) task.cancel();
        List<Entity> entities = liveEntities.remove(id);
        animationState.remove(id);
        if (entities != null) entities.forEach(Entity::remove);
        for (World world : Bukkit.getWorlds()) for (Entity entity : world.getEntities()) {
            if (id.equals(entity.getPersistentDataContainer().get(idKey, PersistentDataType.STRING))
                    && Boolean.TRUE.equals(entity.getPersistentDataContainer().get(markerKey, PersistentDataType.BOOLEAN))) entity.remove();
        }
    }

    private void tag(Entity entity, Entry e) {
        entity.getPersistentDataContainer().set(markerKey, PersistentDataType.BOOLEAN, true);
        entity.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, e.id);
        entity.setPersistent(true); entity.setInvulnerable(true); entity.setSilent(true); entity.setGravity(false);
    }

    private void spawn(Entry e) {
        World world = Bukkit.getWorld(e.world);
        if (world == null || !e.placed) return;
        removeLive(e.id);
        Location base = new Location(world, e.x, e.y, e.z, e.yaw, e.pitch);
        Material material = Material.matchMaterial(e.item);
        if (material == null || !material.isItem() || material.isAir()) material = Material.NETHER_STAR;
        ItemStack stack = new ItemStack(material);
        if (material == Material.PLAYER_HEAD && !e.headOwner.isBlank()) applyHeadOwner(stack, e);
        if (e.glint) {
            ItemMeta meta = stack.getItemMeta();
            if (meta != null) { meta.setEnchantmentGlintOverride(true); stack.setItemMeta(meta); }
        }
        if (e.model != null) {
            ItemMeta meta = stack.getItemMeta();
            if (meta != null) { meta.setCustomModelData(e.model); stack.setItemMeta(meta); }
        }
        ItemDisplay item = (ItemDisplay) world.spawnEntity(base, EntityType.ITEM_DISPLAY);
        item.setItemStack(stack); item.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
        item.setBillboard(Display.Billboard.FIXED); item.setViewRange(1.0f); item.setShadowRadius(0);
        item.setInterpolationDelay(0); item.setInterpolationDuration(2);
        item.setTransformation(transformation(e, 0, 0)); tag(item, e);

        // Each line is a separate TextDisplay so size and placement stay independent.
        List<String> lines = e.title.isBlank() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(e.title.split("\\|", -1)));
        List<TextDisplay> textEntities = new ArrayList<>();
        List<Interaction> textHitboxes = new ArrayList<>();
        float[] lineHeights = new float[lines.size()];
        for (int i = 0; i < lines.size(); i++) {
            float lineScale = i < e.lineScales.size() ? e.lineScales.get(i) : e.textScale;
            lineHeights[i] = lineScale;
        }
        double yOffset = e.scale * 0.5 + e.textGap + e.textOffsetY;
        double[] lineOffsets = new double[lines.size()];
        for (int i = lines.size() - 1; i >= 0; i--) {
            lineOffsets[i] = yOffset + lineValue(e.lineOffsetsY, i, 0);
            if (i > 0) yOffset += (0.28 + e.lineSpacing + lineValue(e.lineGaps, i - 1, 0)) * Math.max(lineHeights[i], lineHeights[i - 1]);
        }
        for (int i = 0; i < lines.size(); i++) {
            if (!lineValue(e.lineVisible, i, true)) continue;
            double customX=e.manualTextPosition?lineValue(e.lineOffsetsX,i,0):0;
            double customY=e.manualTextPosition?lineValue(e.lineOffsetsY,i,0):0;
            Location lineLoc=base.clone().add(e.textOffsetX+customX, lineOffsets[i]+customY, 0);
            TextDisplay text = (TextDisplay) world.spawnEntity(lineLoc, EntityType.TEXT_DISPLAY);
            text.text(displayText(e, lines.get(i)));
            text.setBillboard(Display.Billboard.CENTER); text.setAlignment(alignment(lineValue(e.lineAlignments, i, "CENTER")));
            text.setLineWidth(300); text.setShadowed(e.shadow); text.setSeeThrough(false); text.setDefaultBackground(e.background);
            text.setBackgroundColor(e.background ? Color.fromARGB(110, 12, 8, 22) : Color.fromARGB(0, 0, 0, 0));
            text.setInterpolationDelay(0); text.setInterpolationDuration(2);
            text.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(), new Vector3f(lineHeights[i]), new AxisAngle4f()));
            text.setViewRange(1.0f); text.setShadowRadius(0); tag(text, e); textEntities.add(text);
            if(e.clickableText){
                float lineWidth=(float)Math.max(0.25,Math.min(8,lines.get(i).length()*0.1*lineHeights[i]));
                Interaction textHit=(Interaction)world.spawnEntity(lineLoc.clone().subtract(0,0.12*lineHeights[i],0),EntityType.INTERACTION);
                textHit.setInteractionWidth(lineWidth);textHit.setInteractionHeight(Math.max(0.2f,0.28f*lineHeights[i]));textHit.setResponsive(true);tag(textHit,e);
                textHit.getPersistentDataContainer().set(lineKey,PersistentDataType.INTEGER,i);textHitboxes.add(textHit);
            }
        }

        Interaction hitbox = null;
        if (e.interaction) {
            float[] shape = itemShape(e.item);
            float width = e.customHitbox && e.hitboxWidth > 0 ? e.hitboxWidth : shape[0] * e.scale;
            float height = e.customHitbox && e.hitboxHeight > 0 ? e.hitboxHeight : shape[1] * e.scale;
            Location hitLocation = base.clone().subtract(0, height / 2.0, 0);
            hitbox = (Interaction) world.spawnEntity(hitLocation, EntityType.INTERACTION);
            hitbox.setInteractionWidth(Math.max(0.1f, width)); hitbox.setInteractionHeight(Math.max(0.1f, height));
            hitbox.setResponsive(true); tag(hitbox, e);
        }

        List<Entity> spawned = new ArrayList<>(); if(item!=null)spawned.add(item); spawned.addAll(textEntities);spawned.addAll(textHitboxes); if(hitbox!=null)spawned.add(hitbox);
        liveEntities.put(e.id, spawned);
        animationState.put(e.id, new float[]{0, 0});
        if (e.rotating || e.floating) {
            ItemDisplay animatedItem = item;
            Interaction animatedHitbox = hitbox;
            final float[] angle = {0}, phase = {0};
            float[] hitShape=itemShape(e.item);
            float hitHeight=e.customHitbox&&e.hitboxHeight>0?e.hitboxHeight:hitShape[1]*e.scale;
            final Location hitBase = hitbox == null ? null : base.clone().subtract(0, hitHeight/2.0, 0);
            rotations.put(e.id, Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (!animatedItem.isValid()) return;
                if (e.rotating) angle[0] = (angle[0] + Math.max(1, e.degrees) / 20f) % 360f;
                if (e.floating) phase[0] = (phase[0] + (float)(Math.PI * 2 / 60.0)) % (float)(Math.PI * 2);
                float bob = e.floating ? (float)Math.sin(phase[0]) * e.floatAmplitude : 0;
                animationState.put(e.id, new float[]{angle[0], bob});
                animatedItem.setTransformation(transformation(e, (float)Math.toRadians(angle[0]), bob));
                for (TextDisplay text : textEntities) if (text.isValid()) text.setTransformation(new Transformation(new Vector3f(0,bob,0), new AxisAngle4f(), new Vector3f(text.getTransformation().getScale()), new AxisAngle4f()));
                if (animatedHitbox != null && animatedHitbox.isValid()) animatedHitbox.teleport(hitBase.clone().add(0,bob,0));
                for(Entity child:liveEntities.getOrDefault(e.id,List.of())) if(child instanceof Interaction interaction && interaction!=animatedHitbox && interaction.getPersistentDataContainer().has(lineKey,PersistentDataType.INTEGER)) {
                    int li=interaction.getPersistentDataContainer().get(lineKey,PersistentDataType.INTEGER);
                    interaction.teleport(lineLocation(e,li,bob).subtract(0,0.12*lineValue(e.lineScales,li,e.textScale),0));
                }
            }, 1L, 1L));
        }
    }

    private Component displayText(Entry e, String line) {
        return MINI.deserialize(line);
    }

    private static boolean isLeaderboardId(String id) {
        return id.equalsIgnoreCase("rk-abates") || id.equalsIgnoreCase("rk-kd") || id.equalsIgnoreCase("rk-streak");
    }

    private Transformation transformation(Entry e, float radians, float bob) {
        return new Transformation(new Vector3f(0,bob,0), new AxisAngle4f(radians, 0, 1, 0),
                new Vector3f(e.scale, e.scale, e.scale), new AxisAngle4f());
    }

    private boolean manage(CommandSender sender) {
        if (sender.hasPermission("orbitdisplay.manage")) return true;
        sender.sendMessage("§dOrbit §8» §cVocê não tem permissão para editar displays."); return false;
    }

    private void tell(CommandSender sender, String message) { sender.sendMessage("§dOrbit §8» §f" + message); }
    private static boolean validId(String id) { return id.matches("[a-zA-Z0-9_-]{1,32}"); }
    private Entry find(CommandSender sender, String id) {
        Entry e = entries.get(id);
        if (e == null) tell(sender, "Display não encontrado. Use /flutuante listar.");
        return e;
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!manage(sender)) return true;
        if(args.length>=2&&args[0].equalsIgnoreCase("debug")&&args[1].equalsIgnoreCase("hitbox")){
            if(!(sender instanceof Player player)){tell(sender,"Use dentro do jogo.");return true;}
            toggleHitboxDebug(player,args.length>=3?args[2]:"");return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("ajuda")) {
            tell(sender, "/flutuante criar <id> <item> | texto <id> <MiniMessage; use | para quebrar linha>");
            tell(sender, "item <id> <item> | modelo <id> <id-do-modelo> | escala <id> <0.2-5> | textoescala <id> <0.5-3> | girar <id> <on|off> [graus/s]");
            tell(sender, "brilho <id> <on|off> | flutuar <id> <on|off> [amplitude 0-0.3]");
            tell(sender, "linha <id> adicionar <texto> | remover <n> | mover <origem> <destino> | <n> <texto> | linhatamanho <id> <n> <0.5-3> | visibilidadelinha <id> <n> <on|off>");
            tell(sender, "cabeca <id> <nick> | item <id> player_head skin <nick> | espacamento <id> <item-texto> <linhas> | linhaposicao <id> <n> <x> <y> | alinhamento <id> <n> <left|center|right>");
            tell(sender, "hitbox <id> auto|<largura> <altura> <profundidade> | interacao <id> <on|off> | distancia <id> <blocos> | textoclicavel <id> <on|off> | debug hitbox [id]");
            tell(sender, "acao <id> modos|<comando-sem-barra> | mover/movehere <id> | fundo <id> <on|off> | sombra <id> <on|off>");
            tell(sender, "listar | remover <id>. Comandos executam como jogador que clicar."); return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("listar")) { tell(sender, entries.isEmpty() ? "Nenhum display criado." : "Displays: " + String.join(", ", entries.keySet())); return true; }
        if (sub.equals("criar")) {
            if (!(sender instanceof Player p) || args.length != 3) { tell(sender, "Use dentro do jogo: /flutuante criar <id> <item>."); return true; }
            String id = args[1]; Material material = Material.matchMaterial(args[2]);
            if (!validId(id) || entries.containsKey(id) || material == null || !material.isItem() || material.isAir()) { tell(sender, "ID inválido/repetido ou item desconhecido."); return true; }
            Location loc = p.getLocation().clone().add(p.getLocation().getDirection().normalize().multiply(2.5)).add(0, 1.2, 0);
            Entry e = new Entry(); e.id=id; e.world=loc.getWorld().getName(); e.x=loc.getX(); e.y=loc.getY(); e.z=loc.getZ(); e.yaw=loc.getYaw(); e.pitch=0;
            e.item=material.name(); e.title="<gradient:#a855f7:#e879f9>SELECIONE UM MODO</gradient>|<gray>Clique para abrir o seletor</gray>";
            e.scale=1.5f; e.textScale=1.0f; e.rotating=true; e.degrees=45; e.shadow=true; e.background=false; e.action="modos";
            entries.put(id,e); if (save()) { spawn(e); tell(sender,"Display '"+id+"' criado. Edite texto, item, escala, rotação e ação."); }
            else entries.remove(id);
            return true;
        }
        if (sub.equals("remover") && args.length == 2) { Entry e=find(sender,args[1]); if(e!=null){entries.remove(e.id);removeLive(e.id);if(save())tell(sender,"Display removido.");} return true; }
        if ((sub.equals("mover") || sub.equals("movehere")) && args.length == 2) {
            Entry e=find(sender,args[1]); if(e==null)return true;
            if(!(sender instanceof Player p)){tell(sender,"Use dentro do jogo.");return true;}
            Location loc=p.getLocation();e.world=loc.getWorld().getName();e.x=loc.getX();e.y=loc.getY()+1.2;e.z=loc.getZ();e.yaw=loc.getYaw();e.pitch=0;e.placed=true;
            if(save()){spawn(e);tell(sender,"Display movido para sua posição.");} return true;
        }
        if (args.length < 3) { tell(sender,"Argumentos incompletos. Use /flutuante ajuda."); return true; }
        Entry e = find(sender,args[1]); if(e==null)return true;
        try {
            switch (sub) {
                case "texto" -> { e.title=String.join(" ",Arrays.copyOfRange(args,2,args.length)); if(e.title.length()>500){tell(sender,"Texto excede 500 caracteres.");return true;} }
                case "linha" -> {
                    if(args.length<4){tell(sender,"Use linha <id> adicionar <texto>, remover <n> ou <n> <texto>.");return true;}
                    List<String> lines=new ArrayList<>(e.title.isBlank()?List.of():Arrays.asList(e.title.split("\\|",-1)));
                    if(args[2].equalsIgnoreCase("mover")) {
                        if(args.length!=5){tell(sender,"Use linha <id> mover <origem> <destino>.");return true;}
                        int from=Integer.parseInt(args[3])-1,to=Integer.parseInt(args[4])-1;
                        if(from<0||from>=lines.size()||to<0||to>=lines.size()){tell(sender,"Linha inexistente.");return true;}
                        String moved=lines.remove(from);lines.add(to,moved);moveLineSettings(e,from,to);e.title=String.join("|",lines);
                    } else if(args[2].equalsIgnoreCase("remover")) {
                        int line=Integer.parseInt(args[3])-1;
                        if(line<0||line>=lines.size()){tell(sender,"Linha inexistente.");return true;}
                        lines.remove(line);removeLineSettings(e,line);
                        e.title=String.join("|",lines);
                    } else {
                    String content=String.join(" ",Arrays.copyOfRange(args,3,args.length));
                    if(args[2].equalsIgnoreCase("adicionar")) lines.add(content);
                    else {int line=Integer.parseInt(args[2])-1;if(line<0||line>=lines.size()){tell(sender,"Linha inexistente.");return true;}lines.set(line,content);}
                    e.title=String.join("|",lines);if(e.title.length()>500){tell(sender,"Texto excede 500 caracteres.");return true;}
                    }
                }
                case "linhatamanho" -> {
                    if(args.length!=4){tell(sender,"Use linhatamanho <id> <n> <0.5-3>.");return true;}
                    int line=Integer.parseInt(args[2])-1;List<String> lines=Arrays.asList(e.title.split("\\|",-1));float value=Float.parseFloat(args[3]);
                    if(line<0||line>=lines.size()){tell(sender,"Linha inexistente.");return true;}if(value<0.5f||value>3f){tell(sender,"Escala permitida: 0.5 a 3.");return true;}
                    while(e.lineScales.size()<lines.size())e.lineScales.add(e.textScale);e.lineScales.set(line,value);
                }
                case "fundotexto" -> e.background=parseToggle(args[2]);
                case "item" -> {
                    if(args.length==5&&args[2].equalsIgnoreCase("player_head")&&args[3].equalsIgnoreCase("skin")){
                        if(!args[4].matches("[A-Za-z0-9_]{1,16}")){tell(sender,"Nick de skin inválido. Use um nome de jogador com até 16 caracteres.");return true;}
                        e.item="PLAYER_HEAD";e.headOwner=args[4];e.model=null;
                    } else {Material m=Material.matchMaterial(args[2]);if(m==null||!m.isItem()||m.isAir()){tell(sender,"Item desconhecido.");return true;}e.item=m.name();e.headOwner="";e.model=null;}
                }
                case "cabeca" -> {if(args.length!=3||!args[2].matches("[A-Za-z0-9_]{1,16}")){tell(sender,"Use /flutuante cabeca <id> <nick> com nick válido.");return true;}e.item="PLAYER_HEAD";e.headOwner=args[2];e.model=null;}
                case "espacamento" -> {if(args.length!=4){tell(sender,"Use espacamento <id> <distancia-item-texto> <espacamento-linhas>.");return true;}e.textGap=bounded(args[2],-1,5);e.lineSpacing=bounded(args[3],-0.25,2);}
                case "linhaposicao" -> {if(args.length!=5){tell(sender,"Use linhaposicao <id> <linha> <offset-x> <offset-y>.");return true;}int n=Integer.parseInt(args[2])-1;ensureLine(e,n);e.lineOffsetsX.set(n,bounded(args[3],-10,10));e.lineOffsetsY.set(n,bounded(args[4],-10,10));e.manualTextPosition=true;}
                case "alinhamento" -> {if(args.length!=4){tell(sender,"Use alinhamento <id> <linha> <left|center|right>.");return true;}int n=Integer.parseInt(args[2])-1;ensureLine(e,n);String a=args[3].toUpperCase(Locale.ROOT);if(!Set.of("LEFT","CENTER","RIGHT","ESQUERDA","CENTRO","DIREITA").contains(a)){tell(sender,"Alinhamento: left, center ou right.");return true;}e.lineAlignments.set(n,a);}
                case "visibilidadelinha" -> {if(args.length!=4){tell(sender,"Use visibilidadelinha <id> <linha> <on|off>.");return true;}int n=Integer.parseInt(args[2])-1;ensureLine(e,n);e.lineVisible.set(n,parseToggle(args[3]));}
                case "posicionamentotexto" -> {if(!Set.of("auto","manual").contains(args[2].toLowerCase(Locale.ROOT))){tell(sender,"Use auto ou manual.");return true;}e.manualTextPosition=args[2].equalsIgnoreCase("manual");}
                case "offsettexto" -> {if(args.length!=4){tell(sender,"Use offsettexto <id> <x> <y>.");return true;}e.textOffsetX=bounded(args[2],-10,10);e.textOffsetY=bounded(args[3],-10,10);}
                case "interacao" -> e.interaction=parseToggle(args[2]);
                case "textoclicavel" -> e.clickableText=parseToggle(args[2]);
                case "distancia" -> {float n=Float.parseFloat(args[2]);if(n<1||n>8)throw new IllegalArgumentException();e.maxClickDistance=n;}
                case "hitbox" -> {if(args[2].equalsIgnoreCase("auto")){e.customHitbox=false;e.hitboxWidth=0;e.hitboxHeight=0;}else{if(args.length!=5){tell(sender,"Use hitbox <id> auto ou hitbox <id> <largura> <altura> <profundidade>.");return true;}e.customHitbox=true;e.hitboxWidth=(float)bounded(args[2],0.1,8);e.hitboxHeight=(float)bounded(args[3],0.1,8);e.hitboxDepth=(float)bounded(args[4],0.01,4);}}
                case "modelo" -> { int value=Integer.parseInt(args[2]); if(value<0){tell(sender,"ID de modelo deve ser positivo.");return true;} e.model=value; }
                case "escala" -> { float value=Float.parseFloat(args[2]);if(value<0.2f||value>5f){tell(sender,"Escala permitida: 0.2 a 5.");return true;}e.scale=value; }
                case "textoescala" -> { float value=Float.parseFloat(args[2]);if(value<0.5f||value>3f){tell(sender,"Escala do texto permitida: 0.5 a 3.");return true;}e.textScale=value; }
                case "girar" -> { boolean on=parseToggle(args[2]);e.rotating=on;if(args.length>=4){e.degrees=Float.parseFloat(args[3]);if(e.degrees<1||e.degrees>360){tell(sender,"Velocidade: 1 a 360 graus por segundo.");return true;}} }
                case "brilho" -> e.glint=parseToggle(args[2]);
                case "flutuar" -> {boolean on=parseToggle(args[2]);float amplitude=e.floatAmplitude;if(args.length>=4){amplitude=Float.parseFloat(args[3]);if(amplitude<0||amplitude>0.3f){tell(sender,"Amplitude permitida: 0 a 0.3 blocos.");return true;}}e.floating=on;e.floatAmplitude=amplitude;}
                case "acao" -> { String action=String.join(" ",Arrays.copyOfRange(args,2,args.length)).replaceFirst("^/",""); if(!action.matches("[A-Za-z0-9_:-]+(?: [A-Za-z0-9_:%.-]+)*")){tell(sender,"Comando inválido. Não use barra inicial; exemplo: modos.");return true;} e.action=action; }
                case "fundo" -> e.background=parseToggle(args[2]);
                case "sombra" -> e.shadow=parseToggle(args[2]);
                default -> { tell(sender,"Subcomando desconhecido. Use /flutuante ajuda.");return true; }
            }
            if(save()){spawn(e);tell(sender,"Display atualizado.");}
        } catch (IllegalArgumentException ex) { tell(sender,"Valor inválido. Confira o formato em /flutuante ajuda."); }
        return true;
    }

    private double bounded(String value,double min,double max){double n=Double.parseDouble(value);if(!Double.isFinite(n)||n<min||n>max)throw new IllegalArgumentException();return n;}
    private void ensureLine(Entry e,int n){if(n<0||n>=lines(e).size())throw new IllegalArgumentException();while(e.lineOffsetsX.size()<=n)e.lineOffsetsX.add(e.textOffsetX);while(e.lineOffsetsY.size()<=n)e.lineOffsetsY.add(0d);while(e.lineAlignments.size()<=n)e.lineAlignments.add("CENTER");while(e.lineVisible.size()<=n)e.lineVisible.add(true);}
    private void moveLineSettings(Entry e,int from,int to){move(e.lineScales,from,to);move(e.lineOffsetsX,from,to);move(e.lineOffsetsY,from,to);move(e.lineGaps,from,to);move(e.lineAlignments,from,to);move(e.lineVisible,from,to);}
    private <T> void move(List<T> list,int from,int to){if(from>=list.size())return;T value=list.remove(from);if(to>=list.size())list.add(value);else list.add(to,value);}

    private boolean parseToggle(String input) {
        if (Set.of("on","ligar","sim").contains(input.toLowerCase(Locale.ROOT))) return true;
        if (Set.of("off","desligar","nao","não").contains(input.toLowerCase(Locale.ROOT))) return false;
        throw new IllegalArgumentException("Use on/off.");
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!command.testPermissionSilent(sender)) return List.of();
        if(args.length==1)return starts(List.of("criar","texto","linha","linhatamanho","item","cabeca","modelo","escala","textoescala","girar","brilho","flutuar","acao","mover","movehere","fundo","fundotexto","sombra","espacamento","linhaposicao","alinhamento","visibilidadelinha","posicionamentotexto","offsettexto","interacao","textoclicavel","distancia","hitbox","debug","listar","remover","ajuda"),args[0]);
        if(args.length==2&&args[0].equalsIgnoreCase("criar"))return List.of("seletor");
        if(args.length==2)return entries.keySet().stream().filter(s->s.toLowerCase(Locale.ROOT).startsWith(args[1].toLowerCase(Locale.ROOT))).toList();
        if(args.length==3&&Set.of("girar","brilho","flutuar","fundo","fundotexto","sombra").contains(args[0].toLowerCase(Locale.ROOT)))return starts(List.of("on","off"),args[2]);
        if(args.length==3&&args[0].equalsIgnoreCase("acao"))return starts(List.of("modos","lobby","spawn"),args[2]);
        if(args.length==3&&Set.of("item","criar").contains(args[0].toLowerCase(Locale.ROOT)))return starts(Arrays.stream(Material.values()).filter(Material::isItem).filter(m->!m.isAir()).map(m->m.name().toLowerCase(Locale.ROOT)).toList(),args[2]);
        return List.of();
    }

    private static List<String> starts(Collection<String> choices,String typed){String t=typed.toLowerCase(Locale.ROOT);return choices.stream().filter(s->s.toLowerCase(Locale.ROOT).startsWith(t)).limit(100).toList();}
}
