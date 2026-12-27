package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.WarCommanderModel;
import com.smarthorde.entity.WarCommanderEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

public class WarCommanderRenderer extends MobRenderer<WarCommanderEntity, LivingEntityRenderState, WarCommanderModel> {
	private static final Identifier TEX = SmartHordeMod.id("textures/entity/war_commander.png");
	private static final Identifier EYES = SmartHordeMod.id("textures/entity/war_commander_eyes.png");

	public WarCommanderRenderer(EntityRendererProvider.Context ctx) {
		super(ctx, new WarCommanderModel(WarCommanderModel.createBodyLayer().bakeRoot()), 0.75f);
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