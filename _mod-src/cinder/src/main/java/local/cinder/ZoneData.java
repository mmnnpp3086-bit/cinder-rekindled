package local.cinder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Persists all Cinder zones and the players that Cinder itself switched to adventure mode,
 * so they get survival back even after a relog.
 *
 * <p>A zone is a named cuboid (inclusive block box) with a {@link ZoneType}. Zones are created
 * automatically around Banner Stones ({@link ZoneType#PVPADVENTURE}) and team waystones
 * ({@link ZoneType#PVPRAID}); those remember their block as {@linkplain Zone#anchor() anchor} and are
 * removed together with it. Any zone's area can be redrawn with {@code //cinderzone} from a WorldEdit
 * selection, and free zones (e.g. {@link ZoneType#SAVEZONE}) can be created the same way.
 */
public class ZoneData extends SavedData {
    /** Default half-size in blocks (x, y and z) of the zone around a Banner Stone / team waystone. */
    public static final int RADIUS = 32;

    private static final Pattern NAME = Pattern.compile("[a-z0-9_\\-]{1,48}");

    public enum ZoneType {
        /** Everyone is put into adventure mode, PvP stays on. Default zone around a Banner Stone. Not bypassed by Raid. */
        PVPADVENTURE,
        /** Everyone is put into adventure mode and PvP is off. Not bypassed by Raid. */
        SAVEZONE,
        /** Enemy teams are put into adventure mode, the owning team is not. Bypassed by the Raid effect. Default zone around a team waystone. */
        PVPRAID,
        /** Plain Wild Territory (survival, PvP on), same as outside of all zones; lowest priority. Lets wild areas carry attributes. */
        WILD;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        @Nullable
        public static ZoneType byId(@Nullable String id) {
            if (id == null) return null;
            for (ZoneType t : values()) {
                if (t.id().equalsIgnoreCase(id)) return t;
            }
            return null;
        }
    }

    /** Extra properties a zone can have on top of its type (set with //cinderzone attribute). */
    public enum ZoneAttribute {
        /** Players inside slowly get an overgrown azalea / spore blossom screen edge (client overlay, no other effect yet). */
        ECOLOGICAL_SUCCESSION(false),
        /** On by default. When off, nobody can take items out of chests or other item GUIs ({@link StealGuard}). */
        STEAL(true);

        private final boolean defaultOn;

        ZoneAttribute(boolean defaultOn) {
            this.defaultOn = defaultOn;
        }

        /** Whether zones have this attribute unless it was turned off explicitly. */
        public boolean defaultOn() {
            return defaultOn;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        @Nullable
        public static ZoneAttribute byId(@Nullable String id) {
            if (id == null) return null;
            for (ZoneAttribute a : values()) {
                if (a.id().equalsIgnoreCase(id)) return a;
            }
            return null;
        }
    }

    /** Which block (if any) a zone belongs to. */
    public enum Anchor {
        NONE, BANNER_STONE, TEAM_WAYSTONE;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Anchor byId(@Nullable String id) {
            for (Anchor a : values()) {
                if (a.id().equals(id)) return a;
            }
            return NONE;
        }
    }

    public static final class Zone {
        private final String name;
        private ResourceKey<Level> dimension;
        private BlockPos min;
        private BlockPos max;
        private ZoneType type;
        @Nullable private CinderTeam team;
        private final Anchor anchorKind;
        @Nullable private final BlockPos anchor;
        private final java.util.EnumSet<ZoneAttribute> attributes = java.util.EnumSet.noneOf(ZoneAttribute.class);

        Zone(String name, ResourceKey<Level> dimension, BlockPos a, BlockPos b, ZoneType type,
             @Nullable CinderTeam team, Anchor anchorKind, @Nullable BlockPos anchor) {
            this.name = name;
            this.dimension = dimension;
            setBoxInternal(a, b);
            this.type = type;
            this.team = team;
            this.anchorKind = anchor == null ? Anchor.NONE : anchorKind;
            this.anchor = anchor == null ? null : anchor.immutable();
            for (ZoneAttribute attribute : ZoneAttribute.values()) {
                if (attribute.defaultOn()) attributes.add(attribute);
            }
        }

        private void setBoxInternal(BlockPos a, BlockPos b) {
            this.min = new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()));
            this.max = new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()));
        }

        public String name() { return name; }
        public ResourceKey<Level> dimension() { return dimension; }
        public BlockPos min() { return min; }
        public BlockPos max() { return max; }
        public ZoneType type() { return type; }
        /** Owning team of a {@link ZoneType#PVPRAID} zone (null for the other types). */
        @Nullable public CinderTeam team() { return team; }
        public Anchor anchorKind() { return anchorKind; }
        /** Position of the Banner Stone / team waystone this zone belongs to, or null for free zones. */
        @Nullable public BlockPos anchor() { return anchor; }
        public Set<ZoneAttribute> attributes() { return Collections.unmodifiableSet(attributes); }
        public boolean has(ZoneAttribute attribute) { return attributes.contains(attribute); }

        /** True if the point lies inside the block box (all blocks from min to max inclusive). */
        public boolean contains(ResourceKey<Level> dim, double x, double y, double z) {
            return dimension.equals(dim)
                    && x >= min.getX() && x < max.getX() + 1
                    && y >= min.getY() && y < max.getY() + 1
                    && z >= min.getZ() && z < max.getZ() + 1;
        }

        public boolean containsBlock(ResourceKey<Level> dim, BlockPos pos) {
            return contains(dim, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        }

        public String describe() {
            String s = name + " [" + type.id() + (team != null ? " " + team.teamName : "") + "] "
                    + dimension.location() + " " + min.toShortString() + " -> " + max.toShortString();
            if (anchor != null) s += " (" + anchorKind.id() + " @ " + anchor.toShortString() + ")";
            return s;
        }
    }

    private final Map<String, Zone> zones = new LinkedHashMap<>();
    private final Set<UUID> managedPlayers = new HashSet<>();
    /** Last known team banner counts per Banner Stone zone name (indexed by CinderTeam ordinal); kept while unloaded. */
    private final Map<String, int[]> bannerCounts = new HashMap<>();

    /** Set on first {@link #get}; used to look up the build height of a dimension. */
    @Nullable private transient MinecraftServer server;

    public static ZoneData get(MinecraftServer server) {
        ZoneData data = server.overworld().getDataStorage()
                .computeIfAbsent(new Factory<>(ZoneData::new, ZoneData::load, null), "cinder_zones");
        if (data.server != server) {
            data.server = server;
            data.shrinkFullHeightTeamWaystoneZones();
        }
        return data;
    }

    /** Default box of an anchored zone (Banner Stone / team waystone): a RADIUS cube around the block. */
    private BlockPos[] defaultBox(Anchor kind, ResourceKey<Level> dim, BlockPos pos) {
        return new BlockPos[]{pos.offset(-RADIUS, -RADIUS, -RADIUS), pos.offset(RADIUS, RADIUS, RADIUS)};
    }

    /** Lowest and highest buildable block y of a dimension (overworld default -64..319 if unknown). */
    private int[] buildHeight(ResourceKey<Level> dim) {
        Level level = server == null ? null : server.getLevel(dim);
        if (level == null) return new int[]{-64, 319};
        return new int[]{level.getMinBuildHeight(), level.getMaxBuildHeight() - 1};
    }

    /**
     * Undoes the full-height team waystone zones (2026-12-13 .. 2026-12-15): a team waystone zone that spans
     * the whole world height gets its y range back to anchor y ± RADIUS (x/z area is kept).
     */
    private void shrinkFullHeightTeamWaystoneZones() {
        for (Zone z : zones.values()) {
            if (z.anchorKind() != Anchor.TEAM_WAYSTONE || z.anchor() == null) continue;
            int[] h = buildHeight(z.dimension());
            if (z.min().getY() != h[0] || z.max().getY() != h[1]) continue;
            int y = z.anchor().getY();
            setArea(z, z.dimension(), new BlockPos(z.min().getX(), y - RADIUS, z.min().getZ()),
                    new BlockPos(z.max().getX(), y + RADIUS, z.max().getZ()));
        }
    }

    public static boolean isValidName(String name) {
        return NAME.matcher(name).matches();
    }

    public Collection<Zone> zones() {
        return Collections.unmodifiableCollection(zones.values());
    }

    @Nullable
    public Zone get(String name) {
        return zones.get(name.toLowerCase(Locale.ROOT));
    }

    // ---------------------------------------------------------------- banner counts

    /** Last known banner counts of a Banner Stone zone (never null). */
    public int[] bannerCounts(Zone zone) {
        return bannerCounts.getOrDefault(zone.name(), new int[CinderTeam.values().length]);
    }

    public void setBannerCounts(Zone zone, int[] counts) {
        if (!Arrays.equals(bannerCounts(zone), counts)) {
            bannerCounts.put(zone.name(), counts);
            setDirty();
        }
    }

    // ---------------------------------------------------------------- anchored zones (Banner Stone / team waystone)

    public static String anchoredName(Anchor kind, @Nullable CinderTeam team, BlockPos pos) {
        String prefix = kind == Anchor.TEAM_WAYSTONE && team != null
                ? team.name().toLowerCase(Locale.ROOT) + "_waystone"
                : "bannerstone";
        return prefix + "_" + pos.getX() + "_" + pos.getY() + "_" + pos.getZ();
    }

    /** Creates the default zone (RADIUS around the block) for a newly placed Banner Stone / team waystone. */
    public Zone addAnchored(ZoneType type, Anchor kind, ResourceKey<Level> dim, BlockPos pos, @Nullable CinderTeam team) {
        removeAnchored(dim, pos);
        String name = uniqueName(anchoredName(kind, team, pos));
        BlockPos[] box = defaultBox(kind, dim, pos);
        Zone zone = new Zone(name, dim, box[0], box[1],
                type, type == ZoneType.PVPRAID ? team : null, kind, pos);
        zones.put(name, zone);
        setDirty();
        return zone;
    }

    /** Removes the zone(s) belonging to the block at {@code pos}. */
    public void removeAnchored(ResourceKey<Level> dim, BlockPos pos) {
        List<String> names = new ArrayList<>();
        for (Zone z : zones.values()) {
            if (z.anchor() != null && z.dimension().equals(dim) && z.anchor().equals(pos)) names.add(z.name());
        }
        names.forEach(this::remove);
    }

    /** Anchored zones whose block lies inside the given box. */
    public List<Zone> anchoredInside(ResourceKey<Level> dim, BlockPos a, BlockPos b) {
        BlockPos min = new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()));
        BlockPos max = new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()));
        List<Zone> list = new ArrayList<>();
        for (Zone z : zones.values()) {
            BlockPos p = z.anchor();
            if (p != null && z.dimension().equals(dim)
                    && p.getX() >= min.getX() && p.getX() <= max.getX()
                    && p.getY() >= min.getY() && p.getY() <= max.getY()
                    && p.getZ() >= min.getZ() && p.getZ() <= max.getZ()) {
                list.add(z);
            }
        }
        return list;
    }

    // ---------------------------------------------------------------- free zones / editing

    /** Creates a free zone. Returns null if the name is taken. */
    @Nullable
    public Zone create(String name, ZoneType type, @Nullable CinderTeam team, ResourceKey<Level> dim, BlockPos a, BlockPos b) {
        name = name.toLowerCase(Locale.ROOT);
        if (zones.containsKey(name)) return null;
        Zone zone = new Zone(name, dim, a, b, type, type == ZoneType.PVPRAID ? team : null, Anchor.NONE, null);
        zones.put(name, zone);
        setDirty();
        return zone;
    }

    /** Redraws the area of an existing zone. */
    public void setArea(Zone zone, ResourceKey<Level> dim, BlockPos a, BlockPos b) {
        zone.dimension = dim;
        zone.setBoxInternal(a, b);
        setDirty();
    }

    /** Changes the zone type (and the owning team, which only matters for {@link ZoneType#PVPRAID}). */
    public void setType(Zone zone, ZoneType type, @Nullable CinderTeam team) {
        zone.type = type;
        zone.team = type == ZoneType.PVPRAID ? team : null;
        setDirty();
    }

    /** Turns an extra zone attribute on or off. Returns false if nothing changed. */
    public boolean setAttribute(Zone zone, ZoneAttribute attribute, boolean on) {
        boolean changed = on ? zone.attributes.add(attribute) : zone.attributes.remove(attribute);
        if (changed) setDirty();
        return changed;
    }

    /** Resets an anchored zone to the default RADIUS box around its block. Returns false for free zones. */
    public boolean resetArea(Zone zone) {
        if (zone.anchor() == null) return false;
        BlockPos p = zone.anchor();
        BlockPos[] box = defaultBox(zone.anchorKind(), zone.dimension(), p);
        setArea(zone, zone.dimension(), box[0], box[1]);
        return true;
    }

    public boolean remove(String name) {
        name = name.toLowerCase(Locale.ROOT);
        boolean changed = bannerCounts.remove(name) != null;
        if (zones.remove(name) != null || changed) {
            setDirty();
            return true;
        }
        return false;
    }

    private String uniqueName(String base) {
        String name = base;
        for (int i = 2; zones.containsKey(name); i++) name = base + "_" + i;
        return name;
    }

    // ---------------------------------------------------------------- managed players

    public boolean isManaged(UUID player) {
        return managedPlayers.contains(player);
    }

    public void setManaged(UUID player, boolean managed) {
        if (managed ? managedPlayers.add(player) : managedPlayers.remove(player)) setDirty();
    }

    // ---------------------------------------------------------------- persistence

    private static ZoneData load(CompoundTag tag, HolderLookup.Provider registries) {
        ZoneData data = new ZoneData();
        for (Tag t : tag.getList("zones", Tag.TAG_COMPOUND)) {
            CompoundTag z = (CompoundTag) t;
            ResourceLocation dimId = ResourceLocation.tryParse(z.getString("dim"));
            if (dimId == null) continue;
            ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION, dimId);
            CinderTeam team = CinderTeam.byTeamName(z.getString("team"));
            int[] counts = z.getIntArray("banners");

            Zone zone;
            if (z.contains("type")) {
                ZoneType type = ZoneType.byId(z.getString("type"));
                BlockPos min = NbtUtils.readBlockPos(z, "min").orElse(null);
                BlockPos max = NbtUtils.readBlockPos(z, "max").orElse(null);
                String name = z.getString("name");
                if (type == null || min == null || max == null || !isValidName(name)) continue;
                Anchor kind = Anchor.byId(z.getString("anchor_kind"));
                BlockPos anchor = NbtUtils.readBlockPos(z, "anchor").orElse(null);
                zone = new Zone(name, dim, min, max, type, team, kind, anchor);
            } else {
                // legacy format (before zones had types): one RADIUS cube per waystone / banner stone
                boolean banner = "banner_stone".equals(z.getString("kind"));
                BlockPos pos = NbtUtils.readBlockPos(z, "pos").orElse(null);
                if (pos == null || (!banner && team == null)) continue;
                Anchor kind = banner ? Anchor.BANNER_STONE : Anchor.TEAM_WAYSTONE;
                ZoneType type = banner ? ZoneType.PVPADVENTURE : ZoneType.PVPRAID;
                String name = data.uniqueName(anchoredName(kind, team, pos));
                zone = new Zone(name, dim, pos.offset(-RADIUS, -RADIUS, -RADIUS), pos.offset(RADIUS, RADIUS, RADIUS),
                        type, banner ? null : team, kind, pos);
                data.setDirty();
            }
            for (Tag at : z.getList("attributes", Tag.TAG_STRING)) {
                ZoneAttribute attribute = ZoneAttribute.byId(at.getAsString());
                if (attribute != null) zone.attributes.add(attribute);
            }
            for (Tag at : z.getList("attributes_off", Tag.TAG_STRING)) {
                ZoneAttribute attribute = ZoneAttribute.byId(at.getAsString());
                if (attribute != null) zone.attributes.remove(attribute);
            }
            data.zones.put(zone.name(), zone);
            if (counts.length == CinderTeam.values().length) data.bannerCounts.put(zone.name(), counts);
        }
        for (Tag t : tag.getList("managed", Tag.TAG_STRING)) {
            try {
                data.managedPlayers.add(UUID.fromString(t.getAsString()));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Zone zone : zones.values()) {
            CompoundTag z = new CompoundTag();
            z.putString("name", zone.name());
            z.putString("type", zone.type().id());
            if (zone.team() != null) z.putString("team", zone.team().teamName);
            z.putString("dim", zone.dimension().location().toString());
            z.put("min", NbtUtils.writeBlockPos(zone.min()));
            z.put("max", NbtUtils.writeBlockPos(zone.max()));
            if (zone.anchor() != null) {
                z.putString("anchor_kind", zone.anchorKind().id());
                z.put("anchor", NbtUtils.writeBlockPos(zone.anchor()));
            }
            // only what differs from the defaults: extra attributes, and default ones that were turned off
            ListTag attributesOn = new ListTag();
            ListTag attributesOff = new ListTag();
            for (ZoneAttribute attribute : ZoneAttribute.values()) {
                if (zone.has(attribute) == attribute.defaultOn()) continue;
                (attribute.defaultOn() ? attributesOff : attributesOn).add(StringTag.valueOf(attribute.id()));
            }
            if (!attributesOn.isEmpty()) z.put("attributes", attributesOn);
            if (!attributesOff.isEmpty()) z.put("attributes_off", attributesOff);
            int[] counts = bannerCounts.get(zone.name());
            if (counts != null) z.putIntArray("banners", counts);
            list.add(z);
        }
        tag.put("zones", list);
        ListTag managed = new ListTag();
        managedPlayers.forEach(uuid -> managed.add(StringTag.valueOf(uuid.toString())));
        tag.put("managed", managed);
        return tag;
    }
}
