package com.Bluehat_R.economys;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class TradeGUIListener implements Listener {

    private final EconomyPlugin plugin;
    private final Map<UUID, Integer> countdownTasks = new ConcurrentHashMap<>();

    public TradeGUIListener(EconomyPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * ★★★ 修正点 ★★★
     * アイテムの表示名を取得するメソッドを、Shop機能と一貫性のある方法に改善。
     * これにより、Minecraftの言語設定に基づいた自然なアイテム名（例：「ダイヤモンドの剣」）が表示されます。
     */
    private String getItemDisplayName(ItemStack item) {
        if (item == null || item.getType() == Material.AIR) {
            return "None"; // 何もない場合
        }
        // アイテムにカスタム名が設定されていればそれを優先
        if (item.hasItemMeta() && item.getItemMeta().hasDisplayName() && !item.getItemMeta().getDisplayName().isEmpty()) {
            return item.getItemMeta().getDisplayName();
        }
        // Bukkitの翻訳キーを利用して、より自然な名前を取得
        try {
            return item.getI18NDisplayName();
        } catch (Exception e) {
            // 古いバージョンのBukkitや特殊なアイテム用にフォールバック
            String materialName = item.getType().name().replace('_', ' ').toLowerCase();
            return Character.toUpperCase(materialName.charAt(0)) + materialName.substring(1);
        }
    }

    /**
     * ★★★ 追加 ★★★
     * エラーの原因となっていた、未定義の isMiddleColumnSlot メソッドをここに追加します。
     * @param slot チェックするスロット番号
     * @return 中央の仕切りスロットであれば true
     */
    private boolean isMiddleColumnSlot(int slot) {
        for (int middleSlot : TradeManager.MIDDLE_BORDER_COLUMN_SLOTS) {
            if (slot == middleSlot) {
                return true;
            }
        }
        return false;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;

        Player player = (Player) event.getWhoClicked();
        Inventory clickedInventory = event.getClickedInventory();

        // 取引GUIではない、またはクリックされたインベントリが無効な場合は処理を中断
        if (!plugin.getTradeManager().getPlayerTradeGUIs().containsKey(player.getUniqueId()) ||
                clickedInventory == null ||
                !plugin.getTradeManager().getPlayerTradeGUIs().get(player.getUniqueId()).equals(event.getView().getTopInventory())) {
            return;
        }

        int slot = event.getRawSlot();

        // 取引GUIの上部（プレイヤーインベントリ以外）でのクリックか判定
        if (slot < TradeManager.GUI_SIZE) {
            // クリック不可のスロット（仕切り、相手の領域、ボタン）を判定
            if (isMiddleColumnSlot(slot) || plugin.getTradeManager().isOpponentTradeSlot(slot) ||
                    slot == TradeManager.OPPONENT_READY_DISPLAY_SLOT) {
                event.setCancelled(true);
                return;
            }

            // 準備OKボタンのスロットをクリックした場合
            if (plugin.getTradeManager().isOKButtonSlot(slot)) {
                event.setCancelled(true);
                handleReadyButtonClick(player);
                return;
            }

            // 自分の取引スロットをクリック/操作した場合
            if (plugin.getTradeManager().isOwnTradeSlot(slot)) {
                handleOwnSlotClick(player);
                // ここではイベントのキャンセルは行わない（アイテムの出し入れを許可）
                return;
            }

            // 上記以外のGUI上部領域（空きスペースなど）はクリックをキャンセル
            event.setCancelled(true);

        } else {
            // プレイヤーインベントリ内のクリックは許可
            // ただし、カウントダウン中は操作をキャンセルする必要がある
            if (countdownTasks.containsKey(player.getUniqueId())) {
                event.setCancelled(true);
                cancelTradeDueToInteraction(player, "カウントダウン中にインベントリを操作したため");
            }
        }
    }

    private void handleReadyButtonClick(Player player) {
        if (cancelTradeIfCountingDown(player, "カウントダウン中に準備ボタンを操作したため")) {
            return;
        }

        UUID playerUuid = player.getUniqueId();
        UUID opponentUuid = plugin.getTradeManager().getActiveTrades().get(playerUuid);
        if (opponentUuid == null) return; // 相手がいない場合は何もしない

        // 準備状態を反転
        boolean currentReadyStatus = plugin.getTradeManager().getPlayerReadyStatus().getOrDefault(playerUuid, false);
        plugin.getTradeManager().getPlayerReadyStatus().put(playerUuid, !currentReadyStatus);

        // 両方のGUIのボタン表示を更新
        Player opponent = Bukkit.getPlayer(opponentUuid);
        plugin.getTradeManager().updateReadyButtons(plugin.getTradeManager().getPlayerTradeGUIs().get(playerUuid), playerUuid, opponentUuid);
        if (opponent != null && opponent.isOnline()) {
            plugin.getTradeManager().updateReadyButtons(plugin.getTradeManager().getPlayerTradeGUIs().get(opponentUuid), opponentUuid, playerUuid);
        }

        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.5f, 1.0f);

        // 両者が準備OKかチェック
        boolean playerReady = plugin.getTradeManager().getPlayerReadyStatus().getOrDefault(playerUuid, false);
        boolean opponentReady = plugin.getTradeManager().getPlayerReadyStatus().getOrDefault(opponentUuid, false);

        if (playerReady && opponentReady) {
            if (opponent != null && opponent.isOnline()) {
                startTradeCountdown(player, opponent);
            }
        } else {
            // どちらかが準備OKでない場合、両方のカウントダウンをキャンセル
            cancelCountdown(playerUuid);
            cancelCountdown(opponentUuid);
            if (playerReady) {
                player.sendMessage(ChatColor.YELLOW + "相手の準備を待っています...");
            }
            if (opponent != null && opponent.isOnline()) {
                opponent.sendMessage(ChatColor.YELLOW + player.getName() + " が準備状態を切り替えました。");
            }
        }
    }

    private void handleOwnSlotClick(Player player) {
        if (cancelTradeIfCountingDown(player, "カウントダウン中にアイテムを操作したため")) {
            return;
        }

        // アイテムを操作した場合、両者の準備状態をリセット
        UUID playerUuid = player.getUniqueId();
        UUID opponentUuid = plugin.getTradeManager().getActiveTrades().get(playerUuid);
        plugin.getTradeManager().getPlayerReadyStatus().put(playerUuid, false);
        if (opponentUuid != null) {
            plugin.getTradeManager().getPlayerReadyStatus().put(opponentUuid, false);
        }

        // 1tick後にGUIを更新（アイテムの変更が反映されるのを待つため）
        new BukkitRunnable() {
            @Override
            public void run() {
                UUID currentOpponentUuid = plugin.getTradeManager().getActiveTrades().get(playerUuid);
                if (currentOpponentUuid != null) {
                    Player currentOpponent = Bukkit.getPlayer(currentOpponentUuid);
                    // 両方のGUIを更新
                    plugin.getTradeManager().updateReadyButtons(plugin.getTradeManager().getPlayerTradeGUIs().get(playerUuid), playerUuid, currentOpponentUuid);
                    if (currentOpponent != null && currentOpponent.isOnline()) {
                        plugin.getTradeManager().updateReadyButtons(plugin.getTradeManager().getPlayerTradeGUIs().get(currentOpponentUuid), currentOpponentUuid, playerUuid);
                        plugin.getTradeManager().updateProposedItems(player, currentOpponent);
                    }
                }
            }
        }.runTaskLater(plugin, 1L);
    }

    private boolean cancelTradeIfCountingDown(Player player, String reason) {
        if (countdownTasks.containsKey(player.getUniqueId())) {
            cancelTradeDueToInteraction(player, reason);
            return true;
        }
        return false;
    }

    private void cancelTradeDueToInteraction(Player interactor, String reason) {
        UUID interactorUuid = interactor.getUniqueId();
        UUID opponentUuid = plugin.getTradeManager().getActiveTrades().get(interactorUuid);

        interactor.sendMessage(ChatColor.RED + reason + "、取引はキャンセルされました。");
        if (opponentUuid != null) {
            Player opponent = Bukkit.getPlayer(opponentUuid);
            if (opponent != null && opponent.isOnline()) {
                opponent.sendMessage(ChatColor.RED + interactor.getName() + " が操作したため、取引はキャンセルされました。");
            }
            plugin.getTradeManager().cancelTrade(interactorUuid, opponentUuid, false, false);
        } else {
            // 相手が見つからない場合でも、自分の取引状態はクリーンアップする
            plugin.getTradeManager().cancelTrade(interactorUuid, null, false, false);
        }
        // 両方のカウントダウンをキャンセル
        cancelCountdown(interactorUuid);
        if (opponentUuid != null) {
            cancelCountdown(opponentUuid);
        }
    }


    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player)) return;

        Player player = (Player) event.getPlayer();
        UUID playerUuid = player.getUniqueId();

        // 取引中のプレイヤーがGUIを閉じたか確認
        if (plugin.getTradeManager().getActiveTrades().containsKey(playerUuid)) {
            UUID opponentUuid = plugin.getTradeManager().getActiveTrades().get(playerUuid);
            // cancelTradeが呼ばれると相手のGUIも閉じるので、無限ループを防ぐために
            // activeTradesにまだキーが存在するか再度チェックする
            if (plugin.getTradeManager().getActiveTrades().containsKey(playerUuid)) {
                plugin.getTradeManager().cancelTrade(playerUuid, opponentUuid, false, false);
                cancelCountdown(playerUuid);
                if (opponentUuid != null) {
                    cancelCountdown(opponentUuid);
                }
            }
        }
    }

    private void startTradeCountdown(Player player1, Player player2) {
        UUID p1Uuid = player1.getUniqueId();
        UUID p2Uuid = player2.getUniqueId();

        if (countdownTasks.containsKey(p1Uuid) || countdownTasks.containsKey(p2Uuid)) {
            return; // 既にカウントダウン中
        }

        int taskId = new BukkitRunnable() {
            int countdown = 3;

            @Override
            public void run() {
                // カウントダウン中にどちらかの準備が解除されたらキャンセル
                if (!plugin.getTradeManager().getPlayerReadyStatus().getOrDefault(p1Uuid, false) ||
                        !plugin.getTradeManager().getPlayerReadyStatus().getOrDefault(p2Uuid, false)) {
                    this.cancel();
                    // メッセージは不要（準備解除時に送信されるため）
                    return;
                }

                if (countdown > 0) {
                    String message = ChatColor.GOLD + "取引完了まで " + countdown + "...";
                    player1.sendMessage(message);
                    player2.sendMessage(message);
                    player1.playSound(player1.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.5f);
                    player2.playSound(player2.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.5f);
                    countdown--;
                } else {
                    this.cancel();
                    executeTrade(player1, player2);
                }
            }
        }.runTaskTimer(plugin, 20L, 20L).getTaskId();

        // 両方のプレイヤーに同じタスクIDを登録
        countdownTasks.put(p1Uuid, taskId);
        countdownTasks.put(p2Uuid, taskId);
    }

    private void cancelCountdown(UUID playerUuid) {
        if (countdownTasks.containsKey(playerUuid)) {
            int taskId = countdownTasks.remove(playerUuid); // 取得と削除を同時に行う
            plugin.getServer().getScheduler().cancelTask(taskId);
        }
    }

    private void executeTrade(Player player1, Player player2) {
        // カウントダウンタスクをクリア
        countdownTasks.remove(player1.getUniqueId());
        countdownTasks.remove(player2.getUniqueId());

        // 取引アイテムのインベントリが存在するか最終確認
        if (!plugin.getTradeManager().getProposedItems().containsKey(player1.getUniqueId()) ||
                !plugin.getTradeManager().getProposedItems().containsKey(player2.getUniqueId())) {

            plugin.getLogger().warning("取引アイテムインベントリが見つからなかったため、取引を安全にキャンセルします: "
                    + player1.getName() + " - " + player2.getName());
            plugin.getTradeManager().cancelTrade(player1.getUniqueId(), player2.getUniqueId(), false, false);
            return;
        }
        // 取引完了処理をTradeManagerに委譲
        plugin.getTradeManager().completeTrade(player1, player2);
    }
}