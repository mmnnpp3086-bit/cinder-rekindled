package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Create's Desk Bell as a team alarm: only placeable inside the own team waystone zone, one ring per
 * minute and bell, and a ring outlines every player within {@link #GLOW_RANGE} blocks for the ringer's team.
 * Ringing is hooked in {@link local.cinder.mixin.DeskBellBlockMixin}; the sound is done by cinder_arms.
 */
public final class BellAlarm {
    public static final ResourceLocation BELL = ResourceLocation.fromNamespaceAndPath("create", "desk_bell");
    public static final long COOLDOWN_MS = 60_000;
    public static final double GLOW_RANGE = 128;
    public static final int GLOW_MS = 15_000;

    /** Bell position -> System.currentTimeMillis() when it can be rung again. */
    private static final Map<GlobalPos, Long> READY_AT = new HashMap<>();

    private BellAlarm() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(BellAlarm::onPlace);
    }

    public static boolean isBell(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(BELL);
    }

    // ---------------------------------------------------------------- placing

    private static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !isBell(event.getPlacedBlock())) return;
        ServerPlayer player = event.getEntity() instanceof ServerPlayer p ? p : null;
        if (player != null && player.isCreative()) return;
        if (inOwnTerritory(level, event.getPos(), CinderTeam.of(player))) return;

        event.setCanceled(true);
        if (player != null) {
            player.displayClientMessage(Component.literal("You can only place this bell in your own team's waystone area!")
                    .withStyle(ChatFormatting.RED), true);
            // the client already took the bell out of the hand
            player.inventoryMenu.sendAllDataToRemote();
        }
    }

    /** True if the block lies inside a team waystone zone of this team. */
    private static boolean inOwnTerritory(ServerLevel level, BlockPos pos, @Nullable CinderTeam team) {
        if (team == null) return false;
        for (ZoneData.Zone zone : ZoneData.get(level.getServer()).zones()) {
            if (zone.type() == ZoneData.ZoneType.PVPRAID && zone.anchorKind() == ZoneData.Anchor.TEAM_WAYSTONE
                    && zone.team() == team && zone.containsBlock(level.dimension(), pos)) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- ringing

    /** False while the bell is on cooldown; tells the player (if any) how long it still takes. */
    public static boolean canRing(Level level, BlockPos pos, @Nullable Player player) {
        Long readyAt = READY_AT.get(GlobalPos.of(level.dimension(), pos));
        long left = readyAt == null ? 0 : readyAt - System.currentTimeMillis();
        if (left <= 0) return true;
        if (player != null) {
            player.displayClientMessage(Component.literal("This bell is on cooldown (" + (left + 999) / 1000 + "s)")
                    .withStyle(ChatFormatting.RED), true);
        }
        return false;
    }

    /** Starts the cooldown and outlines players. Automation (a Deployer) only makes the bell sound. */
    public static void onRung(ServerLevel level, BlockPos pos, @Nullable Player ringer) {
        long now = System.currentTimeMillis();
        READY_AT.values().removeIf(readyAt -> readyAt <= now);
        READY_AT.put(GlobalPos.of(level.dimension(), pos.immutable()), now + COOLDOWN_MS);

        CinderTeam team = ringer instanceof FakePlayer ? null : CinderTeam.of(ringer);
        if (team == null) return;
        Vec3 bell = Vec3.atCenterOf(pos);
        if (ModList.get().isLoaded("sable")) bell = SableShips.toWorld(level, bell);

        List<UUID> seen = playersNear(level, bell);
        if (seen.isEmpty()) return;
        BellGlowPayload payload = new BellGlowPayload(seen, GLOW_MS);
        for (ServerPlayer member : level.getServer().getPlayerList().getPlayers()) {
            if (CinderTeam.of(member) == team && member.connection.hasChannel(BellGlowPayload.TYPE)) {
                PacketDistributor.sendToPlayer(member, payload);
            }
        }
    }

    /** Players of all teams around the bell. */
    private static List<UUID> playersNear(ServerLevel level, Vec3 bell) {
        return level.players().stream()
                .filter(p -> !p.isSpectator() && p.isAlive() && p.position().distanceToSqr(bell) <= GLOW_RANGE * GLOW_RANGE)
                .map(ServerPlayer::getUUID)
                .toList();
    }

    /** Only loaded when Sable is installed: a bell on a ship has its block far away from where it is seen. */
    private static final class SableShips {
        static Vec3 toWorld(ServerLevel level, Vec3 pos) {
            return dev.ryanhcode.sable.Sable.HELPER.projectOutOfSubLevel(level, pos);
        }
    }
}
