package local.cinder;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Zones with the {@code ecological_succession} attribute (see {@link ZoneData.ZoneAttribute}). Server side, per
 * player, counted from entering the zone (leaving resets everything):
 * <ul>
 *   <li>0 s: screen overlay starts growing (client, {@link local.cinder.client.SuccessionOverlay}); azalea leaf
 *       break/place sounds around the player, many during the {@link #BUILD_UP_TICKS} build-up, then about every 2 s;</li>
 *   <li>5 s: one Warden heartbeat (played by the client, relative to the listener so it follows the player); from then on a heartbeat every 3 s, always halfway between two damage ticks;</li>
 *   <li>7 s: main effect: poisoned hearts (client), 2 HP damage every 3 s (damage type
 *       {@code cinder:ecological_succession}, ignores armour, can kill) , hidden Hunger I (exhaustion only) and no sprint boost ({@link SprintMomentum}).</li>
 *   <li>A {@link GasMaskItem} with filter time left blocks the 7 s effects (overlay and sounds stay); its filter runs down
 *       only while it blocks them.</li>
 * </ul>
 * Spectators are never affected; creative players see and hear everything but take no damage (vanilla invulnerability).
 */
public final class EcologicalSuccession {
    public static final int BUILD_UP_TICKS = 200;        // same as the client overlay rim (10 s)
    public static final int FIRST_HEARTBEAT = 100;       // 5 s
    public static final int EFFECT_START = 140;          // 7 s
    public static final int DAMAGE_INTERVAL = 60;        // 3 s
    public static final float DAMAGE = 2.0f;             // 2 HP = one heart (user, was 1)
    /** Vanilla Hunger I exhaustion per tick. */
    public static final float HUNGER_EXHAUSTION = 0.005f;
    /** Leaf sound gaps: during the build-up, and afterwards (about every 6 s). */
    private static final int LEAF_GAP_MIN_BUILD = 4, LEAF_GAP_MAX_BUILD = 12;
    private static final int LEAF_GAP_MIN = 30, LEAF_GAP_MAX = 50; // about every 2 s (user, was ~6 s)

    public static final ResourceKey<DamageType> DAMAGE_TYPE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "ecological_succession"));

    private static final class State {
        int ticks;
        int nextLeaf;
        int sentStage = -1;
    }

    private static final Map<UUID, State> STATES = new HashMap<>();

    private EcologicalSuccession() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EcologicalSuccession::onServerTick);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> STATES.remove(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> STATES.remove(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> STATES.remove(e.getEntity().getUUID()));
    }

    /** True while the main effect (from 7 s in the zone) runs for this player. */
    public static boolean isEffectActive(ServerPlayer player) {
        State s = STATES.get(player.getUUID());
        return s != null && s.ticks >= EFFECT_START && !GasMaskItem.protects(player);
    }

    static boolean inZone(ZoneData data, ServerPlayer player) {
        if (player.isSpectator() || !player.isAlive()) return false;
        for (ZoneData.Zone zone : data.zones()) {
            if (zone.has(ZoneData.ZoneAttribute.ECOLOGICAL_SUCCESSION)
                    && zone.contains(player.level().dimension(), player.getX(), player.getY(), player.getZ())) {
                return true;
            }
        }
        return false;
    }

    private static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        ZoneData data = ZoneData.get(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            State s = STATES.computeIfAbsent(player.getUUID(), id -> new State());
            if (!inZone(data, player)) {
                s.ticks = 0;
                s.nextLeaf = 0;
                send(player, s, 0);
                continue;
            }
            int t = ++s.ticks;
            boolean masked = GasMaskItem.protects(player);
            send(player, s, t >= EFFECT_START && !masked ? 2 : 1);
            RandomSource random = player.getRandom();

            // leaves rustling around the player
            if (t >= s.nextLeaf) {
                boolean buildUp = t < BUILD_UP_TICKS;
                playLeafSound(player, random, buildUp);
                s.nextLeaf = t + (buildUp
                        ? LEAF_GAP_MIN_BUILD + random.nextInt(LEAF_GAP_MAX_BUILD - LEAF_GAP_MIN_BUILD + 1)
                        : LEAF_GAP_MIN + random.nextInt(LEAF_GAP_MAX - LEAF_GAP_MIN + 1));
            }
            // heartbeat at 5 s, then every 3 s halfway between two damage ticks (8.5 s, 11.5 s, ...); none behind a working Gas Mask
            int firstBetween = EFFECT_START + DAMAGE_INTERVAL / 2;
            if (!masked && (t == FIRST_HEARTBEAT || (t >= firstBetween && (t - firstBetween) % DAMAGE_INTERVAL == 0))) {
                // client plays the heartbeat attached to the listener (follows the player) + a subtle screen pulse
                PacketDistributor.sendToPlayer(player, new SuccessionPayload(s.sentStage | SuccessionPayload.HEARTBEAT));
            }
            if (t >= EFFECT_START && masked) {
                // the Gas Mask filter runs down only while it actually protects against the effect
                if ((t - EFFECT_START) % 20 == 0) {
                    var mask = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD);
                    GasMaskItem.setFilterTicks(mask, GasMaskItem.filterTicks(mask) - 20);
                }
                continue;
            }
            // hidden Hunger I: same exhaustion as the vanilla effect (0.005 per tick), but no icon, particles or green bar
            if (t >= EFFECT_START) player.causeFoodExhaustion(HUNGER_EXHAUSTION);
            // 2 HP every 3 s from 7 s (7 s, 10 s, 13 s, ...)
            if (t >= EFFECT_START && (t - EFFECT_START) % DAMAGE_INTERVAL == 0) {
                DamageSource source = new DamageSource(player.level().registryAccess()
                        .registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE_TYPE));
                player.hurt(source, DAMAGE);
            }
        }
    }

    private static void send(ServerPlayer player, State s, int stage) {
        if (s.sentStage == stage) return;
        s.sentStage = stage;
        PacketDistributor.sendToPlayer(player, new SuccessionPayload(stage));
    }

    /** Azalea leaves breaking or being placed somewhere 1.5..4 blocks around the player (only this player hears it). */
    private static void playLeafSound(ServerPlayer player, RandomSource random, boolean buildUp) {
        SoundEvent sound = random.nextBoolean() ? SoundEvents.AZALEA_LEAVES_BREAK : SoundEvents.AZALEA_LEAVES_PLACE;
        double angle = random.nextDouble() * Math.PI * 2;
        double dist = 1.5 + random.nextDouble() * 2.5;
        double x = player.getX() + Math.cos(angle) * dist;
        double y = player.getEyeY() + (random.nextDouble() - 0.3) * 2.0;
        double z = player.getZ() + Math.sin(angle) * dist;
        float volume = buildUp ? 0.9f + random.nextFloat() * 0.3f : 0.6f + random.nextFloat() * 0.3f;
        float pitch = 0.8f + random.nextFloat() * 0.35f;
        play(player, sound, SoundSource.BLOCKS, x, y, z, volume, pitch, random);
    }

    private static void play(ServerPlayer player, SoundEvent sound, SoundSource source, double x, double y, double z,
                             float volume, float pitch, RandomSource random) {
        Holder<SoundEvent> holder = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound);
        player.connection.send(new ClientboundSoundPacket(holder, source, x, y, z, volume, pitch, random.nextLong()));
    }
}
