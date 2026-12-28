package local.cinder;

import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;
import java.util.List;

/**
 * Single-use pillager scroll: hold right click to call in the ornithopter mob drop. The flight itself lives in the
 * separate mod ship_recorder and is called by reflection, so Cinder also loads without it. The scroll is only
 * consumed once the flight has been accepted.
 */
public class SpecialOrderScrollItem extends Item {
    /** Flight plan in ship_recorder; there is only this one destination so far. */
    private static final String MISSION = "sybau";
    private static final int USE_TICKS = 32;
    private static final int COOLDOWN_TICKS = 40;

    public SpecialOrderScrollItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return USE_TICKS;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return ItemUtils.startUsingInstantly(level, player, hand);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!(entity instanceof ServerPlayer player)) return stack;

        player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        String error = startDrop(player);
        if (error != null) {
            player.displayClientMessage(Component.literal(error).withStyle(ChatFormatting.RED), true);
            return stack;
        }
        // no message on success, for nobody: only the ship itself gives the drop away
        player.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 0.8F);
        stack.consume(1, player);
        return stack;
    }

    /** Null if the drop is on its way, otherwise the message for the player. */
    private static String startDrop(ServerPlayer player) {
        if (!ModList.get().isLoaded("ship_recorder")) return "There is nobody to take your order!";
        try {
            Method start = Class.forName("local.shiprecorder.MobDrops").getMethod("start", ServerPlayer.class, String.class);
            return (String) start.invoke(null, player, MISSION);
        } catch (ReflectiveOperationException | LinkageError e) {
            LogUtils.getLogger().error("Special Order Scroll could not start the drop '{}'", MISSION, e);
            return "Your order could not be placed!";
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.cinder.special_order_scroll.desc").withStyle(ChatFormatting.GRAY));
    }
}
