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
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;

/** Menu du villageois. Pour changer un prix, modifier la liste OFFERS. */
final class Shop implements InventoryHolder {
    private record Offer(Material item, int amount, Material money, int price, String name) {}

    private static final Material FER = Material.IRON_INGOT, OR = Material.GOLD_INGOT, DIAMANT = Material.DIAMOND,
            EMERAUDE = Material.EMERALD;
    private static final List<Material> SWORDS = List.of(Material.WOODEN_SWORD, Material.STONE_SWORD,
            Material.IRON_SWORD, Material.DIAMOND_SWORD);
    private static final List<Offer> OFFERS = List.of(
        new Offer(Material.WHITE_WOOL, 16, FER, 4, "Laine x16"),
        new Offer(Material.OAK_PLANKS, 16, OR, 4, "Planches x16"),
        new Offer(Material.END_STONE, 12, FER, 24, "Pierre de l'End x12"),
        new Offer(Material.SHEARS, 1, FER, 20, "Cisailles"),
        new Offer(Material.STONE_SWORD, 1, FER, 10, "Épée en pierre"),
        new Offer(Material.IRON_SWORD, 1, OR, 7, "Épée en fer"),
        new Offer(Material.DIAMOND_SWORD, 1, EMERAUDE, 4, "Épée en diamant"),
        new Offer(Material.BOW, 1, OR, 12, "Arc"),
        new Offer(Material.ARROW, 8, OR, 2, "Flèches x8"),
        new Offer(Material.GOLDEN_APPLE, 1, OR, 3, "Pomme dorée"),
        new Offer(Material.IRON_BOOTS, 1, OR, 12, "Armure en fer (jambes et pieds)"),
        new Offer(Material.DIAMOND_BOOTS, 1, EMERAUDE, 6, "Armure en diamant (jambes et pieds)"));

    // blocs, armes, équipement : une rangée chacun
    private static final int[] SLOTS = {10, 11, 12, 13, 19, 20, 21, 22, 23, 28, 29, 30};

    private final Inventory inventory = Bukkit.createInventory(this, 45,
            Component.text("✦ Boutique BedWars ✦", NamedTextColor.DARK_BLUE, TextDecoration.BOLD));

    Shop(Player p) {
        ItemStack pane = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta paneMeta = pane.getItemMeta();
        paneMeta.setHideTooltip(true);
        pane.setItemMeta(paneMeta);
        for (int i = 0; i < inventory.getSize(); i++) inventory.setItem(i, pane);
        render(p);
    }

    private static Component plain(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    private void render(Player p) {
        for (int i = 0; i < OFFERS.size(); i++) {
            Offer o = OFFERS.get(i);
            ItemStack icon = new ItemStack(o.item(), o.amount());
            ItemMeta meta = icon.getItemMeta();
            String money = o.money() == FER ? "fer" : o.money() == OR ? "or" : "émeraude";
            NamedTextColor color = o.money() == FER ? NamedTextColor.WHITE
                    : o.money() == OR ? NamedTextColor.GOLD : NamedTextColor.GREEN;
            boolean ok = p.getInventory().containsAtLeast(new ItemStack(o.money()), o.price());
            meta.itemName(plain(o.name(), NamedTextColor.YELLOW));
            meta.lore(List.of(
                    plain("Prix : " + o.price() + " " + money, color),
                    ok ? plain("✔ Clique pour acheter", NamedTextColor.GREEN)
                       : plain("✘ Pas assez de ressources", NamedTextColor.RED)));
            icon.setItemMeta(meta);
            inventory.setItem(SLOTS[i], icon);
        }
    }

    @Override public Inventory getInventory() { return inventory; }

    private static boolean alreadyHas(PlayerInventory inv, Material item) {
        int tier = SWORDS.indexOf(item);
        if (tier >= 0) return SWORDS.subList(tier, SWORDS.size()).stream().anyMatch(inv::contains);
        Material boots = inv.getBoots() == null ? Material.AIR : inv.getBoots().getType();
        if (item == Material.IRON_BOOTS) return boots == Material.IRON_BOOTS || boots == Material.DIAMOND_BOOTS;
        return item == Material.DIAMOND_BOOTS && boots == Material.DIAMOND_BOOTS;
    }

    void buy(Player p, int slot, Material wool) {
        int index = -1;
        for (int i = 0; i < SLOTS.length; i++) if (SLOTS[i] == slot) index = i;
        if (index < 0) return;
        Offer o = OFFERS.get(index);
        PlayerInventory inv = p.getInventory();
        if (alreadyHas(inv, o.item())) {
            p.sendMessage(Component.text("[BedWars] Tu as déjà ça, ou mieux."));
            return;
        }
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
            // une seule épée : l'ancienne disparaît
            if (SWORDS.contains(item)) SWORDS.forEach(inv::remove);
            inv.addItem(new ItemStack(item, o.amount())).values()
               .forEach(rest -> p.getWorld().dropItem(p.getLocation(), rest));
        }
        render(p);
    }
}
