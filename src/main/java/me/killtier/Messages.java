package me.killtier;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;

public final class Messages {

    private final KillTierPlugin plugin;
    private final MiniMessage mm = MiniMessage.miniMessage();
    private volatile FileConfiguration cfg = new YamlConfiguration();

    public Messages(KillTierPlugin plugin) {
        this.plugin = plugin;
    }

    public void load() {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        cfg = YamlConfiguration.loadConfiguration(file);
    }

    public Component get(String key, TagResolver resolver) {
        String raw = cfg.getString(key);
        if (raw == null) {
            raw = "<red>Eksik mesaj: " + key;
        }
        if (raw.isEmpty()) {
            return Component.empty();
        }
        TagResolver all = TagResolver.resolver(
                resolver,
                Placeholder.parsed("prefix", cfg.getString("prefix", ""))
        );
        return mm.deserialize(raw, all);
    }

    public Component get(String key) {
        return get(key, TagResolver.empty());
    }

    public void send(CommandSender to, String key, TagResolver resolver) {
        Component c = get(key, resolver);
        if (c != Component.empty()) {
            to.sendMessage(c);
        }
    }

    public void send(CommandSender to, String key) {
        send(to, key, TagResolver.empty());
    }
}
