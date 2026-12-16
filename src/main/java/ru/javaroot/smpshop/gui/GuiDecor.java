package ru.javaroot.smpshop.gui;

import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import ru.javaroot.smpshop.cfg.Cfg;
import ru.javaroot.smpshop.plat.Hex;

public final class GuiDecor {
    private GuiDecor() {
    }

    public static void fill(Inventory inv, Cfg.SrvCfg srv, Material overrideMat, String overrideName) {
        if (!srv.decorEnabled()) {
            return;
        }
        Material mat = overrideMat != null ? overrideMat : srv.decorMat();
        String name = overrideName != null ? overrideName : srv.decorName();
        ItemStack pane = new ItemStack(mat);
        ItemMeta meta = pane.getItemMeta();
        meta.displayName(Hex.noItalic(Hex.parse(name)));
        pane.setItemMeta(meta);

        int size = inv.getSize();
        int rows = size / 9;
        for (int slot = 0; slot < size; slot++) {
            if (inv.getItem(slot) != null) {
                continue;
            }
            if (srv.decorBorderOnly() && !isBorder(slot, rows)) {
                continue;
            }
            inv.setItem(slot, pane.clone());
        }
    }

    public static void fillBottomRow(Inventory inv, Cfg.SrvCfg srv) {
        if (!srv.decorEnabled()) {
            return;
        }
        ItemStack pane = new ItemStack(srv.decorMat());
        ItemMeta meta = pane.getItemMeta();
        meta.displayName(Hex.noItalic(Hex.parse(srv.decorName())));
        pane.setItemMeta(meta);

        int start = inv.getSize() - 9;
        for (int slot = start; slot < inv.getSize(); slot++) {
            if (inv.getItem(slot) == null) {
                inv.setItem(slot, pane.clone());
            }
        }
    }

    private static boolean isBorder(int slot, int rows) {
        int row = slot / 9;
        int col = slot % 9;
        return row == 0 || row == rows - 1 || col == 0 || col == 8;
    }
}
