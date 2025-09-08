package com.Bluehat_R.shop;

import org.bukkit.Location;
import org.bukkit.inventory.ItemStack;
import java.util.UUID;

public class ShopData {
    private final String shopId;
    private final UUID ownerUUID;
    private final String ownerName;
    private final Location chestLocation;
    private final Location signLocation;
    private final ItemStack sellingItem;
    private double pricePerItem;
    private UUID floatingItemEntityId;

    public ShopData(String shopId, UUID ownerUUID, String ownerName, Location chestLocation, Location signLocation, ItemStack sellingItem, double pricePerItem, UUID floatingItemEntityId) {
        this.shopId = shopId;
        this.ownerUUID = ownerUUID;
        this.ownerName = ownerName;
        this.chestLocation = chestLocation;
        this.signLocation = signLocation;
        this.sellingItem = sellingItem;
        this.pricePerItem = pricePerItem;
        this.floatingItemEntityId = floatingItemEntityId;
    }

    // Getters
    public String getShopId() {
        return shopId;
    }

    public UUID getOwnerUUID() {
        return ownerUUID;
    }

    public String getOwnerName() {
        return ownerName;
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

    public double getPricePerItem() {
        return pricePerItem;
    }

    public UUID getFloatingItemEntityId() {
        return floatingItemEntityId;
    }

    // Setters
    public void setPricePerItem(double pricePerItem) {
        this.pricePerItem = pricePerItem;
    }

    public void setFloatingItemEntityId(UUID floatingItemEntityId) {
        this.floatingItemEntityId = floatingItemEntityId;
    }
}