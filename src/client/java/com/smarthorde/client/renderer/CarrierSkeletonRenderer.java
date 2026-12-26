package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.SkeletonRenderer;
import net.minecraft.client.renderer.entity.state.SkeletonRenderState;
import net.minecraft.resources.Identifier;

public class CarrierSkeletonRenderer extends SkeletonRenderer {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/skeleton/carrier_skeleton.png");

	public CarrierSkeletonRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public Identifier getTextureLocation(SkeletonRenderState state) {
		return TEXTURE;
	}

	@Override
	protected void scale(SkeletonRenderState state, PoseStack poseStack) {
		poseStack.scale(1.08f, 1.06f, 1.08f);
	}
}
