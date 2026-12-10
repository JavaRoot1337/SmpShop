package ru.javaroot.smpshop.srv;

import org.bukkit.Material;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Map;

public record ShopItem(
        String id,
        String categoryId,
        int slot,
        Material material,
        int amount,
        double buyPrice,
        double sellPrice,
        double minPrice,
        double maxPrice,
        double demandStep,
        int dailyBuyLimit,
        int dailySellLimit,
        int globalBuyLimit,
        int globalSellLimit,
        String displayName,
        List<String> loreLines,
        Map<String, Integer> enchants,
        int customModelData,
        List<ItemFlag> flags
) {
    public ShopItem {
        loreLines = List.copyOf(loreLines);
        enchants = Map.copyOf(enchants);
        flags = List.copyOf(flags);
    }

    public ItemStack template() {
        return new ItemStack(material, amount);
    }

    public boolean canBuy() {
        return buyPrice > 0.0;
    }

    public boolean canSell() {
        return sellPrice > 0.0;
    }

    public String key() {
        return categoryId + ":" + id;
    }
}
