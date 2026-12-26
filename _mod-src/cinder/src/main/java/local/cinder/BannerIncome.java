package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ModConfigSpec;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Banner Stone income: every captured Banner Stone counts (see {@link BannerStoneBlock#BANNERS_TO_CAPTURE}).
 * Once a team holds enough stones for a tier, it gets that tier's amount of emeralds every minute, dropped at
 * one of its team waystones. No captured stone = no emeralds. Reaching a new tier is announced to everyone.
 * <p>
 * Tiers are set in {@code config/cinder-common.toml} ({@code stoneIncome.stoneThresholds} and
 * {@code stoneIncome.emeraldsPerMinute}, same order, same length). The section is deliberately not the old
 * {@code bannerIncome}, so config files from before the change cannot bring the old tiers back.
 */
public final class BannerIncome {
    private BannerIncome() {}

    // ---------------------------------------------------------------- config

    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.ConfigValue<List<? extends Integer>> THRESHOLDS;
    private static final ModConfigSpec.ConfigValue<List<? extends Integer>> EMERALDS;
    private static final ModConfigSpec.IntValue INTERVAL_SECONDS;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("stoneIncome");
        THRESHOLDS = b.comment("Captured Banner Stones a team needs for each tier (ascending).")
                .defineList("stoneThresholds", List.of(1, 2, 4, 8, 16, 32), () -> 1,
                        o -> o instanceof Number n && n.intValue() > 0);
        EMERALDS = b.comment("Emeralds per intervalSeconds for each tier (same order as stoneThresholds; last = max). Paid out one by one, evenly spread.")
                .defineList("emeraldsPerMinute", List.of(1, 2, 4, 8, 16, 32), () -> 1,
                        o -> o instanceof Number n && n.intValue() >= 0);
        INTERVAL_SECONDS = b.comment("Time span in seconds that emeraldsPerMinute refers to (60 = per minute).")
                .defineInRange("intervalSeconds", 60, 1, 3600);
        b.pop();
        GuardHolders.defineConfig(b);
        SPEC = b.build();
    }

    // ---------------------------------------------------------------- state (memory only)

    /** Tier per team (0 = no income), last seen. Null until the first update after a server start. */
    @Nullable private static int[] lastTier;
    /** Emeralds that could not be dropped yet because the team waystone's chunk was unloaded. */
    private static final int[] pending = new int[CinderTeam.values().length];
    /** Fraction of the next emerald earned so far per team. */
    private static final double[] progress = new double[CinderTeam.values().length];

    /** Called every 5 ticks, right after {@link GameManager#updateBanners}. */
    public static void update(MinecraftServer server) {
        int[] stones = capturedStones(server);
        int[] tiers = new int[CinderTeam.values().length];
        for (CinderTeam team : CinderTeam.values()) {
            tiers[team.ordinal()] = tierFor(stones[team.ordinal()]);
        }
        if (lastTier != null) {
            for (CinderTeam team : CinderTeam.values()) {
                int tier = tiers[team.ordinal()];
                if (tier > lastTier[team.ordinal()]) announce(server, team, tier);
            }
        }
        lastTier = tiers;

        // spread evenly: e.g. 2 per interval -> one every interval/2, 4 -> one every interval/4, ...
        double intervalTicks = INTERVAL_SECONDS.get() * 20.0;
        for (CinderTeam team : CinderTeam.values()) {
            int i = team.ordinal();
            int rate = emeraldsFor(tiers[i]);
            if (rate <= 0) {
                progress[i] = 0;
            } else {
                progress[i] += rate * 5 / intervalTicks;
                int whole = (int) (progress[i] + 1e-9);
                if (whole > 0) {
                    progress[i] -= whole;
                    pending[i] += whole;
                }
            }
            if (pending[i] > 0) pending[i] = dropAtBase(server, team, pending[i]);
        }
    }

    // ---------------------------------------------------------------- tiers

    /** Captured Banner Stones per team (unloaded stones count with their last known banners). */
    private static int[] capturedStones(MinecraftServer server) {
        int[] stones = new int[CinderTeam.values().length];
        ZoneData data = ZoneData.get(server);
        for (ZoneData.Zone zone : data.zones()) {
            if (zone.anchorKind() != ZoneData.Anchor.BANNER_STONE || zone.anchor() == null) continue;
            CinderTeam owner = BannerStoneBlock.ownerOf(data.bannerCounts(zone));
            if (owner != null) stones[owner.ordinal()]++;
        }
        return stones;
    }

    /** 0 = below the first threshold, 1 = first tier, ... */
    private static int tierFor(int stones) {
        List<? extends Integer> thresholds = THRESHOLDS.get();
        int tiers = Math.min(thresholds.size(), EMERALDS.get().size());
        int tier = 0;
        for (int i = 0; i < tiers; i++) {
            if (stones >= ((Number) thresholds.get(i)).intValue()) tier = i + 1;
        }
        return tier;
    }

    private static int emeraldsFor(int tier) {
        return tier <= 0 ? 0 : ((Number) EMERALDS.get().get(tier - 1)).intValue();
    }

    private static void announce(MinecraftServer server, CinderTeam team, int tier) {
        int stones = ((Number) THRESHOLDS.get().get(tier - 1)).intValue();
        boolean max = tier >= Math.min(THRESHOLDS.get().size(), EMERALDS.get().size());
        Component msg = Component.literal("Team ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(team.teamName).withStyle(team.color))
                .append(Component.literal(" captured " + stones + (stones == 1 ? " Banner Stone! " : " Banner Stones! ")).withStyle(ChatFormatting.GRAY))
                .append(Component.literal(emeraldsFor(tier) + (emeraldsFor(tier) == 1 ? " Emerald/min" : " Emeralds/min") + (max ? " (max)" : ""))
                        .withStyle(ChatFormatting.GREEN));
        server.getPlayerList().broadcastSystemMessage(msg, false);
    }

    // ---------------------------------------------------------------- drops

    /**
     * Drops {@code amount} emeralds on top of the team's first loaded team waystone.
     * Returns what is left over (chunk unloaded -> kept for the next payout; no waystone at all -> lost).
     */
    private static int dropAtBase(MinecraftServer server, CinderTeam team, int amount) {
        if (amount <= 0) return 0;
        boolean anyWaystone = false;
        for (ZoneData.Zone zone : ZoneData.get(server).zones()) {
            if (zone.anchorKind() != ZoneData.Anchor.TEAM_WAYSTONE || zone.anchor() == null) continue;
            ServerLevel level = server.getLevel(zone.dimension());
            if (level == null) continue;
            BlockPos pos = zone.anchor();
            if (!level.isLoaded(pos)) {
                // probably still there, just unloaded (zone names start with e.g. "lime_waystone_")
                if (zone.name().startsWith(team.waystoneId() + "_")) anyWaystone = true;
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof TeamWaystoneBlock block) || block.getTeam() != team) continue;

            int left = amount;
            while (left > 0) {
                int n = Math.min(left, Items.EMERALD.getDefaultMaxStackSize());
                ItemEntity item = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 2.3, pos.getZ() + 0.5,
                        new ItemStack(Items.EMERALD, n));
                item.setUnlimitedLifetime();
                level.addFreshEntity(item);
                left -= n;
            }
            return 0;
        }
        return anyWaystone ? amount : 0;
    }
}
