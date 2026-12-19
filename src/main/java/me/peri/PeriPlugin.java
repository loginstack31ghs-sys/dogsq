package me.peri;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Collections;
import java.util.List;

public final class PeriPlugin extends JavaPlugin implements TabExecutor {

    private PeriShow show;

    @Override
    public void onEnable() {
        if (getCommand("cagir") != null) {
            getCommand("cagir").setExecutor(this);
            getCommand("cagir").setTabCompleter(this);
        }
        cleanupLeftovers();
    }

    @Override
    public void onDisable() {
        stopShow();
        cleanupLeftovers();
    }

    private void stopShow() {
        if (show != null) {
            show.stop();
            show = null;
        }
    }

    /** Sunucu coktuyse ortada kalmis peri parcalarini siler. */
    private void cleanupLeftovers() {
        for (World w : getServer().getWorlds()) {
            for (BlockDisplay d : w.getEntitiesByClass(BlockDisplay.class)) {
                if (d.getScoreboardTags().contains(PeriShow.TAG)) d.remove();
            }
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage("Bu komutu sadece oyuncular kullanabilir.");
            return true;
        }
        Player p = (Player) sender;

        boolean stop = label.equalsIgnoreCase("peridur")
                || (args.length > 0 && (args[0].equalsIgnoreCase("dur")
                || args[0].equalsIgnoreCase("durdur")
                || args[0].equalsIgnoreCase("stop")));

        if (stop) {
            stopShow();
            p.sendMessage(ChatColor.GRAY + "Periler gitti...");
            return true;
        }

        stopShow();
        Location l = p.getLocation();
        Location center = new Location(l.getWorld(),
                Math.floor(l.getX()) + 0.5, l.getY(), Math.floor(l.getZ()) + 0.5);
        show = new PeriShow(this, center);
        show.start();
        p.sendMessage(ChatColor.AQUA + "Buz Kizi ve Ates Erkegi cagirildi! "
                + ChatColor.GRAY + "(durdurmak icin /cagir dur)");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return args.length == 1 ? Collections.singletonList("dur") : Collections.emptyList();
    }
}
