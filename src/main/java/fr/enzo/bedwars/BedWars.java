package fr.enzo.bedwars;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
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
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

public final class BedWars extends JavaPlugin implements Listener {
    private static final String[] TEAMS = {"rouge", "bleu", "vert", "jaune"};
    // Concurrent : les placeholders peuvent être lus hors du thread principal.
    private static final NamedTextColor[] COLORS = {NamedTextColor.RED, NamedTextColor.BLUE, NamedTextColor.GREEN, NamedTextColor.YELLOW};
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
                say(p, "/bw start : lancer la partie");
                say(p, "/bw stop : arrêter la partie");
            }
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        boolean admin = sub.equals("setlobby") || sub.equals("setspawn") || sub.equals("setbed") || sub.equals("start") || sub.equals("stop");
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
            options = admin ? List.of("join", "leave", "setlobby", "setspawn", "setbed", "start", "stop") : List.of("join", "leave");
        else if (args.length == 2 && admin && (args[0].equalsIgnoreCase("setspawn") || args[0].equalsIgnoreCase("setbed")))
            options = List.of(TEAMS);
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
        colored.addEntry(p.getName());
        p.teleport(lobby);
        broadcast(p.getName() + " rejoint l'équipe " + TEAMS[team]);
        if (countdown == null && players.size() >= getConfig().getInt("joueurs-minimum")) startCountdown();
    }

    private void leave(Player p) {
        if (players.remove(p.getUniqueId()) == null) return;
        resetName(p);
        say(p, "Tu as quitté la partie.");
        out.remove(p.getUniqueId());
        kills.remove(p.getUniqueId());
        if (running) {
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
        startedAt = System.currentTimeMillis();
        running = true;
        players.forEach((id, team) -> {
            Player p = Bukkit.getPlayer(id);
            if (p == null) return;
            p.teleport(getConfig().getLocation("spawns." + TEAMS[team]));
            p.setGameMode(GameMode.SURVIVAL);
        });
        broadcast("La partie commence !");
        timeLimit = Bukkit.getScheduler().runTaskLater(this, () -> {
            broadcast("Temps écoulé : égalité !");
            stop();
        }, duration() * 20L);
    }

    private void stop() {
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
        if (dead) Bukkit.getScheduler().runTask(this, () -> p.setGameMode(GameMode.SPECTATOR));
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
