package ru.javaroot.smpshop.hook.econ;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class VaultHook implements EconHook {
    private final Economy econ;

    private VaultHook(Economy econ) {
        this.econ = econ;
    }

    public static VaultHook tryCreate() {
        RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
        if (rsp == null) {
            return null;
        }
        return new VaultHook(rsp.getProvider());
    }

    @Override
    public String name() {
        return "Vault";
    }

    @Override
    public CompletableFuture<Double> balance(UUID playerId) {
        OfflinePlayer off = Bukkit.getOfflinePlayer(playerId);
        return CompletableFuture.completedFuture(econ.getBalance(off));
    }

    @Override
    public CompletableFuture<Boolean> has(UUID playerId, double amount) {
        if (!Double.isFinite(amount) || amount < 0.0) {
            return CompletableFuture.completedFuture(false);
        }
        OfflinePlayer off = Bukkit.getOfflinePlayer(playerId);
        return CompletableFuture.completedFuture(econ.has(off, amount));
    }

    @Override
    public CompletableFuture<Boolean> withdraw(UUID playerId, double amount) {
        if (!Double.isFinite(amount) || amount <= 0.0) {
            return CompletableFuture.completedFuture(false);
        }
        OfflinePlayer off = Bukkit.getOfflinePlayer(playerId);
        EconomyResponse res = econ.withdrawPlayer(off, amount);
        return CompletableFuture.completedFuture(res != null && res.transactionSuccess());
    }

    @Override
    public CompletableFuture<Boolean> deposit(UUID playerId, double amount) {
        if (!Double.isFinite(amount) || amount <= 0.0) {
            return CompletableFuture.completedFuture(false);
        }
        OfflinePlayer off = Bukkit.getOfflinePlayer(playerId);
        EconomyResponse res = econ.depositPlayer(off, amount);
        return CompletableFuture.completedFuture(res != null && res.transactionSuccess());
    }
}
