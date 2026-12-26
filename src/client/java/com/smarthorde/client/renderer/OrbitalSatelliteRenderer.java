package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.OrbitalSatelliteModel;
import com.smarthorde.entity.OrbitalSatelliteEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

public class OrbitalSatelliteRenderer extends EntityRenderer<OrbitalSatelliteEntity, OrbitalSatelliteModel.State> {
	private static final Identifier TEXTURE = SmartHordeMod.id("textures/entity/orbital_satellite.png");
	private final OrbitalSatelliteModel model;

	public OrbitalSatelliteRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.model = new OrbitalSatelliteModel(OrbitalSatelliteModel.createBodyLayer().bakeRoot());
	}

	@Override
	protected boolean affectedByCulling(OrbitalSatelliteEntity entity) {
		return false;
	}

	@Override
	public OrbitalSatelliteModel.State createRenderState() {
		return new OrbitalSatelliteModel.State();
	}

	@Override
	public void extractRenderState(OrbitalSatelliteEntity entity, OrbitalSatelliteModel.State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.yRot = entity.getYRot();
		state.launchTicks = entity.getLaunchTicks();
		state.age = entity.tickCount + partialTick;
	}

	@Override
	public void submit(OrbitalSatelliteModel.State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		poseStack.pushPose();
		// Subtle engine vibration shake right before liftoff!
		float shake = (state.launchTicks > 10 && state.launchTicks <= 48) ? 0.08f : 0.0f;
		float sx = shake * Mth.sin(state.age * 3.1f);
		float sz = shake * Mth.cos(state.age * 3.7f);
		poseStack.translate(sx, 0.35f, sz);
		poseStack.mulPose(new Matrix4f().rotateY((float) Math.toRadians(state.yRot)));
		// Flip Y to match standard Minecraft model coords (negative Y = up in model space)
		poseStack.scale(1.45f, -1.45f, 1.45f);
		collector.submitModel(
				this.model,
				state,
				poseStack,
				RenderTypes.entitySolid(TEXTURE),
				0x00F000F0,
				OverlayTexture.NO_OVERLAY,
				-1,
				null,
				state.outlineColor
		);
		poseStack.popPose();

		// Blazing rocket exhaust plume cone underneath during ignition & ascent!
		if (state.launchTicks > 15) {
			float plumeLen = state.launchTicks > 45 ? 6.5f + Mth.sin(state.age * 1.4f) * 1.2f : 2.2f;
			poseStack.pushPose();
			collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vc) -> {
				Matrix4f mat = pose.pose();
				int sides = 8;
				for (int i = 0; i < sides; i++) {
					float a0 = (float) (Math.PI * 2.0 * i / sides);
					float a1 = (float) (Math.PI * 2.0 * (i + 1) / sides);
					float x0 = Mth.cos(a0) * 0.65f, z0 = Mth.sin(a0) * 0.65f;
					float x1 = Mth.cos(a1) * 0.65f, z1 = Mth.sin(a1) * 0.65f;
					vc.addVertex(mat, x0, 0.35f, z0).setColor(1.0f, 0.92f, 0.55f, 0.92f);
					vc.addVertex(mat, x1, 0.35f, z1).setColor(1.0f, 0.92f, 0.55f, 0.92f);
					vc.addVertex(mat, x1 * 0.12f, 0.35f - plumeLen, z1 * 0.12f).setColor(1.0f, 0.25f, 0.05f, 0.0f);
					vc.addVertex(mat, x0 * 0.12f, 0.35f - plumeLen, z0 * 0.12f).setColor(1.0f, 0.25f, 0.05f, 0.0f);
				}
			});
			poseStack.popPose();
		}
	}
}
