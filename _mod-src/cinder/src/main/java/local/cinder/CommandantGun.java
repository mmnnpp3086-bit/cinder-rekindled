package local.cinder;

import io.redspace.irons_artifice.api.GunShootEvent;
import io.redspace.irons_artifice.entity.ai.RangedGunAttackGoal;
import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.GunplayManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;

/** Iron's Artifice side of {@link CommandantEntity}; only touched when that mod is loaded. */
final class CommandantGun {
    private CommandantGun() {}

    static ItemStack gun() {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("irons_artifice", "blackpowder_revolver")));
    }

    /** Same aiming and volley times as the Illificer. */
    static Goal attackGoal(CommandantEntity mob) {
        return new RangedGunAttackGoal<>(mob, 32f, 10, 30, 30, 60);
    }

    static boolean isReloading(CommandantEntity mob) {
        return GunItem.isReloading(mob.getMainHandItem());
    }

    /** Fresh cylinder while nobody is around. */
    static void topUp(CommandantEntity mob) {
        ItemStack stack = mob.getMainHandItem();
        if (stack.getItem() instanceof GunItem gun && !GunItem.isReloading(stack) && GunItem.getMagazine(stack).count() < gun.magazineCapacity()) {
            GunplayManager.attemptStartReload(mob, stack);
        }
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((GunShootEvent.Post event) -> {
            if (event.getEntity() instanceof CommandantEntity mob && !mob.level().isClientSide) mob.shotFired();
        });
    }
}
