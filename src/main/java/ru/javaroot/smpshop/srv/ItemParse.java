package ru.javaroot.smpshop.srv;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.CustomModelData;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import ru.javaroot.smpshop.plat.Hex;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ItemParse {
    private ItemParse() {
    }

    public static ShopItem parse(String categoryId, String id, ConfigurationSection sec) {
        if (sec == null) {
            throw new IllegalStateException("Пустая секция товара: " + categoryId + "." + id);
        }
        String matRaw = sec.getString("material", "");
        Material mat = Material.matchMaterial(matRaw.trim().toUpperCase(Locale.ROOT));
        if (mat == null || mat == Material.AIR || mat == Material.CAVE_AIR || mat == Material.VOID_AIR
                || (Bukkit.getServer() != null && !mat.isItem())) {
            throw new IllegalStateException("Неверный материал товара " + categoryId + "." + id + ": " + matRaw);
        }
        int amount = sec.getInt("amount", 1);
        int maxStack = Bukkit.getServer() != null ? mat.getMaxStackSize() : 64;
        if (amount < 1 || amount > maxStack) {
            throw new IllegalStateException("Неверное количество товара " + categoryId + "." + id + ": " + amount);
        }
        int slot = sec.getInt("slot", -1);
        double buyPrice = sec.getDouble("buy-price", -1.0);
        double sellPrice = sec.getDouble("sell-price", -1.0);
        validatePrice(categoryId, id, "buy-price", buyPrice);
        validatePrice(categoryId, id, "sell-price", sellPrice);
        if (buyPrice <= 0.0 && sellPrice <= 0.0) {
            throw new IllegalStateException("У товара " + categoryId + "." + id + " не задана ни покупка, ни продажа");
        }

        double minDefault = buyPrice > 0.0 ? buyPrice * 0.5 : sellPrice * 0.5;
        double maxDefault = buyPrice > 0.0 ? buyPrice * 2.5 : sellPrice * 2.5;
        double minPrice = sec.getDouble("min-price", minDefault);
        double maxPrice = sec.getDouble("max-price", maxDefault);
        if (!Double.isFinite(minPrice) || !Double.isFinite(maxPrice) || minPrice <= 0.0 || maxPrice < minPrice) {
            throw new IllegalStateException("Неверные границы цены товара " + categoryId + "." + id);
        }
        if (buyPrice > 0.0 && (buyPrice < minPrice || buyPrice > maxPrice)) {
            throw new IllegalStateException("Цена покупки вне min/max у товара " + categoryId + "." + id);
        }
        double demandStep = sec.getDouble("demand-step", 1.5);
        if (!Double.isFinite(demandStep) || demandStep < 0.0 || demandStep > 100.0) {
            throw new IllegalStateException("Неверный demand-step у товара " + categoryId + "." + id);
        }

        int dailyBuy = validateLimit(categoryId, id, "daily-buy-limit", sec.getInt("daily-buy-limit", 0));
        int dailySell = validateLimit(categoryId, id, "daily-sell-limit", sec.getInt("daily-sell-limit", 0));
        int globalBuy = validateLimit(categoryId, id, "global-buy-limit", sec.getInt("global-buy-limit", 0));
        int globalSell = validateLimit(categoryId, id, "global-sell-limit", sec.getInt("global-sell-limit", 0));

        String name = sec.getString("name");
        List<String> loreRaw = sec.getStringList("lore");
        int cmd = -1;
        if (sec.contains("custom-model-data")) {
            cmd = sec.getInt("custom-model-data");
            if (cmd < 0) {
                throw new IllegalStateException("Отрицательный custom-model-data у товара " + categoryId + "." + id);
            }
        }
        Map<String, Integer> enchants = new LinkedHashMap<>();
        ConfigurationSection enchSec = sec.getConfigurationSection("enchants");
        if (enchSec != null) {
            for (String enchName : enchSec.getKeys(false)) {
                int level = enchSec.getInt(enchName, 1);
                if (level < 1 || level > 255) {
                    throw new IllegalStateException("Неверный уровень чар " + enchName + " у товара " + categoryId + "." + id);
                }
                enchants.put(enchName.toLowerCase(Locale.ROOT), level);
            }
        }
        List<ItemFlag> flags = new ArrayList<>();
        for (String flagName : sec.getStringList("flags")) {
            try {
                flags.add(ItemFlag.valueOf(flagName.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ex) {
                throw new IllegalStateException("Неизвестный ItemFlag " + flagName + " у товара " + categoryId + "." + id, ex);
            }
        }

        return new ShopItem(
                id.toLowerCase(Locale.ROOT),
                categoryId.toLowerCase(Locale.ROOT),
                slot,
                mat,
                amount,
                buyPrice,
                sellPrice,
                minPrice,
                maxPrice,
                demandStep,
                dailyBuy,
                dailySell,
                globalBuy,
                globalSell,
                name == null ? "" : name,
                loreRaw,
                enchants,
                cmd,
                flags
        );
    }

    public static ItemStack buildStack(ShopItem item) {
        ItemStack stack = new ItemStack(item.material(), item.amount());
        ItemMeta meta = stack.getItemMeta();
        if (!item.displayName().isBlank()) {
            meta.displayName(Hex.noItalic(Hex.parse(item.displayName())));
        }
        if (!item.loreLines().isEmpty()) {
            List<Component> lore = new ArrayList<>(item.loreLines().size());
            for (String line : item.loreLines()) {
                lore.add(Hex.noItalic(Hex.parse(line)));
            }
            meta.lore(lore);
        }
        if (!item.enchants().isEmpty()) {
            Registry<Enchantment> reg = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT);
            for (Map.Entry<String, Integer> entry : item.enchants().entrySet()) {
                String enchName = entry.getKey();
                NamespacedKey key = enchName.contains(":")
                        ? NamespacedKey.fromString(enchName)
                        : NamespacedKey.minecraft(enchName);
                Enchantment ench = key == null ? null : reg.get(key);
                if (ench != null) {
                    meta.addEnchant(ench, entry.getValue(), true);
                }
            }
        }
        for (ItemFlag flag : item.flags()) {
            meta.addItemFlags(flag);
        }
        stack.setItemMeta(meta);
        if (item.customModelData() >= 0) {
            stack.setData(DataComponentTypes.CUSTOM_MODEL_DATA,
                    CustomModelData.customModelData().addFloat(item.customModelData()).build());
        }
        return stack;
    }

    private static void validatePrice(String catId, String id, String field, double val) {
        if (!Double.isFinite(val) || (val < 0.0 && val != -1.0)) {
            throw new IllegalStateException("Отрицательная цена " + field + " у товара " + catId + "." + id);
        }
    }

    private static int validateLimit(String catId, String id, String field, int val) {
        if (val < 0) {
            throw new IllegalStateException("Отрицательный лимит " + field + " у товара " + catId + "." + id);
        }
        return val;
    }
}
