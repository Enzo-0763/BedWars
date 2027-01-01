package fr.enzo.bedwars;

import java.util.Arrays;
import java.util.List;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Petits outils communs aux deux menus. */
final class Menu {
    private Menu() {}

    /** false = anciens menus en vitres, si le pack de textures n'est pas installé. */
    static boolean textures = true;
    private static final Key FONT = Key.key("bedwars", "gui");

    private static final Key ICONS = Key.key("bedwars", "icons");

    /** Icône du pack de textures, ou symbole simple si le pack est désactivé. */
    static Component glyph(String texture, String fallback, NamedTextColor color) {
        return textures ? Component.text(texture, NamedTextColor.WHITE).font(ICONS) : Component.text(fallback, color);
    }

    /** Fond dessiné derrière le menu : recul de 8, image, puis retour au début du titre. */
    static Component title(String glyph, Component text) {
        if (!textures) return text;
        return Component.empty()
                .append(Component.text("\uF001" + glyph + "\uF003", NamedTextColor.WHITE).font(FONT))
                .append(text);
    }

    static Component text(String s, NamedTextColor color) {
        return Component.text(s, color).decoration(TextDecoration.ITALIC, false);
    }

    static ItemStack icon(ItemStack item, Component name, List<Component> lore) {
        ItemMeta meta = item.getItemMeta();
        meta.itemName(name);
        meta.lore(lore);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        item.setItemMeta(meta);
        return item;
    }

    static ItemStack pane(Material color) {
        ItemStack pane = new ItemStack(color);
        ItemMeta meta = pane.getItemMeta();
        meta.setHideTooltip(true);
        pane.setItemMeta(meta);
        return pane;
    }

    static void fill(Inventory inv, Material color) {
        if (textures) { inv.clear(); return; }
        ItemStack[] all = new ItemStack[inv.getSize()];
        Arrays.fill(all, pane(color));
        inv.setContents(all);
    }

    static int count(Inventory inv, Material type) {
        return Arrays.stream(inv.getContents()).filter(i -> i != null && i.getType() == type)
                .mapToInt(ItemStack::getAmount).sum();
    }
}
