package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.FrostSpiderModel;
import com.smarthorde.entity.FrostSpiderEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

public class FrostSpiderRenderer extends MobRenderer<FrostSpiderEntity, LivingEntityRenderState, FrostSpiderModel> {
	private static final Identifier TEX = SmartHordeMod.id("textures/entity/frost_spider.png");
	private static final Identifier EYES = SmartHordeMod.id("textures/entity/frost_spider_eyes.png");

	public FrostSpiderRenderer(EntityRendererProvider.Context ctx) {
		super(ctx, new FrostSpiderModel(FrostSpiderModel.createBodyLayer().bakeRoot()), 0.85f);
		this.addLayer(new RenderLayer<>(this) {
			@Override
			public void submit(PoseStack ps, SubmitNodeCollector col, int light, LivingEntityRenderState st, float yRot, float xRot) {
				col.order(1).submitModel(getParentModel(), st, ps, RenderTypes.eyes(EYES), 0x00F000F0, OverlayTexture.NO_OVERLAY, st.outlineColor);
			}
		});
	}

	@Override
	public LivingEntityRenderState createRenderState() {
		return new LivingEntityRenderState();
	}

	@Override
	public Identifier getTextureLocation(LivingEntityRenderState state) {
		return TEX;
	}
}