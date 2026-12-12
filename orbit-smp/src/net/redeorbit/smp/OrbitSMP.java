package net.redeorbit.smp;

import fr.xephi.authme.api.v3.AuthMeApi;
import fr.xephi.authme.api.v3.AuthMePlayer;
import net.redeorbit.smp.economy.EconomyService;
import net.redeorbit.smp.economy.EconomyStore;
import net.redeorbit.smp.economy.WalletModule;
import net.redeorbit.smp.teleport.TeleportModule;
import net.redeorbit.smp.market.MarketModule;
import net.redeorbit.smp.market.AuctionModule;
import net.redeorbit.smp.clan.ClanModule;
import net.redeorbit.smp.souls.SoulModule;
import net.redeorbit.smp.kits.KitModule;
import net.redeorbit.smp.trade.TradeModule;
import net.redeorbit.smp.daily.DailyRewardModule;
import net.redeorbit.smp.integration.SmpPlaceholderExpansion;
import net.redeorbit.smp.ranking.RankingModule;
import net.redeorbit.smp.ranking.PlaytimeModule;
import net.redeorbit.smp.integration.CustomMenusBridge;
import net.redeorbit.smp.integration.OrbitMenuApi;
import net.redeorbit.smp.world.WorldRuleModule;
import net.redeorbit.smp.quest.QuestModule;
import net.redeorbit.smp.bounty.BountyModule;
import net.redeorbit.smp.events.OrbitBoosts;
import net.redeorbit.smp.raid.DragonRaidModule;
import net.redeorbit.smp.spawners.SpawnerModule;
import net.redeorbit.admin.EthersService;
import net.luckperms.api.LuckPermsProvider;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.math.*;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.CompletionException;

public final class OrbitSMP extends JavaPlugin implements CommandExecutor, TabCompleter {
    private final MiniMessage mini = MiniMessage.miniMessage();
    private final DateTimeFormatter timeFormat = DateTimeFormatter.ofPattern("dd/MM HH:mm").withZone(ZoneId.of("America/Sao_Paulo"));
    private AuthMeApi authMe;
    private EconomyStore economy;
    private AccountBindings bindings;
    private EthersService ethers;
    private WalletModule wallet;
    private TeleportModule teleports;
    private MarketModule market;
    private AuctionModule auctions;
    private ClanModule clans;
    private SoulModule souls;
    private KitModule kits;
    private TradeModule trades;
    private DailyRewardModule dailyRewards;
    private RankingModule rankings;
    private PlaytimeModule playtime;
    private DailyDigestModule dailyDigest;
    private CustomMenusBridge menusBridge;
    private OrbitMenuApi customMenus;
    private WorldRuleModule worldRules;
    private QuestModule quests;
    private BountyModule bounties;
    private OrbitBoosts orbitBoosts;
    private DragonRaidModule dragonRaids;
    private SpawnerModule spawners;
    private SmpPlaceholderExpansion placeholders;
    private Set<String> worlds;
    private long maxTransfer;
    private int historyPageSize, topPageSize;

    @Override public void onEnable() {
        saveDefaultConfig();
        if (Bukkit.getPluginManager().isPluginEnabled("LuckPerms")) {
            Bukkit.getScheduler().runTask(this, () -> {
                for (String permission : List.of(
                        "orbitsmp.economy.use", "orbitsmp.ranking.use", "orbitsmp.menu.use",
                        "orbitsmp.teleport.use", "orbitsmp.market.use", "orbitsmp.auction.use",
                        "orbitsmp.clan.use", "orbitsmp.souls.use", "orbitsmp.kit.use",
                        "orbitsmp.trade.use", "orbitsmp.daily.use", "orbitsmp.quests.use",
                        "orbitsmp.events.use")) {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                            "lp group default permission set " + permission + " true");
                }
            });
        }
        if (Bukkit.getPluginManager().getPlugin("AuthMe") == null) {
            getLogger().severe("AuthMe ausente; economia desativada para proteger identidade das contas.");
            Bukkit.getPluginManager().disablePlugin(this); return;
        }
        authMe = AuthMeApi.getInstance();
        customMenus = new OrbitMenuApi(this);
        worlds = new HashSet<>();
        for (String world : getConfig().getStringList("worlds")) worlds.add(world.toLowerCase(Locale.ROOT));
        long initial = cents(getConfig().getString("economy.starting-balance", "0.00"));
        maxTransfer = cents(getConfig().getString("economy.max-transfer", "1000000000.00"));
        historyPageSize = Math.max(1, Math.min(50, getConfig().getInt("economy.history-page-size",10)));
        topPageSize = Math.max(1, Math.min(50, getConfig().getInt("economy.leaderboard-page-size",10)));
        bindings = new AccountBindings(new java.io.File(getDataFolder(), "identidades.yml"));
        try { economy = new EconomyStore(new java.io.File(getDataFolder(), "economy.db"), initial); }
        catch (Exception e) { getLogger().severe("Não foi possível iniciar economia SQLite: " + e.getMessage()); Bukkit.getPluginManager().disablePlugin(this); return; }
        Bukkit.getServicesManager().register(EconomyService.class, economy, this, ServicePriority.Normal);
        ethers = Bukkit.getServicesManager().load(EthersService.class);
        if (ethers == null) { getLogger().severe("EthersService ausente; economia compartilhada desativada."); Bukkit.getPluginManager().disablePlugin(this); return; }
        try { wallet = new WalletModule(this, economy); }
        catch (Exception e) { getLogger().warning("Carteira indisponível: " + e.getMessage()); }
        for (String command : List.of("money","balance","pay","baltop","carteira","smp")) Objects.requireNonNull(getCommand(command)).setExecutor(this);
        try { teleports = new TeleportModule(this); }
        catch (Exception e) { getLogger().severe("Não foi possível iniciar teletransportes SMP: " + e.getMessage()); Bukkit.getPluginManager().disablePlugin(this); return; }
        try { market = new MarketModule(this, economy); }
        catch (Exception e) { getLogger().severe("Falha ao iniciar mercado SMP: " + e.getMessage()); Bukkit.getPluginManager().disablePlugin(this); return; }
        try { auctions = new AuctionModule(this, economy); }
        catch (Exception e) { getLogger().severe("Falha ao iniciar casa de leilões SMP: " + e.getMessage()); Bukkit.getPluginManager().disablePlugin(this); return; }
        try { clans = new ClanModule(this, economy); }
        catch (Exception e) { getLogger().severe("Falha ao iniciar sistema de clãs SMP: " + e.getMessage()); Bukkit.getPluginManager().disablePlugin(this); return; }
        try { souls = new SoulModule(this, economy); }
        catch (Exception e) { getLogger().severe("Falha ao iniciar sistema de almas SMP: " + e.getMessage()); Bukkit.getPluginManager().disablePlugin(this); return; }
        try { kits = new KitModule(this, economy); }
        catch (Exception e) { getLogger().severe("Falha ao iniciar sistema de kits SMP: " + e.getMessage()); Bukkit.getPluginManager().disablePlugin(this); return; }
        try { trades = new TradeModule(this, economy); }
        catch (Exception e) { getLogger().severe("Falha ao iniciar sistema de trocas SMP: " + e.getMessage()); Bukkit.getPluginManager().disablePlugin(this); return; }
        try { dailyRewards = new DailyRewardModule(this, economy); }
        catch (Exception e) { getLogger().severe("Falha ao iniciar recompensas diárias SMP: " + e.getMessage()); Bukkit.getPluginManager().disablePlugin(this); return; }
        try { rankings = new RankingModule(this, economy); }
        catch (Exception e) { getLogger().severe("Falha ao iniciar rankings SMP: " + e.getMessage()); Bukkit.getPluginManager().disablePlugin(this); return; }
        menusBridge = new CustomMenusBridge(this);
        try { spawners = new SpawnerModule(this); }
        catch (Exception e) { getLogger().severe("Falha ao iniciar Spawners Evolutivos: " + e.getMessage()); Bukkit.getPluginManager().disablePlugin(this); return; }
        worldRules = new WorldRuleModule(this);
        playtime = new PlaytimeModule(this, economy);
        dailyDigest = new DailyDigestModule(this,economy);
        try { quests = new QuestModule(this,economy); }
        catch (Exception e) { getLogger().severe("Falha ao iniciar missões SMP: " + e.getMessage()); Bukkit.getPluginManager().disablePlugin(this); return; }
        try { bounties = new BountyModule(this,economy); }
        catch (Exception e) { getLogger().severe("Falha ao iniciar Orbit Bounty Hunt: " + e.getMessage()); Bukkit.getPluginManager().disablePlugin(this); return; }
        try { orbitBoosts = new OrbitBoosts(this); }
        catch (Exception e) { getLogger().severe("Falha ao iniciar agenda e boosts SMP: " + e.getMessage()); Bukkit.getPluginManager().disablePlugin(this); return; }
        try { dragonRaids = new DragonRaidModule(this); }
        catch (Exception e) { getLogger().severe("Falha ao iniciar raids do End: " + e.getMessage()); }
        if(Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")){placeholders=new SmpPlaceholderExpansion(this,economy,wallet);placeholders.start();}
        SmpTabCompleter tabCompleter=new SmpTabCompleter(this);
        getDescription().getCommands().keySet().forEach(name->{PluginCommand registered=getCommand(name);if(registered!=null)registered.setTabCompleter(tabCompleter);});
        if(getCommand("missoes")!=null&&quests!=null)getCommand("missoes").setTabCompleter(quests);
        if(getCommand("bounty")!=null&&bounties!=null)getCommand("bounty").setTabCompleter(bounties);
        getLogger().info("OrbitSMP ativo. Economia limitada aos mundos SMP configurados: " + worlds);
    }

    @Override public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args){return List.of();}

    @Override public void onDisable() {
        if(spawners!=null)spawners.close();
        if(placeholders!=null)placeholders.close();
        if(menusBridge!=null)menusBridge.close();
        if(quests!=null)quests.close();
        if(bounties!=null)bounties.close();
        if(orbitBoosts!=null)orbitBoosts.close();
        if(dragonRaids!=null)dragonRaids.close();
        if(wallet!=null)wallet.close();
        Bukkit.getServicesManager().unregisterAll(this);
        if (auctions != null) auctions.close();
        if (trades != null) trades.close();
        if (teleports != null) teleports.close();
        if (playtime != null) playtime.close();
        if (economy != null) economy.close();
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if(command.getName().equalsIgnoreCase("smp")){ if(args.length==0&&sender instanceof Player player){Bukkit.dispatchCommand(player,"jogar smp");return true;}if(args.length==0||args[0].equalsIgnoreCase("help")||args[0].equalsIgnoreCase("ajuda")){smpHelp(sender);return true;}adminCommand(sender,args); return true; }
        if (!(sender instanceof Player player)) { sender.sendMessage("Este comando deve ser usado dentro do jogo."); return true; }
        if (!getConfig().getBoolean("economy.enabled",true)) { tell(player,"<red>A economia do SMP está desativada."); return true; }
        if (!worlds.contains(player.getWorld().getName().toLowerCase(Locale.ROOT))) { tell(player,"<red>Este comando só funciona no modo SMP."); return true; }
        Account account = account(player);
        if (account == null) { tell(player,"<red>Entre com sua conta antes de usar a economia."); return true; }
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "money" -> money(player, account, args);
            case "balance" -> balance(player, account, args);
            case "pay" -> pay(player, account, args);
            case "baltop" -> top(player, args);
            case "carteira" -> { if (wallet == null) tell(player,"<red>Carteira indisponível. Confira o log do OrbitSMP."); else wallet.handleCommand(player,args); }
            default -> tell(player,"<red>Comando de economia desconhecido.");
        }
        return true;
    }

    private void adminCommand(CommandSender sender,String[] args){
        String area=args.length==0?"":switch(args[0].toLowerCase(Locale.ROOT)){case "economy"->"economy";case "mundo"->"mundo";case "world"->"world";case "kit"->"kit";case "daily"->"daily";default->"";};
        if(!sender.hasPermission("orbitsmp.admin")&&(area.isEmpty()||!sender.hasPermission("orbitsmp.admin."+area))){tell(sender,"<red>Você não tem permissão para administrar esta área do SMP.");return;}
        if(sender instanceof Player && (Bukkit.getPluginManager().getPlugin("LuckPerms")==null||Bukkit.getPluginManager().getPlugin("OrbitAdmin")==null)){
            tell(sender,"<red>Administração do SMP indisponível sem LuckPerms e OrbitAdmin ativos.");return;
        }
        if(args[0].equalsIgnoreCase("world")||args[0].equalsIgnoreCase("mundo")){worldRuleCommand(sender,args);return;}
        if(args[0].equalsIgnoreCase("kit")){if(kits.handleUniversalAdmin(sender,Arrays.copyOfRange(args,1,args.length)))return;kits.handleAdmin(sender,args);return;}
        if(args[0].equalsIgnoreCase("daily")){dailyRewards.handleAdmin(sender,args);return;}
        if(!args[0].equalsIgnoreCase("economy")){tell(sender,"<light_purple>Uso: /smp help | economy | mundo | kit | daily");return;}
        if(args.length<3){tell(sender,"<light_purple>Uso: /smp economy <balance|set|add|remove> <jogador> [valor]");return;}
        String action=args[1].toLowerCase(Locale.ROOT); Player target=Bukkit.getPlayerExact(args[2]);
        if(target==null||!isSmpWorld(target.getWorld().getName())){tell(sender,"<red>Jogador precisa estar online, autenticado e em um mundo SMP.");return;}
        Account account=account(target); if(account==null){tell(sender,"<red>Conta do jogador não está autenticada.");return;}
        if(action.equals("balance")){
            if(args.length!=3){tell(sender,"<red>Uso: /smp economy balance <jogador>");return;}
            economy.balance(account.id,account.name).whenComplete((value,error)->respond(sender,()->{if(error!=null)failure(sender,error);else tell(sender,"<gray>Saldo de <white>"+account.name+"<gray>: <light_purple>"+money(value));}));return;
        }
        if(!Set.of("set","add","remove").contains(action)||args.length!=4){tell(sender,"<red>Uso: /smp economy <balance|set|add|remove> <jogador> [valor]");return;}
        long value;try{value=cents(args[3]);}catch(Exception ex){tell(sender,"<red>Valor inválido. Use até 2 casas decimais.");return;}
        if(value<0||value>maxTransfer||(!action.equals("set")&&value==0)){tell(sender,"<red>Valor fora do limite permitido.");return;}
        String reason="Admin "+sender.getName()+" ("+action+")";
        if(action.equals("set")) economy.setBalance(account.id,account.name,value,reason).whenComplete((balance,error)->respond(sender,()->adminResult(sender,account,balance,error)));
        else {long delta=action.equals("add")?value:-value; economy.adjust(account.id,account.name,delta,reason).whenComplete((result,error)->respond(sender,()->{
            if(error!=null){failure(sender,error);return;}if(!result.applied()){tell(sender,"<red>Saldo insuficiente para remover esse valor.");return;}adminResult(sender,account,result.balance(),null);
        }));}
    }

    private record SmpHelpEntry(String command,String permission){}
    private void smpHelp(CommandSender sender){
        sender.sendMessage(mini.deserialize("<dark_purple><bold>REDE ORBIT <gray>• <light_purple>Ajuda do SMP"));
        sender.sendMessage(mini.deserialize("<gray>• <white>/smp help <gray>— mostrar esta lista"));
        sendSmpHelpCategory(sender,"Clãs",List.of(
                new SmpHelpEntry("/clan — menu e informações","orbitsmp.clan.use"),
                new SmpHelpEntry("/clan create <nome> [tag] — criar clã","orbitsmp.clan.use"),
                new SmpHelpEntry("/clan invite <jogador> — convidar","orbitsmp.clan.use"),
                new SmpHelpEntry("/clan join [clã] — aceitar convite","orbitsmp.clan.use"),
                new SmpHelpEntry("/clan deny — recusar convite","orbitsmp.clan.use"),
                new SmpHelpEntry("/clan membros — ver integrantes","orbitsmp.clan.use"),
                new SmpHelpEntry("/clan info [clã] — ver informações","orbitsmp.clan.use"),
                new SmpHelpEntry("/clan sair — sair do clã","orbitsmp.clan.use"),
                new SmpHelpEntry("/clan base — ir à base do clã","orbitsmp.clan.use"),
                new SmpHelpEntry("/clan banco — abrir banco do clã","orbitsmp.clan.use"),
                new SmpHelpEntry("/clan depositar | sacar <valor> — movimentar banco","orbitsmp.clan.use"),
                new SmpHelpEntry("/clan aliados | rivais — ver relações","orbitsmp.clan.use"),
                new SmpHelpEntry("/clan top — ranking de clãs","orbitsmp.clan.use"),
                new SmpHelpEntry("/clan chat — alternar chat do clã","orbitsmp.clan.use")));
        sendClanLeadershipHelp(sender);
        sendSmpHelpCategory(sender,"Economia",List.of(
                new SmpHelpEntry("/money — saldo e histórico","orbitsmp.economy.use"),
                new SmpHelpEntry("/balance [jogador] — consultar saldo","orbitsmp.economy.use"),
                new SmpHelpEntry("/pay <jogador> <valor> — transferir moedas","orbitsmp.economy.use"),
                new SmpHelpEntry("/carteira — ver saldos e transferir moedas","orbitsmp.economy.use"),
                new SmpHelpEntry("/baltop [página] — ranking de saldo","orbitsmp.economy.use")));
        sendSmpHelpCategory(sender,"Menus e rankings",List.of(
                new SmpHelpEntry("/smpmenu — abrir menu do SMP","orbitsmp.menu.use"),
                new SmpHelpEntry("/top <tipo> [página] — rankings do SMP","orbitsmp.ranking.use"),
                new SmpHelpEntry("/ranking <tipo> [página] — rankings do SMP","orbitsmp.ranking.use")));
        sendSmpHelpCategory(sender,"Mercado e trocas",List.of(
                new SmpHelpEntry("/loja (/shop) — loja fixa: comprar e vender itens","orbitsmp.market.use"),
                new SmpHelpEntry("/comprar (/buy) <item> [quantidade] — comprar na loja","orbitsmp.market.use"),
                new SmpHelpEntry("/vender (/sell) mão|tudo — vender itens aceitos","orbitsmp.market.use"),
                new SmpHelpEntry("/market — mercado entre jogadores","orbitsmp.market.use"),
                new SmpHelpEntry("/ah — leilões","orbitsmp.auction.use"),
                new SmpHelpEntry("/trade <jogador> — trocar itens","orbitsmp.trade.use")));
        sendSmpHelpCategory(sender,"Teleporte e casas",List.of(
                new SmpHelpEntry("/inicio — voltar ao spawn do SMP","orbitsmp.teleport.use"),
                new SmpHelpEntry("/rtp — teleporte aleatório","orbitsmp.teleport.use"),
                new SmpHelpEntry("/sethome <nome> — salvar casa","orbitsmp.teleport.use"),
                new SmpHelpEntry("/home <nome> — ir para casa","orbitsmp.teleport.use"),
                new SmpHelpEntry("/homes — listar casas","orbitsmp.teleport.use"),
                new SmpHelpEntry("/delhome <nome> — apagar casa","orbitsmp.teleport.use"),
                new SmpHelpEntry("/tpa <jogador> — pedir teleporte","orbitsmp.teleport.use"),
                new SmpHelpEntry("/tpahere <jogador> — chamar jogador","orbitsmp.teleport.use"),
                new SmpHelpEntry("/tpaccept | /tpdeny — responder pedido","orbitsmp.teleport.use"),
                new SmpHelpEntry("/tpacancel | /tpauto — gerenciar pedidos","orbitsmp.teleport.use")));
        sendSmpHelpCategory(sender,"Combate, kits e progresso",List.of(
                new SmpHelpEntry("/souls — consultar almas","orbitsmp.souls.use"),
                new SmpHelpEntry("/soulstop — ranking de almas","orbitsmp.souls.use"),
                new SmpHelpEntry("/kits — listar kits","orbitsmp.kit.use"),
                new SmpHelpEntry("/kit <nome> — resgatar ou ver kit","orbitsmp.kit.use"),
                new SmpHelpEntry("/daily — recompensa diária","orbitsmp.daily.use")));
        sendSmpHelpCategory(sender,"Administração",List.of(
                new SmpHelpEntry("/smp economy <balance|set|add|remove> ...","orbitsmp.admin.economy"),
                new SmpHelpEntry("/smp mundo <mundo> <regra> <on|off>","orbitsmp.admin.mundo"),
                new SmpHelpEntry("/smp kit ... — administrar kits","orbitsmp.admin.kit"),
                new SmpHelpEntry("/smp daily ... — administrar recompensas","orbitsmp.admin.daily"),
                new SmpHelpEntry("/loja reload — recarregar catálogo da loja","orbitsmp.admin.market")));
        sendSmpHelpCategory(sender,"Configuração do modo",List.of(
                new SmpHelpEntry("/setspawn — definir spawn do SMP","orbitsmp.teleport.manage"),
                new SmpHelpEntry("/setrtp — definir centro do RTP","orbitsmp.teleport.manage")));
        sender.sendMessage(mini.deserialize("<gray>Comandos exibidos conforme suas permissões."));
    }
    private void sendClanLeadershipHelp(CommandSender sender){
        if(!(sender instanceof Player player)||!sender.hasPermission("orbitsmp.clan.use"))return;
        Account account=account(player);if(account==null)return;
        economy.clanOf(account.id).whenComplete((clan,error)->respond(sender,()->{
            if(error!=null||clan==null)return;
            if(Set.of("LEADER","COLEADER").contains(clan.role()))sendSmpHelpCategory(sender,"Clã • liderança",List.of(
                    new SmpHelpEntry("/clan cargo <jogador> <cargo> — alterar cargo","orbitsmp.clan.use"),
                    new SmpHelpEntry("/clan expulsar <jogador> — remover integrante","orbitsmp.clan.use"),
                    new SmpHelpEntry("/clan tag <texto> — alterar tag","orbitsmp.clan.use"),
                    new SmpHelpEntry("/clan desc <texto> — alterar descrição","orbitsmp.clan.use"),
                    new SmpHelpEntry("/clan sethome | delhome — configurar base","orbitsmp.clan.use"),
                    new SmpHelpEntry("/clan alianca <clã> — gerenciar aliança","orbitsmp.clan.use"),
                    new SmpHelpEntry("/clan rival <clã> — marcar rivalidade","orbitsmp.clan.use")));
            if("LEADER".equals(clan.role()))sendSmpHelpCategory(sender,"Clã • líder",List.of(
                    new SmpHelpEntry("/clan transferir <jogador> — transferir liderança","orbitsmp.clan.use"),
                    new SmpHelpEntry("/clan dissolver — encerrar clã","orbitsmp.clan.use")));
        }));
    }
    private void sendSmpHelpCategory(CommandSender sender,String title,List<SmpHelpEntry> entries){
        List<String> visible=new ArrayList<>();for(SmpHelpEntry entry:entries)if(sender.hasPermission(entry.permission()))visible.add(entry.command());
        if(visible.isEmpty())return;sender.sendMessage(mini.deserialize("<light_purple><bold>✦ "+title));for(String line:visible)sender.sendMessage(mini.deserialize("<gray>• <white>"+line));
    }

    private void worldRuleCommand(CommandSender sender,String[] args){
        if(args.length==2&&args[1].equalsIgnoreCase("listar")){tell(sender,"<light_purple>Mundos SMP configurados: <white>"+String.join(", ",worlds));return;}
        if(args.length!=4){tell(sender,"<light_purple>Uso: /smp mundo <mundo> <pvp|rtp|homes|market|kits|explosoes|construcao> <on|off>");return;}
        String world=args[1].toLowerCase(Locale.ROOT),rule=switch(args[2].toLowerCase(Locale.ROOT)){case "pvp"->"pvp";case "rtp"->"rtp";case "homes","casa"->"homes";case "market","mercado"->"market";case "kits","kit"->"kits";case "explosoes","explosions"->"explosions";case "construcao","construção","build"->"build";default->null;};
        String raw=args[3];
        if(rule==null||!worlds.contains(world)||(!raw.equalsIgnoreCase("on")&&!raw.equalsIgnoreCase("off"))){tell(sender,"<red>Mundo ou regra inválida. Use um mundo listado e on/off.");return;}
        getConfig().set("world-rules."+world+"."+rule,raw.equalsIgnoreCase("on"));
        try{saveConfig();tell(sender,"<green>Regra <white>"+rule+"<green> no mundo <white>"+world+"<green>: "+(raw.equalsIgnoreCase("on")?"<green>ativada":"<red>desativada")+"<green>.");}
        catch(Exception e){tell(sender,"<red>Falha ao salvar regra do mundo.");getLogger().warning("Falha ao salvar regra SMP: "+e.getMessage());}
    }

    private void adminResult(CommandSender sender,Account account,Long balance,Throwable error){if(error!=null)failure(sender,error);else tell(sender,"<green>Saldo de <white>"+account.name+" <green>atualizado: <light_purple>"+money(balance));}

    private void money(Player p, Account a, String[] args) {
        if (args.length > 0 && (args[0].equalsIgnoreCase("history") || args[0].equalsIgnoreCase("historico") || args[0].equalsIgnoreCase("histórico"))) { history(p,a); return; }
        if (args.length > 0 && !args[0].equalsIgnoreCase("help") && !args[0].equalsIgnoreCase("ajuda")) { tell(p,"<red>Uso: /money [history|help]"); return; }
        if (args.length > 0) { help(p); return; }
        economy.balance(a.id,a.name).whenComplete((value,error)->run(p,()->{ if(error!=null){failure(p,error);return;} tell(p,"<gray>Seu saldo: <light_purple>"+money(value)); }));
    }

    private void balance(Player p, Account self, String[] args) {
        if(args.length==0){ economy.balance(self.id,self.name).whenComplete((v,e)->run(p,()->{if(e!=null)failure(p,e);else tell(p,"<gray>Seu saldo: <light_purple>"+money(v));})); return; }
        if(args.length!=1){tell(p,"<red>Uso: /balance [jogador]");return;}
        if(!p.hasPermission("orbitsmp.economy.view-others")){tell(p,"<red>Você não tem permissão para consultar saldo alheio.");return;}
        Player target=Bukkit.getPlayerExact(args[0]); Account other=target==null?null:account(target);
        if(other==null){tell(p,"<red>Jogador não encontrado ou não autenticado.");return;}
        economy.balance(other.id,other.name).whenComplete((v,e)->run(p,()->{if(e!=null)failure(p,e);else tell(p,"<gray>Saldo de <white>"+other.name+"<gray>: <light_purple>"+money(v));}));
    }

    private void pay(Player p, Account from, String[] args) {
        if(args.length!=2){tell(p,"<red>Uso: /pay <jogador> <valor>");return;}
        Player target=Bukkit.getPlayerExact(args[0]); Account to=target==null||!isSmpWorld(target.getWorld().getName())?null:account(target);
        if(to==null){tell(p,"<red>O destinatário precisa estar online e autenticado no SMP.");return;}
        if(from.id.equals(to.id)){tell(p,"<red>Você não pode transferir moedas para si mesmo.");return;}
        long value;
        try { value=cents(args[1]); } catch(Exception ex){tell(p,"<red>Valor inválido. Use um valor positivo com até 2 casas decimais.");return;}
        if(value<=0 || value>maxTransfer){tell(p,"<red>O valor deve ser maior que zero e respeitar o limite de <white>"+money(maxTransfer)+"<red>.");return;}
        economy.transfer(from.id,from.name,to.id,to.name,value).whenComplete((ok,error)->run(p,()->{
            if(error!=null){failure(p,error);return;} if(!ok){tell(p,"<red>Saldo insuficiente.");return;}
            if(quests!=null)quests.recordPay(p,value);
            tell(p,"<green>Você enviou <white>"+money(value)+" <green>para <white>"+to.name+"<green>.");
            if(target.isOnline()) tell(target,"<green>Você recebeu <white>"+money(value)+" <green>de <white>"+from.name+"<green>.");
        }));
    }

    private void history(Player p, Account a) {
        economy.history(a.id,historyPageSize).whenComplete((rows,error)->run(p,()->{
            if(error!=null){failure(p,error);return;} tell(p,"<light_purple><bold>Histórico da economia");
            if(rows.isEmpty()){tell(p,"<gray>Nenhuma movimentação registrada.");return;}
            for(EconomyService.Entry row:rows){ String sign=row.cents()>=0?"<green>+":"<red>"; tell(p,sign+money(Math.abs(row.cents()))+" <gray>· "+row.type()+" · "+row.otherName()+" · "+timeFormat.format(Instant.ofEpochMilli(row.createdAt()))); }
        }));
    }

    private void top(Player p,String[] args){
        int page=1; try{if(args.length>1)throw new NumberFormatException(); if(args.length==1)page=Math.max(1,Integer.parseInt(args[0]));}catch(NumberFormatException ex){tell(p,"<red>Uso: /baltop [página]");return;}
        final int currentPage=page; int offset=(currentPage-1)*topPageSize;
        economy.top(topPageSize,offset).whenComplete((rows,error)->run(p,()->{if(error!=null){failure(p,error);return;} tell(p,"<light_purple><bold>Maiores saldos · página "+currentPage);
            if(rows.isEmpty()){tell(p,"<gray>Nenhum saldo nesta página.");return;} int rank=offset+1; for(EconomyService.Rank row:rows) tell(p,"<dark_gray>"+rank+++". <white>"+row.name()+" <gray>· <light_purple>"+money(row.cents()));}));
    }

    private Account account(Player player) {
        try {
            if(!authMe.isAuthenticated(player)) return null;
            Optional<AuthMePlayer> info=authMe.getPlayerInfo(player.getName());
            if(info.isEmpty()) return null;
            AuthMePlayer auth=info.get();
            UUID id=bindings.bind(auth.getName(),AccountIdentity.resolve(auth.getUuid(),auth.getName(),auth.getRegistrationDate()));
            return new Account(id,auth.getName());
        } catch(Exception ex){getLogger().warning("Falha ao validar identidade AuthMe para "+player.getName()+": "+ex.getMessage());return null;}
    }

    public UUID accountId(Player player){Account account=account(player);return account==null?null:account.id;}
    public long maxTransferCents(){return maxTransfer;}
    public boolean isSmpWorld(String name){return worlds.contains(name.toLowerCase(Locale.ROOT));}
    public boolean worldRule(String world,String rule,boolean defaultValue){return getConfig().getBoolean("world-rules."+world.toLowerCase(Locale.ROOT)+"."+rule,defaultValue);}
    public Component prefix(){return mini.deserialize(getConfig().getString("messages.prefix",""));}
    public Component mm(String text){return mini.deserialize(text);}
    public String formatMoney(long cents){return compactMoney(cents);}
    public EthersService ethers(){return ethers;}
    public String formatMoneyExact(long cents){return money(cents);}
    public String formatTabMoney(long cents){return compactAmount(cents);}
    public TeleportModule teleportModule(){return teleports;}
    public OrbitMenuApi customMenus(){return customMenus;}
    public EconomyService economyService(){return economy;}
    public QuestModule questModule(){return quests;}
    public OrbitBoosts orbitBoosts(){return orbitBoosts;}
    public boolean claimUniversalKit(Player player,String namespacedKit,String permission,long cooldownSeconds,List<org.bukkit.inventory.ItemStack> items){return kits!=null&&kits.claimUniversalKit(player,namespacedKit,permission,cooldownSeconds,items);}
    public boolean deliverUniversalPending(Player player,String mode){return kits!=null&&kits.deliverUniversalPending(player,mode);}
    public boolean openSmpMenu(Player player,String menuId){return customMenus!=null&&customMenus.available()&&customMenus.open(player,menuId);}
    public void claimSmpMail(Player player){if(auctions!=null)auctions.claimSmpMail(player);}
    public boolean isAdminModeActive(Player player){
        if(!Bukkit.getPluginManager().isPluginEnabled("OrbitAdmin")||!Bukkit.getPluginManager().isPluginEnabled("LuckPerms"))return false;
        try{
            var user=LuckPermsProvider.get().getPlayerAdapter(Player.class).getUser(player);
            Set<String> staff=Set.of("dono","gerente","admin","mod","suporte");
            boolean eligible=player.isOp()||user.getInheritedGroups(user.getQueryOptions()).stream().map(g->g.getName().toLowerCase(Locale.ROOT)).anyMatch(staff::contains);
            return eligible&&!user.getQueryOptions().context().contains("orbit-admin-mode","off");
        }
        catch(Exception e){getLogger().warning("Não foi possível verificar Admin Mode para "+player.getName()+"; estatísticas PvP bloqueadas por segurança.");return true;}
    }

    private void help(Player p){ tell(p,"<light_purple><bold>Economia do Orbit SMP");tell(p,"<gray>/money <dark_gray>ou <gray>/saldo <dark_gray>— consultar moedas");tell(p,"<gray>/pagar <jogador> <valor> <dark_gray>— transferir moedas");tell(p,"<gray>/money history <dark_gray>— ver movimentações");tell(p,"<gray>/ricos [página] <dark_gray>— ranking de saldos"); }
    private void failure(CommandSender p,Throwable error){Throwable cause=error instanceof CompletionException&&error.getCause()!=null?error.getCause():error;getLogger().severe("Falha na economia: "+cause.getMessage());tell(p,"<red>Não foi possível concluir a operação. Tente novamente.");}
    private void run(Player p,Runnable task){if(!isEnabled())return;Bukkit.getScheduler().runTask(this,()->{if(p.isOnline())task.run();});}
    private void respond(CommandSender sender,Runnable task){if(!isEnabled())return;Bukkit.getScheduler().runTask(this,task);}
    public void tell(CommandSender sender,String text){sender.sendMessage(mini.deserialize(getConfig().getString("messages.prefix","")+text));}
    public void announce(String... lines){announceTo(null,Arrays.stream(lines).map(mini::deserialize).toArray(Component[]::new));}
    public void announceSmp(String... lines){announceTo(Boolean.TRUE,Arrays.stream(lines).map(mini::deserialize).toArray(Component[]::new));}
    public void announce(Component... lines){announceTo(null,lines);}
    public void announceSmp(Component... lines){announceTo(Boolean.TRUE,lines);}
    private void announceTo(Boolean smpOnly,Component... lines){
        Component header=mini.deserialize("<gradient:#8b35ff:#cf79ff><bold>✦ REDE ORBIT SMP ✦</bold></gradient>");
        Component divider=mini.deserialize("<dark_purple>✦ ━━━━━━━━━━━━━━━━━━━━━━━━━━━ ✦</dark_purple>");
        Component message=Component.text("\n\n")
                .append(centerAnnouncementLine(header)).append(Component.text("\n"))
                .append(centerAnnouncementLine(divider));
        if(lines!=null)for(Component line:lines)if(line!=null)message=message.append(Component.text("\n")).append(centerAnnouncementLine(line));
        message=message.append(Component.text("\n\n"));
        for(Player player:Bukkit.getOnlinePlayers())if(smpOnly==null||isSmpWorld(player.getWorld().getName()))player.sendMessage(message);
        getServer().getConsoleSender().sendMessage(PlainTextComponentSerializer.plainText().serialize(message).replace('\n',' '));
    }
    private Component centerAnnouncementLine(Component line){
        String plain=PlainTextComponentSerializer.plainText().serialize(line);
        int width=plain.codePoints().map(OrbitSMP::defaultChatGlyphWidth).sum();
        int spaces=Math.max(0,(320-width)/8);
        return Component.text(" ".repeat(spaces)).append(line);
    }
    private static int defaultChatGlyphWidth(int codePoint){
        if(codePoint==' ')return 4;
        if("ilI!|.,:;'`".indexOf(codePoint)>=0)return 2;
        if("()[]{}ftjr".indexOf(codePoint)>=0)return 4;
        if(codePoint>0x2fff)return 8;
        return 6;
    }
    private String money(long cents){
        Locale locale=Locale.forLanguageTag(getConfig().getString("economy.number-locale","pt-BR"));
        DecimalFormat amount=new DecimalFormat(getConfig().getString("economy.number-format","#,##0.00"),DecimalFormatSymbols.getInstance(locale));
        String currency=getConfig().getString("economy.currency-display","name").equalsIgnoreCase("symbol")?getConfig().getString("economy.currency-symbol","M$"):currencyName(cents);
        return getConfig().getString("economy.currency-format","%amount% %currency%").replace("%amount%",amount.format(BigDecimal.valueOf(cents,2))).replace("%currency%",currency);
    }
    private String compactMoney(long cents){
        String amount=compactAmount(cents);
        String currency=getConfig().getString("economy.currency-display","name").equalsIgnoreCase("symbol")?getConfig().getString("economy.currency-symbol","M$"):currencyName(cents);
        return getConfig().getString("economy.currency-format","%amount% %currency%").replace("%amount%",amount).replace("%currency%",currency);
    }
    private String compactAmount(long cents){
        BigDecimal value=BigDecimal.valueOf(cents,2);
        String[] suffixes={"","k","m","b","t"};
        BigDecimal thousand=BigDecimal.valueOf(1000);
        int unit=0;
        while(value.abs().compareTo(thousand)>=0&&unit<suffixes.length-1){value=value.divide(thousand,12,RoundingMode.HALF_UP);unit++;}
        if(unit>0){
            value=value.setScale(1,RoundingMode.HALF_UP);
            if(value.abs().compareTo(thousand)>=0&&unit<suffixes.length-1){value=value.divide(thousand,1,RoundingMode.HALF_UP);unit++;}
        }
        return value.stripTrailingZeros().toPlainString()+suffixes[unit];
    }
    private String currencyName(long cents){return cents==100L?getConfig().getString("economy.currency-name","Lumen"):getConfig().getString("economy.currency-name-plural","Lumens");}
    private static long cents(String amount){return new BigDecimal(amount.replace(',','.')).setScale(2,RoundingMode.UNNECESSARY).movePointRight(2).longValueExact();}
    private record Account(UUID id,String name){}
}
