package com.example.challengewheel;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.*;

public class ChallengeWheelPlugin extends JavaPlugin implements Listener {

    private final Set<UUID> frozenPlayers = new HashSet<>();
    private final Map<UUID, String> activeChallenge = new HashMap<>();
    private final List<String> challengePool = new ArrayList<>();
    private final Set<Location> wheelBlocks = new HashSet<>();
    private final Random random = new Random();

    // الباركور (50 غرفة أبواب)
    private final Map<String, Location> parkourRooms = new LinkedHashMap<>();
    private final Map<UUID, Location> returnLocations = new HashMap<>();
    private final Set<Location> parkourFinishBlocks = new HashSet<>();

    // MLG
    private final Map<UUID, Location> mlgReturnLocations = new HashMap<>();
    private final Set<UUID> activeMlgPlayers = new HashSet<>();

    // الأورات (عرض شكل الأور فقط بدون تنقيب)
    private final Map<UUID, Location> oreReturnLocations = new HashMap<>();
    private final Map<UUID, Entity> orePreviewDisplays = new HashMap<>();

    private record OreSpec(String label, Material oreBlock, Material pickaxe) {}

    private static final Map<String, OreSpec> ORE_SPECS = Map.of(
            "أور فحم", new OreSpec("اجمع أور الفحم", Material.COAL_ORE, Material.WOODEN_PICKAXE),
            "أور حديد", new OreSpec("اجمع أور الحديد", Material.IRON_ORE, Material.STONE_PICKAXE),
            "أور نحاس", new OreSpec("اجمع أور النحاس", Material.COPPER_ORE, Material.STONE_PICKAXE),
            "أور ذهب", new OreSpec("اجمع أور الذهب", Material.GOLD_ORE, Material.IRON_PICKAXE),
            "أور لازولي", new OreSpec("اجمع أور اللازولي", Material.LAPIS_ORE, Material.STONE_PICKAXE),
            "أور ريدستون", new OreSpec("اجمع أور الريدستون", Material.REDSTONE_ORE, Material.IRON_PICKAXE),
            "أور دايموند", new OreSpec("اجمع أور الدايموند", Material.DIAMOND_ORE, Material.IRON_PICKAXE),
            "أور إميرالد", new OreSpec("اجمع أور الإميرالد", Material.EMERALD_ORE, Material.IRON_PICKAXE),
            "أنتشنت ديبريز", new OreSpec("اجمع Ancient Debris", Material.ANCIENT_DEBRIS, Material.DIAMOND_PICKAXE)
    );

    private static final int CHALLENGE_SECONDS = 300;
    private BossBar timerBar;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadChallenges();
        Bukkit.getPluginManager().registerEvents(this, this);

        timerBar = BossBar.bossBar(
                Component.text("05:00", NamedTextColor.YELLOW),
                1.0f,
                BossBar.Color.YELLOW,
                BossBar.Overlay.PROGRESS
        );
    }

    private void loadChallenges() {
        challengePool.clear();
        challengePool.addAll(getConfig().getStringList("challenges"));
        Collections.shuffle(challengePool, random);
    }

    private String nextRandomChallenge() {
        if (challengePool.isEmpty()) loadChallenges();
        return challengePool.remove(0);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player player)) return true;

        switch (cmd.getName().toLowerCase()) {
            case "wheelsetup" -> {
                buildSkyHub(player.getLocation());
                buildParkourHall(player.getLocation().clone().add(0, -10, 45));
                player.sendMessage(Component.text("تم بناء الجزيرة السحابية (عجلة + بركة + أشجار) وقاعة الـ 50 باب!", NamedTextColor.GREEN));
                return true;
            }
            case "wheeltest" -> {
                spinWheelFor(player);
                return true;
            }
            case "parkourdone" -> {
                finishParkourChallenge(player);
                return true;
            }
            case "mlgdone" -> {
                finishMlgChallenge(player);
                return true;
            }
            case "oredone" -> {
                finishOreChallenge(player);
                return true;
            }
        }
        return false;
    }

    // --- 1) بناء الجزيرة السحابية المعتمدة (بدون نافورة، بدون قروي، بركة + أشجار + عجلة) ---
    private void buildSkyHub(Location origin) {
        World w = origin.getWorld();
        if (w == null) return;
        wheelBlocks.clear();

        Location center = origin.clone().add(0, 0, 12);

        for (int x = -18; x <= 18; x++) {
            for (int z = -12; z <= 12; z++) {
                double dist = Math.sqrt((x * x) / 1.3 + z * z);
                if (dist <= 13.5) {
                    boolean isPath = (z >= -2 && z <= 2 && x <= 4 && x >= -14);
                    w.getBlockAt(center.clone().add(x, -1, z))
                            .setType(isPath ? Material.STONE_BRICKS : Material.GRASS_BLOCK);
                    for (int y = 0; y <= 14; y++) {
                        w.getBlockAt(center.clone().add(x, y, z)).setType(Material.AIR);
                    }
                }
            }
        }

        for (int x = -4; x <= 4; x++) {
            for (int z = -3; z <= 3; z++) {
                double d = Math.sqrt(x * x + (z * z) * 1.4);
                if (d <= 3.6) {
                    w.getBlockAt(center.clone().add(x + 2, -1, z + 3)).setType(Material.WATER);
                } else if (d <= 4.6) {
                    w.getBlockAt(center.clone().add(x + 2, 0, z + 3)).setType(Material.COBBLESTONE);
                }
            }
        }

        plantTree(w, center.clone().add(8, 0, 6));
        plantTree(w, center.clone().add(10, 0, -4));
        plantTree(w, center.clone().add(-6, 0, 8));
        plantTree(w, center.clone().add(-2, 0, -8));

        Location wheelOrigin = center.clone().add(-12, 1, -1);
        Material[] colors = {
                Material.RED_WOOL, Material.ORANGE_WOOL, Material.YELLOW_WOOL,
                Material.LIME_WOOL, Material.LIGHT_BLUE_WOOL, Material.PURPLE_WOOL
        };

        for (int dx = -4; dx <= 4; dx++) {
            for (int dy = 0; dy <= 8; dy++) {
                double dist = Math.sqrt(dx * dx + (dy - 4) * (dy - 4));
                if (dist <= 4.2) {
                    Location bLoc = wheelOrigin.clone().add(dx, dy, 0);
                    Material mat = (dx == 0 && dy == 4)
                            ? Material.GLOWSTONE
                            : colors[Math.abs(dx * 3 + dy) % colors.length];
                    w.getBlockAt(bLoc).setType(mat);
                    wheelBlocks.add(bLoc.getBlock().getLocation());
                }
            }
        }
    }

    private void plantTree(World w, Location base) {
        for (int y = 0; y < 4; y++) {
            w.getBlockAt(base.clone().add(0, y, 0)).setType(Material.OAK_LOG);
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = 3; dy <= 5; dy++) {
                    if (Math.abs(dx) + Math.abs(dz) <= (dy == 5 ? 1 : 3)) {
                        w.getBlockAt(base.clone().add(dx, dy, dz)).setType(Material.OAK_LEAVES);
                    }
                }
            }
        }
    }

    // --- 2) قاعة الأبواب للباركور (50 غرفة) ---
    private void buildParkourHall(Location origin) {
        World w = origin.getWorld();
        if (w == null) return;
        parkourRooms.clear();
        parkourFinishBlocks.clear();

        List<String> stages = getConfig().getStringList("challenges").stream()
                .filter(c -> !c.toUpperCase().contains("MLG") && !ORE_SPECS.containsKey(c))
                .toList();

        int spacing = 5;
        int hallLength = (stages.size() / 2) * spacing + 4;

        for (int z = 0; z <= hallLength; z++) {
            for (int x = -3; x <= 3; x++) {
                w.getBlockAt(origin.clone().add(x, -1, z)).setType(Material.STONE_BRICKS);
                for (int y = 0; y <= 4; y++) {
                    w.getBlockAt(origin.clone().add(x, y, z)).setType(Material.AIR);
                }
            }
            for (int y = 0; y <= 2; y++) {
                w.getBlockAt(origin.clone().add(-3, y, z)).setType(Material.SPRUCE_PLANKS);
                w.getBlockAt(origin.clone().add(3, y, z)).setType(Material.SPRUCE_PLANKS);
            }
        }

        for (int i = 0; i < stages.size(); i++) {
            boolean rightSide = (i % 2 == 0);
            int row = i / 2;
            int doorZ = row * spacing + 3;
            int sideDir = rightSide ? 1 : -1;

            Location doorBase = origin.clone().add(sideDir * 3, 0, doorZ);
            w.getBlockAt(doorBase).setType(Material.OAK_DOOR);

            Location roomStart = origin.clone().add(sideDir * 6, 0, doorZ);
            buildRoomBox(w, roomStart, sideDir, stages.get(i));
            parkourRooms.put(stages.get(i), roomStart);
        }
    }

    private void buildRoomBox(World w, Location start, int sideDir, String name) {
        int length = name.contains("Ice") || name.contains("Dolphin") ? 26 : 16;
        int width = 5;

        for (int l = 0; l < length; l++) {
            for (int zw = -width / 2; zw <= width / 2; zw++) {
                Location floor = start.clone().add(sideDir * l, -1, zw);
                w.getBlockAt(floor).setType(Material.POLISHED_ANDESITE);
                for (int y = 0; y <= 5; y++) {
                    w.getBlockAt(floor.clone().add(0, y + 1, 0)).setType(Material.AIR);
                }
                if (Math.abs(zw) == width / 2) {
                    for (int y = 0; y <= 4; y++) {
                        w.getBlockAt(floor.clone().add(0, y + 1, 0)).setType(Material.GRAY_CONCRETE);
                    }
                }
            }
        }

        Location finishLoc = start.clone().add(sideDir * (length - 2), 0, 0);
        w.getBlockAt(finishLoc).setType(Material.EMERALD_BLOCK);
        parkourFinishBlocks.add(finishLoc.getBlock().getLocation());

        if (name.contains("Slime")) {
            for (int i = 0; i < 6; i++) w.getBlockAt(start.clone().add(sideDir * (2 + i * 2), 0, 0)).setType(Material.SLIME_BLOCK);
        } else if (name.contains("Packed Ice")) {
            for (int i = 0; i < 22; i++) w.getBlockAt(start.clone().add(sideDir * (1 + i), -1, 0)).setType(Material.PACKED_ICE);
        } else if (name.contains("End Rods")) {
            for (int i = 0; i < 4; i++) w.getBlockAt(start.clone().add(sideDir * (2 + i * 2), 0, 0)).setType(Material.END_ROD);
        } else if (name.contains("Anvils")) {
            for (int i = 0; i < 3; i++) w.getBlockAt(start.clone().add(sideDir * (2 + i * 3), 0, 0)).setType(Material.ANVIL);
        } else if (name.contains("Honey")) {
            for (int i = 0; i < 8; i++) w.getBlockAt(start.clone().add(sideDir * (2 + i), 0, 0)).setType(Material.HONEY_BLOCK);
        } else if (name.contains("Dripleaf")) {
            w.getBlockAt(start.clone().add(sideDir * 3, 0, 0)).setType(Material.BIG_DRIPLEAF);
            w.getBlockAt(start.clone().add(sideDir * 6, 0, 0)).setType(Material.BIG_DRIPLEAF);
        } else if (name.contains("Soul Sand")) {
            for (int i = 0; i < 3; i++) w.getBlockAt(start.clone().add(sideDir * (2 + i * 3), 0, 0)).setType(Material.SOUL_SAND);
        }
    }

    // --- 3) تدوير العجلة وتوجيه التحدي ---
    private void spinWheelFor(Player player) {
        frozenPlayers.add(player.getUniqueId());
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.4f);

        new BukkitRunnable() {
            int ticks = 0;
            final String picked = nextRandomChallenge();

            @Override
            public void run() {
                if (!player.isOnline()) {
                    frozenPlayers.remove(player.getUniqueId());
                    cancel();
                    return;
                }
                if (ticks < 30) {
                    String preview = challengePool.isEmpty() ? picked : challengePool.get(ticks % challengePool.size());
                    player.showTitle(Title.title(
                            Component.text("🎡 تدور العجلة...", NamedTextColor.YELLOW),
                            Component.text(preview, NamedTextColor.AQUA),
                            Title.Times.times(Duration.ZERO, Duration.ofMillis(250), Duration.ZERO)
                    ));
                    player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.0f + (ticks * 0.02f));
                    ticks += 3;
                } else {
                    frozenPlayers.remove(player.getUniqueId());
                    activeChallenge.put(player.getUniqueId(), picked);
                    player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);

                    if (picked.toUpperCase().contains("MLG")) {
                        startMlgChallenge(player, picked);
                    } else if (ORE_SPECS.containsKey(picked)) {
                        startOreChallenge(player, picked);
                    } else {
                        startParkourChallenge(player, picked);
                    }
                    startChallengeTimer(player);
                    cancel();
                }
            }
        }.runTaskTimer(this, 0L, 3L);
    }

    private void startParkourChallenge(Player player, String challenge) {
        Location room = parkourRooms.get(challenge);
        if (room == null) return;
        returnLocations.putIfAbsent(player.getUniqueId(), player.getLocation().clone());
        player.teleport(room.clone().add(0.5, 1.0, 0.5));
        player.sendMessage(Component.text("باركور: " + challenge + " | المس البلوكة الخضراء أو اكتب /parkourdone للرجوع.", NamedTextColor.AQUA));
    }

    private void finishParkourChallenge(Player player) {
        activeChallenge.remove(player.getUniqueId());
        player.hideBossBar(timerBar);
        Location ret = returnLocations.remove(player.getUniqueId());
        if (ret != null) {
            player.teleport(ret);
            player.playSound(ret, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.2f);
        }
    }

    private void startMlgChallenge(Player player, String challenge) {
        mlgReturnLocations.putIfAbsent(player.getUniqueId(), player.getLocation().clone());
        activeMlgPlayers.add(player.getUniqueId());

        ItemStack tool = new ItemStack(Material.WATER_BUCKET);
        if (challenge.contains("سلم")) tool = new ItemStack(Material.LADDER, 4);
        else if (challenge.contains("قارب")) tool = new ItemStack(Material.OAK_BOAT);
        else if (challenge.contains("قش")) tool = new ItemStack(Material.HAY_BLOCK);
        else if (challenge.contains("سلايم")) tool = new ItemStack(Material.SLIME_BLOCK);
        else if (challenge.contains("ثلج")) tool = new ItemStack(Material.POWDER_SNOW_BUCKET);
        else if (challenge.contains("عسل")) tool = new ItemStack(Material.HONEY_BLOCK);
        else if (challenge.contains("لؤلؤة")) tool = new ItemStack(Material.ENDER_PEARL);

        player.getInventory().setItemInMainHand(tool);
        Location launch = player.getLocation().clone().add(0.5, 50.0, 0.5);
        player.teleport(launch);
        player.sendMessage(Component.text("MLG: " + challenge + " | اكتب /mlgdone بعد الهبوط للرجوع.", NamedTextColor.AQUA));
    }

    private void finishMlgChallenge(Player player) {
        activeMlgPlayers.remove(player.getUniqueId());
        activeChallenge.remove(player.getUniqueId());
        player.hideBossBar(timerBar);
        Location ret = mlgReturnLocations.remove(player.getUniqueId());
        if (ret != null) {
            player.setFallDistance(0f);
            player.teleport(ret);
            player.playSound(ret, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.2f);
        }
    }

    private void startOreChallenge(Player player, String challenge) {
        OreSpec spec = ORE_SPECS.get(challenge);
        if (spec == null) return;
        oreReturnLocations.putIfAbsent(player.getUniqueId(), player.getLocation().clone());
        removeOrePreview(player);

        Location previewLoc = player.getLocation().add(player.getLocation().getDirection().normalize().multiply(2.5)).add(0, 1.3, 0);
        ItemDisplay display = player.getWorld().spawn(previewLoc, ItemDisplay.class, d -> {
            d.setItemStack(new ItemStack(spec.oreBlock()));
            d.setBillboard(Display.Billboard.CENTER);
            d.setTransformation(new Transformation(
                    new Vector3f(0, 0, 0),
                    new AxisAngle4f(0, 0, 0, 1),
                    new Vector3f(0.9f, 0.9f, 0.9f),
                    new AxisAngle4f(0, 0, 0, 1)
            ));
        });
        orePreviewDisplays.put(player.getUniqueId(), display);
        player.getInventory().addItem(new ItemStack(spec.pickaxe()));

        player.showTitle(Title.title(
                Component.text(spec.label(), NamedTextColor.GOLD),
                Component.text("اجمع الأور بنفسك ثم اكتب /oredone", NamedTextColor.AQUA),
                Title.Times.times(Duration.ofMillis(100), Duration.ofSeconds(3), Duration.ofMillis(300))
        ));
    }

    private void finishOreChallenge(Player player) {
        removeOrePreview(player);
        activeChallenge.remove(player.getUniqueId());
        player.hideBossBar(timerBar);
        Location ret = oreReturnLocations.remove(player.getUniqueId());
        if (ret != null) {
            player.teleport(ret);
            player.playSound(ret, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.2f);
        }
    }

    private void removeOrePreview(Player player) {
        Entity old = orePreviewDisplays.remove(player.getUniqueId());
        if (old != null && old.isValid()) old.remove();
    }

    private void startChallengeTimer(Player player) {
        player.showBossBar(timerBar);
        new BukkitRunnable() {
            int left = CHALLENGE_SECONDS;

            @Override
            public void run() {
                if (!player.isOnline() || !activeChallenge.containsKey(player.getUniqueId())) {
                    player.hideBossBar(timerBar);
                    cancel();
                    return;
                }
                left--;
                timerBar.name(Component.text(String.format("%02d:%02d", left / 60, left % 60), NamedTextColor.YELLOW));
                timerBar.progress(Math.max(0f, Math.min(1f, (float) left / CHALLENGE_SECONDS)));
                if (left <= 0) {
                    activeChallenge.remove(player.getUniqueId());
                    player.hideBossBar(timerBar);
                    player.sendMessage(Component.text("انتهى وقت التحدي!", NamedTextColor.RED));
                    cancel();
                }
            }
        }.runTaskTimer(this, 20L, 20L);
    }

    @EventHandler
    public void onInteractWheel(PlayerInteractEvent e) {
        if (e.getClickedBlock() == null) return;
        if (wheelBlocks.contains(e.getClickedBlock().getLocation()) && e.getAction().isRightClick()) {
            e.setCancelled(true);
            spinWheelFor(e.getPlayer());
        }
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (frozenPlayers.contains(p.getUniqueId()) && !e.getFrom().toVector().equals(e.getTo().toVector())) {
            e.setTo(e.getFrom());
            return;
        }
        Location under = p.getLocation().clone().add(0, -1, 0).getBlock().getLocation();
        if (activeChallenge.containsKey(p.getUniqueId()) && parkourFinishBlocks.contains(under)) {
            finishParkourChallenge(p);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        e.getPlayer().setScoreboard(Bukkit.getScoreboardManager().getNewScoreboard());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        removeOrePreview(e.getPlayer());
    }
}
