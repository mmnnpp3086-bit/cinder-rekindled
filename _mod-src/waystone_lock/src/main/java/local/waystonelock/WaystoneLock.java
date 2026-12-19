package local.waystonelock;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;

@Mod(WaystoneLock.MOD_ID)
public class WaystoneLock {
    public static final String MOD_ID = "waystone_lock";

    /** Blocks that cannot be broken outside creative mode. */
    public static final TagKey<Block> UNBREAKABLE =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(MOD_ID, "unbreakable"));

    public WaystoneLock() {
        NeoForge.EVENT_BUS.addListener(WaystoneLock::onBreakSpeed);
        NeoForge.EVENT_BUS.addListener(WaystoneLock::onBreak);
        NeoForge.EVENT_BUS.addListener(WaystoneLock::onExplosion);
    }

    public static boolean isLocked(BlockState state) {
        return state.is(UNBREAKABLE);
    }

    private static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        if (!event.getEntity().isCreative() && isLocked(event.getState())) {
            event.setCanceled(true);
        }
    }

    private static void onBreak(BlockEvent.BreakEvent event) {
        if (!event.getPlayer().isCreative() && isLocked(event.getState())) {
            event.setCanceled(true);
        }
    }

    private static void onExplosion(ExplosionEvent.Detonate event) {
        Level level = event.getLevel();
        event.getAffectedBlocks().removeIf(pos -> isLocked(level.getBlockState(pos)));
    }
}
