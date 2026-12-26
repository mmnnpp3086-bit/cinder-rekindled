package local.cinder.client;

import com.google.common.collect.ImmutableList;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import local.cinder.ArmoredVillagerEntity;
import local.cinder.Cinder;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.fml.ModList;

/** Villager proportions with free arms, spiked helmet, iron mask, plates, belt gear and a leather apron at the back. */
public class ArmoredVillagerModel extends HumanoidModel<ArmoredVillagerEntity> {
    /** Degrees a carried gun leans away from the head. */
    private static final float CARRY_TILT = 16f;
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(Cinder.MOD_ID, "armored_villager"), "main");
    private static final boolean GUNS = ModList.get().isLoaded("irons_artifice");

    private final ModelPart skirt;
    private final ModelPart bell;
    /** Gun carried upright in front of the shoulder, like the Illificer out of combat. */
    private HumanoidArm carryingArm;

    public ArmoredVillagerModel(ModelPart root) {
        super(root);
        this.skirt = root.getChild("skirt");
        this.bell = root.getChild("bell");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO); // required by HumanoidModel
        root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4f, -10f, -4f, 8f, 10f, 8f) // head
                .texOffs(24, 0).addBox(-1f, -3f, -6f, 2f, 3f, 2f, new CubeDeformation(0.35f)) // nose
                .texOffs(32, 0).addBox(-4f, -6f, -4f, 8f, 6f, 4f, new CubeDeformation(0.55f)) // mask
                .texOffs(64, 0).addBox(-4f, -10f, -4f, 8f, 4f, 8f, new CubeDeformation(0.8f)) // crown
                .texOffs(96, 0).addBox(-3f, -11.7f, -3f, 6f, 1f, 6f) // cap
                .texOffs(120, 0).addBox(-1f, -12.5f, -1f, 2f, 1f, 2f) // spike0
                .texOffs(120, 4).addBox(-0.5f, -15.4f, -0.5f, 1f, 3f, 1f) // spike
                .texOffs(64, 12).addBox(-6f, -7f, -6f, 12f, 1f, 12f) // brim
                , PartPose.offset(0f, 0f, 0f));
        root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(16, 20).addBox(-4f, 0f, -3f, 8f, 12f, 6f) // body
                .texOffs(64, 26).addBox(-4f, 1f, -3f, 8f, 9f, 1f, new CubeDeformation(0.35f)) // chest
                .texOffs(108, 26).addBox(-4f, 1f, 2f, 8f, 9f, 1f, new CubeDeformation(0.35f)) // back
                .texOffs(64, 38).addBox(-4f, 10f, -3f, 8f, 2f, 6f, new CubeDeformation(0.4f)) // belt
                .texOffs(64, 48).addBox(-4f, 0f, -3f, 8f, 10f, 6f, new CubeDeformation(0.55f)) // ammo belt, mostly transparent
                .texOffs(16, 51).addBox(-4f, 1f, 3.4f, 8f, 8f, 4f) // pack
                .texOffs(40, 51).addBox(-4f, 0.8f, 3.4f, 8f, 3f, 4f, new CubeDeformation(0.3f)) // lid
                .texOffs(40, 58).addBox(-3f, 4.7f, 7.4f, 6f, 4f, 1f) // pocket
                .texOffs(0, 40).addBox(4.3f, 11f, -2.5f, 2f, 5f, 5f) // pouch
                .texOffs(0, 50).addBox(4.3f, 10.8f, -2.5f, 2f, 3f, 5f, new CubeDeformation(0.25f)) // flap
                .texOffs(16, 40).addBox(-6.3f, 11f, -1.5f, 2f, 6f, 3f) // holster
                .texOffs(28, 40).addBox(-5.8f, 9.2f, -0.5f, 1f, 2f, 2f) // grip
                , PartPose.offset(0f, 0f, 0f));
        root.addOrReplaceChild("right_arm", CubeListBuilder.create()
                .texOffs(44, 22).addBox(-3f, -2f, -2f, 4f, 12f, 4f) // rarm
                .texOffs(96, 46).addBox(-3f, -2f, -2f, 4f, 5f, 4f, new CubeDeformation(0.3f)) // rplate
                , PartPose.offset(-5f, 2f, 0f));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create()
                .texOffs(44, 22).mirror().addBox(-1f, -2f, -2f, 4f, 12f, 4f) // larm
                .texOffs(96, 46).mirror().addBox(-1f, -2f, -2f, 4f, 5f, 4f, new CubeDeformation(0.3f)) // lplate
                , PartPose.offset(5f, 2f, 0f));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create()
                .texOffs(0, 22).addBox(-2f, 0f, -2f, 4f, 12f, 4f) // rleg
                , PartPose.offset(-2f, 12f, 0f));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create()
                .texOffs(0, 22).mirror().addBox(-2f, 0f, -2f, 4f, 12f, 4f) // lleg
                , PartPose.offset(2f, 12f, 0f));
        root.addOrReplaceChild("bell", CubeListBuilder.create()
                .texOffs(123, 38).addBox(-0.5f, 0f, -1f, 1f, 1f, 1f) // loop
                .texOffs(108, 38).addBox(-1f, 0.8f, -1.5f, 2f, 2f, 2f) // dome
                .texOffs(116, 42).addBox(-1.5f, 2.5f, -2f, 3f, 1f, 3f) // rim
                .texOffs(118, 38).addBox(-0.5f, 3.2f, -1f, 1f, 1f, 1f) // clapper
                , PartPose.offset(2.5f, 12f, -3.4f));
        root.addOrReplaceChild("skirt", CubeListBuilder.create()
                .texOffs(36, 40).addBox(-4.5f, 0f, 0f, 9f, 10f, 1f) // skirt
                , PartPose.offset(0f, 11f, 3f));
        return LayerDefinition.create(mesh, 128, 64);
    }

    @Override
    protected Iterable<ModelPart> bodyParts() {
        return ImmutableList.of(body, rightArm, leftArm, rightLeg, leftLeg, skirt, bell);
    }

    @Override
    public void setupAnim(ArmoredVillagerEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float headYaw, float headPitch) {
        super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, headYaw, headPitch);
        carryingArm = null;
        if (GUNS && GuardGunPose.holdsGun(entity) && !GuardGunPose.aim(this, entity)) {
            carryingArm = entity.getMainArm();
            ModelPart arm = getArm(carryingArm);
            arm.xRot = arm.xRot * 0.25f - (float) Math.PI / 6;
        }
        // the apron is pushed back by whichever leg swings backwards
        skirt.xRot = 0.06f + Math.max(0f, Math.max(rightLeg.xRot, leftLeg.xRot)) * 0.9f;
        skirt.yRot = body.yRot;
        // the bell hangs in front of the left leg and is pushed forward by it
        bell.xRot = Math.min(0f, leftLeg.xRot) * 0.9f;
        bell.yRot = body.yRot;
    }

    @Override
    public void translateToHand(HumanoidArm side, PoseStack pose) {
        super.translateToHand(side, pose);
        if (side == carryingArm) {
            // tilted outwards around the grip, so long barrels pass beside the helmet brim
            float out = side == HumanoidArm.RIGHT ? -1f : 1f;
            pose.translate(out / 16f, 10f / 16f, 0f);
            pose.mulPose(Axis.ZP.rotationDegrees(out * CARRY_TILT));
            pose.translate(-out / 16f, -10f / 16f, 0f);
            pose.mulPose(Axis.ZP.rotationDegrees(180));
            pose.translate(0, -1, 0);
        }
    }
}
