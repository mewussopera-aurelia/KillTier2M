package me.killtier;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.concurrent.TimeUnit;

public final class KillTierPlugin extends JavaPlugin {

    private Messages messages;
    private TierManager manager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (!getDataFolder().exists() || !new java.io.File(getDataFolder(), "messages.yml").exists()) {
            saveResource("messages.yml", false);
        }

        messages = new Messages(this);
        messages.load();
        manager = new TierManager(this, messages);
        manager.reload();
        manager.loadData();

        if (getConfig().getBoolean("luckperms-prefix", true)
                && getServer().getPluginManager().getPlugin("LuckPerms") != null) {
            LuckPermsHook hook = LuckPermsHook.create(this);
            if (hook != null) {
                manager.setRankProvider(hook);
                getLogger().info("LuckPerms bulundu, rutbe prefix'i sohbet ve tab'da gosterilecek.");
            }
        }

        getServer().getPluginManager().registerEvents(new TierListener(this, manager, messages), this);

        PluginCommand cmd = getCommand("tier");
        if (cmd != null) {
            TierCommand tc = new TierCommand(this, manager, messages);
            cmd.setExecutor(tc);
            cmd.setTabCompleter(tc);
        }

        // Folia uyumlu asenkron kayit
        long period = Math.max(30L, getConfig().getLong("save-interval-seconds", 300L));
        Bukkit.getAsyncScheduler().runAtFixedRate(this, task -> manager.save(), period, period, TimeUnit.SECONDS);

        for (Player p : Bukkit.getOnlinePlayers()) {
            manager.updateTab(p);
        }
    }

    @Override
    public void onDisable() {
        if (manager != null) {
            manager.save();
        }
    }

    public void reloadAll() {
        reloadConfig();
        messages.load();
        manager.reload();
        for (Player p : Bukkit.getOnlinePlayers()) {
            manager.updateTab(p);
        }
    }
}
