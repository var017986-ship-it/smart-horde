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
 * Dual-Form Surprise Nightmare Renderer for the 3-Block Mimic:
 * - STAGE_DISGUISED (0): 100% authentic vanilla Pig or Chicken!
 * - STAGE_TRANSFORMING (1): 5-phase sequence — animal freezes & pulses with dread heartbeat,
 *   violently swells/twists/flashes red as the towering 3-block 6-tentacle monster rips up out of it!
 * - STAGE_MONSTER (2): full 3-block skeleton-crimson spider-horror with glowing pinpoint eyes,
 *   gleaming needle teeth, and pulsing crimson heart-core visible even in Darkness!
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
		super(context, new MimicMonsterModel(MimicMonsterModel.createBodyLayer().bakeRoot()), 0.9f);
		this.pigModel = new PigModel(context.bakeLayer(ModelLayers.PIG));
		this.chickenModel = new AdultChickenModel(context.bakeLayer(ModelLayers.CHICKEN));
		this.addLayer(new RenderLayer<>(this) {
			@Override
			public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight,
							   MimicMonsterModel.State state, float yRot, float xRot) {
				if (state.stage == MimicEntity.STAGE_DISGUISED) return;
				if (state.stage == MimicEntity.STAGE_TRANSFORMING && state.transformProgress < 0.24f) return;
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
		return 1.25f;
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
		state.emergeStyle = entity.getEmergeStyle();
		state.transformProgress = Mth.clamp((entity.getTransformTicks() + partialTick) / MimicEntity.TRANSFORM_DURATION, 0.0f, 1.0f);
		state.lungeTicks = entity.getLungeTicks();
		state.entityId = entity.getId();
	}

	@Override
	public Identifier getTextureLocation(MimicMonsterModel.State state) {
		return MONSTER_TEX;
	}

	@Override
	public void submit(MimicMonsterModel.State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		float p = state.transformProgress;

		// 1. Innocent disguise OR violently swelling/twisting/collapsing animal carcass!
		if (state.stage == MimicEntity.STAGE_DISGUISED
				|| (state.stage == MimicEntity.STAGE_TRANSFORMING && p < 0.72f)) {
			float sx = 1.0f, sy = 1.0f, sz = 1.0f;
			float shakeX = 0.0f, shakeZ = 0.0f, tiltZ = 0.0f;
			int overlay = OverlayTexture.NO_OVERLAY;

			if (state.stage == MimicEntity.STAGE_TRANSFORMING) {
				if (p < 0.19f) {
					// Phase 1: terrifying rapid heartbeat throb!
					float beat = Math.max(0.0f, Mth.sin(p * 48.0f));
					float s = 1.0f + beat * 0.22f;
					sx = s; sy = 1.0f + beat * 0.14f; sz = s;
					shakeX = Mth.sin(state.age * 3.8f) * 0.06f;
					shakeZ = Mth.cos(state.age * 3.4f) * 0.06f;
					overlay = OverlayTexture.pack(0, beat > 0.65f);
				} else if (p < 0.50f) {
					// Phase 2: carcass violently bloats & splits wide as legs punch through!
					float b = (p - 0.19f) / 0.31f;
					sx = 1.0f + b * 0.58f;
					sy = 1.0f + Mth.sin(b * (float) Math.PI) * 0.36f;
					sz = 1.0f + b * 0.45f;
					float amp = 0.09f + b * 0.14f;
					shakeX = Mth.sin(state.age * 3.5f) * amp;
					shakeZ = Mth.cos(state.age * 3.1f) * amp;
					tiltZ = Mth.sin(state.age * 2.4f) * 0.25f;
					overlay = OverlayTexture.pack(0, ((int) (state.age * 0.85f)) % 2 == 0);
				} else {
					// Phase 3: husk deflates & gets crushed beneath the rising 3-block horror!
					float d = (p - 0.50f) / 0.22f;
					sx = Math.max(0.05f, 1.58f * (1.0f - d * 0.72f));
					sy = Math.max(0.05f, 1.0f * (1.0f - d * 0.92f));
					sz = Math.max(0.05f, 1.45f * (1.0f - d * 0.72f));
					overlay = OverlayTexture.pack(0, true);
				}
			}

			poseStack.pushPose();
			poseStack.translate(shakeX, 0.0f, shakeZ);
			poseStack.mulPose(new Matrix4f().rotateY((float) Math.toRadians(180.0f - state.bodyRot)));
			if (tiltZ != 0.0f) {
				poseStack.mulPose(new Matrix4f().rotateZ(tiltZ));
			}
			poseStack.scale(-sx, -sy, sz);
			poseStack.translate(0.0f, -1.501f, 0.0f);

			if (state.disguise == MimicEntity.DISGUISE_CHICKEN) {
				this.chickenState.yRot = state.yRot;
				this.chickenState.xRot = state.xRot;
				this.chickenState.walkAnimationPos = state.walkAnimationPos;
				this.chickenState.walkAnimationSpeed = state.walkAnimationSpeed;
				this.chickenState.flap = state.stage == MimicEntity.STAGE_TRANSFORMING ? 2.2f + Mth.sin(state.age * 2.8f) : 0.0f;
				this.chickenState.flapSpeed = state.stage == MimicEntity.STAGE_TRANSFORMING ? 1.5f : 0.0f;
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

		// 2. Towering 3-Block Nightmare Mimic erupting out & stalking!
		if (state.stage == MimicEntity.STAGE_MONSTER
				|| (state.stage == MimicEntity.STAGE_TRANSFORMING && p > 0.14f)) {
			poseStack.pushPose();
			if (state.stage == MimicEntity.STAGE_TRANSFORMING) {
				float emerge = Mth.clamp((p - 0.14f) / 0.54f, 0.0f, 1.0f);
				float sc = Mth.lerp(emerge, 0.30f, 1.0f);
				poseStack.scale(sc, sc, sc);
			}
			super.submit(state, poseStack, collector, camera);
			poseStack.popPose();
		}
	}
}