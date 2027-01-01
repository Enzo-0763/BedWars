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

/** Menu de la boussole : choix du mode. */
final class Modes implements InventoryHolder {
    static final String[] NAMES = {"Solo", "Duo", "Trio", "Squad"};
    static final int[] SLOTS = {10, 12, 14, 16};
    private static final Material[] ICONS = {Material.IRON_SWORD, Material.GOLDEN_SWORD, Material.DIAMOND_SWORD, Material.NETHERITE_SWORD};

    private final Inventory inventory = Bukkit.createInventory(this, 27,
            Component.text("Choisis ton mode", NamedTextColor.DARK_BLUE, TextDecoration.BOLD));

    /** size = joueurs par équipe de la partie en attente, waiting = nombre d'inscrits. */
    Modes(int size, int waiting, boolean running) {
        for (int i = 0; i < NAMES.length; i++) {
            String state = running ? "Partie en cours"
                    : waiting == 0 ? "Clique pour ouvrir une partie"
                    : i + 1 == size ? "En attente : " + waiting + "/" + size * 4 : "Un autre mode est en attente";
            inventory.setItem(SLOTS[i], Menu.icon(new ItemStack(ICONS[i], i + 1),
                    Menu.text(NAMES[i], NamedTextColor.YELLOW),
                    List.of(Menu.text((i + 1) + " joueur(s) par équipe", NamedTextColor.GRAY),
                            Menu.text(state, NamedTextColor.GREEN))));
        }
    }

    @Override public Inventory getInventory() { return inventory; }
}
