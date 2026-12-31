package local.cinder;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/**
 * The backpack every player always wears: cosmetic, not an item. Below it a rolled up banner in the colour of his
 * team, white without one, and on its lid the same name patch as on the carrier.
 */
final class BackpackLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ModelResourceLocation BAG = ArmorClient.part("backpack_bag"), LID = ArmorClient.part("backpack_lid"), STRAPS = ArmorClient.part("backpack_straps"),
            ROLL = ArmorClient.part("backpack_roll"), CLOTH = ArmorClient.part("backpack_cloth");
    /** model pixels of the body: front of the bag, back of the lid, where the loose end of the banner leaves the roll */
    private static final float FRONT = 2.1F, LID_BACK = 5.45F, CLOTH_Y = 9, CLOTH_Z = 4.2F, CLOTH_LENGTH = 6;
    /** further back over a carrier or a chestplate, and in front of what hangs at the back of the belt */
    private static final float OVER_ARMOR = 1.25F;

    BackpackLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    /** Loads the class before the models are registered. */
    static void init() {
        BackpackClient.init();
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing, float limbSwingAmount, float partial, float age, float headYaw, float headPitch) {
        if (player.isInvisible()) return;
        int overlay = LivingEntityRenderer.getOverlayCoords(player, 0), color = ArmorClient.teamColor(player);
        PlayerModel<AbstractClientPlayer> model = getParentModel();
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        boolean armor = !chest.isEmpty() && !(chest.getItem() instanceof ShirtItem), jacket = FurJacketItem.alone(player);
        ItemStack below = BeltItem.places(BeltItem.worn(player)).getOrDefault(BeltItem.Place.BACK, ItemStack.EMPTY);
        float back = armor || jacket || !below.isEmpty() ? OVER_ARMOR : 0;
        StanceClient.board(pose, buffers, light, player, model, partial);
        if (StanceClient.packOff(player)) {
            StanceClient.pack(pose, buffers, light, overlay, player, model, back);
            return;
        }
        pose.pushPose();
        model.body.translateAndRotate(pose);
        pose.translate(.5F, 14 / 16F, -.5F);
        pose.scale(-1, -1, 1);
        if (!armor && !FurJacketItem.hidesStraps(chest)) {
            pose.pushPose();
            // the straps lie on the thick jacket: wider around the middle of the body
            if (jacket && chest.getItem() instanceof FurJacketItem thick) {
                pose.translate(.5F, .5F, .5F);
                pose.scale(thick.wide, 1.03F, thick.deep);
                pose.translate(-.5F, -.5F, -.5F);
            }
            ArmorClient.model(pose, buffers, light, overlay, STRAPS);
            pose.popPose();
        }
        pose.translate(0, 0, back / 16);
        ArmorClient.model(pose, buffers, light, overlay, BAG);
        ArmorClient.tinted(pose, buffers, light, overlay, ROLL, color);
        lid(pose, buffers, light, overlay, player, 0);
        // the loose end would cover the med bag
        if (!(below.getItem() instanceof MedPouchItem)) {
            pose.rotateAround(Axis.XP.rotation(-cloth(model, age, CLOTH_Z + back)), .5F, (14 - CLOTH_Y) / 16, (8 + CLOTH_Z) / 16);
            ArmorClient.tinted(pose, buffers, light, overlay, CLOTH, color);
        }
        pose.popPose();
    }

    /** In the hands, the origin is the middle of its upper edge and its outer side faces +z. tilt: degrees towards the viewer. */
    static void held(PoseStack pose, MultiBufferSource buffers, int light, int overlay, AbstractClientPlayer player, float open, float tilt) {
        int color = ArmorClient.teamColor(player);
        pose.pushPose();
        pose.translate(-.5F, -13 / 16F, -(8 + FRONT + 1.5F) / 16);
        ArmorClient.model(pose, buffers, light, overlay, BAG);
        ArmorClient.tinted(pose, buffers, light, overlay, ROLL, color);
        lid(pose, buffers, light, overlay, player, open);
        pose.rotateAround(Axis.XP.rotationDegrees(-tilt), .5F, (14 - CLOTH_Y) / 16, (8 + CLOTH_Z) / 16);
        ArmorClient.tinted(pose, buffers, light, overlay, CLOTH, color);
        pose.popPose();
    }

    /** open: degrees around its edge at the back of the player */
    private static void lid(PoseStack pose, MultiBufferSource buffers, int light, int overlay, AbstractClientPlayer player, float open) {
        pose.pushPose();
        if (open != 0) pose.rotateAround(Axis.XP.rotationDegrees(-open), .5F, 13 / 16F, (8 + FRONT) / 16);
        ArmorClient.model(pose, buffers, light, overlay, LID);
        pose.rotateAround(Axis.YP.rotationDegrees(180), .5F, .5F, .5F);
        ArmorClient.patch(pose, buffers, light, overlay, player, 1, 12.35F, 6.2F, 1.5F, 8 - LID_BACK - .06F);
        pose.popPose();
    }

    /** How far the loose end swings back from the body: it hangs straight down, but stays behind the legs. */
    private static float cloth(PlayerModel<?> model, float age, float z) {
        float body = model.body.xRot, sin = Mth.sin(body), cos = Mth.cos(body);
        float y = model.body.y + CLOTH_Y * cos - z * sin;
        z = model.body.z + CLOTH_Y * sin + z * cos;
        return Math.max(.08F + Mth.sin(age * .06F) * .015F, Math.max(behind(model.rightLeg, y, z), behind(model.leftLeg, y, z))) - body;
    }

    /** The angle at which the end of the cloth lies on the back of a leg, at most the one that passes its heel. */
    private static float behind(ModelPart leg, float y, float z) {
        float sin = Mth.sin(leg.xRot), cos = Mth.cos(leg.xRot);
        if (sin <= 0 || cos < .05F) return 0;
        float angle = 0;
        for (int i = 0; i < 4; i++) {
            float at = leg.z + 2 / cos + (y + CLOTH_LENGTH * Mth.cos(angle) - leg.y) * sin / cos + .5F;
            angle = (float) Math.asin(Mth.clamp((at - z) / CLOTH_LENGTH, 0, .95F));
        }
        float down = leg.y - 2 * sin + 12 * cos - y, back = leg.z + 2 * cos + 12 * sin + .9F - z;
        return Math.min(angle, back <= 0 || down <= 0 ? 0 : (float) Mth.atan2(back, down));
    }
}
