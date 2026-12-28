package local.cinder;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server side of the ornithopter sound: tells every player within {@link #RANGE} blocks where each
 * {@link OrnithopterSoundBlock} is. Neither the entity tracking range nor the render distance matter, because the
 * client gets the position by itself. The loops are played by {@link OrnithopterSoundClient}.
 */
public final class OrnithopterSounds {
    public static final double RANGE = 3000;
    /** Distance stages of the sound, each has its own loop (sounds/ornithopter/<name>.ogg). */
    static final String[] STAGES = {"close", "near", "mid", "far", "distant", "horizon"};
    /** Distance in blocks at which only the loop of that stage is heard, in between they are blended. */
    static final double[] STAGE_DISTANCES = {12, 50, 160, 420, 1000, 2100};
    /** Ticks between two positions of a moving source. */
    private static final int MOVE_INTERVAL = 2;
    /** A source that stands still is repeated this often, the client drops it after {@link OrnithopterSoundClient#TIMEOUT} ticks. */
    private static final int KEEP_ALIVE = 20;
    private static final boolean SABLE = ModList.get().isLoaded("sable");

    private OrnithopterSounds() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(OrnithopterSounds::onLevelTick);
    }

    static void add(ServerLevel level, BlockPos pos) {
        Sources sources = Sources.of(level);
        if (SABLE && Ships.isPlot(level, pos)) {
            sources.onShips.add(pos.asLong());
        } else if (sources.inWorld.add(pos.asLong())) {
            sources.setDirty();
        }
    }

    private static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % MOVE_INTERVAL != 0) return;
        Sources sources = Sources.of(level);
        if (sources.inWorld.isEmpty() && sources.onShips.isEmpty() && sources.sent.isEmpty()) return;

        Set<Long> alive = new HashSet<>();
        for (LongIterator it = sources.inWorld.iterator(); it.hasNext();) {
            long key = it.nextLong();
            BlockPos pos = BlockPos.of(key);
            // an unloaded block is still there, and has to be heard from outside of the simulation distance
            if (level.isLoaded(pos) && !isSource(level, pos)) {
                it.remove();
                sources.setDirty();
            } else {
                alive.add(key);
                send(level, sources, key, Vec3.atCenterOf(pos));
            }
        }
        for (LongIterator it = sources.onShips.iterator(); it.hasNext();) {
            long key = it.nextLong();
            BlockPos pos = BlockPos.of(key);
            Vec3 at = SABLE && isSource(level, pos) ? Ships.toWorld(level, pos) : null;
            if (at == null) {
                it.remove();        // ship gone or unloaded, onLoad adds it again
            } else {
                alive.add(key);
                send(level, sources, key, at);
            }
        }
        // sources that vanished
        sources.sent.keySet().removeIf(key -> {
            if (alive.contains(key)) return false;
            for (UUID id : sources.sent.get(key).listeners) {
                if (level.getPlayerByUUID(id) instanceof ServerPlayer player) stop(player, key);
            }
            return true;
        });
    }

    private static boolean isSource(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).is(CinderRegistry.ORNITHOPTER_SOUND.get());
    }

    private static void send(ServerLevel level, Sources sources, long key, Vec3 at) {
        Sent sent = sources.sent.computeIfAbsent(key, k -> new Sent());
        long time = level.getGameTime();
        boolean moved = sent.at == null || sent.at.distanceToSqr(at) > 1.0E-4;
        // one more packet after the last movement, so that the client knows that it stopped
        boolean update = moved || sent.moving || time - sent.time >= KEEP_ALIVE;
        if (update) {
            sent.at = at;
            sent.time = time;
            sent.moving = moved;
        }
        for (ServerPlayer player : level.players()) {
            boolean listening = sent.listeners.contains(player.getUUID());
            if (player.position().distanceToSqr(at) <= RANGE * RANGE) {
                if ((update || !listening) && player.connection.hasChannel(Payload.TYPE)) {
                    PacketDistributor.sendToPlayer(player, new Payload(key, true, at.x, at.y, at.z));
                    sent.listeners.add(player.getUUID());
                }
            } else if (listening) {
                sent.listeners.remove(player.getUUID());
                stop(player, key);
            }
        }
    }

    private static void stop(ServerPlayer player, long key) {
        PacketDistributor.sendToPlayer(player, new Payload(key, false, 0, 0, 0));
    }

    private static final class Sent {
        Vec3 at;
        long time;
        boolean moving;
        final Set<UUID> listeners = new HashSet<>();
    }

    /** Known blocks of a level. Only those in the world are saved, blocks on ships report themselves when the ship loads. */
    static final class Sources extends SavedData {
        private static final String NAME = "cinder_ornithopter_sounds";
        final LongSet inWorld = new LongOpenHashSet();
        final LongSet onShips = new LongOpenHashSet();
        final Map<Long, Sent> sent = new HashMap<>();

        static Sources of(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(new Factory<>(Sources::new, Sources::load, null), NAME);
        }

        private static Sources load(CompoundTag tag, HolderLookup.Provider registries) {
            Sources sources = new Sources();
            for (long key : tag.getLongArray("blocks")) sources.inWorld.add(key);
            return sources;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putLongArray("blocks", inWorld.toLongArray());
            return tag;
        }
    }

    /** All calls into Sable, only loaded with Create Aeronautics. */
    private static final class Ships {
        static boolean isPlot(ServerLevel level, BlockPos pos) {
            return dev.ryanhcode.sable.companion.SableCompanion.INSTANCE.isInPlotGrid(level, pos);
        }

        /** World position of a block on a ship, null when the ship is not loaded. */
        static Vec3 toWorld(ServerLevel level, BlockPos pos) {
            var ship = dev.ryanhcode.sable.companion.SableCompanion.INSTANCE.getContaining(level, pos);
            return ship == null ? null : ship.logicalPose().transformPosition(Vec3.atCenterOf(pos));
        }
    }

    /** Position of a source, or its end. */
    public record Payload(long id, boolean playing, double x, double y, double z) implements CustomPacketPayload {
        public static final Type<Payload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "ornithopter_sound"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Payload> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeLong(p.id);
                    buf.writeBoolean(p.playing);
                    if (p.playing) {
                        buf.writeDouble(p.x);
                        buf.writeDouble(p.y);
                        buf.writeDouble(p.z);
                    }
                },
                buf -> {
                    long id = buf.readLong();
                    return buf.readBoolean() ? new Payload(id, true, buf.readDouble(), buf.readDouble(), buf.readDouble())
                            : new Payload(id, false, 0, 0, 0);
                });

        public static void handle(Payload p, IPayloadContext context) {
            context.enqueueWork(() -> OrnithopterSoundClient.receive(p));
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
