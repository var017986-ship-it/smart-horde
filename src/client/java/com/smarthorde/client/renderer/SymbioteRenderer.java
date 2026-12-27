package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.SymbioteModel;
import com.smarthorde.entity.SymbioteEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

public class SymbioteRenderer extends MobRenderer<SymbioteEntity, SymbioteModel.State, SymbioteModel> {
	private static final Identifier[] TEX = {
			SmartHordeMod.id("textures/entity/symbiote_black.png"),
			SmartHordeMod.id("textures/entity/symbiote_red.png"),
			SmartHordeMod.id("textures/entity/symbiote_white.png"),
			SmartHordeMod.id("textures/entity/symbiote_green.png"),
			SmartHordeMod.id("textures/entity/symbiote_purple.png"),
			SmartHordeMod.id("textures/entity/symbiote_toxin.png"),
			SmartHordeMod.id("textures/entity/symbiote_scream.png"),
			SmartHordeMod.id("textures/entity/symbiote_riot.png"),
			SmartHordeMod.id("textures/entity/symbiote_phage.png"),
			SmartHordeMod.id("textures/entity/symbiote_scorn.png"),
			SmartHordeMod.id("textures/entity/symbiote_hybrid.png")
	};
	private static final Identifier[] EYES = {
			SmartHordeMod.id("textures/entity/symbiote_black_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_red_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_white_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_green_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_purple_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_toxin_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_scream_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_riot_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_phage_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_scorn_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_hybrid_eyes.png")
	};

	public SymbioteRenderer(EntityRendererProvider.Context ctx) {
		super(ctx, new SymbioteModel(SymbioteModel.createBodyLayer().bakeRoot()), 0.7f);
		this.addLayer(new RenderLayer<>(this) {
			@Override
			public void submit(PoseStack ps, SubmitNodeCollector col, int light, SymbioteModel.State st, float yRot, float xRot) {
				if (!st.hosted) return;
				int idx = Math.max(0, Math.min(EYES.length - 1, st.variant));
				col.order(1).submitModel(getParentModel(), st, ps, RenderTypes.eyes(EYES[idx]), 0x00F000F0, OverlayTexture.NO_OVERLAY, st.outlineColor);
			}
		});
	}

	@Override
	public SymbioteModel.State createRenderState() {
		return new SymbioteModel.State();
	}

	@Override
	public void extractRenderState(SymbioteEntity entity, SymbioteModel.State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.variant = entity.getVariant();
		state.hosted = entity.isHosted();
		state.age = entity.tickCount + partialTick;
	}

	@Override
	public Identifier getTextureLocation(SymbioteModel.State state) {
		int idx = Math.max(0, Math.min(TEX.length - 1, state.variant));
		return TEX[idx];
	}
}