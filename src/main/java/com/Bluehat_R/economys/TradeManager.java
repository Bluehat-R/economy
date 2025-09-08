package com.Bluehat_R.economys;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class TradeManager {

    private final EconomyPlugin plugin;

    private final Map<UUID, UUID> activeTrades = new ConcurrentHashMap<>();
    private final Map<UUID, Inventory> playerTradeGUIs = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> playerReadyStatus = new ConcurrentHashMap<>();
    private final Map<UUID, Inventory> proposedItems = new ConcurrentHashMap<>();

    public static final int GUI_SIZE = 54;

    public static final Material BORDER_ITEM = Material.GRAY_STAINED_GLASS_PANE;
    public static final String BORDER_NAME = " ";

    public static final int PLAYER_READY_BUTTON_SLOT = 2;
    public static final int OPPONENT_READY_DISPLAY_SLOT = 6;

    public static final int[] OWN_TRADE_SLOTS = {
            9, 10, 11, 12,
            18, 19, 20, 21,
            27, 28, 29, 30
    };
    public static final int[] OPPONENT_TRADE_SLOTS = {
            14, 15, 16, 17,
            23, 24, 25, 26,
            32, 33, 34, 35
    };

    public static final int[] MIDDLE_BORDER_COLUMN_SLOTS = {
            4, 13, 22, 31, 40, 49
    };
    public static final Material MIDDLE_BORDER_ITEM = Material.BLACK_STAINED_GLASS_PANE;
    public static final String MIDDLE_BORDER_NAME = " ";

    public TradeManager(EconomyPlugin plugin) {
        this.plugin = plugin;
    }

    public void openTradeGUI(Player requester, Player target) {
        if (activeTrades.containsKey(requester.getUniqueId()) || activeTrades.containsValue(requester.getUniqueId()) ||
                activeTrades.containsKey(target.getUniqueId()) || activeTrades.containsValue(target.getUniqueId())) {
            requester.sendMessage(ChatColor.RED + "既に他の取引中です。");
            return;
        }

        activeTrades.put(requester.getUniqueId(), target.getUniqueId());
        activeTrades.put(target.getUniqueId(), requester.getUniqueId());

        playerReadyStatus.put(requester.getUniqueId(), false);
        playerReadyStatus.put(target.getUniqueId(), false);

        Inventory requesterGUI = Bukkit.createInventory(null, GUI_SIZE, ChatColor.DARK_BLUE + "取引中: " + ChatColor.GOLD + target.getName());
        Inventory targetGUI = Bukkit.createInventory(null, GUI_SIZE, ChatColor.DARK_BLUE + "取引中: " + ChatColor.GOLD + requester.getName());

        playerTradeGUIs.put(requester.getUniqueId(), requesterGUI);
        playerTradeGUIs.put(target.getUniqueId(), targetGUI);

        setupTradeGUI(requesterGUI, requester.getUniqueId(), target.getUniqueId());
        setupTradeGUI(targetGUI, target.getUniqueId(), requester.getUniqueId());

        requester.openInventory(requesterGUI);
        target.openInventory(targetGUI);

        requester.sendMessage(ChatColor.GREEN + target.getName() + " との取引を開始しました！");
        target.sendMessage(ChatColor.GREEN + requester.getName() + " との取引を開始しました！");
    }

    private void setupTradeGUI(Inventory gui, UUID playerUuid, UUID otherPlayerUuid) {
        for (int slot : MIDDLE_BORDER_COLUMN_SLOTS) {
            gui.setItem(slot, createGuiItem(MIDDLE_BORDER_ITEM, MIDDLE_BORDER_NAME));
        }
        updateReadyButtons(gui, playerUuid, otherPlayerUuid);
    }

    private ItemStack createGuiItem(final Material material, final String name, final String... lore) {
        final ItemStack item = new ItemStack(material, 1);
        final ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            meta.setLore(Arrays.asList(lore));
            item.setItemMeta(meta);
        }
        return item;
    }

    public void updateReadyButtons(Inventory gui, UUID playerUuid, UUID otherPlayerUuid) {
        boolean playerReady = playerReadyStatus.getOrDefault(playerUuid, false);
        boolean otherPlayerReady = playerReadyStatus.getOrDefault(otherPlayerUuid, false);

        Material myButtonMaterial = playerReady ? Material.LIME_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE;
        String myButtonName = playerReady ? ChatColor.GREEN + "準備OK！" : ChatColor.RED + "準備していません";
        gui.setItem(PLAYER_READY_BUTTON_SLOT, createGuiItem(myButtonMaterial, myButtonName, ChatColor.GRAY + "クリックして準備状態を切り替えます。"));

        Material otherButtonMaterial = otherPlayerReady ? Material.LIME_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE;
        String otherButtonName = otherPlayerReady ? ChatColor.GREEN + "相手は準備OKです！" : ChatColor.RED + "相手は準備していません";
        gui.setItem(OPPONENT_READY_DISPLAY_SLOT, createGuiItem(otherButtonMaterial, otherButtonName));
    }

    public void cancelTrade(UUID player1Uuid, UUID player2Uuid, boolean silent, boolean isCompleted) {
        Player player1 = Bukkit.getPlayer(player1Uuid);
        Player player2 = (player2Uuid != null) ? Bukkit.getPlayer(player2Uuid) : null;

        if (!activeTrades.containsKey(player1Uuid)) {
            return;
        }

        activeTrades.remove(player1Uuid);
        if (player2Uuid != null) {
            activeTrades.remove(player2Uuid);
        }

        if (player1 != null && player1.isOnline()) {
            player1.closeInventory();
            if (!silent) player1.sendMessage(ChatColor.RED + "取引がキャンセルされました。");
        }
        if (player2 != null && player2.isOnline()) {
            player2.closeInventory();
            if (!silent) player2.sendMessage(ChatColor.RED + "取引がキャンセルされました。");
        }

        playerTradeGUIs.remove(player1Uuid);
        playerReadyStatus.remove(player1Uuid);
        if (player2Uuid != null) {
            playerTradeGUIs.remove(player2Uuid);
            playerReadyStatus.remove(player2Uuid);
        }

        if (!isCompleted) {
            returnProposedItems(player1Uuid);
            if (player2Uuid != null) {
                returnProposedItems(player2Uuid);
            }
        }
        proposedItems.remove(player1Uuid);
        if (player2Uuid != null) {
            proposedItems.remove(player2Uuid);
        }

        plugin.getLogger().info("取引 " + player1Uuid + " - " + player2Uuid + " をクリーンアップしました。(isCompleted: " + isCompleted + ")");
    }

    private void returnProposedItems(UUID playerUuid) {
        Player player = Bukkit.getPlayer(playerUuid);
        if (player == null || !player.isOnline()) {
            plugin.getLogger().warning("オフラインプレイヤー " + playerUuid + " の取引アイテムを処理できませんでした。");
            proposedItems.remove(playerUuid);
            return;
        }

        Inventory itemsToReturn = proposedItems.get(playerUuid);
        if (itemsToReturn != null) {
            for (ItemStack item : itemsToReturn.getContents()) {
                if (item != null) {
                    giveItemToPlayer(player, item);
                }
            }
        }
        proposedItems.remove(playerUuid);
    }

    public void updateProposedItems(Player player1, Player player2) {
        Inventory gui1 = playerTradeGUIs.get(player1.getUniqueId());
        Inventory gui2 = playerTradeGUIs.get(player2.getUniqueId());

        if (gui1 == null || gui2 == null) return;

        for (int slot : OPPONENT_TRADE_SLOTS) {
            gui1.setItem(slot, null);
            gui2.setItem(slot, null);
        }

        Inventory player1Proposed = proposedItems.computeIfAbsent(player1.getUniqueId(), k -> Bukkit.createInventory(null, 45));
        player1Proposed.clear();
        for (int slot : OWN_TRADE_SLOTS) {
            ItemStack item = gui1.getItem(slot);
            if (item != null && !isGlassPane(item)) {
                player1Proposed.addItem(item.clone());
            }
        }

        Inventory player2Proposed = proposedItems.computeIfAbsent(player2.getUniqueId(), k -> Bukkit.createInventory(null, 45));
        player2Proposed.clear();
        for (int slot : OWN_TRADE_SLOTS) {
            ItemStack item = gui2.getItem(slot);
            if (item != null && !isGlassPane(item)) {
                player2Proposed.addItem(item.clone());
            }
        }

        int index = 0;
        for (ItemStack item : player2Proposed.getContents()) {
            if (item != null && index < OPPONENT_TRADE_SLOTS.length) {
                gui1.setItem(OPPONENT_TRADE_SLOTS[index++], item.clone());
            }
        }

        index = 0;
        for (ItemStack item : player1Proposed.getContents()) {
            if (item != null && index < OPPONENT_TRADE_SLOTS.length) {
                gui2.setItem(OPPONENT_TRADE_SLOTS[index++], item.clone());
            }
        }
    }

    public void completeTrade(Player player1, Player player2) {
        Inventory player1ProposedItemsInv = proposedItems.get(player1.getUniqueId());
        Inventory player2ProposedItemsInv = proposedItems.get(player2.getUniqueId());

        ItemStack[] p1Items = (player1ProposedItemsInv != null)
                ? Arrays.stream(player1ProposedItemsInv.getContents()).filter(Objects::nonNull).toArray(ItemStack[]::new)
                : new ItemStack[0];

        ItemStack[] p2Items = (player2ProposedItemsInv != null)
                ? Arrays.stream(player2ProposedItemsInv.getContents()).filter(Objects::nonNull).toArray(ItemStack[]::new)
                : new ItemStack[0];

        // ★★★★★ 最重要修正箇所 ★★★★★
        // 取引GUIに置かれたアイテムは、既にプレイヤーのインベントリから移動済み。
        // そのため、ここでの追加の削除処理は不要であり、バグの原因となっていた。
        // 以下の2行を完全に削除する。
        // removeItemsFromPlayer(player1, p1Items);
        // removeItemsFromPlayer(player2, p2Items);

        // --- アイテムの付与 ---
        StringBuilder player1ReceivedItems = new StringBuilder();
        if (p2Items.length > 0) {
            for (ItemStack item : p2Items) {
                giveItemToPlayer(player1, item);
                if (player1ReceivedItems.length() > 0) player1ReceivedItems.append(", ");
                player1ReceivedItems.append(getItemDisplayName(item)).append("x").append(item.getAmount());
            }
        }

        StringBuilder player2ReceivedItems = new StringBuilder();
        if (p1Items.length > 0) {
            for (ItemStack item : p1Items) {
                giveItemToPlayer(player2, item);
                if (player2ReceivedItems.length() > 0) player2ReceivedItems.append(", ");
                player2ReceivedItems.append(getItemDisplayName(item)).append("x").append(item.getAmount());
            }
        }

        // --- メッセージ送信とサウンド再生 ---
        player1.sendMessage(ChatColor.GREEN + player2.getName() + " との取引が完了しました！");
        if (player1ReceivedItems.length() > 0) {
            player1.sendMessage(ChatColor.AQUA + "受け取ったアイテム: " + player1ReceivedItems.toString());
        } else {
            player1.sendMessage(ChatColor.GRAY + "何も交換しませんでした。");
        }

        player2.sendMessage(ChatColor.GREEN + player1.getName() + " との取引が完了しました！");
        if (player2ReceivedItems.length() > 0) {
            player2.sendMessage(ChatColor.AQUA + "受け取ったアイテム: " + player2ReceivedItems.toString());
        } else {
            player2.sendMessage(ChatColor.GRAY + "何も交換しませんでした。");
        }

        player1.playSound(player1.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.0f);
        player2.playSound(player2.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.0f);

        cancelTrade(player1.getUniqueId(), player2.getUniqueId(), true, true);
    }

    // このメソッドはもう不要なので、削除しても良いですが、念のため残しておきます。
    // private void removeItemsFromPlayer(Player player, ItemStack[] itemsToRemove) { ... }


    private void giveItemToPlayer(Player player, ItemStack item) {
        Map<Integer, ItemStack> remaining = player.getInventory().addItem(item.clone());
        if (!remaining.isEmpty()) {
            remaining.values().forEach(droppedItem -> {
                player.getWorld().dropItemNaturally(player.getLocation(), droppedItem);
            });
            player.sendMessage(ChatColor.YELLOW + "取引アイテムの一部がインベントリに入りきらず、足元にドロップされました。");
        }
    }

    private boolean isGlassPane(ItemStack item) {
        return item.getType().name().endsWith("_STAINED_GLASS_PANE");
    }

    public Map<UUID, UUID> getActiveTrades() {
        return activeTrades;
    }

    public Map<UUID, Inventory> getPlayerTradeGUIs() {
        return playerTradeGUIs;
    }

    public Map<UUID, Boolean> getPlayerReadyStatus() {
        return playerReadyStatus;
    }

    public Map<UUID, Inventory> getProposedItems() {
        return proposedItems;
    }

    public boolean isOwnTradeSlot(int slot) {
        for (int tradeSlot : OWN_TRADE_SLOTS) {
            if (slot == tradeSlot) return true;
        }
        return false;
    }

    public boolean isOpponentTradeSlot(int slot) {
        for (int tradeSlot : OPPONENT_TRADE_SLOTS) {
            if (slot == tradeSlot) return true;
        }
        return false;
    }

    public boolean isOKButtonSlot(int slot) {
        return slot == PLAYER_READY_BUTTON_SLOT;
    }

    private String getItemDisplayName(ItemStack item) {
        if (item.hasItemMeta() && item.getItemMeta().hasDisplayName() && !item.getItemMeta().getDisplayName().isEmpty()) {
            return item.getItemMeta().getDisplayName();
        }
        String materialName = item.getType().name().replace('_', ' ').toLowerCase();
        return Character.toUpperCase(materialName.charAt(0)) + materialName.substring(1);
    }
}