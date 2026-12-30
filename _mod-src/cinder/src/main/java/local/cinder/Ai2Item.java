package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * AI-2: a small plastic medkit, one use. Hold right-click: the box is opened and the syringe goes into the other arm;
 * that is when the use finishes, {@link Ai2Effect} starts and the item is gone. Closing the box and throwing it away
 * comes after that and is only an animation ({@link Ai2Client}).
 */
public class Ai2Item extends Item {
    /** until the syringe is empty, without a {@link MedPouchItem} */
    public static final int USE_TICKS = 32;
    /** closing the box and throwing it away; the next one can't be used before that */
    public static final int TAIL_TICKS = 22;

    /** {@link Ai2Effect} amplifier */
    private final int level;

    public Ai2Item(int level, Properties properties) {
        super(properties);
        this.level = level;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        String refused = null;
        MobEffectInstance active = player.getEffect(CinderRegistry.FIRST_AID);
        if (player.getHealth() >= player.getMaxHealth()) {
            refused = "You are already at full health";
        } else if (active != null && active.getAmplifier() >= level) {
            refused = "You are already healing";
        }
        if (refused != null) {
            if (world.isClientSide()) player.displayClientMessage(Component.literal(refused), true);
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return MedPouchItem.ticks(entity, USE_TICKS);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level world, LivingEntity entity) {
        if (!world.isClientSide()) {
            entity.addEffect(new MobEffectInstance(CinderRegistry.FIRST_AID, MobEffectInstance.INFINITE_DURATION, level, false, false, true));
        }
        if (entity instanceof Player player) {
            int tail = MedPouchItem.ticks(player, TAIL_TICKS);
            player.getCooldowns().addCooldown(CinderRegistry.AI2_ORANGE.get(), tail);
            player.getCooldowns().addCooldown(CinderRegistry.AI2_BLUE.get(), tail);
        }
        stack.consume(1, entity);
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Heals " + Ai2Effect.healthPerSecond(level) + " HP per second").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Stops at full health or when you take damage").withStyle(ChatFormatting.GRAY));
    }
}
