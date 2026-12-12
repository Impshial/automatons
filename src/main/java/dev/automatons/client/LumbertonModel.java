package dev.automatons.client;

import com.mojang.blaze3d.vertex.*;
import dev.automatons.*;
import net.minecraft.client.model.*;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

public class LumbertonModel extends EntityModel<Lumberton> implements ArmedModel {
  public static final ModelLayerLocation LAYER =
      new ModelLayerLocation(Automatons.id("lumberton"), "main");
  public final ModelPart root, head, body, leftArm, rightArm, leftLeg, rightLeg;
  private final boolean armored;
  private int appearance;
  private int frame = -1;
  private float injuryTint;

  public LumbertonModel(ModelPart root) {
    this(root, false);
  }

  public LumbertonModel(ModelPart root, boolean armored) {
    this.root = root;
    this.armored = armored;
    appearance = armored ? 13 : 0;
    String prefix = armored ? "guard_" : "";
    head = root.getChild(prefix + "head");
    body = root.getChild(prefix + "body");
    leftArm = root.getChild(prefix + "left_arm");
    rightArm = root.getChild(prefix + "right_arm");
    leftLeg = root.getChild(prefix + "left_leg");
    rightLeg = root.getChild(prefix + "right_leg");
    for (String part :
        new String[] {"head", "body", "left_arm", "right_arm", "left_leg", "right_leg", "neck"}) {
      root.getChild(part).visible = !armored;
      root.getChild("guard_" + part).visible = armored;
    }
    root.getChild("shoulder_r").visible = root.getChild("shoulder_l").visible = !armored;
  }

  public static LayerDefinition layer() {
    MeshDefinition mesh = new MeshDefinition();
    PartDefinition root = mesh.getRoot();
    PartDefinition headPart = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(94, 29).addBox(-4.5f, -8f, -4f, 9f, 8f, 8f), PartPose.offset(0f, 6f, 0f));
    PartDefinition bodyPart = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(164, 49).addBox(-4.5f, 0f, -3f, 9f, 9f, 6f), PartPose.offset(0f, 7f, 0f));
    PartDefinition right_armPart = root.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(24, 29).addBox(-3f, 0f, -2f, 3f, 13f, 4f), PartPose.offset(-4.5f, 7f, 0f));
    PartDefinition left_armPart = root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(40, 29).addBox(0f, 0f, -2f, 3f, 13f, 4f), PartPose.offset(4.5f, 7f, 0f));
    PartDefinition right_legPart = root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(0, 83).addBox(-2f, 0f, -2f, 3f, 8f, 4f), PartPose.offset(-2f, 16f, 0f));
    PartDefinition left_legPart = root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(16, 83).addBox(-1f, 0f, -2f, 3f, 8f, 4f), PartPose.offset(2f, 16f, 0f));
    PartDefinition neckPart = root.addOrReplaceChild("neck", CubeListBuilder.create().texOffs(206, 172).addBox(-2f, 6f, -2f, 4f, 1f, 4f), PartPose.offset(0f, 0f, 0f));
    PartDefinition shoulder_rPart = root.addOrReplaceChild("shoulder_r", CubeListBuilder.create().texOffs(50, 172).addBox(-4.5f, 7f, -2f, 1f, 3f, 4f), PartPose.offset(0f, 0f, 0f));
    PartDefinition shoulder_lPart = root.addOrReplaceChild("shoulder_l", CubeListBuilder.create().texOffs(62, 172).addBox(3.5f, 7f, -2f, 1f, 3f, 4f), PartPose.offset(0f, 0f, 0f));
    PartDefinition boot_rPart = right_legPart.addOrReplaceChild("boot_r", CubeListBuilder.create().texOffs(224, 138).addBox(-2.5f, 4f, -2.5f, 4f, 4f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition boot_lPart = left_legPart.addOrReplaceChild("boot_l", CubeListBuilder.create().texOffs(0, 150).addBox(-1.5f, 4f, -2.5f, 4f, 4f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition lumber_shirtPart = bodyPart.addOrReplaceChild("lumber_shirt", CubeListBuilder.create().texOffs(130, 29).addBox(-5f, 0f, -3.5f, 10f, 9f, 7f), PartPose.offset(0f, 0f, 0f));
    PartDefinition lumber_sleeve_rPart = right_armPart.addOrReplaceChild("lumber_sleeve_r", CubeListBuilder.create().texOffs(172, 111).addBox(-3.5f, 0f, -2.5f, 4f, 6f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition lumber_sleeve_lPart = left_armPart.addOrReplaceChild("lumber_sleeve_l", CubeListBuilder.create().texOffs(192, 111).addBox(-0.5f, 0f, -2.5f, 4f, 6f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition lumber_beltPart = bodyPart.addOrReplaceChild("lumber_belt", CubeListBuilder.create().texOffs(54, 189).addBox(-5f, 7f, -4f, 10f, 2f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition axe_beltPart = bodyPart.addOrReplaceChild("axe_belt", CubeListBuilder.create().texOffs(78, 189).addBox(2f, 6f, -4.5f, 2f, 2f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition lumber_capPart = headPart.addOrReplaceChild("lumber_cap", CubeListBuilder.create().texOffs(32, 83).addBox(-5f, -9f, -4.5f, 10f, 3f, 9f), PartPose.offset(0f, 0f, 0f));
    PartDefinition lumber_peakPart = headPart.addOrReplaceChild("lumber_peak", CubeListBuilder.create().texOffs(60, 182).addBox(-4f, -7f, -6.5f, 8f, 1f, 3f), PartPose.offset(0f, 0f, 0f));
    PartDefinition lumber_suspend_rPart = bodyPart.addOrReplaceChild("lumber_suspend_r", CubeListBuilder.create().texOffs(214, 161).addBox(-3.5f, 0f, -4f, 1f, 7f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition lumber_clasp_rPart = bodyPart.addOrReplaceChild("lumber_clasp_r", CubeListBuilder.create().texOffs(218, 189).addBox(-3.5f, 5f, -4.5f, 1f, 1f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition lumber_suspend_lPart = bodyPart.addOrReplaceChild("lumber_suspend_l", CubeListBuilder.create().texOffs(220, 161).addBox(2.5f, 0f, -4f, 1f, 7f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition lumber_clasp_lPart = bodyPart.addOrReplaceChild("lumber_clasp_l", CubeListBuilder.create().texOffs(224, 189).addBox(2.5f, 5f, -4.5f, 1f, 1f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition miner_shirtPart = bodyPart.addOrReplaceChild("miner_shirt", CubeListBuilder.create().texOffs(166, 29).addBox(-5f, 0f, -3.5f, 10f, 9f, 7f), PartPose.offset(0f, 0f, 0f));
    PartDefinition miner_sleeve_rPart = right_armPart.addOrReplaceChild("miner_sleeve_r", CubeListBuilder.create().texOffs(212, 111).addBox(-3.5f, 0f, -2.5f, 4f, 6f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition miner_sleeve_lPart = left_armPart.addOrReplaceChild("miner_sleeve_l", CubeListBuilder.create().texOffs(232, 111).addBox(-0.5f, 0f, -2.5f, 4f, 6f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition miner_apronPart = bodyPart.addOrReplaceChild("miner_apron", CubeListBuilder.create().texOffs(20, 150).addBox(-4f, 1f, -4f, 8f, 8f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition miner_knee_rPart = right_legPart.addOrReplaceChild("miner_knee_r", CubeListBuilder.create().texOffs(84, 182).addBox(-2.5f, 2f, -3f, 4f, 3f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition miner_knee_lPart = left_legPart.addOrReplaceChild("miner_knee_l", CubeListBuilder.create().texOffs(96, 182).addBox(-1.5f, 2f, -3f, 4f, 3f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition quarry_apronPart = bodyPart.addOrReplaceChild("quarry_apron", CubeListBuilder.create().texOffs(40, 150).addBox(-4f, 1f, -4f, 8f, 8f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition quarry_knee_rPart = right_legPart.addOrReplaceChild("quarry_knee_r", CubeListBuilder.create().texOffs(108, 182).addBox(-2.5f, 2f, -3f, 4f, 3f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition quarry_knee_lPart = left_legPart.addOrReplaceChild("quarry_knee_l", CubeListBuilder.create().texOffs(120, 182).addBox(-1.5f, 2f, -3f, 4f, 3f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition miner_helmetPart = headPart.addOrReplaceChild("miner_helmet", CubeListBuilder.create().texOffs(72, 83).addBox(-5f, -9f, -4.5f, 10f, 3f, 9f), PartPose.offset(0f, 0f, 0f));
    PartDefinition miner_brimPart = headPart.addOrReplaceChild("miner_brim", CubeListBuilder.create().texOffs(112, 83).addBox(-5.5f, -7f, -5.5f, 11f, 1f, 11f), PartPose.offset(0f, 0f, 0f));
    PartDefinition miner_lampPart = headPart.addOrReplaceChild("miner_lamp", CubeListBuilder.create().texOffs(86, 189).addBox(-1.5f, -8.5f, -5.5f, 3f, 2f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition miner_trouser_rPart = right_legPart.addOrReplaceChild("miner_trouser_r", CubeListBuilder.create().texOffs(60, 150).addBox(-2.5f, 0f, -2.5f, 4f, 4f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition miner_trouser_lPart = left_legPart.addOrReplaceChild("miner_trouser_l", CubeListBuilder.create().texOffs(80, 150).addBox(-1.5f, 0f, -2.5f, 4f, 4f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition miner_strap_rPart = bodyPart.addOrReplaceChild("miner_strap_r", CubeListBuilder.create().texOffs(224, 172).addBox(-3f, 0f, -4.5f, 1f, 4f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition miner_strap_lPart = bodyPart.addOrReplaceChild("miner_strap_l", CubeListBuilder.create().texOffs(230, 172).addBox(2f, 0f, -4.5f, 1f, 4f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition quarry_helmetPart = headPart.addOrReplaceChild("quarry_helmet", CubeListBuilder.create().texOffs(158, 83).addBox(-5f, -9f, -4.5f, 10f, 3f, 9f), PartPose.offset(0f, 0f, 0f));
    PartDefinition quarry_brimPart = headPart.addOrReplaceChild("quarry_brim", CubeListBuilder.create().texOffs(198, 83).addBox(-5.5f, -7f, -5.5f, 11f, 1f, 11f), PartPose.offset(0f, 0f, 0f));
    PartDefinition quarry_bandPart = headPart.addOrReplaceChild("quarry_band", CubeListBuilder.create().texOffs(0, 138).addBox(-5f, -5f, -4.5f, 10f, 1f, 9f), PartPose.offset(0f, 0f, 0f));
    PartDefinition quarry_rim_rPart = headPart.addOrReplaceChild("quarry_rim_r", CubeListBuilder.create().texOffs(132, 182).addBox(-4.5f, -6f, -5f, 4f, 3f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition quarry_lens_rPart = headPart.addOrReplaceChild("quarry_lens_r", CubeListBuilder.create().texOffs(96, 189).addBox(-4f, -5.5f, -5.5f, 3f, 2f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition quarry_rim_lPart = headPart.addOrReplaceChild("quarry_rim_l", CubeListBuilder.create().texOffs(144, 182).addBox(0.5f, -6f, -5f, 4f, 3f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition quarry_lens_lPart = headPart.addOrReplaceChild("quarry_lens_l", CubeListBuilder.create().texOffs(106, 189).addBox(1f, -5.5f, -5.5f, 3f, 2f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition backpackPart = bodyPart.addOrReplaceChild("backpack", CubeListBuilder.create().texOffs(196, 49).addBox(-4f, 0f, 3f, 8f, 10f, 4f), PartPose.offset(0f, 0f, 0f));
    PartDefinition strap_rightPart = bodyPart.addOrReplaceChild("strap_right", CubeListBuilder.create().texOffs(100, 150).addBox(-3.5f, 0f, -4f, 1f, 8f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition strap_top_rightPart = bodyPart.addOrReplaceChild("strap_top_right", CubeListBuilder.create().texOffs(74, 172).addBox(-3.5f, -0.5f, -3f, 1f, 1f, 6f), PartPose.offset(0f, 0f, 0f));
    PartDefinition strap_leftPart = bodyPart.addOrReplaceChild("strap_left", CubeListBuilder.create().texOffs(106, 150).addBox(2.5f, 0f, -4f, 1f, 8f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition strap_top_leftPart = bodyPart.addOrReplaceChild("strap_top_left", CubeListBuilder.create().texOffs(90, 172).addBox(2.5f, -0.5f, -3f, 1f, 1f, 6f), PartPose.offset(0f, 0f, 0f));
    PartDefinition strap_crossPart = bodyPart.addOrReplaceChild("strap_cross", CubeListBuilder.create().texOffs(230, 189).addBox(-3.5f, 4f, -4.5f, 7f, 1f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition parcelPart = bodyPart.addOrReplaceChild("parcel", CubeListBuilder.create().texOffs(156, 182).addBox(-2f, 5f, 7f, 4f, 3f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition runner_capPart = headPart.addOrReplaceChild("runner_cap", CubeListBuilder.create().texOffs(0, 97).addBox(-5f, -9f, -4.5f, 10f, 3f, 9f), PartPose.offset(0f, 0f, 0f));
    PartDefinition runner_peakPart = headPart.addOrReplaceChild("runner_peak", CubeListBuilder.create().texOffs(0, 182).addBox(-4f, -7f, -7.5f, 8f, 1f, 4f), PartPose.offset(0f, 0f, 0f));
    PartDefinition builder_apronPart = bodyPart.addOrReplaceChild("builder_apron", CubeListBuilder.create().texOffs(226, 161).addBox(-3.5f, 1f, -4f, 7f, 7f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition builder_beltPart = bodyPart.addOrReplaceChild("builder_belt", CubeListBuilder.create().texOffs(116, 189).addBox(-4.5f, 6f, -4.5f, 9f, 2f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition builder_bucklePart = bodyPart.addOrReplaceChild("builder_buckle", CubeListBuilder.create().texOffs(138, 189).addBox(-1f, 6f, -5f, 2f, 2f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition builder_pouchPart = bodyPart.addOrReplaceChild("builder_pouch", CubeListBuilder.create().texOffs(26, 182).addBox(2f, 6f, -5f, 3f, 3f, 2f), PartPose.offset(0f, 0f, 0f));
    PartDefinition farmer_shirtPart = bodyPart.addOrReplaceChild("farmer_shirt", CubeListBuilder.create().texOffs(202, 29).addBox(-5f, 0f, -3.5f, 10f, 9f, 7f), PartPose.offset(0f, 0f, 0f));
    PartDefinition farmer_sleeve_rPart = right_armPart.addOrReplaceChild("farmer_sleeve_r", CubeListBuilder.create().texOffs(0, 125).addBox(-3.5f, 0f, -2.5f, 4f, 6f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition farmer_sleeve_lPart = left_armPart.addOrReplaceChild("farmer_sleeve_l", CubeListBuilder.create().texOffs(20, 125).addBox(-0.5f, 0f, -2.5f, 4f, 6f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition farmer_brimPart = headPart.addOrReplaceChild("farmer_brim", CubeListBuilder.create().texOffs(40, 97).addBox(-6f, -8.5f, -5.5f, 12f, 1f, 11f), PartPose.offset(0f, 0f, 0f));
    PartDefinition farmer_crownPart = headPart.addOrReplaceChild("farmer_crown", CubeListBuilder.create().texOffs(112, 150).addBox(-4f, -10.5f, -3.5f, 8f, 2f, 7f), PartPose.offset(0f, 0f, 0f));
    PartDefinition farmer_overallsPart = bodyPart.addOrReplaceChild("farmer_overalls", CubeListBuilder.create().texOffs(144, 150).addBox(-3.5f, 1f, -4f, 7f, 8f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition farmer_patchPart = bodyPart.addOrReplaceChild("farmer_patch", CubeListBuilder.create().texOffs(146, 189).addBox(1f, 5f, -4.5f, 2f, 2f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition farmer_trouser_rPart = right_legPart.addOrReplaceChild("farmer_trouser_r", CubeListBuilder.create().texOffs(162, 150).addBox(-2.5f, 0f, -2.5f, 4f, 4f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition farmer_trouser_lPart = left_legPart.addOrReplaceChild("farmer_trouser_l", CubeListBuilder.create().texOffs(182, 150).addBox(-1.5f, 0f, -2.5f, 4f, 4f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition farmer_strap_rPart = bodyPart.addOrReplaceChild("farmer_strap_r", CubeListBuilder.create().texOffs(38, 182).addBox(-3f, 0f, -4f, 1f, 4f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition farmer_clasp_rPart = bodyPart.addOrReplaceChild("farmer_clasp_r", CubeListBuilder.create().texOffs(248, 189).addBox(-3f, 3f, -4.5f, 1f, 1f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition farmer_strap_lPart = bodyPart.addOrReplaceChild("farmer_strap_l", CubeListBuilder.create().texOffs(44, 182).addBox(2f, 0f, -4f, 1f, 4f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition farmer_clasp_lPart = bodyPart.addOrReplaceChild("farmer_clasp_l", CubeListBuilder.create().texOffs(0, 195).addBox(2f, 3f, -4.5f, 1f, 1f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition operator_bandPart = headPart.addOrReplaceChild("operator_band", CubeListBuilder.create().texOffs(40, 138).addBox(-5f, -8f, -4.5f, 10f, 1f, 9f), PartPose.offset(0f, 0f, 0f));
    PartDefinition operator_rim_rPart = headPart.addOrReplaceChild("operator_rim_r", CubeListBuilder.create().texOffs(168, 182).addBox(-4.5f, -9f, -5f, 4f, 3f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition operator_lens_rPart = headPart.addOrReplaceChild("operator_lens_r", CubeListBuilder.create().texOffs(154, 189).addBox(-4f, -8.5f, -5.5f, 3f, 2f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition operator_rim_lPart = headPart.addOrReplaceChild("operator_rim_l", CubeListBuilder.create().texOffs(180, 182).addBox(0.5f, -9f, -5f, 4f, 3f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition operator_lens_lPart = headPart.addOrReplaceChild("operator_lens_l", CubeListBuilder.create().texOffs(164, 189).addBox(1f, -8.5f, -5.5f, 3f, 2f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition operator_glove_rPart = right_armPart.addOrReplaceChild("operator_glove_r", CubeListBuilder.create().texOffs(202, 150).addBox(-3.5f, 9f, -2.5f, 4f, 4f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition operator_glove_lPart = left_armPart.addOrReplaceChild("operator_glove_l", CubeListBuilder.create().texOffs(222, 150).addBox(-0.5f, 9f, -2.5f, 4f, 4f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition hunter_shirtPart = bodyPart.addOrReplaceChild("hunter_shirt", CubeListBuilder.create().texOffs(0, 49).addBox(-5f, 0f, -3.5f, 10f, 9f, 7f), PartPose.offset(0f, 0f, 0f));
    PartDefinition hunter_sleeve_rPart = right_armPart.addOrReplaceChild("hunter_sleeve_r", CubeListBuilder.create().texOffs(40, 125).addBox(-3.5f, 0f, -2.5f, 4f, 6f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition hunter_sleeve_lPart = left_armPart.addOrReplaceChild("hunter_sleeve_l", CubeListBuilder.create().texOffs(60, 125).addBox(-0.5f, 0f, -2.5f, 4f, 6f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition hunter_capPart = headPart.addOrReplaceChild("hunter_cap", CubeListBuilder.create().texOffs(88, 97).addBox(-5f, -9f, -4.5f, 10f, 3f, 9f), PartPose.offset(0f, 0f, 0f));
    PartDefinition hunter_peakPart = headPart.addOrReplaceChild("hunter_peak", CubeListBuilder.create().texOffs(192, 182).addBox(-4f, -7f, -6.5f, 8f, 1f, 3f), PartPose.offset(0f, 0f, 0f));
    PartDefinition hunter_quiverPart = bodyPart.addOrReplaceChild("hunter_quiver", CubeListBuilder.create().texOffs(60, 67).addBox(1f, -1f, 3.5f, 3f, 10f, 3f), PartPose.offset(0f, 0f, 0f));
    PartDefinition hunter_arrow_1Part = bodyPart.addOrReplaceChild("hunter_arrow_1", CubeListBuilder.create().texOffs(156, 172).addBox(1f, -4f, 4.5f, 1f, 5f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition hunter_feather_1Part = bodyPart.addOrReplaceChild("hunter_feather_1", CubeListBuilder.create().texOffs(216, 182).addBox(0.5f, -4f, 4f, 2f, 2f, 2f), PartPose.offset(0f, 0f, 0f));
    PartDefinition hunter_arrow_3Part = bodyPart.addOrReplaceChild("hunter_arrow_3", CubeListBuilder.create().texOffs(162, 172).addBox(3f, -4f, 4.5f, 1f, 5f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition hunter_feather_3Part = bodyPart.addOrReplaceChild("hunter_feather_3", CubeListBuilder.create().texOffs(226, 182).addBox(2.5f, -4f, 4f, 2f, 2f, 2f), PartPose.offset(0f, 0f, 0f));
    PartDefinition crafter_apronPart = bodyPart.addOrReplaceChild("crafter_apron", CubeListBuilder.create().texOffs(74, 67).addBox(-4f, 0f, -4.5f, 8f, 11f, 2f), PartPose.offset(0f, 0f, 0f));
    PartDefinition crafter_pocketPart = bodyPart.addOrReplaceChild("crafter_pocket", CubeListBuilder.create().texOffs(236, 182).addBox(-2f, 4f, -5.5f, 4f, 3f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition crafter_bandPart = headPart.addOrReplaceChild("crafter_band", CubeListBuilder.create().texOffs(80, 138).addBox(-5f, -9f, -4.5f, 10f, 1f, 9f), PartPose.offset(0f, 0f, 0f));
    PartDefinition crafter_rim_rPart = headPart.addOrReplaceChild("crafter_rim_r", CubeListBuilder.create().texOffs(0, 189).addBox(-4.5f, -10f, -5f, 4f, 3f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition crafter_lens_rPart = headPart.addOrReplaceChild("crafter_lens_r", CubeListBuilder.create().texOffs(174, 189).addBox(-4f, -9.5f, -5.5f, 3f, 2f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition crafter_rim_lPart = headPart.addOrReplaceChild("crafter_rim_l", CubeListBuilder.create().texOffs(12, 189).addBox(0.5f, -10f, -5f, 4f, 3f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition crafter_lens_lPart = headPart.addOrReplaceChild("crafter_lens_l", CubeListBuilder.create().texOffs(184, 189).addBox(1f, -9.5f, -5.5f, 3f, 2f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition crafter_glove_rPart = right_armPart.addOrReplaceChild("crafter_glove_r", CubeListBuilder.create().texOffs(0, 161).addBox(-3.5f, 9f, -2.5f, 4f, 4f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition crafter_glove_lPart = left_armPart.addOrReplaceChild("crafter_glove_l", CubeListBuilder.create().texOffs(20, 161).addBox(-0.5f, 9f, -2.5f, 4f, 4f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition fisher_shirtPart = bodyPart.addOrReplaceChild("fisher_shirt", CubeListBuilder.create().texOffs(36, 49).addBox(-5f, 0f, -3.5f, 10f, 9f, 7f), PartPose.offset(0f, 0f, 0f));
    PartDefinition fisher_sleeve_rPart = right_armPart.addOrReplaceChild("fisher_sleeve_r", CubeListBuilder.create().texOffs(80, 125).addBox(-3.5f, 0f, -2.5f, 4f, 6f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition fisher_sleeve_lPart = left_armPart.addOrReplaceChild("fisher_sleeve_l", CubeListBuilder.create().texOffs(100, 125).addBox(-0.5f, 0f, -2.5f, 4f, 6f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition fisher_brimPart = headPart.addOrReplaceChild("fisher_brim", CubeListBuilder.create().texOffs(128, 97).addBox(-6f, -7.5f, -5.5f, 12f, 1f, 11f), PartPose.offset(0f, 0f, 0f));
    PartDefinition fisher_hatPart = headPart.addOrReplaceChild("fisher_hat", CubeListBuilder.create().texOffs(120, 125).addBox(-4.5f, -10.5f, -4f, 9f, 3f, 8f), PartPose.offset(0f, 0f, 0f));
    PartDefinition fisher_wadersPart = bodyPart.addOrReplaceChild("fisher_waders", CubeListBuilder.create().texOffs(168, 172).addBox(-4f, 4f, -4.5f, 8f, 5f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition fisher_wader_rPart = right_legPart.addOrReplaceChild("fisher_wader_r", CubeListBuilder.create().texOffs(96, 67).addBox(-2.5f, 0f, -2.5f, 4f, 8f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition fisher_wader_lPart = left_legPart.addOrReplaceChild("fisher_wader_l", CubeListBuilder.create().texOffs(116, 67).addBox(-1.5f, 0f, -2.5f, 4f, 8f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition fisher_lure_redPart = bodyPart.addOrReplaceChild("fisher_lure_red", CubeListBuilder.create().texOffs(194, 189).addBox(-3f, 1f, -4.5f, 1f, 2f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition fisher_lure_goldPart = bodyPart.addOrReplaceChild("fisher_lure_gold", CubeListBuilder.create().texOffs(200, 189).addBox(2f, 1f, -4.5f, 1f, 2f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition ranch_brimPart = headPart.addOrReplaceChild("ranch_brim", CubeListBuilder.create().texOffs(176, 97).addBox(-6.5f, -8.5f, -5.5f, 13f, 1f, 11f), PartPose.offset(0f, 0f, 0f));
    PartDefinition ranch_crownPart = headPart.addOrReplaceChild("ranch_crown", CubeListBuilder.create().texOffs(120, 138).addBox(-4f, -11.5f, -3.5f, 8f, 3f, 7f), PartPose.offset(0f, 0f, 0f));
    PartDefinition ranch_bandPart = headPart.addOrReplaceChild("ranch_band", CubeListBuilder.create().texOffs(40, 161).addBox(-4.5f, -9.5f, -4f, 9f, 1f, 8f), PartPose.offset(0f, 0f, 0f));
    PartDefinition ranch_glove_rPart = right_armPart.addOrReplaceChild("ranch_glove_r", CubeListBuilder.create().texOffs(76, 161).addBox(-3.5f, 9f, -2.5f, 4f, 4f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition ranch_glove_lPart = left_armPart.addOrReplaceChild("ranch_glove_l", CubeListBuilder.create().texOffs(96, 161).addBox(-0.5f, 9f, -2.5f, 4f, 4f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition mage_robePart = bodyPart.addOrReplaceChild("mage_robe", CubeListBuilder.create().texOffs(56, 29).addBox(-5f, 0f, -4f, 10f, 9f, 8f), PartPose.offset(0f, 0f, 0f));
    PartDefinition mage_trimPart = bodyPart.addOrReplaceChild("mage_trim", CubeListBuilder.create().texOffs(152, 138).addBox(-1f, 0f, -4.5f, 2f, 9f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition mage_skirt_rPart = right_legPart.addOrReplaceChild("mage_skirt_r", CubeListBuilder.create().texOffs(72, 49).addBox(-3f, 0f, -4f, 5f, 8f, 8f), PartPose.offset(0f, 0f, 0f));
    PartDefinition mage_skirt_lPart = left_legPart.addOrReplaceChild("mage_skirt_l", CubeListBuilder.create().texOffs(100, 49).addBox(-2f, 0f, -4f, 5f, 8f, 8f), PartPose.offset(0f, 0f, 0f));
    PartDefinition mage_hem_rPart = right_legPart.addOrReplaceChild("mage_hem_r", CubeListBuilder.create().texOffs(6, 195).addBox(-3f, 7f, -4.5f, 5f, 1f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition mage_hem_lPart = left_legPart.addOrReplaceChild("mage_hem_l", CubeListBuilder.create().texOffs(20, 195).addBox(-2f, 7f, -4.5f, 5f, 1f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition mage_sleeve_rPart = right_armPart.addOrReplaceChild("mage_sleeve_r", CubeListBuilder.create().texOffs(186, 0).addBox(-4f, 0f, -3f, 5f, 12f, 6f), PartPose.offset(0f, 0f, 0f));
    PartDefinition mage_sleeve_lPart = left_armPart.addOrReplaceChild("mage_sleeve_l", CubeListBuilder.create().texOffs(210, 0).addBox(-1f, 0f, -3f, 5f, 12f, 6f), PartPose.offset(0f, 0f, 0f));
    PartDefinition mage_brimPart = headPart.addOrReplaceChild("mage_brim", CubeListBuilder.create().texOffs(0, 111).addBox(-6f, -8.5f, -5.5f, 12f, 1f, 11f), PartPose.offset(0f, 0f, 0f));
    PartDefinition mage_hat_0Part = headPart.addOrReplaceChild("mage_hat_0", CubeListBuilder.create().texOffs(160, 138).addBox(-4.0f, -10.5f, -4.0f, 8f, 2f, 8f), PartPose.offset(0f, 0f, 0f));
    PartDefinition mage_hat_1Part = headPart.addOrReplaceChild("mage_hat_1", CubeListBuilder.create().texOffs(0, 172).addBox(-3.0f, -12.5f, -3.0f, 6f, 2f, 6f), PartPose.offset(0f, 0f, 0f));
    PartDefinition mage_hat_2Part = headPart.addOrReplaceChild("mage_hat_2", CubeListBuilder.create().texOffs(188, 172).addBox(-2.0f, -14.5f, -2.0f, 4f, 2f, 4f), PartPose.offset(0f, 0f, 0f));
    PartDefinition mage_hat_3Part = headPart.addOrReplaceChild("mage_hat_3", CubeListBuilder.create().texOffs(24, 189).addBox(-1.0f, -16.5f, -1.0f, 2f, 2f, 2f), PartPose.offset(0f, 0f, 0f));
    PartDefinition gardener_shirtPart = bodyPart.addOrReplaceChild("gardener_shirt", CubeListBuilder.create().texOffs(128, 49).addBox(-5f, 0f, -3.5f, 10f, 9f, 7f), PartPose.offset(0f, 0f, 0f));
    PartDefinition gardener_sleeve_rPart = right_armPart.addOrReplaceChild("gardener_sleeve_r", CubeListBuilder.create().texOffs(156, 125).addBox(-3.5f, 0f, -2.5f, 4f, 6f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition gardener_sleeve_lPart = left_armPart.addOrReplaceChild("gardener_sleeve_l", CubeListBuilder.create().texOffs(176, 125).addBox(-0.5f, 0f, -2.5f, 4f, 6f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition gardener_apronPart = bodyPart.addOrReplaceChild("gardener_apron", CubeListBuilder.create().texOffs(116, 161).addBox(-4f, 1f, -4.5f, 8f, 8f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition gardener_pocketPart = bodyPart.addOrReplaceChild("gardener_pocket", CubeListBuilder.create().texOffs(206, 189).addBox(-2f, 5f, -5f, 4f, 2f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition gardener_hatPart = headPart.addOrReplaceChild("gardener_hat", CubeListBuilder.create().texOffs(196, 125).addBox(-5f, -10f, -4.5f, 10f, 2f, 9f), PartPose.offset(0f, 0f, 0f));
    PartDefinition gardener_brimPart = headPart.addOrReplaceChild("gardener_brim", CubeListBuilder.create().texOffs(48, 111).addBox(-6f, -8f, -5.5f, 12f, 1f, 11f), PartPose.offset(0f, 0f, 0f));
    PartDefinition gardener_glove_rPart = right_armPart.addOrReplaceChild("gardener_glove_r", CubeListBuilder.create().texOffs(136, 161).addBox(-3.5f, 9f, -2.5f, 4f, 4f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition gardener_glove_lPart = left_armPart.addOrReplaceChild("gardener_glove_l", CubeListBuilder.create().texOffs(156, 161).addBox(-0.5f, 9f, -2.5f, 4f, 4f, 5f), PartPose.offset(0f, 0f, 0f));
    PartDefinition guard_headPart = root.addOrReplaceChild("guard_head", CubeListBuilder.create().texOffs(90, 0).addBox(-5.5f, -11f, -5f, 11f, 11f, 10f), PartPose.offset(0f, -5f, 0f));
    PartDefinition guard_bodyPart = root.addOrReplaceChild("guard_body", CubeListBuilder.create().texOffs(48, 0).addBox(-6f, 0f, -4f, 12f, 16f, 8f), PartPose.offset(0f, -4f, 0f));
    PartDefinition guard_right_armPart = root.addOrReplaceChild("guard_right_arm", CubeListBuilder.create().texOffs(0, 0).addBox(-5f, 0f, -3f, 5f, 21f, 6f), PartPose.offset(-6f, -4f, 0f));
    PartDefinition guard_left_armPart = root.addOrReplaceChild("guard_left_arm", CubeListBuilder.create().texOffs(24, 0).addBox(0f, 0f, -3f, 5f, 21f, 6f), PartPose.offset(6f, -4f, 0f));
    PartDefinition guard_right_legPart = root.addOrReplaceChild("guard_right_leg", CubeListBuilder.create().texOffs(234, 0).addBox(-2.5f, 0f, -3f, 5f, 12f, 6f), PartPose.offset(-3.5f, 12f, 0f));
    PartDefinition guard_left_legPart = root.addOrReplaceChild("guard_left_leg", CubeListBuilder.create().texOffs(0, 29).addBox(-2.5f, 0f, -3f, 5f, 12f, 6f), PartPose.offset(3.5f, 12f, 0f));
    PartDefinition guard_neckPart = root.addOrReplaceChild("guard_neck", CubeListBuilder.create().texOffs(106, 172).addBox(-3f, -5f, -3f, 6f, 1f, 6f), PartPose.offset(0f, 0f, 0f));
    PartDefinition guard_helmet_topPart = guard_headPart.addOrReplaceChild("guard_helmet_top", CubeListBuilder.create().texOffs(136, 67).addBox(-6.5f, -11f, -5.5f, 13f, 2f, 11f), PartPose.offset(0f, 0f, 0f));
    PartDefinition guard_helmet_backPart = guard_headPart.addOrReplaceChild("guard_helmet_back", CubeListBuilder.create().texOffs(194, 138).addBox(-6.5f, -9f, 4.5f, 13f, 9f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition guard_helmet_rPart = guard_headPart.addOrReplaceChild("guard_helmet_r", CubeListBuilder.create().texOffs(134, 0).addBox(-6.5f, -9f, -5.5f, 2f, 9f, 10f), PartPose.offset(0f, 0f, 0f));
    PartDefinition guard_helmet_lPart = guard_headPart.addOrReplaceChild("guard_helmet_l", CubeListBuilder.create().texOffs(160, 0).addBox(4.5f, -9f, -5.5f, 2f, 9f, 10f), PartPose.offset(0f, 0f, 0f));
    PartDefinition guard_chestplatePart = guard_bodyPart.addOrReplaceChild("guard_chestplate", CubeListBuilder.create().texOffs(222, 49).addBox(-6.5f, 1f, -5f, 13f, 12f, 2f), PartPose.offset(0f, 0f, 0f));
    PartDefinition guard_corePart = guard_bodyPart.addOrReplaceChild("guard_core", CubeListBuilder.create().texOffs(50, 182).addBox(-1.5f, 3f, -5.5f, 3f, 4f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition guard_tabard_frontPart = guard_bodyPart.addOrReplaceChild("guard_tabard_front", CubeListBuilder.create().texOffs(34, 189).addBox(-4f, 13f, -4.5f, 8f, 3f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition guard_tabard_backPart = guard_bodyPart.addOrReplaceChild("guard_tabard_back", CubeListBuilder.create().texOffs(96, 111).addBox(-4f, 5f, 3.5f, 8f, 11f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition guard_shoulder_rightPart = guard_right_armPart.addOrReplaceChild("guard_shoulder_right", CubeListBuilder.create().texOffs(0, 67).addBox(-5.5f, -1f, -4f, 6f, 6f, 8f), PartPose.offset(0f, 0f, 0f));
    PartDefinition guard_hand_rightPart = guard_right_armPart.addOrReplaceChild("guard_hand_right", CubeListBuilder.create().texOffs(116, 111).addBox(-5.5f, 16f, -3.5f, 6f, 5f, 7f), PartPose.offset(0f, 0f, 0f));
    PartDefinition guard_boot_rightPart = guard_right_legPart.addOrReplaceChild("guard_boot_right", CubeListBuilder.create().texOffs(186, 67).addBox(-3f, 7f, -4f, 6f, 5f, 8f), PartPose.offset(0f, 0f, 0f));
    PartDefinition guard_shoulder_leftPart = guard_left_armPart.addOrReplaceChild("guard_shoulder_left", CubeListBuilder.create().texOffs(30, 67).addBox(-0.5f, -1f, -4f, 6f, 6f, 8f), PartPose.offset(0f, 0f, 0f));
    PartDefinition guard_hand_leftPart = guard_left_armPart.addOrReplaceChild("guard_hand_left", CubeListBuilder.create().texOffs(144, 111).addBox(-0.5f, 16f, -3.5f, 6f, 5f, 7f), PartPose.offset(0f, 0f, 0f));
    PartDefinition guard_boot_leftPart = guard_left_legPart.addOrReplaceChild("guard_boot_left", CubeListBuilder.create().texOffs(216, 67).addBox(-3f, 7f, -4f, 6f, 5f, 8f), PartPose.offset(0f, 0f, 0f));
    PartDefinition fishing_chairPart = root.addOrReplaceChild("fishing_chair", CubeListBuilder.create().texOffs(176, 161).addBox(-5f, 17f, -3f, 10f, 1f, 8f), PartPose.offset(0f, 0f, 0f));
    PartDefinition chair_rlPart = fishing_chairPart.addOrReplaceChild("chair_rl", CubeListBuilder.create().texOffs(132, 172).addBox(-5f, 18f, -3f, 1f, 6f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition chair_llPart = fishing_chairPart.addOrReplaceChild("chair_ll", CubeListBuilder.create().texOffs(138, 172).addBox(4f, 18f, -3f, 1f, 6f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition chair_rbPart = fishing_chairPart.addOrReplaceChild("chair_rb", CubeListBuilder.create().texOffs(144, 172).addBox(-5f, 18f, 4f, 1f, 6f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition chair_lbPart = fishing_chairPart.addOrReplaceChild("chair_lb", CubeListBuilder.create().texOffs(150, 172).addBox(4f, 18f, 4f, 1f, 6f, 1f), PartPose.offset(0f, 0f, 0f));
    PartDefinition chair_backPart = fishing_chairPart.addOrReplaceChild("chair_back", CubeListBuilder.create().texOffs(26, 172).addBox(-5f, 10f, 4f, 10f, 7f, 1f), PartPose.offset(0f, 0f, 0f));
    return LayerDefinition.create(mesh, 256, 256);
  }

  @Override
  public void setupAnim(Lumberton w, float limb, float amount, float age, float yaw, float pitch) {
    appearance = armored ? 13 : WorkerJob.valid(w.job());
    injuryTint = armored ? 1 - w.getHealth() / w.getMaxHealth() : 0;
    // Sleeves and shoulder armor need real joint clearance from the torso throughout a swing.
    frame = armored ? -1 : WorkerSurfaces.frame(w.appearance());
    float shoulder = WorkerSurfaces.shoulder(appearance) + WorkerSurfaces.shoulderShift(frame);
    rightLeg.x = armored ? -3.5f : -2 - WorkerSurfaces.hipShift(frame);
    leftLeg.x = armored ? 3.5f : 2 + WorkerSurfaces.hipShift(frame);
    rightArm.x = -shoulder;
    leftArm.x = shoulder;
    // Job equipment visibility is derived from the synchronized, persistent job.
    if (!armored) {
      body.getChild("lumber_shirt").visible = w.job() == 1;
      rightArm.getChild("lumber_sleeve_r").visible = w.job() == 1;
      leftArm.getChild("lumber_sleeve_l").visible = w.job() == 1;
      body.getChild("lumber_belt").visible = w.job() == 1;
      body.getChild("axe_belt").visible = w.job() == 1;
      head.getChild("lumber_cap").visible = w.job() == 1;
      head.getChild("lumber_peak").visible = w.job() == 1;
      body.getChild("lumber_suspend_r").visible = w.job() == 1;
      body.getChild("lumber_clasp_r").visible = w.job() == 1;
      body.getChild("lumber_suspend_l").visible = w.job() == 1;
      body.getChild("lumber_clasp_l").visible = w.job() == 1;
      body.getChild("miner_shirt").visible = w.job() == 2;
      rightArm.getChild("miner_sleeve_r").visible = w.job() == 2;
      leftArm.getChild("miner_sleeve_l").visible = w.job() == 2;
      body.getChild("miner_apron").visible = w.job() == 2;
      rightLeg.getChild("miner_knee_r").visible = w.job() == 2;
      leftLeg.getChild("miner_knee_l").visible = w.job() == 2;
      body.getChild("quarry_apron").visible = w.job() == 11;
      rightLeg.getChild("quarry_knee_r").visible = w.job() == 11;
      leftLeg.getChild("quarry_knee_l").visible = w.job() == 11;
      head.getChild("miner_helmet").visible = w.job() == 2;
      head.getChild("miner_brim").visible = w.job() == 2;
      head.getChild("miner_lamp").visible = w.job() == 2;
      rightLeg.getChild("miner_trouser_r").visible = w.job() == 2;
      leftLeg.getChild("miner_trouser_l").visible = w.job() == 2;
      body.getChild("miner_strap_r").visible = w.job() == 2;
      body.getChild("miner_strap_l").visible = w.job() == 2;
      head.getChild("quarry_helmet").visible = w.job() == 11;
      head.getChild("quarry_brim").visible = w.job() == 11;
      head.getChild("quarry_band").visible = w.job() == 11;
      head.getChild("quarry_rim_r").visible = w.job() == 11;
      head.getChild("quarry_lens_r").visible = w.job() == 11;
      head.getChild("quarry_rim_l").visible = w.job() == 11;
      head.getChild("quarry_lens_l").visible = w.job() == 11;
      body.getChild("backpack").visible = w.job() == 3;
      body.getChild("strap_right").visible = w.job() == 3;
      body.getChild("strap_top_right").visible = w.job() == 3;
      body.getChild("strap_left").visible = w.job() == 3;
      body.getChild("strap_top_left").visible = w.job() == 3;
      body.getChild("strap_cross").visible = w.job() == 3;
      body.getChild("parcel").visible = w.job() == 3;
      head.getChild("runner_cap").visible = w.job() == 3;
      head.getChild("runner_peak").visible = w.job() == 3;
      body.getChild("builder_apron").visible = w.job() == 4;
      body.getChild("builder_belt").visible = w.job() == 4;
      body.getChild("builder_buckle").visible = w.job() == 4;
      body.getChild("builder_pouch").visible = w.job() == 4;
      body.getChild("farmer_shirt").visible = w.job() == 5;
      rightArm.getChild("farmer_sleeve_r").visible = w.job() == 5;
      leftArm.getChild("farmer_sleeve_l").visible = w.job() == 5;
      head.getChild("farmer_brim").visible = w.job() == 5;
      head.getChild("farmer_crown").visible = w.job() == 5;
      body.getChild("farmer_overalls").visible = w.job() == 5;
      body.getChild("farmer_patch").visible = w.job() == 5;
      rightLeg.getChild("farmer_trouser_r").visible = w.job() == 5;
      leftLeg.getChild("farmer_trouser_l").visible = w.job() == 5;
      body.getChild("farmer_strap_r").visible = w.job() == 5;
      body.getChild("farmer_clasp_r").visible = w.job() == 5;
      body.getChild("farmer_strap_l").visible = w.job() == 5;
      body.getChild("farmer_clasp_l").visible = w.job() == 5;
      head.getChild("operator_band").visible = w.job() == 6;
      head.getChild("operator_rim_r").visible = w.job() == 6;
      head.getChild("operator_lens_r").visible = w.job() == 6;
      head.getChild("operator_rim_l").visible = w.job() == 6;
      head.getChild("operator_lens_l").visible = w.job() == 6;
      rightArm.getChild("operator_glove_r").visible = w.job() == 6;
      leftArm.getChild("operator_glove_l").visible = w.job() == 6;
      body.getChild("hunter_shirt").visible = w.job() == 7;
      rightArm.getChild("hunter_sleeve_r").visible = w.job() == 7;
      leftArm.getChild("hunter_sleeve_l").visible = w.job() == 7;
      head.getChild("hunter_cap").visible = w.job() == 7;
      head.getChild("hunter_peak").visible = w.job() == 7;
      body.getChild("hunter_quiver").visible = w.job() == 7;
      body.getChild("hunter_arrow_1").visible = w.job() == 7;
      body.getChild("hunter_feather_1").visible = w.job() == 7;
      body.getChild("hunter_arrow_3").visible = w.job() == 7;
      body.getChild("hunter_feather_3").visible = w.job() == 7;
      body.getChild("crafter_apron").visible = w.job() == 8;
      body.getChild("crafter_pocket").visible = w.job() == 8;
      head.getChild("crafter_band").visible = w.job() == 8;
      head.getChild("crafter_rim_r").visible = w.job() == 8;
      head.getChild("crafter_lens_r").visible = w.job() == 8;
      head.getChild("crafter_rim_l").visible = w.job() == 8;
      head.getChild("crafter_lens_l").visible = w.job() == 8;
      rightArm.getChild("crafter_glove_r").visible = w.job() == 8;
      leftArm.getChild("crafter_glove_l").visible = w.job() == 8;
      body.getChild("fisher_shirt").visible = w.job() == 9;
      rightArm.getChild("fisher_sleeve_r").visible = w.job() == 9;
      leftArm.getChild("fisher_sleeve_l").visible = w.job() == 9;
      head.getChild("fisher_brim").visible = w.job() == 9;
      head.getChild("fisher_hat").visible = w.job() == 9;
      body.getChild("fisher_waders").visible = w.job() == 9;
      rightLeg.getChild("fisher_wader_r").visible = w.job() == 9;
      leftLeg.getChild("fisher_wader_l").visible = w.job() == 9;
      body.getChild("fisher_lure_red").visible = w.job() == 9;
      body.getChild("fisher_lure_gold").visible = w.job() == 9;
      head.getChild("ranch_brim").visible = w.job() == 10;
      head.getChild("ranch_crown").visible = w.job() == 10;
      head.getChild("ranch_band").visible = w.job() == 10;
      rightArm.getChild("ranch_glove_r").visible = w.job() == 10;
      leftArm.getChild("ranch_glove_l").visible = w.job() == 10;
      body.getChild("mage_robe").visible = w.job() == 12;
      body.getChild("mage_trim").visible = w.job() == 12;
      rightLeg.getChild("mage_skirt_r").visible = w.job() == 12;
      leftLeg.getChild("mage_skirt_l").visible = w.job() == 12;
      rightLeg.getChild("mage_hem_r").visible = w.job() == 12;
      leftLeg.getChild("mage_hem_l").visible = w.job() == 12;
      rightArm.getChild("mage_sleeve_r").visible = w.job() == 12;
      leftArm.getChild("mage_sleeve_l").visible = w.job() == 12;
      head.getChild("mage_brim").visible = w.job() == 12;
      head.getChild("mage_hat_0").visible = w.job() == 12;
      head.getChild("mage_hat_1").visible = w.job() == 12;
      head.getChild("mage_hat_2").visible = w.job() == 12;
      head.getChild("mage_hat_3").visible = w.job() == 12;
      body.getChild("gardener_shirt").visible = w.job() == 14;
      rightArm.getChild("gardener_sleeve_r").visible = w.job() == 14;
      leftArm.getChild("gardener_sleeve_l").visible = w.job() == 14;
      body.getChild("gardener_apron").visible = w.job() == 14;
      body.getChild("gardener_pocket").visible = w.job() == 14;
      head.getChild("gardener_hat").visible = w.job() == 14;
      head.getChild("gardener_brim").visible = w.job() == 14;
      rightArm.getChild("gardener_glove_r").visible = w.job() == 14;
      leftArm.getChild("gardener_glove_l").visible = w.job() == 14;
    }
    head.yRot = yaw * Mth.DEG_TO_RAD;
    head.xRot = pitch * Mth.DEG_TO_RAD;
    float walk = Mth.cos(limb * .6662f) * .55f * amount;
    rightLeg.xRot = walk;
    leftLeg.xRot = -walk;
    rightLeg.yRot = leftLeg.yRot = rightLeg.zRot = leftLeg.zRot = 0;
    rightLeg.yScale = leftLeg.yScale = rightArm.yScale = leftArm.yScale = 1;
    rightArm.xRot = -walk * .7f;
    leftArm.xRot = walk * .7f;
    rightArm.zRot = .015f + Mth.cos(age * .07f) * .01f;
    leftArm.zRot = -rightArm.zRot;
    body.yRot = 0;
    root.getChild("fishing_chair").visible = w.fishingPose() == 2;
    if (w.fishingPose() > 0) {
      rightArm.xRot = -.8f;
      leftArm.xRot = -.35f;
    }
    if (w.fishingPose() == 2) rightLeg.xRot = leftLeg.xRot = -1.25f;
    if (w.getVehicle() instanceof QuarryElevator) {
      rightLeg.xRot = leftLeg.xRot = 0;
      rightArm.xRot = leftArm.xRot = 0;
    } else if (w.isPassenger()) {
      rightLeg.xRot = leftLeg.xRot = -1.25f;
      rightArm.xRot = leftArm.xRot = -.6f;
    }
    if (w.getVehicle() instanceof Scooter) {
      rightLeg.xRot = leftLeg.xRot = armored?-.65f:-.3f;
      rightLeg.yScale = leftLeg.yScale = armored?1:1.25f;
      rightLeg.yRot = .31415927f; leftLeg.yRot = -.31415927f;
      rightLeg.zRot = .07853982f; leftLeg.zRot = -.07853982f;
      rightArm.xRot = leftArm.xRot = armored?-.74f:-1.05f;
      rightArm.yScale = leftArm.yScale = armored?.8f:1;
      rightArm.zRot = leftArm.zRot = 0;
      root.getChild("fishing_chair").visible = false;
    } else if (w.chopTarget() != null) {
      float swing = .5f + .5f * Mth.sin(age * .65f);
      rightArm.xRot = -.45f - swing * 1.65f;
      body.yRot = -swing * .06f;
    } else if (w.status().equals("Unloading") || w.status().equals("Returning totem")) {
      leftArm.xRot -= .12f;
      rightArm.xRot -= .12f;
    }
    long start = w.waveStart();
    if (start >= 0 && !w.isPassenger() && !w.isSleeping() && w.fishingPose() == 0 && w.chopTarget() == null) {
      float time = (w.level().getGameTime() - start) + (age - w.tickCount);
      if (time >= 0 && time < WorkerWave.DURATION) {
        float weight = Mth.clamp(Math.min(time / 5f, (WorkerWave.DURATION - time) / 5f), 0, 1);
        weight = weight * weight * (3 - 2 * weight);
        // Use the off arm so a carried tool stays low throughout the greeting.
        boolean left = w.getMainArm() == HumanoidArm.RIGHT;
        ModelPart arm = left ? leftArm : rightArm;
        float tilt = 2.45f + .25f * Mth.sin((time - 5) * .65f);
        arm.zRot = Mth.lerp(weight, arm.zRot, left ? -tilt : tilt);
        arm.xRot = Mth.lerp(weight, arm.xRot, -.28f);
      }
    }
    if (w.mourningPose()) {
      head.xRot = 30 * Mth.DEG_TO_RAD;
      head.yRot = body.yRot = 0;
      leftArm.xRot = rightArm.xRot = 0;
      leftArm.zRot = rightArm.zRot = 0;
      leftLeg.xRot = rightLeg.xRot = 0;
      root.getChild("fishing_chair").visible = false;
    }
    if (w.operating() == 0) {
      head.xRot = w.getXRot() * Mth.DEG_TO_RAD;
      head.yRot = Mth.wrapDegrees(w.yHeadRot - w.yBodyRot) * Mth.DEG_TO_RAD;
      body.yRot = 0;
      leftArm.xRot = rightArm.xRot = .04f;
      leftArm.zRot = -.025f;
      rightArm.zRot = .025f;
      leftLeg.xRot = rightLeg.xRot = 0;
      root.getChild("fishing_chair").visible = false;
    }
  }

  @Override
  public void renderToBuffer(
      PoseStack p, VertexConsumer v, int light, int overlay, float r, float g, float b, float a) {
    WorkerSurfaces.render(root, appearance, p, v, light, overlay, r * (1 - injuryTint * .12f), g * (1 - injuryTint * .65f), b, a, null, frame, false);
  }

  public void renderOutfit(PoseStack pose, VertexConsumer vertices, int light, int overlay,
      java.util.Map<String, Integer> colors) {
    WorkerSurfaces.render(root, appearance, pose, vertices, light, overlay,
        1 - injuryTint * .12f, 1 - injuryTint * .65f, 1, 1, colors, frame, false);
  }

  public void renderWood(PoseStack p,VertexConsumer v,int light,int overlay) {
    WorkerSurfaces.render(root,appearance,p,v,light,overlay,1,1,1,1,null,frame,true);
  }

  @Override
  public void translateToHand(HumanoidArm arm, PoseStack pose) {
    (arm == HumanoidArm.RIGHT ? rightArm : leftArm).translateAndRotate(pose);
    pose.translate(
        (arm == HumanoidArm.RIGHT ? -.06 : .06) * (armored ? 2 : 1), armored ? .5 : .125, 0);
    // Vanilla hand-layer rotations already orient a handheld axe correctly.

  }
}
