package local.cinder;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Holds no data; exists so the client can render the team-coloured beacon beam. */
public class BannerStoneBlockEntity extends BlockEntity {
    public BannerStoneBlockEntity(BlockPos pos, BlockState state) {
        super(CinderRegistry.BANNER_STONE_BE.get(), pos, state);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
