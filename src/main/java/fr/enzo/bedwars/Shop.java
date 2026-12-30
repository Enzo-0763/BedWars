package fr.enzo.bedwars;

import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;

/** Menu du villageois. Pour changer un prix, modifier la liste OFFERS. */
final class Shop implements InventoryHolder {
    private record Offer(Material item, int amount, Material money, int price, String name) {}

    private static final Material FER = Material.IRON_INGOT, OR = Material.GOLD_INGOT, DIAMANT = Material.DIAMOND;
    private static final List<Offer> OFFERS = List.of(
        new Offer(Material.WHITE_WOOL, 16, FER, 4, "Laine x16"),
        new Offer(Material.OAK_PLANKS, 16, OR, 4, "Planches x16"),
        new Offer(Material.END_STONE, 12, FER, 24, "Pierre de l'End x12"),
        new Offer(Material.SHEARS, 1, FER, 20, "Cisailles"),
        new Offer(Material.STONE_SWORD, 1, FER, 10, "Épée en pierre"),
        new Offer(Material.IRON_SWORD, 1, OR, 7, "Épée en fer"),
        new Offer(Material.DIAMOND_SWORD, 1, DIAMANT, 4, "Épée en diamant"),
        new Offer(Material.BOW, 1, OR, 12, "Arc"),
        new Offer(Material.ARROW, 8, OR, 2, "Flèches x8"),
        new Offer(Material.GOLDEN_APPLE, 1, OR, 3, "Pomme dorée"),
        new Offer(Material.IRON_BOOTS, 1, OR, 12, "Armure en fer (jambes et pieds)"),
        new Offer(Material.DIAMOND_BOOTS, 1, DIAMANT, 6, "Armure en diamant (jambes et pieds)"));

    private final Inventory inventory = Bukkit.createInventory(this, 18, Component.text("Boutique"));

    Shop() {
        for (int i = 0; i < OFFERS.size(); i++) {
            Offer o = OFFERS.get(i);
            ItemStack icon = new ItemStack(o.item(), o.amount());
            ItemMeta meta = icon.getItemMeta();
            String money = o.money() == FER ? "fer" : o.money() == OR ? "or" : "diamant";
            meta.itemName(Component.text(o.name() + " : " + o.price() + " " + money));
            icon.setItemMeta(meta);
            inventory.setItem(i, icon);
        }
    }

    @Override public Inventory getInventory() { return inventory; }

    void buy(Player p, int slot, Material wool) {
        if (slot < 0 || slot >= OFFERS.size()) return;
        Offer o = OFFERS.get(slot);
        PlayerInventory inv = p.getInventory();
        if (!inv.containsAtLeast(new ItemStack(o.money()), o.price())) {
            p.sendMessage(Component.text("[BedWars] Pas assez de ressources."));
            return;
        }
        inv.removeItem(new ItemStack(o.money(), o.price()));
        if (o.item() == Material.IRON_BOOTS) {
            inv.setBoots(new ItemStack(Material.IRON_BOOTS));
            inv.setLeggings(new ItemStack(Material.IRON_LEGGINGS));
        } else if (o.item() == Material.DIAMOND_BOOTS) {
            inv.setBoots(new ItemStack(Material.DIAMOND_BOOTS));
            inv.setLeggings(new ItemStack(Material.DIAMOND_LEGGINGS));
        } else {
            Material item = o.item() == Material.WHITE_WOOL ? wool : o.item();
            inv.addItem(new ItemStack(item, o.amount())).values()
               .forEach(rest -> p.getWorld().dropItem(p.getLocation(), rest));
        }
    }
}
