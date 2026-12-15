package ru.javaroot.smpshop.srv;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import ru.javaroot.smpshop.cfg.Cfg;
import ru.javaroot.smpshop.cfg.CfgLoad;
import ru.javaroot.smpshop.db.SrvRepo;
import ru.javaroot.smpshop.plat.Exec;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class LimitSvc {
    private static final String GLOBAL = "GLOBAL";

    private final Logger log;
    private final CfgLoad cfgLoad;
    private final SrvRepo repo;
    private final Map<String, LimitEntry> cache = new ConcurrentHashMap<>();
    private final Set<String> dirty = ConcurrentHashMap.newKeySet();
    private ScheduledTask saveTask;

    public LimitSvc(Logger log, CfgLoad cfgLoad, SrvRepo repo) {
        this.log = log;
        this.cfgLoad = cfgLoad;
        this.repo = repo;
    }

    public CompletableFuture<Void> load() {
        long day = currentDay();
        return repo.loadLimits(day).thenAccept(list -> {
            cache.clear();
            dirty.clear();
            for (SrvRepo.LimitRecord r : list) {
                cache.put(key(r.scopeKey(), r.itemKey()), new LimitEntry(r.scopeKey(), r.itemKey(), r.resetDay(), r.bought(), r.sold()));
            }
        });
    }

    public void start(Exec exec) {
        stop(exec);
        Cfg.SrvCfg srv = cfgLoad.cfg().srvCfg();
        if (!srv.enabled() || !srv.limitsEnabled()) {
            return;
        }
        long sec = srv.limitsSaveSec();
        saveTask = exec.asyncRepeating(sec, sec, TimeUnit.SECONDS, t -> flush());
    }

    public void stop(Exec exec) {
        if (saveTask != null) {
            exec.cancel(saveTask);
            saveTask = null;
        }
    }

    public int remainingBuy(UUID playerId, ShopItem item, boolean bypass) {
        if (bypass || !cfgLoad.cfg().srvCfg().limitsEnabled()) {
            return Integer.MAX_VALUE;
        }
        long day = currentDay();
        int rem = Integer.MAX_VALUE;
        if (item.dailyBuyLimit() > 0) {
            int used = usedBought(playerId.toString(), item.key(), day);
            rem = Math.min(rem, Math.max(0, item.dailyBuyLimit() - used));
        }
        if (item.globalBuyLimit() > 0) {
            int used = usedBought(GLOBAL, item.key(), day);
            rem = Math.min(rem, Math.max(0, item.globalBuyLimit() - used));
        }
        return rem;
    }

    public int remainingSell(UUID playerId, ShopItem item, boolean bypass) {
        if (bypass || !cfgLoad.cfg().srvCfg().limitsEnabled()) {
            return Integer.MAX_VALUE;
        }
        long day = currentDay();
        int rem = Integer.MAX_VALUE;
        if (item.dailySellLimit() > 0) {
            int used = usedSold(playerId.toString(), item.key(), day);
            rem = Math.min(rem, Math.max(0, item.dailySellLimit() - used));
        }
        if (item.globalSellLimit() > 0) {
            int used = usedSold(GLOBAL, item.key(), day);
            rem = Math.min(rem, Math.max(0, item.globalSellLimit() - used));
        }
        return rem;
    }

    public boolean tryConsumeBuy(UUID playerId, ShopItem item, int amount, boolean bypass) {
        if (amount <= 0) {
            return false;
        }
        if (bypass || !cfgLoad.cfg().srvCfg().limitsEnabled()) {
            return true;
        }
        long day = currentDay();
        String pScope = playerId.toString();
        if (item.dailyBuyLimit() > 0 && !tryAddBought(pScope, item.key(), day, amount, item.dailyBuyLimit())) {
            return false;
        }
        if (item.globalBuyLimit() > 0 && !tryAddBought(GLOBAL, item.key(), day, amount, item.globalBuyLimit())) {
            if (item.dailyBuyLimit() > 0) {
                addBought(pScope, item.key(), day, -amount);
            }
            return false;
        }
        return true;
    }

    public void rollbackBuy(UUID playerId, ShopItem item, int amount, boolean bypass) {
        if (amount <= 0 || bypass || !cfgLoad.cfg().srvCfg().limitsEnabled()) {
            return;
        }
        long day = currentDay();
        if (item.dailyBuyLimit() > 0) {
            addBought(playerId.toString(), item.key(), day, -amount);
        }
        if (item.globalBuyLimit() > 0) {
            addBought(GLOBAL, item.key(), day, -amount);
        }
    }

    public boolean tryConsumeSell(UUID playerId, ShopItem item, int amount, boolean bypass) {
        if (amount <= 0) {
            return false;
        }
        if (bypass || !cfgLoad.cfg().srvCfg().limitsEnabled()) {
            return true;
        }
        long day = currentDay();
        String pScope = playerId.toString();
        if (item.dailySellLimit() > 0 && !tryAddSold(pScope, item.key(), day, amount, item.dailySellLimit())) {
            return false;
        }
        if (item.globalSellLimit() > 0 && !tryAddSold(GLOBAL, item.key(), day, amount, item.globalSellLimit())) {
            if (item.dailySellLimit() > 0) {
                addSold(pScope, item.key(), day, -amount);
            }
            return false;
        }
        return true;
    }

    public void rollbackSell(UUID playerId, ShopItem item, int amount, boolean bypass) {
        if (amount <= 0 || bypass || !cfgLoad.cfg().srvCfg().limitsEnabled()) {
            return;
        }
        long day = currentDay();
        if (item.dailySellLimit() > 0) {
            addSold(playerId.toString(), item.key(), day, -amount);
        }
        if (item.globalSellLimit() > 0) {
            addSold(GLOBAL, item.key(), day, -amount);
        }
    }

    public CompletableFuture<Void> resetPlayer(UUID playerId) {
        String prefix = playerId + "|";
        cache.keySet().removeIf(k -> k.startsWith(prefix));
        dirty.removeIf(k -> k.startsWith(prefix));
        return repo.resetPlayerLimits(playerId);
    }

    public CompletableFuture<Void> flush() {
        if (dirty.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }
        long now = System.currentTimeMillis();
        List<SrvRepo.LimitRecord> batch = new ArrayList<>();
        for (String k : List.copyOf(dirty)) {
            if (dirty.remove(k)) {
                LimitEntry e = cache.get(k);
                if (e != null) {
                    batch.add(new SrvRepo.LimitRecord(e.scope, e.itemKey, e.resetDay, e.bought, e.sold, now));
                }
            }
        }
        if (batch.isEmpty()) {
            return CompletableFuture.completedFuture(null);
        }
        return repo.saveLimits(batch).exceptionally(ex -> {
            for (SrvRepo.LimitRecord r : batch) {
                dirty.add(key(r.scopeKey(), r.itemKey()));
            }
            log.log(Level.WARNING, "Не удалось сохранить лимиты игроков", ex);
            return null;
        });
    }

    public long currentDay() {
        int resetHour = cfgLoad.cfg().srvCfg().resetHour();
        return ZonedDateTime.now().minusHours(resetHour).toLocalDate().toEpochDay();
    }

    private int usedBought(String scope, String itemKey, long day) {
        LimitEntry e = cache.get(key(scope, itemKey));
        if (e == null) {
            return 0;
        }
        if (!GLOBAL.equals(scope) && e.resetDay != day) {
            return 0;
        }
        return e.bought;
    }

    private int usedSold(String scope, String itemKey, long day) {
        LimitEntry e = cache.get(key(scope, itemKey));
        if (e == null) {
            return 0;
        }
        if (!GLOBAL.equals(scope) && e.resetDay != day) {
            return 0;
        }
        return e.sold;
    }

    private boolean tryAddBought(String scope, String itemKey, long day, int delta, int limit) {
        String k = key(scope, itemKey);
        boolean[] ok = new boolean[1];
        cache.compute(k, (ignored, cur) -> {
            int baseBought = (cur == null || (!GLOBAL.equals(scope) && cur.resetDay != day)) ? 0 : cur.bought;
            int baseSold = (cur == null || (!GLOBAL.equals(scope) && cur.resetDay != day)) ? 0 : cur.sold;
            if ((long) baseBought + delta > limit) {
                return cur;
            }
            ok[0] = true;
            return new LimitEntry(scope, itemKey, GLOBAL.equals(scope) ? 0L : day, baseBought + delta, baseSold);
        });
        if (ok[0]) {
            dirty.add(k);
        }
        return ok[0];
    }

    private void addBought(String scope, String itemKey, long day, int delta) {
        String k = key(scope, itemKey);
        cache.computeIfPresent(k, (ignored, cur) -> {
            int baseBought = (!GLOBAL.equals(scope) && cur.resetDay != day) ? 0 : cur.bought;
            int nextBought = Math.max(0, baseBought + delta);
            return new LimitEntry(scope, itemKey, GLOBAL.equals(scope) ? 0L : day, nextBought, cur.sold);
        });
        dirty.add(k);
    }

    private boolean tryAddSold(String scope, String itemKey, long day, int delta, int limit) {
        String k = key(scope, itemKey);
        boolean[] ok = new boolean[1];
        cache.compute(k, (ignored, cur) -> {
            int baseBought = (cur == null || (!GLOBAL.equals(scope) && cur.resetDay != day)) ? 0 : cur.bought;
            int baseSold = (cur == null || (!GLOBAL.equals(scope) && cur.resetDay != day)) ? 0 : cur.sold;
            if ((long) baseSold + delta > limit) {
                return cur;
            }
            ok[0] = true;
            return new LimitEntry(scope, itemKey, GLOBAL.equals(scope) ? 0L : day, baseBought, baseSold + delta);
        });
        if (ok[0]) {
            dirty.add(k);
        }
        return ok[0];
    }

    private void addSold(String scope, String itemKey, long day, int delta) {
        String k = key(scope, itemKey);
        cache.computeIfPresent(k, (ignored, cur) -> {
            int baseSold = (!GLOBAL.equals(scope) && cur.resetDay != day) ? 0 : cur.sold;
            int nextSold = Math.max(0, baseSold + delta);
            return new LimitEntry(scope, itemKey, GLOBAL.equals(scope) ? 0L : day, cur.bought, nextSold);
        });
        dirty.add(k);
    }

    private static String key(String scope, String itemKey) {
        return scope + "|" + itemKey;
    }

    private record LimitEntry(String scope, String itemKey, long resetDay, int bought, int sold) {
    }
}
