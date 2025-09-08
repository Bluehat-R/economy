package com.Bluehat_R.shop; // 正しいパッケージ名を確認

import org.bukkit.Location;
import org.bukkit.inventory.ItemStack;

public class ShopCreationState {
    private final Location chestLocation;
    private final Location signLocation;
    private final ItemStack sellingItem;
    private Double pricePerItem;  // nullの場合は価格未設定
    private final long startTime; // ★追加: タイムアウト管理用

    // ショップ作成（価格未設定）用コンストラクタ
    public ShopCreationState(Location chestLocation, Location signLocation, ItemStack sellingItem) {
        this.chestLocation = chestLocation;
        this.signLocation = signLocation;
        this.sellingItem = sellingItem;
        this.pricePerItem = null;
        this.startTime = System.currentTimeMillis(); // ★追加: 初期化
    }

    // オーバーロードされたコンストラクタ（価格変更または購入個数入力用）
    public ShopCreationState(Location chestLocation, Location signLocation, ItemStack sellingItem, double currentPrice) {
        this.chestLocation = chestLocation;
        this.signLocation = signLocation;
        this.sellingItem = sellingItem;
        this.pricePerItem = currentPrice;
        this.startTime = System.currentTimeMillis(); // ★追加: 初期化
    }

    public Location getChestLocation() {
        return chestLocation;
    }

    public Location getSignLocation() {
        return signLocation;
    }

    public ItemStack getSellingItem() {
        return sellingItem;
    }

    public Double getPricePerItem() {
        return pricePerItem;
    }

    // pricePerItemはfinalではないので、後から設定できる
    // ただし、ショップ作成状態では一度だけ設定されることを想定
    public void setPricePerItem(double pricePerItem) {
        this.pricePerItem = pricePerItem;
    }

    // ★追加: 価格が設定済みかどうかを判断するメソッド
    public boolean isPriceSet() {
        return pricePerItem != null;
    }

    // ★追加: 価格入力待ちかどうかを判断するメソッド
    public boolean isAwaitingPriceInput() {
        return pricePerItem == null; // pricePerItemがnullなら価格入力待ち
    }

    // ★追加: 開始時刻のゲッター
    public long getStartTime() {
        return startTime;
    }
}