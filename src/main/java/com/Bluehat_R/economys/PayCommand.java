package com.Bluehat_R.economys; // 君のパッケージ名に合わせてね

import org.bukkit.Bukkit;
import org.bukkit.ChatColor; // チャットの色付けに使うよ
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor; // コマンドを実行するためのインターフェース
import org.bukkit.command.CommandSender; // コマンドの送信者 (プレイヤー、コンソールなど)
import org.bukkit.entity.Player;

import java.util.UUID;

public class PayCommand implements CommandExecutor {

    private final EconomyPlugin plugin; // メインクラスのインスタンスを持つ

    // コンストラクタでメインクラスのインスタンスを受け取る
    public PayCommand(EconomyPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        // コマンドの送信者がプレイヤーかどうかを確認する
        if (!(sender instanceof Player)) {
            sender.sendMessage(ChatColor.RED + "このコマンドはプレイヤーのみ実行できます。");
            return true; // コマンド処理を終了
        }

        Player player = (Player) sender; // コマンドを実行したプレイヤー

        // 引数の数が正しいかチェックする
        if (args.length != 2) {
            player.sendMessage(ChatColor.RED + "使い方: /pay <プレイヤー名> <金額>");
            return false; // plugin.ymlで定義したusageを表示させるためにfalseを返す
        }

        // 送金先のプレイヤーを取得する
        Player targetPlayer = Bukkit.getPlayer(args[0]);
        if (targetPlayer == null) {
            player.sendMessage(ChatColor.RED + "プレイヤー '" + args[0] + "' が見つかりません。");
            return true;
        }

        // 自分自身に送金しようとしていないかチェック
        if (player.getUniqueId().equals(targetPlayer.getUniqueId())) {
            player.sendMessage(ChatColor.RED + "自分自身に送金することはできません。");
            return true;
        }

        double amount;
        try {
            // 金額を数値に変換する
            amount = Double.parseDouble(args[1]);
        } catch (NumberFormatException e) {
            player.sendMessage(ChatColor.RED + "無効な金額です。数値を入力してください。");
            return true;
        }

        // 金額が0以下でないか、または小数点以下が多すぎないかチェック（必要なら）
        if (amount <= 0) {
            player.sendMessage(ChatColor.RED + "送金する金額は0より大きい必要があります。");
            return true;
        }
        // 小数点以下2桁までを許容する場合の例
        if (Math.round(amount * 100) / 100.0 != amount) {
            player.sendMessage(ChatColor.RED + "金額は小数点以下2桁まで入力できます。");
            return true;
        }


        UUID senderUuid = player.getUniqueId();
        UUID targetUuid = targetPlayer.getUniqueId();

        DatabaseManager db = plugin.getDatabaseManager();

        // 送金者の所持金が足りるかチェック
        if (db.getBalance(senderUuid) < amount) {
            player.sendMessage(ChatColor.RED + "所持金が足りません！ 現在の所持金: " + db.getBalance(senderUuid) + "円");
            return true;
        }

        // 送金処理の実行
        // トランザクション処理はここでは簡略化しているが、本来は重要
        // （送金者から減らして、受取人に増やす処理が両方成功するか、両方失敗するかを保証する）

        // 送金者から金額を減らす
        db.removeBalance(senderUuid, amount);
        // 受取人に金額を追加する
        db.addBalance(targetUuid, amount);

        // 送金者と受取人にメッセージを送信
        player.sendMessage(ChatColor.GREEN + targetPlayer.getName() + " に " + amount + "円 送金しました。");
        targetPlayer.sendMessage(ChatColor.GREEN + player.getName() + " から " + amount + "円 受け取りました！");

        return true; // コマンドが正常に処理されたことを示す
    }
}