package ru.javaroot.smpshop.cfg;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import ru.javaroot.smpshop.srv.ItemParse;
import ru.javaroot.smpshop.srv.ShopCat;
import ru.javaroot.smpshop.srv.ShopItem;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public record CatCfg(
        String menuTitle,
        int menuSize,
        Material filler,
        String fillerName,
        Map<String, ShopCat> categories,
        Map<String, ShopItem> itemsByKey
) {
    public CatCfg {
        categories = Map.copyOf(categories);
        itemsByKey = Map.copyOf(itemsByKey);
    }

    public static CatCfg from(FileConfiguration raw) {
        String title = raw.getString("menu.title", "&8Магазин сервера");
        int size = raw.getInt("menu.size", 45);
        if (size < 27 || size > 54 || size % 9 != 0) {
            throw new IllegalStateException("Неверный menu.size в categories.yml: " + size);
        }
        String fillerRaw = raw.getString("menu.filler", "GRAY_STAINED_GLASS_PANE");
        Material filler = Material.matchMaterial(fillerRaw.trim().toUpperCase(Locale.ROOT));
        if (filler == null || filler == Material.AIR || filler == Material.CAVE_AIR || filler == Material.VOID_AIR) {
            filler = Material.GRAY_STAINED_GLASS_PANE;
        }
        String fillerName = raw.getString("menu.filler-name", " ");

        ConfigurationSection catsSec = raw.getConfigurationSection("categories");
        Map<String, ShopCat> cats = new LinkedHashMap<>();
        Map<String, ShopItem> byKey = new LinkedHashMap<>();
        if (catsSec != null) {
            for (String rawId : catsSec.getKeys(false)) {
                String id = rawId.trim().toLowerCase(Locale.ROOT);
                ConfigurationSection sec = catsSec.getConfigurationSection(rawId);
                if (sec == null) {
                    continue;
                }
                int slot = sec.getInt("slot", 0);
                if (slot < 0 || slot >= size) {
                    throw new IllegalStateException("Неверный слот категории " + id + ": " + slot);
                }
                String iconRaw = sec.getString("icon", "CHEST");
                Material icon = Material.matchMaterial(iconRaw.trim().toUpperCase(Locale.ROOT));
                if (icon == null || icon == Material.AIR || icon == Material.CAVE_AIR || icon == Material.VOID_AIR) {
                    throw new IllegalStateException("Неверная иконка категории " + id + ": " + iconRaw);
                }
                String catTitle = sec.getString("name", id);
                List<String> catLore = sec.getStringList("lore");
                int catSize = sec.getInt("menu-size", 54);
                if (catSize < 27 || catSize > 54 || catSize % 9 != 0) {
                    throw new IllegalStateException("Неверный menu-size категории " + id + ": " + catSize);
                }

                List<ShopItem> items = new ArrayList<>();
                ConfigurationSection itemsSec = sec.getConfigurationSection("items");
                if (itemsSec != null) {
                    for (String itemId : itemsSec.getKeys(false)) {
                        ShopItem parsed = ItemParse.parse(id, itemId, itemsSec.getConfigurationSection(itemId));
                        items.add(parsed);
                        byKey.put(parsed.key(), parsed);
                    }
                }
                cats.put(id, new ShopCat(id, slot, icon, catTitle, catLore, catSize, items));
            }
        }
        return new CatCfg(title, size, filler, fillerName == null ? " " : fillerName, cats, byKey);
    }

    public ShopCat category(String id) {
        if (id == null) {
            return null;
        }
        return categories.get(id.toLowerCase(Locale.ROOT));
    }

    public ShopItem item(String key) {
        if (key == null) {
            return null;
        }
        return itemsByKey.get(key.toLowerCase(Locale.ROOT));
    }
}
