package local.qsarmstweaks;

import io.redspace.irons_artifice.gun.GunProfile;
import io.redspace.irons_artifice.gun.Guns;
import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.item.MagazineContents;
import io.redspace.irons_artifice.registry.DataComponentRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;

/** Magazine capacity overrides (GunProfileCapacityMixin). Arquebus: 6 instead of 4. */
public final class GunCapacity {
    private GunCapacity() {
    }

    public static final int ARQUEBUS_CAPACITY = 6;

    public static Integer overrideFor(GunProfile profile) {
        if (profile == Guns.ARQUEBUS) {
            return ARQUEBUS_CAPACITY;
        }
        return null;
    }

    /** Newly made guns come with a full magazine of the new size. */
    public static void onModifyDefaultComponents(ModifyDefaultComponentsEvent event) {
        BuiltInRegistries.ITEM.forEach(item -> {
            if (item instanceof GunItem gun && overrideFor(gun.getGun()) != null) {
                event.modify(item, b -> b.set(DataComponentRegistry.MAGAZINE.get(), new MagazineContents(gun.magazineCapacity())));
            }
        });
    }
}
