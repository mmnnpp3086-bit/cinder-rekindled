package local.cinder;

import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Everything around the team candle holders besides the block itself: settings, item rules and map waypoints. */
public final class GuardHolders {
    private GuardHolders() {}

    // ---------------------------------------------------------------- config (section "guards" of cinder-common.toml)

    static ModConfigSpec.IntValue COOLDOWN_SECONDS;
    static ModConfigSpec.BooleanValue AUTO_RESPAWN;
    static ModConfigSpec.BooleanValue RELIGHT_SKIPS_COOLDOWN;

    static void defineConfig(ModConfigSpec.Builder b) {
        b.push("guards");
        COOLDOWN_SECONDS = b.comment("Seconds until a fallen Armored Villager of a candle holder can return.")
                .defineInRange("respawnCooldownSeconds", 300, 0, 86400);
        AUTO_RESPAWN = b.comment("true = the guard returns by itself after the cooldown. false = its candle has to be lit again.")
                .define("autoRespawn", false);
        RELIGHT_SKIPS_COOLDOWN = b.comment("true = lighting the candle brings the guard back at once, even during the cooldown.")
                .define("relightSkipsCooldown", false);
        b.pop();
    }

    static long cooldownTicks() {
        return COOLDOWN_SECONDS.get() * 20L;
    }

    // ---------------------------------------------------------------- items

    /** Team of a team candle holder stack, null for anything else. */
    @Nullable
    public static CinderTeam teamOf(ItemStack stack) {
        return stack.getItem() instanceof BlockItem item && item.getBlock() instanceof GuardHolderBlock block ? block.team() : null;
    }

    /**
     * What a holder stack turns into in the inventory of a player of {@code playerTeam}, or null if it stays:
     * other teams' holders become Enemy Candle Holders, and an over cooldown is dropped so the stacks merge again.
     */
    @Nullable
    static ItemStack convert(ItemStack stack, @Nullable CinderTeam playerTeam, long gameTime) {
        CinderTeam team = teamOf(stack);
        if (team == null) return null;
        if (team != playerTeam) return new ItemStack(CinderRegistry.ENEMY_CANDLE_HOLDER.get(), stack.getCount());
        Long readyAt = stack.get(CinderRegistry.GUARD_READY_AT.get());
        if (readyAt == null || readyAt > gameTime) return null;
        ItemStack ready = stack.copy();
        ready.remove(CinderRegistry.GUARD_READY_AT.get());
        return ready;
    }

    // ---------------------------------------------------------------- placing

    /** Only inside the own team waystone zone or the zone of a Banner Stone captured by the own team; creative anywhere. */
    private static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getPlacedBlock().getBlock() instanceof GuardHolderBlock block)) return;
        ServerPlayer player = event.getEntity() instanceof ServerPlayer p ? p : null;
        if (player != null && (player.isCreative()
                || CinderTeam.of(player) == block.team() && inOwnTerritory(level, event.getPos(), block.team()))) return;
        event.setCanceled(true);
        if (player != null) {
            player.displayClientMessage(Component.literal("Guards can only be posted in your team's waystone area or a captured banner territory")
                    .withStyle(ChatFormatting.RED), true);
            // the client already took the item out of the hand
            player.inventoryMenu.sendAllDataToRemote();
        }
    }

    static boolean inOwnTerritory(ServerLevel level, BlockPos pos, CinderTeam team) {
        ZoneData data = ZoneData.get(level.getServer());
        for (ZoneData.Zone zone : data.zones()) {
            if (!zone.containsBlock(level.dimension(), pos)) continue;
            if (zone.type() == ZoneData.ZoneType.PVPRAID) {
                if (zone.anchorKind() == ZoneData.Anchor.TEAM_WAYSTONE && zone.team() == team) return true;
            } else if (zone.type() == ZoneData.ZoneType.PVPADVENTURE) {
                // the zone's own stone, or for a hand-drawn zone the stones standing in it
                List<ZoneData.Zone> stones = zone.anchor() != null ? List.of(zone)
                        : data.anchoredInside(zone.dimension(), zone.min(), zone.max());
                for (ZoneData.Zone stone : stones) {
                    if (stone.anchorKind() == ZoneData.Anchor.BANNER_STONE
                            && BannerStoneBlock.ownerOf(data.bannerCounts(stone)) == team) return true;
                }
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- waypoints: server

    /** Last list sent to each online player. */
    private static final Map<UUID, List<Payload.Entry>> LAST_SENT = new HashMap<>();

    public static void register() {
        NeoForge.EVENT_BUS.addListener(GuardHolders::onPlace);
        NeoForge.EVENT_BUS.addListener(GuardHolders::onServerTick);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> LAST_SENT.remove(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> LAST_SENT.remove(e.getEntity().getUUID()));
    }

    /** Once per second: every player gets the holders of their own team if something changed (also after a team change). */
    private static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % 20 != 0) return;
        Map<CinderTeam, List<Payload.Entry>> perTeam = new java.util.EnumMap<>(CinderTeam.class);
        for (CinderTeam team : CinderTeam.values()) perTeam.put(team, new ArrayList<>());
        for (ServerLevel level : event.getServer().getAllLevels()) Data.get(level).collect(level, perTeam);
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            CinderTeam team = CinderTeam.of(player);
            List<Payload.Entry> list = team == null ? List.of() : perTeam.get(team);
            if (list.equals(LAST_SENT.get(player.getUUID())) || !player.connection.hasChannel(Payload.TYPE)) continue;
            LAST_SENT.put(player.getUUID(), list);
            PacketDistributor.sendToPlayer(player, new Payload(list));
        }
    }

    /** All team candle holders of one dimension, so the waypoints also work for unloaded chunks. */
    static final class Data extends SavedData {
        private static final String NAME = "cinder_guard_holders";

        private record Info(CinderTeam team, int candles, int lit) {}

        private final Map<Long, Info> holders = new java.util.TreeMap<>();

        static Data get(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Data::new, Data::load, null), NAME);
        }

        void put(BlockPos pos, CinderTeam team, int candles, int lit) {
            Info info = new Info(team, candles, lit);
            if (!info.equals(holders.put(pos.asLong(), info))) setDirty();
        }

        void remove(BlockPos pos) {
            if (holders.remove(pos.asLong()) != null) setDirty();
        }

        private void collect(ServerLevel level, Map<CinderTeam, List<Payload.Entry>> perTeam) {
            // e.g. removed with an editor that skips block updates
            if (holders.keySet().removeIf(l -> level.isLoaded(BlockPos.of(l))
                    && !(level.getBlockState(BlockPos.of(l)).getBlock() instanceof GuardHolderBlock))) setDirty();
            holders.forEach((pos, info) -> perTeam.get(info.team()).add(
                    new Payload.Entry(level.dimension().location(), BlockPos.of(pos), info.team().ordinal(), info.candles(), info.lit())));
        }

        private static Data load(CompoundTag tag, HolderLookup.Provider registries) {
            Data d = new Data();
            long[] positions = tag.getLongArray("positions");
            int[] infos = tag.getIntArray("infos");
            for (int i = 0; i < positions.length && i * 3 + 2 < infos.length; i++) {
                int team = infos[i * 3];
                if (team < 0 || team >= CinderTeam.values().length) continue;
                d.holders.put(positions[i], new Info(CinderTeam.values()[team], infos[i * 3 + 1], infos[i * 3 + 2]));
            }
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            long[] positions = new long[holders.size()];
            int[] infos = new int[holders.size() * 3];
            int i = 0;
            for (Map.Entry<Long, Info> e : holders.entrySet()) {
                positions[i] = e.getKey();
                infos[i * 3] = e.getValue().team().ordinal();
                infos[i * 3 + 1] = e.getValue().candles();
                infos[i * 3 + 2] = e.getValue().lit();
                i++;
            }
            tag.putLongArray("positions", positions);
            tag.putIntArray("infos", infos);
            return tag;
        }
    }

    // ---------------------------------------------------------------- waypoints: payload + client

    /** Server -> client: the candle holders of the player's own team. */
    public record Payload(List<Entry> holders) implements CustomPacketPayload {
        public static final Type<Payload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "guard_holders"));

        public record Entry(ResourceLocation dimension, BlockPos pos, int teamOrdinal, int candles, int lit) {
            public static final StreamCodec<ByteBuf, Entry> CODEC = StreamCodec.composite(
                    ResourceLocation.STREAM_CODEC, Entry::dimension, BlockPos.STREAM_CODEC, Entry::pos,
                    ByteBufCodecs.VAR_INT, Entry::teamOrdinal, ByteBufCodecs.VAR_INT, Entry::candles,
                    ByteBufCodecs.VAR_INT, Entry::lit, Entry::new);

            public CinderTeam team() {
                return CinderTeam.values()[Math.floorMod(teamOrdinal, CinderTeam.values().length)];
            }
        }

        public static final StreamCodec<ByteBuf, Payload> CODEC =
                Entry.CODEC.apply(ByteBufCodecs.list()).map(Payload::new, Payload::holders);

        public static volatile List<Entry> clientHolders = List.of();
        /** Bumped on every receive so the client can rebuild its waypoints. */
        public static volatile int clientVersion;

        public static void handle(Payload payload, IPayloadContext context) {
            setClient(payload.holders());
        }

        public static void setClient(List<Entry> holders) {
            clientHolders = holders;
            clientVersion++;
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
