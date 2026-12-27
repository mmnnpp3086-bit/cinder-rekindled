package local.cinder.client.xaero;

import local.cinder.BannerStonesPayload;
import local.cinder.CinderTeam;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.module.MinimapSession;
import xaero.hud.minimap.waypoint.WaypointColor;
import xaero.hud.minimap.waypoint.WaypointPurpose;
import xaero.hud.minimap.world.container.MinimapWorldContainer;
import xaero.hud.minimap.world.container.MinimapWorldRootContainer;

/**
 * Puts every Banner Stone the server knows (see {@link BannerStonesPayload}) into Xaero's Minimap / World Map as
 * third-party waypoints of origin {@code cinder:banner_stone}, coloured by the owning team (grey when nobody or
 * more than one team holds it). Rebuilt whenever the server sends a new list or Xaero switches world.
 * Only loaded when Xaero's Minimap is installed.
 */
public final class XaeroBannerWaypoints {
    private XaeroBannerWaypoints() {}

    public static final ResourceLocation ORIGIN = ResourceLocation.fromNamespaceAndPath("cinder", "banner_stone");

    private static int appliedVersion = -1;
    private static MinimapWorldRootContainer appliedRoot;

    /** Client tick. */
    public static void tick() {
        MinimapSession session = BuiltInHudModules.MINIMAP.getCurrentSession();
        if (session == null) {
            appliedRoot = null;
            return;
        }
        MinimapWorldRootContainer root;
        try {
            root = session.getWorldManager().getAutoRootContainer();
        } catch (RuntimeException e) {
            return;
        }
        if (root == null) return;
        int version = BannerStonesPayload.clientVersion;
        int trialVersion = local.cinder.TrialSpawnerWaypoints.Payload.clientVersion;
        boolean newRoot = root != appliedRoot;
        appliedRoot = root;
        if (newRoot || trialVersion != appliedTrialVersion) {
            appliedTrialVersion = trialVersion;
            applyTrialSpawners(root);
        }
        int guardVersion = local.cinder.GuardHolders.Payload.clientVersion;
        if (newRoot || guardVersion != appliedGuardVersion) {
            appliedGuardVersion = guardVersion;
            applyGuardHolders(root);
        }
        int traderVersion = local.cinder.SlitheringTraderWaypoints.Payload.clientVersion;
        if (newRoot || traderVersion != appliedTraderVersion) {
            appliedTraderVersion = traderVersion;
            applySlitheringTraders(root);
        }
        if (version == appliedVersion && !newRoot) return;
        appliedVersion = version;

        for (MinimapWorldContainer sub : root.getSubContainers()) {
            sub.getThirdPartyWaypointManager().clearOrigin(ORIGIN);
        }
        for (BannerStonesPayload.Entry stone : BannerStonesPayload.clientStones) {
            ResourceKey<net.minecraft.world.level.Level> dim = ResourceKey.create(Registries.DIMENSION, stone.dimension());
            String node = root.getSession().getDimensionHelper().getDimensionDirectoryName(dim);
            MinimapWorldContainer dimContainer = root.addSubContainer(root.getPath().resolve(node));
            CinderTeam owner = stone.team();
            String name = owner == null ? "Banner Stone" : owner.teamName + " Banner Stone";
            Waypoint waypoint = new Waypoint(stone.pos().getX(), stone.pos().getY(), stone.pos().getZ(),
                    name, "B", color(owner), WaypointPurpose.NORMAL);
            dimContainer.getThirdPartyWaypointManager().get(ORIGIN)
                    .add(stone.pos().getX() + "_" + stone.pos().getY() + "_" + stone.pos().getZ(), waypoint);
        }
    }

    /** Trial spawners (the server only sends them to creative players), orange by default. */
    public static final ResourceLocation TRIAL_ORIGIN = ResourceLocation.fromNamespaceAndPath("cinder", "trial_spawner");
    private static int appliedTrialVersion = -1;

    /** Create mechanical mixers / presses (sent to everyone), brown. */
    public static final ResourceLocation MIXER_ORIGIN = ResourceLocation.fromNamespaceAndPath("cinder", "mechanical_mixer");
    public static final ResourceLocation PRESS_ORIGIN = ResourceLocation.fromNamespaceAndPath("cinder", "mechanical_press");

    private static void applyTrialSpawners(MinimapWorldRootContainer root) {
        for (MinimapWorldContainer sub : root.getSubContainers()) {
            sub.getThirdPartyWaypointManager().clearOrigin(TRIAL_ORIGIN);
            sub.getThirdPartyWaypointManager().clearOrigin(MIXER_ORIGIN);
            sub.getThirdPartyWaypointManager().clearOrigin(PRESS_ORIGIN);
        }
        for (local.cinder.TrialSpawnerWaypoints.Payload.Entry e : local.cinder.TrialSpawnerWaypoints.Payload.clientSpawners) {
            ResourceKey<net.minecraft.world.level.Level> dim = ResourceKey.create(Registries.DIMENSION, e.dimension());
            String node = root.getSession().getDimensionHelper().getDimensionDirectoryName(dim);
            MinimapWorldContainer dimContainer = root.addSubContainer(root.getPath().resolve(node));
            ResourceLocation origin;
            Waypoint waypoint;
            int x = e.pos().getX(), y = e.pos().getY(), z = e.pos().getZ();
            switch (e.kind()) {
                case local.cinder.TrialSpawnerWaypoints.MIXER -> {
                    origin = MIXER_ORIGIN;
                    waypoint = new Waypoint(x, y, z, "Mechanical Mixer", "M", WaypointColor.BROWN, WaypointPurpose.NORMAL);
                }
                case local.cinder.TrialSpawnerWaypoints.PRESS -> {
                    origin = PRESS_ORIGIN;
                    waypoint = new Waypoint(x, y, z, "Mechanical Press", "P", WaypointColor.BROWN, WaypointPurpose.NORMAL);
                }
                default -> {
                    origin = TRIAL_ORIGIN;
                    waypoint = new Waypoint(x, y, z, "Trial Spawner", "T", WaypointColor.GOLD, WaypointPurpose.NORMAL);
                }
            }
            dimContainer.getThirdPartyWaypointManager().get(origin).add(x + "_" + y + "_" + z, waypoint);
        }
    }

    private static int appliedGuardVersion = -1;

    /** Candle holders of the own team's guards, with the number of living guards in the name. */
    private static void applyGuardHolders(MinimapWorldRootContainer root) {
        ResourceLocation origin = local.cinder.client.WaystoneIcons.GUARD_ORIGIN;
        for (MinimapWorldContainer sub : root.getSubContainers()) sub.getThirdPartyWaypointManager().clearOrigin(origin);
        for (local.cinder.GuardHolders.Payload.Entry e : local.cinder.GuardHolders.Payload.clientHolders) {
            ResourceKey<net.minecraft.world.level.Level> dim = ResourceKey.create(Registries.DIMENSION, e.dimension());
            String node = root.getSession().getDimensionHelper().getDimensionDirectoryName(dim);
            MinimapWorldContainer dimContainer = root.addSubContainer(root.getPath().resolve(node));
            int x = e.pos().getX(), y = e.pos().getY(), z = e.pos().getZ();
            String name = e.candles() == 1 ? (e.lit() == 1 ? "Guard" : "Fallen Guard") : "Guards " + e.lit() + "/" + e.candles();
            dimContainer.getThirdPartyWaypointManager().get(origin).add(x + "_" + y + "_" + z,
                    new Waypoint(x, y, z, name, "G", color(e.team()), WaypointPurpose.NORMAL));
        }
    }

    private static int appliedTraderVersion = -1;

    /** Slithering Traders, black. Moves along with them, above their luggage. */
    private static void applySlitheringTraders(MinimapWorldRootContainer root) {
        ResourceLocation origin = local.cinder.client.WaystoneIcons.TRADER_ORIGIN;
        for (MinimapWorldContainer sub : root.getSubContainers()) sub.getThirdPartyWaypointManager().clearOrigin(origin);
        for (local.cinder.SlitheringTraderWaypoints.Payload.Entry e : local.cinder.SlitheringTraderWaypoints.Payload.clientTraders) {
            ResourceKey<net.minecraft.world.level.Level> dim = ResourceKey.create(Registries.DIMENSION, e.dimension());
            String node = root.getSession().getDimensionHelper().getDimensionDirectoryName(dim);
            MinimapWorldContainer dimContainer = root.addSubContainer(root.getPath().resolve(node));
            dimContainer.getThirdPartyWaypointManager().get(origin).add(e.id().toString(),
                    new Waypoint(e.pos().getX(), e.pos().getY() + 2, e.pos().getZ(), "Slithering Trader", "S", WaypointColor.BLACK, WaypointPurpose.NORMAL));
        }
    }

    public static WaypointColor color(CinderTeam owner) {
        return owner == null ? WaypointColor.GRAY : WaypointColor.fromDye(owner.dyeColor());
    }
}
