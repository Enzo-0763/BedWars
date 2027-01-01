package fr.enzo.bedwars;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/** Menu /bw admin : chaque bouton lance la commande /bw correspondante. */
final class Admin implements Listener {
    private static final String[] MODES = {"Tous les modes", "Solo", "Duo", "Trio", "Squad"};
    private static final String[] TEAMS = {"rouge", "bleu", "vert", "jaune"};
    private static final String[] GENS = {"fer", "or", "diamant", "emeraude"};

    /** map == null : liste des maps. */
    private static final class View implements InventoryHolder {
        final String map;
        final Inventory inventory;
        View(String map) {
            this.map = map;
            inventory = Bukkit.createInventory(this, 54, Component.text(map == null ? "Admin : les maps" : "Admin : " + map));
        }
        @Override public Inventory getInventory() { return inventory; }
        final String[] commands = new String[54];
        void button(int slot, Material icon, String name, String info, String command) {
            inventory.setItem(slot, Menu.icon(new ItemStack(icon), Menu.text(name, NamedTextColor.YELLOW),
                    List.of(Menu.text(info, NamedTextColor.GRAY))));
            commands[slot] = command;
        }
    }

    private final BedWars plugin;

    Admin(BedWars plugin) { this.plugin = plugin; }

    private List<String> maps() {
        var section = plugin.getConfig().getConfigurationSection("maps");
        return section == null ? List.of() : new ArrayList<>(section.getKeys(false));
    }

    private String state(String map, String key) {
        var value = plugin.getConfig().get("maps." + map + "." + key);
        if (value == null) return "✘ pas défini";
        return value instanceof List<?> list ? "✔ " + list.size() + " posé(s)" : "✔ défini";
    }

    void openList(Player p) {
        View v = new View(null);
        List<String> names = maps();
        for (int i = 0; i < Math.min(45, names.size()); i++) {
            String name = names.get(i);
            v.button(i, Material.FILLED_MAP, name, MODES[plugin.getConfig().getInt("maps." + name + ".mode")], "map " + name);
        }
        int n = 1;
        while (names.contains("map" + n)) n++;
        v.button(49, Material.LIME_CONCRETE, "Nouvelle map", "Crée map" + n, "map map" + n);
        p.openInventory(v.inventory);
    }

    void openMap(Player p, String map) {
        View v = new View(map);
        v.button(10, Material.COMPARATOR, "Mode : " + MODES[plugin.getConfig().getInt("maps." + map + ".mode")],
                "Clique pour changer", "mapmode");
        v.button(12, Material.BEACON, "Lobby d'attente (ici)", state(map, "lobby"), "setlobby");
        v.button(14, Material.NETHER_STAR, "Lobby principal (ici)", "Commun à toutes les maps", "sethub");
        for (int i = 0; i < TEAMS.length; i++) {
            String color = i == 0 ? "RED" : i == 1 ? "BLUE" : i == 2 ? "LIME" : "YELLOW";
            v.button(19 + i, Material.valueOf(color + "_WOOL"), "Spawn " + TEAMS[i] + " (ici)",
                    state(map, "spawns." + TEAMS[i]), "setspawn " + TEAMS[i]);
            v.button(28 + i, Material.valueOf(color + "_BED"), "Lit " + TEAMS[i] + " (vise le lit)",
                    state(map, "lits." + TEAMS[i]), "setbed " + TEAMS[i]);
        }
        Material[] icons = {Material.IRON_INGOT, Material.GOLD_INGOT, Material.DIAMOND, Material.EMERALD};
        for (int i = 0; i < GENS.length; i++)
            v.button(37 + i, icons[i], "Ajouter un générateur " + GENS[i] + " (ici)", state(map, "gens." + GENS[i]), "setgen " + GENS[i]);
        v.button(42, Material.CHEST, "Ajouter une boutique (ici)", state(map, "boutiques"), "setshop");
        v.button(43, Material.ENCHANTING_TABLE, "Ajouter des améliorations (ici)", state(map, "ameliorations"), "setupgrade");
        v.button(45, Material.ARROW, "Retour", "Liste des maps", "admin liste");
        v.button(48, Material.HOPPER, "Effacer les générateurs", "Maj + clic", "cleargens");
        v.button(50, Material.SHEARS, "Effacer les PNJ", "Maj + clic", "clearshops");
        v.button(53, Material.TNT, "Supprimer la map", "Maj + clic", "mapdelete");
        p.openInventory(v.inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof View v)) return;
        e.setCancelled(true);
        int slot = e.getRawSlot();
        if (!(e.getWhoClicked() instanceof Player p) || slot < 0 || slot >= 54 || v.commands[slot] == null) return;
        String command = v.commands[slot];
        // les boutons destructeurs demandent Maj
        if ((slot == 48 || slot == 50 || slot == 53) && v.map != null && !e.isShiftClick()) return;
        p.closeInventory();
        p.performCommand("bw " + command);
        // on rouvre le menu au tick suivant
        Bukkit.getScheduler().runTask(plugin, () -> {
            String map = plugin.editedMap(p);
            if (command.equals("admin liste") || command.equals("mapdelete")) openList(p);
            else openMap(p, map);
        });
    }
}
