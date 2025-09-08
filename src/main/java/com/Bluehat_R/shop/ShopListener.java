package com.Bluehat_R.shop;

import com.Bluehat_R.economys.EconomyPlugin;
import com.Bluehat_R.economys.DatabaseManager;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.block.Sign;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.WallSign;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.Location;
import org.bukkit.block.BlockFace;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.UUID;
import java.util.logging.Level;

public class ShopListener implements Listener {

    private final EconomyPlugin plugin;
    private final ShopManager shopManager;
    private final DatabaseManager databaseManager;

    public ShopListener(EconomyPlugin plugin, ShopManager shopManager, DatabaseManager databaseManager) {
        this.plugin = plugin;
        this.shopManager = shopManager;
        this.databaseManager = databaseManager;
    }

    /**
     * プレイヤーがブロックを右クリックしたときの処理
     * ショップの作成または購入を行う
     */
    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        Block clickedBlock = event.getClickedBlock();

        // デバッグログ追加
        plugin.getLogger().info("[InteractDebug] プレイヤー=" + player.getName() +
                ", アクション=" + event.getAction() +
                ", スニーク=" + player.isSneaking() +
                ", イベントブロック=" + (clickedBlock != null ? clickedBlock.getType() : "null") +
                ", 位置=" + (clickedBlock != null ? clickedBlock.getLocation().toString() : "null"));

        // 右クリックアクションのみを処理
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            plugin.getLogger().info("[InteractDebug] アクションがRIGHT_CLICK_BLOCKではないためスキップ。");
            return;
        }

        // クリックされたブロックがnullの場合
        if (clickedBlock == null) {
            plugin.getLogger().info("[InteractDebug] clickedBlockがnullのためスキップ。");
            return;
        }

        plugin.getLogger().info("[InteractDebug] ブロッククリックイベント処理開始: " + clickedBlock.getType());

        // 1. ショップのチェスト保護処理（看板クリックとは別で処理）
        if (clickedBlock.getType() == Material.CHEST || clickedBlock.getType() == Material.TRAPPED_CHEST) {
            ShopData shopData = shopManager.getShopByChestLocation(clickedBlock.getLocation());
            if (shopData != null) { // ショップのチェストである場合
                if (!player.getUniqueId().equals(shopData.getOwnerUUID())) {
                    event.setCancelled(true); // チェストを開くのをキャンセル
                    player.sendMessage(ChatColor.RED + "このショップのチェストは管理者のみ開くことができます。");
                    plugin.getLogger().info("[Interact] " + player.getName() + "が保護されたショップチェストを開こうとしました。");
                }
                // 管理者の場合はチェストを開かせ、それ以上のショップ処理は行わない
                plugin.getLogger().info("[Interact] " + player.getName() + " がショップチェストをクリック（管理者）。");
                return;
            }
        }

        // 2. クリックされたブロックが看板かどうかをチェック
        if (!(clickedBlock.getState() instanceof Sign)) {
            plugin.getLogger().info("[InteractDebug] クリックされたブロックが看板ではないためスキップ: " + clickedBlock.getType());
            return;
        }

        // ここでイベントをキャンセルする前に、スニーク状態とショップの有無をチェックする

        Location signLoc = clickedBlock.getLocation();
        ShopData shopData = shopManager.getShopBySignLocation(signLoc);

        // 既存のショップの場合（購入処理または管理者操作）
        if (shopData != null) {
            event.setCancelled(true); // 既存ショップの看板クリックは常にキャンセルして編集モードに入らないようにする
            plugin.getLogger().info("[Interact] 既存ショップの看板クリック: " + player.getName() + ", ショップID: " + shopData.getShopId());
            handleExistingShop(event, shopData); // 既存ショップの処理へ移譲
            return;
        }

        // 新しいショップを作成する場合 (看板設置後の右クリック)
        // ★スニークしていない場合は通常の看板編集を許可し、イベントをキャンセルしない
        if (!player.isSneaking()) {
            plugin.getLogger().info("[Interact] " + player.getName() + " がスニークせずに通常の看板編集を行います。");
            // イベントをキャンセルしないことで、Minecraft標準の看板編集UIが表示される
            return;
        }

        // スニークしている場合、ショップ作成フローに進むのでイベントをキャンセル
        event.setCancelled(true);
        plugin.getLogger().info("[Interact] " + player.getName() + " がスニークして新しいショップ作成フロー開始。");

        BlockData blockData = clickedBlock.getBlockData();
        Block attachedBlock = null;

        if (blockData instanceof WallSign) {
            WallSign wallSign = (WallSign) blockData;
            attachedBlock = clickedBlock.getRelative(wallSign.getFacing().getOppositeFace());
            plugin.getLogger().info("[Interact] 壁看板検出。接続先ブロック: " + (attachedBlock != null ? attachedBlock.getType() : "null") +
                    ", 向き: " + wallSign.getFacing());
        } else { // 立て看板など
            player.sendMessage(ChatColor.RED + "ショップ看板は壁に設置された看板を使用してください。");
            plugin.getLogger().info("[Interact] " + player.getName() + " が立て看板でショップ作成を試みました。ブロックタイプ: " + clickedBlock.getType());
            return;
        }

        if (attachedBlock == null || (attachedBlock.getType() != Material.CHEST && attachedBlock.getType() != Material.TRAPPED_CHEST)) {
            player.sendMessage(ChatColor.RED + "ショップを作成するには、看板をチェストに貼り付けてください。");
            plugin.getLogger().info("[Interact] " + player.getName() + " がチェストに貼り付いていない看板でショップ作成を試みました。");
            return;
        }

        // チェストが既にショップとして使われているか確認
        if (shopManager.getShopByChestLocation(attachedBlock.getLocation()) != null) {
            player.sendMessage(ChatColor.RED + "このチェストは既にショップとして使われています。");
            plugin.getLogger().info("[Interact] " + player.getName() + " が既存のショップチェストでショップ作成を試みました。");
            return;
        }

        ItemStack itemInHand = player.getInventory().getItemInMainHand();
        plugin.getLogger().info("[Interact] アイテムチェック - タイプ: " + itemInHand.getType() +
                ", 個数: " + itemInHand.getAmount() +
                ", 名前: " + getItemDisplayName(itemInHand));

        if (itemInHand.getType() == Material.AIR) {
            player.sendMessage(ChatColor.RED + "ショップにするアイテムを持って右クリックしてください。");
            plugin.getLogger().info("[Interact] " + player.getName() + " がアイテムを持たずにショップ作成を試みました。");
            return;
        }

        // ★アイテムを1個消費 (ここで消費し、キャンセル時に返却する)
        if (itemInHand.getAmount() < 1) { // 念のため、量が1未満でないか確認
            player.sendMessage(ChatColor.RED + "ショップ作成には、手に持っているアイテムが1個以上必要です。");
            plugin.getLogger().info("[Interact] " + player.getName() + " がアイテム数が足りずにショップ作成を試みました。");
            return;
        }
        ItemStack consumedItem = itemInHand.clone();
        consumedItem.setAmount(1);
        player.getInventory().removeItem(consumedItem); // アイテムを1個消費
        player.updateInventory(); // インベントリを更新してプレイヤーに反映
        plugin.getLogger().info("[Interact] " + player.getName() + " がショップ作成のためにアイテムを1個消費しました: " + getItemDisplayName(itemInHand));

        player.sendMessage(ChatColor.YELLOW + getItemDisplayName(itemInHand) + "を何円で売りますか？");
        player.sendMessage(ChatColor.GRAY + "1分以内に数値を入力してください。(キャンセルするには 'cancel' と入力)");
        shopManager.addShopCreationState(player.getUniqueId(), new ShopCreationState(attachedBlock.getLocation(), clickedBlock.getLocation(), itemInHand.clone())); // 消費したアイテムを状態に保存
        schedulePriceInputTimeout(player, attachedBlock.getLocation());
        plugin.getLogger().info("[Interact] " + player.getName() + " がショップ作成の価格入力フェーズに入りました。ShopCreationState登録済み。");
    }

    // handleExistingShop メソッドを onPlayerInteract から分離
    private void handleExistingShop(PlayerInteractEvent event, ShopData shopData) {
        Player player = event.getPlayer();
        // 管理者かどうか確認
        if (player.getUniqueId().equals(shopData.getOwnerUUID())) {
            // 管理者による右クリック：ショップの価格変更
            ItemStack itemInHand = player.getInventory().getItemInMainHand();
            if (itemInHand.getType() != Material.AIR && shopData.getSellingItem().isSimilar(itemInHand)) {
                player.sendMessage(ChatColor.YELLOW + getItemDisplayName(itemInHand) + " の新しい価格を決めてください。(キャンセルするには 'cancel' と入力)");
                player.sendMessage(ChatColor.GRAY + "この入力は60秒でタイムアウトします。");
                shopManager.addShopCreationState(player.getUniqueId(), new ShopCreationState(shopData.getChestLocation(), shopData.getSignLocation(), itemInHand.clone(), shopData.getPricePerItem()));
                schedulePriceInputTimeout(player, shopData.getChestLocation());
                plugin.getLogger().info("[ExistingShop] " + player.getName() + " がショップの価格変更を開始しました。");
                return;
            }

            // 管理者による右クリック（アイテムを持っていない、または異なるアイテムの場合）：ショップ情報の表示
            player.sendMessage(ChatColor.AQUA + "--- ショップ情報 ---");
            player.sendMessage(ChatColor.GOLD + "アイテム: " + getItemDisplayName(shopData.getSellingItem()));
            player.sendMessage(ChatColor.GOLD + "現在の価格: " + shopData.getPricePerItem() + "円/個");
            player.sendMessage(ChatColor.GOLD + "在庫: " + shopManager.getChestItemAmount(shopData.getChestLocation(), shopData.getSellingItem()) + "個");
            player.sendMessage(ChatColor.GOLD + "管理者: " + shopData.getOwnerName());
            player.sendMessage(ChatColor.YELLOW + "販売アイテムを持って右クリックすると価格を変更できます。");
            return;
        }

        // 管理者以外による右クリック：購入処理 (スニークは不要)
        int currentStock = shopManager.getChestItemAmount(shopData.getChestLocation(), shopData.getSellingItem());
        if (currentStock <= 0) {
            player.sendMessage(ChatColor.RED + "このショップは現在在庫切れです。");
            plugin.getLogger().info("[ExistingShop] " + player.getName() + " が在庫切れのショップから購入を試みました。");
            return;
        }

        player.sendMessage(ChatColor.YELLOW + "何個購入しますか？ (キャンセルするには 'cancel' と入力)");
        player.sendMessage(ChatColor.GRAY + "この入力は60秒でタイムアウトします。");
        shopManager.addShopCreationState(player.getUniqueId(), new ShopCreationState(shopData.getChestLocation(), shopData.getSignLocation(), shopData.getSellingItem().clone(), shopData.getPricePerItem()));
        schedulePurchaseInputTimeout(player, shopData.getChestLocation());
        plugin.getLogger().info("[ExistingShop] " + player.getName() + " がショップ購入を開始しました。");
    }


    /**
     * 看板が設置された直後のテキスト変更イベントを保護する
     */
    @EventHandler
    public void onSignChange(SignChangeEvent event) {
        Player player = event.getPlayer();
        Location signLoc = event.getBlock().getLocation();
        ShopData shopData = shopManager.getShopBySignLocation(signLoc);
        ShopCreationState state = shopManager.getShopCreationState(player.getUniqueId());

        plugin.getLogger().info("[SignChange] " + player.getName() + " が看板を編集しようとしています。");

        // ショップ作成中のプレイヤーであれば、チャット入力で看板を更新するため、このイベントはキャンセル
        // ただし、ShopCreationStateの看板位置が現在の看板位置と一致している場合のみ
        if (state != null && state.getSignLocation().equals(signLoc)) {
            event.setCancelled(true);
            plugin.getLogger().info("[SignChange] " + player.getName() + " がショップ作成中の看板を編集しようとしています (キャンセル)。");
            return;
        }

        // 既存のショップの看板の場合
        if (shopData != null) {
            // 作成者以外の編集を防ぐ
            if (!player.getUniqueId().equals(shopData.getOwnerUUID())) {
                event.setCancelled(true);
                plugin.getLogger().info("[SignChange] " + player.getName() + " が他人のショップ看板の編集を試み、キャンセルされました。");
                player.sendMessage(ChatColor.RED + "このショップの看板は編集できません。");
                return;
            }
            // 作成者による編集も防ぐ（システムによる更新のみ許可）
            event.setCancelled(true);
            plugin.getLogger().info("[SignChange] " + player.getName() + " が既存ショップの看板編集を試み、キャンセルされました。");
            player.sendMessage(ChatColor.RED + "ショップの看板は編集できません。");
        } else {
            plugin.getLogger().info("[SignChange] " + player.getName() + " が通常の看板を編集しています。");
        }
    }


    /**
     * プレイヤーがチャットで価格や購入個数を入力したときの処理
     * AsyncPlayerChatEventは非同期で発生するため、Bukkit APIへのアクセスは同期タスクにディスパッチする。
     */
    @EventHandler
    public void onAsyncPlayerChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        String message = event.getMessage();

        ShopCreationState state = shopManager.getShopCreationState(player.getUniqueId());
        plugin.getLogger().info("[Chat] プレイヤー=" + player.getName() + ", メッセージ=" + message + ", ショップ状態=" + (state != null ? "あり" : "なし"));

        if (state == null) {
            plugin.getLogger().info("[ChatDebug] 状態がnullのため処理スキップ。");
            return; // ショップ作成/購入の入力待ちではない
        }

        event.setCancelled(true); // チャットをキャンセルしてサーバーチャットに流さない

        // ★キャンセル時のアイテム返却ロジックを追加
        if (message.equalsIgnoreCase("cancel")) {
            shopManager.removeShopCreationState(player.getUniqueId());
            player.sendMessage(ChatColor.RED + "操作をキャンセルしました。");
            plugin.getLogger().info("[Chat] " + player.getName() + " がショップ操作をキャンセルしました。");

            // ショップ作成モードの場合のみ、アイテムを返却
            // ShopCreationStateの価格がまだ設定されていない場合（pricePerItem == null）は作成モード
            if (state.getPricePerItem() == null) {
                ItemStack itemToReturn = state.getSellingItem().clone(); // 消費したアイテムのタイプ
                itemToReturn.setAmount(1); // 1個だけ戻す
                player.getInventory().addItem(itemToReturn);
                player.updateInventory();
                player.sendMessage(ChatColor.YELLOW + "ショップ作成に消費したアイテムが手元に戻りました。");
                plugin.getLogger().info("[Chat] " + player.getName() + " がショップ作成をキャンセルし、アイテムを返却しました: " + getItemDisplayName(itemToReturn));
            }
            return;
        }

        // 価格入力中かどうか (state.isPriceSet() で判断)
        if (!state.isPriceSet()) { // 価格がまだ設定されていない場合（新規作成または価格変更）
            double price;
            try {
                price = Double.parseDouble(message);
                if (price <= 0) {
                    player.sendMessage(ChatColor.RED + "価格は0より大きい数値を入力してください。");
                    plugin.getLogger().info("[Chat] 無効な価格入力: " + price);
                    return;
                }
                if (Math.round(price * 100) / 100.0 != price) {
                    player.sendMessage(ChatColor.RED + "価格は小数点以下2桁まで入力できます。");
                    plugin.getLogger().info("[Chat] 無効な価格入力: 3桁以上の小数点 " + price);
                    return;
                }

            } catch (NumberFormatException e) {
                player.sendMessage(ChatColor.RED + "無効な価格です。数値を入力してください。");
                plugin.getLogger().info("[Chat] 無効な価格入力（数値以外）: " + message);
                return;
            }

            // MinecraftのAPIを操作するため、同期スレッドにディスパッチ
            final double finalPrice = price;
            Bukkit.getScheduler().runTask(plugin, () -> {
                ShopData existingShop = shopManager.getShopByChestLocation(state.getChestLocation());
                // 価格更新モードの場合 (既存ショップかつオーナーが操作、かつ看板位置も一致)
                // isPriceSet()は、ShopCreationStateのコンストラクタで価格が設定されたかどうかで判断
                if (existingShop != null && existingShop.getOwnerUUID().equals(player.getUniqueId()) && existingShop.getSignLocation().equals(state.getSignLocation())) {
                    plugin.getLogger().info("[Chat] 既存ショップの価格更新を開始: " + existingShop.getShopId());
                    shopManager.updateShopPrice(existingShop.getShopId(), finalPrice); // この中でupdateSignが呼ばれる
                    shopManager.removeShopCreationState(player.getUniqueId());
                    player.sendMessage(ChatColor.GREEN + getItemDisplayName(state.getSellingItem()) + " の価格を " + String.format("%.0f", finalPrice) + "円/個 に変更しました！");
                    player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.0f);
                    plugin.getLogger().info("[Chat] " + player.getName() + " がショップの価格を更新しました: " + existingShop.getShopId() + " -> " + finalPrice);
                } else {
                    // 新しいショップの作成
                    String shopId = UUID.randomUUID().toString();
                    ShopData newShop = new ShopData(shopId, player.getUniqueId(), player.getName(), state.getChestLocation(), state.getSignLocation(), state.getSellingItem(), finalPrice, null);
                    shopManager.createShop(newShop); // この中でupdateSignとspawnFloatingItemが呼ばれる
                    shopManager.removeShopCreationState(player.getUniqueId());
                    player.sendMessage(ChatColor.GREEN + getItemDisplayName(state.getSellingItem()) + " のショップを価格 " + String.format("%.0f", finalPrice) + "円/個 で作成しました！");
                    player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.0f);
                    plugin.getLogger().info("[Chat] " + player.getName() + " が新しいショップを作成しました: " + shopId + ", 価格: " + finalPrice);
                }
            });

        } else { // 購入個数入力中と判断（価格は既にstate.getPricePerItem()で設定済み）
            int quantity;
            try {
                quantity = Integer.parseInt(message);
                if (quantity <= 0) {
                    player.sendMessage(ChatColor.RED + "購入個数は1以上の整数を入力してください。");
                    return;
                }
            } catch (NumberFormatException e) {
                player.sendMessage(ChatColor.RED + "無効な個数です。整数を入力してください。");
                return;
            }

            final int finalQuantity = quantity;
            Bukkit.getScheduler().runTask(plugin, () -> {
                ShopData shopData = shopManager.getShopByChestLocation(state.getChestLocation());
                if (shopData == null) {
                    player.sendMessage(ChatColor.RED + "ショップが見つかりませんでした。");
                    shopManager.removeShopCreationState(player.getUniqueId());
                    plugin.getLogger().warning("[Chat] " + player.getName() + " が購入を試みたショップが見つかりませんでした。");
                    return;
                }

                int currentStock = shopManager.getChestItemAmount(shopData.getChestLocation(), shopData.getSellingItem());
                if (currentStock < finalQuantity) {
                    player.sendMessage(ChatColor.RED + "ショップの在庫が足りません！ 現在の在庫: " + currentStock + "個");
                    plugin.getLogger().info("[Chat] " + player.getName() + " の購入失敗: 在庫不足 (" + currentStock + "個 vs " + finalQuantity + "個)");
                    return;
                }

                double totalPrice = shopData.getPricePerItem() * finalQuantity;
                if (databaseManager.getBalance(player.getUniqueId()) < totalPrice) {
                    player.sendMessage(ChatColor.RED + "所持金が足りません！ 現在の所持金: " + databaseManager.getBalance(player.getUniqueId()) + "円");
                    plugin.getLogger().info("[Chat] " + player.getName() + " の購入失敗: 所持金不足 (" + databaseManager.getBalance(player.getUniqueId()) + "円 vs " + totalPrice + "円)");
                    return;
                }

                // アイテムをプレイヤーに付与
                ItemStack purchasedItem = shopData.getSellingItem().clone();
                purchasedItem.setAmount(finalQuantity);
                player.getInventory().addItem(purchasedItem);

                // チェストからアイテムを削除
                removeItemsFromChest(shopData.getChestLocation(), shopData.getSellingItem(), finalQuantity);

                // 購入者の所持金を減らす
                databaseManager.removeBalance(player.getUniqueId(), totalPrice);

                // ショップオーナーへお金を送金する処理
                Player owner = Bukkit.getPlayer(shopData.getOwnerUUID());
                if (owner != null && owner.isOnline()) {
                    databaseManager.addBalance(shopData.getOwnerUUID(), totalPrice);
                    owner.sendMessage(ChatColor.GREEN + player.getName() + " があなたのショップから " + getItemDisplayName(shopData.getSellingItem()) + " を " + finalQuantity + "個購入しました！ (" + totalPrice + "円)");
                    plugin.getLogger().info("[Chat] " + player.getName() + " がショップから購入し、オーナー " + owner.getName() + " に " + totalPrice + "円が入金されました。");
                } else {
                    plugin.getLogger().log(Level.WARNING, "オフラインオーナー " + shopData.getOwnerName() + " (UUID: " + shopData.getOwnerUUID() + ") への売上 " + totalPrice + "円を記録します。");
                    databaseManager.addBalance(shopData.getOwnerUUID(), totalPrice);
                }

                player.sendMessage(ChatColor.GREEN + getItemDisplayName(shopData.getSellingItem()) + " を " + finalQuantity + "個 購入しました。 " + String.format("%.0f", totalPrice) + "円を支払いました。");
                shopManager.removeShopCreationState(player.getUniqueId());
                player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.0f);

                // 在庫が減少したので看板を更新する
                shopManager.updateSign(shopData);
            });
        }
    }

    /**
     * ブロックが破壊されたときの処理
     * ショップのチェストまたは看板が壊されたらショップを削除
     */
    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block brokenBlock = event.getBlock();
        Location brokenLoc = brokenBlock.getLocation();

        ShopData shopData = null;

        // チェストが壊された場合
        if (brokenBlock.getType() == Material.CHEST || brokenBlock.getType() == Material.TRAPPED_CHEST) {
            shopData = shopManager.getShopByChestLocation(brokenLoc);
        }
        // 看板が壊された場合
        else if (brokenBlock.getState() instanceof Sign) {
            shopData = shopManager.getShopBySignLocation(brokenLoc);
        }

        if (shopData != null) {
            if (!player.getUniqueId().equals(shopData.getOwnerUUID())) {
                event.setCancelled(true);
                player.sendMessage(ChatColor.RED + "このショップを壊すことはできません。");
                return;
            }

            // イベントをキャンセルせずに、ショップを削除
            shopManager.deleteShop(shopData.getShopId());
            player.sendMessage(ChatColor.GREEN + "ショップを削除しました。");
            plugin.getLogger().info(player.getName() + " がショップを削除しました: " + shopData.getShopId());
        }
    }

    // 価格入力のタイムアウトをスケジュールする
    private void schedulePriceInputTimeout(Player player, Location chestLocation) {
        new BukkitRunnable() {
            @Override
            public void run() {
                ShopCreationState state = shopManager.getShopCreationState(player.getUniqueId());
                if (state != null && state.getChestLocation().equals(chestLocation) && !state.isPriceSet() && // pricePerItemがnullの場合
                        System.currentTimeMillis() - state.getStartTime() >= 60 * 1000) {
                    shopManager.removeShopCreationState(player.getUniqueId());
                    player.sendMessage(ChatColor.RED + "ショップ作成入力がタイムアウトしました。");
                    plugin.getLogger().info(player.getName() + " のショップ作成入力がタイムアウトしました。");

                    // ★タイムアウト時にアイテムを返却
                    ItemStack itemToReturn = state.getSellingItem().clone();
                    itemToReturn.setAmount(1);
                    player.getInventory().addItem(itemToReturn);
                    player.updateInventory();
                    player.sendMessage(ChatColor.YELLOW + "ショップ作成に消費したアイテムが手元に戻りました。");
                    plugin.getLogger().info("[Timeout] " + player.getName() + " のショップ作成がタイムアウトし、アイテムを返却しました: " + getItemDisplayName(itemToReturn));
                }
            }
        }.runTaskLater(plugin, 20L * 60); // 60秒後にタイムアウト
    }

    // 購入個数入力のタイムアウトをスケジュールする
    private void schedulePurchaseInputTimeout(Player player, Location chestLocation) {
        new BukkitRunnable() {
            @Override
            public void run() {
                ShopCreationState state = shopManager.getShopCreationState(player.getUniqueId());
                if (state != null && state.getChestLocation().equals(chestLocation) && state.isPriceSet() && // pricePerItemがnullでない場合
                        System.currentTimeMillis() - state.getStartTime() >= 60 * 1000) {
                    shopManager.removeShopCreationState(player.getUniqueId());
                    player.sendMessage(ChatColor.RED + "購入入力がタイムアウトしました。");
                    plugin.getLogger().info(player.getName() + " のショップ購入入力がタイムアウトしました。");
                    // 購入モードではアイテム消費がないので返却不要
                }
            }
        }.runTaskLater(plugin, 20L * 60); // 60秒後にタイムアウト
    }

    // チェストから特定のアイテムを削除
    private void removeItemsFromChest(Location chestLocation, ItemStack itemToRemove, int quantity) {
        Block block = chestLocation.getBlock();
        if (!(block.getState() instanceof Chest)) {
            plugin.getLogger().warning("[RemoveItems] チェストが見つかりません at " + chestLocation);
            return;
        }
        Chest chest = (Chest) block.getState();
        Inventory inv = chest.getInventory();

        int removed = 0;
        ItemStack[] contents = inv.getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack item = contents[i];
            if (item != null && item.isSimilar(itemToRemove)) {
                int currentAmount = item.getAmount();
                int toRemove = Math.min(currentAmount, quantity - removed);
                item.setAmount(currentAmount - toRemove);
                if (item.getAmount() <= 0) {
                    inv.setItem(i, null);
                } else {
                    inv.setItem(i, item);
                }
                removed += toRemove;
                if (removed >= quantity) {
                    break;
                }
            }
        }
        plugin.getLogger().info("[RemoveItems] チェストからアイテムを削除しました: " + getItemDisplayName(itemToRemove) + " x " + removed + " (目標: " + quantity + ")");
    }

    // アイテムの表示名を取得するヘルパーメソッド
    private String getItemDisplayName(ItemStack item) {
        if (item.hasItemMeta() && item.getItemMeta().hasDisplayName()) {
            return item.getItemMeta().getDisplayName();
        }

        // Minecraftのデフォルトの翻訳を使用
        return item.getI18NDisplayName();
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof Chest)) {
            return;
        }

        Chest chest = (Chest) event.getInventory().getHolder();
        updateShopIfNeeded(chest);
    }

    @EventHandler
    public void onInventoryMoveItem(InventoryMoveItemEvent event) {
        if (event.getSource().getHolder() instanceof Chest) {
            updateShopIfNeeded((Chest) event.getSource().getHolder());
        }
        if (event.getDestination().getHolder() instanceof Chest) {
            updateShopIfNeeded((Chest) event.getDestination().getHolder());
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getInventory().getHolder() instanceof Chest) {
            // 非同期で更新を行う（1tick後）
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (event.getInventory().getHolder() instanceof Chest) { // Task内で再度Holderをチェック
                    updateShopIfNeeded((Chest) event.getInventory().getHolder());
                }
            }, 1L);
        }
    }

    private void updateShopIfNeeded(Chest chest) {
        Location chestLoc = chest.getLocation();
        ShopData shopData = shopManager.getShopByChestLocation(chestLoc);

        if (shopData != null) {
            // 在庫数を更新
            shopManager.updateSign(shopData);
            plugin.getLogger().info("ショップの在庫変更を検出、看板を更新しました。");
        }
    }
}