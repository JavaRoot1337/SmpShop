package ru.javaroot.smpshop.hook.econ;

import org.black_ixx.playerpoints.PlayerPoints;
import org.black_ixx.playerpoints.PlayerPointsAPI;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class PointsHook implements EconHook {
    private final PlayerPointsAPI api;

    private PointsHook(PlayerPointsAPI api) {
        this.api = api;
    }

    public static PointsHook tryCreate() {
        Plugin plug = Bukkit.getPluginManager().getPlugin("PlayerPoints");
        if (!(plug instanceof PlayerPoints pp)) {
            return null;
        }
        PlayerPointsAPI api = pp.getAPI();
        return api == null ? null : new PointsHook(api);
    }

    @Override
    public String name() {
        return "PlayerPoints";
    }

    @Override
    public CompletableFuture<Double> balance(UUID playerId) {
        return CompletableFuture.completedFuture((double) api.look(playerId));
    }

    @Override
    public CompletableFuture<Boolean> has(UUID playerId, double amount) {
        int pts = toPoints(amount);
        return CompletableFuture.completedFuture(pts >= 0 && api.look(playerId) >= pts);
    }

    @Override
    public CompletableFuture<Boolean> withdraw(UUID playerId, double amount) {
        int pts = toPoints(amount);
        if (pts <= 0) {
            return CompletableFuture.completedFuture(false);
        }
        return CompletableFuture.completedFuture(api.take(playerId, pts));
    }

    @Override
    public CompletableFuture<Boolean> deposit(UUID playerId, double amount) {
        int pts = toPoints(amount);
        if (pts <= 0) {
            return CompletableFuture.completedFuture(false);
        }
        return CompletableFuture.completedFuture(api.give(playerId, pts));
    }

    private static int toPoints(double amount) {
        if (!Double.isFinite(amount) || amount < 0.0 || amount > Integer.MAX_VALUE) {
            return -1;
        }
        return (int) Math.round(amount);
    }
}
