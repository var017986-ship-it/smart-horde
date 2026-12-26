package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.JohnCenaCreeperEntity;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.monster.creeper.CreeperModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.CreeperRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

public class JohnCenaCreeperRenderer extends MobRenderer<JohnCenaCreeperEntity, JohnCenaCreeperRenderer.State, CreeperModel> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/creeper/john_cena_creeper.png");

	public static class State extends CreeperRenderState {
		public boolean revealed;
	}

	public JohnCenaCreeperRenderer(EntityRendererProvider.Context context) {
		super(context, new CreeperModel(context.bakeLayer(ModelLayers.CREEPER)), 0.6f);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(JohnCenaCreeperEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.swelling = entity.getSwelling(partialTick);
		state.isPowered = entity.isPowered();
		state.revealed = entity.isRevealed();
	}

	@Override
	public Identifier getTextureLocation(State state) {
		return TEXTURE;
	}

	@Override
	protected RenderType getRenderType(State state, boolean bodyVisible, boolean translucent, boolean glowing) {
		if (!state.revealed) {
			return RenderTypes.entityTranslucent(TEXTURE);
		}
		return super.getRenderType(state, bodyVisible, translucent, glowing);
	}

	@Override
	protected int getModelTint(State state) {
		if (!state.revealed) {
			// Ghostly semi-transparent shimmer ("You can't see me!")
			return 0x3CFFFFFF;
		}
		return super.getModelTint(state);
	}

	@Override
	protected void scale(State state, PoseStack poseStack) {
		float f = state.swelling;
		float pulse = 1.0f + Mth.sin(f * 100.0f) * f * 0.015f;
		f = Mth.clamp(f, 0.0f, 1.0f);
		f *= f;
		f *= f;
		float base = 1.14f;
		float scaleXZ = (1.0f + f * 0.55f) * pulse * base;
		float scaleY = (1.0f + f * 0.15f) / pulse * base;
		poseStack.scale(scaleXZ, scaleY, scaleXZ);
	}

	@Override
	protected float getWhiteOverlayProgress(State state) {
		float f = state.swelling;
		return (int) (f * 10.0f) % 2 == 0 ? 0.0f : Mth.clamp(f, 0.5f, 1.0f);
	}
}
