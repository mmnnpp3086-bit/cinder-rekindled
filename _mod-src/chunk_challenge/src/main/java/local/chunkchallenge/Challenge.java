package local.chunkchallenge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Server-side game logic: commands, timer, per-player chunk border, chunk conversion, mob spawn. */
public final class Challenge {
    /** Never replaced (obsidian as requested; the rest so dimension floors/portals keep working). */
    private static boolean keep(BlockState s) {
        return s.is(Blocks.OBSIDIAN) || s.is(Blocks.BEDROCK) || s.is(Blocks.NETHER_PORTAL)
                || s.is(Blocks.END_PORTAL) || s.is(Blocks.END_PORTAL_FRAME) || s.is(Blocks.END_GATEWAY)
                || s.is(BlockTags.FIRE); // fire + soul fire
    }

    /** player → "dimension|chunkLong" the border is currently centered on */
    private static final Map<UUID, String> CURRENT = new HashMap<>();
    /** player → what the client currently has: a chunk key (our border) or "open" (vanilla border) */
    private static final Map<UUID, String> SENT = new HashMap<>();
    /** players who changed dimension and still have to pull the others to them */
    private static final java.util.Set<UUID> PENDING_PULL = new java.util.LinkedHashSet<>();
    private static boolean pulling;
    /** players who just respawned and must be put back into their fight chunk */
    private static final java.util.Set<UUID> PENDING_RESPAWN = new java.util.LinkedHashSet<>();
    /** player → block Y where he died (respawn spot is searched around it) */
    private static final Map<UUID, Integer> DEATH_Y = new HashMap<>();

    private Challenge() {}

    public static void register(IEventBus bus) {
        bus.addListener(Challenge::onCommands);
        bus.addListener(Challenge::onTick);
        bus.addListener((ServerStartedEvent e) -> {
            CURRENT.clear();
            SENT.clear();
            Whitelists.reload();
        });
        bus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                forget(p);
                ChallengeData data = ChallengeData.get(p.server);
                PacketDistributor.sendToPlayer(p, new TimerPayload(data.running, (int) (data.ticks / 20)));
            }
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> forget(e.getEntity()));
        // vanilla resends the real world border on respawn / dimension change -> resend ours
        bus.addListener((PlayerEvent.PlayerRespawnEvent e) -> {
            forget(e.getEntity());
            // respawn inside the chunk you are fighting in (done next tick, see respawnInFightChunk)
            if (!e.isEndConquered() && e.getEntity() instanceof ServerPlayer p
                    && ChallengeData.get(p.server).running && CURRENT.containsKey(p.getUUID())) {
                PENDING_RESPAWN.add(p.getUUID());
            }
        });
        bus.addListener(EventPriority.LOWEST, (LivingDeathEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) DEATH_Y.put(p.getUUID(), p.getBlockY());
        });
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> {
            forget(e.getEntity());
            // a real dimension change (portal etc.) pulls everyone along; our own pulls don't chain
            if (!pulling && e.getEntity() instanceof ServerPlayer p && ChallengeData.get(p.server).running) {
                PENDING_PULL.add(p.getUUID());
            }
        });
        // chunk mob died / was removed -> border opens
        bus.addListener(EventPriority.LOWEST, (LivingDeathEvent e) -> onMobGone(e.getEntity()));
        bus.addListener((EntityLeaveLevelEvent e) -> {
            Entity.RemovalReason r = e.getEntity().getRemovalReason();
            if (r == Entity.RemovalReason.KILLED || r == Entity.RemovalReason.DISCARDED) onMobGone(e.getEntity());
        });
    }

    /** Only forgets what the client has (so the border is re-sent); CURRENT stays, so relogging/respawning
     *  in the same chunk does not count as "entering" it again. */
    private static void forget(Entity player) {
        SENT.remove(player.getUUID());
    }

    // ---------------------------------------------------------------- commands

    private static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("start")
                .executes(ctx -> start(ctx.getSource()))
                .then(Commands.literal("stop").executes(ctx -> stop(ctx.getSource()))));
    }

    private static int start(CommandSourceStack source) {
        MinecraftServer server = source.getServer();
        ChallengeData data = ChallengeData.get(server);
        if (data.running) {
            source.sendFailure(Component.literal("Die Challenge laeuft bereits. Neu starten: erst /start stop"));
            return 0;
        }
        Whitelists.reload();
        data.running = true;
        data.ticks = 0;
        data.converted.clear();
        data.mobs.clear();
        data.setDirty();
        CURRENT.clear();
        SENT.clear();
        PacketDistributor.sendToAllPlayers(new TimerPayload(true, 0));
        server.getPlayerList().broadcastSystemMessage(
                Component.literal("Chunk Challenge gestartet!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        return 1;
    }

    private static int stop(CommandSourceStack source) {
        MinecraftServer server = source.getServer();
        ChallengeData data = ChallengeData.get(server);
        if (!data.running) {
            source.sendFailure(Component.literal("Es laeuft keine Challenge."));
            return 0;
        }
        int seconds = (int) (data.ticks / 20);
        data.running = false;
        data.mobs.clear();
        data.setDirty();
        CURRENT.clear();
        SENT.clear();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            p.connection.send(new ClientboundInitializeBorderPacket(p.serverLevel().getWorldBorder()));
        }
        PacketDistributor.sendToAllPlayers(new TimerPayload(false, seconds));
        server.getPlayerList().broadcastSystemMessage(Component.literal(String.format(
                "Chunk Challenge beendet nach %02d:%02d", seconds / 60, seconds % 60)).withStyle(ChatFormatting.GOLD), false);
        return 1;
    }

    // ---------------------------------------------------------------- tick

    private static void onTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        ChallengeData data = ChallengeData.get(server);
        if (!data.running) return;

        data.ticks++;
        if (data.ticks % 20 == 0) {
            data.setDirty();
            PacketDistributor.sendToAllPlayers(new TimerPayload(true, (int) (data.ticks / 20)));
        }

        if (!PENDING_RESPAWN.isEmpty()) {
            for (UUID id : List.copyOf(PENDING_RESPAWN)) {
                ServerPlayer p = server.getPlayerList().getPlayer(id);
                if (p != null) respawnInFightChunk(server, p);
            }
            PENDING_RESPAWN.clear();
        }

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.isSpectator()) continue;
            ServerLevel level = player.serverLevel();
            ChunkPos cp = player.chunkPosition();
            String key = key(level, cp);
            if (!key.equals(CURRENT.get(player.getUUID()))) {
                CURRENT.put(player.getUUID(), key);
                if (data.converted.add(key)) {
                    // brand-new chunk: convert, spawn a mob, pull every other player here
                    data.setDirty();
                    Block block = convertChunk(level, cp);
                    Entity mob = spawnMob(level, player, cp);
                    if (mob != null) data.mobs.put(key, mob.getUUID());
                    server.getPlayerList().broadcastSystemMessage(Component.literal(player.getGameProfile().getName())
                            .withStyle(ChatFormatting.YELLOW)
                            .append(Component.literal(" hat einen neuen Chunk betreten: ").withStyle(ChatFormatting.GRAY))
                            .append(block.getName().withStyle(ChatFormatting.AQUA))
                            .append(Component.literal("  |  Mob: ").withStyle(ChatFormatting.GRAY))
                            .append(mob == null ? Component.literal("-") : mob.getType().getDescription().copy().withStyle(ChatFormatting.RED)), false);
                    pullOthers(server, player);
                } else if (!data.mobs.containsKey(key)) {
                    // back in an old chunk whose mob is dead: block stays, only a new mob (border closes again)
                    Entity mob = spawnMob(level, player, cp);
                    if (mob != null) {
                        data.mobs.put(key, mob.getUUID());
                        data.setDirty();
                        player.sendSystemMessage(Component.literal("Alter Chunk - neuer Mob: ").withStyle(ChatFormatting.GRAY)
                                .append(mob.getType().getDescription().copy().withStyle(ChatFormatting.RED)));
                    }
                }
            }
            // border only while the chunk's mob lives; otherwise the normal (vanilla) border
            boolean active = data.mobs.containsKey(key);
            String want = active ? key : "open";
            boolean changed = !want.equals(SENT.put(player.getUUID(), want));
            if (active && (changed || data.ticks % 40 == 0)) {
                sendBorder(player, cp); // re-sent now and then in case vanilla overwrote it
            } else if (!active && changed) {
                player.connection.send(new ClientboundInitializeBorderPacket(level.getWorldBorder()));
            }
        }

        // dimension changers pull the others (after the loop, so their new chunk is converted first)
        if (!PENDING_PULL.isEmpty()) {
            for (UUID id : List.copyOf(PENDING_PULL)) {
                ServerPlayer leader = server.getPlayerList().getPlayer(id);
                if (leader != null && !leader.isSpectator()) pullOthers(server, leader);
            }
            PENDING_PULL.clear();
        }

        confineMobs(server, data);
    }

    /** Teleports every other (non-spectator) player to {@code leader}, across dimensions too. */
    private static void pullOthers(MinecraftServer server, ServerPlayer leader) {
        PENDING_PULL.remove(leader.getUUID());
        pulling = true;
        try {
            for (ServerPlayer other : List.copyOf(server.getPlayerList().getPlayers())) {
                if (other == leader || other.isSpectator()) continue;
                other.stopRiding();
                // the leader usually stands in a portal: without cooldown the pulled player would be
                // sent straight back through it after 4 s (ping-pong between dimensions)
                other.setPortalCooldown(200);
                other.teleportTo(leader.serverLevel(), leader.getX(), leader.getY(), leader.getZ(),
                        other.getYRot(), other.getXRot());
                other.setPortalCooldown(200);
                other.resetFallDistance();
                SENT.remove(other.getUUID());
            }
        } finally {
            pulling = false;
        }
    }

    /** Puts a freshly respawned player back into the chunk he was in when he died (free spot near death height). */
    private static void respawnInFightChunk(MinecraftServer server, ServerPlayer player) {
        String key = CURRENT.get(player.getUUID());
        if (key == null) return;
        int bar = key.lastIndexOf('|');
        ResourceLocation dimId = ResourceLocation.tryParse(key.substring(0, bar));
        if (dimId == null) return;
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, dimId));
        if (level == null) return;
        ChunkPos cp = new ChunkPos(Long.parseLong(key.substring(bar + 1)));
        level.getChunk(cp.x, cp.z); // make sure it is loaded

        int y = DEATH_Y.getOrDefault(player.getUUID(), player.getBlockY());
        y = Mth.clamp(y, level.getMinBuildHeight() + 1, level.getMaxBuildHeight() - 2);
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, cp.getMinBlockX() + 8, cp.getMinBlockZ() + 8);
        Vec3 fallback = new Vec3(cp.getMinBlockX() + 8.5, Math.max(top, level.getMinBuildHeight() + 1), cp.getMinBlockZ() + 8.5);
        Vec3 spot = findSpot(level, cp.getMinBlockX() + 8, y, cp.getMinBlockZ() + 8, cp,
                player.getType().getDimensions(), false, fallback);

        pulling = true; // a respawn back into the nether must not pull everyone
        try {
            player.teleportTo(level, spot.x, spot.y, spot.z, player.getYRot(), player.getXRot());
        } finally {
            pulling = false;
        }
        player.resetFallDistance();
        player.setPortalCooldown(100);
        SENT.remove(player.getUUID());
    }

    private static String key(ServerLevel level, ChunkPos cp) {
        return level.dimension().location() + "|" + cp.toLong();
    }

    // ---------------------------------------------------------------- mob border

    /** The border holds for mobs too: every mob standing in a chunk whose border is up is kept inside it. */
    private static void confineMobs(MinecraftServer server, ChallengeData data) {
        if (data.mobs.isEmpty()) return;
        for (ServerLevel level : server.getAllLevels()) {
            String prefix = level.dimension().location() + "|";
            for (String key : data.mobs.keySet()) {
                if (!key.startsWith(prefix)) continue;
                ChunkPos cp = new ChunkPos(Long.parseLong(key.substring(prefix.length())));
                if (!level.hasChunk(cp.x, cp.z)) continue;
                int minX = cp.getMinBlockX(), minZ = cp.getMinBlockZ();
                AABB area = new AABB(minX, level.getMinBuildHeight(), minZ, minX + 16, level.getMaxBuildHeight(), minZ + 16);
                for (Mob mob : level.getEntitiesOfClass(Mob.class, area.inflate(1.0))) {
                    if (mob instanceof EnderDragon) continue; // the dragon ignores the border
                    // the chunk's own mob always, others only if their center is in the chunk
                    boolean own = mob.getUUID().equals(data.mobs.get(key));
                    if (!own && (mob.getBlockX() >> 4 != cp.x || mob.getBlockZ() >> 4 != cp.z)) continue;
                    clamp(mob, minX, minZ);
                }
            }
        }
    }

    private static void clamp(Entity e, int minX, int minZ) {
        double hw = Math.min(e.getBbWidth() / 2.0, 8.0);
        double x = Mth.clamp(e.getX(), minX + hw, minX + 16 - hw);
        double z = Mth.clamp(e.getZ(), minZ + hw, minZ + 16 - hw);
        if (x == e.getX() && z == e.getZ()) return;
        Vec3 v = e.getDeltaMovement();
        e.setDeltaMovement(x != e.getX() ? 0 : v.x, v.y, z != e.getZ() ? 0 : v.z);
        e.setPos(x, e.getY(), z);
        e.hurtMarked = true;
    }

    /** The chunk's mob died (or was removed) → its border opens until a new chunk is entered. */
    private static void onMobGone(Entity entity) {
        if (entity.level().isClientSide()) return;
        MinecraftServer server = entity.getServer();
        if (server == null) return;
        ChallengeData data = ChallengeData.get(server);
        String key = null;
        for (Map.Entry<String, UUID> en : data.mobs.entrySet()) {
            if (en.getValue().equals(entity.getUUID())) key = en.getKey();
        }
        if (key == null) return;
        data.mobs.remove(key);
        data.setDirty();
        if (!data.running) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (key.equals(CURRENT.get(p.getUUID()))) {
                p.sendSystemMessage(Component.literal("Mob besiegt - die Border ist offen!").withStyle(ChatFormatting.GREEN));
            }
        }
    }

    private static void sendBorder(ServerPlayer player, ChunkPos cp) {
        WorldBorder border = new WorldBorder();
        // Level's world border divides its center by the dimension's coordinateScale (Nether: 8) when
        // read on the client, so the packet must carry center * scale to land on the real chunk
        double scale = player.serverLevel().dimensionType().coordinateScale();
        border.setCenter((cp.getMinBlockX() + 8.0) * scale, (cp.getMinBlockZ() + 8.0) * scale);
        border.setSize(16.0);
        border.setWarningBlocks(0);
        border.setWarningTime(0);
        player.connection.send(new ClientboundInitializeBorderPacket(border));
    }

    // ---------------------------------------------------------------- chunk conversion

    private static Block convertChunk(ServerLevel level, ChunkPos cp) {
        List<Block> list = Whitelists.blocks;
        Block block = list.get(level.random.nextInt(list.size()));
        BlockState target = block.defaultBlockState();

        LevelChunk chunk = level.getChunk(cp.x, cp.z);
        LevelChunkSection[] sections = chunk.getSections();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minX = cp.getMinBlockX();
        int minZ = cp.getMinBlockZ();
        // no neighbour updates / shape updates: avoids lag, falling blocks, item drops
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (section.hasOnlyAir()) continue;
            int baseY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        BlockState state = section.getBlockState(x, y, z);
                        if (state.isAir() || state == target || keep(state)) continue;
                        pos.set(minX + x, baseY + y, minZ + z);
                        if (state.hasBlockEntity()) {
                            Clearable.tryClear(level.getBlockEntity(pos)); // no chest contents spilling out
                        }
                        level.setBlock(pos, target, flags);
                    }
                }
            }
        }
        return block;
    }

    // ---------------------------------------------------------------- mob spawn

    private static Entity spawnMob(ServerLevel level, ServerPlayer player, ChunkPos cp) {
        List<EntityType<?>> list = Whitelists.mobs;
        EntityType<?> type = list.get(level.random.nextInt(list.size()));
        Entity entity = type.create(level);
        if (entity == null) return null;

        Vec3 spot = findSpot(level, player, cp, type.getDimensions());
        entity.moveTo(spot.x, spot.y, spot.z, level.random.nextFloat() * 360f, 0f);
        if (entity instanceof Mob mob) {
            EventHooks.finalizeMobSpawn(mob, level, level.getCurrentDifficultyAt(BlockPos.containing(spot)),
                    MobSpawnType.COMMAND, null);
            mob.setPersistenceRequired();
        }
        entity.setGlowingTag(true);
        level.addFreshEntityWithPassengers(entity);
        for (Entity passenger : entity.getIndirectPassengers()) passenger.setGlowingTag(true);
        if (entity.getVehicle() != null) entity.getVehicle().setGlowingTag(true);
        return entity;
    }

    /**
     * A free spot inside the chunk at roughly the player's height: first with solid ground below,
     * then floating; searches up/down from the player's Y. Falls back to the player's position.
     */
    private static Vec3 findSpot(ServerLevel level, ServerPlayer player, ChunkPos cp, EntityDimensions dim) {
        return findSpot(level, player.getBlockX(), player.getBlockY(), player.getBlockZ(), cp, dim, true, player.position());
    }

    /**
     * @param forMob true: keep away from the origin (the player); false (player respawn): also avoid
     *               fluids and fire
     */
    private static Vec3 findSpot(ServerLevel level, int px, int py, int pz, ChunkPos cp, EntityDimensions dim,
                                 boolean forMob, Vec3 fallback) {
        int minX = cp.getMinBlockX(), minZ = cp.getMinBlockZ();
        double hw = Math.min(dim.width() / 2.0, 8.0);

        List<int[]> columns = new ArrayList<>(256);
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) columns.add(new int[] {minX + x, minZ + z});
        Collections.shuffle(columns, new java.util.Random(level.random.nextLong()));

        for (int pass = 0; pass < 2; pass++) {
            for (int d = 0; d <= 16; d++) {
                for (int sign = 1; sign >= -1; sign -= 2) {
                    if (d == 0 && sign < 0) continue;
                    int y = py + d * sign;
                    if (y <= level.getMinBuildHeight() || y >= level.getMaxBuildHeight() - 1) continue;
                    for (int[] c : columns) {
                        int x = c[0], z = c[1];
                        if (forMob && Math.abs(x - px) <= 1 && Math.abs(z - pz) <= 1 && Math.abs(y - py) <= 1) continue;
                        double cx = Mth.clamp(x + 0.5, minX + hw, minX + 16 - hw);
                        double cz = Mth.clamp(z + 0.5, minZ + hw, minZ + 16 - hw);
                        AABB box = dim.makeBoundingBox(cx, y, cz);
                        if (!level.noCollision(box)) continue;
                        if (!forMob && level.getBlockStates(box.inflate(0, 1, 0))
                                .anyMatch(s -> s.is(BlockTags.FIRE) || !s.getFluidState().isEmpty())) continue;
                        if (pass == 0) {
                            BlockPos below = BlockPos.containing(cx, y - 1, cz);
                            if (level.getBlockState(below).getCollisionShape(level, below).isEmpty()) continue;
                        }
                        return new Vec3(cx, y, cz);
                    }
                }
            }
        }
        return fallback;
    }
}
