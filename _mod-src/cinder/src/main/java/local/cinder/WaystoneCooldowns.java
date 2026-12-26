package local.cinder;

import net.blay09.mods.waystones.api.Waystone;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Per-player, per-waystone teleport cooldown: after teleporting to a waystone, the same player can't
 * teleport to that waystone again for {@link #COOLDOWN_MS}. Every waystone has its own timer.
 * Team waystones, the Mid Waystone, Black Market Waystones and guild waystones (name starting with "Guilde") have none.
 * Kept in memory only (a server restart clears it).
 */
public final class WaystoneCooldowns {
    public static final long COOLDOWN_MS = 3 * 60 * 1000L;

    /** player -> (waystone uid -> time in ms when the cooldown ends) */
    private static final Map<UUID, Map<UUID, Long>> UNTIL = new HashMap<>();

    private WaystoneCooldowns() {
    }

    public static boolean hasCooldown(ServerPlayer player, @Nullable Waystone target) {
        if (target == null) return false;
        if (GameManager.teamOf(player.server, target) != null) return false;
        if (GameManager.isMidWaystone(player.server, target)) return false;
        if (BlackMarket.isBlackMarket(player.server, target)) return false;
        String name = target.getName().getString().trim().toLowerCase(Locale.ROOT);
        return !name.startsWith("guilde");
    }

    /** Remaining cooldown in ms for this player and waystone (0 = ready). */
    public static long remaining(ServerPlayer player, Waystone target) {
        Map<UUID, Long> map = UNTIL.get(player.getUUID());
        if (map == null) return 0;
        Long until = map.get(target.getWaystoneUid());
        if (until == null) return 0;
        long left = until - System.currentTimeMillis();
        if (left <= 0) {
            map.remove(target.getWaystoneUid());
            return 0;
        }
        return left;
    }

    public static void start(ServerPlayer player, Waystone target) {
        UNTIL.computeIfAbsent(player.getUUID(), k -> new HashMap<>())
                .put(target.getWaystoneUid(), System.currentTimeMillis() + COOLDOWN_MS);
        sync(player);
    }

    /** Sends the player's running cooldowns to the client (for the selection menu). */
    public static void sync(ServerPlayer player) {
        Map<UUID, Long> out = new HashMap<>();
        Map<UUID, Long> map = UNTIL.get(player.getUUID());
        if (map != null) {
            long now = System.currentTimeMillis();
            map.values().removeIf(until -> until <= now);
            map.forEach((uid, until) -> out.put(uid, until - now));
        }
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, new WaystoneCooldownPayload(out));
    }

    public static Component message(long remainingMs) {
        long s = (remainingMs + 999) / 1000;
        return Component.literal(String.format(Locale.ROOT, "This waystone is on cooldown (%d:%02d)", s / 60, s % 60))
                .withStyle(ChatFormatting.RED);
    }
}
