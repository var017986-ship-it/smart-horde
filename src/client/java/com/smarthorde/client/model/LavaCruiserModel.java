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
 * Heavy Obsidian-and-Brass Armored Nether Lava Cruiser:
 * - Twin armored pontoons + reinforced recessed cockpit deck
 * - Spiked obsidian & glowing magma ramming prow at bow (-Z)
 * - Dual rear furnace exhaust chimneys & thruster nozzles (+Z)
 * - Elevated rotating deck artillery turret with live firing recoil!
 */
public class LavaCruiserModel extends EntityModel<LavaCruiserModel.State> {
	public static class State extends LivingEntityRenderState {
		public float age;
		public int recoil;
	}

	private final ModelPart turretBarrel;

	public LavaCruiserModel(ModelPart root) {
		super(root);
		this.turretBarrel = root.getChild("turret").getChild("barrel");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// Main heavy ironclad hull & side pontoons (facing -Z)
		root.addOrReplaceChild("hull",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-13.0f, 15.0f, -18.0f, 26, 9, 36)       // Central armored keel
						.texOffs(0, 46).addBox(-17.0f, 14.0f, -16.0f, 4, 9, 32)       // Left pontoon armor
						.texOffs(0, 46).addBox(13.0f, 14.0f, -16.0f, 4, 9, 32)        // Right pontoon armor
						.texOffs(74, 46).addBox(-14.0f, 10.0f, 12.0f, 28, 5, 6)       // Rear armored bridge bulwark
						.texOffs(74, 58).addBox(-14.0f, 11.0f, -18.0f, 28, 4, 4),     // Forward wave-breaker shield
				PartPose.ZERO
		);

		// Spiked Obsidian & Molten Ramming Prow (-Z bow!)
		root.addOrReplaceChild("ram_prow",
				CubeListBuilder.create()
						.texOffs(0, 90).addBox(-10.0f, 15.0f, -24.0f, 20, 8, 6)       // Wedge prow
						.texOffs(54, 90).addBox(-6.0f, 16.0f, -29.0f, 12, 6, 5)       // Piercing tip
						.texOffs(90, 90).addBox(-2.0f, 17.0f, -34.0f, 4, 4, 5)        // Center ram spike
						.texOffs(90, 90).addBox(-11.0f, 17.0f, -28.0f, 3, 4, 5)       // Left ram tusk
						.texOffs(90, 90).addBox(8.0f, 17.0f, -28.0f, 3, 4, 5),        // Right ram tusk
				PartPose.ZERO
		);

		// Twin rear furnace smoke stacks & glowing lava-jet thrusters (+Z stern!)
		root.addOrReplaceChild("engines",
				CubeListBuilder.create()
						.texOffs(90, 0).addBox(-12.0f, 4.0f, 13.0f, 4, 10, 4)         // Left exhaust chimney
						.texOffs(90, 0).addBox(8.0f, 4.0f, 13.0f, 4, 10, 4)           // Right exhaust chimney
						.texOffs(90, 18).addBox(-10.0f, 16.0f, 18.0f, 6, 6, 5)        // Left lava-jet nozzle
						.texOffs(90, 18).addBox(4.0f, 16.0f, 18.0f, 6, 6, 5),         // Right lava-jet nozzle
				PartPose.ZERO
		);

		// Elevated front Deck Cannon Turret with animated recoil barrel!
		PartDefinition turret = root.addOrReplaceChild("turret",
				CubeListBuilder.create()
						.texOffs(0, 108).addBox(-5.0f, -4.0f, -5.0f, 10, 6, 10),
				PartPose.offset(0.0f, 11.0f, -12.0f)
		);
		turret.addOrReplaceChild("barrel",
				CubeListBuilder.create()
						.texOffs(44, 108).addBox(-2.2f, -2.5f, -17.0f, 4.4f, 4.4f, 14)
						.texOffs(84, 108).addBox(-3.0f, -3.2f, -19.0f, 6.0f, 6.0f, 3), // Muzzle brake
				PartPose.ZERO
		);

		return LayerDefinition.create(mesh, 128, 128);
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		float kick = state.recoil > 0 ? Mth.sin((state.recoil / 8.0f) * (float) Math.PI) * 3.8f : 0.0f;
		this.turretBarrel.z = kick;
	}
}
