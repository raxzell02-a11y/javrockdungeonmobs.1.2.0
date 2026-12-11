package id.my.javrocksmp.javrockdungeonmobs.managers;

import id.my.javrocksmp.javrockdungeonmobs.JavrockDungeonMobs;
import id.my.javrocksmp.javrockdungeonmobs.models.BoundingBox;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;

public class DungeonManager {

    private final JavrockDungeonMobs plugin;
    public final NamespacedKey mobLevelKey;
    public final NamespacedKey isBossKey;

    private final Map<Integer, Set<UUID>> activeMinions = new HashMap<>();
    private final Map<Integer, UUID> activeBoss = new HashMap<>();
    private final Map<Integer, BossBar> bossBars = new HashMap<>();
    private final Map<Integer, Boolean> floorCleared = new HashMap<>();
    private final Map<Integer, Long> portalActiveUntil = new HashMap<>();

    public DungeonManager(JavrockDungeonMobs plugin) {
        this.plugin = plugin;
        this.mobLevelKey = new NamespacedKey(plugin, "dungeon_mob_level");
        this.isBossKey = new NamespacedKey(plugin, "dungeon_is_boss");
    }

    public void startTasks() {
        new BukkitRunnable() {
            @Override
            public void run() {
                ZoneManager zm = plugin.getZoneManager();
                InventoryManager im = plugin.getInventoryManager();
                PlayerDataManager pdm = plugin.getPlayerDataManager();

                for (Player p : Bukkit.getOnlinePlayers()) {
                    Location loc = p.getLocation();
                    int dgLevel = zm.getDungeonLevelAt(loc);
                    boolean inSafe = zm.isInSafeZone(loc);

                    if (dgLevel != -1 || inSafe) {
                        if (!im.isInDungeonMode(p.getUniqueId())) {
                            pdm.setPreDungeonLocation(p.getUniqueId(), loc);
                        }
                        im.switchToDungeonInventory(p);
                        if (dgLevel != -1) {
                            pdm.markEntered(p.getUniqueId());
                            int prevCp = pdm.getCheckpoint(p.getUniqueId());
                            pdm.checkAndGrantCheckpoint(p.getUniqueId(), dgLevel);
                            if (pdm.getCheckpoint(p.getUniqueId()) > prevCp) {
                                p.sendMessage(plugin.msg("checkpoint-reached").replace("%level%", String.valueOf(dgLevel)));
                                p.playSound(loc, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1.2f);
                            }

                            if (!isFloorActive(dgLevel) && !floorCleared.getOrDefault(dgLevel, false)) {
                                spawnMinionWave(dgLevel);
                            }
                        }
                    } else {
                        if (im.isInDungeonMode(p.getUniqueId())) {
                            im.switchToOutsideInventory(p);
                        }
                    }

                    for (int targetLvl = 2; targetLvl <= 20; targetLvl++) {
                        if (isPortalOpen(targetLvl)) {
                            Location gateLoc = zm.getGateLocation(targetLvl);
                            if (gateLoc != null && gateLoc.getWorld().equals(loc.getWorld()) && gateLoc.distanceSquared(loc) <= 6.25) {
                                Location dest = zm.getDungeonSpawn(targetLvl);
                                if (dest != null) {
                                    p.teleport(dest);
                                    p.playSound(dest, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
                                    p.sendMessage(plugin.color(plugin.getConfig().getString("settings.prefix") + "&bMemasuki &eᴅᴜɴɢᴇᴏɴ ʟᴇᴠᴇʟ " + targetLvl + "&b!"));
                                }
                            }
                        }
                    }
                }

                // Kunci semua monster dungeon agar tidak pernah berpindah keluar dari zona level asalnya
                if (plugin.getConfig().getBoolean("settings.lock-mobs-in-assigned-zone", true)) {
                    enforceMobZoneBoundaries();
                }

                updateBossBarsAndPortals();
            }
        }.runTaskTimer(plugin, 10L, 10L);
    }

    private void enforceMobZoneBoundaries() {
        ZoneManager zm = plugin.getZoneManager();
        for (int lvl = 1; lvl <= 20; lvl++) {
            BoundingBox box = zm.getDungeonZone(lvl);
            if (box == null) continue;

            Set<UUID> minions = activeMinions.get(lvl);
            if (minions != null) {
                for (UUID id : minions) {
                    Entity e = Bukkit.getEntity(id);
                    if (e instanceof LivingEntity living && !living.isDead()) {
                        if (!box.contains(living.getLocation())) {
                            Location fallback = zm.getDungeonSpawn(lvl);
                            living.teleport(fallback != null && box.contains(fallback) ? fallback : box.clampLocation(living.getLocation()));
                        }
                    }
                }
            }

            UUID bossId = activeBoss.get(lvl);
            if (bossId != null) {
                Entity b = Bukkit.getEntity(bossId);
                if (b instanceof LivingEntity bossLiving && !bossLiving.isDead()) {
                    if (!box.contains(bossLiving.getLocation())) {
                        Location fallback = zm.getDungeonSpawn(lvl);
                        bossLiving.teleport(fallback != null && box.contains(fallback) ? fallback : box.clampLocation(bossLiving.getLocation()));
                    }
                }
            }
        }
    }

    private void updateBossBarsAndPortals() {
        ZoneManager zm = plugin.getZoneManager();
        for (int lvl = 1; lvl <= 20; lvl++) {
            UUID bossId = activeBoss.get(lvl);
            BossBar bar = bossBars.get(lvl);
            if (bossId != null && bar != null) {
                Entity ent = Bukkit.getEntity(bossId);
                if (ent instanceof LivingEntity living && !living.isDead()) {
                    double maxHp = Objects.requireNonNull(living.getAttribute(Attribute.MAX_HEALTH)).getValue();
                    bar.setProgress(Math.max(0.0, Math.min(1.0, living.getHealth() / maxHp)));
                    bar.removeAll();
                    for (Player p : Bukkit.getOnlinePlayers()) {
                        if (zm.getDungeonLevelAt(p.getLocation()) == lvl) {
                            bar.addPlayer(p);
                        }
                    }
                } else {
                    bar.removeAll();
                    bossBars.remove(lvl);
                    activeBoss.remove(lvl);
                }
            }

            if (lvl >= 2 && isPortalOpen(lvl)) {
                Location g = zm.getGateLocation(lvl);
                if (g != null && g.getWorld() != null) {
                    g.getWorld().spawnParticle(Particle.PORTAL, g.clone().add(0, 1.2, 0), 35, 0.8, 1.2, 0.8, 0.15);
                    g.getWorld().spawnParticle(Particle.END_ROD, g.clone().add(0, 1.2, 0), 8, 0.6, 1.0, 0.6, 0.02);
                }
            }
        }
    }

    public boolean isFloorActive(int level) {
        Set<UUID> minions = activeMinions.get(level);
        if (minions != null) {
            minions.removeIf(id -> {
                Entity e = Bukkit.getEntity(id);
                return e == null || e.isDead();
            });
            if (!minions.isEmpty()) return true;
        }
        UUID bossId = activeBoss.get(level);
        if (bossId != null) {
            Entity b = Bukkit.getEntity(bossId);
            if (b != null && !b.isDead()) return true;
        }
        return false;
    }

    public void spawnMinionWave(int level) {
        BoundingBox box = plugin.getZoneManager().getDungeonZone(level);
        if (box == null) return;

        clearFloorEntities(level);
        floorCleared.put(level, false);

        int baseCount = plugin.getConfig().getInt("settings.base-mobs-per-floor", 10);
        int extraPerLvl = plugin.getConfig().getInt("settings.extra-mobs-per-level", 1);
        int count = baseCount + (level * extraPerLvl);

        double hp = plugin.getConfig().getDouble("settings.base-mob-health", 30.0)
                + (level - 1) * plugin.getConfig().getDouble("settings.health-per-level", 18.0);
        double dmg = plugin.getConfig().getDouble("settings.base-mob-damage", 5.0)
                + (level - 1) * plugin.getConfig().getDouble("settings.damage-per-level", 2.2);

        ConfigurationSection floorSec = plugin.getConfig().getConfigurationSection("floors." + level);
        String mobName = floorSec != null ? floorSec.getString("mob-name", "&7[Lv." + level + "] &fDungeon Mob") : "&7[Lv." + level + "] &fDungeon Mob";
        String typeStr = floorSec != null ? floorSec.getString("mob-type", "ZOMBIE") : "ZOMBIE";

        EntityType type;
        try {
            type = EntityType.valueOf(typeStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            type = EntityType.ZOMBIE;
        }

        Set<UUID> spawned = new HashSet<>();
        int floorY = box.getMinY() + 1;
        for (int i = 0; i < count; i++) {
            Location spawnLoc = box.getRandomFloorPoint(floorY);
            if (spawnLoc == null || spawnLoc.getWorld() == null) continue;
            if (plugin.getZoneManager().isInSafeZone(spawnLoc)) continue;

            Entity ent = spawnLoc.getWorld().spawnEntity(spawnLoc, type);
            if (ent instanceof LivingEntity living) {
                configureMobStats(living, mobName, hp, dmg, level, false);
                spawned.add(living.getUniqueId());
            }
        }
        activeMinions.put(level, spawned);
    }

    public void spawnDungeonBoss(int level) {
        BoundingBox box = plugin.getZoneManager().getDungeonZone(level);
        if (box == null) return;

        Set<UUID> minions = activeMinions.remove(level);
        if (minions != null) {
            for (UUID id : minions) {
                Entity e = Bukkit.getEntity(id);
                if (e != null) e.remove();
            }
        }

        double bossHp = plugin.getConfig().getDouble("settings.base-boss-health", 250.0)
                + (level - 1) * plugin.getConfig().getDouble("settings.boss-health-per-level", 140.0);
        double bossDmg = plugin.getConfig().getDouble("settings.base-boss-damage", 12.0)
                + (level - 1) * plugin.getConfig().getDouble("settings.boss-damage-per-level", 4.5);

        ConfigurationSection floorSec = plugin.getConfig().getConfigurationSection("floors." + level);
        String bossName = floorSec != null ? floorSec.getString("boss-name", "&c&lDungeon Boss Lv." + level) : "&c&lDungeon Boss Lv." + level;
        String typeStr = floorSec != null ? floorSec.getString("boss-type", "IRON_GOLEM") : "IRON_GOLEM";

        EntityType type;
        try {
            type = EntityType.valueOf(typeStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            type = EntityType.IRON_GOLEM;
        }

        Location spawnLoc = plugin.getZoneManager().getDungeonSpawn(level);
        if (spawnLoc == null) {
            spawnLoc = box.getCenter();
        }
        if (spawnLoc == null || spawnLoc.getWorld() == null) return;

        Entity ent = spawnLoc.getWorld().spawnEntity(spawnLoc, type);
        if (ent instanceof LivingEntity living) {
            configureMobStats(living, bossName, bossHp, bossDmg, level, true);
            activeBoss.put(level, living.getUniqueId());

            BossBar bar = Bukkit.createBossBar(plugin.color(bossName), BarColor.RED, BarStyle.SEGMENTED_10);
            bar.setProgress(1.0);
            bossBars.put(level, bar);

            String announce = plugin.msg("boss-spawn")
                    .replace("%boss%", plugin.color(bossName))
                    .replace("%level%", String.valueOf(level));
            Bukkit.broadcastMessage(announce);
        }
    }

    private void configureMobStats(LivingEntity living, String rawName, double hp, double dmg, int level, boolean isBoss) {
        living.setCustomName(plugin.color(rawName));
        living.setCustomNameVisible(true);
        living.setRemoveWhenFarAway(false);

        if (living.getAttribute(Attribute.MAX_HEALTH) != null) {
            living.getAttribute(Attribute.MAX_HEALTH).setBaseValue(hp);
            living.setHealth(hp);
        }
        if (living.getAttribute(Attribute.ATTACK_DAMAGE) != null) {
            living.getAttribute(Attribute.ATTACK_DAMAGE).setBaseValue(dmg);
        }
        // Ukuran Boss 2x lebih besar dari normal (diatur di config.yml settings.boss-scale-multiplier)
        if (isBoss && living.getAttribute(Attribute.SCALE) != null) {
            double scale = plugin.getConfig().getDouble("settings.boss-scale-multiplier", 2.0);
            living.getAttribute(Attribute.SCALE).setBaseValue(scale);
        }

        living.getPersistentDataContainer().set(mobLevelKey, PersistentDataType.INTEGER, level);
        living.getPersistentDataContainer().set(isBossKey, PersistentDataType.BYTE, (byte) (isBoss ? 1 : 0));
    }

    public void onDungeonMobDeath(LivingEntity entity, Player killer) {
        Integer lvl = entity.getPersistentDataContainer().get(mobLevelKey, PersistentDataType.INTEGER);
        Byte bossFlag = entity.getPersistentDataContainer().get(isBossKey, PersistentDataType.BYTE);
        if (lvl == null) return;

        boolean isBoss = bossFlag != null && bossFlag == 1;
        if (isBoss) {
            activeBoss.remove(lvl);
            BossBar bar = bossBars.remove(lvl);
            if (bar != null) bar.removeAll();
            floorCleared.put(lvl, true);

            String bossName = entity.getCustomName() != null ? entity.getCustomName() : "Boss Level " + lvl;
            String killerName = killer != null ? killer.getName() : "Petualang";

            Bukkit.broadcastMessage(plugin.msg("boss-defeated")
                    .replace("%player%", killerName)
                    .replace("%boss%", bossName)
                    .replace("%level%", String.valueOf(lvl)));

            if (lvl < 20) {
                int nextLvl = lvl + 1;
                openPortal(nextLvl);
                Bukkit.broadcastMessage(plugin.msg("portal-opened")
                        .replace("%next_level%", String.valueOf(nextLvl)));
            }

            Bukkit.getScheduler().runTaskLater(plugin, () -> floorCleared.put(lvl, false), 20L * 180L);
        } else {
            Set<UUID> minions = activeMinions.get(lvl);
            if (minions != null) {
                minions.remove(entity.getUniqueId());
                minions.removeIf(id -> {
                    Entity e = Bukkit.getEntity(id);
                    return e == null || e.isDead();
                });
                if (minions.isEmpty() && !activeBoss.containsKey(lvl)) {
                    spawnDungeonBoss(lvl);
                }
            }
        }
    }

    public void openPortal(int targetLevel) {
        long durationSec = plugin.getConfig().getLong("settings.portal-open-seconds", 120L);
        long expiry = durationSec <= 0 ? Long.MAX_VALUE : System.currentTimeMillis() + (durationSec * 1000L);
        portalActiveUntil.put(targetLevel, expiry);
    }

    public void closeAllPortals() {
        portalActiveUntil.clear();
    }

    public boolean isPortalOpen(int targetLevel) {
        Long until = portalActiveUntil.get(targetLevel);
        if (until == null) return false;
        if (System.currentTimeMillis() > until) {
            portalActiveUntil.remove(targetLevel);
            return false;
        }
        return true;
    }

    public void clearFloorEntities(int level) {
        Set<UUID> minions = activeMinions.remove(level);
        if (minions != null) {
            for (UUID id : minions) {
                Entity e = Bukkit.getEntity(id);
                if (e != null) e.remove();
            }
        }
        UUID bossId = activeBoss.remove(level);
        if (bossId != null) {
            Entity b = Bukkit.getEntity(bossId);
            if (b != null) b.remove();
        }
        BossBar bar = bossBars.remove(level);
        if (bar != null) bar.removeAll();
    }

    public void cleanupAll() {
        for (int i = 1; i <= 20; i++) {
            clearFloorEntities(i);
        }
        portalActiveUntil.clear();
    }
}
