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
 * 3D Rocket-Mounted Lunar Orbital Satellite:
 * - Lower white/red booster stage + 4 stabilizer fins + thruster nozzle
 * - Golden thermal-foil satellite core bus + parabolic laser dish
 * - Twin deep-blue solar wing arrays that unfold mid-ascent!
 */
public class OrbitalSatelliteModel extends EntityModel<OrbitalSatelliteModel.State> {
	public static class State extends EntityRenderState {
		public float yRot;
		public int launchTicks;
		public float age;
	}

	private final ModelPart solarLeft;
	private final ModelPart solarRight;
	private final ModelPart dish;

	public OrbitalSatelliteModel(ModelPart root) {
		super(root);
		this.solarLeft = root.getChild("solar_left");
		this.solarRight = root.getChild("solar_right");
		this.dish = root.getChild("dish");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// White-and-red launch rocket booster stage + nozzle
		root.addOrReplaceChild("rocket",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-6.0f, -20.0f, -6.0f, 12, 20, 12)     // Main booster body
						.texOffs(48, 0).addBox(-4.5f, 0.0f, -4.5f, 9, 4, 9)         // Thruster bell
						.texOffs(0, 34).addBox(-11.0f, -9.0f, -1.5f, 5, 10, 3)      // Left fin
						.texOffs(0, 34).addBox(6.0f, -9.0f, -1.5f, 5, 10, 3)        // Right fin
						.texOffs(18, 34).addBox(-1.5f, -9.0f, -11.0f, 3, 10, 5)     // Front fin
						.texOffs(18, 34).addBox(-1.5f, -9.0f, 6.0f, 3, 10, 5),      // Rear fin
				PartPose.offset(0.0f, 0.0f, 0.0f)
		);

		// Golden thermal-foil satellite core + top nose fairing
		root.addOrReplaceChild("core",
				CubeListBuilder.create()
						.texOffs(48, 16).addBox(-7.0f, -34.0f, -7.0f, 14, 14, 14)   // Gold satellite bus
						.texOffs(0, 52).addBox(-5.0f, -41.0f, -5.0f, 10, 7, 10)     // Upper sensor ring
						.texOffs(42, 52).addBox(-2.5f, -48.0f, -2.5f, 5, 7, 5),     // Spire antenna
				PartPose.offset(0.0f, 0.0f, 0.0f)
		);

		// Twin unfolding blue solar wing arrays!
		root.addOrReplaceChild("solar_left",
				CubeListBuilder.create()
						.texOffs(0, 74).addBox(-28.0f, -1.5f, -6.0f, 22, 2, 12)
						.texOffs(68, 74).addBox(-6.0f, -1.0f, -1.0f, 6, 2, 2),
				PartPose.offset(-7.0f, -27.0f, 0.0f)
		);
		root.addOrReplaceChild("solar_right",
				CubeListBuilder.create()
						.texOffs(0, 74).addBox(6.0f, -1.5f, -6.0f, 22, 2, 12)
						.texOffs(68, 74).addBox(0.0f, -1.0f, -1.0f, 6, 2, 2),
				PartPose.offset(7.0f, -27.0f, 0.0f)
		);

		// Front orbital laser emitter dish
		root.addOrReplaceChild("dish",
				CubeListBuilder.create()
						.texOffs(0, 92).addBox(-5.0f, -5.0f, -3.0f, 10, 10, 3)
						.texOffs(28, 92).addBox(-1.5f, -1.5f, -7.0f, 3, 3, 4),
				PartPose.offset(0.0f, -27.0f, -7.5f)
		);

		return LayerDefinition.create(mesh, 128, 128);
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		// Folded tightly during countdown, smoothly unfolds wings once airborne!
		float unfold = Mth.clamp((state.launchTicks - 55.0f) / 35.0f, 0.0f, 1.0f);
		float foldAngle = (1.0f - unfold) * 1.42f;
		this.solarLeft.zRot = foldAngle;
		this.solarRight.zRot = -foldAngle;
		this.dish.zRot = state.age * 0.12f;
	}
}
