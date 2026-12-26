package local.cinder;

import net.blay09.mods.balm.api.Balm;
import net.blay09.mods.waystones.api.MutableWaystone;
import net.blay09.mods.waystones.api.Waystone;
import net.blay09.mods.waystones.api.WaystoneTypes;
import net.blay09.mods.waystones.api.event.WaystoneInitializedEvent;
import net.blay09.mods.waystones.core.PlayerWaystoneManager;
import net.blay09.mods.waystones.core.WaystoneManagerImpl;
import net.blay09.mods.waystones.core.WaystoneSyncManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import javax.annotation.Nullable;

/** Shared rules of the Black Market Waystone: fixed name, lookup, and who may teleport to it. */
public final class BlackMarket {
    public static final String NAME = "Black Market Waystone";

    private BlackMarket() {}

    public static void register() {
        // also covers waystones that nobody placed by hand (/setblock, structures)
        Balm.getEvents().onEvent(WaystoneInitializedEvent.class, event -> {
            Waystone waystone = event.getWaystone();
            MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
            ServerLevel level = server == null ? null : server.getLevel(waystone.getDimension());
            if (level != null && level.isLoaded(waystone.getPos()) && isBlock(level, waystone.getPos())) {
                ensureName(server, waystone);
            }
        });
    }

    private static boolean isBlock(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getBlock() instanceof BlackMarketWaystoneBlock
                || level.getBlockState(pos.below()).getBlock() instanceof BlackMarketWaystoneBlock;
    }

    public static boolean isBlackMarket(@Nullable MinecraftServer server, @Nullable Waystone waystone) {
        if (server == null || waystone == null || !waystone.isValid()) return false;
        // the name is fixed; cheap pre-filter, because the block check loads the waystone's chunk
        if (!NAME.equals(waystone.getName().getString())) return false;
        ServerLevel level = server.getLevel(waystone.getDimension());
        return level != null && isBlock(level, waystone.getPos());
    }

    public static void ensureName(MinecraftServer server, Waystone waystone) {
        if (waystone instanceof MutableWaystone mutable && !NAME.equals(waystone.getName().getString())) {
            mutable.setName(Component.literal(NAME));
            WaystoneManagerImpl.get(server).updateWaystone(waystone);
        }
    }

    /** Makes the runes glow and the name / map waypoint show up for this player. Never makes it a menu target. */
    public static void discover(ServerPlayer player, Waystone waystone) {
        if (PlayerWaystoneManager.isWaystoneActivated(player, waystone)) return;
        PlayerWaystoneManager.activateWaystone(player, waystone);
        WaystoneSyncManager.sendActivatedWaystones(player);
    }

    /** Where a scroll leads: the nearest Black Market Waystone in the player's dimension, else one in another dimension. */
    @Nullable
    public static Waystone findTarget(ServerPlayer player) {
        Waystone best = null;
        double bestDist = Double.MAX_VALUE;
        for (Waystone w : WaystoneManagerImpl.get(player.server).getWaystonesByType(WaystoneTypes.WAYSTONE).toList()) {
            if (!isBlackMarket(player.server, w)) continue;
            boolean here = w.getDimension().equals(player.level().dimension());
            double dist = here ? w.getPos().distToCenterSqr(player.position()) : Double.MAX_VALUE;
            if (best == null || dist < bestDist) {
                best = w;
                bestDist = dist;
            }
        }
        return best;
    }
}
