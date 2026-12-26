package com.smarthorde.client.renderer;

import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.BlackMerchantEntity;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.resources.Identifier;

public class BlackMerchantRenderer extends MobRenderer<BlackMerchantEntity, VillagerRenderState, VillagerModel> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/merchant/black_merchant.png");

	public BlackMerchantRenderer(EntityRendererProvider.Context context) {
		super(context, new VillagerModel(context.bakeLayer(ModelLayers.WANDERING_TRADER)), 0.5f);
	}

	@Override
	public VillagerRenderState createRenderState() {
		return new VillagerRenderState();
	}

	@Override
	public Identifier getTextureLocation(VillagerRenderState state) {
		return TEXTURE;
	}
}
