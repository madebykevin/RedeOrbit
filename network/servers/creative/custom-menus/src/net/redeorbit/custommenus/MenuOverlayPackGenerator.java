package net.redeorbit.custommenus;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;

/** Creates menu-scoped bitmap-font overlays; generated files are merged into Orbit's pack by compactar.ps1. */
final class MenuOverlayPackGenerator {
    private static final int FIRST_GLYPH = 0xF0000;
    private static final int FIRST_SPACER = 0xF1000;
    private static final int PANEL = 0xFFC6C6C6;
    private final File output;
    private String revision = "none";

    MenuOverlayPackGenerator(File dataFolder) {
        output = new File(dataFolder, "pack-output/assets/orbit");
    }

    void generate(Collection<MenuDefinition> menus) throws IOException {
        File font = new File(output, "font/custommenus.json");
        File textures = new File(output, "textures/gui/custommenus");
        if (textures.exists()) deleteTree(textures);
        if (!textures.mkdirs() && !textures.isDirectory()) throw new IOException("Não foi possível criar pasta de texturas geradas");

        Map<Integer, Integer> spacerAdvances = new java.util.LinkedHashMap<>();
        StringBuilder bitmapProviders = new StringBuilder();
        int index = 0;
        for (MenuDefinition menu : menus) {
            if (menu.appearance == MenuDefinition.Appearance.VANILLA) continue;
            int menuIndex = index++;
            int glyph = FIRST_GLYPH + menuIndex;
            // Inventory titles start 8 px from the left edge. Place the 176 px
            // overlay at the GUI origin, then restore the title cursor exactly.
            spacerAdvances.put(FIRST_SPACER + menuIndex * 2, -9);
            spacerAdvances.put(FIRST_SPACER + menuIndex * 2 + 1, -167);
            boolean lobbyMenu = "lobby".equalsIgnoreCase(menu.scope);
            int height = lobbyMenu ? 180 : 18 + menu.rows * 18;
            BufferedImage image = new BufferedImage(176, height, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = image.createGraphics();
            try {
                graphics.setComposite(AlphaComposite.Src);
                graphics.setColor(new Color(PANEL, true));
                int firstVisibleColumn = (9 - menu.columns) / 2;
                for (int row = 0; row < menu.rows; row++) {
                    for (int column = 0; column < 9; column++) {
                        int slot = row * 9 + column;
                        MenuDefinition.SlotAppearance state = menu.slotAppearances.getOrDefault(slot, MenuDefinition.SlotAppearance.DEFAULT);
                        boolean insideVisibleColumns = column >= firstVisibleColumn && column < firstVisibleColumn + menu.columns;
                        MenuDefinition.MenuItem item = menu.items.get(slot);
                        boolean itemIsVisible = insideVisibleColumns && item != null && !item.hidden
                                && state != MenuDefinition.SlotAppearance.HIDDEN;
                        boolean cover = !insideVisibleColumns || switch (state) {
                            case FRAMED -> false;
                            case FRAMELESS, HIDDEN -> true;
                            case DEFAULT -> menu.appearance == MenuDefinition.Appearance.CLEAN && !itemIsVisible;
                        };
                        if (cover) graphics.fillRect(8 + column * 18, 18 + row * 18, 18, 18);
                    }
                }
                if (lobbyMenu) drawLobbyFooter(graphics, menu.id);
            } finally { graphics.dispose(); }
            File png = new File(textures, menu.id + ".png");
            if (!ImageIO.write(image, "png", png)) throw new IOException("Não há gravador PNG disponível");
            if (!bitmapProviders.isEmpty()) bitmapProviders.append(',');
            bitmapProviders.append("{\"type\":\"bitmap\",\"file\":\"orbit:gui/custommenus/")
                    .append(menu.id).append(".png\",\"ascent\":14,\"height\":")
                    .append(height).append(",\"chars\":[\"").append(codepoint(glyph)).append("\"]}");
        }
        StringBuilder providers = new StringBuilder("{\"providers\":[{\"type\":\"space\",\"advances\":{");
        boolean firstAdvance = true;
        for (Map.Entry<Integer, Integer> advance : spacerAdvances.entrySet()) {
            if (!firstAdvance) providers.append(',');
            firstAdvance = false;
            providers.append('\"').append(codepoint(advance.getKey())).append("\":").append(advance.getValue());
        }
        providers.append("}}");
        if (!bitmapProviders.isEmpty()) providers.append(',').append(bitmapProviders);
        providers.append("]}");
        if (index == 0) {
            Files.deleteIfExists(font.toPath());
            if (textures.exists()) deleteTree(textures);
            revision = "none";
        } else {
            File parent = font.getParentFile();
            if (!parent.mkdirs() && !parent.isDirectory()) throw new IOException("Não foi possível criar pasta de fontes geradas");
            Files.writeString(font.toPath(), providers, StandardCharsets.UTF_8);
            revision = digest(font, textures);
        }
        File revisionFile = new File(output, "../../revision.txt");
        File revisionParent = revisionFile.getCanonicalFile().getParentFile();
        if (!revisionParent.mkdirs() && !revisionParent.isDirectory()) throw new IOException("Não foi possível salvar revisão do pacote");
        Files.writeString(revisionFile.getCanonicalFile().toPath(), revision, StandardCharsets.US_ASCII);
    }

    private static void drawLobbyFooter(Graphics2D graphics, String menuId) {
        int top = 91;
        graphics.setColor(new Color(PANEL, true));
        graphics.fillRect(8, top, 160, 180 - top);
        graphics.setColor(new Color(0xF0191919, true));
        graphics.fillRoundRect(14, top + 6, 148, 68, 7, 7);
        graphics.setColor(new Color(0xFF505050, true));
        graphics.drawRoundRect(14, top + 6, 148, 68, 7, 7);
        graphics.setFont(new Font(Font.MONOSPACED, Font.BOLD, 11));
        if ("lobby_modos".equalsIgnoreCase(menuId)) {
            centeredLine(graphics, "DISCORD  •  YOUTUBE", 112, new Color(0xFFC58CFF, true));
            centeredLine(graphics, "MANTENHA O SERVIDOR", 131, Color.WHITE);
            centeredLine(graphics, "ATIVO APOIANDO", 148, new Color(0xFF55FF55, true));
            centeredLine(graphics, "A REDE ORBIT", 165, new Color(0xFFFFAA00, true));
        } else {
            centeredLine(graphics, "MANTENHA O SERVIDOR", 126, Color.WHITE);
            centeredLine(graphics, "ATIVO APOIANDO", 144, new Color(0xFF55FF55, true));
            centeredLine(graphics, "A REDE ORBIT", 162, new Color(0xFFFFAA00, true));
        }
    }

    private static void centeredLine(Graphics2D graphics, String text, int baseline, Color color) {
        FontMetrics metrics = graphics.getFontMetrics();
        int x = 88 - metrics.stringWidth(text) / 2;
        graphics.setColor(new Color(0xCC000000, true));
        graphics.drawString(text, x + 1, baseline + 1);
        graphics.setColor(color);
        graphics.drawString(text, x, baseline);
    }

    String revision() { return revision; }

    private static String digest(File font, File textures) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            if (font.isFile()) digest.update(Files.readAllBytes(font.toPath()));
            File[] images = textures.listFiles((dir, name) -> name.endsWith(".png"));
            if (images != null) {
                java.util.Arrays.sort(images, java.util.Comparator.comparing(File::getName));
                for (File image : images) { digest.update(image.getName().getBytes(StandardCharsets.UTF_8)); digest.update(Files.readAllBytes(image.toPath())); }
            }
            return java.util.HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    static int glyphFor(Collection<MenuDefinition> menus, String menuId) {
        int index = menuIndex(menus, menuId);
        return index < 0 ? -1 : FIRST_GLYPH + index;
    }

    static int leftSpacerFor(Collection<MenuDefinition> menus, String menuId) {
        int index = menuIndex(menus, menuId);
        return index < 0 ? -1 : FIRST_SPACER + index * 2;
    }

    static int rightSpacerFor(Collection<MenuDefinition> menus, String menuId) {
        int index = menuIndex(menus, menuId);
        return index < 0 ? -1 : FIRST_SPACER + index * 2 + 1;
    }

    private static int menuIndex(Collection<MenuDefinition> menus, String menuId) {
        int index = 0;
        for (MenuDefinition menu : menus) {
            if (menu.appearance == MenuDefinition.Appearance.VANILLA) continue;
            if (menu.id.equalsIgnoreCase(menuId)) return index;
            index++;
        }
        return -1;
    }

    private static String codepoint(int codepoint) { return new String(Character.toChars(codepoint)); }

    private static void deleteTree(File directory) throws IOException {
        if (!directory.exists()) return;
        File[] children = directory.listFiles();
        if (children != null) for (File child : children) {
            if (child.isDirectory()) deleteTree(child);
            else Files.deleteIfExists(child.toPath());
        }
        Files.deleteIfExists(directory.toPath());
    }
}
