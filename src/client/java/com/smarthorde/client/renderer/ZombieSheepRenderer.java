package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.livestock.ZombieSheepEntity;
import net.minecraft.client.model.animal.sheep.SheepFurModel;
import net.minecraft.client.model.animal.sheep.SheepModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.SheepRenderState;
import net.minecraft.resources.Identifier;

public class ZombieSheepRenderer extends MobRenderer<ZombieSheepEntity, SheepRenderState, SheepModel> {
	private static final Identifier SKIN = SmartHordeMod.id("textures/entity/livestock/zombie_sheep.png");
	private static final Identifier WOOL = SmartHordeMod.id("textures/entity/livestock/zombie_sheep_wool.png");

	public ZombieSheepRenderer(EntityRendererProvider.Context context) {
		super(context, new SheepModel(context.bakeLayer(ModelLayers.SHEEP)), 0.7f);
		final SheepFurModel woolModel = new SheepFurModel(context.bakeLayer(ModelLayers.SHEEP_WOOL));
		this.addLayer(new RenderLayer<>(this) {
			@Override
			public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight, SheepRenderState state, float yRot, float xRot) {
				coloredCutoutModelCopyLayerRender(woolModel, WOOL, poseStack, collector, packedLight, state, 0xFFFFFFFF, 0);
			}
		});
	}

	@Override
	public SheepRenderState createRenderState() {
		return new SheepRenderState();
	}

	@Override
	public Identifier getTextureLocation(SheepRenderState state) {
		return SKIN;
	}
}
