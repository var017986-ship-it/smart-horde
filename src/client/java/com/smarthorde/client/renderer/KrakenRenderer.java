package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.KrakenModel;
import com.smarthorde.entity.boss.KrakenEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

public class KrakenRenderer extends MobRenderer<KrakenEntity, KrakenModel.State, KrakenModel> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/kraken/kraken.png");
	private static final Identifier GLOW_TEXTURE = SmartHordeMod.id("textures/entity/kraken/kraken_glow.png");

	public KrakenRenderer(EntityRendererProvider.Context context) {
		super(context, new KrakenModel(KrakenModel.createBodyLayer().bakeRoot()), 3.4f);
		this.addLayer(new RenderLayer<>(this) {
			@Override
			public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight, KrakenModel.State state, float yRot, float xRot) {
				int tint = (state.phaseTwo || state.grabMode == KrakenEntity.MODE_DEVOUR || state.grabMode == KrakenEntity.MODE_BURY_SLAM)
						? 0xFFFF4A2E
						: -1;
				collector.submitModel(
						this.getParentModel(),
						state,
						poseStack,
						RenderTypes.eyes(GLOW_TEXTURE),
						0x00F000F0,
						OverlayTexture.NO_OVERLAY,
						tint,
						null,
						state.outlineColor
				);
			}
		});
	}

	@Override
	public KrakenModel.State createRenderState() {
		return new KrakenModel.State();
	}

	@Override
	public void extractRenderState(KrakenEntity entity, KrakenModel.State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.age = entity.tickCount + partialTick;
		state.grabMode = entity.getGrabMode();
		state.grabArm = entity.getGrabArm();
		state.severedMask = entity.getSeveredMask();
		state.grabPhase = entity.getGrabPhase();
		state.stunned = entity.isStunned();
		state.phaseTwo = entity.isPhaseTwo();
	}

	@Override
	public Identifier getTextureLocation(KrakenModel.State state) {
		return TEXTURE;
	}

	@Override
	protected void scale(KrakenModel.State state, PoseStack poseStack) {
		poseStack.scale(2.85f, 2.85f, 2.85f);
	}
}
