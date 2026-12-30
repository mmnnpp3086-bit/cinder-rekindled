package local.cinder;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/** "First Aid" of the {@link Ai2Item}: heals 2 HP per second (+1 per level) until full health or any damage. */
public class Ai2Effect extends MobEffect {
    private static final int INTERVAL = 10;

    public Ai2Effect() {
        super(MobEffectCategory.BENEFICIAL, 0xE07A2C);
    }

    public static int healthPerSecond(int amplifier) {
        return 2 + amplifier;
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(Ai2Effect::onDamage);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int tick, int amplifier) {
        return tick % INTERVAL == 0;
    }

    /** false ends the effect */
    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        if (entity.level().isClientSide()) return true;
        entity.heal(healthPerSecond(amplifier) * INTERVAL / 20F);
        return entity.getHealth() < entity.getMaxHealth();
    }

    /** Hits on absorption hearts count too, hits that armor or a shield took completely do not. */
    private static void onDamage(LivingDamageEvent.Post event) {
        if (event.getNewDamage() > 0 || event.getReduction(DamageContainer.Reduction.ABSORPTION) > 0) {
            event.getEntity().removeEffect(CinderRegistry.FIRST_AID);
        }
    }
}
