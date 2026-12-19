package local.cinder;

import com.sk89q.worldedit.IncompleteRegionException;
import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.neoforge.NeoForgeAdapter;
import com.sk89q.worldedit.neoforge.NeoForgePlayer;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.regions.selector.CuboidRegionSelector;
import com.sk89q.worldedit.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;

/**
 * Everything that touches WorldEdit classes lives here, so Cinder still loads without WorldEdit.
 * Only call these after checking {@link ZoneCommand#hasWorldEdit()}.
 */
final class WorldEditBridge {
    private WorldEditBridge() {}

    /** The player's WorldEdit selection as bounding box (pos1/pos2, or any region shape's bounds). */
    record Selection(ResourceKey<Level> dimension, BlockPos min, BlockPos max) {}

    /** Returns the selection or null if the player has no complete selection. */
    @Nullable
    static Selection selection(ServerPlayer player) {
        NeoForgePlayer actor = NeoForgeAdapter.adaptPlayer(player);
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(actor);
        World world = session.getSelectionWorld();
        if (world == null) return null;
        try {
            Region region = session.getSelection(world);
            ServerLevel level = NeoForgeAdapter.adapt(world);
            BlockVector3 min = region.getMinimumPoint();
            BlockVector3 max = region.getMaximumPoint();
            return new Selection(level.dimension(),
                    new BlockPos(min.x(), min.y(), min.z()), new BlockPos(max.x(), max.y(), max.z()));
        } catch (IncompleteRegionException e) {
            return null;
        }
    }

    /** Sets the player's WorldEdit selection (cuboid pos1/pos2) to the given box. */
    static void select(ServerPlayer player, ServerLevel level, BlockPos min, BlockPos max) {
        NeoForgePlayer actor = NeoForgeAdapter.adaptPlayer(player);
        LocalSession session = WorldEdit.getInstance().getSessionManager().get(actor);
        World world = NeoForgeAdapter.adapt(level);
        CuboidRegionSelector selector = new CuboidRegionSelector(world,
                BlockVector3.at(min.getX(), min.getY(), min.getZ()), BlockVector3.at(max.getX(), max.getY(), max.getZ()));
        session.setRegionSelector(world, selector);
        session.dispatchCUISelection(actor);
    }
}
