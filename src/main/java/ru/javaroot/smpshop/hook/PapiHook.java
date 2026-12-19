package ru.javaroot.smpshop.hook;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import ru.javaroot.smpshop.cfg.CfgLoad;
import ru.javaroot.smpshop.db.SrvRepo;
import ru.javaroot.smpshop.plat.NumFmt;
import ru.javaroot.smpshop.srv.ShopItem;
import ru.javaroot.smpshop.srv.StatsSvc;

import java.util.Locale;

public final class PapiHook extends PlaceholderExpansion {
    private final Plugin plug;
    private final CfgLoad cfgLoad;
    private final StatsSvc stats;

    public PapiHook(Plugin plug, CfgLoad cfgLoad, StatsSvc stats) {
        this.plug = plug;
        this.cfgLoad = cfgLoad;
        this.stats = stats;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "smpshop";
    }

    @Override
    public @NotNull String getAuthor() {
        return "JavaRoot";
    }

    @Override
    public @NotNull String getVersion() {
        return plug.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer p, @NotNull String params) {
        if (p == null) {
            return "";
        }
        SrvRepo.PlayerStats st = stats.cached(p.getUniqueId());
        return switch (params.toLowerCase(Locale.ROOT)) {
            case "spent" -> NumFmt.full(st.spent());
            case "spent_short" -> NumFmt.compact(st.spent());
            case "earned" -> NumFmt.full(st.earned());
            case "earned_short" -> NumFmt.compact(st.earned());
            case "top_item" -> resolveTopItem(st.topItemKey());
            default -> null;
        };
    }

    private String resolveTopItem(String itemKey) {
        if (itemKey == null || itemKey.isBlank()) {
            return cfgLoad.msg().raw("srv-top-none");
        }
        ShopItem item = cfgLoad.cats().item(itemKey);
        if (item == null) {
            return cfgLoad.msg().raw("srv-top-none");
        }
        if (!item.displayName().isBlank()) {
            return item.displayName().replaceAll("&[0-9a-fA-Fk-oK-OrRxX]|&#[0-9a-fA-F]{6}", "");
        }
        return cfgLoad.msg().itemName(item.material());
    }
}
