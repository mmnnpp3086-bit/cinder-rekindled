package local.cinderstance;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import local.cinder.StanceClient;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;

/** The player in the inventory does not hold the backpack he looks into. */
@Mixin(InventoryScreen.class)
public class DollMixin {
    @WrapMethod(method = "renderEntityInInventory")
    private static void cinder$doll(GuiGraphics graphics, float x, float y, float scale, Vector3f translate, Quaternionf pose, Quaternionf camera, LivingEntity entity, Operation<Void> original) {
        boolean before = StanceClient.doll;
        StanceClient.doll = true;
        try {
            original.call(graphics, x, y, scale, translate, pose, camera, entity);
        } finally {
            StanceClient.doll = before;
        }
    }
}
