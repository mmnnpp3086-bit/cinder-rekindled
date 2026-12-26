package local.cinder;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.UseItemOnBlockEvent;

/**
 * Erz-, Metall- und Edelsteinbloecke sind nur Lager-Items: ausser im Creative nicht platzierbar.
 * Welche Bloecke das sind, steht im Block-Tag cinder:not_placeable (der auch in cinder:keeps_drops haengt).
 */
public final class NoStorageBlockPlacing {
    public static final TagKey<Block> NOT_PLACEABLE =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "not_placeable"));

    private NoStorageBlockPlacing() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(NoStorageBlockPlacing::onUseItemOnBlock);
    }

    /** ITEM_AFTER_BLOCK = direkt vor dem Platzieren; Kisten, Tueren usw. gehen mit dem Block in der Hand weiter auf. */
    private static void onUseItemOnBlock(UseItemOnBlockEvent event) {
        if (event.getUsePhase() != UseItemOnBlockEvent.UsePhase.ITEM_AFTER_BLOCK) return;
        if (!(event.getItemStack().getItem() instanceof BlockItem item)) return;
        if (!item.getBlock().defaultBlockState().is(NOT_PLACEABLE)) return;
        Player player = event.getPlayer();
        if (player != null && player.isCreative()) return;
        event.cancelWithResult(ItemInteractionResult.FAIL);
    }
}
