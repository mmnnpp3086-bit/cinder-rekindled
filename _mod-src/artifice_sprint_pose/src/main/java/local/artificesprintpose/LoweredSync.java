package local.artificesprintpose;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Shares the manual weapon lowering (WeaponLower) with the other players:
 * client -> server -> every other client. Loaded on both sides, so no client classes in here.
 * The payloads are optional: without this version on the server (or on another client) nothing breaks,
 * the lowering is just not visible to others.
 */
@Mod(SprintPoseMod.MOD_ID)
public final class LoweredSync {
    /** Client -> server: the sender lowered / raised the gun. */
    public record SetLowered(boolean lowered) implements CustomPacketPayload {
        public static final Type<SetLowered> TYPE = new Type<>(id("set_lowered"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SetLowered> CODEC =
                StreamCodec.composite(ByteBufCodecs.BOOL, SetLowered::lowered, SetLowered::new);

        @Override
        public Type<SetLowered> type() { return TYPE; }
    }

    /** Server -> client: the player with this entity id has the gun lowered / raised. */
    public record PlayerLowered(int entityId, boolean lowered) implements CustomPacketPayload {
        public static final Type<PlayerLowered> TYPE = new Type<>(id("player_lowered"));
        public static final StreamCodec<RegistryFriendlyByteBuf, PlayerLowered> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, PlayerLowered::entityId,
                        ByteBufCodecs.BOOL, PlayerLowered::lowered, PlayerLowered::new);

        @Override
        public Type<PlayerLowered> type() { return TYPE; }
    }

    // Two separate sets: in singleplayer / LAN, server and client share this class.
    private static final Set<UUID> SERVER_LOWERED = new HashSet<>();
    private static final IntSet CLIENT_LOWERED = new IntOpenHashSet();

    public LoweredSync(IEventBus modBus) {
        modBus.addListener(LoweredSync::registerPayloads);
        NeoForge.EVENT_BUS.addListener(LoweredSync::onStartTracking);
        NeoForge.EVENT_BUS.addListener(LoweredSync::onLogout);
        NeoForge.EVENT_BUS.addListener(LoweredSync::onServerStopped);
        NeoForge.EVENT_BUS.addListener(RaisedGunSlowdown::onPlayerTick);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(SprintPoseMod.MOD_ID, path);
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional()
                .playToServer(SetLowered.TYPE, SetLowered.CODEC, LoweredSync::handleOnServer)
                .playToClient(PlayerLowered.TYPE, PlayerLowered.CODEC, LoweredSync::handleOnClient);
    }

    // ---- server ----

    private static void handleOnServer(SetLowered payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer sender)) return;
        boolean changed = payload.lowered()
                ? SERVER_LOWERED.add(sender.getUUID())
                : SERVER_LOWERED.remove(sender.getUUID());
        if (!changed) return;
        for (ServerPlayer other : sender.server.getPlayerList().getPlayers()) {
            if (other != sender) send(other, sender);
        }
    }

    static boolean isLoweredOnServer(ServerPlayer player) {
        return SERVER_LOWERED.contains(player.getUUID());
    }

    /** Late joiners, dimension changes, coming into range: always send the current state. */
    private static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof ServerPlayer target) {
            send(viewer, target);
        }
    }

    private static void send(ServerPlayer viewer, ServerPlayer target) {
        if (!viewer.connection.hasChannel(PlayerLowered.TYPE)) return;
        PacketDistributor.sendToPlayer(viewer,
                new PlayerLowered(target.getId(), SERVER_LOWERED.contains(target.getUUID())));
    }

    private static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) SERVER_LOWERED.remove(player.getUUID());
    }

    private static void onServerStopped(ServerStoppedEvent event) {
        SERVER_LOWERED.clear();
    }

    // ---- client ----

    private static void handleOnClient(PlayerLowered payload, IPayloadContext context) {
        if (payload.lowered()) CLIENT_LOWERED.add(payload.entityId());
        else CLIENT_LOWERED.remove(payload.entityId());
    }

    /** Client side: true while another player reported a lowered gun. */
    static boolean isOtherLowered(int entityId) {
        return CLIENT_LOWERED.contains(entityId);
    }

    static void clearClient() {
        CLIENT_LOWERED.clear();
    }
}
