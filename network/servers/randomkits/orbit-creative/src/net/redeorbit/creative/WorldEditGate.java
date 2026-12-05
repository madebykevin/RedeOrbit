package net.redeorbit.creative;

import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.event.extent.EditSessionEvent;
import com.sk89q.worldedit.extent.AbstractDelegateExtent;
import com.sk89q.worldedit.extension.platform.Actor;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.util.eventbus.Subscribe;
import com.sk89q.worldedit.world.block.BlockStateHolder;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;

final class WorldEditGate {
    private final OrbitCreative plugin;
    private boolean registered;

    WorldEditGate(OrbitCreative plugin) { this.plugin=plugin; }

    void register() {
        if (!plugin.getConfig().getBoolean("worldedit.enabled",true)) return;
        if (Bukkit.getPluginManager().getPlugin("WorldEdit")==null) {
            plugin.getLogger().warning("WorldEdit ausente; ferramentas de edição permanecem bloqueadas.");
            return;
        }
        try { WorldEdit.getInstance().getEventBus().register(this); registered=true; }
        catch (Throwable error) { plugin.getLogger().severe("WorldEdit não pôde ser protegido. Edição de jogadores será bloqueada."); }
    }

    void unregister() { if(registered)try{WorldEdit.getInstance().getEventBus().unregister(this);}catch(Throwable ignored){} }

    @Subscribe
    public void onEditSession(EditSessionEvent event) {
        if(event.getStage()!=com.sk89q.worldedit.EditSession.Stage.BEFORE_CHANGE)return;
        World bukkitWorld;
        try { bukkitWorld=BukkitAdapter.adapt(event.getWorld()); }
        catch(RuntimeException ex) { return; }
        if(bukkitWorld==null||!bukkitWorld.getName().equalsIgnoreCase(plugin.worldName()))return;
        Actor actor=event.getActor();
        if(actor==null||!actor.isPlayer()) { event.setExtent(new DenyExtent(event.getExtent(),actor,"Só jogadores podem editar terrenos.")); return; }
        Player player=Bukkit.getPlayer(actor.getUniqueId());
        if(player==null) { event.setExtent(new DenyExtent(event.getExtent(),actor,"Jogador não está disponível.")); return; }
        if(plugin.isCreativeAdmin(player))return;
        int limit=plugin.worldEditLimit(player);
        event.setExtent(new PlotExtent(event.getExtent(),plugin,player,limit,actor));
    }

    private static final class DenyExtent extends AbstractDelegateExtent {
        private final Actor actor; private final String reason;
        DenyExtent(com.sk89q.worldedit.extent.Extent extent,Actor actor,String reason){super(extent);this.actor=actor;this.reason=reason;}
        @Override public <T extends BlockStateHolder<T>> boolean setBlock(BlockVector3 position,T block) throws WorldEditException { actor.printError(reason);return false; }
    }

    private static final class PlotExtent extends AbstractDelegateExtent {
        private final OrbitCreative plugin; private final Player player; private final Actor actor; private final int limit; private int modified;
        PlotExtent(com.sk89q.worldedit.extent.Extent extent,OrbitCreative plugin,Player player,int limit,Actor actor){super(extent);this.plugin=plugin;this.player=player;this.limit=limit;this.actor=actor;}
        @Override public <T extends BlockStateHolder<T>> boolean setBlock(BlockVector3 position,T block) throws WorldEditException {
            if(++modified>limit){actor.printError("Limite do WorldEdit excedido ("+limit+" blocos). Operação interrompida.");return false;}
            if(!plugin.canBuildAt(player,position.x(),position.y(),position.z(),true)){
                actor.printError("WorldEdit bloqueado: seleção ultrapassa terrenos autorizados.");return false;
            }
            return super.setBlock(position,block);
        }
        @Override public boolean setBiome(BlockVector3 position,com.sk89q.worldedit.world.biome.BiomeType biome) {
            if(!plugin.canBuildAt(player,position.x(),position.y(),position.z(),true))return false;
            return super.setBiome(position,biome);
        }
    }
}
