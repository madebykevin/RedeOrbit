package net.redeorbit.smp.kits;

import net.redeorbit.smp.OrbitSMP;
import net.redeorbit.smp.integration.OrbitMenuApi;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.event.Listener;
import org.bukkit.event.EventHandler;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Mode-scoped kit catalog and integration surface. Legacy SMP claims remain handled by KitModule. */
public final class UniversalKitRegistry implements OrbitKitsAPI, Listener {
    private final OrbitSMP plugin;
    private final File file;
    private YamlConfiguration cfg;
    private final Map<UUID, Selection> selections = new ConcurrentHashMap<>();
    private final Map<UUID, PendingAppearanceEdit> pendingAppearanceEdits = new ConcurrentHashMap<>();
    private final Map<UUID, KitAdminContext> adminContexts = new ConcurrentHashMap<>();
    private final Map<UUID, KitEditContext> kitEditors = new ConcurrentHashMap<>();

    public UniversalKitRegistry(OrbitSMP plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "kits.yml");
        reload();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        plugin.getServer().getServicesManager().register(OrbitKitsAPI.class, this, plugin, org.bukkit.plugin.ServicePriority.Normal);
        setupMenus();
    }

    public void reload() {
        cfg = YamlConfiguration.loadConfiguration(file);
        migrateLegacySmpCatalog();
        cfg.addDefault("schema-version", 2);
        cfg.addDefault("mode-settings.smp.enabled", true);
        cfg.addDefault("mode-settings.smp.policy", "claim");
        cfg.addDefault("mode-settings.smp.default-kit", "basico");
        cfg.addDefault("mode-settings.smp.cooldown-seconds", 86400);
        cfg.addDefault("mode-settings.randomkits.enabled", false);
        cfg.addDefault("mode-settings.lobby.enabled", false);
        cfg.addDefault("mode-settings.creative.enabled", false);
        cfg.options().copyDefaults(true);
        saveQuietly();
    }
    public boolean modeEnabledForPending(String mode){return modeEnabled(mode)&&"claim".equals(policy(mode));}

    @Override public String resolveMode(Player player) {
        if (player == null || !player.isOnline()) return null;
        org.bukkit.plugin.Plugin admin = Bukkit.getPluginManager().getPlugin("OrbitAdmin");
        if (admin != null && admin.isEnabled()) try {
            Method method = admin.getClass().getMethod("resolveGameMode", org.bukkit.World.class);
            Object mode = method.invoke(admin, player.getWorld());
            if (mode instanceof String id && !id.isBlank()) return canonicalMode(id);
        } catch (ReflectiveOperationException ignored) { }
        if (plugin.isSmpWorld(player.getWorld().getName())) return "smp";
        return null;
    }

    @Override public List<String> listKits(String modeId) {
        String mode = canonicalMode(modeId);
        ConfigurationSection section = cfg.getConfigurationSection(path(mode, "kits"));
        return section == null ? List.of() : section.getKeys(false).stream().sorted().toList();
    }

    @Override public String getDefaultKit(Player player,String modeId){return player==null?null:defaultKit(player,canonicalMode(modeId));}
    @Override public java.util.concurrent.CompletableFuture<Boolean> canClaim(Player player,String modeId,String kitId){String mode=canonicalMode(modeId);Kit k=kit(mode,normalize(kitId));if(player==null||k==null||!modeEnabled(mode)||!"claim".equals(policy(mode))||!Objects.equals(resolveMode(player),mode)||!worldAllows(player,mode)||!allowed(player,mode,k))return java.util.concurrent.CompletableFuture.completedFuture(false);return getCooldownMillis(player,mode,kitId).thenApply(ms->ms==0);}
    @Override public java.util.concurrent.CompletableFuture<Long> getCooldownMillis(Player player,String modeId,String kitId){String mode=canonicalMode(modeId);if(player==null||mode==null)return java.util.concurrent.CompletableFuture.completedFuture(0L);long configured=cfg.getLong(path(mode,"kits."+normalize(kitId)+".cooldown-seconds"),cfg.getLong("mode-settings."+mode+".cooldown-seconds",0))*1000L;UUID account=plugin.accountId(player);return account==null?java.util.concurrent.CompletableFuture.completedFuture(Long.MAX_VALUE):plugin.economyService().kitCooldownRemaining(account,mode+":"+normalize(kitId),configured);}

    @Override public boolean selectKit(Player player, String modeId, String kitId, String matchId) {
        String mode = canonicalMode(modeId), id = normalize(kitId);
        Kit kit = kit(mode,id);
        if (kit == null || !modeEnabled(mode) || !worldAllows(player,mode) || !"select".equals(policy(mode)) || !allowed(player,mode,kit)) return false;
        String match = Objects.requireNonNullElse(matchId,"next").trim();
        if (match.isEmpty() || match.length()>64) return false;
        Selection selection=new Selection(mode,id,match);selections.put(player.getUniqueId(),selection);String base="selections."+player.getUniqueId();cfg.set(base+".mode",mode);cfg.set(base+".kit",id);cfg.set(base+".match",match);saveQuietly();
        plugin.tell(player,"<green>Kit <white>"+id+"<green> selecionado para <white>"+mode+"<green>.");
        return true;
    }

    @Override public boolean deliverSelectedKit(Player player, String modeId, String matchId) {
        Selection selected = selections.get(player.getUniqueId());if(selected==null){String base="selections."+player.getUniqueId();if(cfg.contains(base+".mode"))selected=new Selection(cfg.getString(base+".mode",""),cfg.getString(base+".kit",""),cfg.getString(base+".match",""));}
        if (selected == null || !selected.mode.equals(canonicalMode(modeId)) || !Objects.equals(resolveMode(player),selected.mode) || !(selected.match.equals("next")||selected.match.equals(Objects.requireNonNullElse(matchId,"next")))) return false;
        Kit kit = kit(selected.mode, selected.kit);
        if (kit == null || !modeEnabled(selected.mode) || !"select".equals(policy(selected.mode)) || !worldAllows(player,selected.mode) || !allowed(player, selected.mode, kit)) { selections.remove(player.getUniqueId()); return false; }
        selections.remove(player.getUniqueId());cfg.set("selections."+player.getUniqueId(),null);saveQuietly();
        return equipLoadout(player, kit);
    }

    @Override public boolean deliverKit(Player player, String modeId, String kitId) {
        String mode=canonicalMode(modeId); Kit kit=kit(mode,normalize(kitId));
        if(kit==null||!modeEnabled(mode)||!Objects.equals(resolveMode(player),mode)||!"claim".equals(policy(mode))||!allowed(player,mode,kit)||!worldAllows(player,mode))return false;
        long cooldown=cfg.getLong(path(mode,"kits."+kit.id+".cooldown-seconds"),cfg.getLong("mode-settings."+mode+".cooldown-seconds",0));
        List<ItemStack> payload=new ArrayList<>();for(ItemStack item:kit.storage)if(item!=null&&!item.getType().isAir())payload.add(item.clone());for(ItemStack item:kit.armor)if(item!=null&&!item.getType().isAir())payload.add(item.clone());if(kit.offhand!=null&&!kit.offhand.getType().isAir())payload.add(kit.offhand.clone());
        return plugin.claimUniversalKit(player,mode+":"+kit.id,kit.permission,cooldown,payload);
    }

    @Override public ItemStack[] getKitContents(String modeId,String kitId){Kit k=kit(canonicalMode(modeId),normalize(kitId));if(k==null)return null;ItemStack[] out=new ItemStack[41];for(int i=0;i<36;i++)out[i]=clone(k.storage[i]);for(int i=0;i<4;i++)out[36+i]=clone(k.armor[i]);out[40]=clone(k.offhand);return out;}

    /** Called by KitModule before its legacy SMP command handler. */
    public boolean handlePlayerCommand(CommandSender sender,String label,String[] args){
        if(!(sender instanceof Player p))return false;
        String mode=resolveMode(p);
        if(mode==null){plugin.tell(p,"<red>Este mundo ainda nÃ£o estÃ¡ vinculado a um modo de jogo.");return true;}
        if(!modeEnabled(mode)){plugin.tell(p,"<red>Kits estÃ£o desativados neste modo.");return true;}
        if(!worldAllows(p,mode)){plugin.tell(p,"<red>Kits estÃ£o desativados neste mundo.");return true;}
        if(label.equalsIgnoreCase("kits")){if(listKits(mode).isEmpty()){plugin.tell(p,"<yellow>Nenhum kit configurado para este modo ainda.");return true;}openCatalog(p,mode);return true;}
        if(args.length==0){String def=defaultKit(p,mode);if(def==null){if("select".equals(policy(mode))){plugin.tell(p,"<yellow>Escolha um kit em /kits.");return true;}plugin.tell(p,"<yellow>Nenhum kit padrÃ£o configurado para este modo.");return true;}return perform(p,mode,def);}
        String action=args[0].toLowerCase(Locale.ROOT);
        if(action.equals("claim")||action.equals("resgatar")){if(!modeEnabledForPending(mode)){plugin.tell(p,"<red>Resgate de kit não está ativo neste modo.");return true;}return plugin.deliverUniversalPending(p,mode);}
        if(action.equals("preview")||action.equals("ver")){if(args.length!=2){plugin.tell(p,"<red>Uso: /kit preview <nome>.");return true;}Kit k=kit(mode,normalize(args[1]));if(k==null){plugin.tell(p,"<red>Kit nÃ£o encontrado neste modo.");return true;}openPreview(p,mode,k);return true;}
        if(action.equals("list")||action.equals("listar")){if(listKits(mode).isEmpty()){plugin.tell(p,"<yellow>Nenhum kit configurado para este modo ainda.");return true;}openCatalog(p,mode);return true;}
        Kit k=kit(mode,normalize(action));if(k==null){plugin.tell(p,"<red>Kit nÃ£o encontrado neste modo. Use /kits para ver os kits disponÃ­veis.");return true;}
        if("select".equals(policy(mode)))return selectKit(p,mode,k.id,"next");
        return deliverKit(p,mode,k.id);
    }

    public boolean handleAdmin(CommandSender sender,String[] raw){
        if(raw.length<1)return false;
        if(raw[0].equalsIgnoreCase("admin")&&raw.length>1&&Set.of("help","ajuda").contains(raw[1].toLowerCase(Locale.ROOT))){if(!sender.hasPermission("orbitsmp.admin.kit")&&!sender.hasPermission("orbitkits.admin")){plugin.tell(sender,"<red>Você não tem permissão para administrar kits.");return true;}help(sender);return true;}
        if(raw[0].equalsIgnoreCase("admin")){if(!sender.hasPermission("orbitsmp.admin.kit")&&!sender.hasPermission("orbitkits.admin")){plugin.tell(sender,"<red>VocÃª nÃ£o tem permissÃ£o para administrar kits.");return true;}if(sender instanceof Player p)openAdminModes(p);else help(sender);return true;}
        int at=0;String mode=null;
        if(raw[0].equalsIgnoreCase("mode")||raw[0].equalsIgnoreCase("modo")){if(raw.length<3){help(sender);return true;}mode=canonicalMode(raw[1]);at=2;}
        if(mode==null){if(sender instanceof Player p)mode=resolveMode(p);else mode="smp";}
        if(mode==null){plugin.tell(sender,"<red>NÃ£o foi possÃ­vel identificar o modo. Use /kits mode <modo> ...");return true;}
        String action=raw[at].toLowerCase(Locale.ROOT);String[] a=Arrays.copyOfRange(raw,at+1,raw.length);
        if(!sender.hasPermission("orbitsmp.admin.kit")&&!sender.hasPermission("orbitkits.admin")){plugin.tell(sender,"<red>Você não tem permissão para administrar kits.");return true;}
        if(action.equals("icon")||action.equals("icone")){if(a.length!=2||kit(mode,normalize(a[0]))==null)return usage(sender,mode,"icon <kit> <mao|MATERIAL>");Material material;if(a[1].equalsIgnoreCase("mao")||a[1].equalsIgnoreCase("hand")){if(!(sender instanceof Player p))return usage(sender,mode,"icon <kit> <MATERIAL>");ItemStack held=p.getInventory().getItemInMainHand();if(held.getType().isAir()){plugin.tell(sender,"<red>Segure um item na mão principal.");return true;}material=held.getType();}else material=Material.matchMaterial(a[1]);if(material==null||!material.isItem()||material.isAir()){plugin.tell(sender,"<red>Material inválido ou não utilizável como ícone.");return true;}cfg.set(path(mode,"kits."+normalize(a[0])+".icon"),material.name());saveQuietly();setupMenus();plugin.tell(sender,"<green>Ícone do kit atualizado: "+material.name()+".");return true;}
        if(action.equals("displayname")||action.equals("nomeexibido")){if(a.length<2||kit(mode,normalize(a[0]))==null)return usage(sender,mode,"displayname <kit> <texto MiniMessage>");String display=String.join(" ",Arrays.copyOfRange(a,1,a.length));if(display.length()>128){plugin.tell(sender,"<red>Nome visual pode ter até 128 caracteres.");return true;}cfg.set(path(mode,"kits."+normalize(a[0])+".display-name"),display);saveQuietly();setupMenus();plugin.tell(sender,"<green>Nome visual do kit atualizado.");return true;}
        if(!sender.hasPermission("orbitsmp.admin.kit")&&!sender.hasPermission("orbitkits.admin")){plugin.tell(sender,"<red>VocÃª nÃ£o tem permissÃ£o para administrar kits.");return true;}
        if(action.equals("reload")||action.equals("recarregar")){reload();setupMenus();plugin.tell(sender,"<green>CatÃ¡logos de kits recarregados.");return true;}
        if(action.equals("list")||action.equals("listar")){plugin.tell(sender,"<light_purple>Kits de "+mode+": <white>"+String.join(", ",listKits(mode)));return true;}
        if(action.equals("policy")||action.equals("politica")){if("randomkits".equals(mode)){plugin.tell(sender,"<red>RandomKits continua isolado. IntegraÃ§Ã£o requer adaptaÃ§Ã£o prÃ³pria do minigame.");return true;}if(a.length!=1||!Set.of("disabled","claim","select","desativado","resgate","selecao").contains(a[0].toLowerCase(Locale.ROOT))){plugin.tell(sender,"<red>Uso: /kits mode <modo> policy disabled|claim|select");return true;}String v=switch(a[0].toLowerCase(Locale.ROOT)){case "resgate"->"claim";case "selecao"->"select";case "desativado"->"disabled";default->a[0].toLowerCase(Locale.ROOT);};cfg.set("mode-settings."+mode+".enabled",!v.equals("disabled"));cfg.set("mode-settings."+mode+".policy",v);saveQuietly();setupMenus();plugin.tell(sender,"<green>PolÃ­tica de "+mode+" definida: "+v+".");return true;}
        if(action.equals("default")||action.equals("setdefault")||action.equals("definirpadrao")){if(a.length!=1||kit(mode,normalize(a[0]))==null){plugin.tell(sender,"<red>Uso: /kits mode <modo> setdefault <kit>");return true;}cfg.set("mode-settings."+mode+".default-kit",normalize(a[0]));saveQuietly();plugin.tell(sender,"<green>Kit padrÃ£o de "+mode+" atualizado.");return true;}
        if(action.equals("permission")||action.equals("permissao")){if(a.length!=2||kit(mode,normalize(a[0]))==null){plugin.tell(sender,"<red>Uso: /kits mode <modo> permission <kit> <permissÃ£o>");return true;}cfg.set(path(mode,"kits."+normalize(a[0])+".permission"),a[1]);saveQuietly();plugin.tell(sender,"<green>PermissÃ£o atualizada.");return true;}
        if(action.equals("cooldown")){if(a.length!=2||kit(mode,normalize(a[0]))==null){plugin.tell(sender,"<red>Uso: /kits mode <modo> cooldown <kit> <segundos>");return true;}try{long seconds=Long.parseLong(a[1]);if(seconds<0||seconds>31_536_000)throw new NumberFormatException();cfg.set(path(mode,"kits."+normalize(a[0])+".cooldown-seconds"),seconds);saveQuietly();plugin.tell(sender,"<green>Tempo de espera atualizado.");}catch(Exception ex){plugin.tell(sender,"<red>Informe segundos entre 0 e 31536000.");}return true;}
        if(action.equals("delete")||action.equals("remove")||action.equals("remover")||action.equals("deletar")){if(a.length!=1)return usage(sender,mode,"remove <kit>");String id=normalize(a[0]);if(kit(mode,id)==null){plugin.tell(sender,"<red>Kit nÃ£o encontrado em "+mode+".");return true;}cfg.set(path(mode,"kits."+id),null);saveQuietly();setupMenus();plugin.tell(sender,"<green>Kit removido de "+mode+".");return true;}
        if(action.equals("rename")||action.equals("renomear")){if(a.length!=2)return usage(sender,mode,"rename <antigo> <novo>");String from=normalize(a[0]),to=normalize(a[1]);if(kit(mode,from)==null||kit(mode,to)!=null||!validId(to))return usage(sender,mode,"rename <antigo> <novo>");cfg.set(path(mode,"kits."+to),cfg.getConfigurationSection(path(mode,"kits."+from)).getValues(true));cfg.set(path(mode,"kits."+from),null);if(cfg.getString("mode-settings."+mode+".default-kit","").equalsIgnoreCase(from))cfg.set("mode-settings."+mode+".default-kit",to);saveQuietly();plugin.tell(sender,"<green>Kit renomeado em "+mode+".");return true;}
        if(action.equals("duplicate")||action.equals("copy")||action.equals("copiar")){if(a.length<2)return usage(sender,mode,"duplicate <origem> <destino> [modo-destino]");String source=normalize(a[0]),targetMode=a.length>2?canonicalMode(a[2]):mode,target=normalize(a[1]);if(kit(mode,source)==null||kit(targetMode,target)!=null||!validId(target))return usage(sender,mode,"duplicate <origem> <destino> [modo-destino]");cfg.set(path(targetMode,"kits."+target),cfg.getConfigurationSection(path(mode,"kits."+source)).getValues(true));saveQuietly();plugin.tell(sender,"<green>Kit copiado: "+mode+":"+source+" para "+targetMode+":"+target+".");return true;}
        if(action.equals("add")||action.equals("adicionar")||action.equals("update")||action.equals("atualizar")||action.equals("create")||action.equals("criar")){if(!(sender instanceof Player p)||a.length<1)return usage(sender,mode,"add|update <nome>");String id=normalize(a[0]);if(!validId(id))return usage(sender,mode,"add <nome>");boolean exists=kit(mode,id)!=null;if((action.equals("add")||action.equals("adicionar")||action.equals("create")||action.equals("criar"))&&exists){plugin.tell(p,"<red>Kit jÃ¡ existe nesse modo; use atualizar.");return true;}if((action.equals("update")||action.equals("atualizar"))&&!exists){plugin.tell(p,"<red>Kit nÃ£o existe nesse modo.");return true;}capture(p,mode,id);return true;}
        if(action.equals("edit")||action.equals("editar")){if(!(sender instanceof Player p)||a.length!=1)return usage(sender,mode,"edit <nome>");Kit k=kit(mode,normalize(a[0]));if(k==null){plugin.tell(p,"<red>Kit nÃ£o encontrado.");return true;}openEditor(p,mode,k);return true;}
        help(sender);return true;
    }

    private void capture(Player p,String mode,String id){PlayerInventory inv=p.getInventory();String base=path(mode,"kits."+id);cfg.set(base+".name",id);cfg.set(base+".permission",cfg.getString(base+".permission","orbitkits.kit."+mode+"."+id));cfg.set(base+".cooldown-seconds",cfg.getLong(base+".cooldown-seconds",cfg.getLong("mode-settings."+mode+".cooldown-seconds",0)));Material held=inv.getItemInMainHand().getType();cfg.set(base+".icon",held.isItem()&&!held.isAir()?held.name():"CHEST");cfg.set(base+".display-name","<light_purple>"+id);cfg.set(base+".lore",List.of("<gray>Kit do modo "+mode));saveLayout(base,inv.getStorageContents(),inv.getArmorContents(),inv.getItemInOffHand());saveQuietly();setupMenus();plugin.tell(p,"<green>Kit <white>"+id+"<green> salvo em <white>"+mode+"<green> sem remover seus itens.");}
    private void saveLayout(String base,ItemStack[] storage,ItemStack[] armor,ItemStack off){cfg.set(base+".storage",encode(storage));cfg.set(base+".armor",encode(armor));cfg.set(base+".offhand",encode(off==null?null:new ItemStack[]{off}));List<String> items=new ArrayList<>();for(ItemStack item:storage)if(item!=null&&!item.getType().isAir())items.add(enc(item));for(ItemStack item:armor)if(item!=null&&!item.getType().isAir())items.add(enc(item));if(off!=null&&!off.getType().isAir())items.add(enc(off));cfg.set(base+".items",items);}

    private void setupMenus(){
        OrbitMenuApi api=plugin.customMenus();if(api==null||!api.available())return;
        api.registerAction("orbit.kits.claim",(p,data)->{String[] x=data.split(":",2);if(x.length==2&&Objects.equals(resolveMode(p),canonicalMode(x[0])))perform(p,x[0],x[1]);return true;});
        api.registerAction("orbit.kits.preview",(p,data)->{String[] x=data.split(":",2);if(x.length==2){Kit k=kit(canonicalMode(x[0]),normalize(x[1]));if(k!=null)openPreview(p,x[0],k);}return true;});
        api.registerAction("orbit.kits.admin.mode",(p,mode)->{if(adminAllowed(p))openAdminKits(p,canonicalMode(mode));return true;});
        api.registerAction("orbit.kits.admin.content",(p,data)->{if(!adminAllowed(p))return true;String[] x=data.split(":",2);if(x.length==2){Kit k=kit(canonicalMode(x[0]),normalize(x[1]));if(k!=null)openEditor(p,x[0],k);}return true;});
        api.registerAction("orbit.kits.admin.options",(p,data)->{if(!adminAllowed(p))return true;String[] x=data.split(":",2);if(x.length==2){Kit k=kit(canonicalMode(x[0]),normalize(x[1]));if(k!=null)openAppearance(p,x[0],k);}return true;});
        api.registerAction("orbit.kits.admin.icon",(p,value)->{KitAdminContext c=adminContexts.get(p.getUniqueId());if(c==null)return true;ItemStack held=p.getInventory().getItemInMainHand();if(held.getType().isAir()){plugin.tell(p,"<red>Segure primeiro o item que será o ícone.");return true;}cfg.set(path(c.mode,"kits."+c.kit+".icon"),held.getType().name());saveQuietly();setupMenus();plugin.tell(p,"<green>Ícone atualizado.");openAppearance(p,c.mode,kit(c.mode,c.kit));return true;});
        api.registerAction("orbit.kits.admin.rename",(p,value)->{KitAdminContext c=adminContexts.get(p.getUniqueId());if(c==null)return true;pendingAppearanceEdits.put(p.getUniqueId(),new PendingAppearanceEdit(c.mode,c.kit,"display"));plugin.tell(p,"<yellow>Digite o novo nome visual em MiniMessage; digite cancelar para sair.");return true;});
        api.registerAction("orbit.kits.admin.id",(p,value)->{KitAdminContext c=adminContexts.get(p.getUniqueId());if(c==null)return true;pendingAppearanceEdits.put(p.getUniqueId(),new PendingAppearanceEdit(c.mode,c.kit,"id"));plugin.tell(p,"<yellow>Digite o novo ID do kit; digite cancelar para sair.");return true;});
        api.registerAction("orbit.kits.admin.back",(p,value)->{if(value.equals("modes"))openAdminModes(p);else{KitAdminContext c=adminContexts.get(p.getUniqueId());if(c!=null)openAdminKits(p,c.mode);}return true;});
        api.registerAction("orbit.kits.admin.edit.slot",(p,value)->true);api.registerItemRenderer("orbit.kits.admin.edit.slot",(p,value)->editSlotItem(p,value));api.registerClickHandler("smp_kits_admin_edit",this::editMenuClick);
        api.registerAction("orbit.kits.preview.claim",(p,value)->{KitAdminContext c=adminContexts.get(p.getUniqueId());if(c!=null&&Objects.equals(resolveMode(p),c.mode))perform(p,c.mode,c.kit);return true;});
        api.registerAction("orbit.kits.preview.back",(p,value)->{KitAdminContext c=adminContexts.get(p.getUniqueId());if(c!=null)openCatalog(p,c.mode);return true;});
        for(String mode:registeredModes()){
            String id=menuId(mode);if(!api.has(id))api.create(id,"<dark_purple>Kits "+mode.toUpperCase(Locale.ROOT),6);else api.title(id,"<dark_purple>Kits "+mode.toUpperCase(Locale.ROOT));
            for(int clear=10;clear<44;clear++)api.remove(id,clear);
            int slot=10;for(String kitId:listKits(mode)){Kit k=kit(mode,kitId);if(k==null||slot>=44)continue;api.set(id,slot,k.icon.name(),1,k.displayName,k.lore);api.action(id,slot,"left","CUSTOM","orbit.kits.claim|"+mode+":"+kitId);api.action(id,slot,"right","CUSTOM","orbit.kits.preview|"+mode+":"+kitId);slot++;}
            String adminId=adminModeMenu(mode);if(!api.has(adminId))api.create(adminId,"<dark_purple>Kits SMP • "+mode.toUpperCase(Locale.ROOT),6);else api.title(adminId,"<dark_purple>Kits "+mode.toUpperCase(Locale.ROOT));
            for(int clear=10;clear<44;clear++)api.remove(adminId,clear);
            slot=10;for(String kitId:listKits(mode)){Kit k=kit(mode,kitId);if(k==null||slot>=44)continue;api.set(adminId,slot,k.icon.name(),1,k.displayName,List.of("<gray>Clique esquerdo: conteúdo","<yellow>Clique direito: opções"));api.action(adminId,slot,"left","CUSTOM","orbit.kits.admin.content|"+mode+":"+kitId);api.action(adminId,slot,"right","CUSTOM","orbit.kits.admin.options|"+mode+":"+kitId);slot++;}
        }
        if(!api.has("smp_kits_admin_modes"))api.create("smp_kits_admin_modes","<dark_purple>Administração de kits",6);else api.title("smp_kits_admin_modes","<dark_purple>Administração de kits");
        for(int clear=10;clear<44;clear++)api.remove("smp_kits_admin_modes",clear);
        int modeSlot=10;for(String mode:registeredModes()){if(modeSlot>=44)break;api.set("smp_kits_admin_modes",modeSlot,"CHEST",1,"<light_purple>"+mode.toUpperCase(Locale.ROOT),List.of("<gray>Kits: "+listKits(mode),"<yellow>Clique para administrar"));api.action("smp_kits_admin_modes",modeSlot,"left","CUSTOM","orbit.kits.admin.mode|"+mode);modeSlot++;}
        if(!api.has("smp_kits_admin_options")){api.create("smp_kits_admin_options","<dark_purple>Opções do kit",3);api.set("smp_kits_admin_options",10,"ITEM_FRAME",1,"<light_purple>Alterar ícone",List.of("<gray>Segure o item desejado na mão","<yellow>Clique para aplicar"));api.action("smp_kits_admin_options",10,"left","CUSTOM","orbit.kits.admin.icon|set");api.set("smp_kits_admin_options",13,"NAME_TAG",1,"<aqua>Renomear kit",List.of("<gray>MiniMessage aceita cor, bold e gradiente"));api.action("smp_kits_admin_options",13,"left","CUSTOM","orbit.kits.admin.rename|set");api.set("smp_kits_admin_options",16,"ANVIL",1,"<yellow>Alterar ID",List.of());api.action("smp_kits_admin_options",16,"left","CUSTOM","orbit.kits.admin.id|set");api.set("smp_kits_admin_options",22,"ARROW",1,"<gray>Voltar",List.of());api.action("smp_kits_admin_options",22,"left","CUSTOM","orbit.kits.admin.back|kits");}
        if(!api.has("smp_kits_admin_preview")){api.create("smp_kits_admin_preview","<dark_purple>Prévia do kit",6);api.set("smp_kits_admin_preview",49,"LIME_DYE",1,"<green>Confirmar kit",List.of());api.action("smp_kits_admin_preview",49,"left","CUSTOM","orbit.kits.preview.claim|set");api.set("smp_kits_admin_preview",53,"ARROW",1,"<yellow>Voltar",List.of());api.action("smp_kits_admin_preview",53,"left","CUSTOM","orbit.kits.preview.back|set");}
        if(!api.has("smp_kits_admin_edit")){api.create("smp_kits_admin_edit","<dark_purple>Editar conteúdo do kit",6);for(int slot=0;slot<=40;slot++){api.set("smp_kits_admin_edit",slot,"PAPER",1,"",List.of());api.action("smp_kits_admin_edit",slot,"left","CUSTOM","orbit.kits.admin.edit.slot|"+slot);api.action("smp_kits_admin_edit",slot,"right","CUSTOM","orbit.kits.admin.edit.slot|"+slot);}api.set("smp_kits_admin_edit",45,"BARRIER",1,"<red>Cancelar",List.of());api.set("smp_kits_admin_edit",49,"LIME_DYE",1,"<green>Salvar conteúdo",List.of());}
    }
    private boolean adminAllowed(Player p){return p.hasPermission("orbitsmp.admin.kit")||p.hasPermission("orbitkits.admin");}
    private String adminModeMenu(String mode){return "smp_kits_admin_"+canonicalMode(mode);}
    private void openCatalog(Player p,String mode){OrbitMenuApi api=plugin.customMenus();if(api!=null&&api.available()&&api.has(menuId(mode)))api.open(p,menuId(mode));else plugin.tell(p,"<red>Catálogo indisponível; CustomMenus não está pronto.");}
    private void openPreview(Player p,String mode,Kit k){OrbitMenuApi api=plugin.customMenus();if(api==null||!api.available()||!api.has("smp_kits_admin_preview")){plugin.tell(p,"<red>Prévia do kit indisponível; CustomMenus não está pronto.");return;}String canonical=canonicalMode(mode);adminContexts.put(p.getUniqueId(),new KitAdminContext(canonical,k.id));for(int i=0;i<36;i++){ItemStack item=clone(k.storage[i]);if(item==null||item.getType().isAir())api.remove("smp_kits_admin_preview",i);else api.setStack("smp_kits_admin_preview",i,item,"",List.of(),true);}for(int i=0;i<4;i++){ItemStack item=clone(k.armor[i]);if(item==null||item.getType().isAir())api.remove("smp_kits_admin_preview",36+i);else api.setStack("smp_kits_admin_preview",36+i,item,"",List.of(),true);}ItemStack off=clone(k.offhand);if(off==null||off.getType().isAir())api.remove("smp_kits_admin_preview",40);else api.setStack("smp_kits_admin_preview",40,off,"",List.of(),true);api.open(p,"smp_kits_admin_preview");}
    private void openEditor(Player p,String mode,Kit k){OrbitMenuApi api=plugin.customMenus();if(api==null||!api.available()||!api.has("smp_kits_admin_edit")){plugin.tell(p,"<red>Editor de conteúdo indisponível; CustomMenus não está pronto.");return;}ItemStack[] contents=new ItemStack[41];for(int i=0;i<36;i++)contents[i]=clone(k.storage[i]);for(int i=0;i<4;i++)contents[36+i]=clone(k.armor[i]);contents[40]=clone(k.offhand);kitEditors.put(p.getUniqueId(),new KitEditContext(canonicalMode(mode),k.id,contents));adminContexts.put(p.getUniqueId(),new KitAdminContext(canonicalMode(mode),k.id));api.open(p,"smp_kits_admin_edit");}
    private void openAdminModes(Player p){OrbitMenuApi api=plugin.customMenus();if(!adminAllowed(p)){plugin.tell(p,"<red>Você não tem permissão para administrar kits.");return;}if(api==null||!api.available()||!api.has("smp_kits_admin_modes")){plugin.tell(p,"<red>Editor de kits indisponível; CustomMenus não está pronto.");return;}api.open(p,"smp_kits_admin_modes");}
    private void openAdminKits(Player p,String mode){mode=canonicalMode(mode);OrbitMenuApi api=plugin.customMenus();if(!adminAllowed(p)){plugin.tell(p,"<red>Você não tem permissão para administrar kits.");return;}if(mode==null||api==null||!api.available()||!api.has(adminModeMenu(mode))){plugin.tell(p,"<red>Editor de kits indisponível para esse modo.");return;}adminContexts.put(p.getUniqueId(),new KitAdminContext(mode,""));api.open(p,adminModeMenu(mode));}
    private ItemStack editSlotItem(Player p,String raw){KitEditContext context=kitEditors.get(p.getUniqueId());if(context==null)return new ItemStack(Material.AIR);try{ItemStack item=context.contents[Integer.parseInt(raw)];return item==null?new ItemStack(Material.AIR):item.clone();}catch(Exception ex){return new ItemStack(Material.AIR);}}
    private boolean editMenuClick(Player p,InventoryClickEvent event){KitEditContext context=kitEditors.get(p.getUniqueId());if(context==null)return false;event.setCancelled(true);if(!adminAllowed(p)){kitEditors.remove(p.getUniqueId());plugin.tell(p,"<red>Você não tem permissão para editar kits.");return true;}int top=event.getView().getTopInventory().getSize();if(event.getRawSlot()>=top){if(event.getClickedInventory()!=p.getInventory()||!event.isShiftClick()||event.getSlot()<0||event.getSlot()>=36)return true;ItemStack source=event.getCurrentItem();if(source==null||source.getType().isAir())return true;for(int slot=0;slot<36;slot++)if(context.contents[slot]==null||context.contents[slot].getType().isAir()){context.contents[slot]=source.clone();p.getInventory().setItem(event.getSlot(),null);p.updateInventory();refreshEditor(p);return true;}plugin.tell(p,"<red>Não há espaço no conteúdo do kit.");return true;}int slot=event.getRawSlot();if(slot==45){kitEditors.remove(p.getUniqueId());openAdminKits(p,context.mode);return true;}if(slot==49){String base=path(context.mode,"kits."+context.kit);ItemStack[] storage=Arrays.copyOfRange(context.contents,0,36),armor=Arrays.copyOfRange(context.contents,36,40);saveLayout(base,storage,armor,context.contents[40]);saveQuietly();kitEditors.remove(p.getUniqueId());setupMenus();plugin.tell(p,"<green>Conteúdo do kit salvo.");openAdminKits(p,context.mode);return true;}if(slot<0||slot>40)return true;ItemStack current=context.contents[slot],cursor=p.getItemOnCursor();boolean right=event.getClick()==ClickType.RIGHT;if(cursor==null||cursor.getType().isAir()){if(current==null||current.getType().isAir())return true;ItemStack taken=current.clone();if(right){int amount=(taken.getAmount()+1)/2;taken.setAmount(amount);current.setAmount(current.getAmount()-amount);if(current.getAmount()<=0)current=null;}else current=null;p.setItemOnCursor(taken);}else if(current==null||current.getType().isAir()){ItemStack placed=cursor.clone();if(right){placed.setAmount(1);cursor.setAmount(cursor.getAmount()-1);if(cursor.getAmount()<=0)cursor=null;}else cursor=null;current=placed;}else if(current.isSimilar(cursor)&&current.getAmount()<current.getMaxStackSize()){int moved=right?1:Math.min(cursor.getAmount(),current.getMaxStackSize()-current.getAmount());current.setAmount(current.getAmount()+moved);cursor.setAmount(cursor.getAmount()-moved);if(cursor.getAmount()<=0)cursor=null;}else if(!right){p.setItemOnCursor(current.clone());current=cursor.clone();cursor=null;}context.contents[slot]=current;p.setItemOnCursor(cursor);refreshEditor(p);return true;}
    private void refreshEditor(Player p){OrbitMenuApi api=plugin.customMenus();if(api!=null&&api.available())api.open(p,"smp_kits_admin_edit");}
    @EventHandler public void click(InventoryClickEvent e){Inventory top=e.getView().getTopInventory();if(top.getHolder() instanceof AdminHolder h){e.setCancelled(true);if(!(e.getWhoClicked() instanceof Player p)||e.getClickedInventory()!=top)return;String value=h.choices.get(e.getRawSlot());if(value==null)return;if(h.mode==null)openAdminKits(p,value);else{Kit k=kit(h.mode,value);if(k!=null){if(e.isRightClick())openAppearance(p,h.mode,k);else openEditor(p,h.mode,k);}}return;}if(top.getHolder() instanceof AppearanceHolder h){e.setCancelled(true);if(!(e.getWhoClicked() instanceof Player p)||e.getClickedInventory()!=top)return;Kit k=kit(h.mode,h.kit);if(k==null)return;int slot=e.getRawSlot();if(slot==10){ItemStack held=p.getInventory().getItemInMainHand();if(held.getType().isAir()){plugin.tell(p,"<red>Segure primeiro o item que será o ícone.");return;}cfg.set(path(h.mode,"kits."+h.kit+".icon"),held.getType().name());saveQuietly();setupMenus();plugin.tell(p,"<green>Ícone atualizado para "+held.getType().name()+".");openAppearance(p,h.mode,kit(h.mode,h.kit));}else if(slot==13||slot==16){pendingAppearanceEdits.put(p.getUniqueId(),new PendingAppearanceEdit(h.mode,h.kit,slot==13?"display":"id"));p.closeInventory();plugin.tell(p,slot==13?"<yellow>Digite o novo nome visual do kit. MiniMessage aceito; digite cancelar para sair.":"<yellow>Digite o novo ID do kit. Use letras, números, _ ou -; digite cancelar para sair.");}else if(slot==22)openAdminKits(p,h.mode);return;}if(top.getHolder() instanceof ViewHolder h){e.setCancelled(true);if(e.getRawSlot()==49&&e.getWhoClicked() instanceof Player p){if(Objects.equals(resolveMode(p),h.mode))perform(p,h.mode,h.kit);}if(e.getRawSlot()==53&&e.getWhoClicked() instanceof Player p&&Objects.equals(resolveMode(p),h.mode))openCatalog(p,h.mode);return;}if(top.getHolder() instanceof EditHolder h){if(e.getClickedInventory()!=top){e.setCancelled(true);return;}if(e.getRawSlot()==45){e.setCancelled(true);e.getWhoClicked().closeInventory();return;}if(e.getRawSlot()==49){e.setCancelled(true);saveEditor(h);e.getWhoClicked().closeInventory();return;}if(e.getRawSlot()>40){e.setCancelled(true);return;}return;}}
    private void openAppearance(Player p,String mode,Kit k){OrbitMenuApi api=plugin.customMenus();if(api==null||!api.available()||!api.has("smp_kits_admin_options")){plugin.tell(p,"<red>Opções do kit indisponíveis; CustomMenus não está pronto.");return;}adminContexts.put(p.getUniqueId(),new KitAdminContext(canonicalMode(mode),k.id));api.open(p,"smp_kits_admin_options");}
    @EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof ViewHolder||e.getView().getTopInventory().getHolder() instanceof AdminHolder||e.getView().getTopInventory().getHolder() instanceof AppearanceHolder){e.setCancelled(true);return;}if(e.getView().getTopInventory().getHolder() instanceof EditHolder&&e.getRawSlots().stream().anyMatch(s->s>40)){e.setCancelled(true);}}
    @EventHandler public void chatInput(AsyncPlayerChatEvent e){PendingAppearanceEdit pending=pendingAppearanceEdits.remove(e.getPlayer().getUniqueId());if(pending==null)return;e.setCancelled(true);String input=e.getMessage().trim();Bukkit.getScheduler().runTask(plugin,()->applyAppearanceInput(e.getPlayer(),pending,input));}
    private void applyAppearanceInput(Player p,PendingAppearanceEdit pending,String input){if(input.equalsIgnoreCase("cancelar")){plugin.tell(p,"<yellow>Edição cancelada.");Kit k=kit(pending.mode,pending.kit);if(k!=null)openAppearance(p,pending.mode,k);return;}if(input.isBlank()){plugin.tell(p,"<red>O valor não pode ficar vazio.");pendingAppearanceEdits.put(p.getUniqueId(),pending);return;}String base=path(pending.mode,"kits."+pending.kit);if(pending.field.equals("display")){if(input.length()>128){plugin.tell(p,"<red>Nome visual pode ter até 128 caracteres.");pendingAppearanceEdits.put(p.getUniqueId(),pending);return;}cfg.set(base+".display-name",input);saveQuietly();setupMenus();plugin.tell(p,"<green>Nome visual atualizado.");Kit k=kit(pending.mode,pending.kit);if(k!=null)openAppearance(p,pending.mode,k);return;}String id=normalize(input);if(!validId(id)||kit(pending.mode,id)!=null){plugin.tell(p,"<red>ID inválido ou já usado. Tente novamente ou digite cancelar.");pendingAppearanceEdits.put(p.getUniqueId(),pending);return;}cfg.set(path(pending.mode,"kits."+id),cfg.getConfigurationSection(base).getValues(true));cfg.set(base,null);if(cfg.getString("mode-settings."+pending.mode+".default-kit","").equalsIgnoreCase(pending.kit))cfg.set("mode-settings."+pending.mode+".default-kit",id);saveQuietly();setupMenus();plugin.tell(p,"<green>ID do kit alterado para "+id+".");openAdminKits(p,pending.mode);}
    @EventHandler public void close(InventoryCloseEvent e){if(e.getInventory().getHolder() instanceof EditHolder h)h.inventory=null;}
    private void saveEditor(EditHolder h){String base=path(h.mode,"kits."+h.kit);ItemStack[] s=new ItemStack[36],a=new ItemStack[4];for(int i=0;i<36;i++)s[i]=clone(h.inventory.getItem(i));for(int i=0;i<4;i++)a[i]=clone(h.inventory.getItem(36+i));saveLayout(base,s,a,h.inventory.getItem(40));saveQuietly();Player p=Bukkit.getPlayer(h.owner);if(p!=null)plugin.tell(p,"<green>Kit atualizado em "+h.mode+".");}
    private boolean perform(Player p,String mode,String id){Kit k=kit(canonicalMode(mode),normalize(id));if(k==null)return false;if(!Objects.equals(resolveMode(p),canonicalMode(mode))){plugin.tell(p,"<red>Este kit nÃ£o estÃ¡ disponÃ­vel neste modo.");return true;}if(!allowed(p,mode,k)){plugin.tell(p,"<red>VocÃª nÃ£o tem permissÃ£o para este kit.");return true;}if("select".equals(policy(mode))){selectKit(p,mode,id,"next");return true;}if("claim".equals(policy(mode))){deliverKit(p,mode,id);return true;}return false;}
    private boolean allowed(Player p,String mode,Kit k){return p.hasPermission(k.permission)||p.hasPermission("orbitkits.kit."+mode+"."+k.id)||p.hasPermission("orbitkits.admin")||p.isOp();}
    private boolean appendLoadout(Player p,Kit k){PlayerInventory inv=p.getInventory();List<ItemStack> add=new ArrayList<>();for(ItemStack item:k.storage)if(item!=null&&!item.getType().isAir())add.add(item.clone());int empty=0;for(ItemStack item:inv.getStorageContents())if(item==null||item.getType().isAir())empty++;int stacks=add.stream().mapToInt(i->(i.getAmount()+i.getMaxStackSize()-1)/i.getMaxStackSize()).sum();if(empty<stacks){plugin.tell(p,"<red>Libere espaÃ§o no inventÃ¡rio antes de resgatar este kit.");return false;}for(ItemStack item:add)inv.addItem(item);for(int i=0;i<4;i++)if(k.armor[i]!=null&&!k.armor[i].getType().isAir()&&(inv.getArmorContents()[i]==null||inv.getArmorContents()[i].getType().isAir()))inv.setItem(36+i,k.armor[i].clone());if(k.offhand!=null&&!k.offhand.getType().isAir()&&(inv.getItemInOffHand()==null||inv.getItemInOffHand().getType().isAir()))inv.setItemInOffHand(k.offhand.clone());return true;}
    private boolean equipLoadout(Player p,Kit k){PlayerInventory inv=p.getInventory();inv.clear();inv.setStorageContents(cloneItems(k.storage));inv.setArmorContents(cloneItems(k.armor));inv.setItemInOffHand(clone(k.offhand));p.updateInventory();return true;}
    private String defaultKit(Player p,String mode){for(Map<?,?> entry:cfg.getMapList("mode-settings."+mode+".defaults-by-permission")){Object rawPermission=entry.get("permission"),rawKit=entry.get("kit");if(rawPermission!=null&&rawKit!=null&&p.hasPermission(String.valueOf(rawPermission))){String chosen=normalize(String.valueOf(rawKit));if(kit(mode,chosen)!=null)return chosen;}}ConfigurationSection legacy=cfg.getConfigurationSection("mode-settings."+mode+".defaults-by-permission");if(legacy!=null)for(String key:legacy.getKeys(false)){String permission=legacy.getString(key+".permission");String chosen=normalize(legacy.getString(key+".kit",""));if(permission!=null&&p.hasPermission(permission)&&kit(mode,chosen)!=null)return chosen;}String id=normalize(cfg.getString("mode-settings."+mode+".default-kit",""));return kit(mode,id)==null?null:id;}
    private Kit kit(String mode,String id){if(mode==null||id==null||id.isBlank())return null;String base=path(mode,"kits."+id);if(!cfg.contains(base))return null;try{ItemStack[] storage=decode(cfg.getStringList(base+".storage"),36),armor=decode(cfg.getStringList(base+".armor"),4),off=decode(cfg.getStringList(base+".offhand"),1);Material icon=Material.matchMaterial(cfg.getString(base+".icon","CHEST"));if(icon==null||!icon.isItem()||icon.isAir())icon=Material.CHEST;return new Kit(id,icon,cfg.getString(base+".display-name","<light_purple>"+id),cfg.getStringList(base+".lore"),cfg.getString(base+".permission","orbitkits.kit."+mode+"."+id),storage,armor,off[0]);}catch(Exception ex){plugin.getLogger().warning("Kit ignorado "+mode+":"+id+": "+ex.getMessage());return null;}}
    private boolean modeEnabled(String mode){return mode!=null&&!mode.equals("randomkits")&&cfg.getBoolean("mode-settings."+mode+".enabled",false)&&!policy(mode).equals("disabled");}
    private boolean worldAllows(Player p,String mode){return !"smp".equals(mode)||plugin.worldRule(p.getWorld().getName(),"kits",true);}
    private String policy(String mode){return cfg.getString("mode-settings."+mode+".policy","disabled").toLowerCase(Locale.ROOT);}
    private Set<String> registeredModes(){Set<String> out=new TreeSet<>();ConfigurationSection c=cfg.getConfigurationSection("mode-settings");if(c!=null)out.addAll(c.getKeys(false));org.bukkit.plugin.Plugin a=Bukkit.getPluginManager().getPlugin("OrbitAdmin");if(a!=null)try{Object result=a.getClass().getMethod("getGameModeIds").invoke(a);if(result instanceof Collection<?> col)for(Object x:col)out.add(canonicalMode(String.valueOf(x)));}catch(ReflectiveOperationException ignored){}return out;}
    private String canonicalMode(String raw){if(raw==null)return null;String id=raw.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]","");return id.isBlank()?null:id;}
    private String normalize(String raw){return raw==null?"":raw.trim().toLowerCase(Locale.ROOT);}
    private boolean validId(String s){return s.matches("[a-z0-9_-]{2,32}");}
    private String path(String mode,String tail){return "modes."+mode+"."+tail;}
    private String menuId(String mode){return "orbit_kits_"+mode;}
    private String enc(ItemStack i){return Base64.getEncoder().encodeToString(i.serializeAsBytes());}
    private List<String> encode(ItemStack[] items){List<String> out=new ArrayList<>(items.length);for(ItemStack i:items)out.add(i==null||i.getType().isAir()?"":enc(i));return out;}
    private ItemStack[] decode(List<String> data,int size){ItemStack[] out=new ItemStack[size];for(int i=0;i<Math.min(size,data.size());i++)if(!data.get(i).isBlank())out[i]=ItemStack.deserializeBytes(Base64.getDecoder().decode(data.get(i)));return out;}
    private ItemStack[] cloneItems(ItemStack[] a){ItemStack[] out=new ItemStack[a.length];for(int i=0;i<a.length;i++)out[i]=clone(a[i]);return out;}
    private ItemStack clone(ItemStack i){return i==null?null:i.clone();}
    private ItemStack metaItem(Material m,String text){if(m==null||!m.isItem()||m.isAir())m=Material.CHEST;ItemStack i=new ItemStack(m);ItemMeta meta=i.getItemMeta();if(meta==null){i=new ItemStack(Material.CHEST);meta=i.getItemMeta();}meta.displayName(plugin.mm(text));i.setItemMeta(meta);return i;}
    private void saveQuietly(){try{cfg.save(file);}catch(Exception e){plugin.getLogger().severe("Falha ao salvar catÃ¡logo universal de kits: "+e.getMessage());}}
    private void migrateLegacySmpCatalog(){ConfigurationSection old=cfg.getConfigurationSection("kits");if(old==null||old.getKeys(false).isEmpty()||cfg.contains("modes.smp.kits"))return;try{String backup="kits.yml.before-universal-"+System.currentTimeMillis()+".bak";Files.copy(file.toPath(),file.toPath().resolveSibling(backup),StandardCopyOption.COPY_ATTRIBUTES);for(String id:old.getKeys(false)){String source="kits."+id,target=path("smp","kits."+id);List<String> encoded=cfg.getStringList(source+".items");ItemStack[] storage=new ItemStack[36],armor=new ItemStack[4];int slot=0;for(String value:encoded){if(slot>=storage.length)break;try{ItemStack item=ItemStack.deserializeBytes(Base64.getDecoder().decode(value));if(item!=null&&!item.getType().isAir())storage[slot++]=item;}catch(Exception ignored){}}cfg.set(target+".name",cfg.getString(source+".name",id));cfg.set(target+".icon",cfg.getString(source+".icon","CHEST"));cfg.set(target+".display-name",cfg.getString(source+".display-name","<light_purple>"+id));cfg.set(target+".lore",cfg.getStringList(source+".lore"));cfg.set(target+".permission",cfg.getString(source+".permission","orbitsmp.kit."+id));cfg.set(target+".cooldown-seconds",cfg.getLong(source+".cooldown-seconds",86400));saveLayout(target,storage,armor,null);}plugin.getLogger().info("Kits legados do SMP migrados para modes.smp.kits; backup: "+backup);}catch(Exception ex){plugin.getLogger().severe("MigraÃ§Ã£o de kits nÃ£o aplicada; dados antigos preservados: "+ex.getMessage());}}
    private String duration(long ms){long s=Math.max(0,ms/1000);return s/3600+"h "+(s%3600)/60+"m";}
    private String strip(String title){return title.replaceAll("§[0-9a-fk-or]","");}
    private boolean usage(CommandSender s,String mode,String syntax){plugin.tell(s,"<red>Uso: /kits mode "+mode+" "+syntax);return true;}
    private void help(CommandSender s){plugin.tell(s,"<light_purple>/kits admin <yellow>Abre editor visual de modos e kits.");plugin.tell(s,"<light_purple>/kits admin help <yellow>Mostra esta ajuda.");plugin.tell(s,"<light_purple>/kits mode <modo> add <id> <yellow>Salva inventário e armadura atuais.");plugin.tell(s,"<light_purple>/kits mode <modo> edit <id> <yellow>Edita conteúdo do kit no menu.");plugin.tell(s,"<light_purple>/kits mode <modo> rename <id> <novo-id>");plugin.tell(s,"<light_purple>/kits mode <modo> icon <id> <mao|MATERIAL>");plugin.tell(s,"<light_purple>/kits mode <modo> displayname <id> <texto MiniMessage>");plugin.tell(s,"<light_purple>/kits mode <modo> list|remove|permission|cooldown|setdefault ...");}

    private record Kit(String id,Material icon,String displayName,List<String> lore,String permission,ItemStack[] storage,ItemStack[] armor,ItemStack offhand){}
    private record Selection(String mode,String kit,String match){}
    private static final class ViewHolder implements InventoryHolder{final String mode,kit;Inventory inventory;ViewHolder(String m,String k){mode=m;kit=k;}public Inventory getInventory(){return inventory;}}
    private static final class AdminHolder implements InventoryHolder{final String mode;final Map<Integer,String> choices=new HashMap<>();Inventory inventory;AdminHolder(String mode){this.mode=mode;}public Inventory getInventory(){return inventory;}}
    private static final class AppearanceHolder implements InventoryHolder{final String mode,kit;Inventory inventory;AppearanceHolder(String mode,String kit){this.mode=mode;this.kit=kit;}public Inventory getInventory(){return inventory;}}
    private record PendingAppearanceEdit(String mode,String kit,String field){}
    private record KitAdminContext(String mode,String kit){}
    private static final class KitEditContext{final String mode,kit;final ItemStack[] contents;KitEditContext(String mode,String kit,ItemStack[] contents){this.mode=mode;this.kit=kit;this.contents=contents;}}
    private static final class EditHolder implements InventoryHolder{final UUID owner;final String mode,kit;Inventory inventory;EditHolder(UUID o,String m,String k){owner=o;mode=m;kit=k;}public Inventory getInventory(){return inventory;}}
}
