package fr.enzo.bedwars;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.entity.Display;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.TextDisplay;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Villager;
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
    private static final int[] GEN_MAX = {48, 16, 4, 2};
    private final List<Villager> villagers = new ArrayList<>();
    private BukkitTask generators;
    private Scoreboard sidebar;
    private static final String[] GEN_NAMES = {"Fer", "Or", "Diamant", "Émeraude"};
    private static final NamedTextColor[] GEN_COLORS = {NamedTextColor.WHITE, NamedTextColor.GOLD, NamedTextColor.AQUA, NamedTextColor.GREEN};
    private static final int[] DIAMOND_SECONDS = {15, 12, 8}; // niveaux I, II, III (toutes les 5 min)
    private static final int[] EMERALD_SECONDS = {60, 45, 30};
    private final int[][] upgrades = new int[4][4]; // [équipe][amélioration]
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
    private BukkitTask countdown;
    private BukkitTask timeLimit;
    private volatile int secondsLeft;
    private boolean running;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) new Placeholders(this).register();
    }

    @Override
    public void onDisable() { restoreMap(); }

    private void restoreMap() {
        if (generators != null) generators.cancel();
        generators = null;
        villagers.forEach(Villager::remove);
        villagers.clear();
        holograms.forEach(h -> h.text().remove());
        holograms.clear();
        icons.forEach(ItemDisplay::remove);
        icons.clear();
        for (String type : GENS)
            for (Location l : locations("gens." + type)) l.getNearbyEntitiesByType(Item.class, 2).forEach(Item::remove);
        placed.forEach(b -> b.setType(Material.AIR, false));
        placed.clear();
        savedBeds.forEach(state -> state.update(true, false));
        savedBeds.clear();
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (running && players.containsKey(e.getPlayer().getUniqueId())) placed.add(e.getBlock());
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) { say(sender, "Commande à faire en jeu."); return true; }
        if (args.length == 0) {
            say(p, "/bw join : rejoindre une partie");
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
        boolean admin = sub.equals("setlobby") || sub.equals("setspawn") || sub.equals("setbed") || sub.equals("setgen") || sub.equals("setshop") || sub.equals("setupgrade") || sub.equals("cleargens") || sub.equals("clearshops") || sub.equals("start") || sub.equals("stop");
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
                else { getConfig().set("lits." + team, b.getLocation()); saveConfig(); say(p, "Lit enregistré : " + team); }
            }
            case "setgen" -> {
                String type = args.length < 2 ? "" : args[1].toLowerCase(Locale.ROOT);
                if (!Arrays.asList(GENS).contains(type)) say(p, "Usage : /bw setgen <fer|or|diamant|emeraude>");
                else add(p, "gens." + type);
            }
            case "setshop" -> add(p, "boutiques");
            case "setupgrade" -> add(p, "ameliorations");
            case "cleargens" -> { getConfig().set("gens", null); saveConfig(); say(p, "Générateurs supprimés."); }
            case "clearshops" -> { getConfig().set("boutiques", null); getConfig().set("ameliorations", null); saveConfig(); say(p, "Boutiques supprimées."); }
            case "join" -> join(p);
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
            options = admin ? List.of("join", "leave", "setlobby", "setspawn", "setbed", "setgen", "setshop", "setupgrade", "cleargens", "clearshops", "start", "stop") : List.of("join", "leave");
        else if (args.length == 2 && admin && (args[0].equalsIgnoreCase("setspawn") || args[0].equalsIgnoreCase("setbed")))
            options = List.of(TEAMS);
        else if (args.length == 2 && admin && args[0].equalsIgnoreCase("setgen"))
            options = List.of(GENS);
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.startsWith(typed)).toList();
    }

    private void join(Player p) {
        if (running || startedAt > 0) { say(p, "Partie déjà en cours."); return; }
        if (players.containsKey(p.getUniqueId())) { say(p, "Tu es déjà inscrit."); return; }
        Location lobby = getConfig().getLocation("lobby");
        if (lobby == null || Arrays.stream(TEAMS).anyMatch(t -> getConfig().getLocation("spawns." + t) == null)) {
            say(p, "Arène incomplète : définis le lobby et les 4 spawns."); return;
        }
        int[] sizes = new int[TEAMS.length];
        players.values().forEach(t -> sizes[t]++);
        int team = Teams.pick(sizes, getConfig().getInt("joueurs-par-equipe"));
        if (team < 0) { say(p, "Partie pleine."); return; }
        players.put(p.getUniqueId(), team);
        Component name = Component.text(p.getName(), COLORS[team]);
        p.displayName(name);
        p.playerListName(name);
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        Team colored = board.getTeam("bw_" + TEAMS[team]);
        if (colored == null) colored = board.registerNewTeam("bw_" + TEAMS[team]);
        colored.color(COLORS[team]);
        colored.setAllowFriendlyFire(false);
        colored.addEntry(p.getName());
        p.teleport(lobby);
        broadcast(p.getName() + " rejoint l'équipe " + TEAMS[team]);
        if (countdown == null && players.size() >= getConfig().getInt("joueurs-minimum")) startCountdown();
    }

    private void leave(Player p) {
        if (players.remove(p.getUniqueId()) == null) return;
        resetName(p);
        p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        say(p, "Tu as quitté la partie.");
        out.remove(p.getUniqueId());
        kills.remove(p.getUniqueId());
        if (running) {
            p.getInventory().clear();
            p.setGameMode(GameMode.SURVIVAL);
            Location lobby = getConfig().getLocation("lobby");
            if (lobby != null) p.teleport(lobby);
            checkWin();
        }
        if (!running && countdown != null && players.size() < getConfig().getInt("joueurs-minimum")) {
            cancelCountdown();
            broadcast("Pas assez de joueurs, compte à rebours annulé.");
        }
    }

    private static void resetName(Player p) {
        p.displayName(null);
        p.playerListName(null);
        Team colored = Bukkit.getScoreboardManager().getMainScoreboard().getEntryTeam(p.getName());
        if (colored != null && colored.getName().startsWith("bw_")) colored.removeEntry(p.getName());
    }

    private void startCountdown() {
        int[] left = {getConfig().getInt("compte-a-rebours")};
        countdown = Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (left[0] <= 0) start();
            else { secondsLeft = left[0]; broadcast("Début dans " + left[0]-- + " s"); }
        }, 0L, 20L);
    }

    private void cancelCountdown() {
        if (countdown != null) countdown.cancel();
        countdown = null;
        secondsLeft = 0;
    }

    private boolean bedMissing(String team) {
        Location l = getConfig().getLocation("lits." + team);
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
        startedAt = System.currentTimeMillis();
        running = true;
        players.forEach((id, team) -> {
            Player p = Bukkit.getPlayer(id);
            if (p == null) return;
            p.teleport(getConfig().getLocation("spawns." + TEAMS[team]));
            p.setGameMode(GameMode.SURVIVAL);
            p.setHealth(20);
            p.setFoodLevel(20);
            giveKit(p, team);
        });
        for (Location l : locations("boutiques"))
            villagers.add(l.getWorld().spawn(l, Villager.class, v -> {
                v.setAI(false);
                v.setInvulnerable(true);
                v.setSilent(true);
                v.setPersistent(false);
                v.addScoreboardTag("bwshop");
                v.customName(Component.text("Boutique"));
                v.setCustomNameVisible(true);
            }));
        createSidebar();
        spawnHolograms();
        for (Location l : locations("ameliorations"))
            villagers.add(l.getWorld().spawn(l, Villager.class, v -> {
                v.setAI(false);
                v.setInvulnerable(true);
                v.setSilent(true);
                v.setPersistent(false);
                v.addScoreboardTag("bwupgrade");
                v.customName(Component.text("Améliorations", NamedTextColor.LIGHT_PURPLE));
                v.setCustomNameVisible(true);
            }));
        startGenerators();
        broadcast("La partie commence !");
        timeLimit = Bukkit.getScheduler().runTaskLater(this, () -> {
            broadcast("Temps écoulé : égalité !");
            stop();
        }, duration() * 20L);
    }

    private void stop() {
        boolean played = startedAt > 0;
        cancelCountdown();
        cancelTimeLimit();
        restoreMap();
        running = false;
        startedAt = 0;
        Location lobby = getConfig().getLocation("lobby");
        players.keySet().forEach(id -> {
            Player p = Bukkit.getPlayer(id);
            if (p == null) return;
            resetName(p);
            p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
            if (played) p.getInventory().clear();
            p.setGameMode(GameMode.SURVIVAL);
            if (lobby != null) p.teleport(lobby);
            say(p, "Partie terminée.");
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
        if (!running || team == null) return;
        if (!(b.getBlockData() instanceof Bed bed)) {
            // seuls les blocs posés pendant la partie sont cassables
            if (!placed.remove(b)) e.setCancelled(true);
            return;
        }
        for (int i = 0; i < TEAMS.length; i++) {
            Location l = getConfig().getLocation("lits." + TEAMS[i]);
            // un lit occupe 2 blocs voisins
            if (l == null || l.getWorld() != b.getWorld() || l.distanceSquared(b.getLocation()) > 1) continue;
            if (i == team) { e.setCancelled(true); say(e.getPlayer(), "C'est ton lit !"); return; }
            e.setDropItems(false);
            Block other = b.getRelative(bed.getPart() == Bed.Part.FOOT ? bed.getFacing() : bed.getFacing().getOppositeFace());
            savedBeds.add(b.getState());
            savedBeds.add(other.getState());
            brokenBeds.add(i);
            broadcast("Le lit " + TEAMS[i] + " a été détruit par " + e.getPlayer().getName() + " !");
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player dead = e.getEntity();
        Integer team = players.get(dead.getUniqueId());
        if (!running || team == null) return;
        // on ne lâche que les ressources, pas l'équipement
        e.getDrops().removeIf(item -> !Arrays.asList(GEN_ITEMS).contains(item.getType()));
        Player killer = dead.getKiller();
        if (killer != null && killer != dead && players.containsKey(killer.getUniqueId()))
            kills.merge(killer.getUniqueId(), 1, Integer::sum);
        if (brokenBeds.contains(team)) {
            out.add(dead.getUniqueId());
            broadcast(dead.getName() + " est éliminé !");
            checkWin();
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Integer team = players.get(p.getUniqueId());
        if (startedAt == 0 || team == null) return; // vaut aussi pendant la fin de partie
        boolean dead = out.contains(p.getUniqueId());
        Location l = getConfig().getLocation(dead ? "lobby" : "spawns." + TEAMS[team]);
        if (l != null) e.setRespawnLocation(l);
        long game = startedAt;
        Bukkit.getScheduler().runTask(this, () -> {
            if (startedAt != game) return;
            p.setGameMode(GameMode.SPECTATOR);
            if (dead || !running) return;
            say(p, "Réapparition dans 5 s");
            Bukkit.getScheduler().runTaskLater(this, () -> {
                if (startedAt != game || !running || !players.containsKey(p.getUniqueId())) return;
                p.teleport(getConfig().getLocation("spawns." + TEAMS[team]));
                p.setGameMode(GameMode.SURVIVAL);
                giveKit(p, team);
            }, 100L);
        });
    }

    @SuppressWarnings("unchecked")
    private List<Location> locations(String path) {
        return new ArrayList<>((List<Location>) getConfig().getList(path, new ArrayList<Location>()));
    }

    private void add(Player p, String path) {
        List<Location> list = locations(path);
        list.add(p.getLocation());
        getConfig().set(path, list);
        saveConfig();
        say(p, "Ajouté (" + list.size() + ").");
    }

    private void startGenerators() {
        int[] second = {0};
        generators = Bukkit.getScheduler().runTaskTimer(this, () -> {
            second[0]++;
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
                    int amount = i < 2 ? 1 + upgrades[teamOf(l)][Upgrades.FORGE] : 1;
                    if (lying < GEN_MAX[i]) l.getWorld().dropItem(l, new ItemStack(type, amount)).setVelocity(new Vector());
                }
            }
        }, 20L, 20L);
    }

    private static int level(int second) { return 1 + Math.min(2, second / 300); }

    private static int interval(int gen, int second) {
        if (gen == 2) return DIAMOND_SECONDS[level(second) - 1];
        return gen == 3 ? EMERALD_SECONDS[level(second) - 1] : GEN_SECONDS[gen];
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
                title = title.append(Component.text(" - Niveau " + "I".repeat(level(second)), NamedTextColor.YELLOW));
            h.text().text(title.appendNewline()
                    .append(Component.text("Dans " + (every - second % every) + " s", NamedTextColor.GREEN))
                    .appendNewline()
                    .append(Component.text("Toutes les " + every + " s", NamedTextColor.GRAY)));
        }
    }

    private void giveKit(Player p, int team) {
        p.getInventory().clear();
        p.getInventory().addItem(new ItemStack(Material.WOODEN_SWORD));
        Material[] armor = {Material.LEATHER_BOOTS, Material.LEATHER_LEGGINGS, Material.LEATHER_CHESTPLATE, Material.LEATHER_HELMET};
        ItemStack[] pieces = new ItemStack[armor.length];
        for (int i = 0; i < armor.length; i++) {
            pieces[i] = new ItemStack(armor[i]);
            LeatherArmorMeta meta = (LeatherArmorMeta) pieces[i].getItemMeta();
            meta.setColor(LEATHER[team]);
            pieces[i].setItemMeta(meta);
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
                item.addEnchantment(Enchantment.PROTECTION, 1);
        }
    }

    /** Équipe dont le spawn est le plus proche : à qui appartient un générateur. */
    private int teamOf(Location l) {
        int best = 0;
        double distance = Double.MAX_VALUE;
        for (int i = 0; i < TEAMS.length; i++) {
            Location spawn = getConfig().getLocation("spawns." + TEAMS[i]);
            if (spawn == null || spawn.getWorld() != l.getWorld() || spawn.distanceSquared(l) >= distance) continue;
            best = i;
            distance = spawn.distanceSquared(l);
        }
        return best;
    }

    private void checkTraps() {
        for (int i = 0; i < TEAMS.length; i++) {
            Location bed = getConfig().getLocation("lits." + TEAMS[i]);
            if (upgrades[i][Upgrades.TRAP] == 0 || bed == null) continue;
            for (Map.Entry<UUID, Integer> entry : players.entrySet()) {
                Player enemy = Bukkit.getPlayer(entry.getKey());
                if (entry.getValue() == i || enemy == null || enemy.getGameMode() != GameMode.SURVIVAL
                        || enemy.getWorld() != bed.getWorld() || enemy.getLocation().distanceSquared(bed) > 49) continue;
                enemy.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 160, 0));
                enemy.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 160, 1));
                upgrades[i][Upgrades.TRAP] = 0;
                tellTeam(i, "Piège déclenché : un ennemi est dans votre base !");
                break;
            }
        }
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
        if (running && team != null) e.getPlayer().openInventory(new Upgrades(upgrades[team]).getInventory());
    }

    @EventHandler
    public void onUpgradeClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Upgrades menu)) return;
        e.setCancelled(true);
        Integer team = players.get(e.getWhoClicked().getUniqueId());
        if (!running || team == null || !(e.getWhoClicked() instanceof Player p)) return;
        String bought = menu.buy(p, e.getRawSlot(), upgrades[team]);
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
        if (running && players.containsKey(e.getPlayer().getUniqueId())) e.getPlayer().openInventory(new Shop(e.getPlayer()).getInventory());
    }

    @EventHandler
    public void onShopClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Shop shop)) return;
        e.setCancelled(true);
        Integer team = players.get(e.getWhoClicked().getUniqueId());
        if (running && team != null && e.getWhoClicked() instanceof Player p) {
            shop.buy(p, e.getRawSlot(), WOOLS[team]);
            enchant(p, team);
        }
    }

    @EventHandler
    public void onShopDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Shop) e.setCancelled(true);
    }

    private void createSidebar() {
        sidebar = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective o = sidebar.registerNewObjective("bw", Criteria.DUMMY, Component.text("BedWars", NamedTextColor.GOLD));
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
        for (int i = 0; i < TEAMS.length; i++) {
            int team = i;
            long alive = players.entrySet().stream().filter(x -> x.getValue() == team && !out.contains(x.getKey())).count();
            String state = alive == 0 ? "éliminée" : (brokenBeds.contains(i) ? "✘ lit" : "✔ lit") + " (" + alive + ")";
            Score line = o.getScore("ligne" + i);
            line.setScore(TEAMS.length - i);
            line.customName(Component.text(TEAMS[i] + " : ", COLORS[i]).append(Component.text(state, NamedTextColor.WHITE)));
        }
    }

    private Set<Integer> aliveTeams() {
        Set<Integer> alive = new HashSet<>();
        players.forEach((id, team) -> { if (!out.contains(id)) alive.add(team); });
        return alive;
    }

    private void checkWin() {
        Set<Integer> alive = aliveTeams();
        if (alive.size() > 1) return;
        alive.forEach(t -> broadcast("L'équipe " + TEAMS[t] + " gagne !"));
        // un tick plus tard : le joueur mort doit d'abord réapparaître
        running = false;
        cancelTimeLimit();
        Bukkit.getScheduler().runTaskLater(this, this::stop, 100L);
    }

    private long duration() { return getConfig().getInt("duree-minutes", 20) * 60L; }

    private void cancelTimeLimit() {
        if (timeLimit != null) timeLimit.cancel();
        timeLimit = null;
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
            case "max" -> String.valueOf(TEAMS.length * getConfig().getInt("joueurs-par-equipe"));
            case "equipecouleur" -> {
                Integer t = players.get(id);
                if (t == null) yield "-";
                String hex = COLORS[t].asHexString();
                yield "<" + hex + ">" + TEAMS[t] + "</" + hex + ">";
            }
            case "equipe" -> players.containsKey(id) ? TEAMS[players.get(id)] : "-";
            default -> null;
        };
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { leave(e.getPlayer()); }

    private void save(Player p, String path) {
        getConfig().set(path, p.getLocation());
        saveConfig();
        say(p, "Position enregistrée : " + path);
    }

    private void broadcast(String msg) {
        players.keySet().forEach(id -> { Player p = Bukkit.getPlayer(id); if (p != null) say(p, msg); });
    }

    private static void say(CommandSender to, String msg) { to.sendMessage(Component.text("[BedWars] " + msg)); }
}
