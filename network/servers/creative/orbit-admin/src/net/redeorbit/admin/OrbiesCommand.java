package net.redeorbit.admin;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.UUID;

final class OrbiesCommand implements CommandExecutor {
    private final EthersService ledger;
    OrbiesCommand(EthersService ledger) { this.ledger = ledger; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("saldo")) {
            OfflinePlayer target;
            if (args.length >= 2) {
                if (!sender.hasPermission("orbitadmin.eters.manage")) return deny(sender);
                target = Bukkit.getOfflinePlayer(args[1]);
            } else if (sender instanceof Player player) target = player;
            else {
                sender.sendMessage(Component.text("Use /eters saldo <jogador> no console.", NamedTextColor.YELLOW));
                return true;
            }
            sender.sendMessage(Component.text("Saldo de " + target.getName() + ": " + ledger.balance(target.getUniqueId()) + " Éteres.", NamedTextColor.LIGHT_PURPLE));
            return true;
        }
        if (args[0].equalsIgnoreCase("dar") && args.length == 3) {
            if (!sender.hasPermission("orbitadmin.eters.manage")) return deny(sender);
            long amount;
            try { amount = Long.parseLong(args[2]); } catch (NumberFormatException error) {
                sender.sendMessage(Component.text("Quantidade inválida. Use /eters dar <jogador> <quantidade>.", NamedTextColor.RED));
                return true;
            }
            if (amount <= 0) {
                sender.sendMessage(Component.text("A quantidade precisa ser maior que zero.", NamedTextColor.RED));
                return true;
            }
            OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
            if (!target.hasPlayedBefore() && !target.isOnline()) {
                sender.sendMessage(Component.text("Jogador não encontrado.", NamedTextColor.RED));
                return true;
            }
            if (!ledger.deposit(target.getUniqueId(), amount)) {
                sender.sendMessage(Component.text("Não foi possível salvar o saldo.", NamedTextColor.RED));
                return true;
            }
            sender.sendMessage(Component.text("Adicionados " + amount + " Éteres ao saldo de " + target.getName() + ".", NamedTextColor.GREEN));
            Player online = target.getPlayer();
            if (online != null) online.sendMessage(Component.text("Você recebeu " + amount + " Éteres. Saldo: " + ledger.balance(target.getUniqueId()) + ".", NamedTextColor.LIGHT_PURPLE));
            return true;
        }
        sender.sendMessage(Component.text("Use /eters [saldo [jogador]] ou /eters dar <jogador> <quantidade>.", NamedTextColor.YELLOW));
        return true;
    }

    private boolean deny(CommandSender sender) {
        sender.sendMessage(Component.text("Você não tem permissão para isso.", NamedTextColor.RED));
        return true;
    }
}
