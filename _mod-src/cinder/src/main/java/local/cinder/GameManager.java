package local.cinder;

import net.blay09.mods.waystones.api.Waystone;
import net.blay09.mods.waystones.api.WaystoneTeleportContext;
import net.blay09.mods.waystones.api.event.BuildWaystoneSelectionMenuEvent;
import net.blay09.mods.waystones.api.event.WaystoneTeleportEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.ScoreAccess;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.Team;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class GameManager {
    /** Dummy objective holding the points; holders are the team names ("Blue", "Red", ...). */
    public static final String OBJECTIVE = "cinder_points";

    private GameManager() {}

    // ---------------------------------------------------------------- teams

    /** Creates the four teams if missing and (re)applies colour + rules. Runs on every server start. */
    public static void setupTeams(MinecraftServer server) {
        Scoreboard scoreboard = server.getScoreboard();
        for (CinderTeam t : CinderTeam.values()) {
            PlayerTeam team = scoreboard.getPlayerTeam(t.teamName);
            if (team == null) {
                team = scoreboard.addPlayerTeam(t.teamName);
            }
            team.setDisplayName(Component.literal(t.teamName));
            team.setColor(t.color);
            team.setCollisionRule(Team.CollisionRule.ALWAYS);
            team.setDeathMessageVisibility(Team.Visibility.HIDE_FOR_OTHER_TEAMS);
            team.setAllowFriendlyFire(true);
            team.setNameTagVisibility(Team.Visibility.HIDE_FOR_OTHER_TEAMS);
            team.setSeeFriendlyInvisibles(true);
        }
        getObjective(scoreboard);
        getBannerObjective(scoreboard);
    }

    // ---------------------------------------------------------------- points

    private static Objective getObjective(Scoreboard scoreboard) {
        Objective objective = scoreboard.getObjective(OBJECTIVE);
        if (objective == null) {
            objective = scoreboard.addObjective(OBJECTIVE, ObjectiveCriteria.DUMMY,
                    Component.literal("Game Points"), ObjectiveCriteria.RenderType.INTEGER, true, null);
        }
        return objective;
    }

    public static int getPoints(MinecraftServer server, CinderTeam team) {
        Scoreboard scoreboard = server.getScoreboard();
        Objective objective = scoreboard.getObjective(OBJECTIVE);
        if (objective == null) return 0;
        ReadOnlyScoreInfo info = scoreboard.getPlayerScoreInfo(ScoreHolder.forNameOnly(team.teamName), objective);
        return info == null ? 0 : info.value();
    }

    public static void addPoint(MinecraftServer server, CinderTeam team) {
        Scoreboard scoreboard = server.getScoreboard();
        ScoreAccess score = scoreboard.getOrCreatePlayerScore(ScoreHolder.forNameOnly(team.teamName), getObjective(scoreboard));
        score.set(score.get() + 1);
        syncScores(server);
    }

    // ---------------------------------------------------------------- active banners (hidden scoreboard)

    /** Hidden dummy objective (no display slot): number of team banners on Banner Stones per team. */
    public static final String BANNER_OBJECTIVE = "cinder_banners";

    private static Objective getBannerObjective(Scoreboard scoreboard) {
        Objective objective = scoreboard.getObjective(BANNER_OBJECTIVE);
        if (objective == null) {
            objective = scoreboard.addObjective(BANNER_OBJECTIVE, ObjectiveCriteria.DUMMY,
                    Component.literal("Active Banners"), ObjectiveCriteria.RenderType.INTEGER, true, null);
        }
        return objective;
    }

    /**
     * Recounts the team banners on every loaded Banner Stone (unloaded stones keep their last count)
     * and writes the totals into {@link #BANNER_OBJECTIVE}. Placing a banner raises its team's score,
     * removing it (breaking, explosion, stone removed, ...) lowers it again.
     * Also makes sure Banner Stones placed before the beam existed get their block entity.
     */
    public static void updateBanners(MinecraftServer server) {
        ZoneData data = ZoneData.get(server);
        int[] totals = new int[CinderTeam.values().length];
        for (ZoneData.Zone zone : data.zones()) {
            if (zone.anchorKind() != ZoneData.Anchor.BANNER_STONE || zone.anchor() == null) continue;
            BlockPos pos = zone.anchor();
            ServerLevel level = server.getLevel(zone.dimension());
            if (level != null && level.isLoaded(pos)) {
                BlockState state = level.getBlockState(pos);
                if (state.getBlock() instanceof BannerStoneBlock && level.getBlockEntity(pos) == null) {
                    level.setBlockEntity(new BannerStoneBlockEntity(pos, state));
                    level.sendBlockUpdated(pos, state, state, 3);
                }
                data.setBannerCounts(zone, BannerStoneBlock.bannerCounts(level, pos));
            }
            int[] counts = data.bannerCounts(zone);
            for (int i = 0; i < totals.length; i++) totals[i] += counts[i];
        }
        Scoreboard scoreboard = server.getScoreboard();
        Objective objective = getBannerObjective(scoreboard);
        for (CinderTeam team : CinderTeam.values()) {
            ScoreAccess score = scoreboard.getOrCreatePlayerScore(ScoreHolder.forNameOnly(team.teamName), objective);
            if (score.get() != totals[team.ordinal()]) score.set(totals[team.ordinal()]);
        }
    }

    public static ScoresPayload snapshot(MinecraftServer server) {
        return new ScoresPayload(
                getPoints(server, CinderTeam.BLUE),
                getPoints(server, CinderTeam.RED),
                getPoints(server, CinderTeam.LIME),
                getPoints(server, CinderTeam.ORANGE));
    }

    public static void syncScores(MinecraftServer server) {
        PacketDistributor.sendToAllPlayers(snapshot(server));
    }

    // ---------------------------------------------------------------- zones

    /**
     * Zone rules (see {@link ZoneData.ZoneType}):
     * <ul>
     *   <li>savezone: adventure for everyone, PvP off</li>
     *   <li>pvpadventure: adventure for everyone, PvP on (Banner Stone zones)</li>
     *   <li>pvpraid: adventure for enemy teams unless they have the Raid effect (team waystone zones)</li>
     * </ul>
     * Cinder puts players back into survival when they leave. Only players Cinder switched itself are
     * switched back, so manual /gamemode stays untouched.
     */
    public static void updateZones(MinecraftServer server) {
        ZoneData data = ZoneData.get(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            GameType mode = player.gameMode.getGameModeForPlayer();
            boolean managed = data.isManaged(player.getUUID());
            ZoneData.Zone zone = primaryZone(data, player);
            boolean restrict = restricts(zone, player);

            if (restrict && mode == GameType.SURVIVAL) {
                player.setGameMode(GameType.ADVENTURE);
                data.setManaged(player.getUUID(), true);
            } else if (!restrict && managed) {
                if (mode == GameType.ADVENTURE) {
                    player.setGameMode(GameType.SURVIVAL);
                }
                data.setManaged(player.getUUID(), false);
            } else if (managed && mode != GameType.ADVENTURE) {
                // someone changed the gamemode manually (e.g. creative) -> stop managing this player
                data.setManaged(player.getUUID(), false);
            }
            showTransition(data, player, zone);
            updateCameraLock(player, zone);
            StealGuard.sync(player);
        }
    }

    // ---------------------------------------------------------------- camera lock (F5 only in safe zones)

    /** Camera lock state last sent to each online player. */
    private static final Map<UUID, Boolean> LAST_CAMERA_LOCK = new HashMap<>();

    /** Forces first person outside of savezones; creative / spectator players are exempt. */
    private static void updateCameraLock(ServerPlayer player, @Nullable ZoneData.Zone zone) {
        boolean locked = !(zone != null && zone.type() == ZoneData.ZoneType.SAVEZONE)
                && !player.isCreative() && !player.isSpectator();
        Boolean previous = LAST_CAMERA_LOCK.put(player.getUUID(), locked);
        if (previous == null || previous != locked) {
            PacketDistributor.sendToPlayer(player, new CameraLockPayload(locked));
        }
    }

    // ---------------------------------------------------------------- transition messages

    /** Key of the zone each online player was last shown ("wild" = outside of all zones). */
    private static final Map<UUID, String> LAST_ZONE = new HashMap<>();

    /** Forget the shown zone, so the player sees the transition title again after joining / respawning. */
    public static void forgetPlayer(UUID player) {
        LAST_ZONE.remove(player);
        LAST_CAMERA_LOCK.remove(player);
    }

    /** Shows a short title whenever the player moves into another zone or back into Wild Territory. */
    private static void showTransition(ZoneData data, ServerPlayer player, @Nullable ZoneData.Zone zone) {
        // same kind of zone (e.g. savezone -> savezone) = no new title; pvpraid zones differ per owning team
        String key = zone == null ? "wild"
                : zone.type() == ZoneData.ZoneType.PVPRAID ? "pvpraid/" + zone.team()
                : zone.type().id();
        if (key.equals(LAST_ZONE.put(player.getUUID(), key))) return;

        Component title;
        Component subtitle;
        if (zone == null) {
            title = Component.literal("Wild Territory").withStyle(ChatFormatting.DARK_GREEN);
            subtitle = Component.literal("Survival \u00b7 PvP on").withStyle(ChatFormatting.GRAY);
        } else {
            switch (zone.type()) {
                case SAVEZONE -> {
                    title = Component.literal("Safe Zone").withStyle(ChatFormatting.GREEN);
                    subtitle = Component.literal("Adventure \u00b7 PvP off").withStyle(ChatFormatting.GRAY);
                }
                case PVPADVENTURE -> {
                    title = bannerZoneTitle(data, player.serverLevel(), zone);
                    subtitle = Component.literal("Adventure \u00b7 PvP on").withStyle(ChatFormatting.GRAY);
                }
                default -> { // PVPRAID
                    CinderTeam owner = zone.team();
                    title = owner == null
                            ? Component.literal("Raid Zone").withStyle(ChatFormatting.RED)
                            : Component.literal("Team ").withStyle(ChatFormatting.GRAY)
                                    .append(Component.literal(owner.teamName).withStyle(owner.color))
                                    .append(Component.literal("'s Territory").withStyle(ChatFormatting.GRAY));
                    if (owner != null && owner == CinderTeam.of(player)) {
                        subtitle = Component.literal("Home territory").withStyle(ChatFormatting.GRAY);
                    } else if (player.hasEffect(CinderRegistry.RAID)) {
                        subtitle = Component.literal("Raiding \u00b7 Survival \u00b7 PvP on").withStyle(ChatFormatting.RED);
                    } else {
                        subtitle = Component.literal("Adventure \u00b7 PvP on \u00b7 a Raid Potion lets you raid").withStyle(ChatFormatting.GRAY);
                    }
                }
            }
        }
        // drawn client-side by ZoneTitleOverlay at half the vanilla title size
        PacketDistributor.sendToPlayer(player, new ZoneTitlePayload(title, subtitle));
    }

    /** True if the entity stands inside any savezone. */
    public static boolean inSaveZone(MinecraftServer server, Entity entity) {
        ZoneData data = ZoneData.get(server);
        ResourceKey<Level> dim = entity.level().dimension();
        for (ZoneData.Zone zone : data.zones()) {
            if (zone.type() == ZoneData.ZoneType.SAVEZONE && zone.contains(dim, entity.getX(), entity.getY(), entity.getZ())) {
                return true;
            }
        }
        return false;
    }

    /** Savezones: players can't hurt other players (melee, projectiles, ...) if either of them is inside one. */
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer victim)) return;
        if (!(event.getSource().getEntity() instanceof Player attacker) || attacker == victim) return;
        MinecraftServer server = victim.server;
        if (inSaveZone(server, victim) || inSaveZone(server, attacker)) {
            event.setCanceled(true);
            attacker.displayClientMessage(Component.literal("PvP is disabled in the safe zone").withStyle(ChatFormatting.GREEN), true);
        }
    }

    /**
     * The zone the player is in. Priority when zones overlap: savezone, then pvpadventure, then pvpraid
     * (an enemy pvpraid zone wins over the player's own one). Null = Wild Territory (also inside wild zones).
     */
    @Nullable
    private static ZoneData.Zone primaryZone(ZoneData data, ServerPlayer player) {
        ResourceKey<Level> dim = player.level().dimension();
        CinderTeam playerTeam = CinderTeam.of(player);
        ZoneData.Zone adventure = null;
        ZoneData.Zone enemyRaid = null;
        ZoneData.Zone ownRaid = null;
        for (ZoneData.Zone zone : data.zones()) {
            if (!zone.contains(dim, player.getX(), player.getY(), player.getZ())) continue;
            switch (zone.type()) {
                case SAVEZONE -> {
                    return zone;
                }
                case PVPADVENTURE -> {
                    if (adventure == null) adventure = zone;
                }
                case WILD -> { } // same as outside of all zones
                case PVPRAID -> {
                    if (zone.team() != playerTeam) {
                        if (enemyRaid == null) enemyRaid = zone;
                    } else if (ownRaid == null) {
                        ownRaid = zone;
                    }
                }
            }
        }
        if (adventure != null) return adventure;
        return enemyRaid != null ? enemyRaid : ownRaid;
    }

    /** True if the zone forces this player into adventure mode. */
    private static boolean restricts(@Nullable ZoneData.Zone zone, ServerPlayer player) {
        if (zone == null) return false;
        return switch (zone.type()) {
            case SAVEZONE, PVPADVENTURE -> true;
            case WILD -> false;
            case PVPRAID -> zone.team() != CinderTeam.of(player) && !player.hasEffect(CinderRegistry.RAID);
        };
    }

    /** Title for a pvpadventure zone; the owner comes from its Banner Stone (or one inside the zone). */
    private static Component bannerZoneTitle(ZoneData data, ServerLevel level, ZoneData.Zone zone) {
        BlockPos stone = zone.anchorKind() == ZoneData.Anchor.BANNER_STONE ? zone.anchor() : null;
        if (stone == null) {
            for (ZoneData.Zone z : data.anchoredInside(zone.dimension(), zone.min(), zone.max())) {
                if (z.anchorKind() == ZoneData.Anchor.BANNER_STONE) {
                    stone = z.anchor();
                    break;
                }
            }
        }
        if (stone == null) {
            return Component.literal("PvP Zone").withStyle(ChatFormatting.GOLD);
        }
        boolean loaded = level.isLoaded(stone);
        CinderTeam owner = loaded ? BannerStoneBlock.owner(level, stone) : null;
        if (owner == null && loaded && BannerStoneBlock.isContested(level, stone)) {
            return Component.literal("Contested Banner Zone").withStyle(ChatFormatting.GOLD);
        }
        if (owner == null) {
            return Component.literal("Neutral Banner Zone").withStyle(ChatFormatting.GOLD);
        }
        return Component.literal("Team ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(owner.teamName).withStyle(owner.color))
                .append(Component.literal("'s Banner Zone").withStyle(ChatFormatting.GRAY));
    }

    // ---------------------------------------------------------------- waystones

    /** The team owning the waystone, or null if it is not a Cinder team waystone. */
    @Nullable
    public static CinderTeam teamOf(MinecraftServer server, @Nullable Waystone waystone) {
        if (waystone == null || !waystone.isValid()) return null;
        ServerLevel level = server.getLevel(waystone.getDimension());
        if (level == null) return null;
        BlockPos pos = waystone.getPos();
        for (BlockPos p : new BlockPos[]{pos, pos.below()}) {
            BlockState state = level.getBlockState(p);
            if (state.getBlock() instanceof TeamWaystoneBlock block) {
                return block.getTeam();
            }
        }
        return null;
    }

    /** True if the waystone is a Cinder Mid Waystone (which must never be a teleport target). */
    public static boolean isMidWaystone(@Nullable MinecraftServer server, @Nullable Waystone waystone) {
        if (server == null || waystone == null || !waystone.isValid()) return false;
        ServerLevel level = server.getLevel(waystone.getDimension());
        if (level == null) return false;
        BlockPos pos = waystone.getPos();
        return level.getBlockState(pos).getBlock() instanceof MidWaystoneBlock
                || level.getBlockState(pos.below()).getBlock() instanceof MidWaystoneBlock;
    }

    /**
     * Removes Mid Waystones, Black Market Waystones and other teams' waystones from every waystone selection menu
     * (waystones, scrolls, warp stones, ...). Creative players still see every team waystone.
     */
    public static void onBuildSelectionMenu(BuildWaystoneSelectionMenuEvent event) {
        Player player = event.getPlayer();
        MinecraftServer server = player.getServer();
        CinderTeam own = CinderTeam.of(player);
        boolean seeAll = player.isCreative() || player.isSpectator();
        event.getWaystones().removeIf(w -> {
            if (isMidWaystone(server, w) || BlackMarket.isBlackMarket(server, w)) return true;
            if (seeAll) return false;
            CinderTeam owner = teamOf(server, w);
            return owner != null && owner != own;
        });
    }

    /**
     * Waystones warp-requirement condition {@code target_is_own_team_waystone} (used in waystones-common.toml
     * warpRequirements to make teleports to the own team waystone free). Server: checks the block; client
     * (cost preview in the menu): team waystones are named after their team.
     */
    public static void registerWarpConditions() {
        net.blay09.mods.waystones.requirement.RequirementRegistry.registerConditionResolver(
                "target_is_own_team_waystone",
                net.blay09.mods.waystones.requirement.RequirementRegistry.NoParameter.class,
                (ctx, params) -> {
                    if (!(ctx.getEntity() instanceof Player player)) return false;
                    CinderTeam own = CinderTeam.of(player);
                    if (own == null) return false;
                    Waystone target = ctx.getTargetWaystone();
                    if (target == null) return false;
                    if (player.getServer() != null) {
                        return teamOf(player.getServer(), target) == own;
                    }
                    return own.teamName.equalsIgnoreCase(target.getName().getString());
                });
    }

    /** Players can only teleport TO a team waystone if they are in that team; nobody can teleport TO mid. */
    public static void onTeleportPre(WaystoneTeleportEvent.Pre event) {
        WaystoneTeleportContext ctx = event.getContext();
        if (!(ctx.getEntity() instanceof ServerPlayer player)) return;
        if (isMidWaystone(player.server, ctx.getTargetWaystone())) {
            event.setCanceled(true);
            player.displayClientMessage(Component.literal("You can't teleport to the Mid Waystone!")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        if (BlackMarket.isBlackMarket(player.server, ctx.getTargetWaystone())) {
            if (!ctx.getWarpItem().is(CinderRegistry.BLACK_MARKET_SCROLL)) {
                event.setCanceled(true);
                player.displayClientMessage(Component.literal("You need a Black Market Scroll to get there!")
                        .withStyle(ChatFormatting.RED), true);
            }
            return;
        }
        if (player.isCreative() || player.isSpectator()) return;
        Waystone target = ctx.getTargetWaystone();
        if (WaystoneCooldowns.hasCooldown(player, target)) {
            long left = WaystoneCooldowns.remaining(player, target);
            if (left > 0) {
                event.setCanceled(true);
                player.displayClientMessage(WaystoneCooldowns.message(left), true);
            }
            return;
        }
        CinderTeam owner = teamOf(player.server, target);
        if (owner == null || owner == CinderTeam.of(player)) return;

        event.setCanceled(true);
        player.displayClientMessage(Component.literal("You can't teleport to Team ")
                .withStyle(ChatFormatting.RED)
                .append(Component.literal(owner.teamName).withStyle(owner.color))
                .append(Component.literal("'s waystone!").withStyle(ChatFormatting.RED)), true);
    }

    /** Teleporting AWAY from an enemy team waystone scores a game point for the player's team. */
    public static void onTeleportPost(WaystoneTeleportEvent.Post event) {
        WaystoneTeleportContext ctx = event.getContext();
        if (!(ctx.getEntity() instanceof ServerPlayer player)) return;
        if (player.isSpectator()) return;
        if (!player.isCreative() && WaystoneCooldowns.hasCooldown(player, ctx.getTargetWaystone())) {
            WaystoneCooldowns.start(player, ctx.getTargetWaystone());
        }
        Waystone from = ctx.getFromWaystone().orElse(null);
        CinderTeam owner = teamOf(player.server, from);
        CinderTeam scorer = CinderTeam.of(player);
        if (owner == null || scorer == null || owner == scorer) return;

        MinecraftServer server = player.server;
        addPoint(server, scorer);

        Component msg = Component.literal("Dunk! ").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                .append(Component.literal(player.getGameProfile().getName()).withStyle(scorer.color))
                .append(Component.literal(" dunked on Team ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(owner.teamName).withStyle(owner.color))
                .append(Component.literal("'s waystone (+1 ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(scorer.teamName).withStyle(scorer.color))
                .append(Component.literal(")").withStyle(ChatFormatting.GRAY));
        server.getPlayerList().broadcastSystemMessage(msg, false);
        playDunkSound(server);
    }

    /** Teleporting away from the Mid Waystone scores a game point for the player's team. */
    public static void onMidDunk(ServerPlayer player) {
        CinderTeam scorer = CinderTeam.of(player);
        if (scorer == null || player.isSpectator()) return;
        MinecraftServer server = player.server;
        addPoint(server, scorer);

        Component msg = Component.literal("Mid Dunk! ").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                .append(Component.literal(player.getGameProfile().getName()).withStyle(scorer.color))
                .append(Component.literal(" dunked in the middle (+1 ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(scorer.teamName).withStyle(scorer.color))
                .append(Component.literal(")").withStyle(ChatFormatting.GRAY));
        server.getPlayerList().broadcastSystemMessage(msg, false);
        playDunkSound(server);
    }

    private static void playDunkSound(MinecraftServer server) {
        var sound = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.WITHER_DEATH);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.connection.send(new ClientboundSoundPacket(sound, SoundSource.MASTER,
                    p.getX(), p.getY(), p.getZ(), 1.0f, 1.0f, p.getRandom().nextLong()));
        }
    }
}
