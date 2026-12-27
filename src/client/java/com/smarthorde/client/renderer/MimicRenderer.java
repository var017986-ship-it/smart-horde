package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.model.MimicMonsterModel;
import com.smarthorde.entity.MimicEntity;
import net.minecraft.client.model.animal.chicken.AdultChickenModel;
import net.minecraft.client.model.animal.pig.PigModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.ChickenRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Dual-Form Surprise Horror Renderer for MimicEntity:
 * - STAGE_DISGUISED (0): renders 100% vanilla Pig or Chicken model + vanilla texture!
 * - STAGE_TRANSFORMING (1): animal violently shakes, swells & flashes red as the
 *   6-tentacled crimson Mimic monster bursts UP and OUT of the carcass!
 * - STAGE_MONSTER (2): renders the full 6-tentacle crawler with glowing hollow eyes!
 */
public class MimicRenderer extends MobRenderer<MimicEntity, MimicMonsterModel.State, MimicMonsterModel> {
	private static final Identifier MONSTER_TEX = SmartHordeMod.id("textures/entity/mimic_monster.png");
	private static final Identifier MONSTER_EYES = SmartHordeMod.id("textures/entity/mimic_monster_eyes.png");
	private static final Identifier VANILLA_PIG = Identifier.withDefaultNamespace("textures/entity/pig/pig_temperate.png");
	private static final Identifier VANILLA_CHICKEN = Identifier.withDefaultNamespace("textures/entity/chicken/chicken_temperate.png");

	private final PigModel pigModel;
	private final AdultChickenModel chickenModel;
	private final LivingEntityRenderState pigState = new LivingEntityRenderState();
	private final ChickenRenderState chickenState = new ChickenRenderState();

	public MimicRenderer(EntityRendererProvider.Context context) {
		super(context, new MimicMonsterModel(MimicMonsterModel.createBodyLayer().bakeRoot()), 0.7f);
		this.pigModel = new PigModel(context.bakeLayer(ModelLayers.PIG));
		this.chickenModel = new AdultChickenModel(context.bakeLayer(ModelLayers.CHICKEN));
		this.addLayer(new RenderLayer<>(this) {
			@Override
			public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight,
							   MimicMonsterModel.State state, float yRot, float xRot) {
				if (state.stage == MimicEntity.STAGE_DISGUISED) return;
				if (state.stage == MimicEntity.STAGE_TRANSFORMING && state.transformProgress < 0.2f) return;
				collector.order(1).submitModel(
						this.getParentModel(),
						state,
						poseStack,
						RenderTypes.eyes(MONSTER_EYES),
						0x00F000F0,
						OverlayTexture.NO_OVERLAY,
						state.outlineColor
				);
			}
		});
	}

	@Override
	protected float getShadowRadius(MimicMonsterModel.State state) {
		if (state.stage == MimicEntity.STAGE_DISGUISED) {
			return state.disguise == MimicEntity.DISGUISE_CHICKEN ? 0.35f : 0.65f;
		}
		return 0.95f;
	}

	@Override
	public MimicMonsterModel.State createRenderState() {
		return new MimicMonsterModel.State();
	}

	@Override
	public void extractRenderState(MimicEntity entity, MimicMonsterModel.State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.age = entity.tickCount + partialTick;
		state.disguise = entity.getDisguise();
		state.stage = entity.getStage();
		state.transformProgress = Mth.clamp((entity.getTransformTicks() + partialTick) / MimicEntity.TRANSFORM_DURATION, 0.0f, 1.0f);
		state.lungeTicks = entity.getLungeTicks();
	}

	@Override
	public Identifier getTextureLocation(MimicMonsterModel.State state) {
		return MONSTER_TEX;
	}

	@Override
	public void submit(MimicMonsterModel.State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		// 1. Disguised or splitting animal carcass shell
		if (state.stage == MimicEntity.STAGE_DISGUISED
				|| (state.stage == MimicEntity.STAGE_TRANSFORMING && state.transformProgress < 0.85f)) {
			float swell = 1.0f;
			float shakeX = 0.0f;
			float shakeZ = 0.0f;
			int overlay = OverlayTexture.NO_OVERLAY;
			if (state.stage == MimicEntity.STAGE_TRANSFORMING) {
				float p = state.transformProgress;
				swell = p < 0.62f ? (1.0f + p * 0.62f) : Math.max(0.05f, 1.38f * (1.0f - (p - 0.62f) / 0.23f));
				float amp = 0.06f + p * 0.14f;
				shakeX = Mth.sin(state.age * 3.1f) * amp;
				shakeZ = Mth.cos(state.age * 2.7f) * amp;
				boolean flash = ((int) (state.age * 0.7f)) % 2 == 0;
				overlay = OverlayTexture.pack(0, flash);
			}

			poseStack.pushPose();
			poseStack.translate(shakeX, 0.0f, shakeZ);
			poseStack.mulPose(new Matrix4f().rotateY((float) Math.toRadians(180.0f - state.bodyRot)));
			poseStack.scale(-1.0f, -1.0f, 1.0f);
			if (swell != 1.0f) {
				poseStack.scale(swell, swell, swell);
			}
			poseStack.translate(0.0f, -1.501f, 0.0f);

			if (state.disguise == MimicEntity.DISGUISE_CHICKEN) {
				this.chickenState.yRot = state.yRot;
				this.chickenState.xRot = state.xRot;
				this.chickenState.walkAnimationPos = state.walkAnimationPos;
				this.chickenState.walkAnimationSpeed = state.walkAnimationSpeed;
				this.chickenState.flap = state.stage == MimicEntity.STAGE_TRANSFORMING ? 1.5f + Mth.sin(state.age * 2.2f) : 0.0f;
				this.chickenState.flapSpeed = state.stage == MimicEntity.STAGE_TRANSFORMING ? 1.0f : 0.0f;
				this.chickenModel.setupAnim(this.chickenState);
				collector.submitModel(this.chickenModel, this.chickenState, poseStack,
						RenderTypes.entityCutout(VANILLA_CHICKEN), state.lightCoords, overlay, state.outlineColor);
			} else {
				this.pigState.yRot = state.yRot;
				this.pigState.xRot = state.xRot;
				this.pigState.walkAnimationPos = state.walkAnimationPos;
				this.pigState.walkAnimationSpeed = state.walkAnimationSpeed;
				this.pigModel.setupAnim(this.pigState);
				collector.submitModel(this.pigModel, this.pigState, poseStack,
						RenderTypes.entityCutout(VANILLA_PIG), state.lightCoords, overlay, state.outlineColor);
			}
			poseStack.popPose();
		}

		// 2. Grotesque 6-tentacled Mimic erupting out & scuttling!
		if (state.stage == MimicEntity.STAGE_MONSTER
				|| (state.stage == MimicEntity.STAGE_TRANSFORMING && state.transformProgress > 0.08f)) {
			poseStack.pushPose();
			if (state.stage == MimicEntity.STAGE_TRANSFORMING) {
				float emerge = Mth.clamp((state.transformProgress - 0.08f) / 0.85f, 0.0f, 1.0f);
				float sc = Mth.lerp(emerge, 0.25f, 1.0f);
				poseStack.scale(sc, sc, sc);
			}
			super.submit(state, poseStack, collector, camera);
			poseStack.popPose();
		}
	}
}
