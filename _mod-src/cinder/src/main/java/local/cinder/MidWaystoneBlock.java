package local.cinder;

import com.mojang.serialization.MapCodec;
import net.blay09.mods.balm.api.Balm;
import net.blay09.mods.waystones.api.MutableWaystone;
import net.blay09.mods.waystones.api.TeleportFlags;
import net.blay09.mods.waystones.api.Waystone;
import net.blay09.mods.waystones.api.WaystoneTypes;
import net.blay09.mods.waystones.block.WaystoneBlock;
import net.blay09.mods.waystones.block.entity.WaystoneBlockEntityBase;
import net.blay09.mods.waystones.core.PlayerWaystoneManager;
import net.blay09.mods.waystones.core.WaystoneManagerImpl;
import net.blay09.mods.waystones.core.WaystoneSyncManager;
import net.blay09.mods.waystones.menu.ModMenus;
import net.blay09.mods.waystones.menu.WaystoneSelectionListBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;
import java.util.Set;

/**
 * The neutral Mid Waystone. Looks exactly like a mossy waystone (it is a real Waystones waystone), but works
 * like a portstone: it never shows up as a teleport target (see {@link GameManager#onBuildSelectionMenu} and
 * {@link GameManager#onTeleportPre}), its menu lists the player's own team waystones, and every successful
 * teleport away scores a "Mid Dunk" game point for the player's team.
 */
public class MidWaystoneBlock extends WaystoneBlock {
    public MidWaystoneBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(MidWaystoneBlock::new);
    }

    /** The name is fixed, so don't pop up the rename screen. */
    @Override
    protected boolean shouldOpenMenuWhenPlaced() {
        return false;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof WaystoneBlockEntityBase be
                && be.getWaystone() instanceof MutableWaystone mutable) {
            mutable.setName(Component.literal("Mid"));
            WaystoneManagerImpl.get(serverLevel.getServer()).updateWaystone(be.getWaystone());
        }
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.SUCCESS;

        CinderTeam team = CinderTeam.of(serverPlayer);
        if (team == null && !serverPlayer.isCreative()) {
            serverPlayer.displayClientMessage(Component.literal("You need to be in a team to use the Mid Waystone!")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }

        // "Activate" it for the player only so its runes glow like on a normal waystone; it is filtered
        // out of every selection menu, so it never becomes a target.
        if (level.getBlockEntity(pos) instanceof WaystoneBlockEntityBase be) {
            Waystone self = be.getWaystone();
            if (!PlayerWaystoneManager.isWaystoneActivated(serverPlayer, self)) {
                PlayerWaystoneManager.activateWaystone(serverPlayer, self);
                WaystoneSyncManager.sendActivatedWaystones(serverPlayer);
            }
        }

        // Own team's waystones; creative players without a team see every team waystone.
        List<Waystone> targets = WaystoneManagerImpl.get(serverPlayer.server)
                .getWaystonesByType(WaystoneTypes.WAYSTONE)
                .filter(w -> {
                    CinderTeam owner = GameManager.teamOf(serverPlayer.server, w);
                    return owner != null && (team == null || owner == team);
                })
                .toList();

        Balm.getNetworking().openGui(serverPlayer, new WaystoneSelectionListBuilder(serverPlayer)
                .withWaystones(targets)
                .withTargetKind(WaystoneTypes.WAYSTONE)
                .withFlags(Set.of(TeleportFlags.PORTSTONE))
                .withPostTeleportHandler(ctx -> serverPlayer.server.execute(() -> GameManager.onMidDunk(serverPlayer)))
                .buildMenuProvider(ModMenus.portstoneSelection.get(), Component.translatable("block.cinder.mid_waystone")));
        return InteractionResult.SUCCESS;
    }
}
