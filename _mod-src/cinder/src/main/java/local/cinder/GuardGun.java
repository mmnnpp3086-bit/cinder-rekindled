package local.cinder;

import io.redspace.irons_artifice.entity.ai.RangedGunAttackGoal;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;

/** Iron's Artifice side of {@link ArmoredVillagerEntity}; only touched when that mod is loaded. */
final class GuardGun {
    private GuardGun() {}

    /** Same aiming and volley times as the Illificer. Works with whatever gun is in the main hand. */
    static Goal attackGoal(ArmoredVillagerEntity guard) {
        return new RangedGunAttackGoal<>(guard, 32f, 10, 30, 30, 60);
    }

    private static final ResourceLocation MOSIN = ResourceLocation.fromNamespaceAndPath("cinder_arms", "mosin_nagant");
    private static final ResourceLocation MUSKET = ResourceLocation.fromNamespaceAndPath("irons_artifice", "musket");

    /** Plain Mosin-Nagant of cinder_arms; a Musket if that mod is missing. */
    static ItemStack defaultGun() {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(MOSIN).orElseGet(() -> BuiltInRegistries.ITEM.get(MUSKET)));
    }

    /** Guards from before the Mosin-Nagant still carry a Musket. */
    static boolean isOldGun(ItemStack stack) {
        return MUSKET.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }
}
