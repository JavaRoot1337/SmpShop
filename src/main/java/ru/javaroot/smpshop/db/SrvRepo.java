package ru.javaroot.smpshop.db;

import ru.javaroot.smpshop.srv.PriceState;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class SrvRepo {
    private final Db db;

    public SrvRepo(Db db) {
        this.db = db;
    }

    public CompletableFuture<Void> logTrade(UUID playerId, String playerName, String itemKey,
                                            String action, int amount, double totalPrice, long now) {
        return db.submitSrv(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO srv_shop_logs(player_uuid, player_name, item_key, action, amount, total_price, created_at) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?)")) {
                ps.setString(1, playerId.toString());
                ps.setString(2, playerName);
                ps.setString(3, itemKey);
                ps.setString(4, action);
                ps.setInt(5, amount);
                ps.setDouble(6, totalPrice);
                ps.setLong(7, now);
                ps.executeUpdate();
            }
            return null;
        });
    }

    public CompletableFuture<PlayerStats> loadStats(UUID playerId) {
        return db.submitSrv(c -> {
            double spent = 0.0;
            double earned = 0.0;
            String topItem = "";
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT action, COALESCE(SUM(total_price), 0) FROM srv_shop_logs WHERE player_uuid = ? GROUP BY action")) {
                ps.setString(1, playerId.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String act = rs.getString(1);
                        double sum = rs.getDouble(2);
                        if ("BUY".equals(act)) {
                            spent = sum;
                        } else if ("SELL".equals(act)) {
                            earned = sum;
                        }
                    }
                }
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT item_key FROM srv_shop_logs WHERE player_uuid = ? "
                            + "GROUP BY item_key ORDER BY SUM(amount) DESC LIMIT 1")) {
                ps.setString(1, playerId.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        topItem = rs.getString(1);
                    }
                }
            }
            return new PlayerStats(spent, earned, topItem == null ? "" : topItem);
        });
    }

    public CompletableFuture<Map<String, PriceState>> loadPrices() {
        return db.submitSrv(c -> {
            Map<String, PriceState> out = new HashMap<>();
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT item_key, buy_price, sell_price, updated_at FROM srv_shop_prices");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String key = rs.getString(1);
                    out.put(key, new PriceState(key, rs.getDouble(2), rs.getDouble(3), rs.getLong(4)));
                }
            }
            return out;
        });
    }

    public CompletableFuture<Void> savePrices(Collection<PriceState> prices) {
        if (prices.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }
        List<PriceState> copy = List.copyOf(prices);
        String sql = db.isMysql()
                ? "INSERT INTO srv_shop_prices(item_key, buy_price, sell_price, updated_at) VALUES (?, ?, ?, ?) "
                + "ON DUPLICATE KEY UPDATE buy_price = VALUES(buy_price), sell_price = VALUES(sell_price), updated_at = VALUES(updated_at)"
                : "INSERT INTO srv_shop_prices(item_key, buy_price, sell_price, updated_at) VALUES (?, ?, ?, ?) "
                + "ON CONFLICT(item_key) DO UPDATE SET buy_price = excluded.buy_price, sell_price = excluded.sell_price, updated_at = excluded.updated_at";
        return db.submitSrv(c -> db.tx(c, () -> {
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                for (PriceState p : copy) {
                    ps.setString(1, p.itemKey());
                    ps.setDouble(2, p.buyPrice());
                    ps.setDouble(3, p.sellPrice());
                    ps.setLong(4, p.updatedAt());
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            return null;
        }));
    }

    public CompletableFuture<List<LimitRecord>> loadLimits(long currentDay) {
        return db.submitSrv(c -> {
            List<LimitRecord> out = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT scope_key, item_key, reset_day, bought, sold, updated_at FROM srv_shop_limits "
                            + "WHERE scope_key = 'GLOBAL' OR reset_day = ?")) {
                ps.setLong(1, currentDay);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        out.add(new LimitRecord(
                                rs.getString(1),
                                rs.getString(2),
                                rs.getLong(3),
                                rs.getInt(4),
                                rs.getInt(5),
                                rs.getLong(6)
                        ));
                    }
                }
            }
            return out;
        });
    }

    public CompletableFuture<Void> saveLimits(Collection<LimitRecord> limits) {
        if (limits.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }
        List<LimitRecord> copy = List.copyOf(limits);
        String sql = db.isMysql()
                ? "INSERT INTO srv_shop_limits(scope_key, item_key, reset_day, bought, sold, updated_at) VALUES (?, ?, ?, ?, ?, ?) "
                + "ON DUPLICATE KEY UPDATE reset_day = VALUES(reset_day), bought = VALUES(bought), sold = VALUES(sold), updated_at = VALUES(updated_at)"
                : "INSERT INTO srv_shop_limits(scope_key, item_key, reset_day, bought, sold, updated_at) VALUES (?, ?, ?, ?, ?, ?) "
                + "ON CONFLICT(scope_key, item_key) DO UPDATE SET reset_day = excluded.reset_day, bought = excluded.bought, sold = excluded.sold, updated_at = excluded.updated_at";
        return db.submitSrv(c -> db.tx(c, () -> {
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                for (LimitRecord r : copy) {
                    ps.setString(1, r.scopeKey());
                    ps.setString(2, r.itemKey());
                    ps.setLong(3, r.resetDay());
                    ps.setInt(4, r.bought());
                    ps.setInt(5, r.sold());
                    ps.setLong(6, r.updatedAt());
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            return null;
        }));
    }

    public CompletableFuture<Void> resetPlayerLimits(UUID playerId) {
        return db.submitSrv(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "DELETE FROM srv_shop_limits WHERE scope_key = ?")) {
                ps.setString(1, playerId.toString());
                ps.executeUpdate();
            }
            return null;
        });
    }

    public record PlayerStats(double spent, double earned, String topItemKey) {
    }

    public record LimitRecord(String scopeKey, String itemKey, long resetDay, int bought, int sold, long updatedAt) {
    }
}
