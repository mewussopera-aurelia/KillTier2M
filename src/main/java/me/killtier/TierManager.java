package me.killtier;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.logging.Level;

/**
 * Puanlari, tier hesaplamasini ve gosterim bilesenlerini yonetir.
 * Folia'da farkli region thread'lerinden cagrilabildigi icin veri ConcurrentHashMap'te tutulur.
 */
public final class TierManager {

    public record Tier(String name, int required, int index) {
    }

    private final KillTierPlugin plugin;
    private final Messages messages;
    private final MiniMessage mm = MiniMessage.miniMessage();
    private final Map<UUID, Integer> points = new ConcurrentHashMap<>();
    private final File dataFile;
    private final Object fileLock = new Object();

    private volatile List<Tier> tiers = List.of();
    private volatile int killPoints = 5;
    private volatile int deathPoints = 5;
    private volatile int minPoints = 0;
    private volatile int maxPoints = -1;
    private volatile boolean deductNonPlayerDeath = true;
    private volatile String ltFormat = "<tier>";
    private volatile String htFormat = "<tier>";
    private volatile String suffixFormat = " <tier>";
    private volatile String chatFormat = "<rank><player><suffix>: <message>";
    private volatile String tabFormat = "<rank><player><suffix>";
    private volatile Function<Player, Component> rankProvider = p -> Component.empty();

    public TierManager(KillTierPlugin plugin, Messages messages) {
        this.plugin = plugin;
        this.messages = messages;
        this.dataFile = new File(plugin.getDataFolder(), "data.yml");
    }

    // ------------------------------------------------------------------ ayarlar

    public void reload() {
        FileConfiguration c = plugin.getConfig();
        killPoints = c.getInt("points.kill", 5);
        deathPoints = c.getInt("points.death", 5);
        minPoints = c.getInt("points.min", 0);
        maxPoints = c.getInt("points.max", -1);
        deductNonPlayerDeath = c.getBoolean("deduct-on-non-player-death", true);
        ltFormat = c.getString("formats.LT", "<tier>");
        htFormat = c.getString("formats.HT", "<tier>");
        suffixFormat = c.getString("formats.suffix", " <tier>");
        chatFormat = c.getString("formats.chat", "<rank><player><suffix>: <message>");
        tabFormat = c.getString("formats.tab", "<rank><player><suffix>");

        List<Tier> list = new ArrayList<>();
        ConfigurationSection sec = c.getConfigurationSection("tiers");
        if (sec != null) {
            for (String key : sec.getKeys(false)) {
                list.add(new Tier(key, sec.getInt(key), 0));
            }
        }
        list.sort(Comparator.comparingInt(Tier::required));
        List<Tier> indexed = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            Tier t = list.get(i);
            indexed.add(new Tier(t.name(), t.required(), i));
        }
        tiers = List.copyOf(indexed);
    }

    public int killPoints() {
        return killPoints;
    }

    public int deathPoints() {
        return deathPoints;
    }

    public boolean deductNonPlayerDeath() {
        return deductNonPlayerDeath;
    }

    // ------------------------------------------------------------------ puan / tier

    public int getPoints(UUID id) {
        return points.getOrDefault(id, 0);
    }

    /** @return {eskiPuan, yeniPuan} */
    public int[] addPoints(UUID id, int delta) {
        int[] result = new int[2];
        points.compute(id, (k, v) -> {
            int old = v == null ? 0 : v;
            int now = clamp(old + delta);
            result[0] = old;
            result[1] = now;
            return now;
        });
        return result;
    }

    public void setPoints(UUID id, int value) {
        points.put(id, clamp(value));
    }

    private int clamp(int value) {
        int v = Math.max(minPoints, value);
        if (maxPoints >= 0) {
            v = Math.min(maxPoints, v);
        }
        return v;
    }

    /** Puana karsilik gelen tier, yoksa null. */
    public Tier getTier(int pts) {
        Tier result = null;
        for (Tier t : tiers) {
            if (pts >= t.required()) {
                result = t;
            } else {
                break;
            }
        }
        return result;
    }

    /** Bir sonraki tier, yoksa null. */
    public Tier getNextTier(int pts) {
        for (Tier t : tiers) {
            if (pts < t.required()) {
                return t;
            }
        }
        return null;
    }

    public static int rank(Tier t) {
        return t == null ? -1 : t.index();
    }

    // ------------------------------------------------------------------ gosterim

    /** Sadece renkli tier yazisi (gradient). */
    public Component tierComponent(Tier t) {
        if (t == null) {
            return messages.get("unranked");
        }
        String format = t.name().toUpperCase(Locale.ROOT).startsWith("HT") ? htFormat : ltFormat;
        return mm.deserialize(format, Placeholder.unparsed("tier", t.name()));
    }

    /** Isimden sonra gelen kisim (" HT5" gibi). Tieri olmayanlarda bos. */
    public Component suffix(int pts) {
        Tier t = getTier(pts);
        if (t == null) {
            return Component.empty();
        }
        return mm.deserialize(suffixFormat, Placeholder.component("tier", tierComponent(t)));
    }

    public void setRankProvider(Function<Player, Component> provider) {
        this.rankProvider = provider;
    }

    private Component rank(Player p) {
        try {
            return rankProvider.apply(p);
        } catch (Exception e) {
            return Component.empty();
        }
    }

    public Component chatComponent(Player source, Component displayName, Component message) {
        return mm.deserialize(chatFormat,
                Placeholder.component("rank", rank(source)),
                Placeholder.component("suffix", suffix(getPoints(source.getUniqueId()))),
                Placeholder.component("player", displayName),
                Placeholder.component("message", message));
    }

    public Component tabComponent(Player p) {
        return mm.deserialize(tabFormat,
                Placeholder.component("rank", rank(p)),
                Placeholder.component("suffix", suffix(getPoints(p.getUniqueId()))),
                Placeholder.component("player", p.name()));
    }

    /** Tab ismini gunceller. Folia'da oyuncunun kendi scheduler'i uzerinden calisir. */
    public void updateTab(Player p) {
        p.getScheduler().run(plugin, task -> p.playerListName(tabComponent(p)), null);
    }

    // ------------------------------------------------------------------ kayit

    public void loadData() {
        if (!dataFile.exists()) {
            return;
        }
        YamlConfiguration y = YamlConfiguration.loadConfiguration(dataFile);
        ConfigurationSection sec = y.getConfigurationSection("players");
        if (sec == null) {
            return;
        }
        for (String key : sec.getKeys(false)) {
            try {
                points.put(UUID.fromString(key), sec.getInt(key));
            } catch (IllegalArgumentException ignored) {
                plugin.getLogger().warning("data.yml icinde gecersiz UUID: " + key);
            }
        }
    }

    public void save() {
        Map<UUID, Integer> snapshot = new HashMap<>(points);
        synchronized (fileLock) {
            YamlConfiguration y = new YamlConfiguration();
            for (Map.Entry<UUID, Integer> e : snapshot.entrySet()) {
                y.set("players." + e.getKey(), e.getValue());
            }
            try {
                plugin.getDataFolder().mkdirs();
                y.save(dataFile);
            } catch (IOException ex) {
                plugin.getLogger().log(Level.SEVERE, "data.yml kaydedilemedi", ex);
            }
        }
    }
}
