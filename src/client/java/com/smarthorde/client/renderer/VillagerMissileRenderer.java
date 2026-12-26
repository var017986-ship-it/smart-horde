package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.smarthorde.entity.projectile.VillagerMissileEntity;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.npc.VillagerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Renders a LITERAL flying screaming Villager rocket/torpedo pointing head-first
 * straight at its target with a blazing orange-white exhaust jet cone from its feet!
 */
public class VillagerMissileRenderer extends EntityRenderer<VillagerMissileEntity, VillagerMissileRenderer.State> {
	private static final Identifier VILLAGER_TEX = Identifier.withDefaultNamespace("textures/entity/villager/villager.png");
	private final VillagerModel villagerModel;
	private final VillagerRenderState villagerState = new VillagerRenderState();

	public static class State extends EntityRenderState {
		public float yaw;
		public float pitch;
		public float age;
	}

	public VillagerMissileRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.villagerModel = new VillagerModel(context.bakeLayer(ModelLayers.VILLAGER));
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(VillagerMissileEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.yaw = entity.getYRot();
		state.pitch = entity.getXRot();
		state.age = entity.tickCount + partialTick;
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		this.villagerState.ageInTicks = state.age;
		this.villagerState.yRot = 0.0f;
		this.villagerState.xRot = 0.0f;
		this.villagerState.isUnhappy = true;
		this.villagerState.lightCoords = 0x00F000F0;

		poseStack.pushPose();
		poseStack.mulPose(new Matrix4f()
				.rotateY((float) Math.toRadians(180.0f - state.yaw))
				.rotateX((float) Math.toRadians(state.pitch)));

		// Spinning screaming Villager flying horizontally head-first like a missile!
		poseStack.pushPose();
		poseStack.mulPose(new Matrix4f().rotateX((float) Math.toRadians(90.0f)));
		poseStack.translate(0.0f, -0.75f, 0.0f);
		poseStack.scale(-1.05f, -1.05f, 1.05f);
		poseStack.mulPose(new Matrix4f().rotateY(state.age * 0.65f));
		collector.submitModel(
				this.villagerModel,
				this.villagerState,
				poseStack,
				RenderTypes.entityCutout(VILLAGER_TEX),
				0x00F000F0,
				OverlayTexture.NO_OVERLAY,
				0xFFFFC8A0,
				null,
				state.outlineColor
		);
		poseStack.popPose();

		// Blazing rocket thruster plasma cone shooting straight out the Villager's feet!
		final float flameLen = 1.65f + Mth.sin(state.age * 2.1f) * 0.45f;
		collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			emitFlameCone(vc, mat, 0.92f, 0.34f, flameLen, 1.0f, 0.65f, 0.12f, 0.85f);
			emitFlameCone(vc, mat, 0.90f, 0.18f, flameLen * 0.72f, 1.0f, 0.95f, 0.70f, 0.92f);
		});

		poseStack.popPose();
	}

	private static void emitFlameCone(VertexConsumer vc, Matrix4f mat, float zStart, float r0, float len, float r, float g, float b, float a) {
		int sides = 8;
		for (int i = 0; i < sides; i++) {
			float a0 = (float) (i * Math.PI * 2.0 / sides);
			float a1 = (float) ((i + 1) * Math.PI * 2.0 / sides);
			float x0 = Mth.cos(a0) * r0;
			float y0 = Mth.sin(a0) * r0;
			float x1 = Mth.cos(a1) * r0;
			float y1 = Mth.sin(a1) * r0;
			vc.addVertex(mat, x0, y0, zStart).setColor(r, g, b, a);
			vc.addVertex(mat, x1, y1, zStart).setColor(r, g, b, a);
			vc.addVertex(mat, 0.0f, 0.0f, zStart + len).setColor(r, g * 0.5f, 0.0f, 0.0f);
			vc.addVertex(mat, 0.0f, 0.0f, zStart + len).setColor(r, g * 0.5f, 0.0f, 0.0f);
		}
	}
}
