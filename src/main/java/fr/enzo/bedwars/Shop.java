package fr.enzo.bedwars;

import java.util.Arrays;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Menu du villageois boutique. Pour changer un prix, modifier la liste OFFERS. */
final class Shop implements InventoryHolder {
    private enum Money {
        FER(Material.IRON_INGOT, "fer", NamedTextColor.WHITE), OR(Material.GOLD_INGOT, "or", NamedTextColor.GOLD),
        DIAMANT(Material.DIAMOND, "diamant", NamedTextColor.AQUA), EMERAUDE(Material.EMERALD, "émeraude", NamedTextColor.GREEN);
        final Material item; final String label; final NamedTextColor color;
        Money(Material item, String label, NamedTextColor color) { this.item = item; this.label = label; this.color = color; }
    }
    private record Offer(int tab, Material item, int amount, Money money, int price, String name) {}

    static final List<Material> SWORDS = List.of(Material.WOODEN_SWORD, Material.STONE_SWORD, Material.IRON_SWORD, Material.DIAMOND_SWORD);
    static final List<Material> PICKS = List.of(Material.WOODEN_PICKAXE, Material.IRON_PICKAXE, Material.DIAMOND_PICKAXE);
    static final List<Material> AXES = List.of(Material.WOODEN_AXE, Material.IRON_AXE, Material.DIAMOND_AXE);
    static final List<Material> BOOTS = List.of(Material.CHAINMAIL_BOOTS, Material.IRON_BOOTS, Material.DIAMOND_BOOTS);
    private static final List<List<Material>> TIERS = List.of(SWORDS, PICKS, AXES, BOOTS);

    private static final String[] TAB_NAMES = {"Blocs", "Armes", "Armures", "Outils", "Spécial"};
    private static final Material[] TAB_ICONS = {Material.WHITE_WOOL, Material.IRON_SWORD, Material.IRON_CHESTPLATE,
            Material.IRON_PICKAXE, Material.TNT};
    private static final int[] SLOTS = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};

    private static final List<Offer> OFFERS = List.of(
        new Offer(0, Material.WHITE_WOOL, 16, Money.FER, 4, "Laine"),
        new Offer(0, Material.TERRACOTTA, 16, Money.FER, 12, "Argile cuite"),
        new Offer(0, Material.GLASS, 8, Money.FER, 12, "Verre"),
        new Offer(0, Material.END_STONE, 12, Money.FER, 24, "Pierre de l'End"),
        new Offer(0, Material.LADDER, 8, Money.FER, 4, "Échelles"),
        new Offer(0, Material.OAK_PLANKS, 16, Money.OR, 4, "Planches"),
        new Offer(0, Material.OBSIDIAN, 4, Money.EMERAUDE, 4, "Obsidienne"),
        new Offer(1, Material.STONE_SWORD, 1, Money.FER, 10, "Épée en pierre"),
        new Offer(1, Material.IRON_SWORD, 1, Money.OR, 7, "Épée en fer"),
        new Offer(1, Material.DIAMOND_SWORD, 1, Money.EMERAUDE, 4, "Épée en diamant"),
        new Offer(1, Material.BOW, 1, Money.OR, 12, "Arc"),
        new Offer(1, Material.CROSSBOW, 1, Money.EMERAUDE, 2, "Arbalète"),
        new Offer(1, Material.ARROW, 8, Money.OR, 2, "Flèches"),
        new Offer(2, Material.CHAINMAIL_BOOTS, 1, Money.FER, 20, "Armure en maille"),
        new Offer(2, Material.IRON_BOOTS, 1, Money.OR, 12, "Armure en fer"),
        new Offer(2, Material.DIAMOND_BOOTS, 1, Money.EMERAUDE, 6, "Armure en diamant"),
        new Offer(2, Material.SHIELD, 1, Money.OR, 5, "Bouclier"),
        new Offer(3, Material.SHEARS, 1, Money.FER, 20, "Cisailles"),
        new Offer(3, Material.WOODEN_PICKAXE, 1, Money.FER, 10, "Pioche en bois"),
        new Offer(3, Material.IRON_PICKAXE, 1, Money.OR, 3, "Pioche en fer"),
        new Offer(3, Material.DIAMOND_PICKAXE, 1, Money.OR, 8, "Pioche en diamant"),
        new Offer(3, Material.WOODEN_AXE, 1, Money.FER, 10, "Hache en bois"),
        new Offer(3, Material.IRON_AXE, 1, Money.OR, 3, "Hache en fer"),
        new Offer(3, Material.DIAMOND_AXE, 1, Money.OR, 8, "Hache en diamant"),
        new Offer(3, Material.FISHING_ROD, 1, Money.FER, 15, "Canne à pêche"),
        new Offer(1, Material.STICK, 1, Money.OR, 5, "Bâton de recul"),
        new Offer(4, Material.GOLDEN_APPLE, 1, Money.OR, 3, "Pomme dorée"),
        new Offer(4, Material.TNT, 1, Money.OR, 4, "TNT (s'allume toute seule)"),
        new Offer(4, Material.FIRE_CHARGE, 1, Money.FER, 40, "Boule de feu"),
        new Offer(4, Material.ENDER_PEARL, 1, Money.EMERAUDE, 4, "Perle de l'Ender"),
        new Offer(4, Material.POTION, 1, Money.EMERAUDE, 1, "Potion de vitesse (45 s)"),
        new Offer(4, Material.SPLASH_POTION, 1, Money.EMERAUDE, 1, "Potion de saut jetable (45 s)"));

    private final Inventory inventory = Bukkit.createInventory(this, 54,
            Menu.title("\uF002", Component.text("✦ Boutique BedWars ✦",
                    Menu.textures ? NamedTextColor.GOLD : NamedTextColor.DARK_BLUE, TextDecoration.BOLD)));
    private final Player player;
    private int tab;

    Shop(Player player) {
        this.player = player;
        render();
    }

    @Override public Inventory getInventory() { return inventory; }

    private List<Offer> visible() { return OFFERS.stream().filter(o -> o.tab() == tab).toList(); }

    private static ItemStack product(Material type, int amount) {
        ItemStack item = new ItemStack(type, amount);
        if (type == Material.STICK) item.addUnsafeEnchantment(Enchantment.KNOCKBACK, 1);
        if (item.getItemMeta() instanceof PotionMeta meta) {
            boolean speed = type == Material.POTION;
            meta.addCustomEffect(new PotionEffect(speed ? PotionEffectType.SPEED : PotionEffectType.JUMP_BOOST,
                    900, speed ? 1 : 3), true);
            meta.setColor(speed ? Color.AQUA : Color.LIME);
            item.setItemMeta(meta);
        }
        return item;
    }

    private void render() {
        Menu.fill(inventory, Material.BLACK_STAINED_GLASS_PANE);
        for (int i = 0; i < TAB_NAMES.length; i++) {
            boolean on = i == tab;
            inventory.setItem(2 + i, Menu.icon(new ItemStack(TAB_ICONS[i]),
                    Menu.text(TAB_NAMES[i], on ? NamedTextColor.GREEN : NamedTextColor.YELLOW),
                    List.of(Menu.text(on ? "▶ Ouvert" : "Clique pour voir", NamedTextColor.GRAY))));
            if (on || !Menu.textures) inventory.setItem(11 + i, Menu.pane(on ? Material.LIME_STAINED_GLASS_PANE : Material.GRAY_STAINED_GLASS_PANE));
        }
        for (int slot : SLOTS) inventory.setItem(slot, null);
        List<Offer> offers = visible();
        for (int i = 0; i < offers.size(); i++) {
            Offer o = offers.get(i);
            boolean ok = Menu.count(player.getInventory(), o.money().item) >= o.price();
            String state = alreadyHas(player.getInventory(), o.item()) ? "★ Déjà équipé"
                    : ok ? "✔ Clique pour acheter" : "✘ Pas assez de ressources";
            inventory.setItem(SLOTS[i], Menu.icon(product(o.item(), o.amount()),
                    Menu.text(o.name() + (o.amount() > 1 ? " x" + o.amount() : ""), NamedTextColor.YELLOW),
                    List.of(Menu.text("Prix : " + o.price() + " " + o.money().label, o.money().color),
                            Menu.text(state, ok ? NamedTextColor.GREEN : NamedTextColor.RED))));
        }
        inventory.setItem(49, Menu.icon(new ItemStack(Material.CHEST), Menu.text("Tes ressources", NamedTextColor.GOLD),
                Arrays.stream(Money.values()).map(m -> Menu.text(
                        m.label + " : " + Menu.count(player.getInventory(), m.item), m.color)).toList()));
    }

    private static boolean alreadyHas(PlayerInventory inv, Material item) {
        List<Material> owned = Arrays.stream(inv.getContents()).filter(i -> i != null).map(ItemStack::getType).toList();
        if (item == Material.SHEARS) return owned.contains(item);
        for (List<Material> tiers : TIERS) {
            int tier = tiers.indexOf(item);
            if (tier >= 0) return tiers.subList(tier, tiers.size()).stream().anyMatch(owned::contains);
        }
        return false;
    }

    void click(int slot, Material wool) {
        if (slot >= 2 && slot < 2 + TAB_NAMES.length) {
            tab = slot - 2;
            render();
            return;
        }
        List<Offer> offers = visible();
        for (int i = 0; i < offers.size(); i++) {
            if (SLOTS[i] != slot) continue;
            buy(offers.get(i), wool);
            render();
        }
    }

    private void buy(Offer o, Material wool) {
        PlayerInventory inv = player.getInventory();
        if (alreadyHas(inv, o.item())) {
            player.sendMessage(Component.text("[BedWars] Tu as déjà ça, ou mieux."));
            player.playSound(player, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }
        if (Menu.count(inv, o.money().item) < o.price()) {
            player.sendMessage(Component.text("[BedWars] Pas assez de ressources."));
            player.playSound(player, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }
        inv.removeItem(new ItemStack(o.money().item, o.price()));
        player.playSound(player, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
        if (BOOTS.contains(o.item())) {
            inv.setBoots(new ItemStack(o.item()));
            inv.setLeggings(new ItemStack(Material.valueOf(o.item().name().replace("BOOTS", "LEGGINGS"))));
            return;
        }
        // une seule épée, pioche et hache : l'ancienne disparaît
        for (List<Material> tiers : TIERS) if (tiers.contains(o.item())) tiers.forEach(inv::remove);
        ItemStack item = product(o.item() == Material.WHITE_WOOL ? wool : o.item(), o.amount());
        inv.addItem(item).values().forEach(rest -> player.getWorld().dropItem(player.getLocation(), rest));
    }
}
