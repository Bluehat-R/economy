package com.Bluehat_R.economys;

import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class MoneyCommand implements CommandExecutor {

    private final EconomyPlugin plugin; // メインクラスのインスタンスを持つ

    // コンストラクタでメインクラスのインスタンスを受け取る
    public MoneyCommand(EconomyPlugin plugin) {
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

        // 引数の数が正しいかチェックする (このコマンドは引数なしで実行される)
        if (args.length != 0) {
            player.sendMessage(ChatColor.RED + "使い方: /money");
            return false; // plugin.ymlで定義したusageを表示させるためにfalseを返す
        }

        // プレイヤーのUUIDを使って所持金を取得
        double balance = plugin.getDatabaseManager().getBalance(player.getUniqueId());

        // プレイヤーに所持金をメッセージとして送信
        player.sendMessage(ChatColor.YELLOW + "あなたの所持金: " + ChatColor.GREEN + balance + "円");

        return true; // コマンドが正常に処理されたことを示す
    }
}