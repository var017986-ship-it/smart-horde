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
 * Articulated 6-segment armored Magma Worm with glowing molten lava seams and gaping jaws!
 */
public class MagmaWormModel extends EntityModel<LivingEntityRenderState> {
	private final ModelPart[] segments = new ModelPart[6];

	public MagmaWormModel(ModelPart root) {
		super(root);
		for (int i = 0; i < 6; i++) {
			this.segments[i] = root.getChild("seg" + i);
		}
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// Head with heavy mandibles / jaws
		PartDefinition head = root.addOrReplaceChild(
				"seg0",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-6.0f, -6.0f, -8.0f, 12, 12, 12)
						.texOffs(0, 26).addBox(-7.0f, -4.0f, -12.0f, 3, 5, 5)  // left jaw
						.texOffs(0, 26).addBox(4.0f, -4.0f, -12.0f, 3, 5, 5),  // right jaw
				PartPose.offset(0.0f, 18.0f, -12.0f)
		);
		head.addOrReplaceChild("crest", CubeListBuilder.create().texOffs(18, 26).addBox(-2.0f, -9.0f, -5.0f, 4, 3, 8), PartPose.ZERO);

		int[] widths = {11, 10, 9, 8, 6};
		int[] lengths = {10, 10, 10, 9, 9};
		float z = -2.0f;
		for (int i = 0; i < 5; i++) {
			int w = widths[i];
			int l = lengths[i];
			float hw = w * 0.5f;
			root.addOrReplaceChild(
					"seg" + (i + 1),
					CubeListBuilder.create()
							.texOffs(0, i % 2 == 0 ? 38 : 0).addBox(-hw, -hw, -l * 0.5f, w, w, l),
					PartPose.offset(0.0f, 24.0f - hw, z + l * 0.45f)
			);
			z += l * 0.85f;
		}

		return LayerDefinition.create(mesh, 64, 64);
	}

	@Override
	public void setupAnim(LivingEntityRenderState state) {
		super.setupAnim(state);
		float t = state.ageInTicks * 0.25f + state.walkAnimationPos * 0.9f;
		for (int i = 0; i < this.segments.length; i++) {
			float phase = t - i * 0.65f;
			this.segments[i].x = Mth.sin(phase) * (0.6f + i * 0.55f);
			this.segments[i].yRot = Mth.cos(phase) * (0.14f + i * 0.04f);
		}
		this.segments[0].y = 17.5f + Mth.sin(state.ageInTicks * 0.18f) * 1.4f;
	}
}
