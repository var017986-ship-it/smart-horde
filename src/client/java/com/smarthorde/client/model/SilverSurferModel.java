package com.smarthorde.client.model;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;

/**
 * Liquid-chrome Silver Surfer Boss crouching dynamically on his cosmic surfboard
 * (inspired straight from the user's monochrome silhouette photo!):
 * - Forward-leaning athletic surfer torso & muscular chrome arms
 * - One hand thrust forward firing cosmic beams, one swept back for balance
 * - Built-in pointed silver surfboard with beveled nose & twin tail fins!
 */
public class SilverSurferModel extends EntityModel<SilverSurferModel.State> {
	public static class State extends LivingEntityRenderState {
		public float age;
	}

	private final ModelPart root;
	private final ModelPart surfer;
	private final ModelPart head;
	private final ModelPart leftArm;
	private final ModelPart rightArm;

	public SilverSurferModel(ModelPart root) {
		super(root);
		this.root = root;
		this.surfer = root.getChild("surfer");
		this.head = this.surfer.getChild("head");
		this.leftArm = this.surfer.getChild("left_arm");
		this.rightArm = this.surfer.getChild("right_arm");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// Sleek pointed Silver Surfboard hovering right under his feet!
		PartDefinition board = root.addOrReplaceChild("board",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-6.0f, -1.0f, -14.0f, 12, 2, 28)   // Main deck
						.texOffs(0, 32).addBox(-4.5f, -0.9f, -21.0f, 9, 1.8f, 7)  // Tapered front nose
						.texOffs(34, 32).addBox(-2.5f, -0.8f, -25.0f, 5, 1.6f, 4) // Sharp tip
						.texOffs(54, 32).addBox(-4.0f, -0.9f, 14.0f, 8, 1.8f, 6)  // Tail taper
						.texOffs(0, 44).addBox(-4.2f, 1.0f, 11.0f, 1.5f, 3.5f, 5) // Left fin
						.texOffs(0, 44).addBox(2.7f, 1.0f, 11.0f, 1.5f, 3.5f, 5), // Right fin
				PartPose.offset(0.0f, 22.0f, 0.0f)
		);
		board.addOrReplaceChild("keel",
				CubeListBuilder.create().texOffs(16, 44).addBox(-0.7f, 1.0f, 14.0f, 1.4f, 4.0f, 5),
				PartPose.ZERO);

		// Crouching muscular liquid-chrome surfer body!
		PartDefinition surfer = root.addOrReplaceChild("surfer",
				CubeListBuilder.create(),
				PartPose.offset(0.0f, 10.0f, 0.0f));

		// Sculpted V-taper torso leaning forward dramatically!
		surfer.addOrReplaceChild("torso",
				CubeListBuilder.create()
						.texOffs(0, 60).addBox(-5.0f, -10.5f, -3.0f, 10, 7, 6)    // Broad muscular chest
						.texOffs(34, 60).addBox(-3.8f, -3.5f, -2.5f, 7.6f, 6, 5), // Tapered abs/waist
				PartPose.offsetAndRotation(0.0f, 0.0f, -1.0f, 0.52f, 0.18f, 0.0f));

		// Sleek bald chrome head tilted forward locking onto prey!
		surfer.addOrReplaceChild("head",
				CubeListBuilder.create().texOffs(64, 60).addBox(-4.0f, -8.0f, -4.0f, 8, 8, 8),
				PartPose.offset(0.0f, -8.5f, -5.0f));

		// Left arm thrust forward firing cosmic blasts!
		surfer.addOrReplaceChild("left_arm",
				CubeListBuilder.create()
						.texOffs(0, 82).addBox(-2.0f, -1.5f, -2.0f, 4.2f, 12, 4.2f),
				PartPose.offsetAndRotation(6.0f, -7.8f, -4.2f, -1.35f, -0.18f, -0.22f));

		// Right arm swept aggressively back for high-speed balance!
		surfer.addOrReplaceChild("right_arm",
				CubeListBuilder.create()
						.texOffs(20, 82).addBox(-2.2f, -1.5f, -2.0f, 4.2f, 12, 4.2f),
				PartPose.offsetAndRotation(-6.0f, -7.8f, -3.5f, 0.85f, 0.28f, 0.42f));

		// Athletic bent surfing stance legs planted cleanly on the deck!
		surfer.addOrReplaceChild("front_leg",
				CubeListBuilder.create()
						.texOffs(42, 82).addBox(-2.3f, 0.0f, -2.3f, 4.6f, 7.5f, 4.6f)
						.texOffs(64, 82).addBox(-2.1f, 6.2f, -1.2f, 4.2f, 7.0f, 4.2f),
				PartPose.offsetAndRotation(2.2f, 1.5f, -1.5f, -0.35f, 0.0f, -0.10f));

		surfer.addOrReplaceChild("back_leg",
				CubeListBuilder.create()
						.texOffs(42, 82).addBox(-2.3f, 0.0f, -2.3f, 4.6f, 7.5f, 4.6f)
						.texOffs(64, 82).addBox(-2.1f, 6.0f, -1.0f, 4.2f, 7.5f, 4.2f),
				PartPose.offsetAndRotation(-2.2f, 1.8f, 2.5f, 0.28f, 0.0f, 0.10f));

		return LayerDefinition.create(mesh, 128, 128);
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		// Subtle dynamic carving tilt & cosmic hover bob!
		float tilt = Mth.sin(state.age * 0.09f) * 0.08f;
		this.root.zRot = tilt;
		this.root.y = Mth.sin(state.age * 0.14f) * 1.4f;
		this.head.yRot = state.yRot * ((float) Math.PI / 180.0f) * 0.45f;
		this.head.xRot = state.xRot * ((float) Math.PI / 180.0f) * 0.35f;
		this.leftArm.xRot = -1.35f + Mth.sin(state.age * 0.12f) * 0.08f;
		this.rightArm.zRot = 0.42f + Mth.cos(state.age * 0.12f) * 0.06f;
	}
}
