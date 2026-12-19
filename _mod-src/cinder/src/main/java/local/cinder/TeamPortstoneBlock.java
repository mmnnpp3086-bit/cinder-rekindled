package local.cinder;

import com.mojang.serialization.MapCodec;
import net.blay09.mods.balm.api.Balm;
import net.blay09.mods.waystones.api.TeleportFlags;
import net.blay09.mods.waystones.api.Waystone;
import net.blay09.mods.waystones.api.WaystoneTypes;
import net.blay09.mods.waystones.block.PortstoneBlock;
import net.blay09.mods.waystones.core.WaystoneManagerImpl;
import net.blay09.mods.waystones.menu.ModMenus;
import net.blay09.mods.waystones.menu.WaystoneSelectionListBuilder;
import net.minecraft.server.level.ServerPlayer;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A regular Waystones portstone in the team's colour (menu, block entity, renderer come from Waystones),
 * but only members of that team can open it (no creative bypass), and its menu lists only that team's
 * waystones (all of them, activated or not).
 */
public class TeamPortstoneBlock extends PortstoneBlock {
    private final CinderTeam team;

    public TeamPortstoneBlock(CinderTeam team, Properties properties) {
        super(team.dyeColor(), properties);
        this.team = team;
    }

    public CinderTeam getTeam() {
        return team;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(p -> new TeamPortstoneBlock(team, p));
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (CinderTeam.of(player) != team) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.literal("Only Team ")
                        .withStyle(ChatFormatting.RED)
                        .append(Component.literal(team.teamName).withStyle(team.color))
                        .append(Component.literal(" can use this portstone!").withStyle(ChatFormatting.RED)), true);
            }
            return InteractionResult.FAIL;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            List<Waystone> targets = WaystoneManagerImpl.get(serverPlayer.server)
                    .getWaystonesByType(WaystoneTypes.WAYSTONE)
                    .filter(w -> GameManager.teamOf(serverPlayer.server, w) == team)
                    .toList();
            Balm.getNetworking().openGui(serverPlayer, new WaystoneSelectionListBuilder(serverPlayer)
                    .withWaystones(targets)
                    .withTargetKind(WaystoneTypes.WAYSTONE)
                    .withFlags(Set.of(TeleportFlags.PORTSTONE))
                    .buildMenuProvider(ModMenus.portstoneSelection.get(),
                            Component.translatable("container.waystones." + getColor().getSerializedName() + "_portstone")));
        }
        return InteractionResult.SUCCESS;
    }
}
