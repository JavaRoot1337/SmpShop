package ru.javaroot.smpshop.gui;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import ru.javaroot.smpshop.cfg.CatCfg;
import ru.javaroot.smpshop.cfg.CfgLoad;
import ru.javaroot.smpshop.plat.Exec;
import ru.javaroot.smpshop.plat.Hex;
import ru.javaroot.smpshop.srv.ShopCat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class CatGui {
    private final CfgLoad cfgLoad;
    private final Exec exec;
    private ItemsGui itemsGui;

    public CatGui(CfgLoad cfgLoad, Exec exec) {
        this.cfgLoad = cfgLoad;
        this.exec = exec;
    }

    public void bindItemsGui(ItemsGui itemsGui) {
        this.itemsGui = itemsGui;
    }

    public void open(Player p) {
        CatCfg cats = cfgLoad.cats();
        exec.entity(p, () -> {
            if (!p.isOnline()) {
                return;
            }
            Map<Integer, ShopCat> slots = new HashMap<>();
            Holder holder = new Holder(slots);
            Inventory inv = Bukkit.createInventory(holder, cats.menuSize(), Hex.parse(cats.menuTitle()));
            holder.bind(inv);

            for (ShopCat cat : cats.categories().values()) {
                slots.put(cat.slot(), cat);
                inv.setItem(cat.slot(), buildIcon(cat));
            }
            GuiDecor.fill(inv, cfgLoad.cfg().srvCfg(), cats.filler(), cats.fillerName());
            p.openInventory(inv);
        });
    }

    private static ItemStack buildIcon(ShopCat cat) {
        ItemStack icon = new ItemStack(cat.icon());
        ItemMeta meta = icon.getItemMeta();
        meta.displayName(Hex.noItalic(Hex.parse(cat.title())));
        if (!cat.lore().isEmpty()) {
            List<Component> lore = new ArrayList<>(cat.lore().size());
            for (String line : cat.lore()) {
                lore.add(Hex.noItalic(Hex.parse(line)));
            }
            meta.lore(lore);
        }
        icon.setItemMeta(meta);
        return icon;
    }

    private final class Holder extends SafeMenu {
        private final Map<Integer, ShopCat> slots;

        private Holder(Map<Integer, ShopCat> slots) {
            this.slots = slots;
        }

        @Override
        public void onClick(Player p, InventoryClickEvent event) {
            ShopCat cat = slots.get(event.getRawSlot());
            if (cat == null) {
                return;
            }
            if (!p.hasPermission(cat.permission())) {
                cfgLoad.msg().send(p, "srv-category-no-perm", Map.of("category", cat.id()));
                return;
            }
            if (itemsGui != null) {
                itemsGui.open(p, cat, 0);
            }
        }
    }
}
