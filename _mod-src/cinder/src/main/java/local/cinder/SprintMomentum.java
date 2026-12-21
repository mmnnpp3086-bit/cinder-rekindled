package local.cinder;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Sprint-Schwung: wer ununterbrochen sprintet (ohne zu springen), wird schneller.
 * 0 bis 2,5 s linear bis +10 %, bis 3 s +10 % halten, ab 3 s +15 %.
 * Sprung, Sprint-Ende oder Fliegen setzt zurück.
 * Läuft nur auf dem Server; der Attribut-Modifier wird vom Spiel an den Client synchronisiert.
 */
public final class SprintMomentum {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("cinder", "sprint_momentum");
    private static final int RAMP_TICKS = 50;      // 2,5 s
    private static final int BOOST_TICKS = 60;     // 3 s
    private static final double RAMP_MAX = 0.10;
    private static final double BOOST = 0.15;

    private static final Map<UUID, Integer> SPRINT_TICKS = new HashMap<>();

    private SprintMomentum() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(SprintMomentum::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(SprintMomentum::onJump);
        NeoForge.EVENT_BUS.addListener(SprintMomentum::onLogout);
    }

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        UUID id = player.getUUID();
        boolean active = player.isSprinting() && player.isAlive() && !player.isSpectator()
                && !player.getAbilities().flying && !player.isFallFlying() && !player.isPassenger()
                && !EcologicalSuccession.isEffectActive(player); // no sprint boost under Ecological Succession
        int ticks = active ? SPRINT_TICKS.getOrDefault(id, 0) + 1 : 0;
        if (ticks == 0) SPRINT_TICKS.remove(id); else SPRINT_TICKS.put(id, Math.min(ticks, BOOST_TICKS));
        apply(player, bonus(ticks));
    }

    private static void onJump(LivingEvent.LivingJumpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        SPRINT_TICKS.remove(player.getUUID());
        apply(player, 0);
    }

    private static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SPRINT_TICKS.remove(event.getEntity().getUUID());
    }

    static double bonus(int ticks) {
        if (ticks <= 0) return 0;
        if (ticks >= BOOST_TICKS) return BOOST;
        if (ticks >= RAMP_TICKS) return RAMP_MAX;
        return RAMP_MAX * ticks / RAMP_TICKS;
    }

    private static void apply(ServerPlayer player, double amount) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        AttributeModifier current = speed.getModifier(ID);
        if (amount <= 0) {
            if (current != null) speed.removeModifier(ID);
            return;
        }
        if (current != null && Math.abs(current.amount() - amount) < 1.0e-6) return;
        speed.addOrUpdateTransientModifier(
                new AttributeModifier(ID, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
}
