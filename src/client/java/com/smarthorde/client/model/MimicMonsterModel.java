package com.smarthorde.client.model;

import com.smarthorde.entity.MimicEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;

/**
 * 3-BLOCK-TALL Nightmare Eldritch Mimic Model (256x256 UV):
 * - Gaunt lower spine + hollow split ribcage with 8 curved protruding ribs & pulsing glowing Heart-Core
 * - Elongated pale cracked skull with 6 asymmetric pinpoint eyes & HUGE unhinged needle-toothed jaw
 * - 2 arching dorsal whip-tentacles overhead + clinging torn Pig/Chicken remains
 * - 6 LONG 3-segment spider-tentacle legs with bony knee spurs spanning ~2.8 blocks wide!
 * - 5-phase choreographed emergence animation with 3 distinct style variations (Spine-Pull, Explosive, Twist-Uncoil)!
 */
public class MimicMonsterModel extends EntityModel<MimicMonsterModel.State> {
	public static class State extends LivingEntityRenderState {
		public float age;
		public int disguise;
		public int stage;
		public int emergeStyle;
		public float transformProgress;
		public int lungeTicks;
		public int entityId;
	}

	private final ModelPart torso;
	private final ModelPart chest;
	private final ModelPart heartCore;
	private final ModelPart neck;
	private final ModelPart head;
	private final ModelPart jaw;
	private final ModelPart pigFlaps;
	private final ModelPart chickenFlaps;
	private final ModelPart dorsalL;
	private final ModelPart dorsalLTip;
	private final ModelPart dorsalR;
	private final ModelPart dorsalRTip;
	private final ModelPart[] leftBase = new ModelPart[3];
	private final ModelPart[] leftMid = new ModelPart[3];
	private final ModelPart[] leftTip = new ModelPart[3];
	private final ModelPart[] rightBase = new ModelPart[3];
	private final ModelPart[] rightMid = new ModelPart[3];
	private final ModelPart[] rightTip = new ModelPart[3];

	public MimicMonsterModel(ModelPart root) {
		super(root);
		this.torso = root.getChild("torso");
		this.chest = this.torso.getChild("chest");
		this.heartCore = this.chest.getChild("heart_core");
		this.neck = this.chest.getChild("neck");
		this.head = this.neck.getChild("head");
		this.jaw = this.head.getChild("jaw");
		this.pigFlaps = this.chest.getChild("pig_flaps");
		this.chickenFlaps = this.chest.getChild("chicken_flaps");
		this.dorsalL = this.chest.getChild("dorsal_l");
		this.dorsalLTip = this.dorsalL.getChild("tip");
		this.dorsalR = this.chest.getChild("dorsal_r");
		this.dorsalRTip = this.dorsalR.getChild("tip");
		for (int i = 0; i < 3; i++) {
			this.leftBase[i] = this.torso.getChild("left_tent_" + i);
			this.leftMid[i] = this.leftBase[i].getChild("mid");
			this.leftTip[i] = this.leftMid[i].getChild("tip");

			this.rightBase[i] = this.torso.getChild("right_tent_" + i);
			this.rightMid[i] = this.rightBase[i].getChild("mid");
			this.rightTip[i] = this.rightMid[i].getChild("tip");
		}
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		// Lower gaunt spine & pelvis (world y = +0.5 -> hips ~ y=+2.5, 21.5px above ground y=24!)
		PartDefinition torso = root.addOrReplaceChild("torso",
				CubeListBuilder.create()
						.texOffs(0, 0).addBox(-4.0f, -3.0f, -3.0f, 8, 9, 6)
						.texOffs(32, 0).addBox(-5.0f, 2.0f, -4.0f, 10, 5, 8)
						.texOffs(72, 0).addBox(-3.0f, -2.5f, -3.8f, 6, 7, 1),
				PartPose.offset(0.0f, 0.5f, 0.0f)
		);

		// Upper split ribcage rising above waist (pivot -3.0 -> world y=-2.5)
		PartDefinition chest = torso.addOrReplaceChild("chest",
				CubeListBuilder.create()
						// Dark back spine wall
						.texOffs(0, 20).addBox(-5.0f, -11.0f, 1.0f, 10, 12, 3)
						// Deep black cavity fill behind heart core
						.texOffs(30, 118).addBox(-4.0f, -10.0f, -1.5f, 8, 10, 3)
						// Wide hunched shoulder bar
						.texOffs(56, 20).addBox(-7.0f, -11.5f, -2.0f, 14, 3, 5)
						// Side cavity frame pillars
						.texOffs(100, 20).addBox(-6.0f, -9.0f, -2.5f, 2, 9, 5)
						.texOffs(100, 20).addBox(4.0f, -9.0f, -2.5f, 2, 9, 5)
						// 4 pairs of jagged protruding curved bone ribs!
						.texOffs(32, 20).addBox(-5.8f, -8.5f, -4.2f, 4, 1, 5)
						.texOffs(32, 20).addBox(1.8f, -8.5f, -4.2f, 4, 1, 5)
						.texOffs(32, 20).addBox(-6.2f, -6.2f, -4.4f, 4, 1, 5)
						.texOffs(32, 20).addBox(2.2f, -6.2f, -4.4f, 4, 1, 5)
						.texOffs(32, 20).addBox(-5.6f, -3.9f, -4.2f, 4, 1, 5)
						.texOffs(32, 20).addBox(1.6f, -3.9f, -4.2f, 4, 1, 5)
						.texOffs(32, 20).addBox(-5.0f, -1.6f, -3.8f, 4, 1, 5)
						.texOffs(32, 20).addBox(1.0f, -1.6f, -3.8f, 4, 1, 5)
						// Jagged dorsal spine spikes
						.texOffs(120, 20).addBox(-1.0f, -11.0f, 3.0f, 2, 2, 4)
						.texOffs(120, 20).addBox(-1.0f, -7.2f, 3.0f, 2, 2, 4)
						.texOffs(120, 20).addBox(-1.0f, -3.4f, 3.0f, 2, 2, 4),
				PartPose.offset(0.0f, -3.0f, 0.0f)
		);

		// Glowing pulsing crimson heart core suspended inside hollow ribcage!
		chest.addOrReplaceChild("heart_core",
				CubeListBuilder.create().texOffs(140, 20).addBox(-2.0f, -2.5f, -2.0f, 4, 5, 4),
				PartPose.offset(0.0f, -5.2f, -2.0f)
		);

		// Clinging torn Pig hide + snout scrap
		chest.addOrReplaceChild("pig_flaps",
				CubeListBuilder.create()
						.texOffs(0, 64).addBox(-8.2f, -10.0f, -2.5f, 2, 8, 9)
						.texOffs(0, 64).addBox(6.2f, -9.0f, -2.0f, 2, 8, 9)
						.texOffs(26, 64).addBox(5.5f, -11.5f, -4.5f, 4, 3, 2),
				PartPose.ZERO
		);

		// Clinging torn blood-matted Chicken wings + red comb scrap
		chest.addOrReplaceChild("chicken_flaps",
				CubeListBuilder.create()
						.texOffs(44, 64).addBox(-7.8f, -10.0f, -2.0f, 2, 7, 8)
						.texOffs(44, 64).addBox(5.8f, -9.5f, -1.5f, 2, 7, 8)
						.texOffs(68, 64).addBox(-5.0f, -14.0f, -1.5f, 2, 3, 4),
				PartPose.ZERO
		);

		// 2 Arching Dorsal Whip-Tentacles rising above the shoulders!
		PartDefinition dL = chest.addOrReplaceChild("dorsal_l",
				CubeListBuilder.create().texOffs(0, 118).addBox(-1.0f, -11.0f, -1.0f, 2, 11, 2),
				PartPose.offset(4.8f, -10.5f, 1.8f)
		);
		dL.addOrReplaceChild("tip",
				CubeListBuilder.create().texOffs(14, 118).addBox(-1.0f, -12.0f, -1.0f, 2, 12, 2),
				PartPose.offset(0.0f, -10.5f, 0.0f)
		);
		PartDefinition dR = chest.addOrReplaceChild("dorsal_r",
				CubeListBuilder.create().texOffs(0, 118).addBox(-1.0f, -11.0f, -1.0f, 2, 11, 2),
				PartPose.offset(-4.8f, -10.5f, 1.8f)
		);
		dR.addOrReplaceChild("tip",
				CubeListBuilder.create().texOffs(14, 118).addBox(-1.0f, -12.0f, -1.0f, 2, 12, 2),
				PartPose.offset(0.0f, -10.5f, 0.0f)
		);

		// Elongated sinewy neck (pivot -10.5 on chest -> world y=-13.0)
		PartDefinition neck = chest.addOrReplaceChild("neck",
				CubeListBuilder.create().texOffs(0, 42).addBox(-2.5f, -7.0f, -2.5f, 5, 8, 5),
				PartPose.offset(0.0f, -10.5f, -0.8f)
		);

		// Pale elongated cracked skull (pivot -5.5 on neck -> world y=-18.5; crown top ~ y=-25.5..26 -> ~3.05 blocks tall!)
		PartDefinition head = neck.addOrReplaceChild("head",
				CubeListBuilder.create()
						.texOffs(24, 42).addBox(-4.0f, -7.0f, -5.0f, 8, 8, 8)
						.texOffs(60, 42).addBox(-3.0f, -10.0f, -4.0f, 6, 3, 7)
						.texOffs(120, 42).addBox(-3.5f, 0.8f, -5.1f, 7, 2, 1),
				PartPose.offset(0.0f, -5.5f, -1.5f)
		);

		// Huge hinged lower mandible with upward needle teeth!
		head.addOrReplaceChild("jaw",
				CubeListBuilder.create()
						.texOffs(90, 42).addBox(-3.5f, -0.5f, -5.0f, 7, 5, 6)
						.texOffs(140, 42).addBox(-3.0f, -2.0f, -4.9f, 6, 2, 1),
				PartPose.offset(0.0f, 0.8f, 0.5f)
		);

		// 6 LONG 3-Segment Razor-Spindly Spider-Tentacle Legs with knee spurs!
		float[] zOffsets = {-3.5f, 0.5f, 4.2f};
		for (int i = 0; i < 3; i++) {
			PartDefinition lb = torso.addOrReplaceChild("left_tent_" + i,
					CubeListBuilder.create().texOffs(0, 90).addBox(0.0f, -1.5f, -1.5f, 12, 3, 3),
					PartPose.offset(4.2f, 2.0f, zOffsets[i])
			);
			PartDefinition lm = lb.addOrReplaceChild("mid",
					CubeListBuilder.create()
							.texOffs(36, 90).addBox(0.0f, -1.0f, -1.0f, 15, 2, 2)
							.texOffs(90, 90).addBox(-1.0f, -4.0f, -1.0f, 2, 4, 2),
					PartPose.offset(11.4f, 0.0f, 0.0f)
			);
			lm.addOrReplaceChild("tip",
					CubeListBuilder.create().texOffs(76, 90).addBox(-1.0f, 0.0f, -1.0f, 2, 18, 2),
					PartPose.offset(14.0f, 0.0f, 0.0f)
			);

			PartDefinition rb = torso.addOrReplaceChild("right_tent_" + i,
					CubeListBuilder.create().texOffs(0, 90).addBox(-12.0f, -1.5f, -1.5f, 12, 3, 3),
					PartPose.offset(-4.2f, 2.0f, zOffsets[i])
			);
			PartDefinition rm = rb.addOrReplaceChild("mid",
					CubeListBuilder.create()
							.texOffs(36, 90).addBox(-15.0f, -1.0f, -1.0f, 15, 2, 2)
							.texOffs(90, 90).addBox(-1.0f, -4.0f, -1.0f, 2, 4, 2),
					PartPose.offset(-11.4f, 0.0f, 0.0f)
			);
			rm.addOrReplaceChild("tip",
					CubeListBuilder.create().texOffs(76, 90).addBox(-1.0f, 0.0f, -1.0f, 2, 18, 2),
					PartPose.offset(-14.0f, 0.0f, 0.0f)
			);
		}

		return LayerDefinition.create(mesh, 256, 256);
	}

	private static float easeOutBack(float x) {
		float c1 = 1.70158f;
		float c3 = c1 + 1.0f;
		return 1.0f + c3 * (float) Math.pow(x - 1.0f, 3) + c1 * (float) Math.pow(x - 1.0f, 2);
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		this.pigFlaps.visible = (state.disguise == MimicEntity.DISGUISE_PIG);
		this.chickenFlaps.visible = (state.disguise == MimicEntity.DISGUISE_CHICKEN);

		float age = state.age;
		boolean transforming = (state.stage == MimicEntity.STAGE_TRANSFORMING);
		float p = transforming ? state.transformProgress : 1.0f;
		int style = state.emergeStyle;

		// Pulsing chest heart-core speed increases violently during transformation/lunge!
		float beatFreq = transforming ? 0.65f : (state.lungeTicks > 0 ? 0.55f : 0.22f);
		float pulse = 1.0f + Math.max(0.0f, Mth.sin(age * beatFreq)) * (transforming ? 0.34f : 0.20f);
		this.heartCore.xScale = pulse;
		this.heartCore.yScale = pulse;
		this.heartCore.zScale = pulse;

		// Uncanny jerky head-twitch (classic analog/psychological horror!)
		float twitchPhase = (age * 0.13f + state.entityId * 1.7f);
		float jitter = Math.pow(Math.max(0.0f, Mth.sin(twitchPhase) * Mth.sin(twitchPhase * 3.7f)), 4.0) > 0.45
				? Mth.sin(age * 4.5f) * 0.36f
				: 0.0f;

		if (transforming) {
			// 5-PHASE CHOREOGRAPHED NIGHTMARE EMERGENCE (0..1 over 4.5s = 90 ticks!)
			float tentOut = Mth.clamp((p - 0.14f) / 0.24f, 0.0f, 1.0f);
			float tentPunch = easeOutBack(tentOut);
			float climbP = Mth.clamp((p - 0.34f) / 0.34f, 0.0f, 1.0f);
			// Double-heave agonizing pull-up curve for Spine-Pull style!
			float riseEase;
			if (style == MimicEntity.STYLE_EXPLOSIVE) {
				riseEase = easeOutBack(Mth.clamp((p - 0.18f) / 0.28f, 0.0f, 1.0f));
			} else if (style == MimicEntity.STYLE_TWIST_UNCOIL) {
				riseEase = climbP * climbP * (3.0f - 2.0f * climbP);
			} else {
				// Spine-pull: heave -> slip back slightly -> yank straight up!
				riseEase = climbP < 0.45f
						? (climbP / 0.45f) * 0.42f
						: (climbP < 0.58f ? 0.42f - ((climbP - 0.45f) / 0.13f) * 0.08f
						: 0.34f + ((climbP - 0.58f) / 0.42f) * 0.66f);
			}

			float screamP = Mth.clamp((p - 0.66f) / 0.20f, 0.0f, 1.0f);
			float screamBell = Mth.sin(screamP * (float) Math.PI);
			float settleP = Mth.clamp((p - 0.86f) / 0.14f, 0.0f, 1.0f);

			// Torso rises from deep inside carcass (y=22) up to full 3-block height (y=0.5), then arches & slams down!
			this.torso.y = Mth.lerp(riseEase, 22.0f, 0.5f) - screamBell * 2.2f + Mth.sin(settleP * (float) Math.PI) * 2.4f;
			this.torso.yRot = (style == MimicEntity.STYLE_TWIST_UNCOIL)
					? (1.0f - Mth.clamp(climbP * 1.15f, 0.0f, 1.0f)) * (float) Math.PI * 1.6f
					: 0.0f;
			this.torso.xRot = Mth.lerp(riseEase, 0.45f, 0.06f) - screamBell * 0.32f + settleP * 0.14f;
			this.torso.zRot = Mth.sin(age * 2.2f) * (1.0f - settleP) * 0.12f;

			// Chest heaves backward during towering roar!
			this.chest.xRot = Mth.lerp(riseEase, 0.65f, 0.12f) - screamBell * 0.42f + Mth.sin(age * 2.8f) * 0.06f;
			this.neck.xRot = Mth.lerp(riseEase, 0.55f, 0.14f) - screamBell * 0.28f;

			// Head dangles limp & dead until p=0.60 -> violently SNAPS upward toward player!
			float headSnap = Mth.clamp((p - 0.56f) / 0.14f, 0.0f, 1.0f);
			this.head.yRot = state.yRot * Mth.DEG_TO_RAD * headSnap + Mth.sin(age * 3.1f) * (1.0f - headSnap) * 0.28f;
			this.head.xRot = Mth.lerp(headSnap, 0.72f, -0.22f * screamBell + 0.08f);
			this.head.zRot = Mth.lerp(headSnap, 0.42f, Mth.sin(age * 3.9f) * 0.22f * screamBell + 0.18f * (1.0f - settleP));

			// HUGE UNHINGED LOWER JAW rips wide open during the Phase-4 shriek!
			this.jaw.xRot = 0.08f + screamBell * 0.98f + (p > 0.45f ? 0.16f : 0.0f);

			// Dorsal whip-tentacles curl high overhead violently!
			float whipUnfurl = Mth.clamp((p - 0.26f) / 0.38f, 0.0f, 1.0f);
			this.dorsalL.xRot = Mth.lerp(whipUnfurl, 1.2f, -0.35f - screamBell * 0.45f) + Mth.sin(age * 0.9f) * 0.16f;
			this.dorsalL.zRot = Mth.lerp(whipUnfurl, -0.5f, 0.48f + screamBell * 0.35f);
			this.dorsalLTip.xRot = Mth.lerp(whipUnfurl, 0.9f, -0.45f) + Mth.cos(age * 1.1f) * 0.25f;

			this.dorsalR.xRot = Mth.lerp(whipUnfurl, 1.2f, -0.35f - screamBell * 0.45f) + Mth.cos(age * 0.95f) * 0.16f;
			this.dorsalR.zRot = Mth.lerp(whipUnfurl, 0.5f, -0.48f - screamBell * 0.35f);
			this.dorsalRTip.xRot = Mth.lerp(whipUnfurl, 0.9f, -0.45f) + Mth.sin(age * 1.15f) * 0.25f;

			// 6 Spider-tentacles punch sideways out of the animal & brace to lift the 3-block body!
			float[] baseSpreadY = {0.62f, 0.0f, -0.62f};
			for (int i = 0; i < 3; i++) {
				// Twist style opens legs sequentially like a blooming nightmare flower!
				float delay = (style == MimicEntity.STYLE_TWIST_UNCOIL) ? i * 0.06f : 0.0f;
				float legOut = Mth.clamp(tentPunch - delay, 0.0f, 1.15f);
				float rearUp = (i == 0) ? screamBell : 0.0f; // Front pair rears high overhead during scream!

				float arch = Mth.lerp(Mth.clamp(legOut, 0.0f, 1.0f), -1.35f, -0.52f) - rearUp * 0.78f;
				float knee = Mth.lerp(Mth.clamp(legOut, 0.0f, 1.0f), 2.15f, 1.44f) - rearUp * 0.85f;
				float tipNet = Mth.lerp(Mth.clamp(legOut, 0.0f, 1.0f), 0.75f, 0.0f) - rearUp * 0.45f;
				float shiver = Mth.sin(age * 2.4f + i * 2.0f) * (0.06f + 0.08f * screamBell);

				this.leftBase[i].yRot = baseSpreadY[i] + rearUp * 0.45f;
				this.leftBase[i].zRot = arch + shiver;
				this.leftMid[i].zRot = knee - shiver * 0.5f;
				this.leftTip[i].zRot = -(arch + knee) + tipNet;

				this.rightBase[i].yRot = -baseSpreadY[i] - rearUp * 0.45f;
				this.rightBase[i].zRot = -arch - shiver;
				this.rightMid[i].zRot = -knee + shiver * 0.5f;
				this.rightTip[i].zRot = (arch + knee) - tipNet;
			}
			return;
		}

		// STAGE_MONSTER: Towering 3-block hunting stalker stance + procedural tripod spider-scuttling!
		float walkPos = state.walkAnimationPos;
		float walkSpd = state.walkAnimationSpeed;
		float bob = Mth.sin(walkPos * 1.15f) * 1.3f * walkSpd + Mth.sin(age * 0.14f) * 0.55f;
		float lunge = state.lungeTicks > 0 ? 1.0f : 0.0f;

		this.torso.y = 0.5f + bob - lunge * 1.6f;
		this.torso.yRot = 0.0f;
		this.torso.xRot = 0.10f * walkSpd + lunge * 0.32f;
		this.torso.zRot = Mth.sin(walkPos * 0.6f) * 0.05f * walkSpd;

		this.chest.xRot = 0.16f + Mth.sin(age * 0.16f) * 0.05f + lunge * 0.18f;
		this.neck.xRot = 0.18f - lunge * 0.15f;

		this.head.yRot = state.yRot * Mth.DEG_TO_RAD;
		this.head.xRot = state.xRot * Mth.DEG_TO_RAD - 0.12f * lunge;
		this.head.zRot = 0.11f * Mth.sin(age * 0.18f) + jitter;

		// Jaw snaps subtly while stalking & drops wide open when lunging!
		this.jaw.xRot = 0.18f + Math.max(0.0f, Mth.sin(age * 0.25f)) * 0.12f + lunge * 0.85f;

		// Dorsal whips writhe menacingly overhead
		this.dorsalL.xRot = -0.25f + Mth.sin(age * 0.22f) * 0.22f - lunge * 0.35f;
		this.dorsalL.zRot = 0.42f + Mth.cos(age * 0.19f) * 0.15f;
		this.dorsalLTip.xRot = -0.35f + Mth.sin(age * 0.34f + 1.0f) * 0.32f;

		this.dorsalR.xRot = -0.25f + Mth.cos(age * 0.23f) * 0.22f - lunge * 0.35f;
		this.dorsalR.zRot = -0.42f - Mth.sin(age * 0.19f) * 0.15f;
		this.dorsalRTip.xRot = -0.35f + Mth.cos(age * 0.33f + 0.8f) * 0.32f;

		float[] baseSpreadY = {0.62f, 0.0f, -0.62f};
		float[] phaseOffset = {0.0f, (float) Math.PI, 0.55f};
		for (int i = 0; i < 3; i++) {
			float strideL = Mth.sin(walkPos * 1.1f + phaseOffset[i]) * walkSpd;
			float liftL = Math.max(0.0f, Mth.cos(walkPos * 1.1f + phaseOffset[i])) * walkSpd;
			float strideR = Mth.sin(walkPos * 1.1f + phaseOffset[i] + (float) Math.PI) * walkSpd;
			float liftR = Math.max(0.0f, Mth.cos(walkPos * 1.1f + phaseOffset[i] + (float) Math.PI)) * walkSpd;

			float wriggleL = Mth.sin(age * 0.22f + i * 2.1f) * 0.06f;
			float wriggleR = Mth.cos(age * 0.20f + i * 1.9f) * 0.06f;

			float archL = -0.52f - liftL * 0.38f + wriggleL;
			float kneeL = 1.44f + liftL * 0.18f - wriggleL * 0.4f;
			this.leftBase[i].yRot = baseSpreadY[i] + strideL * 0.38f;
			this.leftBase[i].zRot = archL;
			this.leftMid[i].zRot = kneeL;
			this.leftTip[i].zRot = -(archL + kneeL) + Mth.sin(age * 0.3f + i) * 0.08f;

			float archR = -0.52f - liftR * 0.38f + wriggleR;
			float kneeR = 1.44f + liftR * 0.18f - wriggleR * 0.4f;
			this.rightBase[i].yRot = -baseSpreadY[i] - strideR * 0.38f;
			this.rightBase[i].zRot = -archR;
			this.rightMid[i].zRot = -kneeR;
			this.rightTip[i].zRot = (archR + kneeR) - Mth.cos(age * 0.3f + i) * 0.08f;

			if (i == 0 && state.lungeTicks > 0) {
				this.leftBase[0].yRot = 1.05f;
				this.leftBase[0].zRot = -1.10f;
				this.leftMid[0].zRot = 0.25f;
				this.leftTip[0].zRot = 0.35f;

				this.rightBase[0].yRot = -1.05f;
				this.rightBase[0].zRot = 1.10f;
				this.rightMid[0].zRot = -0.25f;
				this.rightTip[0].zRot = -0.35f;
			}
		}
	}
}