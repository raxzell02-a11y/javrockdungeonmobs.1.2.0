package id.my.javrocksmp.javrockdungeonmobs.commands;

import id.my.javrocksmp.javrockdungeonmobs.JavrockDungeonMobs;
import id.my.javrocksmp.javrockdungeonmobs.listeners.GuiNpcListener;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

public class DgAdminCommand implements CommandExecutor {

    private final JavrockDungeonMobs plugin;

    public DgAdminCommand(JavrockDungeonMobs plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(plugin.color("&e&lJavrockDungeonMobs Admin Commands:"));
            sender.sendMessage(plugin.color("&7/dgadmin reload &f- Muat ulang config.yml & locations.yml"));
            sender.sendMessage(plugin.color("&7/dgadmin spawnwave <1..20> &f- Paksa spawn wave mob level tertentu"));
            sender.sendMessage(plugin.color("&7/dgadmin spawnboss <1..20> &f- Paksa spawn boss dungeon level tertentu"));
            sender.sendMessage(plugin.color("&7/dgadmin openportal <2..20> &f- Buka portal menuju level tertentu"));
            sender.sendMessage(plugin.color("&7/dgadmin clearportal &f- Tutup semua portal aktif"));
            sender.sendMessage(plugin.color("&7/dgadmin resetcp <player> &f- Reset checkpoint player"));
            sender.sendMessage(plugin.color("&7/dgadmin removenpc &f- Hapus NPC Dungeon terdekat (radius 4 blok)"));
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "reload" -> {
                plugin.reloadConfig();
                plugin.getZoneManager().loadLocations();
                sender.sendMessage(plugin.color("&a✔ Konfigurasi JavrockDungeonMobs berhasil dimuat ulang!"));
            }
            case "spawnwave" -> {
                if (args.length < 2) return true;
                int lvl = Integer.parseInt(args[1]);
                plugin.getDungeonManager().spawnMinionWave(lvl);
                sender.sendMessage(plugin.color("&a✔ Gelombang monster Dungeon Level " + lvl + " dimunculkan!"));
            }
            case "spawnboss" -> {
                if (args.length < 2) return true;
                int lvl = Integer.parseInt(args[1]);
                plugin.getDungeonManager().spawnDungeonBoss(lvl);
                sender.sendMessage(plugin.color("&a✔ Boss Dungeon Level " + lvl + " dimunculkan!"));
            }
            case "openportal" -> {
                if (args.length < 2) return true;
                int lvl = Integer.parseInt(args[1]);
                plugin.getDungeonManager().openPortal(lvl);
                sender.sendMessage(plugin.color("&a✔ Portal menuju Level " + lvl + " dibuka!"));
            }
            case "clearportal" -> {
                plugin.getDungeonManager().closeAllPortals();
                sender.sendMessage(plugin.color("&a✔ Semua portal aktif ditutup."));
            }
            case "resetcp" -> {
                if (args.length < 2) return true;
                Player target = Bukkit.getPlayer(args[1]);
                if (target != null) {
                    plugin.getPlayerDataManager().resetCheckpoint(target.getUniqueId());
                    sender.sendMessage(plugin.color("&a✔ Checkpoint milik " + target.getName() + " telah direset."));
                }
            }
            case "removenpc" -> {
                if (!(sender instanceof Player player)) return true;
                NamespacedKey npcKey = new NamespacedKey(plugin, GuiNpcListener.NPC_TAG);
                boolean removed = false;
                for (Entity entity : player.getNearbyEntities(4.0, 4.0, 4.0)) {
                    if (entity.getPersistentDataContainer().has(npcKey, PersistentDataType.BYTE)) {
                        entity.remove();
                        removed = true;
                        break;
                    }
                }
                if (removed) {
                    player.sendMessage(plugin.msg("npc-removed"));
                } else {
                    player.sendMessage(plugin.msg("npc-not-found"));
                }
            }
        }
        return true;
    }
}
