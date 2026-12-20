package me.killtier;

import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import me.killtier.TierManager.Tier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.title.Title;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;

import java.time.Duration;

public final class TierListener implements Listener {

    private final KillTierPlugin plugin;
    private final TierManager manager;
    private final Messages messages;

    public TierListener(KillTierPlugin plugin, TierManager manager, Messages messages) {
        this.plugin = plugin;
        this.manager = manager;
        this.messages = messages;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        manager.updateTab(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        event.renderer(ChatRenderer.viewerUnaware((source, sourceDisplayName, message) ->
                manager.chatComponent(source, sourceDisplayName, message)));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();

        if (killer != null && !killer.getUniqueId().equals(victim.getUniqueId())) {
            apply(killer, manager.killPoints(), "kill",
                    Placeholder.unparsed("victim", victim.getName()));
            apply(victim, -manager.deathPoints(), "death",
                    Placeholder.unparsed("killer", killer.getName()));
        } else if (manager.deductNonPlayerDeath()) {
            apply(victim, -manager.deathPoints(), "death-other", TagResolver.empty());
        }
    }

    /** Puani degistirir, mesaj gonderir, tier degistiyse bildirir ve tab'i gunceller. */
    private void apply(Player p, int delta, String messageKey, TagResolver extra) {
        int[] r = manager.addPoints(p.getUniqueId(), delta);
        Tier before = manager.getTier(r[0]);
        Tier after = manager.getTier(r[1]);

        TagResolver base = TagResolver.resolver(
                extra,
                Placeholder.unparsed("amount", String.valueOf(Math.abs(delta))),
                Placeholder.unparsed("points", String.valueOf(r[1])),
                Placeholder.component("tier", manager.tierComponent(after))
        );

        Component main = messages.get(messageKey, base);
        Component change = null;
        int rb = TierManager.rank(before);
        int ra = TierManager.rank(after);
        if (ra > rb) {
            change = messages.get("tier-up", base);
        } else if (ra < rb) {
            change = messages.get("tier-down", base);
        }

        final Component fChange = change;

        // Ekranin ortasinda buyuk yazi (title)
        Title title = null;
        if (change != null && plugin.getConfig().getBoolean("title.enabled", true)) {
            String prefix = ra > rb ? "tier-up" : "tier-down";
            Component t = messages.get(prefix + "-title", base);
            Component s = messages.get(prefix + "-subtitle", base);
            if (t != Component.empty() || s != Component.empty()) {
                title = Title.title(t, s, Title.Times.times(
                        Duration.ofMillis(plugin.getConfig().getLong("title.fade-in-ms", 500)),
                        Duration.ofMillis(plugin.getConfig().getLong("title.stay-ms", 3000)),
                        Duration.ofMillis(plugin.getConfig().getLong("title.fade-out-ms", 1000))));
            }
        }
        final Title fTitle = title;

        // Oyuncu baska bir region'da olabilir: islemler oyuncunun kendi scheduler'ina gider.
        p.getScheduler().run(plugin, task -> {
            if (main != Component.empty()) {
                p.sendMessage(main);
            }
            if (fChange != null && fChange != Component.empty()) {
                p.sendMessage(fChange);
            }
            if (fTitle != null) {
                p.showTitle(fTitle);
            }
            p.playerListName(manager.tabComponent(p));
        }, null);
    }
}
