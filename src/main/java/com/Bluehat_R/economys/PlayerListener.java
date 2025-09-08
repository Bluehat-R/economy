package com.Bluehat_R.economys;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.block.Block;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.scheduler.BukkitRunnable;
import java.util.concurrent.ConcurrentHashMap; // ConcurrentHashMapをインポート (スレッドセーフなマップ)

public class PlayerListener implements Listener {

    private final EconomyPlugin plugin;
    private final Map<UUID, UUID> tradeRequests = new HashMap<>(); // キー: ターゲットのUUID, 値: 送信者のUUID
    private final Map<UUID, Integer> tradeRequestTimeouts = new HashMap<>(); // キー: ターゲットのUUID, 値: タスクID

    // ★追加: プレイヤーのクールダウンを管理するマップ
    // キー: プレイヤーのUUID
    // 値: クールダウンが終了するUnix時間（ミリ秒）
    private final Map<UUID, Long> playerCooldowns = new ConcurrentHashMap<>(); // スレッドセーフなマップを使用

    private static final long COOLDOWN_MILLIS = 500; // ★追加: クールダウンの時間 (0.5秒)

    public PlayerListener(EconomyPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        UUID playerUuid = event.getPlayer().getUniqueId();
        Player player = event.getPlayer();

        if (!plugin.getDatabaseManager().playerExists(playerUuid)) {
            plugin.getDatabaseManager().createPlayer(playerUuid, 100.0);
            plugin.getLogger().info(player.getName() + " を経済システムに新規登録しました。初期所持金: 100円");
        } else {
            double balance = plugin.getDatabaseManager().getBalance(playerUuid);
            plugin.getLogger().info(player.getName() + " の所持金は " + balance + " 円です。");
        }

        boolean hasCompass = false;
        for (ItemStack item : player.getInventory().getContents()) {
            if (item != null && item.getType() == Material.COMPASS) {
                hasCompass = true;
                break;
            }
        }

        if (!hasCompass) {
            player.getInventory().addItem(new ItemStack(Material.COMPASS));
            player.sendMessage(ChatColor.AQUA + "取引用のコンパスを受け取りました。");
        }
    }

    @EventHandler
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        if (event.getItemDrop().getItemStack().getType() == Material.COMPASS) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(ChatColor.RED + "取引用のコンパスは捨てられません！");
        }
    }

    @EventHandler
    public void onPlayerInteractAtEntity(PlayerInteractAtEntityEvent event) {
        Player sender = event.getPlayer();
        if (!(event.getRightClicked() instanceof Player) || sender.getInventory().getItemInMainHand().getType() != Material.COMPASS) {
            return;
        }

        event.setCancelled(true);

        handleTradeRequest(sender, (Player)event.getRightClicked());
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK || event.getAction() == Action.RIGHT_CLICK_AIR) {
            Player sender = event.getPlayer();
            if (sender.getInventory().getItemInMainHand().getType() == Material.COMPASS) {
                // ブロックを右クリックしてコンパスが消費されるのを防ぐ
                if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
                    Block clickedBlock = event.getClickedBlock();
                    if (clickedBlock != null && clickedBlock.getType().isInteractable()) {
                        return;
                    }
                }
                event.setCancelled(true);
            }
        }
    }

    private void handleTradeRequest(Player sender, Player target) {
        // ★追加: クールダウンチェック
        long currentTime = System.currentTimeMillis();
        if (playerCooldowns.containsKey(sender.getUniqueId())) {
            long cooldownEndTime = playerCooldowns.get(sender.getUniqueId());
            if (currentTime < cooldownEndTime) {
                // まだクールダウン中なので、リクエストを無視
                // sender.sendMessage(ChatColor.RED + "少し待ってから再度リクエストしてください。"); // 必要ならメッセージを追加
                return;
            }
        }

        if (sender.getUniqueId().equals(target.getUniqueId())) {
            sender.sendMessage(ChatColor.RED + "自分自身と取引することはできません。");
            return;
        }

        // 既に同じリクエストが保留中の場合は、何もせずメッセージを表示して終了
        if (tradeRequests.containsKey(target.getUniqueId()) && tradeRequests.get(target.getUniqueId()).equals(sender.getUniqueId())) {
            sender.sendMessage(ChatColor.YELLOW + target.getName() + " への取引リクエストは既に送信済みです。");
            // ★追加: 同じリクエストが送信済みの場合もクールダウンを設定
            playerCooldowns.put(sender.getUniqueId(), currentTime + COOLDOWN_MILLIS);
            return;
        }

        boolean previousRequestCancelled = false;
        // 送信者がまだ他の誰かにリクエストを送っていた場合
        UUID oldTargetUuidBySender = null;
        for (Map.Entry<UUID, UUID> entry : tradeRequests.entrySet()) {
            if (entry.getValue().equals(sender.getUniqueId()) && !entry.getKey().equals(target.getUniqueId())) {
                oldTargetUuidBySender = entry.getKey();
                break;
            }
        }
        if (oldTargetUuidBySender != null) {
            cancelTradeRequest(oldTargetUuidBySender, true);
            previousRequestCancelled = true;
        }

        // ターゲットが既に他の誰かからリクエストを受け取っていた場合
        if (tradeRequests.containsKey(target.getUniqueId()) && !tradeRequests.get(target.getUniqueId()).equals(sender.getUniqueId())) {
            cancelTradeRequest(target.getUniqueId(), true);
            previousRequestCancelled = true;
        }

        if (previousRequestCancelled) {
            sender.sendMessage(ChatColor.YELLOW + "以前の取引リクエストをキャンセルしました。");
        }

        tradeRequests.put(target.getUniqueId(), sender.getUniqueId()); // 新しいリクエストを保存
        sender.sendMessage(ChatColor.GREEN + target.getName() + " に取引リクエストを送信しました。");
        target.sendMessage(ChatColor.GOLD + sender.getName() + " から取引の依頼が来ました！");
        target.sendMessage(ChatColor.GOLD + "開始する場合は " + ChatColor.AQUA + "/accept" + ChatColor.GOLD + " を入力してください。");
        target.sendMessage(ChatColor.GRAY + "このリクエストは30秒でタイムアウトします。");

        // ★追加: リクエストを正常に送信したらクールダウンを設定
        playerCooldowns.put(sender.getUniqueId(), currentTime + COOLDOWN_MILLIS);

        // 30秒後にリクエストをキャンセルするタスクをスケジュールする
        int taskId = new BukkitRunnable() {
            @Override
            public void run() {
                if (tradeRequests.containsKey(target.getUniqueId()) && tradeRequests.get(target.getUniqueId()).equals(sender.getUniqueId())) {
                    tradeRequests.remove(target.getUniqueId());
                    tradeRequestTimeouts.remove(target.getUniqueId());

                    if (target.isOnline()) {
                        target.sendMessage(ChatColor.RED + sender.getName() + " からの取引リクエストがタイムアウトしました。");
                    }
                    if (sender.isOnline()) {
                        sender.sendMessage(ChatColor.RED + target.getName() + " への取引リクエストがタイムアウトしました。");
                    }
                    plugin.getLogger().info("取引リクエスト " + sender.getName() + " -> " + target.getName() + " をタイムアウトによりキャンセルしました。");
                }
            }
        }.runTaskLater(plugin, 20L * 30).getTaskId();

        tradeRequestTimeouts.put(target.getUniqueId(), taskId);
    }

    public Map<UUID, UUID> getTradeRequests() {
        return tradeRequests;
    }

    public void cancelTradeRequest(UUID targetUuid, boolean silent) {
        if (tradeRequests.containsKey(targetUuid)) {
            UUID requesterUuid = tradeRequests.remove(targetUuid);

            if (tradeRequestTimeouts.containsKey(targetUuid)) {
                plugin.getServer().getScheduler().cancelTask(tradeRequestTimeouts.get(targetUuid));
                tradeRequestTimeouts.remove(targetUuid);
            }

            if (!silent) {
                Player target = plugin.getServer().getPlayer(targetUuid);
                Player requester = plugin.getServer().getPlayer(requesterUuid);

                if (target != null && target.isOnline()) {
                    target.sendMessage(ChatColor.RED + "あなたへの取引リクエストがキャンセルされました。");
                }
                if (requester != null && requester.isOnline()) {
                    requester.sendMessage(ChatColor.RED + target.getName() + " への取引リクエストがキャンセルされました。");
                }
            }
            plugin.getLogger().info("取引リクエスト " + requesterUuid + " -> " + targetUuid + " をキャンセルしました。");
        }
    }

    public void cancelTradeRequest(UUID targetUuid) {
        cancelTradeRequest(targetUuid, false);
    }
}