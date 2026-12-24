package local.cinderarms;

import io.redspace.irons_artifice.api.ComposeShotEvent;
import io.redspace.irons_artifice.data.ShotComponents;
import io.redspace.irons_artifice.data.ValueModifier;
import io.redspace.irons_artifice.item.AttachmentMap;
import io.redspace.irons_artifice.item.GunItem;
import io.redspace.irons_artifice.modifier.ValueStackModifier;
import io.redspace.irons_artifice.registry.DataComponentRegistry;
import io.redspace.ironslib.kinetic_weapon.KineticWeapon;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;

/** Ember Sight: offenes Reflexvisier als Aufsatz. Rechtsklick halten = zielen (Darstellung: client/ReflexAim). */
public final class EmberSight extends ValueStackModifier {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(CinderArms.MODID, "ember_sight");
    public static final String BONE = "attachment_optic";

    /** Kamera-Recoil beim Zielen (Scope von Iron's: -50 %). */
    private static final double AIM_RECOIL = -0.35;

    public EmberSight() {
        super(Map.of()); // bewusst kein Spread-Bonus
    }

    @Override
    public void getDescriptionText(Consumer<Component> builder) {
        builder.accept(Component.translatable("modifier.cinder_arms.ember_sight").withStyle(ChatFormatting.AQUA));
        builder.accept(Component.translatable("modifier.cinder_arms.ember_sight.recoil", Math.round(-AIM_RECOIL * 100)).withStyle(ChatFormatting.BLUE));
    }

    @Override
    public Optional<DataComponentPatch> getPatch() {
        return Optional.of(DataComponentPatch.builder()
                .set(DataComponentRegistry.ATTACHMENT.get(), new AttachmentMap(Map.of(BONE, ID)))
                .build());
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ComposeShotEvent event) -> {
            if (isAiming(event.getEntity())) {
                event.getShotProfile().modifyValue(ShotComponents.CAMERA_RECOIL_MULTIPLIER, new ValueModifier(AIM_RECOIL, ValueModifier.Operation.MULTIPLY_TOTAL));
            }
        });
    }

    /** Scope und Bajonett belegen Rechtsklick bereits und gehen vor. */
    public static boolean canAim(ItemStack gun) {
        return gun.getItem() instanceof GunItem
                && ID.equals(gun.getOrDefault(DataComponentRegistry.ATTACHMENT.get(), AttachmentMap.EMPTY).attachments().get(BONE))
                && !GunItem.hasGunSpyglass(gun) && !KineticWeapon.has(gun);
    }

    public static boolean isAiming(LivingEntity entity) {
        return entity.isUsingItem() && entity.getUsedItemHand() == InteractionHand.MAIN_HAND && canAim(entity.getUseItem());
    }
}
