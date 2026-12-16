package ru.javaroot.smpshop.srv;

import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import ru.javaroot.smpshop.cfg.Cfg;
import ru.javaroot.smpshop.cfg.CfgLoad;
import ru.javaroot.smpshop.cfg.Msg;
import ru.javaroot.smpshop.db.SrvRepo;
import ru.javaroot.smpshop.hook.econ.EconSvc;
import ru.javaroot.smpshop.plat.Exec;
import ru.javaroot.smpshop.plat.Hex;
import ru.javaroot.smpshop.plat.NumFmt;
import ru.javaroot.smpshop.plat.SoundSvc;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class SrvTradeSvc {
    public static final String PERM_BYPASS_LIMITS = "smpshop.bypass.limits";

    private final Logger log;
    private final CfgLoad cfgLoad;
    private final EconSvc econ;
    private final PriceSvc priceSvc;
    private final LimitSvc limits;
    private final StatsSvc stats;
    private final SrvRepo repo;
    private final SoundSvc sounds;
    private final Exec exec;
    private final Set<UUID> busy = ConcurrentHashMap.newKeySet();

    public SrvTradeSvc(Logger log, CfgLoad cfgLoad, EconSvc econ, PriceSvc priceSvc,
                       LimitSvc limits, StatsSvc stats, SrvRepo repo, SoundSvc sounds, Exec exec) {
        this.log = log;
        this.cfgLoad = cfgLoad;
        this.econ = econ;
        this.priceSvc = priceSvc;
        this.limits = limits;
        this.stats = stats;
        this.repo = repo;
        this.sounds = sounds;
        this.exec = exec;
    }

    public void buy(Player p, ShopItem item, int qty, Runnable onComplete) {
        Cfg.SrvCfg srv = cfgLoad.cfg().srvCfg();
        Msg msg = cfgLoad.msg();
        if (!srv.enabled()) {
            msg.send(p, "srv-disabled");
            return;
        }
        if (!econ.available()) {
            msg.send(p, "srv-economy-missing");
            return;
        }
        if (!item.canBuy()) {
            msg.send(p, "srv-buy-disabled");
            return;
        }
        if (qty < 1 || qty > 2304) {
            return;
        }
        UUID id = p.getUniqueId();
        if (!busy.add(id)) {
            msg.send(p, "srv-trade-busy");
            return;
        }
        boolean bypass = p.hasPermission(PERM_BYPASS_LIMITS);
        if (!limits.tryConsumeBuy(id, item, qty, bypass)) {
            busy.remove(id);
            msg.send(p, "srv-limit-hit");
            return;
        }
        if (!srv.dropOnFull() && InvCheck.freeSpaceFor(p.getInventory(), item.template()) < qty) {
            limits.rollbackBuy(id, item, qty, bypass);
            busy.remove(id);
            msg.send(p, "purchase-full-inventory");
            return;
        }
        double total = priceSvc.buyTotal(item, qty);
        econ.withdraw(id, total).whenComplete((paid, err) -> {
            if (err != null || !Boolean.TRUE.equals(paid)) {
                limits.rollbackBuy(id, item, qty, bypass);
                busy.remove(id);
                exec.entity(p, () -> msg.send(p, "srv-no-money", Map.of(
                        "price", NumFmt.full(total),
                        "currency", srv.currencySymbol()
                )));
                return;
            }
            Runnable rollbackPaid = () -> {
                limits.rollbackBuy(id, item, qty, bypass);
                econ.deposit(id, total).whenComplete((ignored, refundErr) -> {
                    if (refundErr != null) {
                        log.log(Level.SEVERE, "Не удалось вернуть средства игроку " + id, refundErr);
                    }
                    busy.remove(id);
                });
            };
            Exec.Result scheduled = exec.entity(p, () -> {
                if (!p.isOnline()) {
                    rollbackPaid.run();
                    return;
                }
                if (!srv.dropOnFull() && InvCheck.freeSpaceFor(p.getInventory(), item.template()) < qty) {
                    rollbackPaid.run();
                    msg.send(p, "purchase-full-inventory");
                    return;
                }
                giveItems(p, item.template(), qty, srv.dropOnFull());
                priceSvc.onBuy(item, qty);
                stats.recordBuy(id, item.key(), qty, total);
                repo.logTrade(id, p.getName(), item.key(), "BUY", qty, total, System.currentTimeMillis())
                        .exceptionally(logErr -> {
                            log.log(Level.WARNING, "Не удалось записать покупку в БД", logErr);
                            return null;
                        });
                busy.remove(id);
                sendFeedback(p, item, qty, total, true);
                sounds.serverBuy(p);
                if (onComplete != null) {
                    onComplete.run();
                }
            }, rollbackPaid);
            if (scheduled != Exec.Result.SCHEDULED) {
                rollbackPaid.run();
            }
        });
    }

    public void sell(Player p, ShopItem item, int requestedQty, Runnable onComplete) {
        Cfg.SrvCfg srv = cfgLoad.cfg().srvCfg();
        Msg msg = cfgLoad.msg();
        if (!srv.enabled()) {
            msg.send(p, "srv-disabled");
            return;
        }
        if (!econ.available()) {
            msg.send(p, "srv-economy-missing");
            return;
        }
        if (!item.canSell()) {
            msg.send(p, "srv-sell-disabled");
            return;
        }
        UUID id = p.getUniqueId();
        if (!busy.add(id)) {
            msg.send(p, "srv-trade-busy");
            return;
        }
        ItemStack template = item.template();
        int available = InvCheck.countMatching(p.getInventory(), template);
        if (available < 1) {
            busy.remove(id);
            msg.send(p, "srv-no-items");
            return;
        }
        boolean bypass = p.hasPermission(PERM_BYPASS_LIMITS);
        int remLimit = limits.remainingSell(id, item, bypass);
        if (remLimit < 1) {
            busy.remove(id);
            msg.send(p, "srv-limit-hit");
            return;
        }
        int qty = requestedQty <= 0 ? Math.min(available, remLimit) : Math.min(requestedQty, Math.min(available, remLimit));
        if (qty < 1 || !limits.tryConsumeSell(id, item, qty, bypass)) {
            busy.remove(id);
            msg.send(p, "srv-limit-hit");
            return;
        }
        List<ItemStack> removed = InvCheck.removeMatching(p.getInventory(), template, qty);
        int actualQty = removed.stream().mapToInt(ItemStack::getAmount).sum();
        if (actualQty != qty) {
            restoreItems(p, removed);
            limits.rollbackSell(id, item, qty, bypass);
            busy.remove(id);
            msg.send(p, "srv-no-items");
            return;
        }
        double total = priceSvc.sellTotal(item, qty);
        econ.deposit(id, total).whenComplete((paid, err) -> {
            if (err != null || !Boolean.TRUE.equals(paid)) {
                limits.rollbackSell(id, item, qty, bypass);
                exec.entity(p, () -> {
                    restoreItems(p, removed);
                    busy.remove(id);
                    msg.send(p, "srv-economy-missing");
                }, () -> busy.remove(id));
                return;
            }
            priceSvc.onSell(item, qty);
            stats.recordSell(id, item.key(), qty, total);
            repo.logTrade(id, p.getName(), item.key(), "SELL", qty, total, System.currentTimeMillis())
                    .exceptionally(logErr -> {
                        log.log(Level.WARNING, "Не удалось записать продажу в БД", logErr);
                        return null;
                    });
            busy.remove(id);
            exec.entity(p, () -> {
                if (!p.isOnline()) {
                    return;
                }
                sendFeedback(p, item, qty, total, false);
                sounds.serverSell(p);
                if (onComplete != null) {
                    onComplete.run();
                }
            });
        });
    }

    public void sellAllCategory(Player p, ShopCat cat, Runnable onComplete) {
        Cfg.SrvCfg srv = cfgLoad.cfg().srvCfg();
        Msg msg = cfgLoad.msg();
        if (!srv.enabled()) {
            msg.send(p, "srv-disabled");
            return;
        }
        if (!econ.available()) {
            msg.send(p, "srv-economy-missing");
            return;
        }
        UUID id = p.getUniqueId();
        if (!busy.add(id)) {
            msg.send(p, "srv-trade-busy");
            return;
        }
        boolean bypass = p.hasPermission(PERM_BYPASS_LIMITS);
        List<SoldBatch> batches = new java.util.ArrayList<>();
        double totalMoney = 0.0;
        int totalItems = 0;

        for (ShopItem item : cat.items()) {
            if (!item.canSell()) {
                continue;
            }
            int available = InvCheck.countMatching(p.getInventory(), item.template());
            if (available < 1) {
                continue;
            }
            int remLimit = limits.remainingSell(id, item, bypass);
            int qty = Math.min(available, remLimit);
            if (qty < 1 || !limits.tryConsumeSell(id, item, qty, bypass)) {
                continue;
            }
            List<ItemStack> removed = InvCheck.removeMatching(p.getInventory(), item.template(), qty);
            int actual = removed.stream().mapToInt(ItemStack::getAmount).sum();
            if (actual != qty) {
                restoreItems(p, removed);
                limits.rollbackSell(id, item, qty, bypass);
                continue;
            }
            double sum = priceSvc.sellTotal(item, qty);
            batches.add(new SoldBatch(item, qty, sum, removed));
            totalMoney += sum;
            totalItems += qty;
        }

        if (batches.isEmpty() || totalItems < 1) {
            busy.remove(id);
            msg.send(p, "srv-no-items");
            return;
        }

        double finalMoney = Math.round(totalMoney * 100.0) / 100.0;
        int finalItems = totalItems;
        econ.deposit(id, finalMoney).whenComplete((paid, err) -> {
            if (err != null || !Boolean.TRUE.equals(paid)) {
                for (SoldBatch b : batches) {
                    limits.rollbackSell(id, b.item(), b.qty(), bypass);
                }
                exec.entity(p, () -> {
                    for (SoldBatch b : batches) {
                        restoreItems(p, b.removed());
                    }
                    busy.remove(id);
                    msg.send(p, "srv-economy-missing");
                }, () -> busy.remove(id));
                return;
            }
            long now = System.currentTimeMillis();
            for (SoldBatch b : batches) {
                priceSvc.onSell(b.item(), b.qty());
                stats.recordSell(id, b.item().key(), b.qty(), b.sum());
                repo.logTrade(id, p.getName(), b.item().key(), "SELL", b.qty(), b.sum(), now)
                        .exceptionally(logErr -> {
                            log.log(Level.WARNING, "Не удалось записать продажу в БД", logErr);
                            return null;
                        });
            }
            busy.remove(id);
            exec.entity(p, () -> {
                if (!p.isOnline()) {
                    return;
                }
                Map<String, Object> vars = Map.of(
                        "amount", finalItems,
                        "price", NumFmt.full(finalMoney),
                        "currency", srv.currencySymbol()
                );
                msg.send(p, "srv-sell-all-ok", vars);
                sounds.serverSell(p);
                if (onComplete != null) {
                    onComplete.run();
                }
            });
        });
    }

    private record SoldBatch(ShopItem item, int qty, double sum, List<ItemStack> removed) {
    }

    private void sendFeedback(Player p, ShopItem item, int qty, double total, boolean buy) {
        Cfg.SrvCfg srv = cfgLoad.cfg().srvCfg();
        Msg msg = cfgLoad.msg();
        Component itemComp = item.displayName().isBlank()
                ? Component.translatable(item.material().translationKey())
                : Hex.parse(item.displayName());
        Map<String, Object> vars = Map.of(
                "amount", qty,
                "price", NumFmt.full(total),
                "currency", srv.currencySymbol()
        );
        Map<String, Component> comps = Map.of("item", itemComp);
        msg.send(p, buy ? "srv-buy-ok" : "srv-sell-ok", vars, comps);
        p.sendActionBar(msg.comp(buy ? "srv-buy-ab" : "srv-sell-ab", vars, comps));
    }

    private static void giveItems(Player p, ItemStack template, int amount, boolean dropOnFull) {
        int max = template.getMaxStackSize();
        int left = amount;
        while (left > 0) {
            int stackAmt = Math.min(max, left);
            ItemStack give = template.clone();
            give.setAmount(stackAmt);
            Map<Integer, ItemStack> overflow = p.getInventory().addItem(give);
            if (dropOnFull && !overflow.isEmpty()) {
                overflow.values().forEach(extra -> p.getWorld().dropItemNaturally(p.getLocation(), extra));
            }
            left -= stackAmt;
        }
    }

    private static void restoreItems(Player p, List<ItemStack> items) {
        for (ItemStack item : items) {
            Map<Integer, ItemStack> overflow = p.getInventory().addItem(item);
            overflow.values().forEach(extra -> p.getWorld().dropItemNaturally(p.getLocation(), extra));
        }
    }
}
