package local.cinder;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;

/**
 * Shared helpers for the Display Stand tweaks (deads_displays): the stand block itself is invisible,
 * has no collision, and can only be targeted (outline, open, break) by creative players.
 * Creative players holding the stand see a 2D marker sprite like Barrier/Light blocks.
 */
public final class DisplayStandTweaks {
    public static final ResourceLocation DISPLAY_STAND = ResourceLocation.fromNamespaceAndPath("deads_displays", "display_stand");
    public static final ResourceLocation MARKER_SPRITE = ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "block/display_stand_marker");

    private DisplayStandTweaks() {}

    public static boolean isDisplayStand(Block block) {
        return DISPLAY_STAND.equals(BuiltInRegistries.BLOCK.getKey(block));
    }

    /** True if the shape query comes from a creative-mode player (raytrace for outline/interaction). */
    public static boolean isCreativeContext(CollisionContext ctx) {
        return ctx instanceof EntityCollisionContext ec
                && ec.getEntity() instanceof Player player
                && player.isCreative();
    }
}
