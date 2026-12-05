package net.redeorbit.custommenus.test;

import net.redeorbit.custommenus.api.CustomMenusAPI;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.nio.file.Files;

public final class CustomMenusSmokeProbe extends JavaPlugin {
    @Override public void onEnable() {
        Bukkit.getScheduler().runTaskLater(this, () -> {
            try {
                CustomMenusAPI api=Bukkit.getServicesManager().load(CustomMenusAPI.class);
                require(api!=null,"public API service registered");
                Object menusPlugin=Bukkit.getPluginManager().getPlugin("CustomMenus");
                java.lang.reflect.Field controllerField=menusPlugin.getClass().getDeclaredField("controller");controllerField.setAccessible(true);
                Object controller=controllerField.get(menusPlugin);java.lang.reflect.Method moveIcon=controller.getClass().getDeclaredMethod("puntos");moveIcon.setAccessible(true);
                Material editorMoveIcon=(Material)moveIcon.invoke(controller);
                require(editorMoveIcon==Material.HOPPER&&editorMoveIcon.isItem(),"editor move button uses a valid item icon");
                YamlConfiguration modes=YamlConfiguration.loadConfiguration(new File(((JavaPlugin)menusPlugin).getDataFolder(),"menus/modos.yml"));
                require(modes.getInt("rows")==6&&modes.getConfigurationSection("items").getKeys(false).size()>=6,"root modes menu uses spacious six-row layout");
                java.util.List<java.util.Map<?,?>> minigamesEntry=modes.getMapList("items.21.actions.left");
                java.util.List<java.util.Map<?,?>> adventureEntry=modes.getMapList("items.23.actions.left");
                require(!minigamesEntry.isEmpty()&&"OPEN_MENU".equals(minigamesEntry.get(0).get("type"))&&"minigames".equals(minigamesEntry.get(0).get("value")),"minigames submenu route configured");
                require(!adventureEntry.isEmpty()&&"aventura".equals(adventureEntry.get(0).get("value")),"adventure submenu route configured");
                YamlConfiguration minigames=YamlConfiguration.loadConfiguration(new File(Bukkit.getPluginManager().getPlugin("CustomMenus").getDataFolder(),"menus/minigames.yml"));
                YamlConfiguration adventure=YamlConfiguration.loadConfiguration(new File(Bukkit.getPluginManager().getPlugin("CustomMenus").getDataFolder(),"menus/aventura.yml"));
                require("modos ir randomkits".equals(minigames.getMapList("items.10.actions.left").get(0).get("value")),"Random Kits points to its Orbit mode");
                require("modos ir survival".equals(adventure.getMapList("items.11.actions.left").get(0).get("value")),"Survival points to its Orbit mode");
                api.registerAction("probe.ping",(player,value)->true);
                api.registerPlaceholder("probe.value",player->"ok");

                require(Bukkit.dispatchCommand(Bukkit.getConsoleSender(),"menus create smoke_menu"),"create command registered");
                File menu=new File(Bukkit.getPluginManager().getPlugin("CustomMenus").getDataFolder(),"menus/smoke_menu.yml");
                require(menu.isFile(),"create writes menu YAML");
                require(api.setMenuAppearance("smoke_menu","CLEAN"),"API enables clean menu appearance");
                require(api.setSlotAppearance("smoke_menu",8,"FRAMED"),"API configures a framed slot override");
                File overlayFont=new File(Bukkit.getPluginManager().getPlugin("CustomMenus").getDataFolder(),"pack-output/assets/orbit/font/custommenus.json");
                File overlayTexture=new File(Bukkit.getPluginManager().getPlugin("CustomMenus").getDataFolder(),"pack-output/assets/orbit/textures/gui/custommenus/smoke_menu.png");
                require(overlayFont.isFile()&&overlayTexture.isFile(),"clean appearance generates scoped bitmap font and overlay texture");
                java.awt.image.BufferedImage overlay=javax.imageio.ImageIO.read(overlayTexture);
                require(overlay.getWidth()==176&&overlay.getHeight()==72,"three-row overlay matches vanilla container grid geometry");
                require((overlay.getRGB(8,18)>>>24)==255&&(overlay.getRGB(152,18)>>>24)==0,"clean mask fills default slots and preserves framed slot override");
                require(api.setItem("smoke_menu",8,"NETHER_STAR",1,"<gradient:#6b00b5:#d580ea><bold>Modos</bold></gradient>",java.util.List.of("<shadow:#000000:0.8>Escolha um modo</shadow>")),"API edits item presentation");
                require(api.setItemHidden("smoke_menu",8,true),"API can hide configured item");
                ItemStack previewSword=new ItemStack(Material.DIAMOND_SWORD);ItemMeta swordMeta=previewSword.getItemMeta();swordMeta.displayName(net.kyori.adventure.text.Component.text("Espada de teste"));previewSword.setItemMeta(swordMeta);
                require(api.setItemStack("smoke_menu",11,previewSword,"<light_purple>Kit de teste",java.util.List.of("Prévia do kit"),true),"API stores a copied held item with native details enabled");
                require(api.setItemShowNativeInfo("smoke_menu",11,false),"API toggles native item details");
                require(Bukkit.dispatchCommand(Bukkit.getConsoleSender(),"menus item smoke_menu 10 material DIAMOND"),"item property command dispatched");
                require(Bukkit.dispatchCommand(Bukkit.getConsoleSender(),"menus item smoke_menu 10 oculto on"),"hide command dispatched");
                String configured=Files.readString(menu.toPath());
                require(configured.contains("gradient")&&configured.contains("shadow")&&configured.contains("DIAMOND"),"MiniMessage formatting and command edit persist");
                YamlConfiguration savedMenu=YamlConfiguration.loadConfiguration(menu);
                require("CLEAN".equals(savedMenu.getString("appearance.style"))&&"FRAMED".equals(savedMenu.getString("appearance.slots.8")),"menu and per-slot appearance persist");
                require(savedMenu.getBoolean("items.8.hidden")&&savedMenu.getBoolean("items.9.hidden"),"hidden state persists for both API and command");
                require(savedMenu.getBoolean("items.11.use-held-item")&&!savedMenu.getBoolean("items.11.show-native-info")&&!savedMenu.getString("items.11.held-item","").isBlank(),"held stack and native-info setting persist");
                require(Bukkit.dispatchCommand(Bukkit.getConsoleSender(),"menus duplicate smoke_menu smoke_copy"),"duplicate command dispatched");
                File copy=new File(Bukkit.getPluginManager().getPlugin("CustomMenus").getDataFolder(),"menus/smoke_copy.yml");
                require(copy.isFile(),"duplicate persists copy");
                require(Bukkit.dispatchCommand(Bukkit.getConsoleSender(),"menus export smoke_menu"),"export command dispatched");
                File exported=new File(Bukkit.getPluginManager().getPlugin("CustomMenus").getDataFolder(),"exports/smoke_menu.yml");
                require(exported.isFile(),"export creates isolated YAML copy");
                File importSource=new File(exported.getParentFile(),"smoke_import.yml");
                Files.copy(exported.toPath(),importSource.toPath());
                require(Bukkit.dispatchCommand(Bukkit.getConsoleSender(),"menus import smoke_import"),"import command dispatched");
                File imported=new File(Bukkit.getPluginManager().getPlugin("CustomMenus").getDataFolder(),"menus/smoke_import.yml");
                require(imported.isFile(),"import writes an independent menu YAML");
                require(Bukkit.dispatchCommand(Bukkit.getConsoleSender(),"menus reload"),"reload command dispatched");
                require(Files.readString(menu.toPath()).contains("id: smoke_menu"),"persisted YAML contains expected ID");
                require(new File(Bukkit.getPluginManager().getPlugin("CustomMenus").getDataFolder(),"menus/smoke_copy.yml").isFile(),"reload preserves duplicate");
                require(imported.isFile(),"reload preserves imported menu");
                getLogger().info("CUSTOMMENUS_PROBE_PASS=API, clean/custom appearance assets, formatted items, Minigames/Aventura menus, Orbit destinations, persistence, import/export/reload");
            } catch (Throwable error) {
                getLogger().severe("CUSTOMMENUS_PROBE_FAIL="+error);
                error.printStackTrace();
            } finally { Bukkit.shutdown(); }
        },20L);
    }
    private static void require(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}
