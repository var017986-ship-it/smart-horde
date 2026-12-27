package com.smarthorde.client.renderer;

import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.SkeletonShielderModel;
import com.smarthorde.entity.SkeletonShielderEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;

public class SkeletonShielderRenderer extends MobRenderer<SkeletonShielderEntity, LivingEntityRenderState, SkeletonShielderModel> {
	private static final Identifier TEX = SmartHordeMod.id("textures/entity/skeleton_shielder.png");

	public SkeletonShielderRenderer(EntityRendererProvider.Context ctx) {
		super(ctx, new SkeletonShielderModel(SkeletonShielderModel.createBodyLayer().bakeRoot()), 0.55f);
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