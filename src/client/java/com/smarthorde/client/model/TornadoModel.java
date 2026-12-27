package com.smarthorde.client.model;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.Mth;

/**
 * Colossal 18-block-tall Sculpted 3D Vortex Tornado (128x128 UV):
 * - 14 twisting layered storm-cloud vortex rings curving organically in an S-bend!
 * - 8 orbiting 3D debris chunks (dirt/wood/stone) spiraling rapidly upward around the funnel!
 */
public class TornadoModel extends EntityModel<TornadoModel.State> {
	public static class State extends EntityRenderState {
		public float age;
	}

	private static final int RINGS = 14;
	private static final int DEBRIS = 8;
	private final ModelPart[] rings = new ModelPart[RINGS];
	private final ModelPart[] debris = new ModelPart[DEBRIS];

	public TornadoModel(ModelPart root) {
		super(root);
		for (int i = 0; i < RINGS; i++) this.rings[i] = root.getChild("ring_" + i);
		for (int i = 0; i < DEBRIS; i++) this.debris[i] = root.getChild("debris_" + i);
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// 14 stacked widening rings spanning from ground y=24 up to y=-264 (~18 blocks!)
		for (int i = 0; i < RINGS; i++) {
			float f = i / (float) (RINGS - 1);
			// Dramatic curved funnel flaring wide into storm anvil at the top!
			float rad = 11.0f + f * f * 82.0f + f * 18.0f;
			int size = Math.round(rad * 2.0f);
			int h = i == RINGS - 1 ? 24 : 22;
			float yPos = 24.0f - i * 20.0f - h;
			PartDefinition ring = root.addOrReplaceChild("ring_" + i,
					CubeListBuilder.create().texOffs(0, (i % 4) * 14)
							.addBox(-size * 0.5f, 0.0f, -size * 0.5f, size, h, size),
					PartPose.offset(0.0f, yPos, 0.0f)
			);
			// Add protruding angled storm wing nubs on outer perimeter so silhouette looks swirling & organic, NOT boxy!
			int nub = Math.max(8, Math.round(size * 0.35f));
			ring.addOrReplaceChild("nub_a",
					CubeListBuilder.create().texOffs(16, 20).addBox(-nub * 0.5f, 2.0f, size * 0.32f, nub, h - 4, nub),
					PartPose.rotation(0.0f, 0.785f, 0.0f)
			);
			ring.addOrReplaceChild("nub_b",
					CubeListBuilder.create().texOffs(16, 20).addBox(-nub * 0.5f, 2.0f, -size * 0.32f - nub, nub, h - 4, nub),
					PartPose.rotation(0.0f, -0.785f, 0.0f)
			);
		}

		// 8 orbiting 3D debris blocks (dirt, oak log, stone!)
		int[] texU = {0, 32, 64};
		for (int i = 0; i < DEBRIS; i++) {
			int sz = 7 + (i % 3) * 3;
			root.addOrReplaceChild("debris_" + i,
					CubeListBuilder.create().texOffs(texU[i % 3], 96).addBox(-sz * 0.5f, -sz * 0.5f, -sz * 0.5f, sz, sz, sz),
					PartPose.ZERO
			);
		}
		return LayerDefinition.create(mesh, 128, 128);
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		float a = state.age;
		for (int i = 0; i < RINGS; i++) {
			float f = i / (float) (RINGS - 1);
			// S-bend wobble swaying smoothly like a living cyclone!
			this.rings[i].x = Mth.sin(a * 0.08f + f * 3.8f) * (6.0f + f * 24.0f);
			this.rings[i].z = Mth.cos(a * 0.07f + f * 3.2f) * (5.0f + f * 20.0f);
			// Fast vortex spin at narrow bottom, slower menacing rotation at massive crown!
			float spinSpeed = Mth.lerp(f, 0.42f, 0.10f) * (i % 2 == 0 ? 1.0f : -0.82f);
			this.rings[i].yRot = a * spinSpeed + i * 0.65f;
		}
		for (int i = 0; i < DEBRIS; i++) {
			float orbitP = ((a * 0.03f + i / (float) DEBRIS) % 1.0f);
			float r = 24.0f + orbitP * orbitP * 86.0f;
			float ang = a * (0.28f + (i % 3) * 0.06f) + i * 1.1f;
			this.debris[i].x = Mth.cos(ang) * r;
			this.debris[i].z = Mth.sin(ang) * r;
			this.debris[i].y = 20.0f - orbitP * 240.0f;
			this.debris[i].xRot = a * 0.22f + i;
			this.debris[i].yRot = a * 0.31f + i;
		}
	}
}