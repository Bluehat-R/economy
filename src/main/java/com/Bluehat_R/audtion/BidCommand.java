package com.Bluehat_R.audtion;

import com.Bluehat_R.economys.EconomyPlugin;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class BidCommand implements CommandExecutor {
    private final EconomyPlugin plugin;

    public BidCommand(EconomyPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(ChatColor.RED + "プレイヤーのみ実行できます。");
            return true;
        }
        Player player = (Player) sender;
        if (args.length != 1) {
            player.sendMessage(ChatColor.RED + "使い方: /bid [金額]");
            return true;
        }
        double bidAmount;
        try {
            bidAmount = Double.parseDouble(args[0]);
        } catch (NumberFormatException e) {
            player.sendMessage(ChatColor.RED + "金額は数値で指定してください。");
            return true;
        }
        if (bidAmount <= 0) {
            player.sendMessage(ChatColor.RED + "金額は1円以上で指定してください。");
            return true;
        }
        AuctionManager manager = AuctionManager.getInstance();
        if (manager == null || !manager.isRunning()) {
            player.sendMessage(ChatColor.RED + "現在オークションは開催されていません。");
            return true;
        }
        if (!manager.bid(player.getUniqueId(), bidAmount)) {
            player.sendMessage(ChatColor.RED + "入札金額は現在の最高額より高くしてください。（現在: " + manager.getHighestBid() + "円）");
            return true;
        }
        // 入札成功時はAuctionManager側でアナウンス
        return true;
    }
}
