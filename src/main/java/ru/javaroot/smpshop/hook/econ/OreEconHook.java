package ru.javaroot.smpshop.hook.econ;

import ru.javaroot.smpshop.db.BalRepo;
import ru.javaroot.smpshop.shop.CurType;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class OreEconHook implements EconHook {
    private final BalRepo balances;

    public OreEconHook(BalRepo balances) {
        this.balances = balances;
    }

    @Override
    public String name() {
        return "Ore";
    }

    @Override
    public CompletableFuture<Double> balance(UUID playerId) {
        return balances.load(playerId).thenApply(bal -> (double) bal.total());
    }

    @Override
    public CompletableFuture<Boolean> has(UUID playerId, double amount) {
        long needed = toOre(amount);
        if (needed < 0) {
            return CompletableFuture.completedFuture(false);
        }
        return balances.load(playerId).thenApply(bal -> bal.total() >= needed);
    }

    @Override
    public CompletableFuture<Boolean> withdraw(UUID playerId, double amount) {
        long needed = toOre(amount);
        if (needed <= 0) {
            return CompletableFuture.completedFuture(false);
        }
        return balances.load(playerId).thenCompose(bal -> {
            if (bal.total() < needed) {
                return CompletableFuture.completedFuture(false);
            }
            long takeDiamond = Math.min(bal.diamondOre(), needed);
            long takeDeepslate = needed - takeDiamond;
            return balances.settle(UUID.randomUUID(), playerId, -takeDiamond, -takeDeepslate)
                    .thenApply(res -> res.status() == BalRepo.Status.SUCCESS);
        });
    }

    @Override
    public CompletableFuture<Boolean> deposit(UUID playerId, double amount) {
        long give = toOre(amount);
        if (give <= 0) {
            return CompletableFuture.completedFuture(false);
        }
        return balances.change(UUID.randomUUID(), "smpshop:server_shop", playerId, CurType.DIAMOND_ORE, give)
                .thenApply(res -> res.status() == BalRepo.Status.SUCCESS);
    }

    private static long toOre(double amount) {
        if (!Double.isFinite(amount) || amount < 0.0) {
            return -1L;
        }
        return Math.round(amount);
    }
}
