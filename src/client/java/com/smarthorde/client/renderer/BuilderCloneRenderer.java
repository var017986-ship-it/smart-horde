package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.boss.BuilderCloneEntity;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.monster.zombie.ZombieModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

public class BuilderCloneRenderer extends HumanoidMobRenderer<BuilderCloneEntity, ZombieRenderState, ZombieModel<ZombieRenderState>> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/boss/builder_clone.png");

	public BuilderCloneRenderer(EntityRendererProvider.Context context) {
		super(context, new ZombieModel<>(context.bakeLayer(ModelLayers.ZOMBIE)), 0.5f);
	}

	@Override
	public ZombieRenderState createRenderState() {
		return new ZombieRenderState();
	}

	@Override
	public Identifier getTextureLocation(ZombieRenderState state) {
		return TEXTURE;
	}

	@Override
	protected RenderType getRenderType(ZombieRenderState state, boolean bodyVisible, boolean translucent, boolean glowing) {
		return RenderTypes.entityTranslucent(TEXTURE);
	}

	@Override
	protected int getModelTint(ZombieRenderState state) {
		return 0xA8E0A0FF;
	}

	@Override
	protected void scale(ZombieRenderState state, PoseStack poseStack) {
		poseStack.scale(1.18f, 1.22f, 1.18f);
	}
}
