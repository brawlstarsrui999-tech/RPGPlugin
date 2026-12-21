package ru.botanic.gui;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.HashMap;
import java.util.Map;

public class BotanicGuiHolder implements InventoryHolder {
    private final String screen;
    private final String ref;
    private final Map<Integer, String> actions = new HashMap<>();
    private Inventory inventory;

    public BotanicGuiHolder(String screen, String ref) {
        this.screen = screen;
        this.ref = ref;
    }

    public String getScreen() { return screen; }
    public String getRef() { return ref; }
    public Map<Integer, String> getActions() { return actions; }

    void bindInventory(Inventory inv) { this.inventory = inv; }

    @Override
    public Inventory getInventory() { return inventory; }
}
