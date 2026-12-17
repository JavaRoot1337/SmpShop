package ru.javaroot.smpshop.gui;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import ru.javaroot.smpshop.cfg.Cfg;
import ru.javaroot.smpshop.cfg.CfgLoad;
import ru.javaroot.smpshop.cfg.Msg;
import ru.javaroot.smpshop.plat.Exec;
import ru.javaroot.smpshop.plat.Hex;
import ru.javaroot.smpshop.srv.LimitSvc;
import ru.javaroot.smpshop.srv.PriceSvc;
import ru.javaroot.smpshop.srv.ShopCat;
import ru.javaroot.smpshop.srv.ShopItem;
import ru.javaroot.smpshop.srv.SrvTradeSvc;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ItemsGui {
    private final CfgLoad cfgLoad;
    private final Exec exec;
    private final PriceSvc priceSvc;
    private final LimitSvc limits;
    private final SrvTradeSvc trade;
    private final CatGui catGui;
    private QtyGui qtyGui;

    public ItemsGui(CfgLoad cfgLoad, Exec exec, PriceSvc priceSvc, LimitSvc limits,
                    SrvTradeSvc trade, CatGui catGui) {
        this.cfgLoad = cfgLoad;
        this.exec = exec;
        this.priceSvc = priceSvc;
        this.limits = limits;
        this.trade = trade;
        this.catGui = catGui;
    }

    public void bindQtyGui(QtyGui qtyGui) {
        this.qtyGui = qtyGui;
    }

    public void open(Player p, ShopCat cat, int page) {
        exec.entity(p, () -> {
            if (!p.isOnline()) {
                return;
            }
            Cfg.SrvCfg srv = cfgLoad.cfg().srvCfg();
            Msg msg = cfgLoad.msg();
            int size = cat.menuSize();
            int perPage = size - 9;
            int total = cat.items().size();
            int pages = Math.max(1, (total + perPage - 1) / perPage);
            int cur = Math.max(0, Math.min(page, pages - 1));
            int from = cur * perPage;
            int to = Math.min(total, from + perPage);

            Map<Integer, ShopItem> itemSlots = new HashMap<>();
            Holder holder = new Holder(cat, cur, pages, itemSlots);
            Inventory inv = Bukkit.createInventory(
                    holder,
                    size,
                    msg.comp("srv-item-title", Map.of("category", cat.title(), "page", cur + 1))
            );
            holder.bind(inv);

            int nextAuto = 0;
            for (int i = from; i < to; i++) {
                ShopItem item = cat.items().get(i);
                int slot = item.slot() >= 0 && item.slot() < perPage ? item.slot() : nextAuto++;
                while (slot < perPage && itemSlots.containsKey(slot)) {
                    slot++;
                }
                if (slot >= perPage) {
                    continue;
                }
                itemSlots.put(slot, item);
                inv.setItem(slot, ItemView.render(p, item, priceSvc, limits, srv, msg));
            }

            int bottom = size - 9;
            inv.setItem(bottom, navBtn(Material.BARRIER, msg.comp("srv-back")));
            if (cur > 0) {
                inv.setItem(bottom + 2, navBtn(Material.SPECTRAL_ARROW, msg.comp("srv-prev")));
            }
            inv.setItem(bottom + 4, navBtn(Material.HOPPER, msg.comp("srv-sell-all"), msg.comp("srv-sell-all-lore")));
            if (cur + 1 < pages) {
                inv.setItem(bottom + 6, navBtn(Material.ARROW, msg.comp("srv-next")));
            }
            GuiDecor.fillBottomRow(inv, srv);
            p.openInventory(inv);
        });
    }

    private static ItemStack navBtn(Material mat, net.kyori.adventure.text.Component name,
                                    net.kyori.adventure.text.Component... lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Hex.noItalic(name));
        if (lore.length > 0) {
            List<net.kyori.adventure.text.Component> lines = new java.util.ArrayList<>(lore.length);
            for (var line : lore) {
                lines.add(Hex.noItalic(line));
            }
            meta.lore(lines);
        }
        item.setItemMeta(meta);
        return item;
    }

    private final class Holder extends SafeMenu {
        private final ShopCat cat;
        private final int page;
        private final int pages;
        private final Map<Integer, ShopItem> itemSlots;

        private Holder(ShopCat cat, int page, int pages, Map<Integer, ShopItem> itemSlots) {
            this.cat = cat;
            this.page = page;
            this.pages = pages;
            this.itemSlots = itemSlots;
        }

        @Override
        public void onClick(Player p, InventoryClickEvent event) {
            int raw = event.getRawSlot();
            int bottom = getInventory().getSize() - 9;
            if (raw == bottom) {
                catGui.open(p);
                return;
            }
            if (raw == bottom + 2 && page > 0) {
                open(p, cat, page - 1);
                return;
            }
            if (raw == bottom + 6 && page + 1 < pages) {
                open(p, cat, page + 1);
                return;
            }
            if (raw == bottom + 4) {
                trade.sellAllCategory(p, cat, () -> refreshIfOpen(p));
                return;
            }
            ShopItem item = itemSlots.get(raw);
            if (item == null) {
                return;
            }
            ClickType click = event.getClick();
            if (click == ClickType.SHIFT_LEFT) {
                if (qtyGui != null) {
                    qtyGui.open(p, cat, page, item);
                }
                return;
            }
            if (click == ClickType.LEFT) {
                trade.buy(p, item, 1, () -> refreshIfOpen(p));
                return;
            }
            if (click == ClickType.RIGHT) {
                trade.sell(p, item, 1, () -> refreshIfOpen(p));
                return;
            }
            if (click == ClickType.SHIFT_RIGHT) {
                trade.sell(p, item, 0, () -> refreshIfOpen(p));
            }
        }

        private void refreshIfOpen(Player p) {
            if (p.isOnline() && p.getOpenInventory().getTopInventory().getHolder() == this) {
                open(p, cat, page);
            }
        }
    }
}
