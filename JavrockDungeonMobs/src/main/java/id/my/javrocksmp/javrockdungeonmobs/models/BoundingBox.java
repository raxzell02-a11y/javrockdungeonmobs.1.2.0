package id.my.javrocksmp.javrockdungeonmobs.models;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;

public class BoundingBox {
    private final String worldName;
    private final int minX, minY, minZ;
    private final int maxX, maxY, maxZ;

    public BoundingBox(Location p1, Location p2) {
        this.worldName = p1.getWorld().getName();
        this.minX = Math.min(p1.getBlockX(), p2.getBlockX());
        this.minY = Math.min(p1.getBlockY(), p2.getBlockY());
        this.minZ = Math.min(p1.getBlockZ(), p2.getBlockZ());
        this.maxX = Math.max(p1.getBlockX(), p2.getBlockX());
        this.maxY = Math.max(p1.getBlockY(), p2.getBlockY());
        this.maxZ = Math.max(p1.getBlockZ(), p2.getBlockZ());
    }

    public BoundingBox(String worldName, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        this.worldName = worldName;
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.maxX = maxX;
        this.maxY = maxY;
        this.maxZ = maxZ;
    }

    public boolean contains(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        if (!loc.getWorld().getName().equals(worldName)) return false;
        int x = loc.getBlockX();
        int y = loc.getBlockY();
        int z = loc.getBlockZ();
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    public Location getRandomFloorPoint(int targetY) {
        World w = Bukkit.getWorld(worldName);
        if (w == null) return null;
        int rx = minX + (int) (Math.random() * Math.max(1, maxX - minX + 1));
        int rz = minZ + (int) (Math.random() * Math.max(1, maxZ - minZ + 1));
        int ry = Math.max(minY + 1, Math.min(maxY - 2, targetY));
        return new Location(w, rx + 0.5, ry, rz + 0.5);
    }

    public Location getCenter() {
        World w = Bukkit.getWorld(worldName);
        if (w == null) return null;
        return new Location(w, (minX + maxX) / 2.0 + 0.5, minY + 1.5, (minZ + maxZ) / 2.0 + 0.5);
    }

    public Location clampLocation(Location loc) {
        World w = Bukkit.getWorld(worldName);
        if (w == null) return loc;
        double cx = Math.max(minX + 1.0, Math.min(maxX - 1.0, loc.getX()));
        double cy = Math.max(minY + 1.0, Math.min(maxY - 2.0, loc.getY()));
        double cz = Math.max(minZ + 1.0, Math.min(maxZ - 1.0, loc.getZ()));
        return new Location(w, cx, cy, cz, loc.getYaw(), loc.getPitch());
    }

    public int getMinY() { return minY; }
    public int getMaxY() { return maxY; }
    public String getWorldName() { return worldName; }

    public void save(ConfigurationSection sec) {
        sec.set("world", worldName);
        sec.set("minX", minX);
        sec.set("minY", minY);
        sec.set("minZ", minZ);
        sec.set("maxX", maxX);
        sec.set("maxY", maxY);
        sec.set("maxZ", maxZ);
    }

    public static BoundingBox load(ConfigurationSection sec) {
        if (sec == null || !sec.contains("world")) return null;
        return new BoundingBox(
                sec.getString("world"),
                sec.getInt("minX"),
                sec.getInt("minY"),
                sec.getInt("minZ"),
                sec.getInt("maxX"),
                sec.getInt("maxY"),
                sec.getInt("maxZ")
        );
    }
}
