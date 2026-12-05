package net.redeorbit.smp.clan;

import net.redeorbit.smp.OrbitSMP;
import net.redeorbit.smp.economy.EconomyService;
import net.redeorbit.smp.integration.OrbitMenuApi;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Clan-leader menu for per-clan role permissions. */
final class ClanPermissionMenu {
    private record Permission(String id,String label) {}
    private record Access(UUID clan,List<EconomyService.ClanRolePermission> permissions) {}
    private static final List<Permission> PERMISSIONS=List.of(
        new Permission("invite","Convidar jogadores"),
        new Permission("kick","Expulsar integrantes"),
        new Permission("manage_roles","Alterar cargos"),
        new Permission("declare_ally","Declarar aliados"),
        new Permission("declare_enemy","Declarar rivais")
    );
    private static final List<String> ROLES=List.of("LEADER","COLEADER","OFFICER","MEMBER");
    private final OrbitSMP plugin;
    private final EconomyService store;
    private final OrbitMenuApi menus;
    private final Map<UUID,String> selectedRole=new ConcurrentHashMap<>();

    ClanPermissionMenu(OrbitSMP plugin,EconomyService store){this.plugin=plugin;this.store=store;this.menus=plugin.customMenus();}

    void setup(){
        if(menus==null||!menus.available())return;
        if(!menus.has("smp_clan_roles"))menus.create("smp_clan_roles","<dark_purple>Cargos e permissões",3);
        menus.title("smp_clan_roles","<dark_purple>Cargos e permissões");
        Object[][] roles={{10,"GOLD_BLOCK","Líder","LEADER"},{12,"DIAMOND","Vice-líder","COLEADER"},{14,"IRON_INGOT","Oficial","OFFICER"},{16,"COBBLESTONE","Membro","MEMBER"}};
        for(Object[] row:roles){int slot=(int)row[0];menus.remove("smp_clan_roles",slot);menus.set("smp_clan_roles",slot,(String)row[1],1,"<light_purple>"+row[2],List.of("<yellow>Clique para configurar permissões"));menus.action("smp_clan_roles",slot,"left","CUSTOM","orbit.smp.clan.permissions.role|"+row[3]);}
        menus.remove("smp_clan_roles",11);
        menus.remove("smp_clan_roles",22);menus.set("smp_clan_roles",22,"ARROW",1,"<gray>Voltar",List.of());menus.action("smp_clan_roles",22,"left","CUSTOM","orbit.smp.clan.permissions.back|root");
        menus.registerAction("orbit.smp.clan.permissions.role",(p,value)->{if(!ROLES.contains(value))return true;open(p,value);return true;});
        menus.registerAction("orbit.smp.clan.permissions.toggle",(p,value)->toggle(p,value));
        menus.registerAction("orbit.smp.clan.permissions.back",(p,value)->{if(value.equals("roles"))menus.submenu(p,"smp_clan_roles");else menus.open(p,"smp_clans");return true;});
    }

    private void open(Player player,String role){
        UUID actor=plugin.accountId(player);if(actor==null)return;
        store.clanRolePermissions(actor).thenCombine(store.clanOf(actor),(permissions,member)->member==null?null:new Access(member.clanId(),permissions)).whenComplete((access,error)->main(player,()->{
            if(error!=null){plugin.tell(player,"<red>Não foi possível carregar permissões do clã.");return;}
            if(access==null||access.permissions().isEmpty()){plugin.tell(player,"<red>Apenas líder pode configurar permissões do clã.");return;}
            selectedRole.put(player.getUniqueId(),role);
            render(player,access,role);
        }));
    }

    private void render(Player player,Access access,String role){
        String id=menuId(access.clan());if(!menus.has(id))menus.create(id,"<dark_purple>Permissões: "+roleName(role),3);
        menus.title(id,"<dark_purple>Permissões: "+roleName(role));
        for(int slot=0;slot<27;slot++)menus.remove(id,slot);
        int[] slots={10,11,12,13,14};
        for(int i=0;i<PERMISSIONS.size();i++){
            Permission permission=PERMISSIONS.get(i);boolean allowed=access.permissions().stream().anyMatch(row->row.role().equals(role)&&row.permission().equals(permission.id())&&row.allowed());
            boolean locked=role.equals("LEADER");Material material=allowed?Material.LIME_STAINED_GLASS_PANE:Material.RED_STAINED_GLASS_PANE;
            List<String> lore=locked?List.of("<green>Sempre liberada") : List.of(allowed?"<green>Liberada":"<red>Bloqueada","<yellow>Clique para alternar");
            int slot=slots[i];menus.set(id,slot,material.name(),1,(allowed?"<green>":"<red>")+permission.label(),lore);
            if(!locked)menus.action(id,slot,"left","CUSTOM","orbit.smp.clan.permissions.toggle|"+permission.id());
        }
        menus.set(id,22,"ARROW",1,"<gray>Voltar aos cargos",List.of());menus.action(id,22,"left","CUSTOM","orbit.smp.clan.permissions.back|roles");
        menus.open(player,id);
    }

    private boolean toggle(Player player,String permissionId){
        UUID actor=plugin.accountId(player);String role=selectedRole.get(player.getUniqueId());if(actor==null||role==null||PERMISSIONS.stream().noneMatch(p->p.id().equals(permissionId)))return true;
        store.clanRolePermissions(actor).thenCompose(rows->{boolean current=rows.stream().anyMatch(p->p.role().equals(role)&&p.permission().equals(permissionId)&&p.allowed());return store.setClanRolePermission(actor,role,permissionId,!current);}).thenCombine(store.clanOf(actor),(ok,member)->new Object[]{ok,member}).whenComplete((result,error)->main(player,()->{
            if(error!=null){plugin.tell(player,"<red>Não foi possível alterar permissão do cargo.");return;}
            if(result==null||result[1]==null||!Boolean.TRUE.equals(result[0])){plugin.tell(player,"<red>Apenas líder pode alterar essas permissões.");return;}
            var member=(EconomyService.ClanMember)result[1];store.clanRolePermissions(actor).whenComplete((permissions,loadError)->main(player,()->{if(loadError!=null){plugin.tell(player,"<red>Não foi possível atualizar o menu.");return;}render(player,new Access(member.clanId(),permissions),role);}));
        }));return true;
    }

    private String menuId(UUID clan){return "smp_cperm_"+clan.toString().replace("-","").substring(0,16);}
    private String roleName(String role){return switch(role){case "LEADER"->"Líder";case "COLEADER"->"Vice-líder";case "OFFICER"->"Oficial";default->"Membro";};}
    private void main(Player player,Runnable action){if(plugin.isEnabled())org.bukkit.Bukkit.getScheduler().runTask(plugin,()->{if(player.isOnline())action.run();});}
}
