package net.redeorbit.board;

import com.destroystokyo.paper.profile.ProfileProperty;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.object.ObjectContents;
import net.kyori.adventure.text.object.PlayerHeadObjectContents;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/** Cabeça de jogador desenhada dentro de um texto (componente de objeto do Minecraft 1.21.9+), com a skin atual dele. */
public final class Heads {
    private Heads() { }

    public static Component of(Player player) {
        var builder = ObjectContents.playerHead().id(player.getUniqueId()).name(player.getName());
        List<PlayerHeadObjectContents.ProfileProperty> properties = new ArrayList<>();
        for (ProfileProperty property : player.getPlayerProfile().getProperties()) {
            if (property.getName().equals("textures")) {
                properties.add(PlayerHeadObjectContents.property(property.getName(), property.getValue(), property.getSignature()));
            }
        }
        if (!properties.isEmpty()) builder.profileProperties(properties);
        return Component.object(builder.build());
    }

    /** Várias cabeças em sequência, separadas por um espaço fino. */
    public static Component row(List<Player> players) {
        Component out = Component.empty();
        for (Player player : players) out = out.append(of(player)).append(Component.text(" "));
        return out;
    }
}
