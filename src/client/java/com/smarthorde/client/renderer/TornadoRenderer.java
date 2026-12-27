package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.TornadoModel;
import com.smarthorde.entity.TornadoEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

public class TornadoRenderer extends EntityRenderer<TornadoEntity, TornadoModel.State> {
	private static final Identifier TEX = SmartHordeMod.id("textures/entity/tornado.png");
	private static final Identifier GLOW = SmartHordeMod.id("textures/entity/tornado_glow.png");
	private final TornadoModel model;

	public TornadoRenderer(EntityRendererProvider.Context ctx) {
		super(ctx);
		this.model = new TornadoModel(TornadoModel.createBodyLayer().bakeRoot());
	}

	@Override
	public TornadoModel.State createRenderState() {
		return new TornadoModel.State();
	}

	@Override
	public void extractRenderState(TornadoEntity entity, TornadoModel.State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.age = entity.tickCount + partialTick;
	}

	@Override
	public void submit(TornadoModel.State state, PoseStack ps, SubmitNodeCollector col, CameraRenderState cam) {
		ps.pushPose();
		ps.scale(-1.0f, -1.0f, 1.0f);
		ps.translate(0.0f, -1.501f, 0.0f);
		this.model.setupAnim(state);
		col.submitModel(this.model, state, ps, RenderTypes.entityCutout(TEX), state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		// Occasional brief lightning flicker inside upper storm funnel!
		if (((int) state.age) % 47 < 3) {
			col.order(1).submitModel(this.model, state, ps, RenderTypes.eyes(GLOW), 0x00F000F0, OverlayTexture.NO_OVERLAY, state.outlineColor);
		}
		ps.popPose();
	}
}