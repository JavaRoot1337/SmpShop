package ru.javaroot.smpshop.gui;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import ru.javaroot.smpshop.cfg.CfgLoad;
import ru.javaroot.smpshop.plat.Exec;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class SafeMenuList implements Listener {
    private final CfgLoad cfgLoad;
    private final Exec exec;
    private final Map<UUID, Long> lastClick = new ConcurrentHashMap<>();

    public SafeMenuList(CfgLoad cfgLoad, Exec exec) {
        this.cfgLoad = cfgLoad;
        this.exec = exec;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)
                || !(event.getView().getTopInventory().getHolder() instanceof SafeMenu menu)) {
            return;
        }
        event.setCancelled(true);
        if (event.getRawSlot() < 0 || event.getRawSlot() >= event.getView().getTopInventory().getSize()) {
            return;
        }
        long now = System.currentTimeMillis();
        long cd = cfgLoad.cfg().srvCfg().clickCooldownMs();
        Long prev = lastClick.get(p.getUniqueId());
        if (prev != null && now - prev < cd) {
            return;
        }
        lastClick.put(p.getUniqueId(), now);
        menu.onClick(p, event);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof SafeMenu) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getPlayer() instanceof Player p
                && event.getView().getTopInventory().getHolder() instanceof SafeMenu menu) {
            p.setItemOnCursor(null);
            menu.onClose(p);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        cleanupPlayer(event.getPlayer());
    }

    @EventHandler
    public void onKick(PlayerKickEvent event) {
        cleanupPlayer(event.getPlayer());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        if (p.getOpenInventory().getTopInventory().getHolder() instanceof SafeMenu) {
            p.setItemOnCursor(null);
            p.closeInventory();
        }
    }

    public void closeAll() {
        lastClick.clear();
        for (Player p : Bukkit.getOnlinePlayers()) {
            exec.entity(p, () -> {
                if (p.getOpenInventory().getTopInventory().getHolder() instanceof SafeMenu) {
                    p.setItemOnCursor(null);
                    p.closeInventory();
                }
            });
        }
    }

    private void cleanupPlayer(Player p) {
        lastClick.remove(p.getUniqueId());
        if (p.getOpenInventory().getTopInventory().getHolder() instanceof SafeMenu) {
            p.setItemOnCursor(null);
            p.closeInventory();
        }
    }
}
