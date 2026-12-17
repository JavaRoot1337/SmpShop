package ru.javaroot.smpshop.gui;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import ru.javaroot.smpshop.cfg.Cfg;
import ru.javaroot.smpshop.cfg.CfgLoad;
import ru.javaroot.smpshop.cfg.Msg;
import ru.javaroot.smpshop.plat.Exec;
import ru.javaroot.smpshop.plat.Hex;
import ru.javaroot.smpshop.plat.NumFmt;
import ru.javaroot.smpshop.srv.InvCheck;
import ru.javaroot.smpshop.srv.LimitSvc;
import ru.javaroot.smpshop.srv.PriceSvc;
import ru.javaroot.smpshop.srv.ShopCat;
import ru.javaroot.smpshop.srv.ShopItem;
import ru.javaroot.smpshop.srv.SrvTradeSvc;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class QtyGui {
    private static final int SIZE = 36;
    private static final int[] BUY_SLOTS = {10, 11, 12, 19, 20};
    private static final int[] SELL_SLOTS = {14, 15, 16, 24, 25};
    private static final int[] AMOUNTS = {1, 8, 16, 32, 64};

    private final CfgLoad cfgLoad;
    private final Exec exec;
    private final PriceSvc priceSvc;
    private final LimitSvc limits;
    private final SrvTradeSvc trade;
    private final ItemsGui itemsGui;

    public QtyGui(CfgLoad cfgLoad, Exec exec, PriceSvc priceSvc, LimitSvc limits,
                  SrvTradeSvc trade, ItemsGui itemsGui) {
        this.cfgLoad = cfgLoad;
        this.exec = exec;
        this.priceSvc = priceSvc;
        this.limits = limits;
        this.trade = trade;
        this.itemsGui = itemsGui;
    }

    public void open(Player p, ShopCat cat, int page, ShopItem item) {
        exec.entity(p, () -> {
            if (!p.isOnline()) {
                return;
            }
            Cfg.SrvCfg srv = cfgLoad.cfg().srvCfg();
            Msg msg = cfgLoad.msg();
            Map<Integer, Action> actions = new HashMap<>();
            Holder holder = new Holder(cat, page, item, actions);
            Inventory inv = Bukkit.createInventory(holder, SIZE, msg.comp("srv-qty-title"));
            holder.bind(inv);

            inv.setItem(13, ItemView.render(p, item, priceSvc, limits, srv, msg));

            int maxStack = item.material().getMaxStackSize();
            if (item.canBuy()) {
                for (int i = 0; i < AMOUNTS.length; i++) {
                    int qty = Math.min(AMOUNTS[i], maxStack);
                    if (i > 0 && qty == Math.min(AMOUNTS[i - 1], maxStack)) {
                        continue;
                    }
                    int slot = BUY_SLOTS[i];
                    double price = priceSvc.buyTotal(item, qty);
                    inv.setItem(slot, qtyButton(Material.LIME_STAINED_GLASS_PANE, "srv-qty-buy", qty, price, srv, msg));
                    actions.put(slot, new Action(true, qty));
                }
            }

            if (item.canSell()) {
                for (int i = 0; i < AMOUNTS.length; i++) {
                    int qty = Math.min(AMOUNTS[i], maxStack);
                    if (i > 0 && qty == Math.min(AMOUNTS[i - 1], maxStack)) {
                        continue;
                    }
                    int slot = SELL_SLOTS[i];
                    double price = priceSvc.sellTotal(item, qty);
                    inv.setItem(slot, qtyButton(Material.ORANGE_STAINED_GLASS_PANE, "srv-qty-sell", qty, price, srv, msg));
                    actions.put(slot, new Action(false, qty));
                }
                int count = InvCheck.countMatching(p.getInventory(), item.template());
                if (count > 0) {
                    double allPrice = priceSvc.sellTotal(item, count);
                    ItemStack allBtn = qtyButton(Material.HOPPER, "srv-qty-max", count, allPrice, srv, msg);
                    inv.setItem(22, allBtn);
                    actions.put(22, new Action(false, 0));
                }
            }

            ItemStack back = new ItemStack(Material.BARRIER);
            ItemMeta backMeta = back.getItemMeta();
            backMeta.displayName(Hex.noItalic(msg.comp("srv-back")));
            back.setItemMeta(backMeta);
            inv.setItem(31, back);

            GuiDecor.fill(inv, srv, null, null);
            p.openInventory(inv);
        });
    }

    private static ItemStack qtyButton(Material mat, String titleKey, int qty, double price,
                                       Cfg.SrvCfg srv, Msg msg) {
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Hex.noItalic(msg.comp(titleKey, Map.of("amount", qty))));
        meta.lore(List.of(
                Hex.noItalic(msg.comp("srv-qty-price", Map.of(
                        "price", NumFmt.full(price),
                        "currency", srv.currencySymbol()
                )))
        ));
        stack.setItemMeta(meta);
        return stack;
    }

    private record Action(boolean buy, int qty) {
    }

    private final class Holder extends SafeMenu {
        private final ShopCat cat;
        private final int page;
        private final ShopItem item;
        private final Map<Integer, Action> actions;

        private Holder(ShopCat cat, int page, ShopItem item, Map<Integer, Action> actions) {
            this.cat = cat;
            this.page = page;
            this.item = item;
            this.actions = actions;
        }

        @Override
        public void onClick(Player p, InventoryClickEvent event) {
            int raw = event.getRawSlot();
            if (raw == 31) {
                itemsGui.open(p, cat, page);
                return;
            }
            Action act = actions.get(raw);
            if (act == null) {
                return;
            }
            if (act.buy()) {
                trade.buy(p, item, act.qty(), () -> refreshIfOpen(p));
            } else {
                trade.sell(p, item, act.qty(), () -> refreshIfOpen(p));
            }
        }

        private void refreshIfOpen(Player p) {
            if (p.isOnline() && p.getOpenInventory().getTopInventory().getHolder() == this) {
                open(p, cat, page, item);
            }
        }
    }
}
