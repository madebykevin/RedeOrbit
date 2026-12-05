/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  net.kyori.adventure.text.Component
 *  net.kyori.adventure.text.format.NamedTextColor
 *  net.kyori.adventure.text.format.TextColor
 *  org.bukkit.Bukkit
 *  org.bukkit.OfflinePlayer
 *  org.bukkit.command.Command
 *  org.bukkit.command.CommandExecutor
 *  org.bukkit.command.CommandSender
 *  org.bukkit.entity.Player
 */
package net.redeorbit.admin;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.redeorbit.admin.OrbiesService;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

final class OrbiesCommand
implements CommandExecutor {
    private final OrbiesService ledger;

    OrbiesCommand(OrbiesService orbiesService) {
        this.ledger = orbiesService;
    }

    public boolean onCommand(CommandSender commandSender, Command command, String string, String[] stringArray) {
        if (stringArray.length == 0 || stringArray[0].equalsIgnoreCase("saldo")) {
            Player player;
            if (stringArray.length >= 2) {
                if (!commandSender.hasPermission("orbitadmin.orbies.manage")) {
                    return this.deny(commandSender);
                }
                player = Bukkit.getOfflinePlayer((String)stringArray[1]);
            } else if (commandSender instanceof Player) {
                Player player2;
                player = player2 = (Player)commandSender;
            } else {
                commandSender.sendMessage((Component)Component.text((String)"Use /orbies saldo <jogador> no console.", (TextColor)NamedTextColor.YELLOW));
                return true;
            }
            commandSender.sendMessage((Component)Component.text((String)("Saldo de " + player.getName() + ": " + this.ledger.balance(player.getUniqueId()) + " Orbies."), (TextColor)NamedTextColor.LIGHT_PURPLE));
            return true;
        }
        if (stringArray[0].equalsIgnoreCase("dar") && stringArray.length == 3) {
            long l;
            if (!commandSender.hasPermission("orbitadmin.orbies.manage")) {
                return this.deny(commandSender);
            }
            try {
                l = Long.parseLong(stringArray[2]);
            }
            catch (NumberFormatException numberFormatException) {
                commandSender.sendMessage((Component)Component.text((String)"Quantidade inv\u00e1lida. Use /orbies dar <jogador> <quantidade>.", (TextColor)NamedTextColor.RED));
                return true;
            }
            if (l <= 0L) {
                commandSender.sendMessage((Component)Component.text((String)"A quantidade precisa ser maior que zero.", (TextColor)NamedTextColor.RED));
                return true;
            }
            OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer((String)stringArray[1]);
            if (!offlinePlayer.hasPlayedBefore() && !offlinePlayer.isOnline()) {
                commandSender.sendMessage((Component)Component.text((String)"Jogador n\u00e3o encontrado.", (TextColor)NamedTextColor.RED));
                return true;
            }
            if (!this.ledger.deposit(offlinePlayer.getUniqueId(), l)) {
                commandSender.sendMessage((Component)Component.text((String)"N\u00e3o foi poss\u00edvel salvar o saldo.", (TextColor)NamedTextColor.RED));
                return true;
            }
            commandSender.sendMessage((Component)Component.text((String)("Adicionadas " + l + " Orbies ao saldo de " + offlinePlayer.getName() + "."), (TextColor)NamedTextColor.GREEN));
            Player player = offlinePlayer.getPlayer();
            if (player != null) {
                player.sendMessage((Component)Component.text((String)("Voc\u00ea recebeu " + l + " Orbies. Saldo: " + this.ledger.balance(offlinePlayer.getUniqueId()) + "."), (TextColor)NamedTextColor.LIGHT_PURPLE));
            }
            return true;
        }
        commandSender.sendMessage((Component)Component.text((String)"Use /orbies [saldo [jogador]] ou /orbies dar <jogador> <quantidade>.", (TextColor)NamedTextColor.YELLOW));
        return true;
    }

    private boolean deny(CommandSender commandSender) {
        commandSender.sendMessage((Component)Component.text((String)"Voc\u00ea n\u00e3o tem permiss\u00e3o para isso.", (TextColor)NamedTextColor.RED));
        return true;
    }
}

