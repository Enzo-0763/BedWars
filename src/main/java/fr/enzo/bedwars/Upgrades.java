package fr.enzo.bedwars;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/** Améliorations d'équipe et pièges, payés en diamants. */
final class Upgrades implements InventoryHolder {
    static final int FORGE = 0, SHARP = 1, PROT = 2, HASTE = 3, HEAL = 4, TRAP = 5, ALARM = 6, FATIGUE = 7, COUNT = 8;
    private record Upgrade(Material icon, String name, String effect, int[] prices) {}

    private static final List<Upgrade> ALL = List.of(
        new Upgrade(Material.FURNACE, "Forge", "Plus de fer et d'or à la base", new int[]{2, 4, 6}),
        new Upgrade(Material.IRON_SWORD, "Épées affûtées", "Tranchant I pour l'équipe", new int[]{4}),
        new Upgrade(Material.IRON_CHESTPLATE, "Armures renforcées", "Protection +1 (jusqu'à IV)", new int[]{2, 4, 8, 16}),
        new Upgrade(Material.GOLDEN_PICKAXE, "Mineur fou", "Célérité +1 pour l'équipe", new int[]{2, 4}),
        new Upgrade(Material.BEACON, "Soin de base", "Régénération près de votre lit", new int[]{1}),
        new Upgrade(Material.TRIPWIRE_HOOK, "Piège aveuglant", "Aveugle et ralentit un intrus", new int[]{1}),
        new Upgrade(Material.BELL, "Piège alarme", "Rend un intrus lumineux", new int[]{1}),
        new Upgrade(Material.COBWEB, "Piège fatigue", "Ralentit le minage d'un intrus", new int[]{1}));
    private static final int[] SLOTS = {11, 12, 13, 14, 15, 29, 31, 33};

    private final Inventory inventory = Bukkit.createInventory(this, 54,
            Menu.title("\uF004", Component.text("✦ Améliorations ✦",
                    Menu.textures ? NamedTextColor.LIGHT_PURPLE : NamedTextColor.DARK_PURPLE, TextDecoration.BOLD)));
    private final Player player;
    private final int[] levels;

    Upgrades(Player player, int[] levels) {
        this.player = player;
        this.levels = levels;
        render();
    }

    @Override public Inventory getInventory() { return inventory; }

    private void render() {
        Menu.fill(inventory, Material.PURPLE_STAINED_GLASS_PANE);
        for (int i = 0; i < ALL.size(); i++) {
            Upgrade u = ALL.get(i);
            boolean max = levels[i] >= u.prices().length;
            inventory.setItem(SLOTS[i], Menu.icon(new ItemStack(u.icon()),
                    Menu.text(u.name() + " " + levels[i] + "/" + u.prices().length, NamedTextColor.YELLOW),
                    List.of(Menu.text(u.effect(), NamedTextColor.GRAY),
                            max ? Menu.text("✔ Acheté", NamedTextColor.GREEN)
                                : Menu.text("Prix : " + u.prices()[levels[i]] + " diamant(s)", NamedTextColor.AQUA))));
        }
        inventory.setItem(49, Menu.icon(new ItemStack(Material.DIAMOND), Menu.text("Tes diamants : "
                + Menu.count(player.getInventory(), Material.DIAMOND), NamedTextColor.AQUA), List.of()));
    }

    /** Renvoie le nom de l'amélioration achetée, ou null. */
    String click(int slot) {
        for (int i = 0; i < SLOTS.length; i++) {
            if (SLOTS[i] != slot || levels[i] >= ALL.get(i).prices().length) continue;
            int price = ALL.get(i).prices()[levels[i]];
            if (Menu.count(player.getInventory(), Material.DIAMOND) < price) {
                player.sendMessage(Component.text("[BedWars] Pas assez de diamants."));
                player.playSound(player, Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                return null;
            }
            player.getInventory().removeItem(new ItemStack(Material.DIAMOND, price));
            levels[i]++;
            player.playSound(player, Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1f);
            render();
            return ALL.get(i).name();
        }
        return null;
    }
}
