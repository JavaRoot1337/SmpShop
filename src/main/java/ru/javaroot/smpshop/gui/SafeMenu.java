package ru.javaroot.smpshop.gui;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

public abstract class SafeMenu extends MenuHolder {
    public abstract void onClick(Player p, InventoryClickEvent event);

    public void onClose(Player p) {
    }
}
