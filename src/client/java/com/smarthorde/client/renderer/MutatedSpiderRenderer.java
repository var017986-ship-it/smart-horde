package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.FrostSpiderModel;
import com.smarthorde.entity.MutatedSpiderEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

public class MutatedSpiderRenderer extends MobRenderer<MutatedSpiderEntity, MutatedSpiderRenderer.State, FrostSpiderModel> {
	public static class State extends LivingEntityRenderState {
		public boolean organic;
	}

	private static final Identifier RED_TEX = SmartHordeMod.id("textures/entity/red_spider.png");
	private static final Identifier RED_EYES = SmartHordeMod.id("textures/entity/red_spider_eyes.png");
	private static final Identifier ORG_TEX = SmartHordeMod.id("textures/entity/organic_spider.png");
	private static final Identifier ORG_EYES = SmartHordeMod.id("textures/entity/organic_spider_eyes.png");

	public MutatedSpiderRenderer(EntityRendererProvider.Context ctx) {
		super(ctx, new FrostSpiderModel(FrostSpiderModel.createBodyLayer().bakeRoot()), 0.72f);
		this.addLayer(new RenderLayer<>(this) {
			@Override
			public void submit(PoseStack ps, SubmitNodeCollector col, int light, State st, float yRot, float xRot) {
				Identifier eyes = st.organic ? ORG_EYES : RED_EYES;
				col.order(1).submitModel(getParentModel(), st, ps, RenderTypes.eyes(eyes), 0x00F000F0, OverlayTexture.NO_OVERLAY, st.outlineColor);
			}
		});
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(MutatedSpiderEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.organic = entity.isOrganic();
	}

	@Override
	public Identifier getTextureLocation(State state) {
		return state.organic ? ORG_TEX : RED_TEX;
	}
}