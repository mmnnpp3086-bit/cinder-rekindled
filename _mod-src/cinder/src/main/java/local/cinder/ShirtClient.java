package local.cinder;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import punchy.api.PunchyApi;

import java.util.HashMap;
import java.util.Map;

/** Looks of the {@link ShirtItem}: between the skin's jacket and the armor, the sleeves move with the arms. */
public final class ShirtClient {
    private record Parts(ModelResourceLocation body, ModelResourceLocation left, ModelResourceLocation right, ModelResourceLocation leftSlim, ModelResourceLocation rightSlim) {}

    private static final Map<Item, Parts> PARTS = new HashMap<>();
    private static final Map<String, Parts> BY_NAME = new HashMap<>();
    /** a jacket whose fur is pressed flat by the armor above it, by the item of the jacket */
    private static final Map<Item, Parts> FLAT = new HashMap<>();
    private static final String UNDER = "_under";

    private ShirtClient() {}

    /** Before the models are loaded. */
    static void init() {
        for (String name : ShirtItem.NAMES) load(name);
        for (String name : FurJacketItem.NAMES) {
            load(name);
            load(name + UNDER);
        }
        if (ModList.get().isLoaded("punchy")) Punchy.init();
    }

    private static void load(String name) {
        BY_NAME.put(name, new Parts(id(name, "body"), id(name, "left"), id(name, "right"), id(name, "left_slim"), id(name, "right_slim")));
    }

    /** Punchy draws the arms of the first person itself, and lets others draw on them. */
    private static final class Punchy {
        static void init() {
            // microseconds; the first calls are slow
            PunchyApi.budget("cinder:shirt", 500);
            PunchyApi.drawOnArm("cinder:shirt", draw -> {
                // through Minecraft: the mixin for the vanilla arm has already done it
                if (!draw.throughMinecraft() && draw.player() instanceof LivingEntity player && draw.poseStack() instanceof PoseStack pose
                        && draw.sink() instanceof MultiBufferSource buffers && draw.armPart() instanceof ModelPart arm) {
                    sleeve(arm, draw.leftArm(), pose, buffers, draw.light(), draw.overlay(), player);
                }
            });
        }
    }

    private static ModelResourceLocation id(String name, String part) {
        return ArmorClient.standalone("item/shirt/" + name + "_" + part);
    }

    private static Parts parts(ItemStack shirt) {
        if (PARTS.isEmpty()) {
            for (int i = 0; i < ShirtItem.NAMES.size(); i++) PARTS.put(ArmorItems.SHIRTS.get(i).get(), BY_NAME.get(ShirtItem.NAMES.get(i)));
            for (int i = 0; i < FurJacketItem.NAMES.size(); i++) {
                Item jacket = ArmorItems.JACKETS.get(i).get();
                PARTS.put(jacket, BY_NAME.get(FurJacketItem.NAMES.get(i)));
                FLAT.put(jacket, BY_NAME.get(FurJacketItem.NAMES.get(i) + UNDER));
            }
        }
        return PARTS.get(shirt.getItem());
    }

    /** All of it, on a posed model. */
    static void render(HumanoidModel<?> model, PoseStack pose, MultiBufferSource buffers, int light, int overlay, LivingEntity entity) {
        ItemStack shirt = ShirtItem.on(entity);
        Parts parts = parts(shirt);
        if (parts == null) return;
        if (!ChestRigItem.on(entity).isEmpty()) parts = FLAT.getOrDefault(shirt.getItem(), parts);
        pose.pushPose();
        model.body.translateAndRotate(pose);
        pose.translate(.5F, 14 / 16F, -.5F);
        pose.scale(-1, -1, 1);
        ArmorClient.model(pose, buffers, light, overlay, parts.body);
        pose.popPose();
        sleeve(model.leftArm, true, pose, buffers, light, overlay, entity);
        sleeve(model.rightArm, false, pose, buffers, light, overlay, entity);
    }

    /** One sleeve on an arm that is drawn with this pose, also for the arms in first person. */
    public static void sleeve(ModelPart arm, boolean left, PoseStack pose, MultiBufferSource buffers, int light, int overlay, LivingEntity entity) {
        ItemStack shirt = ShirtItem.on(entity);
        Parts parts = parts(shirt);
        if (parts == null || !arm.visible) return;
        if (FLAT.containsKey(shirt.getItem())) {
            ItemStack carrier = IronCarrierItem.worn(entity);
            if (!carrier.isEmpty() && !IronCarrierItem.shoulders(ModularItem.peek(carrier))[left ? 0 : 1].isEmpty()) parts = FLAT.get(shirt.getItem());
        }
        boolean slim = entity instanceof AbstractClientPlayer player && player.getSkin().model() == PlayerSkin.Model.SLIM;
        ArmorClient.limb(arm, pose, buffers, light, overlay, left ? slim ? parts.leftSlim : parts.left : slim ? parts.rightSlim : parts.right, 0);
    }

    public static void sleeve(ModelPart arm, boolean left, PoseStack pose, MultiBufferSource buffers, int light, LivingEntity entity) {
        sleeve(arm, left, pose, buffers, light, OverlayTexture.NO_OVERLAY, entity);
    }
}
