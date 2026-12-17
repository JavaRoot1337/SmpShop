package ru.javaroot.smpshop.gui;

import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import ru.javaroot.smpshop.cfg.Cfg;
import ru.javaroot.smpshop.cfg.Msg;
import ru.javaroot.smpshop.plat.Hex;
import ru.javaroot.smpshop.plat.NumFmt;
import ru.javaroot.smpshop.srv.LimitSvc;
import ru.javaroot.smpshop.srv.PriceSvc;
import ru.javaroot.smpshop.srv.ShopItem;
import ru.javaroot.smpshop.srv.SrvTradeSvc;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ItemView {
    private ItemView() {
    }

    public static ItemStack render(Player p, ShopItem item, PriceSvc priceSvc, LimitSvc limits,
                                   Cfg.SrvCfg srv, Msg msg) {
        ItemStack stack = item.template();
        ItemMeta meta = stack.getItemMeta();
        List<Component> lore = meta.hasLore() && meta.lore() != null
                ? new ArrayList<>(meta.lore())
                : new ArrayList<>();
        if (!lore.isEmpty()) {
            lore.add(Component.empty());
        }

        String cur = srv.currencySymbol();
        if (item.canBuy()) {
            double buy = priceSvc.buyUnitPrice(item);
            lore.add(Hex.noItalic(msg.comp("srv-lore-buy", Map.of("price", NumFmt.full(buy), "currency", cur))));
        } else {
            lore.add(Hex.noItalic(msg.comp("srv-lore-buy-disabled")));
        }

        if (item.canSell()) {
            double sell = priceSvc.sellUnitPrice(item);
            lore.add(Hex.noItalic(msg.comp("srv-lore-sell", Map.of("price", NumFmt.full(sell), "currency", cur))));
        } else {
            lore.add(Hex.noItalic(msg.comp("srv-lore-sell-disabled")));
        }

        boolean bypass = p.hasPermission(SrvTradeSvc.PERM_BYPASS_LIMITS);
        UUID id = p.getUniqueId();
        if (!bypass && srv.limitsEnabled()) {
            if (item.dailyBuyLimit() > 0 || item.globalBuyLimit() > 0) {
                int rem = limits.remainingBuy(id, item, false);
                int max = item.dailyBuyLimit() > 0 ? item.dailyBuyLimit() : item.globalBuyLimit();
                String key = item.dailyBuyLimit() > 0 ? "srv-lore-daily-buy" : "srv-lore-global-buy";
                lore.add(Hex.noItalic(msg.comp(key, Map.of("left", rem, "max", max))));
            }
            if (item.dailySellLimit() > 0 || item.globalSellLimit() > 0) {
                int rem = limits.remainingSell(id, item, false);
                int max = item.dailySellLimit() > 0 ? item.dailySellLimit() : item.globalSellLimit();
                String key = item.dailySellLimit() > 0 ? "srv-lore-daily-sell" : "srv-lore-global-sell";
                lore.add(Hex.noItalic(msg.comp(key, Map.of("left", rem, "max", max))));
            }
        }

        lore.add(Component.empty());
        if (item.canBuy()) {
            lore.add(Hex.noItalic(msg.comp("srv-lore-hint-buy")));
        }
        if (item.canSell()) {
            lore.add(Hex.noItalic(msg.comp("srv-lore-hint-sell")));
        }

        meta.lore(lore);
        stack.setItemMeta(meta);
        return stack;
    }
}
