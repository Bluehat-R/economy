package com.Bluehat_R.audtion;

import com.Bluehat_R.economys.EconomyPlugin;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public class AuctionCommand implements CommandExecutor {
    private final EconomyPlugin plugin;
    private static final int DEFAULT_TIME = 30; // 秒

    public AuctionCommand(EconomyPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(ChatColor.RED + "プレイヤーのみ実行できます。");
            return true;
        }
        Player player = (Player) sender;
        ItemStack item = player.getInventory().getItemInMainHand();
        if (item == null || item.getType() == Material.AIR) {
            player.sendMessage(ChatColor.RED + "手に持っているアイテムがありません。");
            return true;
        }
        if (args.length < 2 || args.length > 3) {
            player.sendMessage(ChatColor.RED + "使い方: /auction [個数] [金額] [時間(秒)]");
            return true;
        }
        int amount;
        double price;
        int time = DEFAULT_TIME;
        try {
            amount = Integer.parseInt(args[0]);
            price = Double.parseDouble(args[1]);
            if (args.length == 3) {
                time = Integer.parseInt(args[2]);
            }
        } catch (NumberFormatException e) {
            player.sendMessage(ChatColor.RED + "個数・金額・時間は数値で指定してください。");
            return true;
        }
        if (amount <= 0) {
            player.sendMessage(ChatColor.RED + "個数は1以上で指定してください。");
            return true;
        }
        if (amount > item.getAmount()) {
            player.sendMessage(ChatColor.RED + "手持ちの個数より多い数は指定できません。");
            return true;
        }
        if (price <= 0) {
            player.sendMessage(ChatColor.RED + "金額は1円以上で指定してください。");
            return true;
        }
        if (time < DEFAULT_TIME) {
            player.sendMessage(ChatColor.RED + "時間は30秒以上で指定してください。");
            return true;
        }
        // AuctionManagerでオークション開始
        AuctionManager manager = AuctionManager.getInstance();
        if (manager != null && manager.isRunning()) {
            player.sendMessage(ChatColor.RED + "すでにオークションが開催中です。");
            return true;
        }
        AuctionManager.getInstance().startAuction(player.getUniqueId(), item, amount, price, time);
        player.sendMessage(ChatColor.GREEN + String.format("%s x%d を %,.0f円で %d秒間 オークションに出品しました！", item.getType().name(), amount, price, time));
        return true;
    }
}
