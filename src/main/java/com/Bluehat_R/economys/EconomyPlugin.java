package com.Bluehat_R.economys;

import com.Bluehat_R.shop.ShopManager;   // ★追加
import com.Bluehat_R.shop.ShopListener;   // ★追加
import com.Bluehat_R.ranking.RankingCommand;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.bukkit.plugin.java.JavaPlugin;

public final class EconomyPlugin extends JavaPlugin {

    private DatabaseManager databaseManager;
    private PlayerListener playerListener;
    private TradeManager tradeManager;
    private ShopManager shopManager; // ★追加

    @Override
    public void onEnable() {
        // オークション管理クラスの初期化
        new com.Bluehat_R.audtion.AuctionManager(this);
        getLogger().info("EconomyPlugin has been enabled!");

        if (!getDataFolder().exists()) {
            getDataFolder().mkdirs();
        }

        databaseManager = new DatabaseManager(this);
        databaseManager.getConnection();
        databaseManager.createTables();
        getLogger().info("データベースの初期化が完了しました。");

        tradeManager = new TradeManager(this);
        getLogger().info("TradeManager を初期化しました。");

        playerListener = new PlayerListener(this);
        getServer().getPluginManager().registerEvents(playerListener, this);
        getLogger().info("PlayerListener を登録しました。");

        getServer().getPluginManager().registerEvents(new TradeGUIListener(this), this);
        getLogger().info("TradeGUIListener を登録しました。");

        // ★★★ここからショップ機能の初期化を追加★★★
        shopManager = new ShopManager(this, databaseManager); // ShopManagerを初期化
        shopManager.loadAllShops(); // 既存のショップをロードする（ShopManagerに実装）
        getServer().getPluginManager().registerEvents(new ShopListener(this, shopManager, databaseManager), this); // ShopListenerを登録
        getLogger().info("ShopManager と ShopListener を初期化しました。");
        // ★★★ここまで★★★

        getCommand("pay").setExecutor(new PayCommand(this));
        getLogger().info("/pay コマンドを登録しました。");
        getCommand("money").setExecutor(new MoneyCommand(this));
        getLogger().info("/money コマンドを登録しました。");
        getCommand("accept").setExecutor(new AcceptCommand(this));
        getLogger().info("/accept コマンドを登録しました。");
        getCommand("auction").setExecutor(new com.Bluehat_R.audtion.AuctionCommand(this));
        getLogger().info("/auction コマンドを登録しました。");
        getCommand("bid").setExecutor(new com.Bluehat_R.audtion.BidCommand(this));
        getLogger().info("/bid コマンドを登録しました。");
        getCommand("ranking").setExecutor(new RankingCommand(this));
        getLogger().info("/ranking コマンドを登録しました。");
    }

    @Override
    public void onDisable() {
        getLogger().info("EconomyPlugin has been disabled!");

        if (databaseManager != null) {
            databaseManager.closeConnection();
        }
        // アクティブな取引を全てキャンセルする（サーバー停止時）
        // silent を true にして、サーバー停止時にプレイヤーにメッセージを送らないようにする
        if (tradeManager != null && !tradeManager.getActiveTrades().isEmpty()) {
            for (Map.Entry<UUID, UUID> entry : new HashMap<>(tradeManager.getActiveTrades()).entrySet()) {
                tradeManager.cancelTrade(entry.getKey(), entry.getValue(), true, false); // ★修正済み: falseを追加
            }
        }
        // ★追加: ショップ機能のクリーンアップ
        if (shopManager != null) {
            shopManager.disableAllShops(); // 浮遊アイテムの削除など
        }
    }

    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }

    public PlayerListener getPlayerListener() {
        return playerListener;
    }

    public TradeManager getTradeManager() {
        return tradeManager;
    }

    // ★追加: ShopManagerのゲッター（必要であれば）
    public ShopManager getShopManager() {
        return shopManager;
    }
}