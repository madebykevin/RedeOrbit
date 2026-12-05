package com.nametag;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.luckperms.api.model.user.User;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.io.File;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Manages player nametags using TextDisplay entities.
 * 
 * Creates a TextDisplay entity that follows each player, displaying:
 * Line 1: Clan name (if available)
 * Line 2: [Rank] PlayerName [Ping]
 * 
 * Uses PersistentDataContainer to tag our entities for reliable cleanup.
 */
public class NametagManager {

    private final NametagPlugin plugin;
    private final Map<String, TextColor> rankColors;
    private final Map<String, String> rankGlyphs;
    
    // PDC keys for identification
    private final NamespacedKey NAMETAG_KEY;
    private final NamespacedKey OWNER_KEY;
    
    // Track TextDisplay entities by player UUID
    private final Map<UUID, TextDisplay> nametagDisplays = new HashMap<>();
    
    // Cache previous nametag content to avoid unnecessary updates
    private final Map<UUID, String> contentCache = new HashMap<>();
    
    // Track which players have hidden nametags (vanished)
    private final Set<UUID> hiddenPlayers = new HashSet<>();

    // Prevent recreate/update tasks from rebuilding a nametag during cross-world teleports.
    private final Set<UUID> suppressedPlayers = new HashSet<>();
    
    // Serializers for converting color codes
    private final LegacyComponentSerializer legacySerializer = LegacyComponentSerializer.legacySection();
    
    public NametagManager(NametagPlugin plugin) {
        this.plugin = plugin;
        this.rankColors = loadOrbitRankColors();
        this.rankGlyphs = loadOrbitRankGlyphs();
        this.NAMETAG_KEY = new NamespacedKey(plugin, "nametag");
        this.OWNER_KEY = new NamespacedKey(plugin, "owner");
    }

    private Map<String, TextColor> loadOrbitRankColors() {
        Map<String, TextColor> colors = new HashMap<>();

        // Explicit BetterNametags settings take priority. This keeps name colors
        // independent from formatting embedded in LuckPerms prefixes (Orbit uses glyphs).
        var configuredRanks = plugin.getConfig().getConfigurationSection("nametag.rank-colors");
        if (configuredRanks != null) {
            for (String group : configuredRanks.getKeys(false)) {
                TextColor color = parseConfiguredColor(configuredRanks.getString(group));
                if (color != null) colors.put(group.toLowerCase(Locale.ROOT), color);
            }
        }

        Plugin orbitAdmin = Bukkit.getPluginManager().getPlugin("OrbitAdmin");
        if (orbitAdmin == null) return Map.copyOf(colors);

        File ranksFile = new File(orbitAdmin.getDataFolder(), "promocoes.yml");
        if (!ranksFile.isFile()) return Map.copyOf(colors);
        YamlConfiguration ranks = YamlConfiguration.loadConfiguration(ranksFile);
        var section = ranks.getConfigurationSection("ranks");
        if (section == null) return Map.copyOf(colors);

        for (String group : section.getKeys(false)) {
            String hex = ranks.getString("ranks." + group + ".color");
            if (hex == null) continue;
            TextColor color = parseConfiguredColor(hex);
            if (color != null) colors.putIfAbsent(group.toLowerCase(Locale.ROOT), color);
        }
        plugin.getLogger().info("Cores de nick carregadas para os cargos: " + String.join(", ", colors.keySet()));
        return Map.copyOf(colors);
    }

    private TextColor parseConfiguredColor(String hex) {
        if (hex == null || hex.isBlank()) return null;
        try {
            return TextColor.fromHexString(hex.trim());
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private Map<String, String> loadOrbitRankGlyphs() {
        Map<String, String> glyphs = new HashMap<>();
        Plugin orbitAdmin = Bukkit.getPluginManager().getPlugin("OrbitAdmin");
        if (orbitAdmin == null) return Map.of();
        File ranksFile = new File(orbitAdmin.getDataFolder(), "promocoes.yml");
        if (!ranksFile.isFile()) return Map.of();
        YamlConfiguration ranks = YamlConfiguration.loadConfiguration(ranksFile);
        var section = ranks.getConfigurationSection("ranks");
        if (section == null) return Map.of();

        for (String group : section.getKeys(false)) {
            String glyph = decodeConfiguredGlyph(ranks.getString("ranks." + group + ".glyph", ""));
            if (!glyph.isBlank()) glyphs.put(group.toLowerCase(Locale.ROOT), glyph);
        }
        return Map.copyOf(glyphs);
    }

    private String decodeConfiguredGlyph(String value) {
        if (value == null) return "";
        String glyph = value.trim();
        if (glyph.length() == 6 && glyph.charAt(0) == '\\' && glyph.charAt(1) == 'u') {
            try {
                return Character.toString((char) Integer.parseInt(glyph.substring(2), 16));
            } catch (NumberFormatException ignored) {
                return "";
            }
        }
        return glyph;
    }

    /**
     * Create the nametag TextDisplay for a player.
     * 
     * @param player The player to create nametag for
     */
    public void createNametag(Player player) {
        if (isNametagSuppressed(player)) {
            return;
        }

        // Check vanish first - don't create if vanished
        if (isPlayerVanished(player)) {
            return;
        }

        // Remove existing nametag first if any
        forceRemoveNametag(player);
        
        // Spawn the TextDisplay entity at player's location
        TextDisplay display = player.getWorld().spawn(
            getDisplayLocation(player),
            TextDisplay.class,
            textDisplay -> {
                configureDisplay(textDisplay, player);
                // Tag with PDC for identification
                textDisplay.getPersistentDataContainer().set(NAMETAG_KEY, PersistentDataType.BYTE, (byte) 1);
                textDisplay.getPersistentDataContainer().set(OWNER_KEY, PersistentDataType.STRING, player.getUniqueId().toString());
                
                // Set visibility - visible by default
                textDisplay.setVisibleByDefault(true);
            }
        );

        // Store reference
        nametagDisplays.put(player.getUniqueId(), display);
        updateDisplayPosition(player, display);
        
        // Initial content update
        updateNametagContent(player, display);
        
        // Update TAB list if enabled
        if (plugin.isTabListDisplay()) {
            updateTabList(player);
        }
    }

    /**
     * Configure the TextDisplay entity properties.
     */
    private void configureDisplay(TextDisplay display, Player player) {
        // Billboard - always face the viewer
        display.setBillboard(Display.Billboard.CENTER);
        
        // See-through-walls based on config (true = vanilla-like, visible through walls)
        display.setSeeThrough(plugin.isSeeThroughWalls());
        
        // View range (1.0 = 64 blocks, normal)
        display.setViewRange(1.0f);
        
        // Text shadow for readability
        display.setShadowed(plugin.hasTextShadow());
        
        // Background
        if (plugin.getBackgroundOpacity() <= 0) {
            display.setDefaultBackground(false);
            display.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        } else {
            display.setDefaultBackground(false);
            int alpha = (int) (plugin.getBackgroundOpacity() * 255);
            display.setBackgroundColor(Color.fromARGB(alpha, 0, 0, 0));
        }
        
        // Scale and position transformation
        float scale = plugin.getScale();
        float yOffset = plugin.getVerticalOffset();
        
        display.setTransformation(new Transformation(
            new Vector3f(0, yOffset, 0),  // Translation (height offset)
            new AxisAngle4f(),             // Left rotation
            new Vector3f(scale, scale, scale), // Scale
            new AxisAngle4f()              // Right rotation
        ));
        
        // Text alignment
        display.setAlignment(TextDisplay.TextAlignment.CENTER);
        
        // Line width (wider to prevent awkward wrapping)
        display.setLineWidth(200);
        
        // Make it non-persistent (doesn't save to disk)
        display.setPersistent(false);
    }

    /**
     * Update the nametag content for a player.
     * 
     * @param player The player to update
     */
    public void updateNametag(Player player) {
        if (isNametagSuppressed(player)) {
            return;
        }

        // VANISH CHECK: If vanished, ensure nametag is hidden
        if (isPlayerVanished(player)) {
            TextDisplay display = nametagDisplays.get(player.getUniqueId());
            if (display != null && display.isValid()) {
                // Just ensure it's hidden, don't remove
                if (display.isVisibleByDefault()) {
                    display.setVisibleByDefault(false);
                    for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
                        if (!onlinePlayer.equals(player)) {
                            onlinePlayer.hideEntity(plugin, display);
                        }
                    }
                }
            }
            return;
        }
        
        // DEAD CHECK: Don't update nametag if player is dead
        if (player.isDead()) {
            if (hasNametag(player)) {
                forceRemoveNametag(player);
            }
            return;
        }

        TextDisplay display = nametagDisplays.get(player.getUniqueId());
        if (display == null || !display.isValid()) {
            // Display was removed or invalid, recreate it
            createNametag(player);
            return;
        }

        if (!updateDisplayPosition(player, display)) {
            forceRemoveNametag(player);
            return;
        }
        
        // Update the content
        updateNametagContent(player, display);
    }
    
    /**
     * Update the actual content of a nametag display.
     */
    private void updateNametagContent(Player player, TextDisplay display) {
        // Build the nametag content
        Component content = buildNametagContent(player);
        String contentString = content.toString();
        
        // Check cache to avoid unnecessary updates
        String cached = contentCache.get(player.getUniqueId());
        if (cached != null && cached.equals(contentString)) {
            return; // No change
        }
        
        // Update the display
        display.text(content);
        contentCache.put(player.getUniqueId(), contentString);
    }

    /**
     * Remove the nametag for a player (normal cleanup).
     * 
     * @param player The player whose nametag to remove
     */
    public void removeNametag(Player player) {
        forceRemoveNametag(player);
    }
    
    /**
     * Force remove nametag - aggressive cleanup for death/quit.
     * Removes the entity unconditionally and also removes any TextDisplay passengers.
     * 
     * @param player The player to cleanup
     */
    public void forceRemoveNametag(Player player) {
        UUID uuid = player.getUniqueId();
        TextDisplay display = nametagDisplays.remove(uuid);
        contentCache.remove(uuid);
        hiddenPlayers.remove(uuid);
        
        // Remove tracked display if exists
        if (display != null) {
            try {
                // Eject before removing to prevent task failures
                player.removePassenger(display);
                display.remove();
            } catch (Exception ignored) {}
        }
        
        // Also scan and remove any TextDisplay passengers from the player
        try {
            for (Entity passenger : player.getPassengers()) {
                if (passenger instanceof TextDisplay) {
                    TextDisplay td = (TextDisplay) passenger;
                    if (isOurEntity(td)) {
                        player.removePassenger(td);
                        td.remove();
                    }
                }
            }
        } catch (Exception ignored) {
            // Player might be in invalid state
        }
    }
    
    /**
     * Check if a TextDisplay entity is one of ours using PDC.
     */
    public boolean isOurEntity(TextDisplay display) {
        if (display == null) return false;
        return display.getPersistentDataContainer().has(NAMETAG_KEY, PersistentDataType.BYTE);
    }
    
    /**
     * Get the owner UUID of a nametag entity.
     */
    public UUID getEntityOwner(TextDisplay display) {
        if (display == null) return null;
        String uuidStr = display.getPersistentDataContainer().get(OWNER_KEY, PersistentDataType.STRING);
        if (uuidStr == null) return null;
        try {
            return UUID.fromString(uuidStr);
        } catch (Exception e) {
            return null;
        }
    }
    
    /**
     * Cleanup orphaned nametag entities in all worlds.
     * Called periodically to catch any entities that weren't properly cleaned up.
     */
    public void cleanupOrphanedEntities() {
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity instanceof TextDisplay) {
                    TextDisplay display = (TextDisplay) entity;
                    
                    // Check if this is one of our entities
                    if (isOurEntity(display)) {
                        UUID ownerUuid = getEntityOwner(display);
                        
                        // Remove if: no owner, owner offline, stale duplicate, or wrong world.
                        if (ownerUuid == null) {
                            display.remove();
                            continue;
                        }
                        
                        Player owner = Bukkit.getPlayer(ownerUuid);
                        if (owner == null || !owner.isOnline()) {
                            // Owner is offline - this is an orphan
                            display.remove();
                            continue;
                        }

                        TextDisplay trackedDisplay = nametagDisplays.get(ownerUuid);
                        if (trackedDisplay != display || !owner.getWorld().equals(display.getWorld())) {
                            display.remove();
                            if (trackedDisplay == display) {
                                nametagDisplays.remove(ownerUuid);
                                contentCache.remove(ownerUuid);
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Check if a player is vanished using metadata.
     */
    private boolean isPlayerVanished(Player player) {
        return player.hasMetadata("vanished") && 
               player.getMetadata("vanished").stream().anyMatch(meta -> meta.asBoolean());
    }

    /**
     * Update the TAB list display for a player.
     * 
     * @param player The player to update
     */
    public void updateTabList(Player player) {
        if (!plugin.isTabListDisplay()) {
            return;
        }
        
        TextComponent.Builder builder = Component.text();
        
        // Rank
        String rankPrefix = getRankPrefix(player);
        if (rankPrefix != null && !rankPrefix.isEmpty()) {
            Component prefix = parseColorCodes(rankPrefix);
            builder.append(prefix);
            // Add space if prefix doesn't have one
            if (!rankPrefix.endsWith(" ")) {
                builder.append(Component.text(" "));
            }
        }
        
        // 3. Name (with rank color if enabled)
        builder.append(buildPlayerNameComponent(player, rankPrefix));
        
        player.playerListName(builder.build());
    }

    /** Orbit layout: rank and voice state above the plain player name. */
    private Component buildNametagContent(Player player) {
        TextComponent.Builder builder = Component.text();
        String rankPrefix = getRankPrefix(player);
        boolean hasRank = rankPrefix != null && !rankPrefix.isBlank();
        if (hasRank) {
            // Match TAB's configured tagprefix: &l%luckperms-prefix%.
            builder.append(parseColorCodes("&l" + rankPrefix.trim()));
        }

        String voiceState = getOrbitVoiceState(player);
        if (voiceState != null) {
            if (hasRank) builder.append(Component.space());
            NamedTextColor color = switch (voiceState) {
                case "SPEAKING" -> NamedTextColor.GREEN;
                case "DISABLED" -> NamedTextColor.RED;
                default -> NamedTextColor.GRAY;
            };
            builder.append(Component.text("\uE028", color));
        }

        return builder.build();
    }

    private String getOrbitVoiceState(Player player) {
        return player.getMetadata("orbit_voice_state").stream()
            .filter(value -> value.getOwningPlugin() != null && value.getOwningPlugin().getName().equals("OrbitAdmin"))
            .map(value -> value.asString())
            .findFirst().orElse(null);
    }
    
    /**
     * Build the player name component with optional rank color inheritance.
     */
    private Component buildPlayerNameComponent(Player player, String rankPrefix) {
        String playerName = player.getName();
        
        if (plugin.isNameInheritsRankColor()) {
            TextColor rankColor = getConfiguredRankColor(player, rankPrefix);
            if (rankColor == null && rankPrefix != null && !rankPrefix.isEmpty()) {
                rankColor = extractLastColor(rankPrefix);
            }
            if (rankColor != null) {
                return Component.text(playerName, rankColor).decoration(TextDecoration.BOLD, false);
            }
        }
        
        // Default: white
        return Component.text(playerName, NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false);
    }


    private TextColor getConfiguredRankColor(Player player, String rankPrefix) {
        if (plugin.getLuckPermsApi() != null) {
            try {
                User user = plugin.getLuckPermsApi().getUserManager().getUser(player.getUniqueId());
                if (user != null && user.getPrimaryGroup() != null) {
                    TextColor primaryColor = rankColors.get(user.getPrimaryGroup().toLowerCase(Locale.ROOT));
                    if (primaryColor != null) return primaryColor;
                }
            } catch (RuntimeException ignored) {
                // Prefix matching below still works if LuckPerms has no cached user.
            }
        }

        // Inherited LuckPerms ranks often leave the primary group as "default".
        // Match the visible rank label in the effective prefix to OrbitAdmin's
        // canonical rank-color table instead of inheriting the trailing white reset.
        if (rankPrefix != null && !rankPrefix.isBlank()) {
            for (Map.Entry<String, String> entry : rankGlyphs.entrySet()) {
                if (rankPrefix.contains(entry.getValue())) {
                    TextColor glyphColor = rankColors.get(entry.getKey());
                    if (glyphColor != null) return glyphColor;
                }
            }

            String normalized = rankPrefix.replace('&', '§').toLowerCase(Locale.ROOT);
            return rankColors.entrySet().stream()
                .sorted((left, right) -> Integer.compare(right.getKey().length(), left.getKey().length()))
                .filter(entry -> normalized.matches("(?s).*?(?<![a-z0-9])" +
                    java.util.regex.Pattern.quote(entry.getKey()) + "(?![a-z0-9]).*"))
                .map(Map.Entry::getValue)
                .findFirst().orElse(null);
        }
        return null;
    }
    
    /**
     * Extract the last color from a legacy color-coded string.
     */
    private TextColor extractLastColor(String text) {
        if (text == null || text.isEmpty()) return null;
        
        // Normalize color codes
        text = text.replace('&', '§');

        for (int i = 0; i < text.length() - 1; i++) {
            if (text.charAt(i) != '§') {
                continue;
            }

            char code = Character.toLowerCase(text.charAt(i + 1));

            // Handle hex color syntax: §x§R§R§G§G§B§B
            if (code == 'x' && i + 13 < text.length()) {
                StringBuilder hex = new StringBuilder(6);
                boolean validHex = true;

                for (int j = i + 2; j <= i + 12; j += 2) {
                    if (text.charAt(j) != '§') {
                        validHex = false;
                        break;
                    }

                    char hexChar = text.charAt(j + 1);
                    if (Character.digit(hexChar, 16) == -1) {
                        validHex = false;
                        break;
                    }

                    hex.append(hexChar);
                }

                if (validHex) {
                    return TextColor.fromHexString("#" + hex);
                }
                continue;
            }

            TextColor parsed = legacyCodeToColor(code);
            if (parsed != null) {
                return parsed;
            } else if (code == 'r') {
                return NamedTextColor.WHITE;
            }
        }

        return null;
    }

    private TextColor legacyCodeToColor(char code) {
        return switch (code) {
            case '0' -> NamedTextColor.BLACK;
            case '1' -> NamedTextColor.DARK_BLUE;
            case '2' -> NamedTextColor.DARK_GREEN;
            case '3' -> NamedTextColor.DARK_AQUA;
            case '4' -> NamedTextColor.DARK_RED;
            case '5' -> NamedTextColor.DARK_PURPLE;
            case '6' -> NamedTextColor.GOLD;
            case '7' -> NamedTextColor.GRAY;
            case '8' -> NamedTextColor.DARK_GRAY;
            case '9' -> NamedTextColor.BLUE;
            case 'a' -> NamedTextColor.GREEN;
            case 'b' -> NamedTextColor.AQUA;
            case 'c' -> NamedTextColor.RED;
            case 'd' -> NamedTextColor.LIGHT_PURPLE;
            case 'e' -> NamedTextColor.YELLOW;
            case 'f' -> NamedTextColor.WHITE;
            default -> null;
        };
    }

    /**
     * Parse legacy color codes (& and §) to Adventure components.
     */
    private Component parseColorCodes(String text) {
        // Convert & to § for consistency
        text = text.replace('&', '§');
        return legacySerializer.deserialize(text);
    }

    /**
     * Get color for ping value.
     */
    private NamedTextColor getPingColor(int ping) {
        if (ping < 50) {
            return NamedTextColor.GREEN;
        } else if (ping < 100) {
            return NamedTextColor.YELLOW;
        } else if (ping < 200) {
            return NamedTextColor.GOLD;
        } else {
            return NamedTextColor.RED;
        }
    }

    /**
     * Calculate display height based on player state.
     */
    private double getDisplayHeight(Player player) {
        // Base height above player's head
        return 2.0 + plugin.getVerticalOffset();
    }

    /**
     * Get rank prefix from LuckPerms.
     */
    private String getRankPrefix(Player player) {
        if (!plugin.hasLuckPerms() || plugin.getLuckPermsApi() == null) {
            return "";
        }

        try {
            User user = plugin.getLuckPermsApi().getUserManager().getUser(player.getUniqueId());
            
            if (user == null) {
                return "";
            }

            // Get prefix from cached meta data
            String prefix = user.getCachedData().getMetaData().getPrefix();

            if (prefix != null && !prefix.isEmpty()) {
                return prefix;
            }

            String primaryGroup = user.getPrimaryGroup();
            if (primaryGroup != null) {
                var group = plugin.getLuckPermsApi().getGroupManager().getGroup(primaryGroup);
                if (group != null) {
                    String groupPrefix = group.getCachedData().getMetaData().getPrefix();
                    if (groupPrefix != null && !groupPrefix.isEmpty()) return groupPrefix;
                }
            }

            // Fallback if the user has a group without a configured prefix.
            if (primaryGroup != null && !primaryGroup.equalsIgnoreCase("default")) {
                String displayGroup = primaryGroup.substring(0, 1).toUpperCase() 
                    + primaryGroup.substring(1).toLowerCase();
                return "§7[" + displayGroup + "]";
            }

            return "";
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * Restore the display entity after same-world teleport/respawn.
     */
    public void remountDisplay(Player player) {
        if (isNametagSuppressed(player)) {
            return;
        }

        // If vanished, don't remount - just ensure it's hidden
        if (isPlayerVanished(player)) {
            TextDisplay display = nametagDisplays.get(player.getUniqueId());
            if (display != null && display.isValid()) {
                if (display.isVisibleByDefault()) {
                    display.setVisibleByDefault(false);
                    for (Player onlinePlayer : Bukkit.getOnlinePlayers()) {
                        if (!onlinePlayer.equals(player)) {
                            onlinePlayer.hideEntity(plugin, display);
                        }
                    }
                }
            }
            return;
        }
        
        TextDisplay display = nametagDisplays.get(player.getUniqueId());
        if (display != null && display.isValid()) {
            updateDisplayPosition(player, display);
        } else {
            // Recreate if missing
            createNametag(player);
        }
    }

    /** Ensure the display is mounted so it follows immediately without per-tick teleports. */
    public void followPlayer(Player player) {
        if (isNametagSuppressed(player) || isPlayerVanished(player) || player.isDead()) {
            return;
        }

        TextDisplay display = nametagDisplays.get(player.getUniqueId());
        if (display == null || !display.isValid()) {
            return;
        }

        if (!updateDisplayPosition(player, display)) {
            forceRemoveNametag(player);
            return;
        }
        updateNametagContent(player, display);
    }

    private boolean updateDisplayPosition(Player player, TextDisplay display) {
        if (!player.getWorld().equals(display.getWorld())) {
            return false;
        }

        if (display.getVehicle() == player) return true;
        if (player.addPassenger(display)) return true;
        // Some server builds do not allow a player to carry a TextDisplay; keep the tag visible.
        return display.teleport(getDisplayLocation(player));
    }

    private Location getDisplayLocation(Player player) {
        return player.getLocation().clone().add(0, getDisplayHeight(player), 0);
    }

    public void setNametagSuppressed(Player player, boolean suppressed) {
        UUID uuid = player.getUniqueId();
        if (suppressed) {
            suppressedPlayers.add(uuid);
        } else {
            suppressedPlayers.remove(uuid);
        }
    }

    public boolean isNametagSuppressed(Player player) {
        return suppressedPlayers.contains(player.getUniqueId());
    }

    /**
     * Check if a player has a nametag display.
     */
    public boolean hasNametag(Player player) {
        TextDisplay display = nametagDisplays.get(player.getUniqueId());
        return display != null && display.isValid();
    }
    
    /**
     * Check if a display is one of our managed displays (for dismount handler).
     */
    public boolean isOurDisplay(TextDisplay display) {
        return isOurEntity(display);
    }
    
    /**
     * Get the TextDisplay for a player (for external access).
     */
    public TextDisplay getDisplay(Player player) {
        return nametagDisplays.get(player.getUniqueId());
    }
    
    /**
     * Mark a player as having a hidden nametag.
     */
    public void markAsHidden(Player player) {
        hiddenPlayers.add(player.getUniqueId());
    }
    
    /**
     * Mark a player as having a visible nametag.
     */
    public void markAsVisible(Player player) {
        hiddenPlayers.remove(player.getUniqueId());
    }
    
    /**
     * Check if a player's nametag is marked as hidden.
     */
    public boolean isMarkedHidden(Player player) {
        return hiddenPlayers.contains(player.getUniqueId());
    }
}
