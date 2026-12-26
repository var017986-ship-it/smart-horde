package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.AutoTurretModel;
import com.smarthorde.entity.AutoTurretEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

public class AutoTurretRenderer extends MobRenderer<AutoTurretEntity, AutoTurretModel.State, AutoTurretModel> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/auto_turret.png");
	private static final Identifier EYES_TEX = SmartHordeMod.id("textures/entity/auto_turret_eyes.png");

	public AutoTurretRenderer(EntityRendererProvider.Context context) {
		super(context, new AutoTurretModel(AutoTurretModel.createBodyLayer().bakeRoot()), 0.55f);
		this.addLayer(new RenderLayer<>(this) {
			@Override
			public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight,
							   AutoTurretModel.State state, float yRot, float xRot) {
				collector.order(1).submitModel(
						this.getParentModel(),
						state,
						poseStack,
						RenderTypes.eyes(EYES_TEX),
						0x00F000F0,
						OverlayTexture.NO_OVERLAY,
						state.outlineColor
				);
			}
		});
	}

	@Override
	public AutoTurretModel.State createRenderState() {
		return new AutoTurretModel.State();
	}

	@Override
	public void extractRenderState(AutoTurretEntity entity, AutoTurretModel.State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.age = entity.tickCount + partialTick;
		state.bodyRot = entity.getBaseYaw();
		state.headYawRel = Mth.wrapDegrees(entity.getTurretHeadYaw() - entity.getBaseYaw());
		state.headPitch = entity.getTurretHeadPitch();
		state.recoil = entity.getRecoilTicks();
		state.altBarrel = entity.isAltBarrel();
		state.locked = entity.isTargetLocked();
	}

	@Override
	public Identifier getTextureLocation(AutoTurretModel.State state) {
		return TEXTURE;
	}
}
