package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.boss.AncientBuilderEntity;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.monster.zombie.ZombieModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
import net.minecraft.resources.Identifier;

public class AncientBuilderRenderer extends HumanoidMobRenderer<AncientBuilderEntity, ZombieRenderState, ZombieModel<ZombieRenderState>> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/boss/ancient_builder.png");

	public AncientBuilderRenderer(EntityRendererProvider.Context context) {
		super(context, new ZombieModel<>(context.bakeLayer(ModelLayers.ZOMBIE)), 0.75f);
	}

	@Override
	public ZombieRenderState createRenderState() {
		return new ZombieRenderState();
	}

	@Override
	public void extractRenderState(AncientBuilderEntity entity, ZombieRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.isAggressive = entity.isAggressive();
	}

	@Override
	public Identifier getTextureLocation(ZombieRenderState state) {
		return TEXTURE;
	}

	@Override
	protected void scale(ZombieRenderState state, PoseStack poseStack) {
		poseStack.scale(1.38f, 1.42f, 1.38f);
	}
}
