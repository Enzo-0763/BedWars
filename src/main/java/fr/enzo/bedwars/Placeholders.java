package fr.enzo.bedwars;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

final class Placeholders extends PlaceholderExpansion {
    private final BedWars plugin;
    Placeholders(BedWars plugin) { this.plugin = plugin; }
    @Override public String getIdentifier() { return "bwenzo"; }
    @Override public String getAuthor() { return "Enzo"; }
    @Override public String getVersion() { return "0.3"; }
    @Override public boolean persist() { return true; }
    @Override public String onRequest(OfflinePlayer p, String key) {
        return p == null ? null : plugin.placeholder(p.getUniqueId(), key);
    }
}
