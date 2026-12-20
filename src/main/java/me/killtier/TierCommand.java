package me.killtier;

import me.killtier.TierManager.Tier;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class TierCommand implements CommandExecutor, TabCompleter {

    private final KillTierPlugin plugin;
    private final TierManager manager;
    private final Messages messages;

    public TierCommand(KillTierPlugin plugin, TierManager manager, Messages messages) {
        this.plugin = plugin;
        this.manager = manager;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("killtier.use")) {
            messages.send(sender, "no-permission");
            return true;
        }

        if (args.length == 0) {
            if (sender instanceof Player p) {
                info(sender, p);
            } else {
                messages.send(sender, "console-needs-player");
            }
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "reload" -> {
                if (!admin(sender)) {
                    return true;
                }
                plugin.reloadAll();
                messages.send(sender, "reload");
            }
            case "set" -> {
                if (!admin(sender)) {
                    return true;
                }
                if (args.length < 3) {
                    messages.send(sender, "usage-admin");
                    return true;
                }
                OfflinePlayer target = find(args[1]);
                if (target == null) {
                    messages.send(sender, "player-not-found");
                    return true;
                }
                int value;
                try {
                    value = Integer.parseInt(args[2]);
                } catch (NumberFormatException e) {
                    messages.send(sender, "invalid-number");
                    return true;
                }
                manager.setPoints(target.getUniqueId(), value);
                refreshTab(target);
                int now = manager.getPoints(target.getUniqueId());
                messages.send(sender, "set", TagResolver.resolver(
                        Placeholder.unparsed("player", nameOf(target)),
                        Placeholder.unparsed("points", String.valueOf(now)),
                        Placeholder.component("tier", manager.tierComponent(manager.getTier(now)))));
            }
            case "reset" -> {
                if (!admin(sender)) {
                    return true;
                }
                if (args.length < 2) {
                    messages.send(sender, "usage-admin");
                    return true;
                }
                OfflinePlayer target = find(args[1]);
                if (target == null) {
                    messages.send(sender, "player-not-found");
                    return true;
                }
                manager.setPoints(target.getUniqueId(), 0);
                refreshTab(target);
                messages.send(sender, "reset", Placeholder.unparsed("player", nameOf(target)));
            }
            default -> {
                OfflinePlayer target = find(args[0]);
                if (target == null) {
                    messages.send(sender, "player-not-found");
                    return true;
                }
                info(sender, target);
            }
        }
        return true;
    }

    private void info(CommandSender to, OfflinePlayer target) {
        int pts = manager.getPoints(target.getUniqueId());
        Tier current = manager.getTier(pts);
        Tier next = manager.getNextTier(pts);

        List<TagResolver> list = new ArrayList<>();
        list.add(Placeholder.unparsed("player", nameOf(target)));
        list.add(Placeholder.unparsed("points", String.valueOf(pts)));
        list.add(Placeholder.component("tier", manager.tierComponent(current)));

        if (next == null) {
            messages.send(to, "info-max", TagResolver.resolver(list));
        } else {
            list.add(Placeholder.component("next", manager.tierComponent(next)));
            list.add(Placeholder.unparsed("needed", String.valueOf(next.required() - pts)));
            messages.send(to, "info", TagResolver.resolver(list));
        }
    }

    private void refreshTab(OfflinePlayer target) {
        Player online = Bukkit.getPlayer(target.getUniqueId());
        if (online != null) {
            manager.updateTab(online);
        }
    }

    private boolean admin(CommandSender sender) {
        if (sender.hasPermission("killtier.admin")) {
            return true;
        }
        messages.send(sender, "no-permission");
        return false;
    }

    private OfflinePlayer find(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return online;
        }
        return Bukkit.getOfflinePlayerIfCached(name);
    }

    private String nameOf(OfflinePlayer p) {
        return p.getName() != null ? p.getName() : p.getUniqueId().toString();
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            if (sender.hasPermission("killtier.admin")) {
                out.addAll(List.of("set", "reset", "reload"));
            }
            addPlayers(out);
        } else if (args.length == 2 && sender.hasPermission("killtier.admin")
                && (args[0].equalsIgnoreCase("set") || args[0].equalsIgnoreCase("reset"))) {
            addPlayers(out);
        }
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }

    private void addPlayers(List<String> out) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            out.add(p.getName());
        }
    }
}
