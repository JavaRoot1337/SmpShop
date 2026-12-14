package ru.javaroot.smpshop.srv;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public final class InvCheck {
    private InvCheck() {
    }

    public static double computeTotal(double batchPrice, int batchSize, int qty) {
        if (!Double.isFinite(batchPrice) || batchPrice <= 0.0 || batchSize <= 0 || qty <= 0) {
            return 0.0;
        }
        double unit = batchPrice / batchSize;
        double raw = unit * qty;
        if (!Double.isFinite(raw)) {
            return 0.0;
        }
        return Math.round(raw * 100.0) / 100.0;
    }

    public static int freeSpaceFor(Inventory inv, ItemStack template) {
        return freeSpaceFor(inv.getStorageContents(), template);
    }

    public static int freeSpaceFor(ItemStack[] storage, ItemStack template) {
        if (storage == null || template == null || template.getType().isAir()) {
            return 0;
        }
        int max = template.getMaxStackSize();
        long space = 0L;
        for (ItemStack slot : storage) {
            if (slot == null || slot.getType().isAir()) {
                space += max;
            } else if (slot.isSimilar(template) && slot.getAmount() < max) {
                space += max - slot.getAmount();
            }
        }
        return (int) Math.min(Integer.MAX_VALUE, space);
    }

    public static int countMatching(Inventory inv, ItemStack template) {
        return countMatching(inv.getStorageContents(), template);
    }

    public static int countMatching(ItemStack[] storage, ItemStack template) {
        if (storage == null || template == null || template.getType().isAir()) {
            return 0;
        }
        long count = 0L;
        for (ItemStack slot : storage) {
            if (slot != null && slot.isSimilar(template)) {
                count += slot.getAmount();
            }
        }
        return (int) Math.min(Integer.MAX_VALUE, count);
    }

    public static List<ItemStack> removeMatching(Inventory inv, ItemStack template, int amount) {
        ItemStack[] storage = inv.getStorageContents();
        List<ItemStack> removed = new ArrayList<>();
        int left = amount;
        for (int i = 0; i < storage.length && left > 0; i++) {
            ItemStack slot = storage[i];
            if (slot == null || !slot.isSimilar(template)) {
                continue;
            }
            int take = Math.min(left, slot.getAmount());
            ItemStack copy = slot.clone();
            copy.setAmount(take);
            removed.add(copy);
            if (take >= slot.getAmount()) {
                storage[i] = null;
            } else {
                slot.setAmount(slot.getAmount() - take);
            }
            left -= take;
        }
        inv.setStorageContents(storage);
        return removed;
    }
}
