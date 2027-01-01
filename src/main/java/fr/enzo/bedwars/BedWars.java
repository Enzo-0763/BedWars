package fr.enzo.bedwars;

import java.util.*;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.title.Title;
import org.bukkit.FireworkEffect;
import org.bukkit.Sound;
import org.bukkit.entity.Firework;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.inventory.meta.FireworkMeta;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.event.ClickEvent;
import java.io.File;
import java.io.IOException;
import org.bukkit.configuration.file.YamlConfiguration;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.entity.Display;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.enchantments.Enchantment;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.util.Vector;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.type.Bed;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

public final class BedWars extends JavaPlugin implements Listener {
    private static final String[] TEAMS = {"rouge", "bleu", "vert", "jaune"};
    // Concurrent : les placeholders peuvent être lus hors du thread principal.
    private static final NamedTextColor[] COLORS = {NamedTextColor.RED, NamedTextColor.BLUE, NamedTextColor.GREEN, NamedTextColor.YELLOW};
    private static final Color[] LEATHER = {Color.RED, Color.BLUE, Color.LIME, Color.YELLOW};
    private static final Material[] WOOLS = {Material.RED_WOOL, Material.BLUE_WOOL, Material.LIME_WOOL, Material.YELLOW_WOOL};
    private static final String[] GENS = {"fer", "or", "diamant", "emeraude"};
    private static final Material[] GEN_ITEMS = {Material.IRON_INGOT, Material.GOLD_INGOT, Material.DIAMOND, Material.EMERALD};
    private static final int[] GEN_SECONDS = {1, 5, 15, 60};
    private static final int[] GEN_MAX = {64, 64, 64, 64};
    private final List<Mannequin> npcs = new ArrayList<>();
    private BukkitTask generators;
    private final Ghosts ghosts = new Ghosts(this);
    private Scoreboard sidebar;
    private static final String[] GEN_NAMES = {"Fer", "Or", "Diamant", "Émeraude"};
    private static final NamedTextColor[] GEN_COLORS = {NamedTextColor.WHITE, NamedTextColor.GOLD, NamedTextColor.AQUA, NamedTextColor.GREEN};
    private static final int[] DIAMOND_SECONDS = {30, 23, 15}; // niveaux I, II, III (toutes les 5 min)
    private static final int[] EMERALD_SECONDS = {60, 45, 30};
    private final int[][] upgrades = new int[4][Upgrades.COUNT];
    private record Gear(Material boots, int pick, int axe, boolean shears) {}
    private static final Gear NO_GEAR = new Gear(null, -1, -1, false);
    private final Map<UUID, Gear> gear = new HashMap<>(); // [équipe][amélioration]
    private record Hit(UUID attacker, long time) {}
    private final Map<UUID, Hit> lastHits = new HashMap<>();
    private record Hologram(TextDisplay text, int gen) {}
    private final List<Hologram> holograms = new ArrayList<>();
    private final List<ItemDisplay> icons = new ArrayList<>();
    private final Map<UUID, Integer> players = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> kills = new ConcurrentHashMap<>();
    private final Set<UUID> out = ConcurrentHashMap.newKeySet();
    private final Set<Integer> brokenBeds = new HashSet<>();
    private long startedAt;
    // shortcut: en mémoire seulement, un crash en pleine partie ne restaure pas la map
    private final Set<Block> placed = new HashSet<>();
    private final List<BlockState> savedBeds = new ArrayList<>();
    private int teamSize = 1; // mode de la partie en cours ou en attente
    private NamespacedKey menuKey;
    private BukkitTask countdown;
    private BukkitTask timeLimit;
    private BukkitTask suddenDeath;
    private String map = "map1"; // map de la partie en cours ou en attente
    private final Map<UUID, String> editing = new HashMap<>();
    private final Admin adminMenu = new Admin(this);
    private static final int XP_PER_LEVEL = 200;
    private final Map<UUID, Integer> xp = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> bedsBroken = new HashMap<>();
    // coffres virtuels : recréés à chaque partie, rien n'est écrit dans le monde
    private final Map<Integer, Inventory> teamChests = new HashMap<>();
    private final Map<UUID, Inventory> enderChests = new HashMap<>();
    private volatile int secondsLeft;
    private boolean running;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadXp();
        migrate();
        getServer().getPluginManager().registerEvents(adminMenu, this);
        menuKey = new NamespacedKey(this, "menu");
        teamSize = Math.max(1, Math.min(4, getConfig().getInt("joueurs-par-equipe", 1)));
        Menu.textures = getConfig().getBoolean("menus-textures", true);
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(ghosts, this);
        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) new Placeholders(this).register();
    }

    @Override
    public void onDisable() {
        Bukkit.getOnlinePlayers().forEach(ghosts::remove);
        restoreMap();
    }

    private void restoreMap() {
        if (generators != null) generators.cancel();
        generators = null;
        npcs.forEach(Mannequin::remove);
        npcs.clear();
        holograms.forEach(h -> h.text().remove());
        holograms.clear();
        icons.forEach(ItemDisplay::remove);
        icons.clear();
        getServer().getWorlds().forEach(w -> w.removePluginChunkTickets(this));
        for (String type : GENS)
            for (Location l : locations("gens." + type)) l.getNearbyEntitiesByType(Item.class, 2).forEach(Item::remove);
        placed.forEach(b -> b.setType(Material.AIR, false));
        placed.clear();
        savedBeds.forEach(state -> state.update(true, false));
        savedBeds.clear();
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (!players.containsKey(e.getPlayer().getUniqueId())) return;
        if (!running) {
            if (startedAt > 0) e.setCancelled(true);
            return;
        }
        Block b = e.getBlock();
        if (b.getType() != Material.TNT) { placed.add(b); return; }
        b.setType(Material.AIR);
        b.getWorld().spawn(b.getLocation().add(0.5, 0, 0.5), TNTPrimed.class, tnt -> {
            tnt.setFuseTicks(50);
            tnt.addScoreboardTag("bwboom");
        });
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) { say(sender, "Commande à faire en jeu."); return true; }
        if (args.length == 0) {
            say(p, "/bw menu : choisir solo, duo, trio ou squad");
            say(p, "/bw join : rejoindre la partie en attente");
            say(p, "/bw leave : quitter la partie");
            if (p.hasPermission("bedwars.admin")) {
                say(p, "/bw setlobby : définir le lobby");
                say(p, "/bw setspawn <equipe> : définir un spawn");
                say(p, "/bw setbed <equipe> : enregistrer le lit visé");
                say(p, "/bw setgen <fer|or|diamant|emeraude> : ajouter un générateur ici");
                say(p, "/bw setshop : ajouter un villageois boutique ici");
                say(p, "/bw setupgrade : ajouter un villageois améliorations ici");
                say(p, "/bw cleargens, /bw clearshops : tout supprimer");
                say(p, "/bw start : lancer la partie");
                say(p, "/bw stop : arrêter la partie");
            }
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        boolean admin = sub.equals("setlobby") || sub.equals("setspawn") || sub.equals("setbed") || sub.equals("setgen") || sub.equals("setshop") || sub.equals("admin") || sub.equals("map") || sub.equals("mapmode") || sub.equals("mapdelete") || sub.equals("sethub") || sub.equals("setupgrade") || sub.equals("cleargens") || sub.equals("clearshops") || sub.equals("start") || sub.equals("stop");
        if (admin && !p.hasPermission("bedwars.admin")) { say(p, "Réservé aux admins."); return true; }
        switch (sub) {
            case "setlobby" -> save(p, "lobby");
            case "setspawn" -> {
                if (args.length < 2 || !Arrays.asList(TEAMS).contains(args[1].toLowerCase(Locale.ROOT)))
                    say(p, "Équipes : " + String.join(", ", TEAMS));
                else save(p, "spawns." + args[1].toLowerCase(Locale.ROOT));
            }
            case "setbed" -> {
                String team = args.length < 2 ? "" : args[1].toLowerCase(Locale.ROOT);
                Block b = p.getTargetBlockExact(5);
                if (!Arrays.asList(TEAMS).contains(team) || b == null || !(b.getBlockData() instanceof Bed))
                    say(p, "Vise un lit puis : /bw setbed <" + String.join("|", TEAMS) + ">");
                else { getConfig().set(edit(p, "lits." + team), b.getLocation()); saveConfig(); say(p, "Lit enregistré : " + team); }
            }
            case "setgen" -> {
                String type = args.length < 2 ? "" : args[1].toLowerCase(Locale.ROOT);
                if (!Arrays.asList(GENS).contains(type)) say(p, "Usage : /bw setgen <fer|or|diamant|emeraude>");
                else add(p, "gens." + type);
            }
            case "setshop" -> add(p, "boutiques");
            case "setupgrade" -> add(p, "ameliorations");
            case "cleargens" -> { getConfig().set(edit(p, "gens"), null); saveConfig(); say(p, "Générateurs supprimés."); }
            case "clearshops" -> { getConfig().set(edit(p, "boutiques"), null); getConfig().set(edit(p, "ameliorations"), null); saveConfig(); say(p, "Boutiques supprimées."); }
            case "join" -> join(p);
            case "menu" -> openModes(p);
            case "admin" -> { if (args.length > 1) editing.remove(p.getUniqueId()); adminMenu.openList(p); }
            case "map" -> {
                if (args.length < 2 || !args[1].matches("[A-Za-z0-9_-]+")) { say(p, "Usage : /bw map <nom>"); break; }
                editing.put(p.getUniqueId(), args[1]);
                if (!getConfig().contains("maps." + args[1])) { getConfig().set("maps." + args[1] + ".mode", 0); saveConfig(); }
                say(p, "Tu modifies la map " + args[1] + ".");
                adminMenu.openMap(p, args[1]);
            }
            case "mapmode" -> {
                getConfig().set(edit(p, "mode"), (getConfig().getInt(edit(p, "mode")) + 1) % 5);
                saveConfig();
            }
            case "mapdelete" -> {
                if (!players.isEmpty() && editedMap(p).equals(map)) { say(p, "Impossible : cette map est utilisée."); break; }
                getConfig().set("maps." + editedMap(p), null);
                saveConfig();
                editing.remove(p.getUniqueId());
            }
            case "sethub" -> save(p, "hub");
            case "rejouer" -> { if (players.containsKey(p.getUniqueId())) say(p, "Tu es déjà inscrit."); else join(p); }
            case "hub" -> toHub(p);
            case "leave" -> leave(p);
            case "start" -> { if (running || players.isEmpty()) say(p, "Impossible de lancer."); else start(); }
            case "stop" -> stop();
            default -> { return false; }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        boolean admin = sender.hasPermission("bedwars.admin");
        List<String> options = List.of();
        if (args.length == 1)
            options = admin ? List.of("admin", "map", "menu", "hub", "rejouer", "sethub", "join", "leave", "setlobby", "setspawn", "setbed", "setgen", "setshop", "setupgrade", "cleargens", "clearshops", "start", "stop") : List.of("menu", "hub", "rejouer", "join", "leave");
        else if (args.length == 2 && admin && (args[0].equalsIgnoreCase("setspawn") || args[0].equalsIgnoreCase("setbed")))
            options = List.of(TEAMS);
        else if (args.length == 2 && admin && args[0].equalsIgnoreCase("setgen"))
            options = List.of(GENS);
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.startsWith(typed)).toList();
    }

    @EventHandler
    public void onChest(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        Player p = e.getPlayer();
        Integer team = players.get(p.getUniqueId());
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || b == null || startedAt == 0 || team == null
                || out.contains(p.getUniqueId())) return;
        boolean ender = b.getType() == Material.ENDER_CHEST;
        if (!ender && b.getType() != Material.CHEST && b.getType() != Material.TRAPPED_CHEST) return;
        if (p.isSneaking() && e.getItem() != null) return; // poser un bloc contre le coffre
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;
        int owner = ender ? team : teamOf(b.getLocation());
        if (owner != team) { say(p, "C'est le coffre de l'équipe " + TEAMS[owner] + " !"); return; }
        p.openInventory(ender
                ? enderChests.computeIfAbsent(p.getUniqueId(), id -> Bukkit.createInventory(null, 27,
                        Component.text("Ton coffre personnel", NamedTextColor.DARK_PURPLE)))
                : teamChests.computeIfAbsent(team, t -> Bukkit.createInventory(null, 27,
                        Component.text("Coffre d'équipe", COLORS[t]))));
        p.playSound(p, ender ? Sound.BLOCK_ENDER_CHEST_OPEN : Sound.BLOCK_CHEST_OPEN, 1f, 1f);
    }

    private int playerLevel(UUID id) { return 1 + xp.getOrDefault(id, 0) / XP_PER_LEVEL; }

    private File xpFile() { return new File(getDataFolder(), "data.yml"); }

    private void loadXp() {
        var section = YamlConfiguration.loadConfiguration(xpFile()).getConfigurationSection("xp");
        if (section != null) section.getKeys(false).forEach(k -> xp.put(UUID.fromString(k), section.getInt(k)));
    }

    private void saveXp() {
        YamlConfiguration data = new YamlConfiguration();
        xp.forEach((id, value) -> data.set("xp." + id, value));
        try { data.save(xpFile()); }
        catch (IOException ex) { getLogger().severe("XP non sauvegardée : " + ex.getMessage()); }
    }

    /** XP de fin de partie : 20 pour avoir joué, 10 par kill, 30 par lit, 100 pour la victoire. */
    private void reward(int winner) {
        if (players.size() < 2) return; // pas d'XP en test solo
        players.forEach((id, team) -> {
            int gain = 20 + 10 * kills.getOrDefault(id, 0) + 30 * bedsBroken.getOrDefault(id, 0)
                    + (team == winner ? 100 : 0);
            int before = playerLevel(id);
            xp.merge(id, gain, Integer::sum);
            Player p = Bukkit.getPlayer(id);
            if (p == null) return;
            say(p, "+" + gain + " XP (niveau " + playerLevel(id) + ")");
            if (playerLevel(id) > before) {
                title(p, Component.text("★ Niveau " + playerLevel(id), NamedTextColor.YELLOW),
                        Component.text("Niveau supérieur !", NamedTextColor.GRAY), 2500);
                p.playSound(p, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1.4f);
            }
        });
        saveXp();
    }

    private void showEndMenu(UUID id) {
        Player p = Bukkit.getPlayer(id);
        if (p == null || players.containsKey(id)) return;
        p.openInventory(new EndMenu(playerLevel(id), xp.getOrDefault(id, 0) % XP_PER_LEVEL, XP_PER_LEVEL).getInventory());
        // boutons dans le chat, au cas où le menu est fermé
        p.sendMessage(Component.text("[▶ Rejouer]  ", NamedTextColor.GREEN, TextDecoration.BOLD)
                .clickEvent(ClickEvent.runCommand("/bw rejouer"))
                .append(Component.text("[⌂ Lobby]", NamedTextColor.RED, TextDecoration.BOLD)
                        .clickEvent(ClickEvent.runCommand("/bw hub"))));
    }

    private void toHub(Player p) {
        if (players.containsKey(p.getUniqueId())) leave(p);
        Location hub = getConfig().getLocation("hub");
        p.teleport(hub != null ? hub : p.getWorld().getSpawnLocation());
    }

    @EventHandler
    public void onEndClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof EndMenu)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getRawSlot() != EndMenu.REPLAY && e.getRawSlot() != EndMenu.getConfig().getLocation("hub")) return;
        p.closeInventory();
        if (e.getRawSlot() == EndMenu.getConfig().getLocation("hub")) toHub(p);
        else if (!players.containsKey(p.getUniqueId())) join(p);
    }

    private Location loc(String key) { return getConfig().getLocation("maps." + map + "." + key); }

    String editedMap(Player p) { return editing.getOrDefault(p.getUniqueId(), map); }

    private String edit(Player p, String key) { return "maps." + editedMap(p) + "." + key; }

    /** Choisit au hasard une map prête pour ce mode : tous les joueurs iront sur la même. */
    private boolean pickMap(int size) {
        var section = getConfig().getConfigurationSection("maps");
        if (section == null) return false;
        List<String> ready = new ArrayList<>();
        for (String name : section.getKeys(false)) {
            int mode = section.getInt(name + ".mode");
            if ((mode == 0 || mode == size) && section.contains(name + ".lobby") && Arrays.stream(TEAMS)
                    .allMatch(t -> section.contains(name + ".spawns." + t) && section.contains(name + ".lits." + t)))
                ready.add(name);
        }
        if (ready.isEmpty()) return false;
        map = ready.get((int) (Math.random() * ready.size()));
        return true;
    }

    /** Ancienne config à une seule map : elle devient map1, jouable dans tous les modes. */
    private void migrate() {
        if (getConfig().isConfigurationSection("maps") || !getConfig().contains("lobby")) return;
        List<String> roots = List.of("lobby", "spawns", "lits", "gens", "boutiques", "ameliorations");
        for (String key : getConfig().getKeys(true)) {
            Object value = getConfig().get(key);
            if (roots.contains(key.split("\\.")[0]) && !(value instanceof ConfigurationSection))
                getConfig().set("maps.map1." + key, value);
        }
        roots.forEach(root -> getConfig().set(root, null));
        getConfig().set("maps.map1.mode", 0);
        saveConfig();
    }

    private void openModes(Player p) {
        if (players.containsKey(p.getUniqueId())) { say(p, "Tu es déjà inscrit (/bw leave pour changer)."); return; }
        p.openInventory(new Modes(teamSize, players.size(), startedAt > 0).getInventory());
    }

    private void giveCompass(Player p) {
        for (ItemStack item : p.getInventory().getContents())
            if (isCompass(item)) return;
        ItemStack compass = new ItemStack(Material.COMPASS);
        ItemMeta meta = compass.getItemMeta();
        meta.itemName(Component.text("Jouer au BedWars", NamedTextColor.GOLD));
        meta.getPersistentDataContainer().set(menuKey, PersistentDataType.BOOLEAN, true);
        compass.setItemMeta(meta);
        p.getInventory().addItem(compass);
    }

    private boolean isCompass(ItemStack item) {
        return item != null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(menuKey);
    }

    @EventHandler
    public void onJoinServer(PlayerJoinEvent e) {
        giveCompass(e.getPlayer());
        resetName(e.getPlayer());
    }

    @EventHandler
    public void onCompass(PlayerInteractEvent e) {
        if (!e.getAction().isRightClick() || !isCompass(e.getItem())) return;
        e.setCancelled(true);
        openModes(e.getPlayer());
    }

    @EventHandler
    public void onModeClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Modes)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        for (int i = 0; i < Modes.SLOTS.length; i++) {
            if (e.getRawSlot() != Modes.SLOTS[i]) continue;
            p.closeInventory();
            // le premier inscrit choisit le mode
            if (players.isEmpty() && startedAt == 0) teamSize = i + 1;
            if (teamSize == i + 1) join(p);
            else say(p, "Une partie " + Modes.NAMES[teamSize - 1] + " est déjà ouverte.");
        }
    }

    private void join(Player p) {
        if (running || startedAt > 0) { say(p, "Partie déjà en cours."); return; }
        if (players.containsKey(p.getUniqueId())) { say(p, "Tu es déjà inscrit."); return; }
        if (players.isEmpty() && !pickMap(teamSize)) { say(p, "Impossible : aucune map prête pour ce mode."); return; }
        Location lobby = loc("lobby");
        if (lobby == null || Arrays.stream(TEAMS).anyMatch(t -> loc("spawns." + t) == null)) {
            say(p, "Arène incomplète : définis le lobby et les 4 spawns."); return;
        }
        int[] sizes = new int[TEAMS.length];
        players.values().forEach(t -> sizes[t]++);
        // ordre mélangé : l'équipe est tirée au hasard parmi les moins remplies
        List<Integer> order = new ArrayList<>(List.of(0, 1, 2, 3));
        Collections.shuffle(order);
        int picked = Teams.pick(order.stream().mapToInt(i -> sizes[i]).toArray(), teamSize);
        int team = picked < 0 ? -1 : order.get(picked);
        if (team < 0) { say(p, "Partie pleine."); return; }
        players.put(p.getUniqueId(), team);
        Component name = Component.text(p.getName(), COLORS[team]);
        p.displayName(name);
        p.playerListName(Component.text("★" + playerLevel(p.getUniqueId()) + " ", NamedTextColor.YELLOW).append(name));
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        Team colored = board.getTeam("bw_" + TEAMS[team]);
        if (colored == null) colored = board.registerNewTeam("bw_" + TEAMS[team]);
        colored.color(COLORS[team]);
        colored.setAllowFriendlyFire(false);
        colored.addEntry(p.getName());
        p.teleport(lobby);
        p.setFoodLevel(20);
        broadcast(p.getName() + " rejoint l'équipe " + TEAMS[team]);
        if (countdown == null && players.size() >= getConfig().getInt("joueurs-minimum")) startCountdown();
        // tout le monde est là : on raccourcit l'attente
        if (countdown != null && full()) secondsLeft = Math.min(secondsLeft, getConfig().getInt("compte-a-rebours", 10));
    }

    void leave(Player p) {
        if (players.remove(p.getUniqueId()) == null) return;
        gear.remove(p.getUniqueId());
        enderChests.remove(p.getUniqueId());
        p.closeInventory();
        resetName(p);
        ghosts.remove(p);
        p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        say(p, "Tu as quitté la partie.");
        // la boussole revient après l'éventuel vidage de l'inventaire
        Bukkit.getScheduler().runTask(this, () -> { if (p.isOnline() && !players.containsKey(p.getUniqueId())) giveCompass(p); });
        out.remove(p.getUniqueId());
        kills.remove(p.getUniqueId());
        if (startedAt > 0) {
            p.getInventory().clear();
            p.setGameMode(GameMode.SURVIVAL);
            Location lobby = loc("lobby");
            if (lobby != null) p.teleport(lobby);
            if (running) checkWin();
        }
        if (!running && countdown != null && players.size() < getConfig().getInt("joueurs-minimum")) {
            cancelCountdown();
            broadcast("Pas assez de joueurs, compte à rebours annulé.");
        }
    }

    private void resetName(Player p) {
        p.displayName(null);
        p.playerListName(Component.text("★" + playerLevel(p.getUniqueId()) + " ", NamedTextColor.YELLOW)
                .append(Component.text(p.getName(), NamedTextColor.WHITE)));
        Team colored = Bukkit.getScoreboardManager().getMainScoreboard().getEntryTeam(p.getName());
        if (colored != null && colored.getName().startsWith("bw_")) colored.removeEntry(p.getName());
    }

    private boolean full() {
        return players.size() >= TEAMS.length * teamSize;
    }

    private void startCountdown() {
        secondsLeft = full() ? getConfig().getInt("compte-a-rebours", 10) : getConfig().getInt("attente-joueurs", 60);
        countdown = Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (secondsLeft <= 0) {
                start();
                return;
            }
            // à l'écran : les 10 dernières secondes, et toutes les 15 s avant
            if (secondsLeft <= 10 || secondsLeft % 15 == 0) {
                NamedTextColor color = secondsLeft > 5 ? NamedTextColor.GREEN
                        : secondsLeft > 3 ? NamedTextColor.YELLOW : NamedTextColor.RED;
                Component sub = Component.text(full() ? "La partie commence..."
                        : "En attente de joueurs : " + players.size(), NamedTextColor.GRAY);
                for (UUID id : players.keySet()) {
                    Player p = Bukkit.getPlayer(id);
                    if (p != null) title(p, Component.text(secondsLeft, color), sub, 1100);
                }
            }
            secondsLeft--;
        }, 0L, 20L);
    }

    private void cancelCountdown() {
        if (countdown != null) countdown.cancel();
        countdown = null;
        secondsLeft = 0;
    }

    private boolean bedMissing(String team) {
        Location l = loc("lits." + team);
        return l == null || !(l.getBlock().getBlockData() instanceof Bed);
    }

    private void start() {
        cancelCountdown();
        if (Arrays.stream(TEAMS).anyMatch(this::bedMissing)) {
            broadcast("Impossible : il manque un lit (place-le puis /bw setbed).");
            return;
        }
        kills.clear();
        out.clear();
        brokenBeds.clear();
        for (int[] team : upgrades) Arrays.fill(team, 0);
        teamChests.clear();
        enderChests.clear();
        bedsBroken.clear();
        lastHits.clear();
        clearItems();
        gear.clear();
        savedBeds.clear();
        for (String name : TEAMS) {
            Block b = loc("lits." + name).getBlock();
            Bed bed = (Bed) b.getBlockData();
            savedBeds.add(b.getState());
            savedBeds.add(b.getRelative(bed.getPart() == Bed.Part.FOOT ? bed.getFacing() : bed.getFacing().getOppositeFace()).getState());
        }
        startedAt = System.currentTimeMillis();
        running = true;
        players.forEach((id, team) -> {
            Player p = Bukkit.getPlayer(id);
            if (p == null) return;
            p.teleport(loc("spawns." + TEAMS[team]));
            p.setGameMode(GameMode.SURVIVAL);
            p.setHealth(20);
            p.setFoodLevel(20);
            giveKit(p, team);
        });
        keepLoaded();
        for (Location l : locations("boutiques"))
            spawnNpc(l, "bwshop", Component.text("Boutique", NamedTextColor.GOLD), getConfig().getString("skin-boutique", "Wykzor_"));
        for (Location l : locations("ameliorations"))
            spawnNpc(l, "bwupgrade", Component.text("Améliorations", NamedTextColor.LIGHT_PURPLE),
                    getConfig().getString("skin-ameliorations", "Atrox546"));
        createSidebar();
        spawnHolograms();
        startGenerators();
        broadcast("La partie commence !");
        suddenDeath = Bukkit.getScheduler().runTaskLater(this, this::destroyBeds, suddenDeathAt() * 20L);
        timeLimit = Bukkit.getScheduler().runTaskLater(this, this::timeUp, duration() * 20L);
    }

    private void stop() {
        boolean played = startedAt > 0;
        List<UUID> finished = played ? new ArrayList<>(players.keySet()) : List.of();
        if (played) Bukkit.getScheduler().runTaskLater(this, () -> finished.forEach(this::showEndMenu), 20L);
        if (played) clearItems();
        cancelCountdown();
        cancelTimeLimit();
        restoreMap();
        running = false;
        startedAt = 0;
        Location lobby = loc("lobby");
        players.keySet().forEach(id -> {
            Player p = Bukkit.getPlayer(id);
            if (p == null) return;
            resetName(p);
            ghosts.remove(p);
            p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
            p.closeInventory();
            if (played) p.getInventory().clear();
            p.setGameMode(GameMode.SURVIVAL);
            if (lobby != null) p.teleport(lobby);
            say(p, "Partie terminée.");
            giveCompass(p);
        });
        players.clear();
        kills.clear();
        out.clear();
        brokenBeds.clear();
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Integer team = players.get(e.getPlayer().getUniqueId());
        Block b = e.getBlock();
        if (team == null) {
            if (running && b.getBlockData() instanceof Bed) e.setCancelled(true);
            return;
        }
        if (!running) {
            if (startedAt > 0 || b.getBlockData() instanceof Bed) e.setCancelled(true);
            return;
        }
        if (!(b.getBlockData() instanceof Bed bed)) {
            // seuls les blocs posés pendant la partie sont cassables
            if (!placed.remove(b)) e.setCancelled(true);
            return;
        }
        for (int i = 0; i < TEAMS.length; i++) {
            Location l = loc("lits." + TEAMS[i]);
            // un lit occupe 2 blocs voisins
            if (l == null || l.getWorld() != b.getWorld() || l.distanceSquared(b.getLocation()) > 1) continue;
            if (i == team) { e.setCancelled(true); say(e.getPlayer(), "C'est ton lit !"); return; }
            e.setDropItems(false);
            brokenBeds.add(i);
            bedsBroken.merge(e.getPlayer().getUniqueId(), 1, Integer::sum);
            broadcast("Le lit " + TEAMS[i] + " a été détruit par " + e.getPlayer().getName() + " !");
            int broken = i;
            String breaker = e.getPlayer().getName();
            players.forEach((id, t) -> {
                Player p = Bukkit.getPlayer(id);
                if (p == null) return;
                boolean mine = t == broken;
                title(p, mine ? Component.text("TON LIT EST DÉTRUIT !", NamedTextColor.RED)
                              : Component.text("Lit " + TEAMS[broken] + " détruit !", COLORS[broken]),
                        Component.text(mine ? "Tu ne réapparaîtras plus" : "par " + breaker, NamedTextColor.GRAY), 3000);
                p.playSound(p, Sound.ENTITY_ENDER_DRAGON_GROWL, 0.6f, 1f);
            });
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player dead = e.getEntity();
        Integer team = players.get(dead.getUniqueId());
        if (team == null || startedAt == 0) return;
        // pas d'écran « Réapparaître » : retour automatique
        Bukkit.getScheduler().runTaskLater(this, () -> { if (dead.isOnline() && dead.isDead()) dead.spigot().respawn(); }, 1L);
        e.getDrops().clear(); // le butin est géré par die()
        e.deathMessage(null);
        if (running && !out.contains(dead.getUniqueId())) {
            Player killer = killerOf(dead); // à lire avant die()
            broadcast(killer == null ? dead.getName() + " est mort"
                    : dead.getName() + " a été tué par " + killer.getName());
            die(dead, team);
        }
    }

    /** Butin, kill et élimination : commun à la mort normale et à la chute dans le vide. */
    private void die(Player dead, int team) {
        remember(dead);
        Player killer = killerOf(dead);
        lastHits.remove(dead.getUniqueId());
        if (killer != null) kills.merge(killer.getUniqueId(), 1, Integer::sum);
        // les ressources vont au tueur ; sans tueur, elles tombent sur place (sauf dans le vide)
        for (ItemStack item : dead.getInventory().getContents()) {
            if (item == null || !Arrays.asList(GEN_ITEMS).contains(item.getType())) continue;
            ItemStack loot = item.clone();
            if (killer != null) {
                say(killer, "+" + loot.getAmount() + " " + GEN_NAMES[Arrays.asList(GEN_ITEMS).indexOf(loot.getType())]);
                killer.getInventory().addItem(loot).values()
                        .forEach(rest -> killer.getWorld().dropItem(killer.getLocation(), rest));
            } else if (dead.getLocation().getY() >= voidLevel(team)) {
                dead.getWorld().dropItem(dead.getLocation(), loot);
            }
        }
        dead.getInventory().clear();
        if (brokenBeds.contains(team)) {
            out.add(dead.getUniqueId());
            broadcast(dead.getName() + " est éliminé !");
            checkWin();
        }
    }

    /** Le tueur direct, sinon le dernier joueur à avoir frappé dans les 10 secondes. */
    private Player killerOf(Player dead) {
        Player killer = dead.getKiller();
        Hit hit = lastHits.get(dead.getUniqueId());
        if (killer == null && hit != null && System.currentTimeMillis() - hit.time() < 10_000)
            killer = Bukkit.getPlayer(hit.attacker());
        if (killer == null || killer == dead || !players.containsKey(killer.getUniqueId())
                || out.contains(killer.getUniqueId())) return null;
        return killer;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!running || !players.containsKey(e.getEntity().getUniqueId())) return;
        Object source = e.getDamager() instanceof Projectile shot ? shot.getShooter() : e.getDamager();
        if (source instanceof Player attacker)
            lastHits.put(e.getEntity().getUniqueId(), new Hit(attacker.getUniqueId(), System.currentTimeMillis()));
    }

    private double voidLevel(int team) {
        Location spawn = loc("spawns." + TEAMS[team]);
        return spawn == null ? -100 : spawn.getY() - getConfig().getInt("vide-profondeur", 15);
    }

    @EventHandler
    public void onVoid(PlayerMoveEvent e) {
        if (e.getTo().getY() >= e.getFrom().getY()) return; // seulement en descente
        Player p = e.getPlayer();
        Integer team = players.get(p.getUniqueId());
        if (team == null || startedAt == 0 || p.getGameMode() != GameMode.SURVIVAL || out.contains(p.getUniqueId())
                || e.getTo().getY() >= voidLevel(team)) return;
        // pas de mort : direct en spectateur, puis réapparition
        if (running) {
            Player pusher = killerOf(p); // à lire avant die(), qui oublie le dernier coup
            broadcast(pusher == null ? p.getName() + " est tombé dans le vide"
                    : p.getName() + " a été poussé dans le vide par " + pusher.getName());
            die(p, team);
        }
        Location back = loc(out.contains(p.getUniqueId()) ? "lobby" : "spawns." + TEAMS[team]);
        p.setFallDistance(0);
        p.setVelocity(new Vector());
        p.setFireTicks(0);
        p.clearActivePotionEffects();
        p.setHealth(20);
        // au tick suivant : on ne téléporte pas pendant l'événement de déplacement
        Bukkit.getScheduler().runTask(this, () -> {
            if (back != null) p.teleport(back);
            afterDeath(p, team);
        });
        p.setGameMode(GameMode.SPECTATOR);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Integer team = players.get(p.getUniqueId());
        if (startedAt == 0 || team == null) return; // vaut aussi pendant la fin de partie
        Location l = loc(out.contains(p.getUniqueId()) ? "lobby" : "spawns." + TEAMS[team]);
        if (l != null) e.setRespawnLocation(l);
        Bukkit.getScheduler().runTask(this, () -> afterDeath(p, team));
    }

    /** Éliminé : fantôme. Sinon spectateur, puis retour à la base après 5 s. */
    private void afterDeath(Player p, int team) {
        long game = startedAt;
        if (game == 0 || !players.containsKey(p.getUniqueId())) return;
        if (out.contains(p.getUniqueId())) { ghosts.add(p); return; }
        p.setGameMode(GameMode.SPECTATOR);
        if (!running) return;
        title(p, Component.text("Tu es mort", NamedTextColor.RED), Component.text("Réapparition dans 5 s", NamedTextColor.GRAY), 5000);
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (startedAt != game || !running || !players.containsKey(p.getUniqueId())) return;
            p.teleport(loc("spawns." + TEAMS[team]));
            p.setFallDistance(0);
            p.setGameMode(GameMode.SURVIVAL);
            giveKit(p, team);
        }, 100L);
    }

    /** Supprime les objets au sol du monde de l'arène (restes des parties précédentes). */
    private void clearItems() {
        Location lobby = loc("lobby");
        if (lobby != null) lobby.getWorld().getEntitiesByClass(Item.class).forEach(Item::remove);
    }

    @SuppressWarnings("unchecked")
    private List<Location> locations(String path) {
        return new ArrayList<>((List<Location>) getConfig().getList("maps." + map + "." + path, new ArrayList<Location>()));
    }

    @SuppressWarnings("unchecked")
    private void add(Player p, String path) {
        String key = edit(p, path);
        List<Location> list = new ArrayList<>((List<Location>) getConfig().getList(key, new ArrayList<Location>()));
        list.add(p.getLocation());
        getConfig().set(key, list);
        saveConfig();
        say(p, "Ajouté (" + list.size() + ") sur " + editedMap(p) + ".");
    }

    /** PNJ avec le skin d'un joueur. */
    private void spawnNpc(Location l, String tag, Component name, String skin) {
        npcs.add(l.getWorld().spawn(l, Mannequin.class, npc -> {
            npc.setProfile(ResolvableProfile.resolvableProfile().name(skin).build());
            npc.setImmovable(true);
            npc.setInvulnerable(true);
            npc.setSilent(true);
            npc.setPersistent(false);
            npc.addScoreboardTag(tag);
            npc.setDescription(null);
            npc.customName(name);
            npc.setCustomNameVisible(true);
        }));
    }

    /** Les générateurs tournent même quand personne n'est sur l'île. */
    private void keepLoaded() {
        List<Location> spots = new ArrayList<>(locations("boutiques"));
        spots.addAll(locations("ameliorations"));
        for (String type : GENS) spots.addAll(locations("gens." + type));
        spots.forEach(l -> l.getChunk().addPluginChunkTicket(this));
    }

    private void startGenerators() {
        int[] second = {0};
        generators = Bukkit.getScheduler().runTaskTimer(this, () -> {
            second[0]++;
            for (int gen = 2; gen < GENS.length; gen++) {
                if (level(gen, second[0]) == level(gen, second[0] - 1)) continue;
                broadcast("Générateurs " + GEN_NAMES[gen] + " : niveau " + "I".repeat(level(gen, second[0])) + " !");
                for (UUID id : players.keySet()) {
                    Player p = Bukkit.getPlayer(id);
                    if (p != null) p.playSound(p, Sound.BLOCK_BEACON_POWER_SELECT, 1f, 1f);
                }
            }
            updateSidebar();
            updateHolograms(second[0]);
            checkTraps();
            for (int i = 0; i < GENS.length; i++) {
                if (second[0] % interval(i, second[0]) != 0) continue;
                for (Location l : locations("gens." + GENS[i])) {
                    Material type = GEN_ITEMS[i];
                    int lying = l.getNearbyEntitiesByType(Item.class, 2).stream()
                            .filter(it -> it.getItemStack().getType() == type)
                            .mapToInt(it -> it.getItemStack().getAmount()).sum();
                    int amount = i < 2 ? (i == 0 ? 2 : 1) + upgrades[teamOf(l)][Upgrades.FORGE] : 1;
                    if (lying < GEN_MAX[i]) l.getWorld().dropItem(l, new ItemStack(type, amount)).setVelocity(new Vector());
                }
            }
        }, 20L, 20L);
    }

    // secondes où le diamant (2) puis l'émeraude (3) montent de niveau : jamais en même temps
    private static final int[][] LEVEL_UPS = {{240, 600}, {360, 720}};

    private static int level(int gen, int second) {
        if (gen < 2) return 1;
        return 1 + (second >= LEVEL_UPS[gen - 2][0] ? 1 : 0) + (second >= LEVEL_UPS[gen - 2][1] ? 1 : 0);
    }

    private static int interval(int gen, int second) {
        if (gen == 2) return DIAMOND_SECONDS[level(2, second) - 1];
        return gen == 3 ? EMERALD_SECONDS[level(3, second) - 1] : GEN_SECONDS[gen];
    }

    private void spawnHolograms() {
        // hologrammes seulement sur le diamant et l'émeraude
        for (int i = 2; i < GENS.length; i++) {
            int gen = i;
            for (Location l : locations("gens." + GENS[i])) {
                holograms.add(new Hologram(l.getWorld().spawn(l.clone().add(0, 1.8, 0), TextDisplay.class, d -> {
                    d.setBillboard(Display.Billboard.CENTER);
                    d.setPersistent(false);
                }), gen));
                icons.add(l.getWorld().spawn(l.clone().add(0, 3, 0), ItemDisplay.class, d -> {
                    d.setItemStack(new ItemStack(GEN_ITEMS[gen]));
                    d.setBillboard(Display.Billboard.VERTICAL);
                    d.setPersistent(false);
                }));
            }
        }
        updateHolograms(0);
    }

    private void updateHolograms(int second) {
        for (Hologram h : holograms) {
            int every = interval(h.gen(), second);
            Component title = Component.text(GEN_NAMES[h.gen()], GEN_COLORS[h.gen()]);
            if (h.gen() >= 2)
                title = title.append(Component.text(" - Niveau " + "I".repeat(level(h.gen(), second)), NamedTextColor.YELLOW));
            h.text().text(title.appendNewline()
                    .append(Component.text("Dans " + (every - second % every) + " s", NamedTextColor.GREEN))
                    .appendNewline()
                    .append(Component.text("Toutes les " + every + " s", NamedTextColor.GRAY)));
        }
    }

    /** À la mort : l'armure reste, pioche et hache perdent un niveau, l'épée revient en bois. */
    private void remember(Player p) {
        ItemStack boots = p.getInventory().getBoots();
        int pick = -1, axe = -1;
        boolean shears = false;
        for (ItemStack item : p.getInventory().getContents()) {
            if (item == null) continue;
            pick = Math.max(pick, Shop.PICKS.indexOf(item.getType()));
            axe = Math.max(axe, Shop.AXES.indexOf(item.getType()));
            shears |= item.getType() == Material.SHEARS;
        }
        gear.put(p.getUniqueId(), new Gear(
                boots != null && Shop.BOOTS.contains(boots.getType()) ? boots.getType() : null,
                pick > 0 ? pick - 1 : pick, axe > 0 ? axe - 1 : axe, shears));
    }

    private void giveKit(Player p, int team) {
        Gear g = gear.getOrDefault(p.getUniqueId(), NO_GEAR);
        p.getInventory().clear();
        p.getInventory().addItem(new ItemStack(Material.WOODEN_SWORD));
        if (g.pick() >= 0) p.getInventory().addItem(new ItemStack(Shop.PICKS.get(g.pick())));
        if (g.axe() >= 0) p.getInventory().addItem(new ItemStack(Shop.AXES.get(g.axe())));
        if (g.shears()) p.getInventory().addItem(new ItemStack(Material.SHEARS));
        Material[] armor = {Material.LEATHER_BOOTS, Material.LEATHER_LEGGINGS, Material.LEATHER_CHESTPLATE, Material.LEATHER_HELMET};
        ItemStack[] pieces = new ItemStack[armor.length];
        for (int i = 0; i < armor.length; i++) {
            pieces[i] = new ItemStack(armor[i]);
            LeatherArmorMeta meta = (LeatherArmorMeta) pieces[i].getItemMeta();
            meta.setColor(LEATHER[team]);
            pieces[i].setItemMeta(meta);
        }
        if (g.boots() != null) {
            pieces[0] = new ItemStack(g.boots());
            pieces[1] = new ItemStack(Material.valueOf(g.boots().name().replace("BOOTS", "LEGGINGS")));
        }
        p.getInventory().setArmorContents(pieces);
        enchant(p, team);
    }

    private void enchant(Player p, int team) {
        for (ItemStack item : p.getInventory().getContents()) {
            if (item == null) continue;
            String type = item.getType().name();
            if (upgrades[team][Upgrades.SHARP] > 0 && type.endsWith("_SWORD"))
                item.addEnchantment(Enchantment.SHARPNESS, 1);
            if (upgrades[team][Upgrades.PROT] > 0 && (type.endsWith("_HELMET") || type.endsWith("_CHESTPLATE")
                    || type.endsWith("_LEGGINGS") || type.endsWith("_BOOTS")))
                item.addEnchantment(Enchantment.PROTECTION, upgrades[team][Upgrades.PROT]);
        }
    }

    /** Équipe dont le spawn est le plus proche : à qui appartient un générateur. */
    private int teamOf(Location l) {
        int best = 0;
        double distance = Double.MAX_VALUE;
        for (int i = 0; i < TEAMS.length; i++) {
            Location spawn = loc("spawns." + TEAMS[i]);
            if (spawn == null || spawn.getWorld() != l.getWorld() || spawn.distanceSquared(l) >= distance) continue;
            best = i;
            distance = spawn.distanceSquared(l);
        }
        return best;
    }

    private void checkTraps() {
        for (int i = 0; i < TEAMS.length; i++) {
            Location bed = loc("lits." + TEAMS[i]);
            if (bed == null) continue;
            for (Map.Entry<UUID, Integer> entry : players.entrySet()) {
                Player p = Bukkit.getPlayer(entry.getKey());
                if (p == null || p.getGameMode() != GameMode.SURVIVAL || p.getWorld() != bed.getWorld()) continue;
                boolean near = p.getLocation().distanceSquared(bed) <= 49;
                if (entry.getValue() == i) {
                    if (near && upgrades[i][Upgrades.HEAL] > 0) effect(p, PotionEffectType.REGENERATION, 60, 0);
                    if (upgrades[i][Upgrades.HASTE] > 0) effect(p, PotionEffectType.HASTE, 60, upgrades[i][Upgrades.HASTE] - 1);
                    continue;
                }
                if (!near) continue;
                // un seul piège par intrusion
                if (upgrades[i][Upgrades.TRAP] > 0) {
                    effect(p, PotionEffectType.BLINDNESS, 160, 0);
                    effect(p, PotionEffectType.SLOWNESS, 160, 1);
                    upgrades[i][Upgrades.TRAP] = 0;
                } else if (upgrades[i][Upgrades.ALARM] > 0) {
                    effect(p, PotionEffectType.GLOWING, 300, 0);
                    upgrades[i][Upgrades.ALARM] = 0;
                } else if (upgrades[i][Upgrades.FATIGUE] > 0) {
                    effect(p, PotionEffectType.MINING_FATIGUE, 200, 0);
                    upgrades[i][Upgrades.FATIGUE] = 0;
                } else continue;
                tellTeam(i, "Piège déclenché : un ennemi est dans votre base !");
            }
        }
    }

    private static void effect(Player p, PotionEffectType type, int ticks, int amplifier) {
        p.addPotionEffect(new PotionEffect(type, ticks, amplifier));
    }

    @EventHandler
    public void onFireball(PlayerInteractEvent e) {
        ItemStack item = e.getItem();
        if (!running || item == null || item.getType() != Material.FIRE_CHARGE || !players.containsKey(e.getPlayer().getUniqueId())
                || (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK)) return;
        e.setCancelled(true);
        item.subtract();
        Fireball ball = e.getPlayer().launchProjectile(Fireball.class);
        ball.setIsIncendiary(false);
        ball.setYield(3.5f);
        ball.addScoreboardTag("bwboom");
    }

    @EventHandler
    public void onExplode(EntityExplodeEvent e) {
        // TNT et boules de feu ne détruisent que les blocs posés par les joueurs
        if (e.getEntity().getScoreboardTags().contains("bwboom")) e.blockList().removeIf(b -> !placed.remove(b));
    }

    private void tellTeam(int team, String msg) {
        players.forEach((id, t) -> {
            Player p = Bukkit.getPlayer(id);
            if (p != null && t == team) say(p, msg);
        });
    }

    @EventHandler
    public void onUpgradeOpen(PlayerInteractEntityEvent e) {
        if (!e.getRightClicked().getScoreboardTags().contains("bwupgrade")) return;
        e.setCancelled(true);
        Integer team = players.get(e.getPlayer().getUniqueId());
        if (running && team != null && !out.contains(e.getPlayer().getUniqueId())) e.getPlayer().openInventory(new Upgrades(e.getPlayer(), upgrades[team]).getInventory());
    }

    @EventHandler
    public void onUpgradeClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Upgrades menu)) return;
        e.setCancelled(true);
        Integer team = players.get(e.getWhoClicked().getUniqueId());
        if (!running || team == null || !(e.getWhoClicked() instanceof Player p)) return;
        String bought = menu.click(e.getRawSlot());
        if (bought == null) return;
        tellTeam(team, p.getName() + " a acheté : " + bought);
        players.forEach((id, t) -> {
            Player mate = Bukkit.getPlayer(id);
            if (mate != null && t.equals(team)) enchant(mate, team);
        });
    }

    @EventHandler
    public void onUpgradeDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Upgrades) e.setCancelled(true);
    }

    @EventHandler
    public void onShopOpen(PlayerInteractEntityEvent e) {
        if (!e.getRightClicked().getScoreboardTags().contains("bwshop")) return;
        e.setCancelled(true);
        if (running && players.containsKey(e.getPlayer().getUniqueId()) && !out.contains(e.getPlayer().getUniqueId())) e.getPlayer().openInventory(new Shop(e.getPlayer()).getInventory());
    }

    @EventHandler
    public void onShopClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Shop shop)) return;
        e.setCancelled(true);
        Integer team = players.get(e.getWhoClicked().getUniqueId());
        if (running && team != null && e.getWhoClicked() instanceof Player p) {
            shop.click(e.getRawSlot(), WOOLS[team]);
            enchant(p, team);
        }
    }

    @EventHandler
    public void onShopDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Shop) e.setCancelled(true);
    }

    private void createSidebar() {
        sidebar = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective o = sidebar.registerNewObjective("bw", Criteria.DUMMY, Component.text("⚔ BED WARS ⚔", NamedTextColor.GOLD, TextDecoration.BOLD));
        o.setDisplaySlot(DisplaySlot.SIDEBAR);
        o.numberFormat(NumberFormat.blank());
        // les couleurs des pseudos doivent aussi exister sur ce scoreboard
        for (int i = 0; i < TEAMS.length; i++) {
            Team t = sidebar.registerNewTeam("bw_" + TEAMS[i]);
            t.color(COLORS[i]);
            for (Map.Entry<UUID, Integer> entry : players.entrySet()) {
                Player p = Bukkit.getPlayer(entry.getKey());
                if (p != null && entry.getValue() == i) t.addEntry(p.getName());
            }
        }
        players.keySet().forEach(id -> { Player p = Bukkit.getPlayer(id); if (p != null) p.setScoreboard(sidebar); });
        updateSidebar();
    }

    private void updateSidebar() {
        Objective o = sidebar.getObjective("bw");
        int second = (int) ((System.currentTimeMillis() - startedAt) / 1000);
        line(o, "haut", 11, separator());
        long beforeBeds = suddenDeathAt() - second;
        line(o, "lits", 10, beforeBeds > 0
                ? Component.text("Lits détruits dans " + clock(beforeBeds), NamedTextColor.RED)
                : Component.text("MORT SUBITE", NamedTextColor.DARK_RED, TextDecoration.BOLD));
        line(o, "milieu", 9, separator());
        line(o, "diamant", 8, generatorLine(2, "\uE001", "Diamant", NamedTextColor.AQUA, second));
        line(o, "emeraude", 7, generatorLine(3, "\uE002", "Émeraude", NamedTextColor.GREEN, second));
        line(o, "bas", 6, separator());
        line(o, "titre", 5, Component.text("Équipes", NamedTextColor.GOLD, TextDecoration.BOLD));
        for (int i = 0; i < TEAMS.length; i++) {
            int team = i;
            long alive = players.entrySet().stream().filter(x -> x.getValue() == team && !out.contains(x.getKey())).count();
            String name = Character.toUpperCase(TEAMS[i].charAt(0)) + TEAMS[i].substring(1);
            Component state = alive == 0 ? Component.text("éliminée", NamedTextColor.DARK_GRAY)
                    : Component.text(brokenBeds.contains(i) ? "✘ " : "✔ ",
                            brokenBeds.contains(i) ? NamedTextColor.RED : NamedTextColor.GREEN)
                        .append(Component.text(alive, NamedTextColor.WHITE));
            line(o, "equipe" + i, 4 - i, Component.empty().append(Menu.glyph(String.valueOf((char) (0xE005 + i)), "▮", COLORS[i]) /* un lit par couleur */)
                    .append(Component.text(" " + name + "  ", COLORS[i])).append(state));
        }
        line(o, "fin", 0, separator());
    }

    private Component generatorLine(int gen, String texture, String name, NamedTextColor color, int second) {
        int level = level(gen, second);
        String next = level >= 3 ? "max" : "I".repeat(level + 1) + " dans " + clock(LEVEL_UPS[gen - 2][level - 1] - second);
        return Component.empty().append(Menu.glyph(texture, "◆", color))
                .append(Component.text(" " + name + " " + "I".repeat(level), color))
                .append(Component.text(" - ", NamedTextColor.DARK_GRAY))
                .append(Component.text(next, NamedTextColor.WHITE));
    }

    private static String clock(long seconds) { return String.format("%d:%02d", seconds / 60, seconds % 60); }

    private static Component separator() {
        return Component.text("                         ", NamedTextColor.DARK_GRAY, TextDecoration.STRIKETHROUGH);
    }

    private static void line(Objective o, String key, int position, Component text) {
        Score score = o.getScore(key);
        score.setScore(position);
        score.customName(text);
    }

    private Set<Integer> aliveTeams() {
        Set<Integer> alive = new HashSet<>();
        players.forEach((id, team) -> { if (!out.contains(id)) alive.add(team); });
        return alive;
    }

    private void checkWin() {
        Set<Integer> alive = aliveTeams();
        if (alive.size() > 1) return;
        running = false;
        cancelTimeLimit();
        for (int t : alive) celebrate(t);
        long game = startedAt;
        Bukkit.getScheduler().runTaskLater(this, () -> { if (startedAt == game) stop(); }, 160L);
    }

    private void celebrate(int team) {
        reward(team);
        broadcast("L'équipe " + TEAMS[team] + " gagne !");
        players.forEach((id, t) -> {
            Player p = Bukkit.getPlayer(id);
            if (p == null) return;
            boolean won = t == team;
            title(p, Component.text(won ? "✦ VICTOIRE ✦" : "DÉFAITE", won ? NamedTextColor.GOLD : NamedTextColor.RED),
                    Component.text("L'équipe " + TEAMS[team] + " gagne !", COLORS[team]), 5000);
            p.playSound(p, won ? Sound.UI_TOAST_CHALLENGE_COMPLETE : Sound.ENTITY_WITHER_SPAWN, 0.7f, 1f);
        });
        long game = startedAt;
        for (int i = 0; i < 7; i++)
            Bukkit.getScheduler().runTaskLater(this, () -> {
                if (startedAt != game) return;
                players.forEach((id, t) -> {
                    Player p = Bukkit.getPlayer(id);
                    if (p == null || t != team || out.contains(id)) return;
                    p.getWorld().spawn(p.getLocation().add(0, 1, 0), Firework.class, f -> {
                        FireworkMeta meta = f.getFireworkMeta();
                        meta.addEffect(FireworkEffect.builder().withColor(LEATHER[team]).withFade(Color.WHITE)
                                .with(FireworkEffect.Type.BALL_LARGE).trail(true).build());
                        meta.setPower(1);
                        f.setFireworkMeta(meta);
                    });
                });
            }, i * 20L);
    }

    @EventHandler
    public void onHunger(FoodLevelChangeEvent e) {
        // la faim ne baisse jamais pendant le BedWars (manger reste possible)
        if (players.containsKey(e.getEntity().getUniqueId()) && e.getFoodLevel() < e.getEntity().getFoodLevel())
            e.setCancelled(true);
    }

    private static void title(Player p, Component main, Component sub, int millis) {
        p.showTitle(Title.title(main, sub, Title.Times.times(Duration.ZERO, Duration.ofMillis(millis), Duration.ofMillis(200))));
        if (millis == 1100) p.playSound(p, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
    }

    List<Player> alivePlayers() {
        List<Player> alive = new ArrayList<>();
        players.keySet().forEach(id -> {
            Player p = Bukkit.getPlayer(id);
            if (p != null && !out.contains(id)) alive.add(p);
        });
        return alive;
    }

    @EventHandler
    public void onFirework(EntityDamageByEntityEvent e) {
        if (startedAt > 0 && e.getDamager() instanceof Firework) e.setCancelled(true);
    }

    @EventHandler
    public void onSwordDrop(PlayerDropItemEvent e) {
        // l'épée reste dans l'inventaire si on essaie de la jeter
        if (startedAt > 0 && players.containsKey(e.getPlayer().getUniqueId())
                && e.getItemDrop().getItemStack().getType().name().endsWith("_SWORD")) e.setCancelled(true);
    }

    @EventHandler
    public void onSleep(PlayerInteractEvent e) {
        Block b = e.getClickedBlock();
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK && b != null && b.getBlockData() instanceof Bed
                && players.containsKey(e.getPlayer().getUniqueId()) && !e.getPlayer().isSneaking()) e.setCancelled(true);
    }

    private long duration() { return getConfig().getInt("duree-minutes", 20) * 60L; }

    private void cancelTimeLimit() {
        if (timeLimit != null) timeLimit.cancel();
        timeLimit = null;
        if (suddenDeath != null) suddenDeath.cancel();
        suddenDeath = null;
    }

    /** Mort subite aux trois quarts de la partie (15 min sur 20). */
    private long suddenDeathAt() { return duration() * 3 / 4; }

    private void destroyBeds() {
        if (!running) return;
        savedBeds.forEach(state -> state.getBlock().setType(Material.AIR, false));
        for (int i = 0; i < TEAMS.length; i++) brokenBeds.add(i);
        broadcast("Mort subite : tous les lits sont détruits !");
        for (UUID id : players.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) continue;
            title(p, Component.text("MORT SUBITE", NamedTextColor.DARK_RED),
                    Component.text("Plus aucune réapparition", NamedTextColor.GRAY), 3000);
            p.playSound(p, Sound.ENTITY_ENDER_DRAGON_GROWL, 1f, 1f);
        }
    }

    /** Temps écoulé : le plus de joueurs en vie gagne, puis le plus de kills. */
    private void timeUp() {
        int best = -1;
        int bestScore = -1;
        boolean tie = false;
        for (int team : aliveTeams()) {
            int score = 0;
            for (Map.Entry<UUID, Integer> entry : players.entrySet()) {
                if (entry.getValue() != team) continue;
                // un joueur en vie pèse toujours plus que tous les kills
                if (!out.contains(entry.getKey())) score += 10_000;
                score += kills.getOrDefault(entry.getKey(), 0);
            }
            if (score > bestScore) { best = team; bestScore = score; tie = false; }
            else if (score == bestScore) tie = true;
        }
        if (best < 0 || tie) {
            broadcast("Temps écoulé : égalité !");
            reward(-1);
            stop();
            return;
        }
        running = false;
        cancelTimeLimit();
        celebrate(best);
        long game = startedAt;
        Bukkit.getScheduler().runTaskLater(this, () -> { if (startedAt == game) stop(); }, 160L);
    }

    String placeholder(UUID id, String key) {
        return switch (key) {
            case "temps" -> {
                long s = running ? Math.max(0, duration() - (System.currentTimeMillis() - startedAt) / 1000)
                        : startedAt > 0 ? 0 : duration();
                yield String.format("%02d:%02d", s / 60, s % 60);
            }
            case "kills" -> String.valueOf(kills.getOrDefault(id, 0));
            case "equipes" -> String.valueOf(aliveTeams().size());
            case "joueurs" -> String.valueOf(players.size() - out.size());
            // balise MiniMessage pour le pseudo au-dessus de la tête (CustomNameplates)
            case "couleur" -> players.containsKey(id) ? "<" + COLORS[players.get(id)].asHexString() + ">" : "";
            case "etat" -> !players.containsKey(id) ? "-" : startedAt == 0 ? "attente" : "jeu";
            case "depart" -> secondsLeft > 0 ? secondsLeft + " s" : "en attente";
            case "max" -> String.valueOf(TEAMS.length * teamSize);
            case "equipecouleur" -> {
                Integer t = players.get(id);
                if (t == null) yield "-";
                String hex = COLORS[t].asHexString();
                yield "<" + hex + ">" + TEAMS[t] + "</" + hex + ">";
            }
            // cœurs affichés sous le pseudo, seulement pendant la partie
            case "coeurs" -> {
                Player target = Bukkit.getPlayer(id);
                if (!running || target == null || !players.containsKey(id) || out.contains(id)
                        || target.getGameMode() != GameMode.SURVIVAL) yield "";
                // points de vie sur 20, absorption comprise
                yield String.valueOf((int) Math.ceil(target.getHealth() + target.getAbsorptionAmount()));
            }
            case "niveau" -> String.valueOf(playerLevel(id));
            case "xp" -> String.valueOf(xp.getOrDefault(id, 0) % XP_PER_LEVEL);
            case "equipe" -> players.containsKey(id) ? TEAMS[players.get(id)] : "-";
            default -> null;
        };
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { leave(e.getPlayer()); }

    private void save(Player p, String path) {
        getConfig().set(path.equals("hub") ? path : edit(p, path), p.getLocation());
        saveConfig();
        say(p, "Position enregistrée : " + path);
    }

    private void broadcast(String msg) {
        players.keySet().forEach(id -> { Player p = Bukkit.getPlayer(id); if (p != null) say(p, msg); });
    }

    static void say(CommandSender to, String msg) {
        String symbol = "• ";
        NamedTextColor color = NamedTextColor.GRAY;
        if (has(msg, "Pas assez", "Impossible", "Réservé", "déjà", "incomplète", "Partie pleine", "C'est ton lit", "C'est le coffre")) {
            symbol = "✖ "; color = NamedTextColor.RED;
        } else if (has(msg, "détruit", "Mort subite")) {
            symbol = "✦ "; color = NamedTextColor.GOLD;
        } else if (has(msg, "éliminé", "tué", "vide", "est mort")) {
            symbol = "☠ "; color = NamedTextColor.WHITE;
        } else if (has(msg, "Générateur")) {
            symbol = "▲ "; color = NamedTextColor.AQUA;
        } else if (has(msg, "gagne", "égalité")) {
            symbol = "★ "; color = NamedTextColor.YELLOW;
        } else if (msg.startsWith("+") || has(msg, "enregistr", "Ajouté", "a acheté", "rejoint")) {
            symbol = "✔ "; color = NamedTextColor.GREEN;
        }
        Component body = Component.text(msg, color);
        for (int i = 0; i < TEAMS.length; i++)
            body = body.replaceText(TextReplacementConfig.builder().match("\\b" + TEAMS[i] + "\\b")
                    .replacement(Component.text(TEAMS[i], COLORS[i])).build());
        to.sendMessage(Component.text("BedWars", NamedTextColor.GOLD, TextDecoration.BOLD)
                .append(Component.text(" » ", NamedTextColor.DARK_GRAY).decoration(TextDecoration.BOLD, false))
                .append(Component.text(symbol, color).decoration(TextDecoration.BOLD, false))
                .append(body.decoration(TextDecoration.BOLD, false)));
    }

    private static boolean has(String text, String... words) {
        return Arrays.stream(words).anyMatch(text::contains);
    }
}
