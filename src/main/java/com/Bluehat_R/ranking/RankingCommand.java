package com.Bluehat_R.ranking;

import com.Bluehat_R.economys.EconomyPlugin;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class RankingCommand implements CommandExecutor {
    private final EconomyPlugin plugin;

    public RankingCommand(EconomyPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        List<String> ranking = getTopBalances(10); // 上位10名
        sender.sendMessage(ChatColor.GOLD + "===== 所持金ランキング =====");
        int rank = 1;
        for (String line : ranking) {
            sender.sendMessage(ChatColor.YELLOW + String.format("%d位: %s", rank, line));
            rank++;
        }
        if (ranking.isEmpty()) {
            sender.sendMessage(ChatColor.GRAY + "データがありません。");
        }
        return true;
    }

    private List<String> getTopBalances(int limit) {
        List<String> result = new ArrayList<>();
        Connection conn = plugin.getDatabaseManager().getConnection();
        String sql = "SELECT uuid, balance FROM players_economy ORDER BY balance DESC LIMIT ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String uuid = rs.getString("uuid");
                    double balance = rs.getDouble("balance");
                    String name = plugin.getServer().getOfflinePlayer(java.util.UUID.fromString(uuid)).getName();
                    if (name == null) name = uuid;
                    result.add(name + " - " + balance + "円");
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().warning("ランキング取得中にエラー: " + e.getMessage());
        }
        return result;
    }
}
