package local.cinder;

import net.blay09.mods.waystones.api.Waystone;
import net.blay09.mods.waystones.core.WaystoneManagerImpl;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

import javax.annotation.Nullable;
import java.lang.reflect.Field;

/**
 * Ender pearls no longer teleport. Thrown, they fly like an Eye of Ender towards the nearest team
 * waystone of another team (same dimension) and are always used up (never drop back).
 */
public final class EnderPearlCompass {
    private static Field surviveField;

    private EnderPearlCompass() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EnderPearlCompass::onRightClickItem);
    }

    private static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        ItemStack stack = event.getItemStack();
        if (!stack.is(Items.ENDER_PEARL)) return;
        // never the vanilla pearl throw/teleport, on both sides (no client prediction either)
        event.setCanceled(true);
        Player player = event.getEntity();
        if (player.getCooldowns().isOnCooldown(stack.getItem())) {
            event.setCancellationResult(InteractionResult.FAIL);
            return;
        }
        if (!(player instanceof ServerPlayer sp) || !(sp.level() instanceof ServerLevel level)) {
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }

        BlockPos target = nearestEnemyWaystone(sp, level);
        if (target == null) {
            sp.displayClientMessage(Component.literal("No enemy waystone found in this dimension")
                    .withStyle(ChatFormatting.RED), true);
            event.setCancellationResult(InteractionResult.FAIL);
            return;
        }

        EyeOfEnder eye = new EyeOfEnder(level, sp.getX(), sp.getY(0.5), sp.getZ());
        eye.setItem(stack.copyWithCount(1));
        eye.signalTo(target);
        setSurvive(eye, false); // one use: never drops back
        level.addFreshEntity(eye);
        level.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.ENDER_EYE_LAUNCH, SoundSource.NEUTRAL,
                0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
        level.levelEvent(null, 1003, sp.blockPosition(), 0);
        sp.getCooldowns().addCooldown(stack.getItem(), 20);
        sp.awardStat(Stats.ITEM_USED.get(stack.getItem()));
        stack.consume(1, sp);
        sp.swing(event.getHand(), true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    /** Nearest team waystone in the player's dimension that does not belong to the player's team. */
    @Nullable
    private static BlockPos nearestEnemyWaystone(ServerPlayer player, ServerLevel level) {
        CinderTeam own = CinderTeam.of(player);
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (Waystone w : WaystoneManagerImpl.get(player.server).getWaystones().toList()) {
            if (!w.isValid() || !w.getDimension().equals(level.dimension())) continue;
            // team waystones are named after their team; cheap pre-filter before the block check
            if (CinderTeam.byTeamName(w.getName().getString().trim()) == null) continue;
            CinderTeam owner = GameManager.teamOf(player.server, w);
            if (owner == null || owner == own) continue;
            double d = w.getPos().distToCenterSqr(player.position());
            if (d < bestDist) {
                bestDist = d;
                best = w.getPos();
            }
        }
        return best;
    }

    private static void setSurvive(EyeOfEnder eye, boolean value) {
        try {
            if (surviveField == null) {
                surviveField = EyeOfEnder.class.getDeclaredField("surviveAfterDeath");
                surviveField.setAccessible(true);
            }
            surviveField.setBoolean(eye, value);
        } catch (ReflectiveOperationException e) {
            // field missing: the eye might drop back as a pearl, nothing else breaks
        }
    }
}
