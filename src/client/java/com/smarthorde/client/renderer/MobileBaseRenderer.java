package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.MobileBaseModel;
import com.smarthorde.entity.MobileBaseEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;

public class MobileBaseRenderer extends MobRenderer<MobileBaseEntity, MobileBaseModel.State, MobileBaseModel> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/mobile_base.png");

	public MobileBaseRenderer(EntityRendererProvider.Context context) {
		super(context, new MobileBaseModel(MobileBaseModel.createBodyLayer().bakeRoot()), 1.9f);
	}

	@Override
	public MobileBaseModel.State createRenderState() {
		return new MobileBaseModel.State();
	}

	@Override
	public void extractRenderState(MobileBaseEntity entity, MobileBaseModel.State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.age = entity.tickCount + partialTick;
		state.drillOn = entity.isDrillOn();
		state.boatMode = entity.isBoatMode();
		state.doorOpen = entity.isDoorOpen();
	}

	@Override
	public Identifier getTextureLocation(MobileBaseModel.State state) {
		return TEXTURE;
	}

	@Override
	protected void scale(MobileBaseModel.State state, PoseStack poseStack) {
		poseStack.scale(1.12f, 1.12f, 1.12f);
	}
}
