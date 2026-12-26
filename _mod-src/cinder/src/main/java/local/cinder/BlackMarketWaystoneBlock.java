package local.cinder;

import com.mojang.serialization.MapCodec;
import net.blay09.mods.balm.api.Balm;
import net.blay09.mods.waystones.api.TeleportFlags;
import net.blay09.mods.waystones.api.WaystoneTypes;
import net.blay09.mods.waystones.block.WaystoneBlock;
import net.blay09.mods.waystones.block.entity.WaystoneBlockEntityBase;
import net.blay09.mods.waystones.menu.ModMenus;
import net.blay09.mods.waystones.menu.WaystoneSelectionListBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;
import java.util.Set;

/**
 * The Black Market Waystone: a deepslate waystone with a fixed name that can only be reached with a
 * {@link BlackMarketScrollItem} (see {@link BlackMarket}). Using the block itself works like a normal
 * portstone: it lists the waystones the player has activated.
 */
public class BlackMarketWaystoneBlock extends WaystoneBlock {
    public BlackMarketWaystoneBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(BlackMarketWaystoneBlock::new);
    }

    /** The name is fixed, so don't pop up the rename screen. */
    @Override
    protected boolean shouldOpenMenuWhenPlaced() {
        return false;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof WaystoneBlockEntityBase be) {
            BlackMarket.ensureName(level.getServer(), be.getWaystone());
        }
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.SUCCESS;

        if (level.getBlockEntity(pos) instanceof WaystoneBlockEntityBase be) {
            BlackMarket.ensureName(serverPlayer.server, be.getWaystone());
            BlackMarket.discover(serverPlayer, be.getWaystone());
        }

        // same targets as an uncoloured Waystones portstone; GameManager filters mid / enemy / black market ones
        Balm.getNetworking().openGui(serverPlayer, new WaystoneSelectionListBuilder(serverPlayer)
                .withTargetsForWaystoneType(WaystoneTypes.WAYSTONE)
                .withFlags(Set.of(TeleportFlags.PORTSTONE))
                .buildMenuProvider(ModMenus.portstoneSelection.get(), Component.literal(BlackMarket.NAME)));
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> list, TooltipFlag flag) {
        super.appendHoverText(stack, context, list, flag);
        list.add(Component.translatable("block.cinder.black_market_waystone.desc").withStyle(ChatFormatting.GRAY));
    }
}
