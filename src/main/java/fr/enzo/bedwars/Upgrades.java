package fr.enzo.bedwars;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Améliorations d'équipe, payées en diamants. */
final class Upgrades implements InventoryHolder {
    static final int FORGE = 0, SHARP = 1, PROT = 2, TRAP = 3;
    private record Upgrade(Material icon, String name, String effect, int[] prices) {}

    private static final List<Upgrade> ALL = List.of(
        new Upgrade(Material.FURNACE, "Forge", "Plus de fer et d'or à la base", new int[]{2, 4}),
        new Upgrade(Material.IRON_SWORD, "Épées affûtées", "Tranchant I pour l'équipe", new int[]{4}),
        new Upgrade(Material.IRON_CHESTPLATE, "Armures renforcées", "Protection I pour l'équipe", new int[]{2}),
        new Upgrade(Material.TRIPWIRE_HOOK, "Piège", "Aveugle et ralentit le prochain ennemi", new int[]{1}));
    private static final int[] SLOTS = {10, 12, 14, 16};

    private final Inventory inventory = Bukkit.createInventory(this, 27,
            Component.text("✦ Améliorations ✦", NamedTextColor.DARK_PURPLE, TextDecoration.BOLD));

    Upgrades(int[] levels) { render(levels); }

    @Override public Inventory getInventory() { return inventory; }

    private static Component plain(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    private void render(int[] levels) {
        for (int i = 0; i < ALL.size(); i++) {
            Upgrade u = ALL.get(i);
            ItemStack icon = new ItemStack(u.icon());
            ItemMeta meta = icon.getItemMeta();
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            meta.itemName(plain(u.name(), NamedTextColor.YELLOW));
            boolean max = levels[i] >= u.prices().length;
            meta.lore(List.of(plain(u.effect(), NamedTextColor.GRAY),
                    max ? plain("✔ Acheté", NamedTextColor.GREEN)
                        : plain("Prix : " + u.prices()[levels[i]] + " diamant(s)", NamedTextColor.AQUA)));
            icon.setItemMeta(meta);
            inventory.setItem(SLOTS[i], icon);
        }
    }

    /** Renvoie le nom de l'amélioration achetée, ou null. levels = niveaux de l'équipe. */
    String buy(Player p, int slot, int[] levels) {
        for (int i = 0; i < SLOTS.length; i++) {
            if (SLOTS[i] != slot || levels[i] >= ALL.get(i).prices().length) continue;
            int price = ALL.get(i).prices()[levels[i]];
            if (!p.getInventory().containsAtLeast(new ItemStack(Material.DIAMOND), price)) {
                p.sendMessage(Component.text("[BedWars] Pas assez de diamants."));
                return null;
            }
            p.getInventory().removeItem(new ItemStack(Material.DIAMOND, price));
            levels[i]++;
            render(levels);
            return ALL.get(i).name();
        }
        return null;
    }
}
