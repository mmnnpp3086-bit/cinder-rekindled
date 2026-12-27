package local.cinder.client;

import local.cinder.CinderTeam;
import net.blay09.mods.waystones.block.WaystoneBlockBase;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.loading.FMLPaths;
import org.joml.Matrix4f;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Waypoint helpers for Xaero's map (used by the Xaero mixins, no Xaero types in here):
 * which waystone item a waystone waypoint shows instead of its initial, and the team colour of team waystones.
 * <p>
 * The item comes from the block at the waystone position while that chunk is loaded on the client and is
 * remembered in {@code config/cinder-waystone-icons.txt}; unknown ones fall back to the default item of their kind.
 */
public final class WaystoneIcons {
    private WaystoneIcons() {}

    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();
    private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve("cinder-waystone-icons.txt");
    private static final Map<Long, ResourceLocation> CACHE = new HashMap<>();
    private static final Map<ResourceLocation, ItemStack> STACKS = new HashMap<>();
    private static boolean loaded;
    private static boolean dirty;

    /** Item icons queued while Xaero builds its batches, drawn after them so the backgrounds don't cover them. */
    public record PendingIcon(Matrix4f pose, ItemStack stack, float x, float y, float z, float scale) {}

    private static final List<PendingIcon> PENDING_WORLD = new ArrayList<>();
    private static final List<PendingIcon> PENDING_MAP = new ArrayList<>();
    public static GuiGraphics worldGraphics;
    public static GuiGraphics mapGraphics;

    /**
     * @param origin Xaero third-party origin (waystones:waystone, waystones:red_sharestone, ...) or null for a normal
     *               waypoint (the old w2w2 compat mod puts those 2 blocks above the waystone).
     * @return the item to draw, or null to keep Xaero's initial
     */
    @Nullable
    public static ItemStack icon(int x, int y, int z, String name, @Nullable ResourceLocation origin) {
        ResourceLocation id;
        if (origin != null) {
            if (origin.equals(BANNER_STONE)) return stack(BANNER_STONE);
            if (origin.equals(GUARD_ORIGIN)) return guardIcon(x, y, z);
            if (origin.equals(TRADER_ORIGIN)) return traderIcon();
            if (origin.equals(TRIAL_SPAWNER_ORIGIN)) return stack(ResourceLocation.withDefaultNamespace("trial_spawner"));
            if (origin.equals(MIXER_ORIGIN)) return stack(ResourceLocation.fromNamespaceAndPath("create", "mechanical_mixer"));
            if (origin.equals(PRESS_ORIGIN)) return stack(ResourceLocation.fromNamespaceAndPath("create", "mechanical_press"));
            if (!"waystones".equals(origin.getNamespace())) return null;
            id = lookup(x, y, z);
            if (id == null) id = fallback(name, origin);
        } else {
            id = lookup(x, y - 2, z);
            if (id == null) return null;
        }
        return stack(id);
    }

    /** True if this waypoint marks a waystone (third-party waystones waypoint, or a normal one sitting on a known waystone). */
    public static boolean isWaystone(int x, int y, int z, @Nullable ResourceLocation origin) {
        if (origin != null) return "waystones".equals(origin.getNamespace());
        return lookup(x, y - 2, z) != null;
    }

    /**
     * Normal (non third-party) waypoint 1-3 blocks above a known waystone: a duplicate left by the old
     * "Xaero's Waystones Compatibility" mod (w2w2) next to Xaero's own waystone waypoint. Hidden everywhere.
     */
    public static boolean isLegacyDuplicate(int x, int y, int z, @Nullable ResourceLocation origin) {
        if (origin != null) return false;
        for (int dy = 1; dy <= 3; dy++) {
            if (lookup(x, y - dy, z) != null) return true;
        }
        return false;
    }

    /** Origin id of the Banner Stone waypoints, also the Banner Stone item id. */
    public static final ResourceLocation BANNER_STONE = ResourceLocation.fromNamespaceAndPath("cinder", "banner_stone");

    public static final ResourceLocation TRIAL_SPAWNER_ORIGIN = ResourceLocation.fromNamespaceAndPath("cinder", "trial_spawner");
    public static final ResourceLocation MIXER_ORIGIN = ResourceLocation.fromNamespaceAndPath("cinder", "mechanical_mixer");
    public static final ResourceLocation PRESS_ORIGIN = ResourceLocation.fromNamespaceAndPath("cinder", "mechanical_press");

    /** Candle holders of the own team's Armored Villagers. */
    public static final ResourceLocation GUARD_ORIGIN = ResourceLocation.fromNamespaceAndPath("cinder", "candle_holder");
    private static final Map<String, ItemStack> GUARD_STACKS = new HashMap<>();

    /** Holder item whose model has an animated flame (all guards alive) or smoking wick (someone has fallen). */
    @Nullable
    private static ItemStack guardIcon(int x, int y, int z) {
        for (local.cinder.GuardHolders.Payload.Entry e : local.cinder.GuardHolders.Payload.clientHolders) {
            if (e.pos().getX() != x || e.pos().getY() != y || e.pos().getZ() != z) continue;
            boolean lit = e.lit() >= e.candles();
            return GUARD_STACKS.computeIfAbsent(e.team() + "/" + lit, k -> {
                ItemStack stack = new ItemStack(local.cinder.CinderRegistry.GUARD_HOLDERS.get(e.team()).get());
                stack.set(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA,
                        new net.minecraft.world.item.component.CustomModelData(lit ? 1 : 2));
                return stack;
            });
        }
        return null;
    }

    /** Slithering Traders. */
    public static final ResourceLocation TRADER_ORIGIN = ResourceLocation.fromNamespaceAndPath("cinder", "slithering_trader");
    @Nullable
    private static ItemStack traderStack;

    /** Slime Trail item with the model of a little snail. */
    private static ItemStack traderIcon() {
        if (traderStack == null) {
            ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("cinder", "slime_trail")));
            stack.set(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA, new net.minecraft.world.item.component.CustomModelData(1));
            traderStack = stack;
        }
        return traderStack;
    }

    /** Waypoints drawn 30% smaller on the world map. */
    public static boolean isSmallOnMap(@Nullable ResourceLocation origin) {
        return TRIAL_SPAWNER_ORIGIN.equals(origin) || MIXER_ORIGIN.equals(origin) || PRESS_ORIGIN.equals(origin);
    }

    /** Extinguished candle of the Banner Stone at this position, drawn above its waypoint icon; null if none. */
    @Nullable
    public static ItemStack bannerStoneCandle(int x, int y, int z, @Nullable ResourceLocation origin) {
        if (!BANNER_STONE.equals(origin)) return null;
        for (local.cinder.BannerStonesPayload.Entry e : local.cinder.BannerStonesPayload.clientStones) {
            if (e.pos().getX() == x && e.pos().getY() == y && e.pos().getZ() == z) {
                if (e.unlitCandle().isEmpty()) return null;
                ResourceLocation id = ResourceLocation.tryParse(e.unlitCandle());
                return id == null ? null : stack(id);
            }
        }
        return null;
    }

    /** Current owner of the Banner Stone at this position, from the server's list; null = nobody / contested / unknown. */
    @Nullable
    public static CinderTeam bannerStoneOwner(int x, int y, int z) {
        for (local.cinder.BannerStonesPayload.Entry e : local.cinder.BannerStonesPayload.clientStones) {
            if (e.pos().getX() == x && e.pos().getY() == y && e.pos().getZ() == z) return e.team();
        }
        return null;
    }

    /** Team waystones are named after their team. */
    @Nullable
    public static DyeColor teamDye(String name) {
        CinderTeam team = CinderTeam.byTeamName(name);
        return team == null ? null : team.dyeColor();
    }

    @Nullable
    private static ResourceLocation lookup(int x, int y, int z) {
        load();
        BlockPos pos = new BlockPos(x, y, z);
        long key = pos.asLong();
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && level.isLoaded(pos)) {
            Block block = level.getBlockState(pos).getBlock();
            if (block instanceof WaystoneBlockBase && block.asItem() != Items.AIR) {
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(block.asItem());
                if (!id.equals(CACHE.put(key, id))) dirty = true;
                return id;
            }
        }
        return CACHE.get(key);
    }

    private static ResourceLocation fallback(String name, ResourceLocation origin) {
        CinderTeam team = CinderTeam.byTeamName(name);
        if (team != null) return ResourceLocation.fromNamespaceAndPath("cinder", team.waystoneId());
        String path = origin.getPath();
        if (path.endsWith("sharestone") || path.equals("warp_plate")) {
            return ResourceLocation.fromNamespaceAndPath("waystones", path);
        }
        return ResourceLocation.fromNamespaceAndPath("waystones", "waystone");
    }

    private static ItemStack stack(ResourceLocation id) {
        return STACKS.computeIfAbsent(id, k -> {
            var item = BuiltInRegistries.ITEM.get(k);
            return new ItemStack(item == Items.AIR ? BuiltInRegistries.ITEM.get(
                    ResourceLocation.fromNamespaceAndPath("waystones", "waystone")) : item);
        });
    }

    // ---- deferred drawing ----

    public static void queueWorld(Matrix4f pose, ItemStack stack, float x, float y, float scale) {
        queueWorld(pose, stack, x, y, 0f, scale);
    }

    /** z: extra depth towards the viewer, to lay an item over another one at the same spot. */
    public static void queueWorld(Matrix4f pose, ItemStack stack, float x, float y, float z, float scale) {
        PENDING_WORLD.add(new PendingIcon(new Matrix4f(pose), stack, x, y, z, scale));
    }

    public static void queueMap(Matrix4f pose, ItemStack stack, float x, float y, float scale) {
        queueMap(pose, stack, x, y, 0f, scale);
    }

    public static void queueMap(Matrix4f pose, ItemStack stack, float x, float y, float z, float scale) {
        PENDING_MAP.add(new PendingIcon(new Matrix4f(pose), stack, x, y, z, scale));
    }

    public static void flushWorld() {
        draw(PENDING_WORLD, worldGraphics);
    }

    public static void flushMap() {
        draw(PENDING_MAP, mapGraphics);
    }

    private static void draw(List<PendingIcon> pending, @Nullable GuiGraphics graphics) {
        if (pending.isEmpty()) return;
        if (graphics != null) {
            // base icons first; overlays (z != 0, e.g. the candle on a Banner Stone) after a depth clear, so they
            // always end up on top whatever way the depth axis of Xaero's matrices points (world map vs. in world)
            boolean overlays = false;
            for (PendingIcon p : pending) {
                if (p.z() != 0f) overlays = true;
                else drawOne(graphics, p);
            }
            graphics.flush();
            if (overlays) {
                com.mojang.blaze3d.systems.RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
                for (PendingIcon p : pending) {
                    if (p.z() != 0f) drawOne(graphics, p);
                }
                graphics.flush();
            }
        }
        pending.clear();
    }

    private static void drawOne(GuiGraphics graphics, PendingIcon p) {
        var pose = graphics.pose();
        pose.pushPose();
        pose.last().pose().set(p.pose());
        pose.translate(p.x(), p.y(), 0f);
        pose.scale(p.scale(), p.scale(), p.scale());
        graphics.renderItem(p.stack(), -8, -8);
        pose.popPose();
    }

    /** Waystone named after a team other than the local player's (or any team waystone when the player has no team). */
    public static boolean isForeignTeamWaystone(@Nullable String name, @Nullable ResourceLocation origin) {
        if (name == null || origin == null || !"waystones".equals(origin.getNamespace())) return false;
        CinderTeam team = CinderTeam.byTeamName(name);
        return team != null && team != CinderTeam.of(Minecraft.getInstance().player);
    }

    // ---- persistence ----

    private static void load() {
        if (loaded) return;
        loaded = true;
        if (!Files.isRegularFile(FILE)) return;
        try {
            for (String line : Files.readAllLines(FILE, StandardCharsets.UTF_8)) {
                String[] parts = line.trim().split(" ");
                if (parts.length != 4) continue;
                try {
                    BlockPos pos = new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
                    ResourceLocation id = ResourceLocation.tryParse(parts[3]);
                    if (id != null) CACHE.put(pos.asLong(), id);
                } catch (NumberFormatException ignored) {
                }
            }
        } catch (IOException e) {
            LOG.warn("Could not read {}", FILE, e);
        }
    }

    public static void save() {
        if (!dirty) return;
        dirty = false;
        StringBuilder sb = new StringBuilder("# x y z item - waystone item per waystone position, used for Xaero waypoint icons\n");
        for (Map.Entry<Long, ResourceLocation> e : CACHE.entrySet()) {
            BlockPos pos = BlockPos.of(e.getKey());
            sb.append(pos.getX()).append(' ').append(pos.getY()).append(' ').append(pos.getZ()).append(' ')
                    .append(e.getValue()).append('\n');
        }
        try {
            Files.writeString(FILE, sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.warn("Could not write {}", FILE, e);
        }
    }
}
