package local.cinder;

import io.redspace.irons_artifice.item.BulletContainerItem;
import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.MagazineContents;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Guns and Bullet Boxes of Iron's Artifice and its addons. Only touch this class when that mod is installed. */
final class ArtificeContents {
    private ArtificeContents() {}

    static boolean isGun(ItemStack stack) {
        return stack.getItem() instanceof GunItem;
    }

    /** New guns come loaded. */
    static void unload(ItemStack stack) {
        if (isGun(stack)) GunItem.setMagazine(stack, MagazineContents.EMPTY);
    }

    /** The bullets in a Bullet Box (don't modify), empty for anything else. */
    static List<ItemStack> bullets(ItemStack stack) {
        return stack.getItem() instanceof BulletContainerItem ? BulletContainerItem.contents(stack).stacks() : List.of();
    }
}
