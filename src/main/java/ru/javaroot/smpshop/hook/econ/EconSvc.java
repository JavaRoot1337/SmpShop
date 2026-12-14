package ru.javaroot.smpshop.hook.econ;

import org.bukkit.Bukkit;
import org.bukkit.plugin.PluginManager;
import ru.javaroot.smpshop.cfg.CfgLoad;
import ru.javaroot.smpshop.db.BalRepo;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;

public final class EconSvc {
    private final Logger log;
    private final CfgLoad cfgLoad;
    private final BalRepo balances;
    private volatile EconHook active;

    public EconSvc(Logger log, CfgLoad cfgLoad, BalRepo balances) {
        this.log = log;
        this.cfgLoad = cfgLoad;
        this.balances = balances;
    }

    public void init() {
        String mode = cfgLoad.cfg().srvCfg().economy();
        PluginManager pm = Bukkit.getPluginManager();
        EconHook resolved = switch (mode) {
            case "vault" -> tryVault(pm);
            case "playerpoints" -> tryPoints(pm);
            case "ore" -> new OreEconHook(balances);
            default -> {
                EconHook v = tryVault(pm);
                yield v != null ? v : tryPoints(pm);
            }
        };
        active = resolved;
        if (resolved == null) {
            log.warning("Плагин экономики не найден (режим: " + mode + ")");
        } else {
            log.info("Экономика серверного магазина: " + resolved.name());
        }
    }

    public boolean available() {
        return active != null;
    }

    public String providerName() {
        EconHook hook = active;
        return hook == null ? "none" : hook.name();
    }

    public CompletableFuture<Double> balance(UUID playerId) {
        EconHook hook = active;
        if (hook == null) {
            return CompletableFuture.completedFuture(0.0);
        }
        return hook.balance(playerId);
    }

    public CompletableFuture<Boolean> has(UUID playerId, double amount) {
        EconHook hook = active;
        if (hook == null) {
            return CompletableFuture.completedFuture(false);
        }
        return hook.has(playerId, amount);
    }

    public CompletableFuture<Boolean> withdraw(UUID playerId, double amount) {
        EconHook hook = active;
        if (hook == null) {
            return CompletableFuture.completedFuture(false);
        }
        return hook.withdraw(playerId, amount);
    }

    public CompletableFuture<Boolean> deposit(UUID playerId, double amount) {
        EconHook hook = active;
        if (hook == null) {
            return CompletableFuture.completedFuture(false);
        }
        return hook.deposit(playerId, amount);
    }

    private static EconHook tryVault(PluginManager pm) {
        if (!pm.isPluginEnabled("Vault")) {
            return null;
        }
        return VaultHook.tryCreate();
    }

    private static EconHook tryPoints(PluginManager pm) {
        if (!pm.isPluginEnabled("PlayerPoints")) {
            return null;
        }
        return PointsHook.tryCreate();
    }
}
