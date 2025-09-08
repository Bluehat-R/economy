package com.Bluehat_R.economys; // 君のパッケージ名に合わせてね

import java.io.File;
import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement; // 追加: プリペアドステートメント用
import java.sql.ResultSet;         // 追加: 結果セット用
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;             // 追加: UUID用
import java.util.logging.Level;

public class DatabaseManager {

    private final EconomyPlugin plugin;
    private Connection connection;

    public DatabaseManager(EconomyPlugin plugin) {
        this.plugin = plugin;
    }

    // データベースに接続するメソッド (変更なし)
    public Connection getConnection() {
        if (connection != null) {
            return connection;
        }

        File dataFolder = new File(plugin.getDataFolder(), "economy.db");
        if (!dataFolder.exists()) {
            try {
                dataFolder.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "データベースファイルを作成できませんでした！", e);
            }
        }

        try {
            Class.forName("org.sqlite.JDBC");
            connection = DriverManager.getConnection("jdbc:sqlite:" + dataFolder.getAbsolutePath());
            plugin.getLogger().info("データベースに接続しました。");
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "データベースに接続できませんでした！", ex);
        } catch (ClassNotFoundException ex) {
            plugin.getLogger().log(Level.SEVERE, "SQLite JDBCドライバーが見つかりません！", ex);
        }
        return connection;
    }

    // データベース接続を閉じるメソッド (変更なし)
    public void closeConnection() {
        if (connection != null) {
            try {
                connection.close();
                plugin.getLogger().info("データベース接続を閉じました。");
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "データベース接続を閉じられませんでした！", ex);
            }
        }
    }

    // プレイヤーの所持金を保存するテーブルを作成するメソッド (変更なし)
    public void createTables() {
        Connection conn = null;
        Statement stmt = null;
        try {
            conn = getConnection();
            if (conn != null) {
                stmt = conn.createStatement();
                String sql = "CREATE TABLE IF NOT EXISTS players_economy (" +
                        "uuid VARCHAR(36) PRIMARY KEY NOT NULL," +
                        "balance DOUBLE DEFAULT 0.0 NOT NULL" +
                        ");";
                stmt.execute(sql);
                plugin.getLogger().info("players_economy テーブルを作成しました。");
            }
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "テーブルを作成できませんでした！", ex);
        } finally {
            try {
                if (stmt != null) stmt.close();
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "ステートメントを閉じられませんでした！", ex);
            }
        }
    }


    // ここから新しいメソッドを追加するよ！

    /**
     * プレイヤーのUUIDがデータベースに存在するかどうかを確認します。
     * @param uuid プレイヤーのUUID
     * @return 存在すればtrue、そうでなければfalse
     */
    public synchronized boolean playerExists(UUID uuid) {
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            // UUIDを元にプレイヤーを検索するSQLクエリ
            String sql = "SELECT uuid FROM players_economy WHERE uuid = ?;";
            ps = conn.prepareStatement(sql);
            ps.setString(1, uuid.toString()); // UUIDを文字列としてセット
            rs = ps.executeQuery();
            return rs.next(); // 結果があればtrue、なければfalse
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "プレイヤーの存在確認中にエラーが発生しました！", ex);
            return false;
        } finally {
            // リソースを確実に閉じる
            try {
                if (rs != null) rs.close();
                if (ps != null) ps.close();
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "リソースのクローズ中にエラーが発生しました！", ex);
            }
        }
    }

    /**
     * 新しいプレイヤーをデータベースに初期金額で登録します。
     * @param uuid プレイヤーのUUID
     * @param initialBalance 初期所持金
     */
    public synchronized void createPlayer(UUID uuid, double initialBalance) {
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = getConnection();
            // プレイヤーを挿入するSQLクエリ
            String sql = "INSERT INTO players_economy(uuid, balance) VALUES(?, ?);";
            ps = conn.prepareStatement(sql);
            ps.setString(1, uuid.toString());
            ps.setDouble(2, initialBalance); // ここが初期所持金になるよ
            ps.executeUpdate(); // 挿入を実行
            plugin.getLogger().info("プレイヤー " + uuid.toString() + " を初期所持金 " + initialBalance + " 円で登録しました。");
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "新しいプレイヤーの登録中にエラーが発生しました！", ex);
        } finally {
            try {
                if (ps != null) ps.close();
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "リソースのクローズ中にエラーが発生しました！", ex);
            }
        }
    }

    /**
     * プレイヤーの現在の所持金を取得します。
     * @param uuid プレイヤーのUUID
     * @return プレイヤーの所持金。プレイヤーが存在しない場合は0.0を返します。
     */
    public synchronized double getBalance(UUID uuid) {
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            // 所持金を取得するSQLクエリ
            String sql = "SELECT balance FROM players_economy WHERE uuid = ?;";
            ps = conn.prepareStatement(sql);
            ps.setString(1, uuid.toString());
            rs = ps.executeQuery();
            if (rs.next()) {
                return rs.getDouble("balance"); // balanceカラムの値を返す
            }
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "所持金の取得中にエラーが発生しました！", ex);
        } finally {
            try {
                if (rs != null) rs.close();
                if (ps != null) ps.close();
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "リソースのクローズ中にエラーが発生しました！", ex);
            }
        }
        return 0.0; // プレイヤーが見つからない場合は0.0を返す
    }

    /**
     * プレイヤーの所持金を設定します。
     * @param uuid プレイヤーのUUID
     * @param amount 設定する金額
     */
    public synchronized void setBalance(UUID uuid, double amount) {
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = getConnection();
            // 所持金を更新するSQLクエリ
            String sql = "UPDATE players_economy SET balance = ? WHERE uuid = ?;";
            ps = conn.prepareStatement(sql);
            ps.setDouble(1, amount);
            ps.setString(2, uuid.toString());
            ps.executeUpdate(); // 更新を実行
        } catch (SQLException ex) {
            plugin.getLogger().log(Level.SEVERE, "所持金の設定中にエラーが発生しました！", ex);
        } finally {
            try {
                if (ps != null) ps.close();
            } catch (SQLException ex) {
                plugin.getLogger().log(Level.SEVERE, "リソースのクローズ中にエラーが発生しました！", ex);
            }
        }
    }

    /**
     * プレイヤーの所持金に金額を追加します。
     * @param uuid プレイヤーのUUID
     * @param amount 追加する金額
     * @return 成功すればtrue、そうでなければfalse
     */
    public synchronized boolean addBalance(UUID uuid, double amount) {
        double currentBalance = getBalance(uuid);
        double newBalance = currentBalance + amount;
        // マイナスにならないようにチェック
        if (newBalance < 0) {
            return false;
        }
        setBalance(uuid, newBalance);
        return true;
    }

    /**
     * プレイヤーの所持金から金額を減らします。
     * @param uuid プレイヤーのUUID
     * @param amount 減らす金額
     * @return 成功すればtrue、所持金が足りない場合はfalse
     */
    public synchronized boolean removeBalance(UUID uuid, double amount) {
        double currentBalance = getBalance(uuid);
        if (currentBalance >= amount) { // 所持金が足りるかチェック
            double newBalance = currentBalance - amount;
            setBalance(uuid, newBalance);
            return true;
        }
        return false; // 所持金が足りない
    }
}