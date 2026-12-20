package me.killtier;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.luckperms.api.LuckPerms;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.function.Function;

/**
 * LuckPerms prefix'ini ("KURUCU" gibi) alir. Bu sinif sadece LuckPerms yuklu iken olusturulur.
 */
public final class LuckPermsHook implements Function<Player, Component> {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .build();

    private final LuckPerms luckPerms;

    private LuckPermsHook(LuckPerms luckPerms) {
        this.luckPerms = luckPerms;
    }

    /** LuckPerms servisi yoksa null doner. */
    public static LuckPermsHook create(KillTierPlugin plugin) {
        RegisteredServiceProvider<LuckPerms> rsp =
                plugin.getServer().getServicesManager().getRegistration(LuckPerms.class);
        return rsp == null ? null : new LuckPermsHook(rsp.getProvider());
    }

    @Override
    public Component apply(Player player) {
        String prefix = luckPerms.getPlayerAdapter(Player.class).getMetaData(player).getPrefix();
        if (prefix == null || prefix.isEmpty()) {
            return Component.empty();
        }
        return LEGACY.deserialize(prefix.replace('§', '&')).append(Component.space());
    }
}
