package com.Bluehat_R.shop; // パッケージ名を確認

import com.Bluehat_R.economys.EconomyPlugin;
import com.Bluehat_R.economys.DatabaseManager;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.block.Sign;
import org.bukkit.entity.Item; // Itemエンティティ用
import org.bukkit.entity.Entity; // Entityもインポート
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.block.data.type.WallSign;
import org.bukkit.NamespacedKey;
import org.bukkit.Material; // ★追加: Materialをインポート！

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.HashMap;
import org.bukkit.World; // Worldをインポート

public class ShopManager {

    private final EconomyPlugin plugin;
    private final DatabaseManager databaseManager;
    private final Map<String, ShopData> activeShops = new ConcurrentHashMap<>();
    private final Map<Location, String> chestToShopIdMap = new ConcurrentHashMap<>();
    private final Map<Location, String> signToShopIdMap = new ConcurrentHashMap<>();

    private final Map<UUID, ShopCreationState> shopCreationStates = new ConcurrentHashMap<>();

    private final Map<String, Integer> floatingItemRotationTasks = new ConcurrentHashMap<>();

    private final NamespacedKey shopIdKey;

    public ShopManager(EconomyPlugin plugin, DatabaseManager databaseManager) {
        this.plugin = plugin;
        this.databaseManager = databaseManager;
        this.shopIdKey = new NamespacedKey(plugin, "shop_id");

        createShopTable();
    }

    private void createShopTable() {
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = databaseManager.getConnection();
            String sql = "CREATE TABLE IF NOT EXISTS shops (" +
                    "shop_id VARCHAR(36) PRIMARY KEY NOT NULL," +
                    "owner_uuid VARCHAR(36) NOT NULL," +
                    "owner_name VARCHAR(16) NOT NULL," +
                    "chest_world VARCHAR(36) NOT NULL," +
                    "chest_x INT NOT NULL," +
                    "chest_y INT NOT NULL," +
                    "chest_z INT NOT NULL," +
                    "sign_world VARCHAR(36) NOT NULL," +
                    "sign_x INT NOT NULL," +
                    "sign_y INT NOT NULL," +
                    "sign_z INT NOT NULL," +
                    "selling_item_material VARCHAR(64) NOT NULL," +
                    "selling_item_data TEXT," +
                    "price_per_item DOUBLE NOT NULL," +
                    "floating_item_entity_id VARCHAR(36)" +
                    ");";
            ps = conn.prepareStatement(sql);
            ps.executeUpdate();
            plugin.getLogger().info("shops テーブルを作成しました。");
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "shops テーブルの作成中にエラーが発生しました！", ex);
        } finally {
            try {
                if (ps != null) ps.close();
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "リソースのクローズ中にエラーが発生しました！", ex);
            }
        }
    }

    public void loadAllShops() {
        plugin.getLogger().info("全てのショップをロード中です...");
        activeShops.clear();
        chestToShopIdMap.clear();
        signToShopIdMap.clear();

        // 既存の浮遊アイテム（Itemエンティティ）をすべて削除する
        // サーバー起動時に、以前のセッションで残った浮遊アイテムを削除する処理
        // これは、ショップデータロード後に、各ショップに紐づくアイテムを再生成するために行われる
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity instanceof Item) {
                    // ここで、このItemエンティティがショップの浮遊アイテムであるかどうかを識別する必要がある。
                    // 例: PersistentDataContainerにショップIDを保存しておくなど
                    // 現状ではItemエンティティ全体を削除すると、他のドロップアイテムも消える可能性があるため注意が必要。
                    // 一時的にArmorStandのままにしておくか、NBTタグでショップアイテムを識別する実装が必要。
                    // 今回は一旦、ShopDataに紐づくfloatingItemEntityIdを使って削除するように変更したので、この全体削除は削除。
                    // 代わりに、ロード時にshopData.getFloatingItemEntityId()がnullでなければremoveFloatingItem()を呼ぶようにする
                }
            }
        }

        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = databaseManager.getConnection();
            String sql = "SELECT * FROM shops;";
            ps = conn.prepareStatement(sql);
            rs = ps.executeQuery();

            while (rs.next()) {
                String shopId = rs.getString("shop_id");
                UUID ownerUUID = UUID.fromString(rs.getString("owner_uuid"));
                String ownerName = rs.getString("owner_name");

                Location chestLoc = new Location(
                        Bukkit.getWorld(rs.getString("chest_world")),
                        rs.getInt("chest_x"),
                        rs.getInt("chest_y"),
                        rs.getInt("chest_z")
                );
                Location signLoc = new Location(
                        Bukkit.getWorld(rs.getString("sign_world")),
                        rs.getInt("sign_x"),
                        rs.getInt("sign_y"),
                        rs.getInt("sign_z")
                );

                // チェストと看板のブロックが存在するか確認（ワールドが存在するかどうかも含む）
                if (chestLoc.getWorld() == null || !chestLoc.getBlock().getType().toString().contains("CHEST")) {
                    plugin.getLogger().warning("ショップID " + shopId + " のチェストが見つからないか、チェストではありません。スキップします。");
                    continue;
                }
                if (signLoc.getWorld() == null || !(signLoc.getBlock().getState() instanceof Sign)) {
                    plugin.getLogger().warning("ショップID " + shopId + " の看板が見つからないか、看板ではありません。スキップします。");
                    continue;
                }

                ItemStack sellingItem = new ItemStack(Material.valueOf(rs.getString("selling_item_material")));
                // TODO: 複雑なアイテムの場合はselling_item_dataからアイテムメタを復元するロジックが必要

                double pricePerItem = rs.getDouble("price_per_item");
                UUID floatingItemEntityId = rs.getString("floating_item_entity_id") != null ? UUID.fromString(rs.getString("floating_item_entity_id")) : null;

                ShopData shopData = new ShopData(shopId, ownerUUID, ownerName, chestLoc, signLoc, sellingItem, pricePerItem, floatingItemEntityId);
                activeShops.put(shopId, shopData);
                chestToShopIdMap.put(chestLoc, shopId);
                signToShopIdMap.put(signLoc, shopId);

                plugin.getLogger().info("ショップロード済み: " + shopId + " (" + ownerName + ")");
            }

            // すべてのショップデータを読み込んだ後、浮遊アイテムを生成
            // 少し遅延を入れてワールドが完全にロードされてから実行
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                for (ShopData shopData : activeShops.values()) {
                    updateSign(shopData); // 看板の更新と浮遊アイテムの生成（ここがエラーの原因だった）
                    plugin.getLogger().info("ショップの浮遊アイテムを再生成と看板更新: " + shopData.getShopId());
                }
            }, 40L); // 2秒後に実行（40ticks = 2秒）

        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "ショップデータのロード中にエラーが発生しました！", ex);
        } finally {
            try {
                if (rs != null) rs.close();
                if (ps != null) ps.close();
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "リソースのクローズ中にエラーが発生しました！", ex);
            }
        }
    }

    /**
     * ショップを作成する
     * @param shopData ショップデータ
     */
    public void createShop(ShopData shopData) {
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = databaseManager.getConnection();
            String sql = "INSERT INTO shops (shop_id, owner_uuid, owner_name, chest_world, chest_x, chest_y, chest_z, sign_world, sign_x, sign_y, sign_z, selling_item_material, selling_item_data, price_per_item, floating_item_entity_id) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?);";
            ps = conn.prepareStatement(sql);
            ps.setString(1, shopData.getShopId());
            ps.setString(2, shopData.getOwnerUUID().toString());
            ps.setString(3, shopData.getOwnerName());
            ps.setString(4, shopData.getChestLocation().getWorld().getName());
            ps.setInt(5, shopData.getChestLocation().getBlockX());
            ps.setInt(6, shopData.getChestLocation().getBlockY());
            ps.setInt(7, shopData.getChestLocation().getBlockZ());
            ps.setString(8, shopData.getSignLocation().getWorld().getName());
            ps.setInt(9, shopData.getSignLocation().getBlockX());
            ps.setInt(10, shopData.getSignLocation().getBlockY());
            ps.setInt(11, shopData.getSignLocation().getBlockZ());
            ps.setString(12, shopData.getSellingItem().getType().name());
            ps.setString(13, ""); // TODO: 複雑なアイテムデータはここに保存
            ps.setDouble(14, shopData.getPricePerItem());
            ps.setString(15, shopData.getFloatingItemEntityId() != null ? shopData.getFloatingItemEntityId().toString() : null);
            ps.executeUpdate();

            activeShops.put(shopData.getShopId(), shopData);
            chestToShopIdMap.put(shopData.getChestLocation(), shopData.getShopId());
            signToShopIdMap.put(shopData.getSignLocation(), shopData.getShopId());

            updateSign(shopData); // 看板を更新 (この中で浮遊アイテムもスポーン)

            plugin.getLogger().info("ショップ作成済み: " + shopData.getShopId());
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "ショップの作成中にエラーが発生しました！", ex);
        } finally {
            try {
                if (ps != null) ps.close();
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "リソースのクローズ中にエラーが発生しました！", ex);
            }
        }
    }

    /**
     * ショップを削除する
     * @param shopId 削除するショップのID
     */
    public void deleteShop(String shopId) {
        ShopData shopData = activeShops.get(shopId);
        if (shopData == null) return;

        // 浮遊アイテムを先に削除
        removeFloatingItem(shopData);

        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = databaseManager.getConnection();
            String sql = "DELETE FROM shops WHERE shop_id = ?;";
            ps = conn.prepareStatement(sql);
            ps.setString(1, shopId);
            ps.executeUpdate();

            activeShops.remove(shopId);
            chestToShopIdMap.remove(shopData.getChestLocation());
            signToShopIdMap.remove(shopData.getSignLocation());
            clearSign(shopData); // 看板をクリア (DB削除後)

            plugin.getLogger().info("ショップ削除済み: " + shopId);
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "ショップの削除中にエラーが発生しました！", ex);
        } finally {
            try {
                if (ps != null) ps.close();
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "リソースのクローズ中にエラーが発生しました！", ex);
            }
        }
    }

    /**
     * 特定のチェストの場所からショップデータを取得する
     * @param location チェストのLocation
     * @return 該当するShopData、存在しない場合はnull
     */
    public ShopData getShopByChestLocation(Location location) {
        String shopId = chestToShopIdMap.get(location);
        return shopId != null ? activeShops.get(shopId) : null;
    }

    /**
     * 特定の看板の場所からショップデータを取得する
     * @param location 看板のLocation
     * @return 該当するShopData、存在しない場合はnull
     */
    public ShopData getShopBySignLocation(Location location) {
        String shopId = signToShopIdMap.get(location);
        return shopId != null ? activeShops.get(shopId) : null;
    }

    // --- 浮遊アイテム関連 ---
    // spawnFloatingItem は updateSign から呼ばれるように変更
    // private void spawnFloatingItem(ShopData shopData) {} // このメソッドはupdateSign内で処理されるため削除
    // このメソッドはもう呼ばれないので削除する。

    public void removeFloatingItem(ShopData shopData) {
        if (shopData.getFloatingItemEntityId() != null) {
            Entity entity = Bukkit.getEntity(shopData.getFloatingItemEntityId());
            if (entity instanceof Item) {
                entity.remove();
            }
            // 既存の回転タスクをキャンセル
            if (floatingItemRotationTasks.containsKey(shopData.getShopId())) {
                Bukkit.getScheduler().cancelTask(floatingItemRotationTasks.get(shopData.getShopId()));
                floatingItemRotationTasks.remove(shopData.getShopId());
            }
        }
    }

    // --- 看板関連 ---
    public void updateSign(ShopData shopData) {
        Block block = shopData.getSignLocation().getBlock();
        if (!(block.getState() instanceof Sign)) {
            plugin.getLogger().warning("updateSign: 看板が見つかりません at " + shopData.getSignLocation());
            return;
        }
        Sign sign = (Sign) block.getState();
        int stock = getChestItemAmount(shopData.getChestLocation(), shopData.getSellingItem());

        // 看板のテキストを更新 (黒文字、日本語表記)
        sign.setLine(0, ChatColor.BLACK + getItemDisplayName(shopData.getSellingItem())); // アイテム名
        sign.setLine(1, ChatColor.BLACK + "個数: " + stock + "個"); // 個数
        sign.setLine(2, ChatColor.BLACK + "価格: " + String.format("%.0f円/個", shopData.getPricePerItem())); // 価格はDoubleのまま表示
        sign.setLine(3, ChatColor.BLACK + "作成者: " + shopData.getOwnerName()); // 作成者
        sign.update(); // 看板を更新してプレイヤーに反映

        // 浮遊アイテムの更新または再スポーン
        Location itemLoc = shopData.getChestLocation().clone().add(0.5, 0.4, 0.5); // チェストの中央上部に調整

        // 既存の浮遊アイテムを削除
        removeFloatingItem(shopData);

        // 新しい浮遊アイテムをスポーン
        Item floatingItem = itemLoc.getWorld().dropItem(itemLoc, shopData.getSellingItem().clone());
        floatingItem.setGravity(false);
        floatingItem.setPickupDelay(Integer.MAX_VALUE);
        floatingItem.setInvulnerable(true);

        shopData.setFloatingItemEntityId(floatingItem.getUniqueId());
        updateShopFloatingItemEntityId(shopData.getShopId(), floatingItem.getUniqueId());

        // 回転アニメーション
        int taskId = new BukkitRunnable() {
            @Override
            public void run() {
                if (!floatingItem.isValid() || floatingItem.isDead()) {
                    this.cancel();
                    floatingItemRotationTasks.remove(shopData.getShopId());
                    return;
                }
                Location loc = floatingItem.getLocation();
                loc.setYaw(loc.getYaw() + 5.0f); // Y軸を5度回転
                floatingItem.teleport(loc);
            }
        }.runTaskTimer(plugin, 1L, 1L).getTaskId();
        floatingItemRotationTasks.put(shopData.getShopId(), taskId);
    }

    private void clearSign(ShopData shopData) {
        Block signBlock = shopData.getSignLocation().getBlock();
        if (signBlock.getState() instanceof Sign) {
            Sign sign = (Sign) signBlock.getState();
            sign.setLine(0, "");
            sign.setLine(1, "");
            sign.setLine(2, "");
            sign.setLine(3, "");
            sign.update();
        }
    }

    // --- データベース更新ヘルパー ---
    public void updateShopFloatingItemEntityId(String shopId, UUID entityId) {
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = databaseManager.getConnection();
            String sql = "UPDATE shops SET floating_item_entity_id = ? WHERE shop_id = ?;";
            ps = conn.prepareStatement(sql);
            ps.setString(1, entityId != null ? entityId.toString() : null);
            ps.setString(2, shopId);
            ps.executeUpdate();
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "浮遊アイテムエンティティIDの更新中にエラーが発生しました！", ex);
        } finally {
            try {
                if (ps != null) ps.close();
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "リソースのクローズ中にエラーが発生しました！", ex);
            }
        }
    }

    public void updateShopPrice(String shopId, double newPrice) {
        ShopData shopData = activeShops.get(shopId);
        if (shopData == null) return;
        shopData.setPricePerItem(newPrice); // メモリ上のデータも更新

        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = databaseManager.getConnection();
            String sql = "UPDATE shops SET price_per_item = ? WHERE shop_id = ?;";
            ps = conn.prepareStatement(sql);
            ps.setDouble(1, newPrice);
            ps.setString(2, shopId);
            ps.executeUpdate();
            updateSign(shopData); // 価格変更を看板に反映
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "ショップ価格の更新中にエラーが発生しました！", ex);
        } finally {
            try {
                if (ps != null) ps.close();
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "リソースのクローズ中にエラーが発生しました！", ex);
            }
        }
    }

    // --- ショップ作成中のプレイヤーの状態管理 ---
    public void addShopCreationState(UUID playerUuid, ShopCreationState state) {
        shopCreationStates.put(playerUuid, state);
    }

    public ShopCreationState getShopCreationState(UUID playerUuid) {
        return shopCreationStates.get(playerUuid);
    }

    public void removeShopCreationState(UUID playerUuid) {
        shopCreationStates.remove(playerUuid);
    }

    // --- プラグイン停止時の処理 ---
    public void disableAllShops() {
        plugin.getLogger().info("全てのショップの浮遊アイテムを削除中です...");
        for (ShopData shopData : activeShops.values()) {
            removeFloatingItem(shopData); // 浮遊アイテムを削除
        }
        // 全ての回転タスクもキャンセル
        for (Integer taskId : floatingItemRotationTasks.values()) {
            Bukkit.getScheduler().cancelTask(taskId);
        }
        floatingItemRotationTasks.clear();
    }

    // アイテムの表示名を取得するヘルパーメソッド
    private String getItemDisplayName(ItemStack item) {
        if (item.hasItemMeta() && item.getItemMeta().hasDisplayName()) {
            return item.getItemMeta().getDisplayName();
        }
        return item.getI18NDisplayName();
    }

    public int getChestItemAmount(Location chestLocation, ItemStack itemType) {
        Block block = chestLocation.getBlock();
        if (!(block.getState() instanceof Chest)) {
            return 0;
        }
        Chest chest = (Chest) block.getState();
        int amount = 0;
        for (ItemStack item : chest.getInventory().getContents()) {
            if (item != null && item.isSimilar(itemType)) {
                amount += item.getAmount();
            }
        }
        return amount;
    }
}