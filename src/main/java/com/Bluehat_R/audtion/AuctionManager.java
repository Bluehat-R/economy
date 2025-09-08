package com.Bluehat_R.audtion;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.UUID;

public class AuctionManager {
    private static AuctionManager instance;
    private final Plugin plugin;

    // オークション情報
    private UUID seller;
    private ItemStack item;
    private int amount;
    private double startPrice;
    private int timeLeft;
    private boolean running;
    private UUID highestBidder;
    private double highestBid;

    public AuctionManager(Plugin plugin) {
        this.plugin = plugin;
        instance = this;
    }
    public static AuctionManager getInstance() { return instance; }

    // オークション開始
    public void startAuction(UUID seller, ItemStack item, int amount, double price, int seconds) {
        this.seller = seller;
        this.item = item.clone();
        this.amount = amount;
        this.startPrice = price;
        this.timeLeft = seconds;
        this.running = true;
        this.highestBidder = null;
        this.highestBid = price;
        Bukkit.broadcastMessage("§e[オークション] " + item.getType().name() + " x" + amount + " 開始！最低価格: " + price + "円 残り" + seconds + "秒");
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!running) { cancel(); return; }
                timeLeft--;
                if (timeLeft == 10) {
                    Bukkit.broadcastMessage("§e[オークション] 残り10秒！");
                }
                if (timeLeft <= 5 && timeLeft > 0) {
                    Bukkit.broadcastMessage("§c[オークション] 残り" + timeLeft + "秒！");
                }
                if (timeLeft <= 0) {
                    finishAuction();
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 20, 20);
    }

    // 入札
    public boolean bid(UUID bidder, double bidAmount) {
        if (!running) return false;
        if (bidAmount <= highestBid) return false;
        highestBidder = bidder;
        highestBid = bidAmount;
        Player player = Bukkit.getPlayer(bidder);
        if (player != null) {
            player.sendMessage("§a" + bidAmount + "円で入札しました！");
        }
        Bukkit.broadcastMessage("§e[オークション] 新しい最高額: " + bidAmount + "円 by " + (player != null ? player.getName() : "?") );
        return true;
    }

    // オークション終了
    private void finishAuction() {
        running = false;
        if (highestBidder != null) {
            Player winner = Bukkit.getPlayer(highestBidder);
            Player sellerPlayer = Bukkit.getPlayer(seller);
            if (winner != null && sellerPlayer != null) {
                // アイテム付与
                ItemStack winItem = item.clone();
                winItem.setAmount(amount);
                winner.getInventory().addItem(winItem);
                // 出品者のアイテム削除
                ItemStack hand = sellerPlayer.getInventory().getItemInMainHand();
                if (hand.getType() == item.getType() && hand.getAmount() >= amount) {
                    hand.setAmount(hand.getAmount() - amount);
                    sellerPlayer.getInventory().setItemInMainHand(hand.getAmount() > 0 ? hand : null);
                }
                // お金のやり取り
                com.Bluehat_R.economys.EconomyPlugin eco = (com.Bluehat_R.economys.EconomyPlugin) plugin;
                eco.getDatabaseManager().removeBalance(winner.getUniqueId(), highestBid);
                eco.getDatabaseManager().addBalance(sellerPlayer.getUniqueId(), highestBid);
                Bukkit.broadcastMessage("§b[オークション] " + winner.getName() + " が " + highestBid + "円で落札！");
            }
        } else {
            Bukkit.broadcastMessage("§c[オークション] 落札者なしで終了しました。");
        }
    }

    public boolean isRunning() { return running; }
    public double getHighestBid() { return highestBid; }
}
