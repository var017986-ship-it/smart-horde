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
 * Fully-Furnished HOLLOW-INTERIOR Armored Mobile Home RV:
 * - Solid floor, low waist rails & thin corner roof pillars (NO solid box blocking player view!)
 * - Real visible interior furniture: 2 Red Beds, 2 Furnaces, 5 Chests, Crafting Table!
 * - Animated hinged side door that swings open smoothly!
 * - 6 heavy off-road wheels OR deployable orange amphibious boat pontoons on water/lava!
 * - Spinning massive front 3x4 Tunnel Drill cone!
 */
public class MobileBaseModel extends EntityModel<MobileBaseModel.State> {
	public static class State extends LivingEntityRenderState {
		public float age;
		public boolean drillOn;
		public boolean boatMode;
		public boolean doorOpen;
	}

	private final ModelPart drill;
	private final ModelPart pontoons;
	private final ModelPart wheels;
	private final ModelPart door;

	public MobileBaseModel(ModelPart root) {
		super(root);
		this.drill = root.getChild("drill");
		this.pontoons = root.getChild("pontoons");
		this.wheels = root.getChild("wheels");
		this.door = root.getChild("door");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// 1. Hollow armored floor frame + rear wall + thin corner roof pillars + canopy roof
		root.addOrReplaceChild("chassis",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-17.0f, 15.0f, -24.0f, 34, 5, 50)      // Floor deck
						.texOffs(0, 56).addBox(-17.0f, 9.0f, -24.0f, 3, 6, 50)       // Left low armor rail
						.texOffs(0, 56).addBox(14.0f, 9.0f, -24.0f, 3, 6, 32)        // Right low rail (gap for door!)
						.texOffs(0, 56).addBox(14.0f, 9.0f, 18.0f, 3, 6, 8)          // Right rear rail
						.texOffs(108, 56).addBox(-17.0f, -8.0f, 23.0f, 34, 23, 3)    // Solid rear bulkhead wall
						.texOffs(0, 114).addBox(-17.0f, -11.0f, -18.0f, 34, 3, 44)   // Elevated panoramic roof + solar panel
						// 4 slim corner pillars so the interior stays completely open & bright!
						.texOffs(110, 0).addBox(-17.0f, -8.0f, -18.0f, 3, 17, 3)
						.texOffs(110, 0).addBox(14.0f, -8.0f, -18.0f, 3, 17, 3)
						.texOffs(110, 0).addBox(-17.0f, -8.0f, 6.0f, 3, 17, 3)
						.texOffs(110, 0).addBox(14.0f, -8.0f, 6.0f, 3, 17, 3),
				PartPose.ZERO
		);

		// 2. Real VISIBLE interior furniture: 2 Red Beds, 2 Furnaces, 5 Chests, Crafting Table!
		root.addOrReplaceChild("furniture",
				CubeListBuilder.create()
						// 2 Cozy Red Beds (left rear + left mid!)
						.texOffs(164, 0).addBox(-14.0f, 10.0f, 11.0f, 9, 5, 11)
						.texOffs(164, 0).addBox(-14.0f, 10.0f, -2.0f, 9, 5, 11)
						// 2 Glowing Furnaces (rear center-right)
						.texOffs(164, 20).addBox(5.0f, 7.0f, 16.0f, 7, 8, 7)
						.texOffs(164, 20).addBox(-2.0f, 7.0f, 16.0f, 7, 8, 7)
						// 5 Wooden Storage Chests (stacked cleanly along right & rear walls!)
						.texOffs(196, 20).addBox(7.0f, 10.0f, -12.0f, 7, 5, 7)
						.texOffs(196, 20).addBox(7.0f, 10.0f, -4.0f, 7, 5, 7)
						.texOffs(196, 20).addBox(7.0f, 10.0f, 4.0f, 7, 5, 7)
						.texOffs(196, 20).addBox(7.0f, 5.0f, -12.0f, 7, 5, 7)
						.texOffs(196, 20).addBox(7.0f, 5.0f, -4.0f, 7, 5, 7)
						// Crafting Table (front left console!)
						.texOffs(226, 20).addBox(-14.0f, 9.0f, -14.0f, 7, 6, 7),
				PartPose.ZERO
		);

		// 3. Hinged side entry Door (swings open on right side!)
		root.addOrReplaceChild("door",
				CubeListBuilder.create()
						.texOffs(164, 42).addBox(-1.0f, -16.0f, 0.0f, 2, 16, 10),
				PartPose.offset(15.5f, 15.0f, 8.0f)
		);

		// 4. 6 heavy off-road wheels
		root.addOrReplaceChild("wheels",
				CubeListBuilder.create()
						.texOffs(136, 0).addBox(-21.0f, 15.0f, -20.0f, 4, 10, 10)
						.texOffs(136, 0).addBox(17.0f, 15.0f, -20.0f, 4, 10, 10)
						.texOffs(136, 0).addBox(-21.0f, 15.0f, -4.0f, 4, 10, 10)
						.texOffs(136, 0).addBox(17.0f, 15.0f, -4.0f, 4, 10, 10)
						.texOffs(136, 0).addBox(-21.0f, 15.0f, 12.0f, 4, 10, 10)
						.texOffs(136, 0).addBox(17.0f, 15.0f, 12.0f, 4, 10, 10),
				PartPose.ZERO
		);

		// 5. Deployable bright-orange amphibious Boat Pontoons (water & lava!)
		root.addOrReplaceChild("pontoons",
				CubeListBuilder.create()
						.texOffs(136, 58).addBox(-25.0f, 14.0f, -26.0f, 8, 9, 52)
						.texOffs(136, 58).addBox(17.0f, 14.0f, -26.0f, 8, 9, 52),
				PartPose.ZERO
		);

		// 6. Massive spinning front Tunnel Drill cone!
		root.addOrReplaceChild("drill",
				CubeListBuilder.create()
						.texOffs(136, 120).addBox(-11.0f, -11.0f, -7.0f, 22, 22, 7)
						.texOffs(196, 120).addBox(-6.5f, -6.5f, -14.0f, 13, 13, 7)
						.texOffs(226, 140).addBox(-3.0f, -3.0f, -20.0f, 6, 6, 6),
				PartPose.offset(0.0f, 12.0f, -24.0f)
		);

		return LayerDefinition.create(mesh, 256, 160);
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		this.drill.zRot = state.drillOn ? state.age * 1.9f : state.age * 0.04f;
		this.pontoons.visible = state.boatMode;
		this.wheels.visible = !state.boatMode;
		float targetDoor = state.doorOpen ? -1.45f : 0.0f;
		this.door.yRot = Mth.lerp(0.2f, this.door.yRot, targetDoor);
	}
}
