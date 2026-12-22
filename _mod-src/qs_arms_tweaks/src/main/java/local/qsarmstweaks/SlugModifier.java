package local.qsarmstweaks;

import io.redspace.irons_artifice.config.GunConfig;
import io.redspace.irons_artifice.data.ShotComponentMap;
import io.redspace.irons_artifice.data.ShotComponents;
import io.redspace.irons_artifice.data.Value;
import io.redspace.irons_artifice.data.ValueModifier;
import io.redspace.irons_artifice.gun.ShotProfile;
import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.modifier.ModifierItem;
import io.redspace.irons_artifice.modifier.ValueStackModifier;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * Slug: a gun that fires several projectiles per shot fires a single one that carries the damage of the whole
 * shot (DAMAGE is the sum of all pellets), +15% damage, -2 spread. Does nothing on guns whose own projectile
 * count is 1, even if Scattershot raises it; the modifier menu does not accept it there (GunContainerMixin).
 */
public final class SlugModifier extends ValueStackModifier {
    public static final double DAMAGE_BONUS = 0.15;
    public static final double SPREAD = -2.0;

    public SlugModifier() {
        super(Map.of(
                ShotComponents.DAMAGE, new ValueModifier(DAMAGE_BONUS, ValueModifier.Operation.MULTIPLY_TOTAL),
                ShotComponents.SPREAD, new ValueModifier(SPREAD, ValueModifier.Operation.ADD)));
    }

    @Override
    public void apply(ShotComponentMap components) {
        if (firesMultiple(components)) {
            super.apply(components);
        }
    }

    @Override
    public void getDescriptionText(Consumer<Component> builder) {
        builder.accept(Component.translatable("tooltip.qs_arms_tweaks.slug_single").withStyle(ChatFormatting.GREEN));
        super.getDescriptionText(builder);
        builder.accept(Component.translatable("tooltip.qs_arms_tweaks.slug_only_multi").withStyle(ChatFormatting.GRAY));
    }

    /**
     * After all modifiers and attributes (GunplayManagerMixin): collapse the shot to one projectile. Done last, so
     * the slot order does not matter; Scattershot's extra pellets end up as extra damage of the single slug.
     */
    public static void collapse(ShotProfile shot) {
        if (firesMultiple(shot.components()) && isInstalled(shot.itemStack())) {
            shot.components().set(ShotComponents.PROJECTILE_COUNT, Value.of(1.0));
        }
    }

    /** Whether the gun itself, without modifiers, fires more than one projectile per shot. */
    public static boolean canInstallOn(ItemStack gunStack) {
        if (!(gunStack.getItem() instanceof GunItem gun)) {
            return false;
        }
        ShotComponentMap base = gun.getGun().baseProfile();
        GunConfig.handleConfigModifications(gun, base);
        return firesMultiple(base);
    }

    public static boolean isSlug(ItemStack stack) {
        return stack.getItem() instanceof ModifierItem item && item.getModifier() instanceof SlugModifier;
    }

    /** Value.base() is the gun's own count; modifiers are kept separately. */
    private static boolean firesMultiple(ShotComponentMap components) {
        return Math.round(components.getOrDefault(ShotComponents.PROJECTILE_COUNT).base()) > 1;
    }

    private static boolean isInstalled(ItemStack gun) {
        for (ItemStack modifier : gun.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems()) {
            if (isSlug(modifier)) {
                return true;
            }
        }
        return false;
    }
}
