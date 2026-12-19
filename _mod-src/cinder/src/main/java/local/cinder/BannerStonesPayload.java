package local.cinder;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Server -> client: every Banner Stone of the world with its owner, for the map waypoints.
 * Sent on login and whenever a stone is added/removed or changes owner.
 */
public record BannerStonesPayload(List<Entry> stones) implements CustomPacketPayload {
    public static final Type<BannerStonesPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "banner_stones"));

    /**
     * owner: team ordinal, or -1 when nobody has captured it, or no candle is lit.
     * unlitCandle: item id of an extinguished candle on/under the stone, "" if there is none (or it burns).
     */
    public record Entry(ResourceLocation dimension, BlockPos pos, int owner, String unlitCandle) {
        public static final StreamCodec<ByteBuf, Entry> CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, Entry::dimension,
                BlockPos.STREAM_CODEC, Entry::pos,
                ByteBufCodecs.VAR_INT, e -> e.owner + 1,
                ByteBufCodecs.STRING_UTF8, Entry::unlitCandle,
                (dim, pos, owner, candle) -> new Entry(dim, pos, owner - 1, candle));

        @Nullable
        public CinderTeam team() {
            return owner >= 0 && owner < CinderTeam.values().length ? CinderTeam.values()[owner] : null;
        }
    }

    public static final StreamCodec<ByteBuf, BannerStonesPayload> CODEC =
            Entry.CODEC.apply(ByteBufCodecs.list()).map(BannerStonesPayload::new, BannerStonesPayload::stones);

    // ---- server ----

    private static List<Entry> lastSent = List.of();

    /** Current list from the zone data (banner counts of unloaded stones are the last known ones). */
    public static BannerStonesPayload snapshot(MinecraftServer server) {
        ZoneData data = ZoneData.get(server);
        List<Entry> list = new ArrayList<>();
        for (ZoneData.Zone zone : data.zones()) {
            if (zone.anchorKind() != ZoneData.Anchor.BANNER_STONE || zone.anchor() == null) continue;
            int[] counts = data.bannerCounts(zone);
            CinderTeam holder = BannerStoneBlock.ownerOf(counts);
            int owner = holder == null ? -1 : holder.ordinal();
            // the owner is only shown on the map while lit candles sit on or under the stone
            CandleState candles = candles(server, zone);
            if (!candles.lit()) owner = -1;
            list.add(new Entry(zone.dimension().location(), zone.anchor(), owner, candles.unlitItem()));
        }
        list.sort((a, b) -> a.dimension().equals(b.dimension())
                ? Long.compare(a.pos().asLong(), b.pos().asLong())
                : a.dimension().toString().compareTo(b.dimension().toString()));
        return new BannerStonesPayload(List.copyOf(list));
    }

    /** Last known candle state per stone (dimension + pos), for stones in unloaded chunks. Not saved: unknown = unlit. */
    private static final java.util.Map<String, CandleState> LAST_CANDLES = new java.util.HashMap<>();

    /** lit: a candle on/under the stone burns. unlitItem: item of an extinguished one ("" if none or one burns). */
    private record CandleState(boolean lit, String unlitItem) {
        static final CandleState NONE = new CandleState(false, "");
    }

    private static CandleState candles(MinecraftServer server, ZoneData.Zone zone) {
        BlockPos pos = zone.anchor();
        String key = zone.dimension().location() + "|" + pos.asLong();
        net.minecraft.server.level.ServerLevel level = server.getLevel(zone.dimension());
        if (level != null && level.isLoaded(pos)) {
            CandleState state = CandleState.NONE;
            for (BlockPos p : new BlockPos[]{pos.below(), pos.above()}) {
                net.minecraft.world.level.block.state.BlockState bs = level.getBlockState(p);
                if (!isCandle(bs)) continue;
                if (bs.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT)) {
                    state = new CandleState(true, "");
                    break;
                }
                if (state.unlitItem().isEmpty()) {
                    var item = bs.getBlock().asItem();
                    String id = item == net.minecraft.world.item.Items.AIR ? "minecraft:candle"
                            : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString();
                    state = new CandleState(false, id);
                }
            }
            LAST_CANDLES.put(key, state);
            return state;
        }
        return LAST_CANDLES.getOrDefault(key, CandleState.NONE);
    }

    /** Vanilla candles / candle cakes and Supplementaries candle holders: any block with "candle" in its id and a lit property. */
    private static boolean isCandle(net.minecraft.world.level.block.state.BlockState state) {
        return state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT)
                && net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().contains("candle");
    }

    /** Called after every banner recount: sends the list to everyone when it changed. */
    public static void syncIfChanged(MinecraftServer server) {
        BannerStonesPayload now = snapshot(server);
        if (!now.stones().equals(lastSent)) {
            lastSent = now.stones();
            PacketDistributor.sendToAllPlayers(now);
        }
    }

    public static void sendTo(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, snapshot(player.server));
    }

    // ---- client ----

    /** Last list received; empty when not connected to a Cinder server. */
    public static volatile List<Entry> clientStones = List.of();
    /** Bumped on every receive so the client can rebuild its waypoints. */
    public static volatile int clientVersion;

    public static void handle(BannerStonesPayload payload, IPayloadContext context) {
        clientStones = payload.stones();
        clientVersion++;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
