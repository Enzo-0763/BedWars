package fr.enzo.bedwars;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

/** Joueurs éliminés : invisibles, ils volent et ont une barre d'objets. */
final class Ghosts implements Listener {
    private static final class Watch implements InventoryHolder {
        final Inventory inventory = Bukkit.createInventory(this, 27, Component.text("Regarder un joueur"));
        @Override public Inventory getInventory() { return inventory; }
    }

    private final BedWars plugin;
    private final Set<UUID> ghosts = ConcurrentHashMap.newKeySet();

    Ghosts(BedWars plugin) { this.plugin = plugin; }

    void add(Player p) {
        ghosts.add(p.getUniqueId());
        p.setGameMode(GameMode.ADVENTURE);
        p.setAllowFlight(true);
        p.setFlying(true);
        p.setInvulnerable(true);
        p.setCollidable(false);
        // les vivants ne voient pas les morts, les morts se voient entre eux
        Bukkit.getOnlinePlayers().forEach(other -> {
            if (ghosts.contains(other.getUniqueId())) p.showPlayer(plugin, other);
            else other.hidePlayer(plugin, p);
        });
        p.getInventory().clear();
        p.getInventory().setItem(0, Menu.icon(new ItemStack(Material.COMPASS),
                Menu.text("Regarder les joueurs", NamedTextColor.GREEN), List.of()));
        p.getInventory().setItem(8, Menu.icon(new ItemStack(Material.RED_BED),
                Menu.text("Retourner au spawn", NamedTextColor.RED), List.of()));
    }

    void remove(Player p) {
        if (!ghosts.remove(p.getUniqueId())) return;
        p.getInventory().clear();
        p.setGameMode(GameMode.SURVIVAL);
        p.setFlying(false);
        p.setAllowFlight(false);
        p.setInvulnerable(false);
        p.setCollidable(true);
        Bukkit.getOnlinePlayers().forEach(other -> {
            other.showPlayer(plugin, p);
            if (ghosts.contains(other.getUniqueId())) p.hidePlayer(plugin, other);
        });
    }

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!ghosts.contains(p.getUniqueId())) return;
        e.setCancelled(true);
        ItemStack item = e.getItem();
        if (item == null || !e.getAction().isRightClick()) return;
        if (item.getType() == Material.RED_BED) plugin.leave(p);
        if (item.getType() != Material.COMPASS) return;
        Watch watch = new Watch();
        for (Player target : plugin.alivePlayers()) {
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            meta.setOwningPlayer(target);
            head.setItemMeta(meta);
            watch.inventory.addItem(Menu.icon(head, Menu.text(target.getName(), NamedTextColor.YELLOW), List.of()));
        }
        p.openInventory(watch.inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || !ghosts.contains(p.getUniqueId())) return;
        e.setCancelled(true);
        ItemStack item = e.getCurrentItem();
        if (!(e.getView().getTopInventory().getHolder() instanceof Watch) || item == null
                || !(item.getItemMeta() instanceof SkullMeta meta) || meta.getOwningPlayer() == null) return;
        Player target = meta.getOwningPlayer().getPlayer();
        p.closeInventory();
        if (target != null) p.teleport(target);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent e) {
        if (ghosts.contains(e.getPlayer().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler
    public void onPickup(EntityPickupItemEvent e) {
        if (ghosts.contains(e.getEntity().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler
    public void onHit(EntityDamageByEntityEvent e) {
        if (ghosts.contains(e.getDamager().getUniqueId())) e.setCancelled(true);
    }
}
