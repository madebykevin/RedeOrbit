package net.redeorbit.networkguard;

import ac.grim.grimac.api.GrimAPIProvider;
import ac.grim.grimac.api.GrimAbstractAPI;
import ac.grim.grimac.api.plugin.GrimPlugin;
import ac.grim.grimac.api.event.events.FlagEvent;
import ac.grim.grimac.api.event.events.CommandExecuteEvent;
import org.bukkit.Bukkit;

/** Loaded reflectively only when an installed GrimAC exposes its public API. */
public final class GrimBridge {
    private GrimBridge() {}
    public static void register(NetworkGuard owner) {
        GrimAbstractAPI api=GrimAPIProvider.get();
        GrimPlugin grim=api.getGrimPlugin(owner);
        api.getEventBus().get(FlagEvent.class).onFlag(grim,(user,check,verbose,cancelled)->{
            NetworkGuard.FlagPolicy policy=owner.policyFor(user.getUniqueId());
            if(policy==null)return cancelled;
            String name=check.getCheckName();
            boolean suppress=owner.shouldCancelGrim(user.getUniqueId(),name);
            if(!suppress)owner.grimFlag(user.getUniqueId(),user.getName(),name,verbose,user.getTransactionPing());
            return suppress||cancelled;
        });
        // Detection and movement setbacks remain in Grim; command-based kick/ban actions stay off for this project phase.
        api.getEventBus().get(CommandExecuteEvent.class).onCommandExecute(grim,(user,check,command,verbose,cancelled)->true);
    }
}
