package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.SkeletonRenderer;
import net.minecraft.client.renderer.entity.state.SkeletonRenderState;
import net.minecraft.resources.Identifier;

public class MiniSkeletonRenderer extends SkeletonRenderer {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/skeleton/mini_skeleton.png");

	public MiniSkeletonRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public Identifier getTextureLocation(SkeletonRenderState state) {
		return TEXTURE;
	}

	@Override
	protected void scale(SkeletonRenderState state, PoseStack poseStack) {
		poseStack.scale(0.55f, 0.55f, 0.55f);
	}
}
