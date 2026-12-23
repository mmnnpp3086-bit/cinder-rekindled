package local.qsarmstweaks.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.redspace.irons_artifice.item.GunItem;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import org.joml.Vector3f;

/**
 * Draws every gun (Iron's, epiaa, cinder_arms) smaller as an item icon in GUIs. Only the "gui" display transform
 * changes; hand, ground, item frame and the gun modifier screen (FIXED) keep their size.
 */
public final class GunGuiScale {
    private GunGuiScale() {
    }

    /** 20 % smaller. */
    public static final float SCALE = 0.8f;

    static void register(ModelEvent.ModifyBakingResult event) {
        for (Item item : BuiltInRegistries.ITEM) {
            if (item instanceof GunItem) {
                event.getModels().computeIfPresent(ModelResourceLocation.inventory(BuiltInRegistries.ITEM.getKey(item)),
                        (id, model) -> new Scaled(model));
            }
        }
    }

    private static final class Scaled extends BakedModelWrapper<BakedModel> {
        private final ItemTransforms transforms;

        private Scaled(BakedModel model) {
            super(model);
            ItemTransforms t = model.getTransforms();
            // Scaling the translation too shrinks the icon around the slot center instead of shifting it.
            ItemTransform gui = new ItemTransform(t.gui.rotation, new Vector3f(t.gui.translation).mul(SCALE),
                    new Vector3f(t.gui.scale).mul(SCALE), t.gui.rightRotation);
            this.transforms = new ItemTransforms(t.thirdPersonLeftHand, t.thirdPersonRightHand, t.firstPersonLeftHand,
                    t.firstPersonRightHand, t.head, gui, t.ground, t.fixed, t.moddedTransforms);
        }

        @Override
        public ItemTransforms getTransforms() {
            return this.transforms;
        }

        @Override
        public BakedModel applyTransform(ItemDisplayContext context, PoseStack poseStack, boolean leftHand) {
            this.transforms.getTransform(context).apply(leftHand, poseStack);
            return this;
        }
    }
}
