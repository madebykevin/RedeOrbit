package net.redeorbit.custommenus;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.plugin.RegisteredListener;

import java.io.*;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

final class MenuController implements Listener, CommandExecutor, TabCompleter {
    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final int MAX_HISTORY = 10;
    private final CustomMenusPlugin plugin;
    private final MenuStore store;
    private final NamespacedKey menuItemKey, menuItemIdKey;
    private final Map<UUID, Deque<String>> history = new HashMap<>();
    private final Map<UUID, String> activeMenus = new HashMap<>();
    private final Map<UUID, String> pendingNpcBinding = new HashMap<>();
    private final Map<UUID, Boolean> pendingNpcUnbind = new HashMap<>();
    private final Map<UUID, String> npcBindings = new HashMap<>();
    private final Map<UUID, Prompt> prompts = new ConcurrentHashMap<>();
    private final Map<UUID, MenuDefinition.MenuItem> clipboard = new HashMap<>();
    private final Map<UUID, Transfer> transfers = new HashMap<>();
    private final Map<UUID, String> clickModes = new HashMap<>();
    private final Map<UUID, String> resourcePackLoaded = new HashMap<>();
    private final String activePackRevision;
    private final File npcFile;

    private enum ViewKind { MANAGER, RENDER, EDITOR, SETTINGS, ITEM, ACTIONS, DELETE }
    private enum PromptType { CREATE, IMPORT, MENU_TITLE, MENU_ROWS, MENU_COLUMNS, MENU_PERMISSION, DUPLICATE, MATERIAL, AMOUNT, NAME, LORE, ITEM_PERMISSION, ITEM_WORLD, MODEL, ACTION_VALUE, DUPLICATE_SLOT, EXTERNAL }
    private record Prompt(PromptType type, String menu, int slot, String action) {}
    private record Transfer(String menu, int sourceSlot, boolean copy) {}

    private static final class View implements InventoryHolder {
        Inventory inventory;
        final ViewKind kind;
        final String menu;
        final int slot, page;
        final boolean preview;
        View(ViewKind kind, String menu, int slot, int page, boolean preview) { this.kind=kind;this.menu=menu;this.slot=slot;this.page=page;this.preview=preview; }
        @Override public Inventory getInventory() { return inventory; }
    }

    MenuController(CustomMenusPlugin plugin, MenuStore store) {
        this.plugin=plugin;this.store=store;this.activePackRevision=store.generatedPackRevision();
        menuItemKey=new NamespacedKey(plugin,"menu_item"); menuItemIdKey=new NamespacedKey(plugin,"menu_id");
        npcFile=new File(plugin.getDataFolder(),"npc-bindings.yml"); loadNpcBindings();
    }

    boolean openMenu(Player player, String id, boolean submenu) {
        MenuDefinition menu=store.get(id);
        if(menu==null){tell(player,"Menu nÃ£o encontrado: "+id+".");return false;}
        if(!canOpen(player,menu)){tell(player,"VocÃª nÃ£o tem acesso a este menu.");return false;}
        UUID uuid=player.getUniqueId();
        if(submenu){
            String current=activeMenus.get(uuid);
            if(current!=null){Deque<String> stack=history.computeIfAbsent(uuid,k->new ArrayDeque<>());if(stack.size()>=MAX_HISTORY)stack.removeFirst();stack.addLast(current);}
        } else history.remove(uuid);
        render(player,menu,false);return true;
    }

    private boolean canOpen(Player player,MenuDefinition menu) { return menu.permission.isBlank()||player.hasPermission(menu.permission); }

    private void render(Player player,MenuDefinition menu,boolean preview) {
        View view=new View(ViewKind.RENDER,menu.id,-1,0,preview);
        view.inventory=Bukkit.createInventory(view,menu.rows*9,menuTitle(player,menu));
        for(Map.Entry<Integer,MenuDefinition.MenuItem> entry:menu.items.entrySet())if(visibleColumn(menu,entry.getKey()%9)&&!entry.getValue().hidden
                &&menu.slotAppearances.getOrDefault(entry.getKey(),MenuDefinition.SlotAppearance.DEFAULT)!=MenuDefinition.SlotAppearance.HIDDEN)
            view.inventory.setItem(entry.getKey(),renderItem(player,entry.getValue()));
        activeMenus.put(player.getUniqueId(),menu.id);player.openInventory(view.inventory);
    }

    private Component menuTitle(Player player,MenuDefinition menu){
        Component title=component(player,menu.title);
        if(!activePackRevision.equals(store.generatedPackRevision())||!activePackRevision.equals(store.builtPackRevision())
                ||!activePackRevision.equals(resourcePackLoaded.get(player.getUniqueId())))return title;
        int glyph=MenuOverlayPackGenerator.glyphFor(store.all(),menu.id);
        if(glyph<0)return title;
        net.kyori.adventure.key.Key font=net.kyori.adventure.key.Key.key("orbit","custommenus");
        int leftSpacer=MenuOverlayPackGenerator.leftSpacerFor(store.all(),menu.id);
        int rightSpacer=MenuOverlayPackGenerator.rightSpacerFor(store.all(),menu.id);
        if(leftSpacer<0||rightSpacer<0)return title;
        String overlay=new String(Character.toChars(leftSpacer))+new String(Character.toChars(glyph))+new String(Character.toChars(rightSpacer));
        Component overlayLayer=Component.text(overlay).font(font)
                .color(net.kyori.adventure.text.format.NamedTextColor.WHITE)
                .decoration(TextDecoration.ITALIC,false);
        // Keep title as a sibling; child text would inherit the bitmap font
        // and render unsupported title characters as empty squares.
        return Component.empty().append(overlayLayer).append(title);
    }

    private ItemStack renderItem(Player player,MenuDefinition.MenuItem definition) {
        boolean allowed=(definition.permission.isBlank()||player.hasPermission(definition.permission))
                &&(definition.world.isBlank()||definition.world.equalsIgnoreCase(player.getWorld().getName()));
        Material material=allowed?definition.material:Material.BARRIER;
        ItemStack dynamic=null;
        if(allowed)dynamicSearch:for(List<MenuDefinition.MenuAction> actions:definition.actions.values())for(MenuDefinition.MenuAction action:actions)if(action.type().equalsIgnoreCase("CUSTOM")){
            String[] parts=action.value().split("\\|",2);dynamic=plugin.dynamicItem(parts[0],player,parts.length>1?parts[1]:"");if(dynamic!=null)break dynamicSearch;
        }
        if(allowed&&dynamic!=null&&dynamic.getType().isAir())return new ItemStack(Material.AIR);
        ItemStack stack=allowed&&dynamic!=null?dynamic:allowed&&definition.useHeldItem&&definition.heldItem!=null
                ?definition.heldItem.clone():new ItemStack(material,allowed?definition.amount:1);
        if(!allowed)stack=new ItemStack(Material.BARRIER);
        ItemMeta meta=stack.getItemMeta();
        String name=allowed?definition.name:"<red>IndisponÃ­vel";
        if(!name.isBlank())meta.displayName(component(player,name));
        else if(!allowed)meta.displayName(component(player,name));
        List<Component> lore=new ArrayList<>();
        if(allowed&&definition.showNativeInfo&&definition.useHeldItem&&definition.heldItem!=null
                &&definition.heldItem.hasItemMeta()&&definition.heldItem.getItemMeta().hasLore())
            lore.addAll(definition.heldItem.getItemMeta().lore());
        if(allowed)for(String line:definition.lore)lore.add(component(player,line));
        else lore.add(component(player,"<gray>VocÃª nÃ£o atende Ã s condiÃ§Ãµes deste item."));
        if(!lore.isEmpty())meta.lore(lore);
        if(allowed&&!definition.showNativeInfo){meta.addItemFlags(ItemFlag.values());meta.setHideTooltip(false);}
        if(allowed&&definition.glow)meta.setEnchantmentGlintOverride(true);
        if(allowed&&definition.customModelData!=null)meta.setCustomModelData(definition.customModelData);
        stack.setItemMeta(meta);return stack;
    }

    private String beautify(String material){return Arrays.stream(material.toLowerCase(Locale.ROOT).split("_")).map(s->s.isEmpty()?s:Character.toUpperCase(s.charAt(0))+s.substring(1)).reduce((a,b)->a+" "+b).orElse(material);}
    private Component component(Player player,String raw){return MINI.deserialize(placeholders(player,raw)).decoration(TextDecoration.ITALIC,false);}

    private String placeholders(Player player,String source){
        String result=source.replace("{player_name}",player.getName()).replace("{world}",player.getWorld().getName())
                .replace("{online}",Integer.toString(Bukkit.getOnlinePlayers().size()));
        java.util.regex.Matcher matcher=java.util.regex.Pattern.compile("\\{([A-Za-z0-9_.-]{1,64})}").matcher(result);
        StringBuffer buffer=new StringBuffer();
        while(matcher.find()){
            String value=plugin.customPlaceholder(matcher.group(1),player);
            if(value==null)value=placeholderApi(player,matcher.group(1));
            matcher.appendReplacement(buffer,java.util.regex.Matcher.quoteReplacement(value==null?matcher.group():value));
        }
        matcher.appendTail(buffer);result=buffer.toString();
        if(Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI"))try{
            Class<?> api=Class.forName("me.clip.placeholderapi.PlaceholderAPI");
            Method method=api.getMethod("setPlaceholders",org.bukkit.OfflinePlayer.class,String.class);
            result=String.valueOf(method.invoke(null,player,result));
        }catch(ReflectiveOperationException ignored){}
        return result;
    }
    private String placeholderApi(Player player,String key){
        if(!key.startsWith("papi."))return null;
        return "%"+key.substring(5)+"%";
    }

    void close(Player player){history.remove(player.getUniqueId());activeMenus.remove(player.getUniqueId());player.closeInventory();}
    boolean requestExternalInput(Player player,String message,String actionId){
        if(player==null||!Bukkit.isPrimaryThread()||message==null||actionId==null||!actionId.matches("[A-Za-z0-9_.-]{1,64}"))return false;
        prompts.put(player.getUniqueId(),new Prompt(PromptType.EXTERNAL,"",-1,actionId));player.closeInventory();tell(player,message+" Digite no chat ou escreva cancelar.");return true;
    }
    void closeAll(){prompts.clear();for(Player p:Bukkit.getOnlinePlayers())if(p.getOpenInventory().getTopInventory().getHolder() instanceof View)p.closeInventory();history.clear();activeMenus.clear();}

    private View view(Player player,ViewKind kind,String id,int slot,int page,boolean preview,int size,String title){
        View view=new View(kind,id,slot,page,preview);view.inventory=Bukkit.createInventory(view,size,component(player,title));return view;
    }
    private void button(Inventory inventory,int slot,Material material,String name,String... lore){
        ItemStack item=new ItemStack(material);ItemMeta meta=item.getItemMeta();meta.displayName(MINI.deserialize(name).decoration(TextDecoration.ITALIC,false));
        if(lore.length>0)meta.lore(Arrays.stream(lore).map(s->MINI.deserialize(s).decoration(TextDecoration.ITALIC,false)).toList());item.setItemMeta(meta);inventory.setItem(slot,item);
    }

    void openManager(Player player,int page){
        String scope=playerScope(player);View view=view(player,ViewKind.MANAGER,"",-1,page,false,54,"CustomMenus - "+scope.toUpperCase(Locale.ROOT));
        List<MenuDefinition> menus=visibleMenus(player);int start=Math.max(0,page)*45;
        for(int i=start;i<Math.min(start+45,menus.size());i++){
            MenuDefinition menu=menus.get(i);ItemStack icon=new ItemStack(Material.CHEST);ItemMeta meta=icon.getItemMeta();meta.displayName(component(player,menu.title));
            meta.lore(List.of(MINI.deserialize("<gray>ID: <white>"+menu.id),MINI.deserialize("<yellow>Esquerdo: editar | direito: opÃ§Ãµes")));icon.setItemMeta(meta);view.inventory.setItem(i-start,icon);
        }
        button(view.inventory,45,Material.EMERALD,"<green>Criar menu","<gray>Cria menu visualmente");
        button(view.inventory,46,Material.BARREL,"<aqua>Importar","<gray>Carrega da pasta exports");
        button(view.inventory,47,Material.ARROW,"<yellow>Página anterior");
        button(view.inventory,48,Material.PAPER,"<white>Página "+(page+1)+" / "+Math.max(1,(menus.size()+44)/45));
        button(view.inventory,49,Material.ARROW,"<yellow>Próxima pÃ¡gina");
        button(view.inventory,50,Material.SUNFLOWER,"<light_purple>Recarregar menus");
        button(view.inventory,52,Material.BOOK,"<aqua>Ajuda","<gray>/menus ajuda mostra comandos");
        button(view.inventory,53,Material.BARRIER,"<red>Fechar");player.openInventory(view.inventory);
    }

    private List<MenuDefinition> visibleMenus(Player player){String scope=playerScope(player);return store.all().stream().filter(menu->menu.scope.equals(scope)).toList();}
    private String playerScope(Player player){String world=player.getWorld().getName().toLowerCase(Locale.ROOT);if(world.equals("smp")||world.startsWith("smp_")||world.endsWith("_smp")||world.contains("_smp_"))return "smp";if(world.equals("randomkits")||world.startsWith("randomkits_")||world.startsWith("random_kits"))return "randomkits";if(world.equals("lobby")||world.startsWith("lobby_"))return "lobby";String first=world.split("_",2)[0];return Set.of("world","minecraft","overworld","nether","end","spawn","the_end").contains(first)?"global":MenuStore.normalizeScope(first);}
    private boolean canEditHere(Player player,MenuDefinition menu){return menu.scope.equals(playerScope(player));}
    private void setCreationScope(Player player,MenuDefinition menu){String scope=playerScope(player);if(!scope.equals("global"))menu.scope=scope;store.save(menu);}

    private void openSettings(Player player,String id){
        MenuDefinition menu=store.get(id);if(menu==null)return;
        if(!canEditHere(player,menu)){tell(player,"Este menu pertence ao modo "+menu.scope+". Abra o editor nesse modo.");return;}
        View v=view(player,ViewKind.SETTINGS,id,-1,0,false,27,"Configurar â€¢ "+id);
        button(v.inventory,10,Material.NAME_TAG,"<yellow>TÃ­tulo","<gray>Atual: "+menu.title,"<gray>Clique e digite no chat");
        button(v.inventory,11,Material.CHEST,"<yellow>Linhas: "+menu.rows,"<gray>1 a 6; nÃ£o apaga itens");
        button(v.inventory,12,Material.TRIPWIRE_HOOK,"<yellow>PermissÃ£o","<gray>Atual: "+(menu.permission.isBlank()?"qualquer jogador":menu.permission));
        button(v.inventory,13,Material.WRITABLE_BOOK,"<aqua>Duplicar menu");
        button(v.inventory,14,Material.BOOK,"<aqua>Exportar YAML");
        button(v.inventory,15,Material.TNT,"<red>Excluir menu","<gray>Cria backup e pede confirmaÃ§Ã£o");
        button(v.inventory,16,Material.IRON_BARS,"<yellow>Colunas visÃƒÂ­veis: "+menu.columns,"<gray>1 a 9; itens ocultos continuam salvos");
        button(v.inventory,17,menu.appearance==MenuDefinition.Appearance.VANILLA?Material.CHEST:menu.appearance==MenuDefinition.Appearance.CLEAN?Material.GLASS_PANE:Material.ITEM_FRAME,
                "<light_purple>Aparencia: "+appearanceName(menu.appearance),"<gray>Clique para alternar: Padrao, Limpo, Personalizado.","<yellow>Reconstrua o pacote depois de alterar.");
        button(v.inventory,18,Material.BOOK,"<aqua>Atualizar aparÃªncia","<gray>Regenera os arquivos visuais.","<gray>Depois execute resource-pack/compactar.ps1.");
        button(v.inventory,22,Material.ARROW,"<gray>Voltar");player.openInventory(v.inventory);
    }

    private void openEditor(Player player,String id){
        MenuDefinition menu=store.get(id);if(menu==null){tell(player,"Menu nÃ£o encontrado.");return;}
        if(!canEditHere(player,menu)){tell(player,"Este menu pertence ao modo "+menu.scope+". Abra o editor nesse modo.");return;}
        View v=view(player,ViewKind.EDITOR,id,-1,0,false,menu.rows*9,"Editor â€¢ "+id);
        for(Map.Entry<Integer,MenuDefinition.MenuItem> entry:menu.items.entrySet())if(visibleColumn(menu,entry.getKey()%9))v.inventory.setItem(entry.getKey(),renderEditorItem(player,entry.getValue()));
        for(int slot=0;slot<menu.rows*9;slot++)if(!visibleColumn(menu,slot%9)){ItemStack marker=new ItemStack(Material.GRAY_STAINED_GLASS_PANE);ItemMeta meta=marker.getItemMeta();meta.displayName(component(player,"<dark_gray>Coluna oculta"));meta.lore(List.of(component(player,"<gray>Conteudo deste slot fica preservado."),component(player,"<yellow>Aumente colunas para editar.")));marker.setItemMeta(meta);v.inventory.setItem(slot,marker);}
        player.openInventory(v.inventory);
    }

    private ItemStack renderEditorItem(Player player,MenuDefinition.MenuItem definition){
        if(!definition.hidden)return renderItem(player,definition);
        ItemStack marker=new ItemStack(Material.GRAY_STAINED_GLASS_PANE);ItemMeta meta=marker.getItemMeta();
        meta.displayName(component(player,"<dark_gray><strikethrough>"+definition.material.name()+"</strikethrough> <red>(oculto)</red>"));
        meta.lore(List.of(component(player,"<gray>Este slot fica vazio no menu dos jogadores."),component(player,"<yellow>Edite para reexibir.")));marker.setItemMeta(meta);return marker;
    }

    private void openItemProperties(Player player,String id,int slot){
        MenuDefinition menu=store.get(id);if(menu==null||slot<0||slot>=menu.rows*9)return;
        if(!menu.items.containsKey(slot)){MenuDefinition.MenuItem empty=new MenuDefinition.MenuItem();empty.hidden=true;menu.items.put(slot,empty);store.save(menu);}
        View v=view(player,ViewKind.ITEM,id,slot,0,false,27,"Item â€¢ slot "+(slot+1));
        MenuDefinition.MenuItem item=menu.items.get(slot);String click=clickModes.getOrDefault(player.getUniqueId(),"left");
        button(v.inventory,10,item.material,"<yellow>Material: "+item.material.name(),"<gray>Digite qualquer material vÃ¡lido");
        button(v.inventory,11,Material.CLOCK,"<yellow>Quantidade: "+item.amount);
        button(v.inventory,12,Material.NAME_TAG,"<yellow>Nome","<gray>MiniMessage; use - para nome padrÃ£o");
        button(v.inventory,13,Material.BOOK,"<yellow>DescriÃ§Ã£o","<gray>Linhas separadas com |");
        button(v.inventory,14,Material.COMPARATOR,"<light_purple>Clique: "+clickName(click),"<gray>Clique para alternar tipo");
        button(v.inventory,15,Material.REDSTONE,"<light_purple>AÃ§Ãµes do clique","<gray>Adicione aÃ§Ãµes em sequÃªncia");
        button(v.inventory,16,Material.TRIPWIRE_HOOK,"<yellow>PermissÃ£o","<gray>Atual: "+(item.permission.isBlank()?"nenhuma":item.permission));
        button(v.inventory,17,Material.COMPASS,"<yellow>Mundo","<gray>Atual: "+(item.world.isBlank()?"todos":item.world));
        button(v.inventory,18,item.glow?Material.ENCHANTED_BOOK:Material.BOOK,"<yellow>Brilho: "+(item.glow?"ligado":"desligado"));
        button(v.inventory,19,Material.PAPER,"<yellow>Modelo: "+Objects.toString(item.customModelData,"padrÃ£o"));
        button(v.inventory,20,puntos(),"<aqua>Mover item","<gray>Escolha slot de destino");
        button(v.inventory,21,Material.WRITABLE_BOOK,"<aqua>Copiar item");
        button(v.inventory,22,Material.PAPER,"<aqua>Colar item","<gray>Copiado neste editor");
        button(v.inventory,23,Material.AMETHYST_SHARD,"<aqua>Duplicar para outro slot");
        button(v.inventory,24,Material.BARRIER,"<red>Remover item");
        button(v.inventory,25,item.hidden?Material.GRAY_DYE:Material.LIME_DYE,"<yellow>Visibilidade: "+(item.hidden?"oculto":"visÃ­vel"),"<gray>Ocultar remove Ã­cone e tooltip do menu pÃºblico.");
        button(v.inventory,26,Material.ARROW,"<gray>Voltar ao editor");
        button(v.inventory,8,item.showNativeInfo?Material.ENCHANTED_BOOK:Material.BOOK,"<yellow>InformaÃ§Ãµes nativas: "+(item.showNativeInfo?"visÃ­veis":"ocultas"),"<gray>Alterna atributos, encantamentos e detalhes do item.");
        ItemStack hand=player.getInventory().getItemInMainHand();
        Material handIcon=hand.getType().isAir()?Material.ITEM_FRAME:hand.getType();
        button(v.inventory,9,handIcon,"<aqua>Usar item na mÃ£o: "+(item.useHeldItem?"sim":"nÃ£o"),"<gray>Clique para copiar item, nome e encantamentos da mÃ£o.");
        button(v.inventory,7,Material.IRON_BARS,"<light_purple>AparÃªncia do slot: "+slotAppearanceName(menu,slot),"<gray>Clique para alternar aparÃªncia deste slot.","<yellow>Oculto visualmente tambÃ©m bloqueia cliques.");
        player.openInventory(v.inventory);
    }

    private String appearanceName(MenuDefinition.Appearance appearance){return switch(appearance){case VANILLA->"PadrÃ£o";case CLEAN->"Limpo";case CUSTOM->"Personalizado";};}
    private String slotAppearanceName(MenuDefinition menu,int slot){
        MenuDefinition.SlotAppearance state=menu.slotAppearances.getOrDefault(slot,MenuDefinition.SlotAppearance.DEFAULT);
        if(state==MenuDefinition.SlotAppearance.DEFAULT)return menu.appearance==MenuDefinition.Appearance.CLEAN?"Sem moldura (padrÃ£o)":"Moldura (padrÃ£o)";
        return switch(state){case DEFAULT->"PadrÃ£o";case FRAMELESS->"Sem moldura";case FRAMED->"Moldura visÃ­vel";case HIDDEN->"Oculto visualmente";};
    }

    // Material is supplied through the API to avoid depending on newer item constants.
    private Material puntos(){return Material.HOPPER;}

    private void openActionPicker(Player player,String id,int slot){
        String click=clickModes.getOrDefault(player.getUniqueId(),"left");
        View v=view(player,ViewKind.ACTIONS,id,slot,0,false,27,"AÃ§Ãµes â€¢ "+clickName(click));
        button(v.inventory,10,Material.CHEST,"<green>Abrir submenu","<gray>Pede ID do menu");
        button(v.inventory,11,Material.ARROW,"<yellow>Voltar");button(v.inventory,12,Material.BARRIER,"<red>Fechar menu");
        button(v.inventory,13,Material.COMMAND_BLOCK,"<aqua>Comando do jogador","<gray>Executa com permissÃµes do jogador");
        button(v.inventory,14,Material.PAPER,"<aqua>Mensagem no chat");button(v.inventory,15,Material.WRITABLE_BOOK,"<aqua>Action Bar");
        button(v.inventory,16,Material.TOTEM_OF_UNDYING,"<aqua>Title e Subtitle","<gray>Separe com |");button(v.inventory,17,Material.NOTE_BLOCK,"<aqua>Som","<gray>Chave de som Bukkit/Paper");
        button(v.inventory,18,Material.ENDER_PEARL,"<aqua>Teleportar para mundo","<gray>Usa spawn do mundo");
        button(v.inventory,19,Material.ENDER_EYE,"<aqua>Conectar via proxy","<gray>Velocity/BungeeCord plugin channel");
        button(v.inventory,20,Material.AMETHYST_SHARD,"<light_purple>AÃ§Ã£o registrada por plugin","<gray>ID e argumento");
        button(v.inventory,22,Material.TNT,"<red>Limpar aÃ§Ãµes deste clique");
        button(v.inventory,26,Material.ARROW,"<gray>Voltar");player.openInventory(v.inventory);
    }

    private void openDelete(Player player,String id){
        View v=view(player,ViewKind.DELETE,id,-1,0,false,27,"Confirmar exclusÃ£o â€¢ "+id);
        button(v.inventory,11,Material.RED_CONCRETE,"<red>Excluir com backup","<gray>Arquivo anterior vai para backups");
        button(v.inventory,15,Material.LIME_CONCRETE,"<green>Cancelar");player.openInventory(v.inventory);
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void onInventoryClick(InventoryClickEvent event){
        if(!(event.getView().getTopInventory().getHolder() instanceof View view))return;
        event.setCancelled(true);
        if(!(event.getWhoClicked() instanceof Player player))return;
        if(!allowedGui(player,view)){close(player);tell(player,"Seu acesso administrativo mudou; editor fechado.");return;}
        if(view.kind==ViewKind.RENDER&&event.getRawSlot()>=0&&event.getRawSlot()<event.getView().getTopInventory().getSize()){
            MenuDefinition menu=store.get(view.menu);if(menu!=null){
                int raw=event.getRawSlot();
                if(!visibleColumn(menu,raw%9)||menu.slotAppearances.getOrDefault(raw,MenuDefinition.SlotAppearance.DEFAULT)==MenuDefinition.SlotAppearance.HIDDEN)return;
                MenuDefinition.MenuItem configured=menu.items.get(raw);if(configured!=null&&configured.hidden)return;
            }
        }
        if(view.kind==ViewKind.RENDER&&plugin.runMenuClickHandler(view.menu,player,event))return;
        if(event.getRawSlot()<0||event.getRawSlot()>=event.getView().getTopInventory().getSize())return;
        int slot=event.getRawSlot();
        switch(view.kind){
            case RENDER->clickMenu(player,view,slot,event.getClick());
            case MANAGER->clickManager(player,view,slot,event.getClick());
            case SETTINGS->clickSettings(player,view,slot);
            case EDITOR->clickEditor(player,view,slot);
            case ITEM->clickItem(player,view,slot);
            case ACTIONS->clickActions(player,view,slot);
            case DELETE->clickDelete(player,view,slot);
        }
    }

    private boolean allowedGui(Player player,View view){
        return switch(view.kind){
            case RENDER->true;
            case MANAGER->player.hasPermission("custommenus.admin");
            case DELETE->player.hasPermission("custommenus.delete");
            default->player.hasPermission("custommenus.edit");
        };
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void onInventoryDrag(InventoryDragEvent event){if(event.getView().getTopInventory().getHolder() instanceof View)event.setCancelled(true);}

    @EventHandler public void onInventoryClose(InventoryCloseEvent event){
        if(!(event.getPlayer() instanceof Player player))return;
        UUID uuid=player.getUniqueId();
        Bukkit.getScheduler().runTask(plugin,()->{
            if(!player.isOnline())return;
            if(!(player.getOpenInventory().getTopInventory().getHolder() instanceof View view&&view.kind==ViewKind.RENDER)){
                activeMenus.remove(uuid);history.remove(uuid);
            }
        });
    }

    @EventHandler public void onResourcePackStatus(PlayerResourcePackStatusEvent event){
        if(event.getStatus()==PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED)resourcePackLoaded.put(event.getPlayer().getUniqueId(),activePackRevision);
        else resourcePackLoaded.remove(event.getPlayer().getUniqueId());
    }

    private void clickManager(Player player,View view,int slot,ClickType click){
        List<MenuDefinition> menus=visibleMenus(player);int index=view.page*45+slot;
        if(slot<45&&index<menus.size()){
            String id=menus.get(index).id;
            if(click.isRightClick())openSettings(player,id);else openEditor(player,id);return;
        }
        if(slot==45)prompt(player,new Prompt(PromptType.CREATE,"",-1,""),"Digite ID do menu novo (letras, nÃºmeros, _ ou -).");
        else if(slot==46)prompt(player,new Prompt(PromptType.IMPORT,"",-1,""),"Digite ID do YAML que estÃ¡ em plugins/CustomMenus/exports.");
        else if(slot==47&&view.page>0)openManager(player,view.page-1);
        else if(slot==49&&(view.page+1)*45<menus.size())openManager(player,view.page+1);
        else if(slot==50){store.reload();loadAliases();openManager(player,0);tell(player,"Menus recarregados.");}
        else if(slot==53)player.closeInventory();
    }

    private void clickSettings(Player player,View view,int slot){
        MenuDefinition menu=store.get(view.menu);if(menu==null)return;
        if(slot==10)prompt(player,new Prompt(PromptType.MENU_TITLE,menu.id,-1,""),"Digite tÃ­tulo MiniMessage; use - para restaurar padrÃ£o.");
        else if(slot==11)prompt(player,new Prompt(PromptType.MENU_ROWS,menu.id,-1,""),"Digite nÃºmero de linhas entre 1 e 6. Itens fora da nova Ã¡rea impedem reduÃ§Ã£o.");
        else if(slot==12)prompt(player,new Prompt(PromptType.MENU_PERMISSION,menu.id,-1,""),"Digite permissÃ£o de acesso ou - para liberar.");
        else if(slot==13)prompt(player,new Prompt(PromptType.DUPLICATE,menu.id,-1,""),"Digite ID novo para cÃ³pia.");
        else if(slot==14){if(store.exportMenu(menu.id))tell(player,"Exportado para plugins/CustomMenus/exports/"+menu.id+".yml.");else tell(player,"Falha exportando menu.");}
        else if(slot==15)openDelete(player,menu.id);
        else if(slot==16)prompt(player,new Prompt(PromptType.MENU_COLUMNS,menu.id,-1,""),"Digite colunas visiveis entre 1 e 9. Itens das colunas ocultas ficam salvos.");
        else if(slot==17){menu.appearance=MenuDefinition.Appearance.values()[(menu.appearance.ordinal()+1)%MenuDefinition.Appearance.values().length];store.save(menu);openSettings(player,menu.id);tell(player,"AparÃªncia do menu: "+appearanceName(menu.appearance)+". Reconstrua e recarregue o resource pack para ver a mudanÃ§a.");}
        else if(slot==18){store.reload();openSettings(player,menu.id);tell(player,"Arquivos visuais regenerados. Execute resource-pack/compactar.ps1 e atualize o pacote dos clientes.");}
        else if(slot==22)openManager(player,0);
    }

    private void clickEditor(Player player,View view,int slot){
        MenuDefinition menu=store.get(view.menu);if(menu==null)return;
        Transfer transfer=transfers.remove(player.getUniqueId());
        if(transfer!=null){applyTransfer(player,menu,slot,transfer);openEditor(player,menu.id);return;}
        if(slot<0||slot>=menu.rows*9)return;
        if(!visibleColumn(menu,slot%9)){tell(player,"Esta coluna esta oculta. Aumente a largura do menu nas configuracoes.");return;}
        openItemProperties(player,menu.id,slot);
    }

    private void applyTransfer(Player player,MenuDefinition target,int targetSlot,Transfer transfer){
        if(!target.id.equalsIgnoreCase(transfer.menu)){tell(player,"MovimentaÃ§Ã£o entre menus nÃ£o Ã© permitida nesta tela.");return;}
        MenuDefinition.MenuItem source=target.items.get(transfer.sourceSlot);
        if(transfer.sourceSlot<0){source=clipboard.get(player.getUniqueId());if(source==null){tell(player,"Ãrea de cÃ³pia vazia.");return;}}
        if(source==null||targetSlot<0||targetSlot>=target.rows*9||!visibleColumn(target,targetSlot%9)){tell(player,"Slot invÃ¡lido ou oculto.");return;}
        if(transfer.copy&&transfer.sourceSlot>=0){if(target.items.containsKey(targetSlot)){tell(player,"Slot destino ocupado.");return;}target.items.put(targetSlot,source.copy());}
        else if(transfer.sourceSlot<0){if(target.items.containsKey(targetSlot)){tell(player,"Slot destino ocupado.");return;}target.items.put(targetSlot,source.copy());}
        else if(targetSlot!=transfer.sourceSlot){MenuDefinition.MenuItem atTarget=target.items.get(targetSlot);target.items.put(targetSlot,source);if(atTarget==null)target.items.remove(transfer.sourceSlot);else target.items.put(transfer.sourceSlot,atTarget);}
        store.save(target);tell(player,transfer.copy?"Item copiado.":"Item movido.");
    }

    private void clickItem(Player player,View view,int slot){
        MenuDefinition menu=store.get(view.menu);if(menu==null)return;
        MenuDefinition.MenuItem item=menu.items.get(view.slot);if(item==null)return;
        UUID uuid=player.getUniqueId();String click=clickModes.getOrDefault(uuid,"left");
        switch(slot){
            case 7->{
                if(menu.appearance==MenuDefinition.Appearance.VANILLA)menu.appearance=MenuDefinition.Appearance.CUSTOM;
                MenuDefinition.SlotAppearance current=menu.slotAppearances.getOrDefault(view.slot,MenuDefinition.SlotAppearance.DEFAULT);
                MenuDefinition.SlotAppearance next=switch(current){
                    case DEFAULT->menu.appearance==MenuDefinition.Appearance.CLEAN?MenuDefinition.SlotAppearance.FRAMED:MenuDefinition.SlotAppearance.FRAMELESS;
                    case FRAMED->MenuDefinition.SlotAppearance.HIDDEN;
                    case HIDDEN->MenuDefinition.SlotAppearance.FRAMELESS;
                    case FRAMELESS->MenuDefinition.SlotAppearance.DEFAULT;
                };
                if(next==MenuDefinition.SlotAppearance.DEFAULT)menu.slotAppearances.remove(view.slot);else menu.slotAppearances.put(view.slot,next);
                store.save(menu);openItemProperties(player,menu.id,view.slot);
            }
            case 8->{item.showNativeInfo=!item.showNativeInfo;store.save(menu);openItemProperties(player,menu.id,view.slot);}
            case 9->{ItemStack hand=player.getInventory().getItemInMainHand();if(hand.getType().isAir()){tell(player,"Segure um item na mÃ£o principal primeiro.");return;}item.heldItem=hand.clone();item.useHeldItem=true;item.material=hand.getType();item.amount=hand.getAmount();item.hidden=false;store.save(menu);openItemProperties(player,menu.id,view.slot);tell(player,"Item da mÃ£o copiado, incluindo encantamentos.");}
            case 10->prompt(player,new Prompt(PromptType.MATERIAL,menu.id,view.slot,""),"Digite material Paper (ex.: nether_star, grass_block).");
            case 11->prompt(player,new Prompt(PromptType.AMOUNT,menu.id,view.slot,""),"Digite quantidade visual entre 1 e "+item.material.getMaxStackSize()+".");
            case 12->prompt(player,new Prompt(PromptType.NAME,menu.id,view.slot,""),"Digite nome MiniMessage; use - para nome padrÃ£o.");
            case 13->prompt(player,new Prompt(PromptType.LORE,menu.id,view.slot,""),"Digite lore; use | para separar linhas, - para limpar.");
            case 14->{String next=nextClick(click);clickModes.put(uuid,next);openItemProperties(player,menu.id,view.slot);}
            case 15->openActionPicker(player,menu.id,view.slot);
            case 16->prompt(player,new Prompt(PromptType.ITEM_PERMISSION,menu.id,view.slot,""),"Digite permissÃ£o ou - para remover condiÃ§Ã£o.");
            case 17->prompt(player,new Prompt(PromptType.ITEM_WORLD,menu.id,view.slot,""),"Digite nome do mundo ou - para permitir todos.");
            case 18->{item.glow=!item.glow;store.save(menu);openItemProperties(player,menu.id,view.slot);}
            case 19->prompt(player,new Prompt(PromptType.MODEL,menu.id,view.slot,""),"Digite Custom Model Data inteiro ou - para remover.");
            case 20->{transfers.put(uuid,new Transfer(menu.id,view.slot,false));openEditor(player,menu.id);tell(player,"Clique no slot destino. Se ocupado, itens trocam de lugar.");}
            case 21->{clipboard.put(uuid,item.copy());tell(player,"Item copiado. Use Colar e clique em slot vazio.");openItemProperties(player,menu.id,view.slot);}
            case 22->{if(!clipboard.containsKey(uuid)){tell(player,"Ãrea de cÃ³pia vazia.");return;}transfers.put(uuid,new Transfer(menu.id,-1,true));openEditor(player,menu.id);tell(player,"Clique em um slot vazio para colar.");}
            case 23->prompt(player,new Prompt(PromptType.DUPLICATE_SLOT,menu.id,view.slot,""),"Digite slot destino de 1 a "+(menu.rows*9)+".");
            case 24->{menu.items.remove(view.slot);store.save(menu);openEditor(player,menu.id);tell(player,"Item removido da configuraÃ§Ã£o.");}
            case 25->{item.hidden=!item.hidden;store.save(menu);openItemProperties(player,menu.id,view.slot);}
            case 26->openEditor(player,menu.id);
        }
    }

    private void clickActions(Player player,View view,int slot){
        MenuDefinition menu=store.get(view.menu);if(menu==null)return;MenuDefinition.MenuItem item=menu.items.get(view.slot);
        if(item==null)return;String click=clickModes.getOrDefault(player.getUniqueId(),"left");
        String action=switch(slot){case 10->"OPEN_MENU";case 11->"BACK";case 12->"CLOSE";case 13->"PLAYER_COMMAND";case 14->"MESSAGE";case 15->"ACTIONBAR";case 16->"TITLE";case 17->"PLAY_SOUND";case 18->"TELEPORT_WORLD";case 19->"CONNECT_SERVER";case 20->"CUSTOM";default->null;};
        if(slot==22){item.actions.remove(click);store.save(menu);openActionPicker(player,menu.id,view.slot);tell(player,"AÃ§Ãµes desse clique removidas.");return;}
        if(slot==26){openItemProperties(player,menu.id,view.slot);return;}
        if(action==null)return;
        if(Set.of("BACK","CLOSE").contains(action)){appendAction(item,click,new MenuDefinition.MenuAction(action,""));store.save(menu);openActionPicker(player,menu.id,view.slot);tell(player,"AÃ§Ã£o adicionada ao fim da sequÃªncia.");}
        else prompt(player,new Prompt(PromptType.ACTION_VALUE,menu.id,view.slot,action),actionPrompt(action));
    }

    private String actionPrompt(String action){return switch(action){
        case "OPEN_MENU"->"Digite ID do submenu.";case "PLAYER_COMMAND"->"Digite comando sem /; executa como jogador.";
        case "MESSAGE"->"Digite mensagem MiniMessage.";case "ACTIONBAR"->"Digite texto MiniMessage da Action Bar.";
        case "TITLE"->"Digite Title|Subtitle (MiniMessage).";case "PLAY_SOUND"->"Digite chave do som, ex.: minecraft:ui.button.click.";
        case "TELEPORT_WORLD"->"Digite mundo carregado; teleporte usa spawn desse mundo.";
        case "CONNECT_SERVER"->"Digite ID exato do servidor no proxy.";default->"Digite ID da aÃ§Ã£o registrada e argumento separados por |.";};}

    private void appendAction(MenuDefinition.MenuItem item,String click,MenuDefinition.MenuAction action){item.actions.computeIfAbsent(click,k->new ArrayList<>()).add(action);}

    private void clickDelete(Player player,View view,int slot){
        if(slot==11){if(store.delete(view.menu)){history.values().forEach(stack->stack.removeIf(id->id.equalsIgnoreCase(view.menu)));activeMenus.values().removeIf(id->id.equalsIgnoreCase(view.menu));tell(player,"Menu excluÃ­do; backup guardado em plugins/CustomMenus/backups.");openManager(player,0);}else tell(player,"Falha ao excluir menu.");}
        else if(slot==15)openSettings(player,view.menu);
    }

    private void clickMenu(Player player,View view,int slot,ClickType click){
        MenuDefinition menu=store.get(view.menu);if(menu==null||!canOpen(player,menu)){close(player);tell(player,"Acesso ao menu foi removido.");return;}
        if(view.preview){tell(player,"PrÃ©via visual: aÃ§Ãµes estÃ£o desativadas.");return;}
        MenuDefinition.MenuItem item=menu.items.get(slot);if(item==null||item.hidden
                ||menu.slotAppearances.getOrDefault(slot,MenuDefinition.SlotAppearance.DEFAULT)==MenuDefinition.SlotAppearance.HIDDEN)return;
        boolean allowed=(item.permission.isBlank()||player.hasPermission(item.permission))&&(item.world.isBlank()||item.world.equalsIgnoreCase(player.getWorld().getName()));
        if(!allowed){tell(player,"VocÃª nÃ£o atende Ã s condiÃ§Ãµes deste item.");return;}
        String exact=clickKey(click);if(exact==null)return;List<MenuDefinition.MenuAction> actions=item.actions.get(exact);
        if(actions==null||actions.isEmpty())actions=item.actions.get("default");
        if(actions==null||actions.isEmpty())return;
        for(MenuDefinition.MenuAction action:actions)if(!execute(player,menu,action))break;
    }

    private String clickKey(ClickType click){
        if(click==ClickType.MIDDLE)return "middle";
        if(click==ClickType.SHIFT_LEFT)return "shift_left";
        if(click==ClickType.SHIFT_RIGHT)return "shift_right";
        if(click==ClickType.LEFT)return "left";
        if(click==ClickType.RIGHT)return "right";
        return null;
    }

    private boolean execute(Player player,MenuDefinition menu,MenuDefinition.MenuAction action){
        String value=action.value();
        try{return switch(action.type().toUpperCase(Locale.ROOT)){
            case "OPEN_MENU"->openMenu(player,value,true);
            case "BACK"->back(player);
            case "CLOSE"->{close(player);yield true;}
            case "REFRESH"->{MenuDefinition current=store.get(activeMenus.getOrDefault(player.getUniqueId(),menu.id));if(current==null)yield false;render(player,current,false);yield true;}
            case "PLAYER_COMMAND"->{String command=value.replace("%player%",player.getName()).replace("{player_name}",player.getName()).replaceFirst("^/","");if(command.isBlank()||command.contains("\n")||command.contains("\r")){tell(player,"Comando configurado invÃ¡lido.");yield false;}yield player.performCommand(command);}
            case "MESSAGE"->{player.sendMessage(component(player,value));yield true;}
            case "ACTIONBAR"->{player.sendActionBar(component(player,value));yield true;}
            case "TITLE"->{String[] parts=value.split("\\|",2);player.showTitle(net.kyori.adventure.title.Title.title(component(player,parts[0]),component(player,parts.length>1?parts[1]:"")));yield true;}
            case "PLAY_SOUND"->{player.playSound(player.getLocation(),value,1.0f,1.0f);yield true;}
            case "TELEPORT_WORLD"->{World world=Bukkit.getWorld(value);if(world==null){tell(player,"Mundo nÃ£o carregado: "+value+".");yield false;}yield player.teleport(world.getSpawnLocation());}
            case "CONNECT_SERVER"->connect(player,value);
            case "CUSTOM"->{String[] args=value.split("\\|",2);yield plugin.runCustomAction(args[0],player,args.length>1?args[1]:"");}
            default->{tell(player,"AÃ§Ã£o nÃ£o reconhecida: "+action.type()+".");yield false;}
        };}catch(RuntimeException ex){plugin.getLogger().warning("Falha em aÃ§Ã£o "+action.type()+" do menu "+menu.id+": "+ex.getMessage());tell(player,"NÃ£o foi possÃ­vel concluir esta aÃ§Ã£o.");return false;}
    }

    private boolean connect(Player player,String server){
        if(!server.matches("[A-Za-z0-9_-]{1,64}")){tell(player,"ID de servidor invÃ¡lido.");return false;}
        try{ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(bytes);out.writeUTF("Connect");out.writeUTF(server);player.sendPluginMessage(plugin,"BungeeCord",bytes.toByteArray());tell(player,"Pedido de conexÃ£o enviado para "+server+".");return true;}
        catch(IOException ex){tell(player,"NÃ£o foi possÃ­vel enviar pedido ao proxy.");return false;}
    }

    private boolean back(Player player){
        Deque<String> stack=history.get(player.getUniqueId());if(stack==null||stack.isEmpty()){tell(player,"NÃ£o hÃ¡ menu anterior.");return false;}
        String target=stack.removeLast();MenuDefinition menu=store.get(target);if(menu==null){tell(player,"Menu anterior nÃ£o existe mais.");return false;}
        if(!canOpen(player,menu)){tell(player,"VocÃª nÃ£o tem acesso ao menu anterior.");return false;}render(player,menu,false);return true;
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void onSpecialItem(PlayerInteractEvent event){
        if(event.getItem()==null||!event.getAction().isRightClick()||!event.getItem().hasItemMeta())return;
        String id=event.getItem().getItemMeta().getPersistentDataContainer().get(menuItemIdKey,PersistentDataType.STRING);
        if(!Boolean.TRUE.equals(event.getItem().getItemMeta().getPersistentDataContainer().get(menuItemKey,PersistentDataType.BOOLEAN))||id==null)return;
        event.setCancelled(true);openMenu(event.getPlayer(),id,false);
    }

    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
    public void onEntityClick(PlayerInteractAtEntityEvent event){
        UUID playerId=event.getPlayer().getUniqueId();Entity entity=event.getRightClicked();
        if(pendingNpcUnbind.remove(playerId)!=null){event.setCancelled(true);String removed=npcBindings.remove(entity.getUniqueId());saveNpcBindings();tell(event.getPlayer(),removed==null?"NPC nÃ£o estava vinculado.":"VÃ­nculo removido do NPC.");return;}
        String pending=pendingNpcBinding.remove(playerId);
        if(pending!=null){
            if(!store.contains(pending)){tell(event.getPlayer(),"Menu nÃ£o existe mais.");return;}
            npcBindings.put(entity.getUniqueId(),pending);saveNpcBindings();event.setCancelled(true);tell(event.getPlayer(),"NPC vinculado ao menu "+pending+".");return;
        }
        String menu=npcBindings.get(entity.getUniqueId());if(menu!=null){event.setCancelled(true);openMenu(event.getPlayer(),menu,false);}
    }

    @EventHandler public void onQuit(PlayerQuitEvent event){
        UUID id=event.getPlayer().getUniqueId();history.remove(id);activeMenus.remove(id);prompts.remove(id);clipboard.remove(id);transfers.remove(id);clickModes.remove(id);pendingNpcBinding.remove(id);pendingNpcUnbind.remove(id);
    }

    @EventHandler public void onChat(AsyncChatEvent event){
        Prompt prompt=prompts.remove(event.getPlayer().getUniqueId());if(prompt==null)return;
        event.setCancelled(true);String input=PLAIN.serialize(event.message()).trim();
        Bukkit.getScheduler().runTask(plugin,()->handlePrompt(event.getPlayer(),prompt,input));
    }

    private void prompt(Player player,Prompt prompt,String message){prompts.put(player.getUniqueId(),prompt);player.closeInventory();tell(player,message+" Digite no chat ou escreva cancelar.");}

    private void handlePrompt(Player player,Prompt prompt,String input){
        if(input.equalsIgnoreCase("cancelar")){tell(player,"EdiÃ§Ã£o cancelada.");return;}
        MenuDefinition menu=prompt.menu.isBlank()?null:store.get(prompt.menu);
        if(prompt.type!=PromptType.CREATE&&prompt.type!=PromptType.IMPORT&&prompt.type!=PromptType.EXTERNAL&&menu==null){tell(player,"Menu deixou de existir.");return;}
        try{
            switch(prompt.type){
                case CREATE->{if(!MenuStore.validId(input)){tell(player,"ID invÃ¡lido. Use letras minÃºsculas, nÃºmeros, _ ou -.");break;}MenuDefinition created=store.create(input);if(created==null){tell(player,"ID jÃ¡ existe ou arquivo nÃ£o pÃ´de ser salvo.");break;}setCreationScope(player,created);tell(player,"Menu criado no contexto <white>"+created.scope+"<reset>. Editor aberto.");openEditor(player,created.id);}
                case IMPORT->{MenuDefinition imported=store.importMenu(input);if(imported==null)tell(player,"ImportaÃ§Ã£o falhou. Verifique ID, arquivo exportado e conflito.");else{tell(player,"Menu importado.");openEditor(player,imported.id);}}
                case MENU_TITLE->{menu.title=input.equals("-")?"<dark_purple>Menu Orbit":input;if(save(menu))openSettings(player,menu.id);}
                case MENU_ROWS->{int rows=Integer.parseInt(input);if(rows<1||rows>6){tell(player,"Use entre 1 e 6 linhas.");break;}if(menu.items.keySet().stream().anyMatch(slot->slot>=rows*9)){tell(player,"HÃ¡ itens fora do novo tamanho; mova ou remova esses itens primeiro.");break;}menu.rows=rows;save(menu);openSettings(player,menu.id);}
                case MENU_COLUMNS->{int columns=Integer.parseInt(input);if(columns<1||columns>9){tell(player,"Use entre 1 e 9 colunas.");break;}menu.columns=columns;save(menu);openSettings(player,menu.id);}
                case MENU_PERMISSION->{menu.permission=input.equals("-")?"":input;save(menu);openSettings(player,menu.id);}
                case DUPLICATE->{MenuDefinition copy=store.duplicate(menu.id,input.toLowerCase(Locale.ROOT));if(copy==null){tell(player,"CÃ³pia falhou. Confira ID e se jÃ¡ existe.");break;}tell(player,"Menu duplicado: "+copy.id+".");openEditor(player,copy.id);}
                case MATERIAL->{Material material=Material.matchMaterial(input);if(material==null||!material.isItem()||material.isAir()){tell(player,"Material invÃ¡lido para esta versÃ£o do Paper.");openItemProperties(player,menu.id,prompt.slot);break;}MenuDefinition.MenuItem item=menu.items.get(prompt.slot);item.material=material;item.amount=Math.min(item.amount,material.getMaxStackSize());item.heldItem=null;item.useHeldItem=false;item.hidden=false;save(menu);openItemProperties(player,menu.id,prompt.slot);}
                case AMOUNT->{int amount=Integer.parseInt(input);MenuDefinition.MenuItem item=menu.items.get(prompt.slot);if(amount<1||amount>item.material.getMaxStackSize()){tell(player,"Quantidade fora do limite do material.");break;}item.amount=amount;item.hidden=false;save(menu);openItemProperties(player,menu.id,prompt.slot);}
                case NAME->{MenuDefinition.MenuItem item=menu.items.get(prompt.slot);item.name=input.equals("-")?"":input;item.hidden=false;save(menu);openItemProperties(player,menu.id,prompt.slot);}
                case LORE->{MenuDefinition.MenuItem item=menu.items.get(prompt.slot);item.lore=input.equals("-")?new ArrayList<>():new ArrayList<>(Arrays.asList(input.split("\\|",-1)));item.hidden=false;save(menu);openItemProperties(player,menu.id,prompt.slot);}
                case ITEM_PERMISSION->{menu.items.get(prompt.slot).permission=input.equals("-")?"":input;save(menu);openItemProperties(player,menu.id,prompt.slot);}
                case ITEM_WORLD->{menu.items.get(prompt.slot).world=input.equals("-")?"":input;save(menu);openItemProperties(player,menu.id,prompt.slot);}
                case MODEL->{if(input.equals("-"))menu.items.get(prompt.slot).customModelData=null;else{int data=Integer.parseInt(input);if(data<0)throw new IllegalArgumentException();menu.items.get(prompt.slot).customModelData=data;}save(menu);openItemProperties(player,menu.id,prompt.slot);}
                case ACTION_VALUE->{String value=input;String type=prompt.action;
                    if(type.equals("CUSTOM")){String[] parts=input.split("\\|",2);if(parts.length<1||!parts[0].matches("[A-Za-z0-9_.-]{1,64}")){tell(player,"ID de aÃ§Ã£o invÃ¡lido.");break;}value=parts[0]+"|"+(parts.length>1?parts[1]:"");}
                    if(type.equals("PLAYER_COMMAND")){value=value.replaceFirst("^/","");if(value.isBlank()||value.contains("\n")||value.contains("\r")){tell(player,"Comando invÃ¡lido.");break;}}
                    appendAction(menu.items.get(prompt.slot),clickModes.getOrDefault(player.getUniqueId(),"left"),new MenuDefinition.MenuAction(type,value));save(menu);openActionPicker(player,menu.id,prompt.slot);tell(player,"AÃ§Ã£o adicionada ao fim da sequÃªncia.");}
                case DUPLICATE_SLOT->{int target=Integer.parseInt(input)-1;if(target<0||target>=menu.rows*9||menu.items.containsKey(target)){tell(player,"Slot invÃ¡lido ou jÃ¡ ocupado.");break;}menu.items.put(target,menu.items.get(prompt.slot).copy());save(menu);openItemProperties(player,menu.id,target);}
                case EXTERNAL->{if(!plugin.runCustomAction(prompt.action,player,input))tell(player,"NÃ£o foi possÃ­vel processar sua resposta.");}
            }
        }catch(NumberFormatException ex){tell(player,"Valor numÃ©rico invÃ¡lido.");}
        catch(RuntimeException ex){plugin.getLogger().warning("Falha salvando ediÃ§Ã£o do menu "+prompt.menu+": "+ex.getMessage());tell(player,"NÃ£o foi possÃ­vel salvar esta alteraÃ§Ã£o.");}
    }

    private boolean save(MenuDefinition menu){if(!store.save(menu)){tell(Bukkit.getConsoleSender(),"Falha salvando menu "+menu.id+".");return false;}return true;}
    private boolean visibleColumn(MenuDefinition menu,int column){int first=(9-menu.columns)/2;return column>=first&&column<first+menu.columns;}
    private String clickName(String key){return switch(key){case "left"->"esquerdo";case "right"->"direito";case "shift_left"->"Shift + esquerdo";case "shift_right"->"Shift + direito";case "middle"->"meio";default->"padrÃ£o";};}
    private String nextClick(String key){return switch(key){case "left"->"right";case "right"->"shift_left";case "shift_left"->"shift_right";case "shift_right"->"middle";case "middle"->"default";default->"left";};}

    private void loadNpcBindings(){
        if(!npcFile.exists())return;YamlConfiguration yaml=YamlConfiguration.loadConfiguration(npcFile);ConfigurationSection section=yaml.getConfigurationSection("bindings");if(section==null)return;
        for(String uuid:section.getKeys(false))try{npcBindings.put(UUID.fromString(uuid),section.getString(uuid,""));}catch(IllegalArgumentException ignored){}
    }
    private void saveNpcBindings(){YamlConfiguration yaml=new YamlConfiguration();npcBindings.forEach((uuid,id)->yaml.set("bindings."+uuid,id));java.nio.file.Path temp=null;try{temp=Files.createTempFile(plugin.getDataFolder().toPath(),"npc-bindings",".tmp");yaml.save(temp.toFile());try{Files.move(temp,npcFile.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING,java.nio.file.StandardCopyOption.ATOMIC_MOVE);}catch(java.nio.file.AtomicMoveNotSupportedException ignored){Files.move(temp,npcFile.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);}}catch(IOException ex){plugin.getLogger().warning("Falha salvando vÃ­nculos de NPC: "+ex.getMessage());}finally{if(temp!=null)try{Files.deleteIfExists(temp);}catch(IOException ignored){}}}
    private void loadAliases(){AliasListener listener=null;for(RegisteredListener entry:HandlerList.getRegisteredListeners(plugin))if(entry.getListener() instanceof AliasListener alias){listener=alias;break;}if(listener!=null)listener.reload();}

    private boolean admin(CommandSender sender,String permission){if(sender.hasPermission(permission))return true;tell(sender,"Sem permissÃ£o: "+permission+".");return false;}
    private void tell(CommandSender sender,String message){sender.sendMessage(MINI.deserialize("<light_purple>Orbit <dark_gray>Â» <white>"+message));}

    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        if(args.length==0){if(sender instanceof Player player&&player.hasPermission("custommenus.admin")){openManager(player,0);return true;}help(sender);return true;}
        String sub=args[0].toLowerCase(Locale.ROOT);
        if(sub.equals("ajuda")||sub.equals("help")){help(sender);return true;}
        if(sub.equals("editor")){if(sender instanceof Player p&&admin(p,"custommenus.admin"))openManager(p,0);else if(!(sender instanceof Player))tell(sender,"Use /menus pelo jogo.");return true;}
        if(sub.equals("create")||sub.equals("criar")){
            if(!admin(sender,"custommenus.create"))return true;
            if(args.length!=2){tell(sender,"Uso: /menus create <id>.");return true;}
            MenuDefinition menu=store.create(args[1]);if(menu==null){tell(sender,"ID invÃ¡lido, jÃ¡ usado ou erro salvando.");return true;}if(sender instanceof Player p)setCreationScope(p,menu);tell(sender,"Menu criado: "+menu.id+" (escopo: "+menu.scope+").");if(sender instanceof Player p)openEditor(p,menu.id);return true;
        }
        if(sub.equals("scope")||sub.equals("escopo")){
            if(!admin(sender,"custommenus.edit"))return true;if(args.length!=3){tell(sender,"Uso: /menus escopo <id> <global|modo>. Ex.: /menus escopo skywars skywars");return true;}
            MenuDefinition menu=store.get(args[1]);if(menu==null){tell(sender,"Menu nÃ£o encontrado.");return true;}if(!args[2].matches("(?i)[a-z0-9_-]{1,32}")){tell(sender,"Escopo invÃ¡lido. Use global ou o nome do modo.");return true;}String scope=MenuStore.normalizeScope(args[2]);menu.scope=scope;if(save(menu))tell(sender,"Menu <white>"+menu.id+"<reset> agora pertence ao escopo <light_purple>"+scope+"<reset>.");return true;
        }
        if((sub.equals("edit")||sub.equals("editar"))&&args.length==4){
            if(!admin(sender,"custommenus.edit"))return true;
            MenuDefinition menu=store.get(args[1]);if(menu==null){tell(sender,"Menu nao encontrado.");return true;}
            if(sender instanceof Player p&&!canEditHere(p,menu)){tell(sender,"Este menu pertence ao modo "+menu.scope+". Abra o editor nesse modo.");return true;}
            String dimension=args[2].toLowerCase(Locale.ROOT);
            if(Set.of("linha","linhas","line","lines","row","rows").contains(dimension)){
                int rows;try{rows=Integer.parseInt(args[3]);}catch(NumberFormatException ex){tell(sender,"Use /menus edit <id> linhas <1-6>.");return true;}
                if(rows<1||rows>6){tell(sender,"Linhas devem estar entre 1 e 6.");return true;}
                if(menu.items.keySet().stream().anyMatch(slot->slot>=rows*9)){tell(sender,"Reducao bloqueada: ha itens fora da nova area. Mova ou remova esses itens primeiro.");return true;}
                menu.rows=rows;if(save(menu))tell(sender,"Menu <white>"+menu.id+"<reset> agora tem <light_purple>"+rows+" linhas<reset> (<white>"+(rows*9)+" espacos<reset>).");return true;
            }
            if(Set.of("coluna","colunas","column","columns").contains(dimension)){
                int columns;try{columns=Integer.parseInt(args[3]);}catch(NumberFormatException ex){tell(sender,"Use /menus edit <id> colunas <1-9>.");return true;}
                if(columns<1||columns>9){tell(sender,"Colunas visiveis devem ficar entre 1 e 9.");return true;}
                menu.columns=columns;if(save(menu))tell(sender,"Menu <white>"+menu.id+"<reset> agora mostra <light_purple>"+columns+" colunas<reset>. Conteudo oculto continua salvo.");return true;
            }
        }
        if(sub.equals("list")||sub.equals("listar")){List<MenuDefinition> menus=sender instanceof Player player?visibleMenus(player):new ArrayList<>(store.all());tell(sender,"Menus: "+(menus.isEmpty()?"nenhum neste modo":String.join(", ",menus.stream().map(m->m.id).toList())));return true;}
        if(sub.equals("edit")||sub.equals("editar")||sub.equals("settings")){
            if(!admin(sender,"custommenus.edit"))return true;if(args.length!=2||!(sender instanceof Player p)){tell(sender,"Uso dentro do jogo: /menus edit <id>.");return true;}if(!store.contains(args[1])){tell(sender,"Menu nÃ£o encontrado.");return true;}if(sub.equals("settings"))openSettings(p,args[1]);else openEditor(p,args[1]);return true;
        }
        if(sub.equals("preview")){if(!admin(sender,"custommenus.edit"))return true;if(args.length!=2||!(sender instanceof Player p)){tell(sender,"Uso dentro do jogo: /menus preview <id>.");return true;}MenuDefinition m=store.get(args[1]);if(m==null)tell(sender,"Menu nÃ£o encontrado.");else if(!canEditHere(p,m))tell(sender,"Este menu pertence ao modo "+m.scope+". Abra o editor nesse modo.");else render(p,m,true);return true;}
        if(sub.equals("delete")||sub.equals("deletar")){if(!admin(sender,"custommenus.delete"))return true;if(args.length!=2||!(sender instanceof Player p)){tell(sender,"Uso dentro do jogo: /menus delete <id>.");return true;}MenuDefinition m=store.get(args[1]);if(m==null)tell(sender,"Menu nÃ£o encontrado.");else if(!canEditHere(p,m))tell(sender,"Este menu pertence ao modo "+m.scope+". Abra o editor nesse modo.");else openDelete(p,args[1]);return true;}
        if(sub.equals("duplicate")||sub.equals("duplicar")){if(!admin(sender,"custommenus.create"))return true;if(args.length!=3){tell(sender,"Uso: /menus duplicate <id> <novo_id>.");return true;}MenuDefinition d=store.duplicate(args[1],args[2]);tell(sender,d==null?"NÃ£o foi possÃ­vel duplicar.":"Menu duplicado: "+d.id+".");return true;}
        if(sub.equals("open")||sub.equals("abrir")){
            if(args.length<2||args.length>3){tell(sender,"Uso: /menus open <id> [jogador].");return true;}
            Player target=args.length==3?Bukkit.getPlayerExact(args[2]):sender instanceof Player p?p:null;
            if(target==null){tell(sender,"Jogador nÃ£o encontrado ou comando usado pelo console sem alvo.");return true;}
            if(args.length==3&&!admin(sender,"custommenus.open.other"))return true;
            if(openMenu(target,args[1],false)&&args.length==3)tell(sender,"Menu aberto para "+target.getName()+".");return true;
        }
        if(sub.equals("reload")){if(!admin(sender,"custommenus.reload"))return true;try{store.reload();loadAliases();tell(sender,"Menus recarregados: "+store.all().size()+".");}catch(RuntimeException ex){tell(sender,"Falha no recarregamento: "+ex.getMessage());}return true;}
        if(sub.equals("export")){if(!admin(sender,"custommenus.edit"))return true;if(args.length!=2){tell(sender,"Uso: /menus export <id>.");return true;}tell(sender,store.exportMenu(args[1])?"Menu exportado.":"ExportaÃ§Ã£o falhou.");return true;}
        if(sub.equals("import")){if(!admin(sender,"custommenus.create"))return true;if(args.length!=2){tell(sender,"Uso: /menus import <id>.");return true;}MenuDefinition m=store.importMenu(args[1]);tell(sender,m==null?"ImportaÃ§Ã£o falhou.":"Menu importado: "+m.id+".");return true;}
        if(sub.equals("give")){if(!admin(sender,"custommenus.admin"))return true;if(args.length<3||args.length>4){tell(sender,"Uso: /menus give <id> <jogador> [item].");return true;}MenuDefinition m=store.get(args[1]);Player target=Bukkit.getPlayerExact(args[2]);if(m==null||target==null){tell(sender,"Menu ou jogador nÃ£o encontrado.");return true;}Material material=args.length==4?Material.matchMaterial(args[3]):Material.COMPASS;if(material==null||!material.isItem()||material.isAir()){tell(sender,"Material invÃ¡lido.");return true;}ItemStack item=new ItemStack(material);ItemMeta meta=item.getItemMeta();meta.displayName(MINI.deserialize("<light_purple>Menu: "+m.id));meta.getPersistentDataContainer().set(menuItemKey,PersistentDataType.BOOLEAN,true);meta.getPersistentDataContainer().set(menuItemIdKey,PersistentDataType.STRING,m.id);item.setItemMeta(meta);target.getInventory().addItem(item);tell(sender,"Item de abertura entregue para "+target.getName()+".");return true;}
        if(sub.equals("item")){if(args.length==4&&args[3].equalsIgnoreCase("mao"))return itemHandCommand(sender,args);if(args.length==5&&args[3].equalsIgnoreCase("info-nativa"))return itemNativeInfoCommand(sender,args);return itemCommand(sender,args);}
        if(sub.equals("npc"))return npcCommand(sender,args);
        tell(sender,"Comando desconhecido. Use /menus ajuda.");return true;
    }

    private boolean itemCommand(CommandSender sender,String[] args){
        if(!admin(sender,"custommenus.edit"))return true;
        if(args.length<5){tell(sender,"Uso: /menus item <menu> <slot> <material|nome|lore|quantidade|brilho|permissao|mundo|modelo|aÃ§Ã£o|remover> <valor>.");return true;}
        MenuDefinition menu=store.get(args[1]);if(menu==null){tell(sender,"Menu nÃ£o encontrado.");return true;}
        int slot;try{slot=Integer.parseInt(args[2])-1;}catch(NumberFormatException ex){tell(sender,"Slot deve ser numÃ©rico.");return true;}
        if(slot<0||slot>=menu.rows*9){tell(sender,"Slot fora do tamanho do menu.");return true;}
        String field=args[3].toLowerCase(Locale.ROOT);String value=String.join(" ",Arrays.copyOfRange(args,4,args.length));
        MenuDefinition.MenuItem item=menu.items.computeIfAbsent(slot,k->new MenuDefinition.MenuItem());
        if(field.equals("aÃ§Ã£o")||field.equals("acao")||field.equals("action")){
            if(args.length<7){tell(sender,"Uso: /menus item <id> <slot> aÃ§Ã£o <clique> <tipo> <valor>.");return true;}
            String click=args[4].toLowerCase(Locale.ROOT),type=args[5].toUpperCase(Locale.ROOT),actionValue=String.join(" ",Arrays.copyOfRange(args,6,args.length));
            if(!Set.of("default","left","right","shift_left","shift_right","middle").contains(click)){tell(sender,"Clique deve ser default, left, right, shift_left, shift_right ou middle.");return true;}
            item.actions.computeIfAbsent(click,k->new ArrayList<>()).add(new MenuDefinition.MenuAction(type,actionValue));
            if(save(menu))tell(sender,"AÃ§Ã£o adicionada ao slot "+(slot+1)+".");return true;
        }
        try{switch(field){
            case "material"->{Material material=Material.matchMaterial(value);if(material==null||!material.isItem()||material.isAir())throw new IllegalArgumentException();item.material=material;item.amount=Math.min(item.amount,material.getMaxStackSize());}
            case "nome","name"->item.name=value.equals("-")?"":value;
            case "lore"->item.lore=value.equals("-")?new ArrayList<>():new ArrayList<>(Arrays.asList(value.split("\\|",-1)));
            case "quantidade","amount"->{int amount=Integer.parseInt(value);if(amount<1||amount>item.material.getMaxStackSize())throw new IllegalArgumentException();item.amount=amount;}
            case "brilho","glow"->{if(!value.equalsIgnoreCase("on")&&!value.equalsIgnoreCase("off")&&!value.equalsIgnoreCase("true")&&!value.equalsIgnoreCase("false"))throw new IllegalArgumentException();item.glow=value.equalsIgnoreCase("on")||value.equalsIgnoreCase("true");}
            case "oculto","hidden"->{if(!value.equalsIgnoreCase("on")&&!value.equalsIgnoreCase("off")&&!value.equalsIgnoreCase("true")&&!value.equalsIgnoreCase("false"))throw new IllegalArgumentException();item.hidden=value.equalsIgnoreCase("on")||value.equalsIgnoreCase("true");}
            case "permissao","permission"->item.permission=value.equals("-")?"":value;
            case "mundo","world"->item.world=value.equals("-")?"":value;
            case "modelo","model"->{if(value.equals("-"))item.customModelData=null;else{int model=Integer.parseInt(value);if(model<0)throw new IllegalArgumentException();item.customModelData=model;}}
            case "remover","remove"->{menu.items.remove(slot);if(save(menu))tell(sender,"Item removido do menu.");return true;}
            default->{tell(sender,"Campo invÃ¡lido. Use material, nome, lore, quantidade, brilho, permissao, mundo, modelo, aÃ§Ã£o ou remover.");return true;}
        }}catch(IllegalArgumentException ex){tell(sender,"Valor invÃ¡lido para esse campo.");return true;}
        if(save(menu))tell(sender,"Slot "+(slot+1)+" atualizado.");return true;
    }

    private boolean itemHandCommand(CommandSender sender,String[] args){
        if(!admin(sender,"custommenus.edit"))return true;
        MenuDefinition menu=store.get(args[1]);if(menu==null){tell(sender,"Menu nÃ£o encontrado.");return true;}
        int slot;try{slot=Integer.parseInt(args[2])-1;}catch(NumberFormatException ex){tell(sender,"Slot deve ser numÃ©rico.");return true;}
        if(slot<0||slot>=menu.rows*9){tell(sender,"Slot fora do tamanho do menu.");return true;}
        if(!(sender instanceof Player player)){tell(sender,"Use esse comando dentro do jogo.");return true;}
        ItemStack hand=player.getInventory().getItemInMainHand();if(hand.getType().isAir()){tell(sender,"Segure um item na mÃ£o principal primeiro.");return true;}
        MenuDefinition.MenuItem item=menu.items.computeIfAbsent(slot,k->new MenuDefinition.MenuItem());item.heldItem=hand.clone();item.useHeldItem=true;item.material=hand.getType();item.amount=hand.getAmount();item.hidden=false;
        tell(sender,save(menu)?"Item copiado da mÃ£o, incluindo encantamentos.":"NÃ£o foi possÃ­vel salvar o item.");return true;
    }

    private boolean itemNativeInfoCommand(CommandSender sender,String[] args){
        if(!admin(sender,"custommenus.edit"))return true;
        MenuDefinition menu=store.get(args[1]);if(menu==null){tell(sender,"Menu nÃ£o encontrado.");return true;}
        int slot;try{slot=Integer.parseInt(args[2])-1;}catch(NumberFormatException ex){tell(sender,"Slot deve ser numÃ©rico.");return true;}
        if(slot<0||slot>=menu.rows*9){tell(sender,"Slot fora do tamanho do menu.");return true;}
        String toggle=args[4];if(!Set.of("on","off","true","false").contains(toggle.toLowerCase(Locale.ROOT))){tell(sender,"Use on ou off.");return true;}
        MenuDefinition.MenuItem item=menu.items.computeIfAbsent(slot,k->new MenuDefinition.MenuItem());item.showNativeInfo=toggle.equalsIgnoreCase("on")||toggle.equalsIgnoreCase("true");
        tell(sender,save(menu)?"InformaÃ§Ãµes nativas atualizadas.":"NÃ£o foi possÃ­vel salvar o item.");return true;
    }

    private boolean npcCommand(CommandSender sender,String[] args){
        if(args.length==2&&args[1].equalsIgnoreCase("list")){if(!admin(sender,"custommenus.npc"))return true;if(npcBindings.isEmpty())tell(sender,"Nenhum NPC vinculado.");else npcBindings.forEach((uuid,id)->tell(sender,uuid+" â†’ "+id));return true;}
        if(args.length==3&&args[1].equalsIgnoreCase("bind")){if(!(sender instanceof Player p)||!admin(sender,"custommenus.npc"))return true;if(!store.contains(args[2])){tell(sender,"Menu nÃ£o encontrado.");return true;}pendingNpcBinding.put(p.getUniqueId(),args[2]);tell(sender,"Clique com botÃ£o direito no NPC que receberÃ¡ este menu.");return true;}
        if(args.length==2&&args[1].equalsIgnoreCase("unbind")){if(!(sender instanceof Player p)||!admin(sender,"custommenus.npc"))return true;pendingNpcUnbind.put(p.getUniqueId(),true);tell(sender,"Clique com botÃ£o direito no NPC para remover o vÃ­nculo.");return true;}
        tell(sender,"Uso: /menus npc bind <menu> | /menus npc unbind | /menus npc list.");return true;
    }

    private void help(CommandSender sender){
        tell(sender,"/menus open <id> abre menu; /menus list lista IDs.");
        if(sender.hasPermission("custommenus.admin")){
            tell(sender,"Admin: /menus editor â€¢ create <id> â€¢ edit <id> â€¢ edit <id> linhas <1-6> â€¢ edit <id> colunas <1-9> â€¢ settings <id> â€¢ preview <id>.");
            tell(sender,"/menus duplicate <id> <novo> â€¢ delete <id> â€¢ export/import <id> â€¢ give <id> <jogador> [item] â€¢ reload.");
            tell(sender,"/menus escopo <id> <global|modo> define onde menu aparece. Editor e lista mostram apenas menus do modo atual.");
        }
        if(sender.hasPermission("custommenus.admin")){
            tell(sender,"Slot por comando: /menus item <id> <slot> <campo> <valor>; inclui oculto on/off; lore usa | e MiniMessage.");
            tell(sender,"AÃ§Ã£o: /menus item <id> <slot> aÃ§Ã£o <clique> <tipo> <valor>.");
        }
        if(sender.hasPermission("custommenus.npc"))tell(sender,"NPC: /menus npc bind <menu> (clique no NPC) â€¢ unbind â€¢ list.");
    }

    @Override public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args){
        List<String> values=List.of();
        if(args.length==0)return List.of();
        String sub=args[0].toLowerCase(Locale.ROOT);
        boolean admin=sender.hasPermission("custommenus.admin");
        boolean canEdit=admin||sender.hasPermission("custommenus.edit")||sender.hasPermission("custommenus.create")||sender.hasPermission("custommenus.delete");
        if(args.length>1&&Set.of("editor","create","edit","editar","settings","preview","duplicate","export","import","scope","escopo").contains(sub)&&!canEdit)return List.of();
        if(args.length>1&&sub.equals("delete")&&!admin&&!sender.hasPermission("custommenus.delete"))return List.of();
        if(args.length>1&&sub.equals("reload")&&!admin&&!sender.hasPermission("custommenus.reload"))return List.of();
        if(args.length>1&&sub.equals("give")&&!admin)return List.of();
        if(args.length>2&&sub.equals("open")&&!admin&&!sender.hasPermission("custommenus.open.other"))return List.of();
        if(args.length>1&&sub.equals("npc")&&!admin&&!sender.hasPermission("custommenus.npc"))return List.of();
        if(args.length==1){List<String> publicCommands=new ArrayList<>(List.of("ajuda","help","open","list"));if(admin||sender.hasPermission("custommenus.edit"))publicCommands.addAll(List.of("editor","edit","editar","settings","preview","export","scope","escopo","item"));if(admin||sender.hasPermission("custommenus.create"))publicCommands.addAll(List.of("create","import","duplicate"));if(admin||sender.hasPermission("custommenus.delete"))publicCommands.add("delete");if(admin||sender.hasPermission("custommenus.reload"))publicCommands.add("reload");if(admin)publicCommands.add("give");if(admin||sender.hasPermission("custommenus.npc"))publicCommands.add("npc");values=publicCommands;}
        else if(args.length==2&&Set.of("edit","settings","preview","delete").contains(args[0].toLowerCase(Locale.ROOT)))values=(sender instanceof Player player?visibleMenus(player):store.all()).stream().map(m->m.id).toList();
        else if(args.length==3&&Set.of("edit","editar").contains(args[0].toLowerCase(Locale.ROOT)))values=List.of("linhas","colunas");
        else if(args.length==4&&Set.of("edit","editar").contains(args[0].toLowerCase(Locale.ROOT))&&Set.of("linha","linhas","line","lines","row","rows").contains(args[2].toLowerCase(Locale.ROOT)))values=List.of("1","2","3","4","5","6");
        else if(args.length==4&&Set.of("edit","editar").contains(args[0].toLowerCase(Locale.ROOT))&&Set.of("coluna","colunas","column","columns").contains(args[2].toLowerCase(Locale.ROOT)))values=List.of("1","2","3","4","5","6","7","8","9");
        else if(args.length==2&&Set.of("export","scope","escopo","item").contains(sub))values=(sender instanceof Player player?visibleMenus(player):store.all()).stream().map(m->m.id).toList();
        else if(args.length==2&&Set.of("open","give").contains(sub))values=store.all().stream().filter(m->sender instanceof Player p?(m.permission.isBlank()||p.hasPermission(m.permission)):true).map(m->m.id).toList();
        else if(args.length==3&&Set.of("scope","escopo").contains(args[0].toLowerCase(Locale.ROOT)))values=List.of("global","lobby","smp","randomkits");
        else if(args.length==2&&sub.equals("duplicate"))values=(sender instanceof Player player?visibleMenus(player):store.all()).stream().map(m->m.id).toList();
        else if(args.length==2&&sub.equals("npc")&&(sender.hasPermission("custommenus.npc")||admin))values=List.of("bind","unbind","list");
        else if(args.length==3&&args[0].equalsIgnoreCase("npc")&&args[1].equalsIgnoreCase("bind"))values=store.all().stream().map(m->m.id).toList();
        else if(args.length==3&&args[0].equalsIgnoreCase("open"))values=Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        else if(args.length==3&&Set.of("give","duplicate").contains(args[0].toLowerCase(Locale.ROOT)))values=Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        else if(args.length==3&&sub.equals("item"))values=List.of("1","2","3","4","5","6","7","8","9","10","11","12","13","14","15","16","17","18","19","20","21","22","23","24","25","26","27","28","29","30","31","32","33","34","35","36","37","38","39","40","41","42","43","44","45","46","47","48","49","50","51","52","53","54");
        else if(args.length==4&&sub.equals("item"))values=List.of("material","quantidade","nome","lore","brilho","permissao","mundo","modelo","aÃ§Ã£o","remover","mao","info-nativa");
        else if(args.length==5&&sub.equals("item")&&args[3].equalsIgnoreCase("brilho"))values=List.of("on","off");
        else if(args.length==5&&sub.equals("item")&&args[3].equalsIgnoreCase("info-nativa"))values=List.of("on","off");
        else if(args.length==5&&sub.equals("item")&&args[3].equalsIgnoreCase("quantidade"))values=List.of("1","8","16","32","64");
        else if(args.length==5&&sub.equals("item")&&args[3].equalsIgnoreCase("material"))values=Arrays.stream(Material.values()).filter(Material::isItem).filter(m->!m.isAir()).map(m->m.name().toLowerCase(Locale.ROOT)).toList();
        else if(args.length==5&&sub.equals("item")&&args[3].equalsIgnoreCase("aÃ§Ã£o"))values=List.of("default","left","right","shift_left","shift_right","middle");
        else if(args.length==6&&sub.equals("item")&&args[3].equalsIgnoreCase("aÃ§Ã£o"))values=List.of("OPEN_MENU","BACK","CLOSE","PLAYER_COMMAND","MESSAGE","ACTIONBAR","TITLE","PLAY_SOUND","TELEPORT_WORLD","CONNECT_SERVER","CUSTOM");
        else if(args.length==4&&sub.equals("give"))values=Arrays.stream(Material.values()).filter(Material::isItem).filter(m->!m.isAir()).map(m->m.name().toLowerCase(Locale.ROOT)).toList();
        String typed=args[args.length-1].toLowerCase(Locale.ROOT);return values.stream().filter(v->v.toLowerCase(Locale.ROOT).startsWith(typed)).limit(100).toList();
    }
}

