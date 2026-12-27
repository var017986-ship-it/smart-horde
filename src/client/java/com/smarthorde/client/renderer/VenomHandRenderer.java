package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.VenomHandEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Renders the COLOSSAL 3D Black Venom Grab Hand:
 *   - 10-link undulating S-curved muscular arm (entityCutout + scrolling energySwirl + 3 glowing cyan veins!)
 *   - Giant sculpted palm, jagged wrist fins, dorsal knuckle spikes, and 5 articulated 3-joint clawed fingers!
 *   - Crisp razor bone-claw tips anchored directly onto every animated distal finger joint!
 *   - Dynamic 3D black-cyan whip ribbon during SPIN_THROW and expanding shockwave rings on SLAM/THROW!
 *   - First-person aware shoulder origin so it explodes cleanly from the bottom-right instead of blocking eyes!
 */
public class VenomHandRenderer extends EntityRenderer<VenomHandEntity, VenomHandRenderer.State> {
	private static final Identifier TEX_BLACK = SmartHordeMod.id("textures/entity/symbiote_black.png");
	private static final Identifier SWIRL_BLACK = SmartHordeMod.id("textures/entity/symbiote_swirl_black.png");
	private static final int FULL_BRIGHT = 0x00F000F0;

	private final ModelPart armSeg;
	private final ModelPart wristAndPalm;
	private final ModelPart prox;
	private final ModelPart mid;
	private final ModelPart dist;
	private final ModelPart thumbProx;
	private final ModelPart thumbMid;
	private final ModelPart thumbDist;

	public static class State extends EntityRenderState {
		public boolean valid = false;
		public int mode = VenomHandEntity.MODE_CRUSH;
		public int phase = VenomHandEntity.PHASE_REACH;
		public boolean dry = false;
		public float age = 0.0f;
		public float pulseAge = -1.0f;
		public float scale = 1.0f;
		public float baseAngle = 0.0f;
		public Vec3 shoulderRel = Vec3.ZERO;
		public Vec3 wristRel = Vec3.ZERO;
		public Vec3 handFwd = new Vec3(0.0, 0.0, 1.0);
		public Vec3 handUpHint = new Vec3(0.0, 1.0, 0.0);
		public Vec3 casterRel = Vec3.ZERO;
		public Vec3 impactRel = Vec3.ZERO;
		public Vec3 aimDir = new Vec3(0.0, 0.0, 1.0);
		public float curl = 0.0f;
		public float pulseFlash = 0.0f;
		public float splayBonus = 0.0f;
	}

	public VenomHandRenderer(EntityRendererProvider.Context ctx) {
		super(ctx);

		// Reusable muscular arm segment (pure dark-blue veined muscle region at texOffs(60, 24))
		MeshDefinition armMesh = new MeshDefinition();
		armMesh.getRoot().addOrReplaceChild("seg",
				CubeListBuilder.create().texOffs(60, 24).addBox(-2.5f, -2.5f, -8.0f, 5, 5, 16),
				PartPose.ZERO);
		this.armSeg = LayerDefinition.create(armMesh, 256, 256).bakeRoot().getChild("seg");

		// Sculpted palm + wrist cuff + 4 flaring forearm razor-fins + 4 knuckle armor spikes!
		MeshDefinition palmMesh = new MeshDefinition();
		PartDefinition pr = palmMesh.getRoot();
		PartDefinition p = pr.addOrReplaceChild("palm",
				CubeListBuilder.create()
						// Main thick muscled palm (13 wide, 5 tall, 10 deep -> 0.81 x 0.31 x 0.625 blks base)
						.texOffs(60, 24).addBox(-6.5f, -2.5f, 0.0f, 13, 5, 10)
						// Muscular dorsal back-plate bulge
						.texOffs(60, 24).addBox(-5.2f, -3.9f, 1.0f, 10.4f, 2.0f, 8.2f)
						// Heavy wrist cuff
						.texOffs(60, 24).addBox(-4.8f, -3.0f, -4.5f, 9.6f, 6.0f, 5.0f)
						// 4 dorsal knuckle spikes
						.texOffs(32, 52).addBox(-5.5f, -5.0f, 7.6f, 2.0f, 3.2f, 2.8f)
						.texOffs(32, 52).addBox(-2.2f, -5.4f, 8.0f, 2.0f, 3.5f, 2.8f)
						.texOffs(32, 52).addBox(1.1f, -5.2f, 8.0f, 2.0f, 3.4f, 2.8f)
						.texOffs(32, 52).addBox(4.0f, -4.8f, 7.6f, 2.0f, 3.0f, 2.6f),
				PartPose.ZERO);
		// 4 jagged wrist razor-fins flaring back along the forearm
		p.addOrReplaceChild("fin_l",
				CubeListBuilder.create().texOffs(0, 52).addBox(-1.4f, -1.5f, -9.5f, 2.4f, 3.0f, 8.0f),
				PartPose.offsetAndRotation(-5.2f, -0.5f, -1.0f, -0.18f, 0.34f, 0.0f));
		p.addOrReplaceChild("fin_r",
				CubeListBuilder.create().texOffs(0, 52).addBox(-1.0f, -1.5f, -9.5f, 2.4f, 3.0f, 8.0f),
				PartPose.offsetAndRotation(5.2f, -0.5f, -1.0f, -0.18f, -0.34f, 0.0f));
		p.addOrReplaceChild("fin_t",
				CubeListBuilder.create().texOffs(18, 52).addBox(-1.5f, -1.0f, -10.0f, 3.0f, 2.4f, 8.5f),
				PartPose.offsetAndRotation(0.0f, -3.4f, -1.2f, 0.36f, 0.0f, 0.0f));
		p.addOrReplaceChild("fin_b",
				CubeListBuilder.create().texOffs(18, 52).addBox(-1.2f, -1.4f, -8.5f, 2.4f, 2.2f, 7.0f),
				PartPose.offsetAndRotation(0.0f, 3.1f, -1.0f, -0.32f, 0.0f, 0.0f));
		this.wristAndPalm = LayerDefinition.create(palmMesh, 256, 256).bakeRoot().getChild("palm");

		// Articulated 3-joint finger phalanges (extending cleanly from z=0 -> +L)
		this.prox = makeBox("prox", 0, 52, -1.55f, -1.55f, 0.0f, 3.1f, 3.1f, 8.5f);
		this.mid = makeBox("mid", 18, 52, -1.25f, -1.25f, 0.0f, 2.5f, 2.5f, 7.5f);
		this.dist = makeBox("dist", 32, 52, -1.0f, -1.0f, 0.0f, 2.0f, 2.0f, 5.8f);

		// Opposable thicker thumb phalanges
		this.thumbProx = makeBox("tprox", 0, 52, -1.75f, -1.65f, 0.0f, 3.5f, 3.3f, 7.0f);
		this.thumbMid = makeBox("tmid", 18, 52, -1.35f, -1.35f, 0.0f, 2.7f, 2.7f, 6.2f);
		this.thumbDist = makeBox("tdist", 32, 52, -1.1f, -1.05f, 0.0f, 2.2f, 2.1f, 4.8f);
	}

	private static ModelPart makeBox(String name, int u, int v, float x, float y, float z, float w, float h, float d) {
		MeshDefinition mesh = new MeshDefinition();
		mesh.getRoot().addOrReplaceChild(name,
				CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d),
				PartPose.ZERO);
		return LayerDefinition.create(mesh, 256, 256).bakeRoot().getChild(name);
	}

	/** Long colossal arm & wide spin ribbons must never frustum-cull! */
	@Override
	protected boolean affectedByCulling(VenomHandEntity entity) {
		return false;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(VenomHandEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		Entity caster = entity.level().getEntity(entity.getCasterId());
		if (caster == null) {
			state.valid = false;
			return;
		}
		state.valid = true;
		state.mode = entity.getMode();
		state.phase = entity.getPhase();
		state.dry = entity.isDry();
		state.age = entity.getHandAge() + partialTick;
		state.pulseAge = entity.getPulseAge();
		state.scale = entity.getHandScale();
		state.baseAngle = entity.getBaseAngle();
		state.aimDir = safeNorm(entity.getAimDir(), new Vec3(0.0, 0.0, 1.0));

		float dtPulse = state.pulseAge >= 0.0f ? (state.age - state.pulseAge) : 99.0f;
		state.pulseFlash = (dtPulse >= 0.0f && dtPulse < 8.0f) ? (1.0f - dtPulse / 8.0f) : 0.0f;

		Vec3 base = entity.getPosition(partialTick);
		Vec3 casterPos = caster.getPosition(partialTick);
		state.casterRel = casterPos.subtract(base);
		state.impactRel = entity.getImpactPos().subtract(base);

		Vec3 look = safeNorm(caster.getViewVector(partialTick), state.aimDir);
		Vec3 right = safeNorm(look.cross(new Vec3(0.0, 1.0, 0.0)), new Vec3(1.0, 0.0, 0.0));

		// First-person camera shoulder placement so the colossal hand bursts from bottom-right!
		Minecraft mc = Minecraft.getInstance();
		boolean isLocalFp = mc.player != null
				&& mc.player.getId() == caster.getId()
				&& mc.options.getCameraType().isFirstPerson();
		Vec3 shoulderWorld;
		if (isLocalFp) {
			Vec3 camUp = safeNorm(right.cross(look), new Vec3(0.0, 1.0, 0.0));
			shoulderWorld = caster.getEyePosition(partialTick)
					.add(right.scale(0.68))
					.subtract(camUp.scale(0.40))
					.add(look.scale(0.55));
		} else {
			Vec3 flatFwd = safeNorm(new Vec3(look.x, 0.0, look.z), state.aimDir);
			Vec3 flatRight = safeNorm(flatFwd.cross(new Vec3(0.0, 1.0, 0.0)), new Vec3(1.0, 0.0, 0.0));
			shoulderWorld = casterPos
					.add(flatRight.scale(Math.max(0.45, caster.getBbWidth() * 0.62)))
					.add(0.0, Math.max(0.75, caster.getBbHeight() * 0.72), 0.0)
					.subtract(flatFwd.scale(0.12));
		}
		state.shoulderRel = shoulderWorld.subtract(base);

		float s = state.scale * 1.15f;
		Entity target = entity.getTargetId() >= 0 ? entity.level().getEntity(entity.getTargetId()) : null;

		if (state.dry) {
			extractDryPose(state, caster.getEyePosition(partialTick), base, right, s);
		} else if (state.mode == VenomHandEntity.MODE_SPIN_THROW) {
			extractSpinPose(state, casterPos, target, base, partialTick, s);
		} else {
			extractCrushPose(state, casterPos, target, base, partialTick, s);
		}
	}

	private void extractDryPose(State state, Vec3 eyeWorld, Vec3 base, Vec3 right, float s) {
		Vec3 punchWorld = eyeWorld.add(state.aimDir.scale(9.8));
		float reach;
		if (state.age < VenomHandEntity.DRY_REACH_END) {
			reach = easeOutCubic(state.age / (float) VenomHandEntity.DRY_REACH_END);
			state.curl = Mth.lerp(reach, 0.05f, 0.25f);
			state.splayBonus = (1.0f - reach) * 0.22f;
		} else if (state.age < VenomHandEntity.DRY_CLENCH_END) {
			reach = 1.0f;
			float c = (state.age - VenomHandEntity.DRY_REACH_END) / 3.0f;
			state.curl = Mth.lerp(Mth.clamp(c, 0.0f, 1.0f), 0.25f, 1.15f);
			state.splayBonus = -0.10f;
		} else {
			float r = Mth.clamp((state.age - VenomHandEntity.DRY_CLENCH_END) / (float) (VenomHandEntity.DRY_TOTAL - VenomHandEntity.DRY_CLENCH_END), 0.0f, 1.0f);
			reach = 1.0f - easeInCubic(r);
			state.curl = Mth.lerp(r, 1.15f, 0.4f);
			state.splayBonus = 0.0f;
		}
		Vec3 targetRel = punchWorld.subtract(base);
		state.wristRel = lerpVec(state.shoulderRel, targetRel, reach);
		state.handFwd = safeNorm(targetRel.subtract(state.shoulderRel), state.aimDir);
		state.handUpHint = new Vec3(0.0, 1.0, 0.0).add(right.scale(-0.25)).normalize();
	}

	private void extractCrushPose(State state, Vec3 casterPos, Entity target, Vec3 base, float partialTick, float s) {
		Vec3 targetCenter = (target != null)
				? target.getPosition(partialTick).add(0.0, target.getBbHeight() * 0.52, 0.0)
				: casterPos.add(state.aimDir.scale(4.0)).add(0.0, 2.2, 0.0);
		Vec3 targetRel = targetCenter.subtract(base);
		Vec3 dir = safeNorm(targetRel.subtract(state.shoulderRel), state.aimDir);
		Vec3 side = safeNorm(dir.cross(new Vec3(0.0, 1.0, 0.0)), new Vec3(1.0, 0.0, 0.0));

		Vec3 gripWrist = targetRel
				.subtract(dir.scale(0.68 * s))
				.subtract(0.0, 0.48 * s, 0.0)
				.add(side.scale(0.24 * s));

		if (state.age < VenomHandEntity.CRUSH_REACH_END) {
			float p = easeOutCubic(Mth.clamp(state.age / (float) VenomHandEntity.CRUSH_REACH_END, 0.0f, 1.0f));
			state.wristRel = lerpVec(state.shoulderRel, gripWrist, p);
			state.handFwd = dir;
			state.handUpHint = new Vec3(0.0, 1.0, 0.0);
			state.curl = Mth.lerp(p * p, -0.10f, 0.72f);
			state.splayBonus = (1.0f - p) * 0.25f;
		} else if (state.age <= VenomHandEntity.CRUSH_HOLD_END) {
			// Shudder violently on every crush pulse!
			float jitter = state.pulseFlash * 0.24f * s;
			Vec3 shake = new Vec3(
					Mth.sin(state.age * 4.7f) * jitter,
					Mth.cos(state.age * 5.9f) * jitter,
					Mth.sin(state.age * 6.3f) * jitter
			);
			state.wristRel = gripWrist.add(shake);
			state.handFwd = safeNorm(targetRel.subtract(state.wristRel).add(0.0, 0.32, 0.0), dir);
			state.handUpHint = safeNorm(new Vec3(-side.x * 0.28, 1.0, -side.z * 0.28), new Vec3(0.0, 1.0, 0.0));
			state.curl = 0.88f + Mth.sin(state.age * 0.35f) * 0.06f + state.pulseFlash * 0.28f;
			state.splayBonus = -0.06f - state.pulseFlash * 0.08f;
		} else {
			// Ground SLAM dramatic open release & whip-back!
			float rp = Mth.clamp((state.age - VenomHandEntity.CRUSH_HOLD_END) / (float) (VenomHandEntity.CRUSH_TOTAL - VenomHandEntity.CRUSH_HOLD_END), 0.0f, 1.0f);
			Vec3 slamLow = state.impactRel.add(0.0, 0.65, 0.0).subtract(dir.scale(0.55 * s));
			if (rp < 0.32f) {
				float sp = rp / 0.32f;
				state.wristRel = lerpVec(gripWrist, slamLow, easeOutCubic(sp));
				state.curl = Mth.lerp(sp, 0.9f, -0.26f);
				state.splayBonus = 0.24f * sp;
			} else {
				float back = (rp - 0.32f) / 0.68f;
				state.wristRel = lerpVec(slamLow, state.shoulderRel, easeInCubic(back));
				state.curl = Mth.lerp(back, -0.26f, 0.38f);
				state.splayBonus = 0.24f * (1.0f - back);
			}
			state.handFwd = safeNorm(slamLow.subtract(state.shoulderRel).add(0.0, -0.5, 0.0), dir);
			state.handUpHint = new Vec3(0.0, 1.0, 0.0);
		}
	}

	private void extractSpinPose(State state, Vec3 casterPos, Entity target, Vec3 base, float partialTick, float s) {
		if (state.age < VenomHandEntity.SPIN_REACH_END) {
			Vec3 tgt = target != null
					? target.getPosition(partialTick).add(0.0, target.getBbHeight() * 0.52, 0.0).subtract(base)
					: state.casterRel.add(Mth.cos(state.baseAngle) * 3.0, 1.6, Mth.sin(state.baseAngle) * 3.0);
			float p = easeOutCubic(Mth.clamp(state.age / (float) VenomHandEntity.SPIN_REACH_END, 0.0f, 1.0f));
			Vec3 dir = safeNorm(tgt.subtract(state.shoulderRel), state.aimDir);
			state.wristRel = lerpVec(state.shoulderRel, tgt.subtract(dir.scale(0.65 * s)), p);
			state.handFwd = dir;
			state.handUpHint = new Vec3(0.0, 1.0, 0.0);
			state.curl = Mth.lerp(p * p, -0.10f, 0.85f);
			state.splayBonus = (1.0f - p) * 0.25f;
			return;
		}

		if (state.age < VenomHandEntity.SPIN_HOLD_END) {
			float p = (state.age - VenomHandEntity.SPIN_REACH_END) / (float) (VenomHandEntity.SPIN_HOLD_END - VenomHandEntity.SPIN_REACH_END);
			float angle = state.baseAngle + (float) (Math.PI * 2.0 * 2.5 * (0.45 * p + 0.55 * p * p));
			double radius = Mth.lerp(p, 2.8, 4.8);
			double height = Mth.lerp(p, 1.4, 3.8);
			Vec3 orbitRel = state.casterRel.add(Math.cos(angle) * radius, height + 0.7, Math.sin(angle) * radius);
			Vec3 radial = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
			Vec3 tangent = new Vec3(-Math.sin(angle), 0.0, Math.cos(angle));
			state.wristRel = orbitRel.subtract(radial.scale(0.68 * s)).subtract(0.0, 0.4 * s, 0.0);
			state.handFwd = safeNorm(radial.scale(0.82).add(tangent.scale(0.55)), radial);
			state.handUpHint = new Vec3(0.0, 1.0, 0.0);
			state.curl = 0.96f + state.pulseFlash * 0.16f;
			state.splayBonus = -0.08f;
			return;
		}

		// Explosive THROW splay & recoil!
		float rp = Mth.clamp((state.age - VenomHandEntity.SPIN_HOLD_END) / (float) (VenomHandEntity.SPIN_TOTAL - VenomHandEntity.SPIN_HOLD_END), 0.0f, 1.0f);
		Vec3 followThrough = state.impactRel.add(state.aimDir.scale(1.6 * (1.0 - rp * 0.4)));
		if (rp < 0.28f) {
			float fp = rp / 0.28f;
			state.wristRel = lerpVec(state.impactRel, followThrough, easeOutCubic(fp));
			state.curl = Mth.lerp(fp, 0.95f, -0.32f);
			state.splayBonus = 0.30f * fp;
		} else {
			float back = (rp - 0.28f) / 0.72f;
			state.wristRel = lerpVec(followThrough, state.shoulderRel, easeInCubic(back));
			state.curl = Mth.lerp(back, -0.32f, 0.36f);
			state.splayBonus = 0.30f * (1.0f - back);
		}
		state.handFwd = state.aimDir;
		state.handUpHint = new Vec3(0.0, 1.0, 0.0);
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		if (!state.valid) return;

		float s = state.scale * 1.15f;
		float u = (state.age * 0.042f) % 1.0f;
		float w = (state.age * 0.025f) % 1.0f;

		// 1. 10-link undulating S-curved Black Symbiote Arm + glowing electric cyan tendon veins!
		submitArm(state, poseStack, collector, s, u, w);

		// 2. COLOSSAL 3D Articulated Clawed Venom Hand (palm + wrist fins + 5 3-joint fingers + razor bone claws!)
		submitHand(state, poseStack, collector, s, u, w);

		// 3. Dynamic 3D SPIN_THROW spiral whip ribbon!
		if (!state.dry && state.mode == VenomHandEntity.MODE_SPIN_THROW && state.phase == VenomHandEntity.PHASE_HOLD) {
			submitSpinRibbon(state, poseStack, collector);
		}

		// 4. Expanding 3D Impact Shockwave Ring (CRUSH ground slam OR THROW sonic boom)!
		if (!state.dry && state.phase == VenomHandEntity.PHASE_FINISH && state.pulseAge >= 0.0f) {
			submitShockwave(state, poseStack, collector, s);
		}
	}

	private void submitArm(State state, PoseStack poseStack, SubmitNodeCollector collector, float s, float u, float w) {
		Vec3 p0 = state.shoulderRel;
		Vec3 p3 = state.wristRel;
		Vec3 delta = p3.subtract(p0);
		double span = Math.max(0.2, delta.length());
		Vec3 dir = delta.scale(1.0 / span);
		Vec3 side = safeNorm(dir.cross(new Vec3(0.0, 1.0, 0.0)), new Vec3(1.0, 0.0, 0.0));
		Vec3 up = safeNorm(side.cross(dir), new Vec3(0.0, 1.0, 0.0));

		double arch = state.phase == VenomHandEntity.PHASE_REACH ? 0.35 : Math.min(1.65, span * 0.24);
		double wiggle = state.pulseFlash * 0.55;
		Vec3 p1 = p0.add(delta.scale(0.32))
				.add(up.scale(arch + Mth.sin(state.age * 0.55f) * (0.18 + wiggle)))
				.add(side.scale(0.65 * s + Mth.cos(state.age * 0.45f) * 0.16));
		Vec3 p2 = p0.add(delta.scale(0.68))
				.add(up.scale(-arch * 0.45 + Mth.cos(state.age * 0.6f) * (0.16 + wiggle)))
				.add(side.scale(-0.42 * s + Mth.sin(state.age * 0.52f) * 0.14));

		if (state.mode == VenomHandEntity.MODE_SPIN_THROW && state.phase == VenomHandEntity.PHASE_HOLD) {
			// Whip curve lags behind centrifugal orbit!
			Vec3 radial = safeNorm(new Vec3(p3.x - state.casterRel.x, 0.0, p3.z - state.casterRel.z), dir);
			Vec3 lag = new Vec3(radial.z, 0.0, -radial.x);
			p1 = lerpVec(p0, p3, 0.35f).add(lag.scale(1.4)).add(0.0, 0.4, 0.0);
			p2 = lerpVec(p0, p3, 0.72f).add(lag.scale(0.9)).add(0.0, -0.25, 0.0);
		}

		int links = 10;
		Vec3[] pts = new Vec3[links + 1];
		float[] radii = new float[links + 1];
		for (int i = 0; i <= links; i++) {
			float t = i / (float) links;
			pts[i] = cubicBezier(p0, p1, p2, p3, t);
			// Bulging muscular forearm tapering cleanly into shoulder & wrist (1.15 -> 1.75 -> 1.25)
			float bulge = 1.05f + 0.72f * Mth.sin(t * (float) Math.PI) + 0.14f * Mth.sin(t * (float) Math.PI * 3.0f + state.age * 0.3f);
			radii[i] = (0.16f + 0.10f * bulge) * s;
		}

		for (int i = 0; i < links; i++) {
			Vec3 a = pts[i];
			Vec3 b = pts[i + 1];
			Vec3 center = a.add(b).scale(0.5);
			Vec3 segDir = b.subtract(a);
			float segLen = (float) Math.max(0.08, segDir.length());
			float yaw = (float) Math.atan2(segDir.x, segDir.z);
			float horiz = (float) Math.hypot(segDir.x, segDir.z);
			float pitch = (float) -Math.atan2(segDir.y, horiz);

			float tm = (i + 0.5f) / links;
			float thick = (1.10f + 0.68f * Mth.sin(tm * (float) Math.PI)
					+ 0.14f * Mth.sin(tm * (float) Math.PI * 3.0f - state.age * 0.42f)
					+ state.pulseFlash * 0.25f) * s;

			poseStack.pushPose();
			poseStack.translate(center.x, center.y, center.z);
			poseStack.mulPose(new Matrix4f().rotateY(yaw).rotateX(pitch));
			poseStack.scale(thick, thick, segLen * 1.22f);
			collector.order(0).submitModelPart(this.armSeg, poseStack, RenderTypes.entityCutout(TEX_BLACK), FULL_BRIGHT, OverlayTexture.NO_OVERLAY, null);
			poseStack.scale(1.06f, 1.06f, 1.02f);
			collector.order(1).submitModelPart(this.armSeg, poseStack, RenderTypes.energySwirl(SWIRL_BLACK, u, w), FULL_BRIGHT, OverlayTexture.NO_OVERLAY, null);
			poseStack.popPose();
		}

		// 3 spiraling jagged electric-cyan-white tendon veins pulsing along the arm!
		poseStack.pushPose();
		collector.order(2).submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			float bright = 0.72f + state.pulseFlash * 0.28f;
			for (int strand = 0; strand < 3; strand++) {
				float phase0 = strand * 2.094f + state.age * 0.22f;
				Vec3 prevV = null;
				for (int i = 0; i <= links; i++) {
					float t = i / (float) links;
					float ang = phase0 + t * 7.8f + Mth.sin(state.age * 0.65f + i) * 0.35f;
					float r = radii[i] * 1.08f;
					Vec3 off = side.scale(Mth.cos(ang) * r).add(up.scale(Mth.sin(ang) * r));
					Vec3 cur = pts[i].add(off);
					if (prevV != null) {
						float halfW = (0.042f + state.pulseFlash * 0.032f) * s;
						float cr = strand == 0 ? 0.75f : 0.16f;
						float cg = strand == 0 ? 0.96f : 0.78f;
						float cb = 1.0f;
						drawBeamQuad(vc, mat, prevV, cur, halfW, cr, cg, cb, bright);
					}
					prevV = cur;
				}
			}
		});
		poseStack.popPose();
	}

	private void submitHand(State state, PoseStack poseStack, SubmitNodeCollector collector, float s, float u, float w) {
		Matrix4f handBasis = buildBasis(state.handFwd, state.handUpHint);
		poseStack.pushPose();
		poseStack.translate(state.wristRel.x, state.wristRel.y, state.wristRel.z);
		poseStack.mulPose(handBasis);
		poseStack.scale(s, s, s);

		// Palm + wrist cuff + 4 forearm razor fins + dorsal knuckle spikes!
		collector.order(0).submitModelPart(this.wristAndPalm, poseStack, RenderTypes.entityCutout(TEX_BLACK), FULL_BRIGHT, OverlayTexture.NO_OVERLAY, null);
		poseStack.pushPose();
		poseStack.scale(1.035f, 1.035f, 1.035f);
		collector.order(1).submitModelPart(this.wristAndPalm, poseStack, RenderTypes.energySwirl(SWIRL_BLACK, u, w), FULL_BRIGHT, OverlayTexture.NO_OVERLAY, null);
		poseStack.popPose();

		// 4 main articulated 3-joint clawed fingers (Index, Middle, Ring, Pinky)
		float[] fx = {-4.8f, -1.6f, 1.6f, 4.8f};
		float[] fyRot = {-0.26f, -0.08f, 0.09f, 0.28f};
		float[] fLen = {0.96f, 1.12f, 1.04f, 0.84f};
		for (int i = 0; i < 4; i++) {
			float openMul = 1.0f + state.splayBonus * (i == 0 || i == 3 ? 1.5f : 0.7f);
			float yaw = fyRot[i] * openMul;
			float fingerTwitch = Mth.sin(state.age * 0.48f + i * 1.3f) * 0.04f;
			float c = state.curl + fingerTwitch;
			float pRot = -(c * 0.72f + 0.08f);
			float mRot = -(c * 0.88f + 0.14f);
			float dRot = -(c * 0.92f + 0.20f);
			submitFinger(poseStack, collector, fx[i] / 16.0f, 0.0f, 9.2f / 16.0f,
					yaw, 0.0f, pRot, mRot, dRot, fLen[i], false, u, w, state.pulseFlash);
		}

		// Opposable thicker Venom Thumb (side edge clamping inward over the palm!)
		float tc = state.curl;
		submitFinger(poseStack, collector, -6.5f / 16.0f, 0.6f / 16.0f, 3.2f / 16.0f,
				-0.96f + tc * 0.48f, -0.35f,
				-(tc * 0.65f + 0.10f), -(tc * 0.78f + 0.12f), -(tc * 0.80f + 0.18f),
				1.0f, true, u, w, state.pulseFlash);

		// Glowing cyan knuckle energy arcs when squeezing/releasing!
		if (state.pulseFlash > 0.05f) {
			poseStack.pushPose();
			collector.order(2).submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vc) -> {
				Matrix4f mat = pose.pose();
				float a = state.pulseFlash * 0.9f;
				drawBeamQuad(vc, mat, new Vec3(-0.38, -0.22, 0.56), new Vec3(0.38, -0.22, 0.56), 0.055f, 0.30f, 0.94f, 1.0f, a);
				drawBeamQuad(vc, mat, new Vec3(-0.32, 0.16, 0.12), new Vec3(0.32, 0.16, 0.12), 0.045f, 0.55f, 0.95f, 1.0f, a * 0.85f);
			});
			poseStack.popPose();
		}

		poseStack.popPose();
	}

	private void submitFinger(PoseStack ps, SubmitNodeCollector collector,
							  float ox, float oy, float oz, float yRot, float zRot,
							  float pRot, float mRot, float dRot, float lenScale, boolean thumb,
							  float u, float w, float pulseFlash) {
		ModelPart pPart = thumb ? this.thumbProx : this.prox;
		ModelPart mPart = thumb ? this.thumbMid : this.mid;
		ModelPart dPart = thumb ? this.thumbDist : this.dist;
		float pLen = (thumb ? 7.0f : 8.5f) / 16.0f * lenScale;
		float mLen = (thumb ? 6.2f : 7.5f) / 16.0f * lenScale;
		float dLen = (thumb ? 4.8f : 5.8f) / 16.0f * lenScale;

		ps.pushPose();
		ps.translate(ox, oy, oz);
		ps.mulPose(new Matrix4f().rotateY(yRot).rotateZ(zRot).rotateX(pRot));

		// Proximal phalanx
		ps.pushPose();
		ps.scale(1.0f, 1.0f, lenScale);
		collector.order(0).submitModelPart(pPart, ps, RenderTypes.entityCutout(TEX_BLACK), FULL_BRIGHT, OverlayTexture.NO_OVERLAY, null);
		ps.scale(1.045f, 1.045f, 1.01f);
		collector.order(1).submitModelPart(pPart, ps, RenderTypes.energySwirl(SWIRL_BLACK, u, w), FULL_BRIGHT, OverlayTexture.NO_OVERLAY, null);
		ps.popPose();

		// Middle phalanx
		ps.translate(0.0f, 0.0f, pLen * 0.94f);
		ps.mulPose(new Matrix4f().rotateX(mRot));
		ps.pushPose();
		ps.scale(1.0f, 1.0f, lenScale);
		collector.order(0).submitModelPart(mPart, ps, RenderTypes.entityCutout(TEX_BLACK), FULL_BRIGHT, OverlayTexture.NO_OVERLAY, null);
		ps.scale(1.045f, 1.045f, 1.01f);
		collector.order(1).submitModelPart(mPart, ps, RenderTypes.energySwirl(SWIRL_BLACK, u, w), FULL_BRIGHT, OverlayTexture.NO_OVERLAY, null);
		ps.popPose();

		// Distal phalanx
		ps.translate(0.0f, 0.0f, mLen * 0.94f);
		ps.mulPose(new Matrix4f().rotateX(dRot));
		ps.pushPose();
		ps.scale(1.0f, 1.0f, lenScale);
		collector.order(0).submitModelPart(dPart, ps, RenderTypes.entityCutout(TEX_BLACK), FULL_BRIGHT, OverlayTexture.NO_OVERLAY, null);
		ps.scale(1.045f, 1.045f, 1.01f);
		collector.order(1).submitModelPart(dPart, ps, RenderTypes.energySwirl(SWIRL_BLACK, u, w), FULL_BRIGHT, OverlayTexture.NO_OVERLAY, null);
		ps.popPose();

		// Curved RAZOR BONE-CLAW Tip (white/cyan blade geometry mounted right on the fingertip!)
		ps.translate(0.0f, 0.0f, dLen * 0.90f);
		final float clawLen = (thumb ? 0.36f : 0.44f) * lenScale;
		final float clawW = thumb ? 0.068f : 0.058f;
		final float glowBoost = pulseFlash * 0.25f;
		collector.order(2).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			drawCurvedClaw(vc, mat, clawW, clawLen, glowBoost);
		});

		ps.popPose();
	}

	private static void drawCurvedClaw(VertexConsumer vc, Matrix4f mat, float w, float len, float glow) {
		float bx0 = -w, bx1 = w, by0 = -w * 0.9f, by1 = w * 0.9f;
		float mx = 0.0f, my = len * 0.22f, mz = len * 0.56f;
		float tx = 0.0f, ty = len * 0.58f, tz = len;

		float rBase = 0.22f + glow * 0.6f, gBase = 0.58f + glow * 0.4f, bBase = 0.95f;
		float rTip = 0.92f, gTip = 0.98f, bTip = 1.0f;

		// 4-sided tapered blade to mid-ridge then curving razor-tip!
		float mw = w * 0.62f;
		// Segment 1 (base -> mid)
		quad2(vc, mat, bx0, by0, 0, bx1, by0, 0, mw, my - mw * 0.7f, mz, -mw, my - mw * 0.7f, mz, rBase, gBase, bBase, 0.95f, 0.72f, 0.92f, 1.0f, 0.96f);
		quad2(vc, mat, bx1, by0, 0, bx1, by1, 0, mw, my + mw * 0.7f, mz, mw, my - mw * 0.7f, mz, rBase, gBase, bBase, 0.95f, 0.72f, 0.92f, 1.0f, 0.96f);
		quad2(vc, mat, bx1, by1, 0, bx0, by1, 0, -mw, my + mw * 0.7f, mz, mw, my + mw * 0.7f, mz, rBase, gBase, bBase, 0.95f, 0.72f, 0.92f, 1.0f, 0.96f);
		quad2(vc, mat, bx0, by1, 0, bx0, by0, 0, -mw, my - mw * 0.7f, mz, -mw, my + mw * 0.7f, mz, rBase, gBase, bBase, 0.95f, 0.72f, 0.92f, 1.0f, 0.96f);

		// Segment 2 (mid -> razor tip)
		quad2(vc, mat, -mw, my - mw * 0.7f, mz, mw, my - mw * 0.7f, mz, tx, ty, tz, tx, ty, tz, 0.72f, 0.92f, 1.0f, 0.96f, rTip, gTip, bTip, 1.0f);
		quad2(vc, mat, mw, my - mw * 0.7f, mz, mw, my + mw * 0.7f, mz, tx, ty, tz, tx, ty, tz, 0.72f, 0.92f, 1.0f, 0.96f, rTip, gTip, bTip, 1.0f);
		quad2(vc, mat, mw, my + mw * 0.7f, mz, -mw, my + mw * 0.7f, mz, tx, ty, tz, tx, ty, tz, 0.72f, 0.92f, 1.0f, 0.96f, rTip, gTip, bTip, 1.0f);
		quad2(vc, mat, -mw, my + mw * 0.7f, mz, -mw, my - mw * 0.7f, mz, tx, ty, tz, tx, ty, tz, 0.72f, 0.92f, 1.0f, 0.96f, rTip, gTip, bTip, 1.0f);
	}

	private void submitSpinRibbon(State state, PoseStack poseStack, SubmitNodeCollector collector) {
		float p = Mth.clamp((state.age - VenomHandEntity.SPIN_REACH_END) / (float) (VenomHandEntity.SPIN_HOLD_END - VenomHandEntity.SPIN_REACH_END), 0.0f, 1.0f);
		float headAng = state.baseAngle + (float) (Math.PI * 2.0 * 2.5 * (0.45 * p + 0.55 * p * p));
		float trailSpan = (float) (Math.PI * 1.15);

		poseStack.pushPose();
		collector.order(2).submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			int segs = 22;
			float cx = (float) state.casterRel.x;
			float cy = (float) state.casterRel.y;
			float cz = (float) state.casterRel.z;

			for (int i = 0; i < segs; i++) {
				float f0 = i / (float) segs;
				float f1 = (i + 1) / (float) segs;
				float a0 = headAng - f0 * trailSpan;
				float a1 = headAng - f1 * trailSpan;
				float p0 = Math.max(0.0f, p - f0 * 0.25f);
				float p1 = Math.max(0.0f, p - f1 * 0.25f);
				float r0 = Mth.lerp(p0, 2.8f, 4.8f);
				float r1 = Mth.lerp(p1, 2.8f, 4.8f);
				float h0 = Mth.lerp(p0, 1.4f, 3.8f) + 0.65f;
				float h1 = Mth.lerp(p1, 1.4f, 3.8f) + 0.65f;
				float w0 = (1.0f - f0) * 0.68f;
				float w1 = (1.0f - f1) * 0.68f;

				float x0 = cx + Mth.cos(a0) * r0, z0 = cz + Mth.sin(a0) * r0;
				float x1 = cx + Mth.cos(a1) * r1, z1 = cz + Mth.sin(a1) * r1;
				float al0 = (1.0f - f0) * 0.82f;
				float al1 = (1.0f - f1) * 0.82f;

				// Outer electric cyan streak
				quad2(vc, mat, x0, cy + h0 - w0, z0, x0, cy + h0 + w0, z0,
						x1, cy + h1 + w1, z1, x1, cy + h1 - w1, z1,
						0.12f, 0.72f, 1.0f, al0, 0.06f, 0.14f, 0.35f, al1 * 0.5f);
				// Inner blinding white-cyan edge
				float iw0 = w0 * 0.35f, iw1 = w1 * 0.35f;
				quad2(vc, mat, x0, cy + h0 - iw0, z0, x0, cy + h0 + iw0, z0,
						x1, cy + h1 + iw1, z1, x1, cy + h1 - iw1, z1,
						0.90f, 0.98f, 1.0f, al0, 0.25f, 0.85f, 1.0f, al1);
			}
		});
		poseStack.popPose();
	}

	private void submitShockwave(State state, PoseStack poseStack, SubmitNodeCollector collector, float s) {
		float dt = state.age - state.pulseAge;
		if (dt < 0.0f || dt > 14.0f) return;
		float f = dt / 14.0f;
		float rOut = (0.7f + easeOutCubic(f) * 5.2f) * Math.max(0.85f, s * 0.9f);
		float rIn = Math.max(0.1f, rOut - (1.25f * (1.0f - f * 0.55f)));
		float alpha = (1.0f - f) * 0.92f;

		poseStack.pushPose();
		poseStack.translate(state.impactRel.x, state.impactRel.y + 0.15, state.impactRel.z);
		if (state.mode == VenomHandEntity.MODE_SPIN_THROW) {
			// Sonic boom ring perpendicular to launch direction!
			poseStack.mulPose(buildBasis(state.aimDir, new Vec3(0.0, 1.0, 0.0)));
			poseStack.mulPose(new Matrix4f().rotateX((float) (Math.PI * 0.5)));
		}
		collector.order(2).submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			drawRing(vc, mat, rIn, rOut, 0.0f, 28, state.age * 0.18f, 0.28f, 0.90f, 1.0f, alpha);
			drawRing(vc, mat, rIn * 0.86f, rOut * 0.92f, 0.12f, 24, -state.age * 0.22f, 0.06f, 0.10f, 0.22f, alpha * 0.88f);
			drawRing(vc, mat, Math.max(0.1f, rIn - 0.15f), rIn + 0.25f, 0.06f, 24, state.age * 0.25f, 0.92f, 0.98f, 1.0f, alpha);
		});
		poseStack.popPose();
	}

	private static void drawRing(VertexConsumer vc, Matrix4f mat, float rIn, float rOut, float y, int sides, float rot,
								 float cr, float cg, float cb, float ca) {
		for (int i = 0; i < sides; i++) {
			float a0 = rot + (float) (Math.PI * 2.0 * i / sides);
			float a1 = rot + (float) (Math.PI * 2.0 * (i + 1) / sides);
			float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
			float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
			quad2(vc, mat, c0 * rIn, y, s0 * rIn, c1 * rIn, y, s1 * rIn,
					c1 * rOut, y, s1 * rOut, c0 * rOut, y, s0 * rOut,
					cr, cg, cb, ca, cr, cg, cb, 0.0f);
		}
	}

	private static void drawBeamQuad(VertexConsumer vc, Matrix4f mat, Vec3 a, Vec3 b, float halfW,
									 float cr, float cg, float cb, float ca) {
		Vec3 d = b.subtract(a);
		if (d.lengthSqr() < 1.0E-6) return;
		Vec3 up = Math.abs(d.normalize().y) > 0.9 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 side = d.cross(up).normalize().scale(halfW);
		Vec3 perp = d.cross(side).normalize().scale(halfW);
		quad2(vc, mat,
				(float) (a.x - side.x), (float) (a.y - side.y), (float) (a.z - side.z),
				(float) (a.x + side.x), (float) (a.y + side.y), (float) (a.z + side.z),
				(float) (b.x + side.x), (float) (b.y + side.y), (float) (b.z + side.z),
				(float) (b.x - side.x), (float) (b.y - side.y), (float) (b.z - side.z),
				cr, cg, cb, ca, cr, cg, cb, ca);
		quad2(vc, mat,
				(float) (a.x - perp.x), (float) (a.y - perp.y), (float) (a.z - perp.z),
				(float) (a.x + perp.x), (float) (a.y + perp.y), (float) (a.z + perp.z),
				(float) (b.x + perp.x), (float) (b.y + perp.y), (float) (b.z + perp.z),
				(float) (b.x - perp.x), (float) (b.y - perp.y), (float) (b.z - perp.z),
				cr, cg, cb, ca, cr, cg, cb, ca);
	}

	private static void quad2(VertexConsumer vc, Matrix4f mat,
							  float x0, float y0, float z0, float x1, float y1, float z1,
							  float x2, float y2, float z2, float x3, float y3, float z3,
							  float r0, float g0, float b0, float a0,
							  float r1, float g1, float b1, float a1) {
		vc.addVertex(mat, x0, y0, z0).setColor(r0, g0, b0, a0);
		vc.addVertex(mat, x1, y1, z1).setColor(r0, g0, b0, a0);
		vc.addVertex(mat, x2, y2, z2).setColor(r1, g1, b1, a1);
		vc.addVertex(mat, x3, y3, z3).setColor(r1, g1, b1, a1);

		vc.addVertex(mat, x3, y3, z3).setColor(r1, g1, b1, a1);
		vc.addVertex(mat, x2, y2, z2).setColor(r1, g1, b1, a1);
		vc.addVertex(mat, x1, y1, z1).setColor(r0, g0, b0, a0);
		vc.addVertex(mat, x0, y0, z0).setColor(r0, g0, b0, a0);
	}

	private static Matrix4f buildBasis(Vec3 fwd, Vec3 upHint) {
		Vec3 f = safeNorm(fwd, new Vec3(0.0, 0.0, 1.0));
		Vec3 uh = safeNorm(upHint, new Vec3(0.0, 1.0, 0.0));
		Vec3 r = uh.cross(f);
		if (r.lengthSqr() < 1.0E-5) {
			r = new Vec3(1.0, 0.0, 0.0).cross(f);
		}
		r = safeNorm(r, new Vec3(1.0, 0.0, 0.0));
		Vec3 u = safeNorm(f.cross(r), new Vec3(0.0, 1.0, 0.0));
		return new Matrix4f(
				(float) r.x, (float) r.y, (float) r.z, 0.0f,
				(float) u.x, (float) u.y, (float) u.z, 0.0f,
				(float) f.x, (float) f.y, (float) f.z, 0.0f,
				0.0f, 0.0f, 0.0f, 1.0f
		);
	}

	private static Vec3 cubicBezier(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float t) {
		float it = 1.0f - t;
		return p0.scale(it * it * it)
				.add(p1.scale(3.0f * it * it * t))
				.add(p2.scale(3.0f * it * t * t))
				.add(p3.scale(t * t * t));
	}

	private static Vec3 lerpVec(Vec3 a, Vec3 b, float t) {
		return new Vec3(Mth.lerp(t, a.x, b.x), Mth.lerp(t, a.y, b.y), Mth.lerp(t, a.z, b.z));
	}

	private static Vec3 safeNorm(Vec3 v, Vec3 fallback) {
		double ls = v.lengthSqr();
		return ls < 1.0E-6 ? fallback : v.scale(1.0 / Math.sqrt(ls));
	}

	private static float easeOutCubic(float t) {
		float u = 1.0f - Mth.clamp(t, 0.0f, 1.0f);
		return 1.0f - u * u * u;
	}

	private static float easeInCubic(float t) {
		float c = Mth.clamp(t, 0.0f, 1.0f);
		return c * c * c;
	}
}
