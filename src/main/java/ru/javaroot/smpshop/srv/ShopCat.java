package ru.javaroot.smpshop.srv;

import org.bukkit.Material;

import java.util.List;

public record ShopCat(
        String id,
        int slot,
        Material icon,
        String title,
        List<String> lore,
        int menuSize,
        List<ShopItem> items
) {
    public ShopCat {
        lore = List.copyOf(lore);
        items = List.copyOf(items);
    }

    public String permission() {
        return "smpshop.category." + id;
    }
}
