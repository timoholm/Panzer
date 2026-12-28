package dev.timoholm.panzer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Egg;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Horse;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import net.kyori.adventure.text.Component;

/**
 * Panzer: ein serverseitiges Fahrzeug mit Kanone.
 *
 * Der Panzer ist intern ein gezähmtes, gesatteltes Pferd (damit WASD im Browser-Client
 * ohne Client-Mod funktioniert). Geschossen wird mit einem Gegenstand in der Hand.
 */
public final class PanzerPlugin extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {

    private static final int DEFAULT_AMMO = 5;
    private static final int DEFAULT_RELOAD_SECONDS = 10;

    private NamespacedKey tankKey;
    private NamespacedKey shellKey;

    private Material fireItem;
    private int ammoMax;
    private long reloadMillis;
    private long cooldownMillis;
    private float explosionPower;
    private boolean breakBlocks;
    private boolean selfDamage;
    private double tankHealth;
    private double tankSpeed;
    private double shellSpeed;
    private long shellTimeoutMillis;
    private boolean debug;

    private boolean visuals;
    private boolean hideHorse;
    private boolean turretFollowsLook;
    private BlockData hullBlock;
    private BlockData trackBlock;
    private BlockData turretBlock;
    private BlockData barrelBlock;

    private final Map<UUID, TankState> tanks = new HashMap<>();
    private final Set<UUID> explosionImmunity = new HashSet<>();

    private static final class TankState {
        UUID owner;
        int ammo;
        long lastShot;
        long reloadEnd;
        Location lastVisualLocation;
        float lastAimYaw;
        final List<Entity> visuals = new ArrayList<>();
        List<Part> parts = new ArrayList<>();
    }

    @Override
    public void onEnable() {
        tankKey = new NamespacedKey(this, "panzer");
        shellKey = new NamespacedKey(this, "panzer_shell");
        saveDefaultConfig();
        loadSettings();

        getServer().getPluginManager().registerEvents(this, this);

        PluginCommand command = getCommand("panzer");
        if (command != null) {
            command.setExecutor(this);
            command.setTabCompleter(this);
        }

        getServer().getScheduler().runTaskTimer(this, this::updateHud, 20L, 10L);
        getServer().getScheduler().runTaskTimer(this, this::updateVisuals, 1L, 1L);
        getLogger().info("Panzer ist aktiv. Munition: " + ammoMax + ", Explosion: " + explosionPower
                + (visuals ? ", Block-Modell: an" : ", Block-Modell: aus"));
    }

    @Override
    public void onDisable() {
        for (Map.Entry<UUID, TankState> entry : tanks.entrySet()) {
            for (Entity visual : entry.getValue().visuals) {
                if (visual.isValid()) {
                    visual.remove();
                }
            }
            Entity entity = Bukkit.getEntity(entry.getKey());
            if (entity != null) {
                entity.remove();
            }
        }
        tanks.clear();
        getLogger().info("Panzer wurde deaktiviert.");
    }

    private void loadSettings() {
        reloadConfig();
        FileConfiguration config = getConfig();

        Material configuredItem = Material.matchMaterial(config.getString("fire-item", "BLAZE_ROD"));
        fireItem = configuredItem == null ? Material.BLAZE_ROD : configuredItem;

        ammoMax = Math.max(1, config.getInt("ammo", DEFAULT_AMMO));
        reloadMillis = Math.max(1, config.getInt("reload-seconds", DEFAULT_RELOAD_SECONDS)) * 1000L;
        cooldownMillis = Math.max(0, config.getInt("cooldown-ticks", 20)) * 50L;

        explosionPower = (float) Math.min(4.0, Math.max(0.1, config.getDouble("explosion-power", 2.5)));
        breakBlocks = config.getBoolean("break-blocks", true);
        selfDamage = config.getBoolean("self-damage", false);

        tankHealth = Math.max(10, config.getDouble("tank-health", 60));
        tankSpeed = Math.max(0.05, config.getDouble("tank-speed", 0.2));
        shellSpeed = Math.max(0.5, config.getDouble("shell-speed", 2.0));
        shellTimeoutMillis = Math.max(1, config.getInt("shell-timeout-seconds", 6)) * 1000L;

        debug = config.getBoolean("debug", false);

        visuals = config.getBoolean("visuals", true);
        hideHorse = config.getBoolean("hide-horse", true);
        turretFollowsLook = config.getBoolean("turret-follows-look", true);
        hullBlock = blockData(config.getString("visual-blocks.hull", "LIGHT_GRAY_CONCRETE"), Material.LIGHT_GRAY_CONCRETE);
        trackBlock = blockData(config.getString("visual-blocks.track", "BLACK_CONCRETE"), Material.BLACK_CONCRETE);
        turretBlock = blockData(config.getString("visual-blocks.turret", "LIGHT_GRAY_CONCRETE"), Material.LIGHT_GRAY_CONCRETE);
        barrelBlock = blockData(config.getString("visual-blocks.barrel", "GRAY_CONCRETE"), Material.GRAY_CONCRETE);
    }

    private BlockData blockData(String name, Material fallback) {
        Material material = Material.matchMaterial(name == null ? "" : name);
        if (material == null || !material.isBlock()) {
            material = fallback;
        }
        return material.createBlockData();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("spawn")) {
            return spawnCommand(sender, args, true);
        }

        if (args[0].equalsIgnoreCase("place")) {
            return spawnCommand(sender, args, false);
        }

        if (args[0].equalsIgnoreCase("remove")) {
            return removeCommand(sender);
        }

        if (args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("panzer.admin")) {
                sender.sendMessage("§cKeine Berechtigung: §fpanzer.admin");
                return true;
            }
            loadSettings();
            sender.sendMessage("§aPanzer: Konfiguration neu geladen.");
            return true;
        }

        if (args[0].equalsIgnoreCase("info")) {
            sender.sendMessage("§6Panzer §7v" + getDescription().getVersion());
            sender.sendMessage("§7Munition: §f" + ammoMax + " §7Nachladen: §f" + (reloadMillis / 1000) + "s");
            sender.sendMessage("§7Explosion: §f" + explosionPower + " §7Blöcke zerstören: §f" + breakBlocks);
            sender.sendMessage("§7Schussauslöser: §f" + fireItem + " §7Leben: §f" + tankHealth);
            sender.sendMessage("§7Block-Modell: §f" + (visuals ? "an (" + modelParts().size() + " Bloecke)" : "aus")
                    + " §7Pferd versteckt: §f" + hideHorse);
            return true;
        }

        if (args[0].equalsIgnoreCase("selftest")) {
            if (!sender.hasPermission("panzer.admin")) {
                sender.sendMessage("§cKeine Berechtigung: §fpanzer.admin");
                return true;
            }
            return selfTest(sender);
        }

        sender.sendMessage("§7Benutzung: §f/" + label + " [spawn|place|remove|reload|info|selftest]");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new java.util.ArrayList<>();
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            for (String option : new String[] {"spawn", "place", "remove", "reload", "info", "selftest"}) {
                if (option.startsWith(prefix)) {
                    out.add(option);
                }
            }
        }
        return out;
    }

    private boolean spawnCommand(CommandSender sender, String[] args, boolean mount) {
        if (!sender.hasPermission("panzer.use")) {
            sender.sendMessage("§cKeine Berechtigung: §fpanzer.use");
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cAls Konsole bitte /panzer place <welt> <x> <y> <z> benutzen.");
            return true;
        }

        // Ein Spieler, ein Panzer: sonst stehen beim oeffnen mehrere Fahrzeuge herum.
        for (Map.Entry<UUID, TankState> entry : new HashMap<>(tanks).entrySet()) {
            if (entry.getValue().owner.equals(player.getUniqueId())) {
                deleteTank(entry.getKey(), entry.getValue());
            }
        }

        Horse tank = spawnTank(player.getUniqueId(), player.getLocation());
        if (tank == null) {
            sender.sendMessage("§cDer Panzer konnte hier nicht gesetzt werden.");
            return true;
        }

        if (mount) {
            tank.addPassenger(player);
            equipFireItem(player);
            player.sendMessage("§aPanzer gesetzt. §7WASD = fahren, Rechtsklick mit §f" + fireItem + "§7 = feuern.");
        } else {
            player.sendMessage("§aPanzer abgestellt.");
        }
        return true;
    }

    /**
     * Der Zünder muss in der Haupt Hand liegen, sonst feuert der Rechtsklick nicht.
     * Vorhandene Zünder werden aus dem Inventar nach vorn geholt, sonst wird einer
     * neu erzeugt. Was vorher in der Hand lag, geht dabei nicht verloren.
     */
    private void equipFireItem(Player player) {
        ItemStack held = player.getInventory().getItemInMainHand();
        List<Integer> slots = new ArrayList<>();
        ItemStack[] storage = player.getInventory().getStorageContents();
        for (int slot = 0; slot < storage.length; slot++) {
            if (storage[slot] != null && storage[slot].getType() == fireItem) {
                slots.add(slot);
            }
        }

        if (!slots.isEmpty()) {
            int slot = slots.get(0);
            ItemStack rod = storage[slot];
            if (slot == player.getInventory().getHeldItemSlot()) {
                return;
            }
            player.getInventory().setItem(slot, held.getType() == air() ? null : held);
            player.getInventory().setItemInMainHand(rod);
            return;
        }

        ItemStack item = new ItemStack(fireItem);
        var meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§6Zünder §7(Panzer-Kanone)");
            item.setItemMeta(meta);
        }
        if (held.getType() != air()) {
            player.getInventory().addItem(held);
        }
        player.getInventory().setItemInMainHand(item);
        player.sendMessage("§7Du hast einen §f" + fireItem + "§7 als Zünder erhalten.");
    }

    private Material air() {
        try {
            return Material.AIR;
        } catch (NullPointerException ex) {
            return Material.BARRIER;
        }
    }

    private boolean removeCommand(CommandSender sender) {
        UUID owner = sender instanceof Player player ? player.getUniqueId() : null;
        int removed = 0;
        for (Map.Entry<UUID, TankState> entry : new HashMap<>(tanks).entrySet()) {
            if (owner != null && !entry.getValue().owner.equals(owner)) {
                continue;
            }
            if (!sender.hasPermission("panzer.admin") && owner == null) {
                continue;
            }
            deleteTank(entry.getKey(), entry.getValue());
            removed++;
        }
        sender.sendMessage("§aPanzer entfernt: §f" + removed);
        return true;
    }

    /** Entfernt den Panzer und alle seine Display-Bloecke. */
    private void deleteTank(UUID tankId, TankState state) {
        if (state != null) {
            for (Entity visual : state.visuals) {
                if (visual.isValid()) {
                    visual.remove();
                }
            }
            state.visuals.clear();
        }
        Entity entity = Bukkit.getEntity(tankId);
        if (entity != null) {
            entity.remove();
        }
        tanks.remove(tankId);
    }

    private Horse spawnTank(UUID owner, Location location) {
        World world = location.getWorld();
        if (world == null) {
            return null;
        }

        Horse tank = world.spawn(location, Horse.class);
        tank.setAdult();
        tank.setAgeLock(true);
        tank.setTamed(true);
        tank.setColor(Horse.Color.GRAY);
        tank.setStyle(Horse.Style.NONE);
        tank.setJumpStrength(0.0);
        tank.setSilent(true);
        tank.setPersistent(true);
        tank.setCustomName("§6Panzer");
        tank.setCustomNameVisible(true);

        tank.getInventory().setSaddle(new ItemStack(Material.SADDLE));

        AttributeInstance health = attribute(tank, Attribute.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(tankHealth);
        }
        tank.setHealth(tankHealth);

        AttributeInstance speed = attribute(tank, Attribute.MOVEMENT_SPEED);
        if (speed != null) {
            speed.setBaseValue(tankSpeed);
        }

        tank.getPersistentDataContainer().set(tankKey, PersistentDataType.STRING, owner.toString());

        // Das Block-Modell verdeckt das Pferd — dann darf es nicht durchscheinen.
        if (visuals && hideHorse) {
            tank.setInvisible(true);
        }

        TankState state = new TankState();
        state.owner = owner;
        state.ammo = ammoMax;
        tanks.put(tank.getUniqueId(), state);

        if (debug) {
            getLogger().info("Panzer gesetzt bei " + location + " fuer " + owner);
        }
        return tank;
    }

    /**
     * Paper benennt die Attribute ohne das alte "GENERIC"-Praefix. Dieser Helfer laedt
     * den passenden Wert robust, egal wie die Konstante in der genutzten API heisst.
     */
    private AttributeInstance attribute(LivingEntity entity, Attribute attribute) {
        try {
            return entity.getAttribute(attribute);
        } catch (IllegalArgumentException | NullPointerException ex) {
            getLogger().warning("Attribut nicht verfuegbar: " + attribute + " (" + ex.getMessage() + ")");
            return null;
        }
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_AIR
                && event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        Player player = event.getPlayer();
        Entity vehicle = player.getVehicle();
        if (vehicle == null) {
            return;
        }

        TankState state = tanks.get(vehicle.getUniqueId());
        if (state == null || !state.owner.equals(player.getUniqueId())) {
            return;
        }

        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType() != fireItem) {
            return;
        }

        event.setCancelled(true);
        fire(player, vehicle, state);
    }

    private void fire(Player player, Entity vehicle, TankState state) {
        long now = System.currentTimeMillis();
        if (now - state.lastShot < cooldownMillis) {
            return;
        }

        if (state.ammo <= 0) {
            if (state.reloadEnd == 0) {
                state.reloadEnd = now + reloadMillis;
                player.sendMessage("§cPanzer: leer §7— Nachladen dauert §f" + (reloadMillis / 1000) + "s§7.");
            }
            updateHud();
            return;
        }

        state.lastShot = now;
        state.ammo--;
        if (state.ammo == 0) {
            state.reloadEnd = now + reloadMillis;
        }

        Egg shell = fireShell(vehicle);
        if (shell == null) {
            state.ammo++;
            return;
        }

        // Kanonenrohr-Rueckstoss
        Vector back = direction(vehicle).multiply(-0.25);
        vehicle.setVelocity(vehicle.getVelocity().add(back));

        World world = vehicle.getWorld();
        world.playSound(vehicle.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 1.4f, 0.4f);

        final UUID shellId = shell.getUniqueId();
        getServer().getScheduler().runTaskLater(this, () -> {
            Entity leftover = Bukkit.getEntity(shellId);
            if (leftover != null) {
                explode(leftover.getLocation(), vehicle);
                leftover.remove();
            }
        }, shellTimeoutMillis / 50L);

        if (debug) {
            getLogger().info("Schuss von " + player.getName() + ", Munition: " + state.ammo);
        }
        updateHud();
    }

    private Egg fireShell(Entity vehicle) {
        Vector direction = direction(vehicle);
        Aim aim = aimOf(vehicle);
        Location muzzle = new Location(aim.base.getWorld(),
                aim.pivotX + aim.turret.forwardX * BARREL_LENGTH,
                aim.pivotY + 0.02,
                aim.pivotZ + aim.turret.forwardZ * BARREL_LENGTH,
                aim.turret.yaw, 0.0f);

        Egg shell = vehicle.getWorld().spawn(muzzle, Egg.class);
        if (shell == null) {
            return null;
        }
        shell.setVelocity(direction.multiply(shellSpeed));
        shell.setShooter((ProjectileSource) vehicle);
        shell.setCustomNameVisible(false);
        shell.setVisualFire(false);
        shell.getPersistentDataContainer().set(shellKey, PersistentDataType.BYTE, (byte) 1);

        // Mundungsfeuer aus dem Rohr
        muzzle.getWorld().spawnParticle(Particle.EXPLOSION_EMITTER, muzzle, 1);
        muzzle.getWorld().spawnParticle(Particle.WHITE_SMOKE, muzzle, 4, 0.15, 0.15, 0.15);
        return shell;
    }

    /** Blickrichtung des Fahrers, sonst Blickrichtung des Fahrzeugs. */
    private Vector direction(Entity vehicle) {
        Entity passenger = vehicle.getPassenger();
        Vector direction = passenger != null ? passenger.getLocation().getDirection() : vehicle.getLocation().getDirection();
        return direction.normalize();
    }

    @EventHandler
    public void onProjectileHit(ProjectileHitEvent event) {
        Projectile projectile = event.getEntity();
        if (!isShell(projectile)) {
            return;
        }
        ProjectileSource shooter = projectile.getShooter();
        explode(projectile.getLocation(), shooter instanceof Entity entity ? entity : null);
        projectile.remove();
    }

    private void explode(Location location, Entity source) {
        // Fahrer und Panzer waehrend der (synchronen) Explosion von Schaden verschonen.
        if (!selfDamage && source != null) {
            explosionImmunity.add(source.getUniqueId());
            for (Entity passenger : source.getPassengers()) {
                explosionImmunity.add(passenger.getUniqueId());
            }
        }
        try {
            if (source != null) {
                location.getWorld().createExplosion(source, location, explosionPower, false, breakBlocks);
            } else {
                location.getWorld().createExplosion(location, explosionPower, false, breakBlocks);
            }
        } finally {
            explosionImmunity.clear();
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (explosionImmunity.contains(event.getEntity().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onVehicleEnter(VehicleEnterEvent event) {
        TankState state = tanks.get(event.getVehicle().getUniqueId());
        if (state == null) {
            return;
        }
        if (!(event.getEntered() instanceof Player player) || !player.getUniqueId().equals(state.owner)) {
            event.setCancelled(true);
            if (event.getEntered() instanceof Player other) {
                other.sendMessage("§cDieser Panzer gehoert jemand anderem.");
            }
        }
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        UUID tankId = event.getEntity().getUniqueId();
        TankState state = tanks.remove(tankId);
        if (state == null) {
            return;
        }
        for (Entity visual : state.visuals) {
            if (visual.isValid()) {
                visual.remove();
            }
        }
        state.visuals.clear();
        event.getDrops().clear();
        event.setDroppedExp(0);

        Player owner = Bukkit.getPlayer(state.owner);
        if (owner != null) {
            owner.sendMessage("§cDein Panzer wurde zerstört.");
        }
        if (debug) {
            getLogger().info("Panzer zerstört: " + event.getEntity().getLocation());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        for (Map.Entry<UUID, TankState> entry : new HashMap<>(tanks).entrySet()) {
            if (entry.getValue().owner.equals(event.getPlayer().getUniqueId())) {
                deleteTank(entry.getKey(), entry.getValue());
            }
        }
    }

    private void updateHud() {
        for (Map.Entry<UUID, TankState> entry : tanks.entrySet()) {
            Entity vehicle = Bukkit.getEntity(entry.getKey());
            TankState state = entry.getValue();
            if (vehicle == null || !(vehicle.getPassenger() instanceof Player player)) {
                continue;
            }

            if (state.ammo == 0 && state.reloadEnd > 0 && System.currentTimeMillis() >= state.reloadEnd) {
                state.ammo = ammoMax;
                state.reloadEnd = 0;
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.5f);
                player.sendMessage("§aPanzer nachgeladen.");
            }

            String bar;
            if (state.ammo == 0) {
                long left = Math.max(0, state.reloadEnd - System.currentTimeMillis()) / 1000;
                bar = "§6Panzer §7| §cNachladen " + left + "s";
            } else {
                bar = "§6Panzer §7| §cSchuss " + state.ammo + "/" + ammoMax;
            }
            player.sendActionBar(Component.text(bar));
        }
    }

    // ------------------------------------------------------------------ Modell
    //
    // Paper 26.2 hat keine Entitaeten-Anbindung fuer Display-Entitaeten
    // (kein setAttachmentEntity). Die Bloecke werden deshalb jedem Tick auf die
    // Position des Panzers teleportiert — Richtung und Groesse kommen aus der
    // Transformation.

    /**
     * Ein Bauteil: Block, Offset (x rechts, y hoch, z vorn), Groesse.
     * Bauteile mit turret=true haengen am Turm und drehen mit der Blickrichtung.
     * pitch kippt den Block um die eigene Querachse (fuer die schraege Frontplatte).
     */
    private record Part(BlockData block, float x, float y, float z, float scale, boolean turret, float pitch) { }

    private static Part hullPart(BlockData block, float x, float y, float z, float scale) {
        return new Part(block, x, y, z, scale, false, 0.0f);
    }

    private static Part hullPart(BlockData block, float x, float y, float z, float scale, float pitch) {
        return new Part(block, x, y, z, scale, false, pitch);
    }

    private static Part turretPart(BlockData block, float x, float y, float z, float scale) {
        return new Part(block, x, y, z, scale, true, 0.0f);
    }

    /** Drehpunkt des Turms in Panzerkoordinaten. */
    private static final float TURRET_PIVOT_X = 0.0f;
    private static final float TURRET_PIVOT_Y = 1.45f;
    private static final float TURRET_PIVOT_Z = -0.15f;

    /** Laenge des Rohrs ab Turmdrehpunkt — bestimmt auch, wo die Granate startet. */
    private static final float BARREL_LENGTH = 2.35f;

    private List<Part> modelParts() {
        List<Part> parts = new ArrayList<>();
        float[] length = { -0.95f, 0.0f, 0.95f };
        float[] width = { -0.72f, 0.0f, 0.72f };

        // Wanne: flach und lang statt hoch und wuerfelig
        for (float z : length) {
            for (float x : width) {
                parts.add(hullPart(hullBlock, x, 0.80f, z, 0.78f));
            }
        }
        // schraege Frontwanne (Gleitschutz wie beim Leopard)
        for (float x : width) {
            parts.add(hullPart(hullBlock, x, 1.02f, 1.35f, 0.55f, 35.0f));
        }
        // Ketten und Seitenschoerzen
        for (float z : length) {
            parts.add(hullPart(trackBlock, -1.05f, 0.30f, z, 0.55f));
            parts.add(hullPart(trackBlock, 1.05f, 0.30f, z, 0.55f));
        }
        for (float z : new float[] { -0.95f, 0.95f }) {
            parts.add(hullPart(hullBlock, -1.05f, 0.62f, z, 0.30f));
            parts.add(hullPart(hullBlock, 1.05f, 0.62f, z, 0.30f));
        }
        // Turm: flache Schachtel mit Heckanbau und Blende
        parts.add(turretPart(turretBlock, -0.42f, 0.0f, -0.35f, 0.60f));
        parts.add(turretPart(turretBlock, 0.42f, 0.0f, -0.35f, 0.60f));
        parts.add(turretPart(turretBlock, -0.42f, 0.0f, 0.35f, 0.60f));
        parts.add(turretPart(turretBlock, 0.42f, 0.0f, 0.35f, 0.60f));
        parts.add(turretPart(turretBlock, 0.0f, 0.02f, -0.75f, 0.50f));
        parts.add(turretPart(turretBlock, 0.0f, -0.05f, 0.62f, 0.45f));
        // Rohr mit Mundungsbremse
        parts.add(turretPart(barrelBlock, 0.0f, 0.02f, 1.05f, 0.22f));
        parts.add(turretPart(barrelBlock, 0.0f, 0.02f, 1.45f, 0.19f));
        parts.add(turretPart(barrelBlock, 0.0f, 0.02f, 1.85f, 0.19f));
        parts.add(turretPart(barrelBlock, 0.0f, 0.02f, 2.10f, 0.26f));
        return parts;
    }

    private void updateVisuals() {
        if (tanks.isEmpty()) {
            return;
        }
        for (Map.Entry<UUID, TankState> entry : new HashMap<>(tanks).entrySet()) {
            TankState state = entry.getValue();
            Entity vehicle = Bukkit.getEntity(entry.getKey());
            if (vehicle == null || !vehicle.isValid()) {
                clearVisuals(state);
                continue;
            }
            if (!visuals) {
                clearVisuals(state);
                continue;
            }
            if (state.visuals.isEmpty()) {
                buildVisuals(vehicle, state);
            }
            positionVisuals(vehicle, state);
        }
    }

    private void buildVisuals(Entity vehicle, TankState state) {
        World world = vehicle.getWorld();
        state.parts = modelParts();
        state.visuals.clear();
        for (Part part : state.parts) {
            BlockDisplay display = world.spawn(vehicle.getLocation(), BlockDisplay.class);
            display.setBlock(part.block());
            Quaternionf tilt = new Quaternionf();
            if (part.pitch() != 0.0f) {
                tilt.rotateX((float) Math.toRadians(part.pitch()));
            }
            display.setTransformation(new Transformation(new Vector3f(0.0f, 0.0f, 0.0f), tilt,
                    new Vector3f(part.scale(), part.scale(), part.scale()), new Quaternionf()));
            display.setBillboard(Display.Billboard.FIXED);
            display.setBrightness(new Display.Brightness(15, 15));
            display.setShadowRadius(0.0f);
            display.setInvulnerable(true);
            display.setPersistent(false);
            display.setSilent(true);
            display.setCustomNameVisible(false);
            state.visuals.add(display);
        }
        if (debug) {
            getLogger().info("Modell gebaut: " + state.visuals.size() + " Display-Blocke");
        }
    }

    /** Richtungsvektoren zu einem Gier-Winkel: forward = Blick, right = Rechte Hand. */
    private static final class Basis {
        final double forwardX;
        final double forwardZ;
        final double rightX;
        final double rightZ;
        final float yaw;

        Basis(float yaw) {
            this.yaw = yaw;
            double radians = Math.toRadians(yaw);
            this.forwardX = -Math.sin(radians);
            this.forwardZ = Math.cos(radians);
            this.rightX = -Math.cos(radians);
            this.rightZ = -Math.sin(radians);
        }
    }

    /** Wo der Turm sitzt und in welche Richtung er zielt. */
    private Aim aimOf(Entity vehicle) {
        Location base = vehicle.getLocation();
        Basis hull = new Basis(base.getYaw());
        Entity rider = vehicle.getPassenger();
        float aimYaw = turretFollowsLook && rider != null ? rider.getLocation().getYaw() : base.getYaw();
        Basis turret = new Basis(aimYaw);
        double pivotX = base.getX() + hull.forwardX * TURRET_PIVOT_Z + hull.rightX * TURRET_PIVOT_X;
        double pivotZ = base.getZ() + hull.forwardZ * TURRET_PIVOT_Z + hull.rightZ * TURRET_PIVOT_X;
        return new Aim(base, hull, turret, pivotX, base.getY() + TURRET_PIVOT_Y, pivotZ);
    }

    private static final class Aim {
        final Location base;
        final Basis hull;
        final Basis turret;
        final double pivotX;
        final double pivotY;
        final double pivotZ;

        Aim(Location base, Basis hull, Basis turret, double pivotX, double pivotY, double pivotZ) {
            this.base = base;
            this.hull = hull;
            this.turret = turret;
            this.pivotX = pivotX;
            this.pivotY = pivotY;
            this.pivotZ = pivotZ;
        }
    }

    private void positionVisuals(Entity vehicle, TankState state) {
        Aim aim = aimOf(vehicle);
        if (state.lastVisualLocation != null
                && state.lastVisualLocation.getWorld() == aim.base.getWorld()
                && state.lastVisualLocation.distanceSquared(aim.base) < 0.0001
                && Math.abs(state.lastVisualLocation.getYaw() - aim.base.getYaw()) < 0.5f
                && Math.abs(state.lastAimYaw - aim.turret.yaw) < 0.5f) {
            return;
        }
        state.lastVisualLocation = aim.base.clone();
        state.lastAimYaw = aim.turret.yaw;

        for (int i = 0; i < state.visuals.size() && i < state.parts.size(); i++) {
            Entity display = state.visuals.get(i);
            if (!display.isValid()) {
                continue;
            }
            Part part = state.parts.get(i);
            Basis basis = part.turret() ? aim.turret : aim.hull;
            double originX = part.turret() ? aim.pivotX : aim.base.getX();
            double originZ = part.turret() ? aim.pivotZ : aim.base.getZ();
            double originY = part.turret() ? aim.pivotY : aim.base.getY();

            double x = originX + basis.forwardX * part.z() + basis.rightX * part.x();
            double z = originZ + basis.forwardZ * part.z() + basis.rightZ * part.x();
            display.teleport(new Location(aim.base.getWorld(), x, originY + part.y(), z, basis.yaw, 0.0f));
        }
    }

    private void clearVisuals(TankState state) {
        for (Entity visual : state.visuals) {
            if (visual.isValid()) {
                visual.remove();
            }
        }
        state.visuals.clear();
        state.parts.clear();
    }

    private boolean selfTest(CommandSender sender) {
        World world = Bukkit.getWorlds().get(0);
        Location loc = world.getSpawnLocation();

        Horse tank = spawnTank(UUID.nameUUIDFromBytes("panzer-selftest".getBytes()), loc);
        boolean spawned = tank != null && tank.getInventory().getSaddle() != null;
        report(sender, "Panzer wird gesetzt (Pferd mit Sattel)", spawned);

        boolean healthOk = tank != null && tank.getAttribute(Attribute.MAX_HEALTH) != null
                && Math.abs(tank.getAttribute(Attribute.MAX_HEALTH).getBaseValue() - tankHealth) < 0.01;
        report(sender, "Panzer-Leben ist " + tankHealth, healthOk);

        UUID tankId = tank == null ? null : tank.getUniqueId();
        TankState state = tankId == null ? null : tanks.get(tankId);
        report(sender, "Munition startet voll (" + ammoMax + ")", state != null && state.ammo == ammoMax);

        Egg shell = tank == null ? null : fireShell(tank);
        report(sender, "Schuss wird als Projektil mit Marker erzeugt", shell != null && isShell(shell));

        if (shell != null) {
            shell.remove();
        }

        // Explosionsnachweis: ein Block wird gesetzt, beschossen und muss verschwinden.
        boolean brokeBlocks = false;
        Block probe = world.getBlockAt(loc.clone().add(0, 1, 0));
        BlockState original = probe.getState();
        try {
            probe.setType(Material.DIRT);
            explode(probe.getLocation().add(0.5, 0.5, 0.5), null);
            brokeBlocks = breakBlocks ? probe.getType() == Material.AIR : probe.getType() == Material.DIRT;
        } finally {
            original.update(true);
        }
        report(sender, "Explosion wirkt auf Bloecke (break-blocks=" + breakBlocks + ")", brokeBlocks);

        // Modellnachweis: Display-Bloecke muessen entstehen und am Panzer haengen.
        int modelBlocks = 0;
        boolean modelPlaced = false;
        if (tank != null) {
            updateVisuals();
            TankState visualState = tanks.get(tank.getUniqueId());
            if (visualState != null) {
                modelBlocks = visualState.visuals.size();
                for (Entity visual : visualState.visuals) {
                    if (visual.isValid() && visual.getLocation().distance(tank.getLocation()) > 0.3) {
                        modelPlaced = true;
                        break;
                    }
                }
            }
        }
        report(sender, "Block-Modell wird gebaut (" + modelBlocks + " Bloecke)",
                !visuals || modelBlocks >= modelParts().size());
        report(sender, "Block-Modell sitzt am Panzer", !visuals || modelPlaced);

        if (tank != null) {
            deleteTank(tank.getUniqueId(), tanks.get(tank.getUniqueId()));
        }
        report(sender, "Panzer wird sauber entfernt", tankId == null || Bukkit.getEntity(tankId) == null);

        boolean ok = spawned && healthOk && state != null && state.ammo == ammoMax && shell != null
                && brokeBlocks && (!visuals || (modelBlocks >= modelParts().size() && modelPlaced));
        sender.sendMessage(ok ? "§aSelftest erfolgreich." : "§cSelftest fehlgeschlagen — siehe Log.");
        getLogger().info("Selftest: ok=" + ok);
        return true;
    }

    private void report(CommandSender sender, String name, boolean ok) {
        sender.sendMessage((ok ? "§aPASS " : "§cFAIL ") + "§7" + name);
    }

    private boolean isShell(Entity entity) {
        return entity != null && entity.getPersistentDataContainer().has(shellKey, PersistentDataType.BYTE);
    }
}
