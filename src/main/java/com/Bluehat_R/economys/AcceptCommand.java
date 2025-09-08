package com.Bluehat_R.economys;

import org.bukkit.Bukkit; // Bukkitクラスをインポート
import org.bukkit.ChatColor; // ChatColorをインポート
import org.bukkit.command.Command; // Commandをインポート
import org.bukkit.command.CommandExecutor; // CommandExecutorをインポート
import org.bukkit.command.CommandSender; // CommandSenderをインポート
import org.bukkit.entity.Player; // Playerをインポート
import java.util.UUID; // UUIDをインポート

public class AcceptCommand implements CommandExecutor {

    private final EconomyPlugin plugin;

    public AcceptCommand(EconomyPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(ChatColor.RED + "このコマンドはプレイヤーのみ実行できます。");
            return true;
        }

        Player player = (Player) sender;
        UUID playerUuid = player.getUniqueId();

        if (args.length != 0) {
            player.sendMessage(ChatColor.RED + "使い方: /accept");
            return false;
        }

        if (!plugin.getPlayerListener().getTradeRequests().containsKey(playerUuid)) {
            player.sendMessage(ChatColor.RED + "あなたに対する取引リクエストはありません。");
            return true;
        }

        UUID requesterUuid = plugin.getPlayerListener().getTradeRequests().get(playerUuid);

        plugin.getPlayerListener().cancelTradeRequest(playerUuid, true); // silent=true

        Player requester = Bukkit.getPlayer(requesterUuid);

        if (requester == null || !requester.isOnline()) {
            player.sendMessage(ChatColor.RED + "取引相手がオフラインになりました。取引はキャンセルされました。");
            return true;
        }

        plugin.getTradeManager().openTradeGUI(requester, player);

        return true;
    }
}