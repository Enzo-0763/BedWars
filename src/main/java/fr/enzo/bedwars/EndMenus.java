package fr.enzo.bedwars;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/** Écran de fin de partie : rejouer ou retourner au lobby. */
final class EndMenu implements InventoryHolder {
    static final int REPLAY = 11, HUB = 15;

    private final Inventory inventory = Bukkit.createInventory(this, 27,
            Component.text("Partie terminée", NamedTextColor.DARK_BLUE, TextDecoration.BOLD));

    EndMenu(int level, int xp, int needed) {
        inventory.setItem(REPLAY, Menu.icon(new ItemStack(Material.LIME_CONCRETE),
                Menu.text("▶ Rejouer", NamedTextColor.GREEN), List.of(Menu.text("Même mode", NamedTextColor.GRAY))));
        inventory.setItem(13, Menu.icon(new ItemStack(Material.NETHER_STAR),
                Menu.text("★ Niveau " + level, NamedTextColor.YELLOW),
                List.of(Menu.text(xp + " / " + needed + " XP", NamedTextColor.AQUA))));
        inventory.setItem(HUB, Menu.icon(new ItemStack(Material.RED_CONCRETE),
                Menu.text("⌂ Retour au lobby", NamedTextColor.RED), List.of()));
    }

    @Override public Inventory getInventory() { return inventory; }
}
