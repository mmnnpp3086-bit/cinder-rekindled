package local.cinder;

import net.blay09.mods.waystones.api.Waystone;
import net.blay09.mods.waystones.api.WaystonesAPI;
import net.blay09.mods.waystones.api.error.WaystoneTeleportError;
import net.blay09.mods.waystones.api.trait.IResetUseOnDamage;
import net.blay09.mods.waystones.config.WaystonesConfig;
import net.blay09.mods.waystones.item.ScrollItemBase;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Single-use scroll, the only way to a {@link BlackMarketWaystoneBlock}. Used like the Waystones scrolls
 * (hold right click, interrupted by damage); only consumed once the teleport has succeeded.
 */
public class BlackMarketScrollItem extends ScrollItemBase implements IResetUseOnDamage {
    /** Keeps a second use from starting while the destination chunks of the first one still load. */
    private static final int COOLDOWN_TICKS = 40;

    public BlackMarketScrollItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return WaystonesConfig.getActive().general.scrollUseTime;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (level.isClientSide || !(entity instanceof ServerPlayer player)) return stack;

        Waystone target = BlackMarket.findTarget(player);
        if (target == null) {
            fail(player, Component.literal("There is no Black Market Waystone in this world!"));
            return stack;
        }

        InteractionHand hand = player.getUsedItemHand();
        player.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        WaystonesAPI.createUncheckedDefaultTeleportContext(player, target, ctx -> {
                    ctx.setWarpItem(stack.copy());
                    ctx.setWarpHand(hand);
                })
                .ifLeft(ctx -> WaystonesAPI.tryTeleportAsync(ctx).thenAccept(result -> result
                        .ifLeft(entities -> {
                            // Waystones has just checked that the scroll is still in this hand
                            ItemStack held = player.getItemInHand(hand);
                            if (held.is(this)) held.consume(1, player);
                            BlackMarket.discover(player, target);
                        })
                        .ifRight(error -> fail(player, error))))
                .ifRight(error -> fail(player, error));
        return stack;
    }

    private static void fail(ServerPlayer player, WaystoneTeleportError error) {
        fail(player, error.getComponent());
    }

    private static void fail(ServerPlayer player, Component message) {
        player.displayClientMessage(message.copy().withStyle(ChatFormatting.RED), true);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> list, TooltipFlag flag) {
        list.add(Component.translatable("item.cinder.black_market_scroll.desc").withStyle(ChatFormatting.GRAY));
    }
}
