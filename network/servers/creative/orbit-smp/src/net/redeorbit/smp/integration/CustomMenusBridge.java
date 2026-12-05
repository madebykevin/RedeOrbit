package net.redeorbit.smp.integration;

import net.redeorbit.smp.OrbitSMP;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Optional integration with CustomMenus, loaded without a hard plugin dependency. */
public final class CustomMenusBridge implements CommandExecutor {
    private static final String API_NAME = "net.redeorbit.custommenus.api.CustomMenusAPI";
    private static final String MENU_ID = "smp_orbit_smp_home";
    private final OrbitSMP plugin;
    private Object api;
    private Class<?> apiClass;
    private final Map<UUID,Map<String,String>> values=new ConcurrentHashMap<>();
    private BukkitTask refreshTask;

    public CustomMenusBridge(OrbitSMP plugin) {
        this.plugin = plugin;
        if (plugin.getCommand("smpmenu") != null) plugin.getCommand("smpmenu").setExecutor(this);
        Plugin menus = Bukkit.getPluginManager().getPlugin("CustomMenus");
        if (menus == null || !menus.isEnabled()) return;
        try {
            apiClass = Class.forName(API_NAME, true, menus.getClass().getClassLoader());
            api = Bukkit.getServicesManager().load(apiClass);
            if (api == null) { plugin.getLogger().warning("CustomMenus está ativo, mas API não foi registrada."); return; }
            call("registerAction","orbit.smp.open",(java.util.function.BiFunction<Player,String,Boolean>)this::openSystem);
            registerPlaceholders();
            if (!createHomeMenu()) plugin.getLogger().warning("Menu SMP não foi criado; o ID smp_orbit_smp_home já existe ou API recusou a configuração.");
        } catch (ReflectiveOperationException | RuntimeException ex) {
            plugin.getLogger().warning("Integração com CustomMenus indisponível: " + ex.getMessage());
            api = null;
        }
    }

    private void registerPlaceholders() throws ReflectiveOperationException {
        for(String key:List.of("balance","currency","souls","kills","deaths","streak","clan_name","clan_tag","clan_role","clan_members","clan_bank","homes_used","homes_limit"))
            call("registerPlaceholder","smp_"+key,(java.util.function.Function<Player,String>)p->key.equals("homes_limit")?Integer.toString(plugin.teleportModule().homeLimit(p)):values.getOrDefault(p.getUniqueId(),Map.of()).getOrDefault("smp_"+key,"-"));
        refreshTask=Bukkit.getScheduler().runTaskTimer(plugin,this::refreshValues,20L,40L);
    }
    private boolean openSystem(Player player,String system){if(!plugin.isSmpWorld(player.getWorld().getName())){plugin.tell(player,"<red>Este sistema só funciona nos mundos do SMP.");return true;}String command=switch(system.toLowerCase(java.util.Locale.ROOT)){case "market"->"market";case "ah","auctions"->"ah";case "clan","clans"->"clan";case "kits"->"kits";case "homes"->"homes";case "souls","profile"->"souls";case "top","rankings"->"top";case "daily"->"daily";default->null;};if(command==null){plugin.tell(player,"<red>Destino do menu inválido.");return true;}player.performCommand(command);return true;}
    private void refreshValues(){for(Player p:Bukkit.getOnlinePlayers()){if(!plugin.isSmpWorld(p.getWorld().getName()))continue;UUID id=plugin.accountId(p);if(id==null)continue;Map<String,String> row=values.computeIfAbsent(p.getUniqueId(),k->new ConcurrentHashMap<>());var economy=plugin.economyService();
        economy.balance(id,p.getName()).thenAccept(v->row.put("smp_balance",plugin.formatMoney(v)));
        economy.soulStats(id,p.getName()).thenAccept(s->{row.put("smp_souls",Long.toString(s.souls()));row.put("smp_kills",Long.toString(s.kills()));row.put("smp_deaths",Long.toString(s.deaths()));row.put("smp_streak",Long.toString(s.streak()));});
        economy.clanOf(id).thenAccept(c->{if(c==null){row.put("smp_clan_name","-");row.put("smp_clan_tag","-");row.put("smp_clan_role","-");row.put("smp_clan_bank",plugin.formatMoney(0));row.put("smp_clan_members","0");return;}row.put("smp_clan_name",c.clanName());row.put("smp_clan_tag",c.tag());row.put("smp_clan_role",c.role());row.put("smp_clan_bank",plugin.formatMoney(c.bankCents()));economy.clanByName(c.clanName()).thenAccept(clan->{if(clan!=null)row.put("smp_clan_members",Integer.toString(clan.members()));});});
        plugin.teleportModule().homesUsed(id).thenAccept(n->row.put("smp_homes_used",Integer.toString(n)));
    }}
    public void close(){if(refreshTask!=null)refreshTask.cancel();values.clear();}

    private boolean createHomeMenu() throws ReflectiveOperationException {
        if(Boolean.TRUE.equals(apiClass.getMethod("hasMenu",String.class).invoke(api,MENU_ID)))return true;
        if(!call("createMenu", MENU_ID, "<gradient:#8b35ff:#cf79ff><bold>ORBIT SMP</bold></gradient>", 3))return false;
        Object[][] items = {
            {10, "EMERALD", "<green>Mercado", List.of("<gray>Anúncios de jogadores", "<yellow>Clique para abrir"), "market"},
            {11, "GOLD_INGOT", "<gold>Casa de leilões", List.of("<gray>Negocie itens com jogadores", "<yellow>Clique para abrir"), "ah"},
            {12, "AMETHYST_SHARD", "<light_purple>Clãs", List.of("<gray>Gerencie seu grupo e alianças", "<yellow>Clique para abrir"), "clan"},
            {13, "CHEST", "<aqua>Kits", List.of("<gray>Veja e resgate seus kits", "<yellow>Clique para abrir"), "kits"},
            {14, "PLAYER_HEAD", "<white>Perfil", List.of("<gray>Consulte seu perfil e estatísticas", "<yellow>Clique para abrir"), "souls"},
            {15, "NETHER_STAR", "<light_purple>Rankings", List.of("<gray>Almas, moedas, clãs e sequência", "<yellow>Clique para abrir"), "top"},
            {16, "OAK_DOOR", "<yellow>Casas", List.of("<gray>Gerencie suas casas", "<yellow>Clique para abrir"), "homes"},
            {22, "CLOCK", "<gold>Recompensa diária", List.of("<gray>Resgate sua recompensa", "<yellow>Clique para abrir"), "daily"}
        };
        for (Object[] item : items) {
            int slot = (int)item[0];
            if (!call("setItem", MENU_ID, slot, item[1], 1, item[2], item[3])) return false;
            if (!call("addItemAction", MENU_ID, slot, "left", "CUSTOM", "orbit.smp.open|"+item[4])) return false;
        }
        return true;
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) { sender.sendMessage("Use esse comando dentro do jogo."); return true; }
        if (!plugin.isSmpWorld(player.getWorld().getName())) { plugin.tell(player, "<red>Este menu só está disponível nos mundos do SMP."); return true; }
        if (api == null) { plugin.tell(player, "<red>O menu do SMP não está disponível agora."); return true; }
        try {
            boolean opened = Boolean.TRUE.equals(apiClass.getMethod("openMenu", Player.class, String.class).invoke(api, player, MENU_ID));
            if (!opened) plugin.tell(player, "<red>Não foi possível abrir o menu do SMP.");
        } catch (ReflectiveOperationException ex) {
            plugin.getLogger().warning("Falha ao abrir menu SMP: " + ex.getMessage());
            plugin.tell(player, "<red>Não foi possível abrir o menu do SMP.");
        }
        return true;
    }

    private boolean call(String methodName, Object... args) throws ReflectiveOperationException {
        for (Method method : apiClass.getMethods()) {
            if (!method.getName().equals(methodName) || method.getParameterCount() != args.length) continue;
            return Boolean.TRUE.equals(method.invoke(api, args));
        }
        throw new NoSuchMethodException(methodName);
    }
}
