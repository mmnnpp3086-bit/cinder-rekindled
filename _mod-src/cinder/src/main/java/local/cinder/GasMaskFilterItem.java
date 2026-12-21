package local.cinder;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Gas Mask Filter: hold right-click for {@link #USE_TICKS} while wearing a Gas Mask to reset its filter timer to 3:00
 * (the filter is used up). First-person animation: {@link local.cinder.client.GasMaskFilterClient}.
 */
public class GasMaskFilterItem extends Item {
    public static final int USE_TICKS = 80; // 4 s

    public GasMaskFilterItem(Properties properties) {
        super(properties);
    }

    private static boolean wearsMask(LivingEntity entity) {
        return entity.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof GasMaskItem;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack filter = player.getItemInHand(hand);
        if (!wearsMask(player)) return InteractionResultHolder.pass(filter);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(filter);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return USE_TICKS;
    }

    /** one ratchet click at the start of each of the 3 twists (1 s, 2 s, 3 s into the use), heard by everyone nearby */
    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (level.isClientSide()) return;
        int used = USE_TICKS - remaining;
        if (used % 20 == 0 && used >= 20 && used <= 60) {
            level.playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                    CinderRegistry.FILTER_TWIST.get(used / 20 - 1).get(), SoundSource.PLAYERS, 1.0f, 1.0f);
        }
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack filter, Level level, LivingEntity entity) {
        if (!level.isClientSide() && wearsMask(entity)) {
            GasMaskItem.setFilterTicks(entity.getItemBySlot(EquipmentSlot.HEAD), GasMaskItem.FILTER_TICKS_MAX);
            filter.consume(1, entity);
            level.playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                    SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 1.0f, 1.2f);
        }
        return filter;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Hold right-click while wearing a").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("Gas Mask to replace its filter").withStyle(ChatFormatting.GRAY));
    }
}
