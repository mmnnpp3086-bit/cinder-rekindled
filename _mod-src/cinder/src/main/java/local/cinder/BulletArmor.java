package local.cinder;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Bullets (damage type tag irons_artifice:bullet) by the part of the body they hit, for players and everything built like one:
 * head +50 %, arms and legs half. A helmet ignores as many headshots within ten seconds as it has Bounces, or with an
 * Iron Helmet Plate leaves them to the armor like hits on the chest; a carrier takes what hits
 * the chest until its plates are gone, then each {@link ArmorPieceItem} does. With an Iron Pauldron on
 * that shoulder it takes what hits the arm as well, with an Iron Leg Plate what hits the legs. All other damage is left alone.
 */
public final class BulletArmor {
    public static final float HEAD = 1.5F, LIMB = .5F;
    public static final int BOUNCE_COOLDOWN = 200;
    private static final TagKey<DamageType> BULLET = TagKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath("irons_artifice", "bullet"));

    public enum Part { HEAD, CHEST, ARM_LEFT, ARM_RIGHT, LEG, OTHER }

    /** where, and which way the bullet was going */
    public record Hit(Part part, Vec3 at, Vec3 direction) {}

    /** game times of the bounces of the last ten seconds, the oldest first */
    private static final Map<LivingEntity, Deque<Long>> BOUNCED = new WeakHashMap<>();

    private BulletArmor() {}

    static void register() {
        // after everything else that changes the damage or forbids it
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, BulletArmor::onDamage);
    }

    private static void onDamage(LivingIncomingDamageEvent event) {
        LivingEntity target = event.getEntity();
        DamageSource source = event.getSource();
        if (!(target.level() instanceof ServerLevel level) || !source.is(BULLET)) return;
        Hit hit = hit(target, source.getDirectEntity());
        switch (hit.part) {
            case HEAD -> {
                if (target instanceof ServerPlayer player && (BumpHelmetItem.isDown(BumpHelmetItem.wornMask(player)) || GasMaskItem.isWorn(player))) MaskHit.send(player);
                // without a carrier there is no armor to take it, so the helmet still bounces
                if (BumpHelmetItem.isIron(target.getItemBySlot(EquipmentSlot.HEAD)) && !IronCarrierItem.worn(target).isEmpty()) {
                    event.setAmount(event.getAmount() * HEAD);
                    absorb(event, level, target, hit);
                } else if (bounce(target)) {
                    event.setCanceled(true);
                    sparks(level, hit, 26, .42);
                    sound(level, source.getEntity(), target, hit.at, ArmorItems.BOUNCE.get(), 1.3F);
                } else {
                    event.setAmount(event.getAmount() * HEAD);
                }
            }
            case LEG -> {
                event.setAmount(event.getAmount() * LIMB);
                if (BeltItem.front(BeltItem.worn(target)).is(ArmorItems.IRON_LEG_PLATE.get()) && !IronCarrierItem.worn(target).isEmpty()) absorb(event, level, target, hit);
            }
            case ARM_LEFT, ARM_RIGHT -> {
                event.setAmount(event.getAmount() * LIMB);
                ItemStack shoulder = IronCarrierItem.shoulders(ModularItem.peek(IronCarrierItem.worn(target)))[hit.part == Part.ARM_LEFT ? 0 : 1];
                if (shoulder.is(ArmorItems.IRON_PAULDRON.get())) absorb(event, level, target, hit);
            }
            case CHEST -> absorb(event, level, target, hit);
            default -> {}
        }
    }

    /** The armor HP take the damage: first those of the carrier, then those of the other pieces. */
    private static void absorb(LivingIncomingDamageEvent event, ServerLevel level, LivingEntity target, Hit hit) {
        ItemStack carrier = IronCarrierItem.worn(target);
        float hp = carrier.isEmpty() ? 0 : IronCarrierItem.hp(carrier), more = ArmorPieceItem.worn(target, false), left = event.getAmount() - hp;
        if (hp + more <= 0 || event.getAmount() <= 0) return;
        if (hp > 0) IronCarrierItem.setHp(carrier, Math.max(0, -left));
        boolean broken = hp > 0 && IronCarrierItem.plates(Math.max(0, -left)) < IronCarrierItem.plates(hp);
        if (left > 0 && more > 0) {
            broken |= left >= more;
            left = ArmorPieceItem.take(target, left);
        }
        Entity shooter = event.getSource().getEntity();
        sparks(level, hit, 18, .32);
        sound(level, shooter, target, hit.at, ArmorItems.HIT.get(), 1.1F);
        if (broken) sound(level, shooter, target, hit.at, ArmorItems.BREAK.get(), 1);
        if (left > .001F) event.setAmount(left);
        else event.setCanceled(true);
    }

    /** All pellets of one shot arrive in the same tick and count as one headshot. */
    private static boolean bounce(LivingEntity target) {
        ItemStack helmet = target.getItemBySlot(EquipmentSlot.HEAD);
        if (!(helmet.getItem() instanceof BumpHelmetItem)) return false;
        long now = target.level().getGameTime();
        Deque<Long> used = BOUNCED.computeIfAbsent(target, t -> new ArrayDeque<>());
        if (!used.isEmpty() && used.peekLast() == now) return true;
        used.removeIf(at -> now - at >= BOUNCE_COOLDOWN || at > now);
        int bounces = BumpHelmetItem.bounces(helmet);
        if (used.size() >= bounces) return false;
        used.addLast(now);
        // none left: shows on the item how long until the next one is back
        if (used.size() == bounces && target instanceof Player player) {
            player.getCooldowns().addCooldown(helmet.getItem(), (int) (BOUNCE_COOLDOWN - (now - used.peekFirst())));
        }
        return true;
    }

    /** how far from his ears the shooter hears it at most */
    private static final double NEAR = 3;

    /** Whoever fired hears it as well as the one who was hit, however far away that is; everyone else from where it happened. */
    private static void sound(ServerLevel level, Entity shooter, LivingEntity target, Vec3 at, SoundEvent sound, float volume) {
        float pitch = .95F + level.random.nextFloat() * .1F;
        ServerPlayer player = shooter instanceof ServerPlayer p && p != target && p.level() == level ? p : null;
        level.playSound(player, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch);
        if (player == null) return;
        Vec3 ear = player.getEyePosition(), way = at.subtract(ear);
        Vec3 from = way.length() > NEAR ? ear.add(way.normalize().scale(NEAR)) : at;
        player.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), SoundSource.PLAYERS, from.x, from.y, from.z, volume, pitch, level.random.nextLong()));
    }

    /** Fly off the metal, back to where the bullet came from. */
    private static void sparks(ServerLevel level, Hit hit, int count, double speed) {
        RandomSource random = level.random;
        Vec3 at = hit.at.subtract(hit.direction.scale(.06));
        for (int i = 0; i < count; i++) {
            Vec3 v = hit.direction.scale(-.55).add(random.nextGaussian() * .5, random.nextGaussian() * .5 + .25, random.nextGaussian() * .5).scale(speed * (.5 + random.nextFloat()));
            level.sendParticles(ArmorItems.SPARK.get(), at.x, at.y, at.z, 0, v.x, v.y, v.z, 1);
        }
    }

    // ---------------------------------------------------------------- which part

    /** in the order of the boxes below */
    private static final Part[] PARTS = {Part.HEAD, Part.CHEST, Part.ARM_LEFT, Part.ARM_RIGHT, Part.LEG};

    public static Hit hit(LivingEntity target, Entity bullet) {
        Vec3 middle = target.position().add(0, target.getBbHeight() * .65, 0);
        if (bullet == null || bullet == target || bullet instanceof LivingEntity) {
            return new Hit(humanoid(target) ? Part.CHEST : Part.OTHER, middle, target.getLookAngle().scale(-1));
        }
        Vec3 dir = bullet.getDeltaMovement();
        if (dir.lengthSqr() < 1e-6) dir = middle.subtract(bullet.position());
        dir = dir.lengthSqr() < 1e-6 ? target.getLookAngle().scale(-1) : dir.normalize();
        Vec3 from = bullet.position().subtract(dir.scale(2));
        if (!humanoid(target)) {
            Vec3 at = target.getBoundingBox().clip(from, from.add(dir.scale(256))).orElse(middle);
            // crawling and gliding: the head comes first
            boolean lying = target instanceof Player && (target.hasPose(Pose.SWIMMING) || target.hasPose(Pose.FALL_FLYING));
            return new Hit(!lying ? Part.OTHER : dir.dot(Vec3.directionFromRotation(0, target.yBodyRot)) < -.6 ? Part.HEAD : Part.CHEST, at, dir);
        }
        // into the space of the body, which looks along +z
        float yaw = target.yBodyRot * Mth.DEG_TO_RAD;
        Vec3 a = from.subtract(target.position()).yRot(yaw), d = dir.yRot(yaw);
        double neck = target.getEyeHeight() - .23, legs = neck - .70 * Math.min(1, target.getEyeHeight() / 1.62);
        Part part = null;
        double best = 256;
        AABB[] boxes = {new AABB(-.25, neck, -.25, .25, neck + .5, .25), new AABB(-.25, legs, -.17, .25, neck, .17),
                new AABB(.25, legs, -.13, .5, neck, .13), new AABB(-.5, legs, -.13, -.25, neck, .13), new AABB(-.25, 0, -.13, .25, legs, .13)};
        for (int i = 0; i < boxes.length; i++) {
            Vec3 p = boxes[i].clip(a, a.add(d.scale(256))).orElse(null);
            if (p == null || p.distanceTo(a) >= best) continue;
            best = p.distanceTo(a);
            part = PARTS[i];
        }
        if (part == null) { // the hit box is wider than the body: where it passes closest to its middle
            double flat = d.x * d.x + d.z * d.z;
            best = flat < 1e-6 ? 2 : Math.max(0, -(a.x * d.x + a.z * d.z) / flat);
            Vec3 p = a.add(d.scale(best));
            part = p.y > neck ? Part.HEAD : p.y < legs ? Part.LEG : p.x > .25 ? Part.ARM_LEFT : p.x < -.25 ? Part.ARM_RIGHT : Part.CHEST;
        }
        return new Hit(part, from.add(dir.scale(best)), dir);
    }

    private static boolean humanoid(LivingEntity entity) {
        return entity.getBbHeight() >= 1.4 && entity.getBbWidth() <= .8 && entity.getEyeHeight() > 1.1;
    }
}
