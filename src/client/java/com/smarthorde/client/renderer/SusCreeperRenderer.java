package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.SusCreeperModel;
import com.smarthorde.entity.meme.SusCreeperEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

public class SusCreeperRenderer extends MobRenderer<SusCreeperEntity, SusCreeperModel.State, SusCreeperModel> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/meme/sus_creeper.png");
	private static final Identifier GLOW_TEXTURE = SmartHordeMod.id("textures/entity/meme/sus_visor_glow.png");

	public SusCreeperRenderer(EntityRendererProvider.Context context) {
		super(context, new SusCreeperModel(SusCreeperModel.createBodyLayer().bakeRoot()), 0.55f);
		// Blazing red visor + bloody knife glint once revealed as the Impostor!
		this.addLayer(new RenderLayer<>(this) {
			@Override
			public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight, SusCreeperModel.State state, float yRot, float xRot) {
				if (!state.revealed) {
					return;
				}
				collector.submitModel(
						this.getParentModel(),
						state,
						poseStack,
						RenderTypes.eyes(GLOW_TEXTURE),
						0x00F000F0,
						OverlayTexture.NO_OVERLAY,
						-1,
						null,
						state.outlineColor
				);
			}
		});
	}

	@Override
	public SusCreeperModel.State createRenderState() {
		return new SusCreeperModel.State();
	}

	@Override
	public void extractRenderState(SusCreeperEntity entity, SusCreeperModel.State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.swelling = entity.getSwelling(partialTick);
		state.isPowered = entity.isPowered();
		state.revealed = entity.isImpostorRevealed();
	}

	@Override
	public Identifier getTextureLocation(SusCreeperModel.State state) {
		return TEXTURE;
	}

	@Override
	protected void scale(SusCreeperModel.State state, PoseStack poseStack) {
		float f = Mth.clamp(state.swelling, 0.0f, 1.0f);
		float s = 1.0f + f * f * 0.36f;
		poseStack.scale(s, s, s);
	}

	@Override
	protected float getWhiteOverlayProgress(SusCreeperModel.State state) {
		float f = state.swelling;
		return (int) (f * 10.0f) % 2 == 0 ? 0.0f : Mth.clamp(f, 0.5f, 1.0f);
	}
}
