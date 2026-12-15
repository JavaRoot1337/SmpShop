package ru.javaroot.smpshop.srv;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import ru.javaroot.smpshop.cfg.CatCfg;
import ru.javaroot.smpshop.cfg.Cfg;
import ru.javaroot.smpshop.cfg.CfgLoad;
import ru.javaroot.smpshop.db.SrvRepo;
import ru.javaroot.smpshop.plat.Exec;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class PriceSvc {
    private final Logger log;
    private final CfgLoad cfgLoad;
    private final SrvRepo repo;
    private final Map<String, PriceState> prices = new ConcurrentHashMap<>();
    private final Set<String> dirty = ConcurrentHashMap.newKeySet();
    private ScheduledTask recoveryTask;
    private ScheduledTask saveTask;

    public PriceSvc(Logger log, CfgLoad cfgLoad, SrvRepo repo) {
        this.log = log;
        this.cfgLoad = cfgLoad;
        this.repo = repo;
    }

    public CompletableFuture<Void> load() {
        return repo.loadPrices().thenAccept(saved -> {
            CatCfg cats = cfgLoad.cats();
            prices.clear();
            dirty.clear();
            long now = System.currentTimeMillis();
            for (ShopItem item : cats.itemsByKey().values()) {
                PriceState old = saved.get(item.key());
                if (old != null) {
                    prices.put(item.key(), clampState(item, old.buyPrice(), old.sellPrice(), old.updatedAt()));
                } else {
                    prices.put(item.key(), new PriceState(item.key(), item.buyPrice(), item.sellPrice(), now));
                }
            }
        });
    }

    public void reload() {
        CatCfg cats = cfgLoad.cats();
        long now = System.currentTimeMillis();
        prices.keySet().retainAll(cats.itemsByKey().keySet());
        for (ShopItem item : cats.itemsByKey().values()) {
            prices.compute(item.key(), (k, old) -> old == null
                    ? new PriceState(k, item.buyPrice(), item.sellPrice(), now)
                    : clampState(item, old.buyPrice(), old.sellPrice(), now));
        }
    }

    public void start(Exec exec) {
        stop(exec);
        Cfg.SrvCfg srv = cfgLoad.cfg().srvCfg();
        if (!srv.enabled() || !srv.dynEnabled()) {
            return;
        }
        long recSec = srv.priceRecoverySec();
        long saveSec = srv.priceSaveSec();
        recoveryTask = exec.asyncRepeating(recSec, recSec, TimeUnit.SECONDS, t -> recoverStep(srv.priceRecoveryStepPct()));
        saveTask = exec.asyncRepeating(saveSec, saveSec, TimeUnit.SECONDS, t -> flush());
    }

    public void stop(Exec exec) {
        if (recoveryTask != null) {
            exec.cancel(recoveryTask);
            recoveryTask = null;
        }
        if (saveTask != null) {
            exec.cancel(saveTask);
            saveTask = null;
        }
    }

    public double buyUnitPrice(ShopItem item) {
        PriceState st = prices.get(item.key());
        if (st == null || !cfgLoad.cfg().srvCfg().dynEnabled()) {
            return item.buyPrice();
        }
        return st.buyPrice();
    }

    public double sellUnitPrice(ShopItem item) {
        PriceState st = prices.get(item.key());
        if (st == null || !cfgLoad.cfg().srvCfg().dynEnabled()) {
            return item.sellPrice();
        }
        return st.sellPrice();
    }

    public double buyTotal(ShopItem item, int qty) {
        return InvCheck.computeTotal(buyUnitPrice(item), item.amount(), qty);
    }

    public double sellTotal(ShopItem item, int qty) {
        return InvCheck.computeTotal(sellUnitPrice(item), item.amount(), qty);
    }

    public void onBuy(ShopItem item, int qty) {
        if (!cfgLoad.cfg().srvCfg().dynEnabled() || item.demandStep() <= 0.0) {
            return;
        }
        double units = (double) qty / Math.max(1, item.amount());
        double mult = 1.0 + (item.demandStep() / 100.0) * units;
        long now = System.currentTimeMillis();
        prices.compute(item.key(), (k, cur) -> {
            double buy = cur == null ? item.buyPrice() : cur.buyPrice();
            double sell = cur == null ? item.sellPrice() : cur.sellPrice();
            double nextBuy = item.canBuy() ? clamp(buy * mult, item.minPrice(), item.maxPrice()) : buy;
            double nextSell = item.canSell() ? scaleSell(item, sell, buy, nextBuy, mult) : sell;
            return clampState(item, nextBuy, nextSell, now);
        });
        dirty.add(item.key());
    }

    public void onSell(ShopItem item, int qty) {
        if (!cfgLoad.cfg().srvCfg().dynEnabled() || item.demandStep() <= 0.0) {
            return;
        }
        double units = (double) qty / Math.max(1, item.amount());
        double mult = Math.max(0.5, 1.0 - (item.demandStep() / 100.0) * units);
        long now = System.currentTimeMillis();
        prices.compute(item.key(), (k, cur) -> {
            double buy = cur == null ? item.buyPrice() : cur.buyPrice();
            double sell = cur == null ? item.sellPrice() : cur.sellPrice();
            double nextBuy = item.canBuy() ? clamp(buy * mult, item.minPrice(), item.maxPrice()) : buy;
            double nextSell = item.canSell() ? scaleSell(item, sell, buy, nextBuy, mult) : sell;
            return clampState(item, nextBuy, nextSell, now);
        });
        dirty.add(item.key());
    }

    public void recoverStep(double stepPct) {
        CatCfg cats = cfgLoad.cats();
        if (cats == null || stepPct <= 0.0) {
            return;
        }
        double ratio = stepPct / 100.0;
        long now = System.currentTimeMillis();
        for (ShopItem item : cats.itemsByKey().values()) {
            prices.computeIfPresent(item.key(), (k, cur) -> {
                double nextBuy = stepToward(cur.buyPrice(), item.buyPrice(), ratio);
                double nextSell = stepToward(cur.sellPrice(), item.sellPrice(), ratio);
                if (nextBuy == cur.buyPrice() && nextSell == cur.sellPrice()) {
                    return cur;
                }
                dirty.add(k);
                return clampState(item, nextBuy, nextSell, now);
            });
        }
    }

    public CompletableFuture<Void> flush() {
        if (dirty.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }
        List<PriceState> batch = new ArrayList<>();
        for (String key : List.copyOf(dirty)) {
            if (dirty.remove(key)) {
                PriceState st = prices.get(key);
                if (st != null) {
                    batch.add(st);
                }
            }
        }
        if (batch.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }
        return repo.savePrices(batch).exceptionally(ex -> {
            for (PriceState st : batch) {
                dirty.add(st.itemKey());
            }
            log.log(Level.WARNING, "Не удалось сохранить динамические цены", ex);
            return null;
        });
    }

    static double stepToward(double current, double base, double ratio) {
        if (base <= 0.0 || current <= 0.0) {
            return base;
        }
        double diff = base - current;
        if (Math.abs(diff) < 0.01) {
            return base;
        }
        double step = Math.max(0.01, Math.abs(base) * ratio);
        if (Math.abs(diff) <= step) {
            return base;
        }
        return round2(current + Math.copySign(step, diff));
    }

    static PriceState clampState(ShopItem item, double buy, double sell, long updatedAt) {
        double finalBuy = item.canBuy() ? round2(clamp(buy, item.minPrice(), item.maxPrice())) : -1.0;
        double finalSell;
        if (!item.canSell()) {
            finalSell = -1.0;
        } else if (finalBuy > 0.0) {
            double maxSell = Math.min(item.maxPrice(), finalBuy * 0.95);
            double minSell = Math.min(item.minPrice() * 0.5, maxSell);
            finalSell = round2(clamp(sell, Math.max(0.01, minSell), maxSell));
        } else {
            finalSell = round2(clamp(sell, item.minPrice(), item.maxPrice()));
        }
        return new PriceState(item.key(), finalBuy, finalSell, updatedAt);
    }

    private static double scaleSell(ShopItem item, double curSell, double oldBuy, double nextBuy, double mult) {
        if (item.canBuy() && oldBuy > 0.0) {
            return curSell * (nextBuy / oldBuy);
        }
        return curSell * mult;
    }

    private static double clamp(double val, double min, double max) {
        if (!Double.isFinite(val)) {
            return min;
        }
        return Math.max(min, Math.min(max, val));
    }

    private static double round2(double val) {
        return Math.round(val * 100.0) / 100.0;
    }
}
