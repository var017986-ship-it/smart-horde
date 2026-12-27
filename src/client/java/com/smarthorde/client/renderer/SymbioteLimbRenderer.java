package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.SymbioteLimbEntity;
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
 * Colossal Sculpted 3D Renderer for ALL 8 SymbioteLimbEntity constructs across ALL 11 Symbiote variants!
 * Uses pure veined muscle UV regions (60,24), (0,52), (18,52) + scrolling energySwirl + lightning glow veins/blades!
 * First-person aware so local players see dramatic shoulder/side weapons without blocking the center crosshair.
 */
public class SymbioteLimbRenderer extends EntityRenderer<SymbioteLimbEntity, SymbioteLimbRenderer.State> {
	private static final int FULL_BRIGHT = 0x00F000F0;

	private static final Identifier[] TEX = {
			SmartHordeMod.id("textures/entity/symbiote_black.png"),
			SmartHordeMod.id("textures/entity/symbiote_red.png"),
			SmartHordeMod.id("textures/entity/symbiote_white.png"),
			SmartHordeMod.id("textures/entity/symbiote_green.png"),
			SmartHordeMod.id("textures/entity/symbiote_purple.png"),
			SmartHordeMod.id("textures/entity/symbiote_toxin.png"),
			SmartHordeMod.id("textures/entity/symbiote_scream.png"),
			SmartHordeMod.id("textures/entity/symbiote_riot.png"),
			SmartHordeMod.id("textures/entity/symbiote_phage.png"),
			SmartHordeMod.id("textures/entity/symbiote_scorn.png"),
			SmartHordeMod.id("textures/entity/symbiote_hybrid.png")
	};
	private static final Identifier[] SWIRL = {
			SmartHordeMod.id("textures/entity/symbiote_swirl_black.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_red.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_white.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_green.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_purple.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_toxin.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_scream.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_riot.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_phage.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_scorn.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_hybrid.png")
	};

	// Variant glow palettes: {primaryR,G,B, coreR,G,B, darkR,G,B}
	private static final float[][] PAL = {
			{0.22f, 0.88f, 1.00f,  0.90f, 0.98f, 1.00f,  0.06f, 0.09f, 0.18f}, // 0 Black (Venom cyan-blue)
			{1.00f, 0.14f, 0.20f,  1.00f, 0.90f, 0.92f,  0.34f, 0.02f, 0.06f}, // 1 Red (Carnage crimson)
			{1.00f, 0.88f, 0.42f,  1.00f, 1.00f, 0.98f,  0.80f, 0.84f, 0.92f}, // 2 White (Anti-Venom gold-pearl)
			{0.24f, 1.00f, 0.30f,  0.86f, 1.00f, 0.42f,  0.05f, 0.28f, 0.08f}, // 3 Green (Lasher neon acid)
			{0.78f, 0.24f, 1.00f,  0.96f, 0.82f, 1.00f,  0.12f, 0.02f, 0.20f}, // 4 Purple (Agony violet)
			{1.00f, 0.32f, 0.14f,  1.00f, 0.86f, 0.46f,  0.08f, 0.04f, 0.06f}, // 5 Toxin (crimson-red & jet-black)
			{1.00f, 0.84f, 0.16f,  1.00f, 0.96f, 0.86f,  0.38f, 0.14f, 0.03f}, // 6 Scream (golden-yellow & amber)
			{0.72f, 0.88f, 1.00f,  0.98f, 1.00f, 1.00f,  0.16f, 0.19f, 0.24f}, // 7 Riot (gunmetal silver & ice-white)
			{1.00f, 0.56f, 0.12f,  1.00f, 0.94f, 0.62f,  0.22f, 0.08f, 0.02f}, // 8 Phage (fiery orange-gold & bronze)
			{0.05f, 0.92f, 1.00f,  0.82f, 0.42f, 1.00f,  0.08f, 0.04f, 0.18f}, // 9 Scorn (cyber violet-black & neon cyan)
			{0.96f, 0.62f, 0.18f,  1.00f, 0.92f, 0.58f,  0.26f, 0.05f, 0.10f}  // 10 Hybrid (burgundy 4-in-1 & blazing amber)
	};

	// Reusable sculpted ModelParts — pure muscle UV regions (60,24), (0,52), (18,52) ONLY!
	private final ModelPart segThick;     // Arm / cable / shaft segment
	private final ModelPart fistHead;     // Giant squared spiked hammer-fist
	private final ModelPart axeShaft;     // Heavy curved Carnage shaft collar
	private final ModelPart cannonBarrel; // Grotesque mortar claw & bio-tanks
	private final ModelPart wingBone;     // Sweeping Anti-Venom wing strut / shoulder gauntlet
	private final ModelPart chitinRib;    // Curved armor cocoon shell rib plate
	private final ModelPart mawUpper;     // Unhinged upper skull-hood jaw
	private final ModelPart mawLower;     // Broad armored lower mandible jaw

	public static class State extends EntityRenderState {
		public boolean valid = false;
		public boolean localFp = false;
		public int kind = 0;
		public int variant = 0;
		public int flag = 0;
		public float age = 0.0f;
		public float life = 24.0f;
		public float scale = 1.0f;
		public int actionTick = -1;
		public Vec3 aimDir = new Vec3(0.0, 0.0, 1.0);
		public Vec3 flatFwd = new Vec3(0.0, 0.0, 1.0);
		public Vec3 targetRel = Vec3.ZERO;
		public Vec3 casterRel = Vec3.ZERO;
		public Vec3 rightShoulderRel = Vec3.ZERO;
		public Vec3 leftShoulderRel = Vec3.ZERO;
		public Vec3 chestRel = Vec3.ZERO;
		public Vec3 backRel = Vec3.ZERO;
		public float casterHeight = 1.8f;
		public float casterWidth = 0.6f;
		public Vec3 camLook = new Vec3(0.0, 0.0, 1.0);
	}

	public SymbioteLimbRenderer(EntityRendererProvider.Context ctx) {
		super(ctx);

		this.segThick = makeBox("seg", 60, 24, -3.0f, -3.0f, -8.0f, 6, 6, 16);

		// Giant Hammer-Fist with armored wrist cuff, flared fins, curled finger bar, thumb block & 4 knuckle spikes! (+Y UP)
		MeshDefinition fistMesh = new MeshDefinition();
		PartDefinition fp = fistMesh.getRoot().addOrReplaceChild("fist",
				CubeListBuilder.create()
						// Main colossal squared fist block
						.texOffs(60, 24).addBox(-8.5f, -6.0f, 0.0f, 17, 12, 16)
						// Raised armored dorsal back-hand plate (TOP +Y)
						.texOffs(0, 52).addBox(-7.2f, 5.0f, 1.5f, 14.4f, 3.0f, 12.5f)
						// Curled colossal finger-bar knuckles (front-bottom)
						.texOffs(18, 52).addBox(-8.0f, -7.0f, 14.5f, 16, 10.5f, 5.5f)
						// Heavy opposable side thumb-block
						.texOffs(0, 52).addBox(-11.2f, -5.5f, 4.0f, 4.5f, 7.0f, 10.5f)
						// Heavy wrist cuff
						.texOffs(60, 24).addBox(-6.5f, -5.2f, -6.0f, 13, 10.4f, 6.5f)
						// 4 oversized forward-jutting knuckle armor spikes (front-TOP)
						.texOffs(18, 52).addBox(-7.4f, 0.7f, 19.0f, 2.8f, 3.8f, 5.0f)
						.texOffs(18, 52).addBox(-2.8f, 0.8f, 19.5f, 2.8f, 4.2f, 5.6f)
						.texOffs(18, 52).addBox(1.8f, 0.8f, 19.5f, 2.8f, 4.2f, 5.4f)
						.texOffs(18, 52).addBox(5.6f, 0.8f, 18.8f, 2.6f, 3.6f, 4.6f),
				PartPose.ZERO);
		fp.addOrReplaceChild("wf_l", CubeListBuilder.create().texOffs(0, 52).addBox(-2.0f, -2.5f, -12.0f, 3.2f, 5.0f, 11.0f),
				PartPose.offsetAndRotation(-6.8f, 0.0f, -1.0f, 0.0f, 0.34f, 0.0f));
		fp.addOrReplaceChild("wf_r", CubeListBuilder.create().texOffs(0, 52).addBox(-1.2f, -2.5f, -12.0f, 3.2f, 5.0f, 11.0f),
				PartPose.offsetAndRotation(6.8f, 0.0f, -1.0f, 0.0f, -0.34f, 0.0f));
		fp.addOrReplaceChild("wf_t", CubeListBuilder.create().texOffs(18, 52).addBox(-2.5f, -1.6f, -11.5f, 5.0f, 3.2f, 10.5f),
				PartPose.offsetAndRotation(0.0f, 5.8f, -1.0f, 0.36f, 0.0f, 0.0f));
		this.fistHead = LayerDefinition.create(fistMesh, 256, 256).bakeRoot().getChild("fist");

		// Heavy braided shaft & collar for Carnage / Phantom Scythe-Axes (+Y UP)
		MeshDefinition axeMesh = new MeshDefinition();
		PartDefinition ap = axeMesh.getRoot().addOrReplaceChild("axe",
				CubeListBuilder.create()
						.texOffs(60, 24).addBox(-2.8f, -2.8f, 0.0f, 5.6f, 5.6f, 20.0f)
						.texOffs(0, 52).addBox(-3.6f, -3.6f, 14.0f, 7.2f, 7.2f, 6.5f)
						.texOffs(18, 52).addBox(-2.0f, -4.8f, 6.0f, 4.0f, 9.6f, 6.0f),
				PartPose.ZERO);
		ap.addOrReplaceChild("spur", CubeListBuilder.create().texOffs(0, 52).addBox(-1.5f, -1.5f, -8.5f, 3.0f, 3.0f, 9.0f),
				PartPose.offsetAndRotation(0.0f, 3.5f, 15.0f, 0.55f, 0.0f, 0.0f));
		this.axeShaft = LayerDefinition.create(axeMesh, 256, 256).bakeRoot().getChild("axe");

		// Grotesque Toxin Acid Mortar Claw with 2 side bio-tanks + 4 flared muzzle pincers! (+Y UP)
		MeshDefinition canMesh = new MeshDefinition();
		PartDefinition cp = canMesh.getRoot().addOrReplaceChild("cannon",
				CubeListBuilder.create()
						.texOffs(60, 24).addBox(-6.0f, -6.0f, -6.0f, 12, 12, 18)
						.texOffs(0, 52).addBox(-7.4f, -7.4f, 10.0f, 14.8f, 14.8f, 5.5f)
						// Twin lateral bio-tanks strapped to the forearm
						.texOffs(18, 52).addBox(-9.5f, -4.0f, -2.0f, 4.2f, 8.0f, 13.0f)
						.texOffs(18, 52).addBox(5.3f, -4.0f, -2.0f, 4.2f, 8.0f, 13.0f)
						// Dorsal hump tank (TOP +Y)
						.texOffs(0, 52).addBox(-4.5f, 5.0f, 0.0f, 9.0f, 4.2f, 11.0f),
				PartPose.ZERO);
		cp.addOrReplaceChild("p_t", CubeListBuilder.create().texOffs(18, 52).addBox(-2.2f, -1.5f, 0.0f, 4.4f, 3.0f, 10.5f),
				PartPose.offsetAndRotation(0.0f, 6.4f, 14.5f, -0.34f, 0.0f, 0.0f));
		cp.addOrReplaceChild("p_b", CubeListBuilder.create().texOffs(18, 52).addBox(-2.2f, -1.5f, 0.0f, 4.4f, 3.0f, 10.5f),
				PartPose.offsetAndRotation(0.0f, -6.4f, 14.5f, 0.34f, 0.0f, 0.0f));
		cp.addOrReplaceChild("p_l", CubeListBuilder.create().texOffs(0, 52).addBox(-1.5f, -2.2f, 0.0f, 3.0f, 4.4f, 10.5f),
				PartPose.offsetAndRotation(-6.4f, 0.0f, 14.5f, 0.0f, -0.34f, 0.0f));
		cp.addOrReplaceChild("p_r", CubeListBuilder.create().texOffs(0, 52).addBox(-1.5f, -2.2f, 0.0f, 3.0f, 4.4f, 10.5f),
				PartPose.offsetAndRotation(6.4f, 0.0f, 14.5f, 0.0f, 0.34f, 0.0f));
		this.cannonBarrel = LayerDefinition.create(canMesh, 256, 256).bakeRoot().getChild("cannon");

		// Anti-Venom wing bone / shoulder gauntlet segment
		this.wingBone = makeBox("wbone", 18, 52, -2.2f, -2.2f, 0.0f, 4.4f, 4.4f, 16.0f);

		// Curved chitin-armor shell rib plate for Armor Cocoon (+Y UP, curves inward toward -Z!)
		MeshDefinition ribMesh = new MeshDefinition();
		PartDefinition rp = ribMesh.getRoot().addOrReplaceChild("rib",
				CubeListBuilder.create()
						.texOffs(60, 24).addBox(-3.6f, -9.0f, -2.0f, 7.2f, 18.0f, 4.0f),
				PartPose.ZERO);
		rp.addOrReplaceChild("rib_t", CubeListBuilder.create().texOffs(0, 52).addBox(-3.2f, 0.0f, -1.8f, 6.4f, 12.5f, 3.6f),
				PartPose.offsetAndRotation(0.0f, 8.5f, 0.0f, -0.38f, 0.0f, 0.0f));
		rp.addOrReplaceChild("rib_b", CubeListBuilder.create().texOffs(18, 52).addBox(-3.2f, -12.5f, -1.8f, 6.4f, 12.5f, 3.6f),
				PartPose.offsetAndRotation(0.0f, -8.5f, 0.0f, 0.38f, 0.0f, 0.0f));
		this.chitinRib = LayerDefinition.create(ribMesh, 256, 256).bakeRoot().getChild("rib");

		// Terrifying Devour Maw — Upper armored skull-hood jaw & Lower broad mandible! (+Y UP)
		MeshDefinition upMawMesh = new MeshDefinition();
		PartDefinition um = upMawMesh.getRoot().addOrReplaceChild("umaw",
				CubeListBuilder.create()
						// Main arched upper skull plate
						.texOffs(60, 24).addBox(-9.5f, -1.0f, 0.0f, 19.0f, 6.5f, 20.0f)
						// Crown ridge crest (TOP +Y)
						.texOffs(0, 52).addBox(-5.5f, 4.7f, 2.0f, 11.0f, 3.5f, 16.0f)
						// Side flared cheekbone jaws
						.texOffs(18, 52).addBox(-11.2f, -2.0f, 1.0f, 3.2f, 5.5f, 16.0f)
						.texOffs(18, 52).addBox(8.0f, -2.0f, 1.0f, 3.2f, 5.5f, 16.0f)
						// Snout front lip rim
						.texOffs(0, 52).addBox(-8.5f, 0.0f, 18.0f, 17.0f, 4.5f, 4.5f),
				PartPose.ZERO);
		um.addOrReplaceChild("horn_l", CubeListBuilder.create().texOffs(0, 52).addBox(-2.0f, -2.0f, -11.0f, 3.6f, 4.2f, 12.0f),
				PartPose.offsetAndRotation(-8.5f, 6.5f, 4.0f, 0.42f, 0.32f, 0.0f));
		um.addOrReplaceChild("horn_r", CubeListBuilder.create().texOffs(0, 52).addBox(-1.6f, -2.0f, -11.0f, 3.6f, 4.2f, 12.0f),
				PartPose.offsetAndRotation(8.5f, 6.5f, 4.0f, 0.42f, -0.32f, 0.0f));
		this.mawUpper = LayerDefinition.create(upMawMesh, 256, 256).bakeRoot().getChild("umaw");

		MeshDefinition loMawMesh = new MeshDefinition();
		loMawMesh.getRoot().addOrReplaceChild("lmaw",
				CubeListBuilder.create()
						.texOffs(60, 24).addBox(-8.6f, -4.7f, 0.0f, 17.2f, 5.2f, 19.0f)
						.texOffs(0, 52).addBox(-6.5f, -6.3f, 2.0f, 13.0f, 2.8f, 14.0f)
						.texOffs(18, 52).addBox(-10.0f, -3.6f, 1.0f, 2.8f, 4.8f, 15.0f)
						.texOffs(18, 52).addBox(7.2f, -3.6f, 1.0f, 2.8f, 4.8f, 15.0f)
						.texOffs(0, 52).addBox(-7.8f, -3.7f, 17.5f, 15.6f, 4.2f, 4.0f),
				PartPose.ZERO);
		this.mawLower = LayerDefinition.create(loMawMesh, 256, 256).bakeRoot().getChild("lmaw");
	}

	private static ModelPart makeBox(String name, int u, int v, float x, float y, float z, float w, float h, float d) {
		MeshDefinition mesh = new MeshDefinition();
		mesh.getRoot().addOrReplaceChild(name,
				CubeListBuilder.create().texOffs(u, v).addBox(x, y, z, w, h, d),
				PartPose.ZERO);
		return LayerDefinition.create(mesh, 256, 256).bakeRoot().getChild(name);
	}

	@Override
	protected boolean affectedByCulling(SymbioteLimbEntity entity) {
		return false;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(SymbioteLimbEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		Entity caster = entity.level().getEntity(entity.getCasterId());
		state.kind = entity.getKind();
		state.variant = Mth.clamp(entity.getVariant(), 0, TEX.length - 1);
		state.flag = entity.getFlag();
		state.age = entity.getLimbAge() + partialTick;
		state.life = Math.max(1.0f, entity.getLife());
		state.scale = entity.getLimbScale();
		state.actionTick = entity.getActionTick();
		state.aimDir = safeNorm(entity.getAimDir(), new Vec3(0.0, 0.0, 1.0));
		state.flatFwd = safeNorm(new Vec3(state.aimDir.x, 0.0, state.aimDir.z), new Vec3(0.0, 0.0, 1.0));

		Vec3 base = entity.getPosition(partialTick);
		state.targetRel = entity.getTargetPos().subtract(base);

		if (caster == null) {
			state.valid = (state.kind == SymbioteLimbEntity.KIND_PHANTOM_SCYTHES);
			state.casterRel = Vec3.ZERO;
			state.rightShoulderRel = Vec3.ZERO;
			state.leftShoulderRel = Vec3.ZERO;
			state.chestRel = Vec3.ZERO;
			state.backRel = Vec3.ZERO;
			state.camLook = state.aimDir;
			return;
		}
		state.valid = true;
		Vec3 cPos = caster.getPosition(partialTick);
		state.casterRel = cPos.subtract(base);
		state.casterHeight = Math.max(1.2f, caster.getBbHeight());
		state.casterWidth = Math.max(0.55f, caster.getBbWidth());

		Vec3 look = safeNorm(caster.getViewVector(partialTick), state.aimDir);
		state.camLook = look;
		Vec3 right = safeNorm(look.cross(new Vec3(0.0, 1.0, 0.0)), new Vec3(1.0, 0.0, 0.0));
		Vec3 flatL = safeNorm(new Vec3(look.x, 0.0, look.z), state.flatFwd);
		Vec3 flatR = safeNorm(flatL.cross(new Vec3(0.0, 1.0, 0.0)), new Vec3(1.0, 0.0, 0.0));
		if (state.kind != SymbioteLimbEntity.KIND_PHANTOM_SCYTHES) {
			state.flatFwd = flatL;
		}

		Minecraft mc = Minecraft.getInstance();
		state.localFp = mc.player != null
				&& mc.player.getId() == caster.getId()
				&& mc.options.getCameraType().isFirstPerson();

		if (state.localFp) {
			Vec3 camUp = safeNorm(right.cross(look), new Vec3(0.0, 1.0, 0.0));
			Vec3 eye = caster.getEyePosition(partialTick);
			state.rightShoulderRel = eye.add(right.scale(0.72)).subtract(camUp.scale(0.42)).add(look.scale(0.45)).subtract(base);
			state.leftShoulderRel = eye.subtract(right.scale(0.72)).subtract(camUp.scale(0.42)).add(look.scale(0.45)).subtract(base);
			state.chestRel = eye.subtract(camUp.scale(0.46)).add(look.scale(0.40)).subtract(base);
			state.backRel = eye.subtract(flatL.scale(0.75)).subtract(camUp.scale(0.28)).subtract(base);
		} else {
			double sideOff = Math.max(0.48, state.casterWidth * 0.65);
			double shY = Math.max(0.85, state.casterHeight * 0.74);
			state.rightShoulderRel = cPos.add(flatR.scale(sideOff)).add(0.0, shY, 0.0).subtract(base);
			state.leftShoulderRel = cPos.subtract(flatR.scale(sideOff)).add(0.0, shY, 0.0).subtract(base);
			state.chestRel = cPos.add(0.0, state.casterHeight * 0.58, 0.0).add(flatL.scale(0.18)).subtract(base);
			state.backRel = cPos.add(0.0, state.casterHeight * 0.66, 0.0).subtract(flatL.scale(0.32)).subtract(base);
		}
	}

	@Override
	public void submit(State st, PoseStack ps, SubmitNodeCollector collector, CameraRenderState camera) {
		if (!st.valid) return;
		Identifier tex = TEX[st.variant];
		Identifier swirl = SWIRL[st.variant];
		float[] pal = PAL[st.variant];
		float u = (st.age * 0.045f) % 1.0f;
		float w = (st.age * 0.026f) % 1.0f;

		switch (st.kind) {
			case SymbioteLimbEntity.KIND_VENOM_FIST -> submitVenomFist(st, ps, collector, tex, swirl, pal, u, w);
			case SymbioteLimbEntity.KIND_CARNAGE_AXES -> submitCarnageAxes(st, ps, collector, tex, swirl, pal, u, w);
			case SymbioteLimbEntity.KIND_TOXIN_CANNON -> submitToxinCannon(st, ps, collector, tex, swirl, pal, u, w);
			case SymbioteLimbEntity.KIND_ANTI_VENOM_WINGS -> submitAntiVenomWings(st, ps, collector, tex, swirl, pal, u, w);
			case SymbioteLimbEntity.KIND_PHANTOM_SCYTHES -> submitPhantomScythes(st, ps, collector, tex, swirl, pal, u, w);
			case SymbioteLimbEntity.KIND_ARMOR_COCOON -> submitArmorCocoon(st, ps, collector, tex, swirl, pal, u, w);
			case SymbioteLimbEntity.KIND_GRAPPLE_TENDRIL -> submitGrappleTendril(st, ps, collector, tex, swirl, pal, u, w);
			case SymbioteLimbEntity.KIND_DEVOUR_MAW -> submitDevourMaw(st, ps, collector, tex, swirl, pal, u, w);
			case SymbioteLimbEntity.KIND_SCORN_RAILGUN -> submitScornRailgun(st, ps, collector, tex, swirl, pal, u, w);
		}
	}

	/** 8: Colossal 3D Cyber-Railgun (Twin Gauss Rails + Spinning Charge Rings + Multi-Layer Plasma Beam + Jagged Chain Lightning)! */
	private void submitScornRailgun(State st, PoseStack ps, SubmitNodeCollector collector,
									Identifier tex, Identifier swirl, float[] pal, float u, float w) {
		float s = st.scale * 1.15f;
		float age = st.age;
		float life = st.life;
		float fireT = st.actionTick >= 0 ? (float) st.actionTick : 10.0f;

		float deploy = age < 6.0f
				? easeOutCubic(age / 6.0f)
				: (age > life - 8.0f ? 1.0f - easeInCubic(Mth.clamp((age - (life - 8.0f)) / 8.0f, 0.0f, 1.0f)) : 1.0f);
		if (deploy <= 0.02f) return;

		Vec3 aim = safeNorm(st.aimDir, st.flatFwd);
		Vec3 upH = Math.abs(aim.y) > 0.92 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 right = safeNorm(aim.cross(upH), new Vec3(1.0, 0.0, 0.0));
		Vec3 up = safeNorm(right.cross(aim), new Vec3(0.0, 1.0, 0.0));

		// Mount slightly right of shoulder so first-person looks like an epic Gauss shoulder cannon!
		Vec3 mount = st.localFp
				? st.rightShoulderRel.add(right.scale(0.06)).add(up.scale(0.06)).subtract(aim.scale(0.08))
				: st.rightShoulderRel.add(right.scale(0.28 * s)).add(up.scale(0.24 * s));

		float recoil = 0.0f;
		if (age >= fireT && age < fireT + 10.0f) {
			float rt = (age - fireT) / 10.0f;
			recoil = (1.0f - easeOutCubic(rt)) * 0.58f * s;
		}
		Vec3 gunBase = mount.subtract(aim.scale(recoil));
		Vec3 muzzle = gunBase.add(aim.scale(2.45 * s * deploy));

		// Sculpted cyber-organic shoulder spine tether
		Vec3 mid = lerpVec(st.backRel, gunBase, 0.55f).add(right.scale(0.35 * s)).add(up.scale(0.3 * s));
		submitCurvedLimb(st.backRel, mid, gunBase, 4, 0.16f * s * deploy, 0.24f * s * deploy, tex, swirl, pal, u, w, age, ps, collector, 2);

		// Main Cannon Receiver + Twin Parallel Electromagnetic Rails
		ps.pushPose();
		ps.translate(gunBase.x, gunBase.y, gunBase.z);
		ps.mulPose(buildBasis(aim, new Vec3(0.0, 1.0, 0.0)));
		ps.scale(s * deploy, s * deploy, s * deploy);
		submitPartDual(this.cannonBarrel, ps, collector, tex, swirl, u, w);

		// Twin sleek upper & lower Gauss rail blades
		for (int side : new int[]{-1, 1}) {
			ps.pushPose();
			ps.translate(0.0, side * 0.44, 1.15);
			ps.scale(0.45f, 0.36f, 1.55f);
			submitPartDual(this.segThick, ps, collector, tex, swirl, u, w);
			ps.popPose();
		}
		// Side radiator wing fins
		for (int side : new int[]{-1, 1}) {
			ps.pushPose();
			ps.translate(side * 0.56, 0.0, 0.55);
			ps.scale(0.28f, 0.52f, 1.05f);
			submitPartDual(this.segThick, ps, collector, tex, swirl, u, w);
			ps.popPose();
		}
		ps.popPose();

		final float cr = pal[0], cg = pal[1], cb = pal[2]; // neon cyan
		final float kr = pal[3], kg = pal[4], kb = pal[5]; // electric violet-white

		// Spinning glowing magnetic charge rings around muzzle
		final float spin = age * 0.42f;
		final float chargeFrac = age < fireT ? Mth.clamp(age / fireT, 0.0f, 1.0f) : 1.0f;
		final float ringR = (age < fireT ? Mth.lerp(chargeFrac, 0.95f, 0.36f) : 0.42f) * s * deploy;
		final Vec3 ringCenter = gunBase.add(aim.scale(1.68 * s * deploy));
		final float ageSnap = age;
		collector.order(2).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			// Glowing core sphere-cross inside the rails
			float coreSz = (0.14f + 0.18f * chargeFrac) * s * deploy;
			drawBeamQuad(vc, mat, ringCenter.subtract(aim.scale(0.65 * s)), muzzle, 0.09f * chargeFrac * s, cr, cg, cb, 0.95f);
			drawRingAt(vc, mat, ringCenter, aim, right, up, ringR * 0.72f, ringR, 18, spin, cr, cg, cb, 0.92f);
			drawRingAt(vc, mat, gunBase.add(aim.scale(1.05 * s * deploy)), aim, right, up, ringR * 0.62f, ringR * 0.88f, 14, -spin * 1.35f, kr, kg, kb, 0.82f);

			// Jagged charge sparks converging onto the muzzle while charging
			if (ageSnap < fireT) {
				for (int i = 0; i < 4; i++) {
					float a = spin * 1.6f + i * 1.57f;
					Vec3 outer = ringCenter.add(right.scale(Mth.cos(a) * ringR * 1.15f)).add(up.scale(Mth.sin(a) * ringR * 1.15f));
					drawLightningArc(vc, mat, outer, muzzle, 4, 0.12f * s, ageSnap + i * 3.1f, cr, cg, cb, 0.9f);
				}
			}

			// Firing Phase: HUGE Sustained Multi-Layer Plasma Railgun Beam + Helical Ribbons + Jagged Chain Lightning + Impact Rings!
			if (ageSnap >= fireT && ageSnap < life - 6.0f) {
				float dt = ageSnap - fireT;
				float beamLife = Math.max(1.0f, (life - 6.0f) - fireT);
				float progress = Mth.clamp(dt / beamLife, 0.0f, 1.0f);
				// Stay at FULL terrifying brightness for the first 80% of the continuous beam, fade cleanly on the tail!
				float fade = progress < 0.80f ? 1.0f : 1.0f - (progress - 0.80f) / 0.20f;
				float pulse = 0.85f + 0.18f * Mth.sin(ageSnap * 3.8f);
				Vec3 target = st.targetRel;
				Vec3 bDir = target.subtract(muzzle);
				double bLen = bDir.length();
				if (bLen > 0.3) {
					Vec3 bN = bDir.scale(1.0 / bLen);
					Vec3 bUpH = Math.abs(bN.y) > 0.92 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
					Vec3 bR = safeNorm(bN.cross(bUpH), right);
					Vec3 bU = safeNorm(bR.cross(bN), up);

					// 3 concentric beam layers: pure white core, neon cyan plasma, deep violet outer sheath!
					drawBeamQuad(vc, mat, muzzle, target, 0.11f * fade * pulse * s, 0.96f, 1.0f, 1.0f, 0.98f * fade);
					drawBeamQuad(vc, mat, muzzle, target, 0.24f * fade * pulse * s, cr, cg, cb, 0.78f * fade);
					drawBeamQuad(vc, mat, muzzle, target, 0.44f * fade * pulse * s, kr, kg, kb, 0.38f * fade);

					// 2 swirling plasma helices spiraling from muzzle to impact point
					int hSegs = Math.min(28, Math.max(10, (int) (bLen * 1.4)));
					for (int h = 0; h < 2; h++) {
						Vec3 prev = muzzle;
						for (int k = 1; k <= hSegs; k++) {
							float ft = k / (float) hSegs;
							float theta = ft * 14.0f - ageSnap * 0.95f + h * 3.14159f;
							float hr = (0.38f + 0.18f * Mth.sin(ft * 6.0f)) * s * fade;
							Vec3 pt = lerpVec(muzzle, target, ft)
									.add(bR.scale(Mth.cos(theta) * hr))
									.add(bU.scale(Mth.sin(theta) * hr));
							drawBeamQuad(vc, mat, prev, pt, 0.055f * fade * s,
									h == 0 ? cr : kr, h == 0 ? cg : kg, h == 0 ? cb : kb, 0.88f * fade);
							prev = pt;
						}
					}

					// 3 jagged electric lightning arcs leaping around the main beam
					for (int l = 0; l < 3; l++) {
						drawLightningArc(vc, mat, muzzle, target, 10, 0.55f * s * fade, ageSnap * 1.7f + l * 4.3f,
								l == 0 ? 1.0f : cr, l == 0 ? 1.0f : cg, l == 0 ? 1.0f : cb, 0.92f * fade);
					}

					// Expanding double shockwave rings at the impact point
					float rOut = (0.6f + easeOutCubic(1.0f - fade) * 4.6f) * s;
					float rIn = Math.max(0.1f, rOut - 0.85f);
					drawRingAt(vc, mat, target, bN, bR, bU, rIn, rOut, 22, ageSnap * 0.25f, cr, cg, cb, fade * 0.95f);
					drawRingAt(vc, mat, target, bN, bR, bU, rIn * 0.65f, rOut * 0.72f, 18, -ageSnap * 0.35f, kr, kg, kb, fade * 0.90f);
				}
			}
			// Supress unused warning
			if (coreSz < 0) drawBeamQuad(vc, mat, ringCenter, ringCenter, 0, 0, 0, 0, 0);
		});
	}

	private static void drawRingAt(VertexConsumer vc, Matrix4f mat, Vec3 center, Vec3 axis, Vec3 right, Vec3 up,
								   float rIn, float rOut, int sides, float rot,
								   float cr, float cg, float cb, float ca) {
		for (int i = 0; i < sides; i++) {
			float a0 = rot + (float) (Math.PI * 2.0 * i / sides);
			float a1 = rot + (float) (Math.PI * 2.0 * (i + 1) / sides);
			Vec3 d0 = right.scale(Mth.cos(a0)).add(up.scale(Mth.sin(a0)));
			Vec3 d1 = right.scale(Mth.cos(a1)).add(up.scale(Mth.sin(a1)));
			Vec3 p0 = center.add(d0.scale(rIn));
			Vec3 p1 = center.add(d1.scale(rIn));
			Vec3 p2 = center.add(d1.scale(rOut));
			Vec3 p3 = center.add(d0.scale(rOut));
			quad2(vc, mat,
					(float) p0.x, (float) p0.y, (float) p0.z,
					(float) p1.x, (float) p1.y, (float) p1.z,
					(float) p2.x, (float) p2.y, (float) p2.z,
					(float) p3.x, (float) p3.y, (float) p3.z,
					cr, cg, cb, ca, cr, cg, cb, 0.0f);
		}
	}

	private static void drawLightningArc(VertexConsumer vc, Matrix4f mat, Vec3 a, Vec3 b, int segs,
										 float jitter, float seed, float cr, float cg, float cb, float ca) {
		Vec3 d = b.subtract(a);
		if (d.lengthSqr() < 1.0E-5) return;
		Vec3 n = d.normalize();
		Vec3 upH = Math.abs(n.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
		Vec3 r = n.cross(upH).normalize();
		Vec3 u = r.cross(n).normalize();
		Vec3 prev = a;
		for (int i = 1; i <= segs; i++) {
			Vec3 pt = lerpVec(a, b, i / (float) segs);
			if (i < segs) {
				float j1 = Mth.sin(seed * 7.3f + i * 11.9f) * jitter;
				float j2 = Mth.cos(seed * 5.7f + i * 17.3f) * jitter;
				pt = pt.add(r.scale(j1)).add(u.scale(j2));
			}
			drawBeamQuad(vc, mat, prev, pt, 0.048f, cr, cg, cb, ca);
			prev = pt;
		}
	}

	/** 0: Colossal ~2.2-block Armored Hammer-Fist Slam + ground fracture shockwave! */
	private void submitVenomFist(State st, PoseStack ps, SubmitNodeCollector collector,
								 Identifier tex, Identifier swirl, float[] pal, float u, float w) {
		float s = st.scale * 1.18f;
		Vec3 fwd = st.flatFwd;
		Vec3 right = safeNorm(fwd.cross(new Vec3(0.0, 1.0, 0.0)), new Vec3(1.0, 0.0, 0.0));
		Vec3 sh = st.rightShoulderRel;

		Vec3 windPos = sh.subtract(fwd.scale(1.15 * s)).add(right.scale(0.55 * s)).add(0.0, 2.05 * s, 0.0);
		Vec3 slamPos = st.targetRel.add(0.0, 0.35 * s, 0.0);

		Vec3 wrist;
		float fistScale;
		if (st.age < 7.0f) {
			float p = easeOutCubic(st.age / 7.0f);
			float shake = Mth.sin(st.age * 5.2f) * 0.08f * p * s;
			wrist = lerpVec(sh, windPos, p).add(right.scale(shake)).add(0.0, shake * 0.6, 0.0);
			fistScale = Mth.lerp(p, 0.4f, 1.18f) * s;
		} else if (st.age < 9.5f) {
			float p = easeInCubic((st.age - 7.0f) / 2.5f);
			wrist = lerpVec(windPos, slamPos, p);
			fistScale = 1.25f * s;
		} else if (st.age < 15.0f) {
			float dt = st.age - 9.5f;
			float shake = Math.max(0.0f, 1.0f - dt / 4.5f) * 0.14f * s;
			wrist = slamPos.add(Mth.sin(st.age * 7.0f) * shake, 0.06 * dt * s, Mth.cos(st.age * 6.5f) * shake);
			fistScale = 1.22f * s;
		} else {
			float r = easeInCubic(Mth.clamp((st.age - 15.0f) / Math.max(1.0f, st.life - 15.0f), 0.0f, 1.0f));
			wrist = lerpVec(slamPos, sh, r);
			fistScale = Mth.lerp(r, 1.18f, 0.3f) * s;
		}

		// Bulging 5-link armored forearm + 3 electric vein lightning strands
		Vec3 midArch = lerpVec(sh, wrist, 0.45f).add(right.scale(0.55 * s)).add(0.0, (st.age < 9.0f ? 0.85 : 0.45) * s, 0.0);
		submitCurvedLimb(sh, midArch, wrist, 5, 0.24f * fistScale, 0.38f * fistScale, tex, swirl, pal, u, w, st.age, ps, collector, 3);

		// Giant squared spiked fist at wrist
		Vec3 fFwd = st.age < 7.5f
				? safeNorm(fwd.scale(0.5).add(0.0, 0.85, 0.0), fwd)
				: (st.age < 16.0f ? safeNorm(fwd.scale(0.45).add(0.0, -0.9, 0.0), fwd) : safeNorm(wrist.subtract(sh), fwd));
		ps.pushPose();
		ps.translate(wrist.x, wrist.y, wrist.z);
		ps.mulPose(buildBasis(fFwd, new Vec3(0.0, 1.0, 0.0)));
		ps.scale(fistScale, fistScale, fistScale);
		submitPartDual(this.fistHead, ps, collector, tex, swirl, u, w);

		// Glowing knuckle spike caps!
		final float cr = pal[0], cg = pal[1], cb = pal[2];
		final float kr = pal[3], kg = pal[4], kb = pal[5];
		collector.order(2).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			float[] kx = {-0.38f, -0.09f, 0.20f, 0.43f};
			for (int i = 0; i < 4; i++) {
				float z0 = 1.44f, z1 = 1.88f + (i == 1 || i == 2 ? 0.12f : 0.0f);
				float y = 0.17f;
				drawTaperSpike(vc, mat, kx[i], y, z0, kx[i], y + 0.05f, z1, 0.085f, cr, cg, cb, 0.96f, kr, kg, kb, 1.0f);
			}
		});
		ps.popPose();

		// Impact fracture shockwave ring & radial lightning cracks!
		if (st.actionTick >= 0 && st.age >= st.actionTick) {
			float dt = st.age - st.actionTick;
			if (dt < 14.0f) {
				final float f = dt / 14.0f;
				final float rOut = (0.8f + easeOutCubic(f) * 4.8f) * st.scale;
				final float rIn = Math.max(0.1f, rOut - 1.35f * (1.0f - f * 0.5f));
				final float al = (1.0f - f) * 0.95f;
				final float ageSnap = st.age;
				ps.pushPose();
				ps.translate(st.targetRel.x, st.targetRel.y + 0.08, st.targetRel.z);
				collector.order(2).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
					Matrix4f mat = pose.pose();
					drawRing(vc, mat, rIn, rOut, 0.04f, 28, ageSnap * 0.12f, cr, cg, cb, al);
					drawRing(vc, mat, Math.max(0.1f, rIn - 0.15f), rIn + 0.35f, 0.10f, 24, -ageSnap * 0.18f, kr, kg, kb, al);
					for (int i = 0; i < 8; i++) {
						float ang = i * (float) (Math.PI * 2.0 / 8.0) + 0.25f;
						Vec3 p0 = new Vec3(Mth.cos(ang) * 0.4, 0.12, Mth.sin(ang) * 0.4);
						Vec3 p1 = new Vec3(Mth.cos(ang) * rOut * 1.12, 0.05, Mth.sin(ang) * rOut * 1.12);
						drawBeamQuad(vc, mat, p0, p1, 0.11f * (1.0f - f * 0.5f), kr, kg, kb, al * 0.92f);
					}
				});
				ps.popPose();
			}
		}
	}

	/** 1: TWO huge curving ~3.8-block Scythe-Axe Forearms sweeping across diagonal X-arcs! */
	private void submitCarnageAxes(State st, PoseStack ps, SubmitNodeCollector collector,
								   Identifier tex, Identifier swirl, float[] pal, float u, float w) {
		float s = st.scale * 1.1f;
		float p = Mth.clamp(st.age / st.life, 0.0f, 1.0f);
		float grow = p < 0.15f ? easeOutCubic(p / 0.15f) : (p > 0.80f ? 1.0f - easeInCubic((p - 0.80f) / 0.20f) : 1.0f);
		if (grow <= 0.03f) return;

		// Two fast crossing sweeps peaking around ticks 7 and 17
		float sweep1 = (st.age < 12.0f) ? Mth.sin(Mth.clamp((st.age - 1.5f) / 10.5f, 0.0f, 1.0f) * (float) Math.PI) : 0.0f;
		float sweep2 = (st.age >= 12.0f) ? Mth.sin(Mth.clamp((st.age - 12.0f) / 10.0f, 0.0f, 1.0f) * (float) Math.PI) : 0.0f;
		float swing = st.age < 12.0f
				? Mth.lerp(easeOutCubic(Mth.clamp(st.age / 9.0f, 0.0f, 1.0f)), -1.25f, 1.15f)
				: Mth.lerp(easeOutCubic(Mth.clamp((st.age - 12.0f) / 9.0f, 0.0f, 1.0f)), 1.25f, -1.15f);
		float slashGlow = Math.max(sweep1, sweep2);

		Vec3 fwd = st.flatFwd;
		float baseYaw = (float) Math.atan2(fwd.x, fwd.z);
		final float cr = pal[0], cg = pal[1], cb = pal[2];
		final float kr = pal[3], kg = pal[4], kb = pal[5];
		final float dr = pal[6], dg = pal[7], db = pal[8];

		for (int side = -1; side <= 1; side += 2) {
			Vec3 sh = side > 0 ? st.rightShoulderRel : st.leftShoulderRel;
			float armYaw = baseYaw + side * (0.28f - swing * 0.72f);
			float armPitch = (side > 0 ? -0.22f : 0.22f) + swing * 0.18f;
			float armRoll = side * (0.55f + (st.age < 12.0f ? 0.15f : -0.15f));

			ps.pushPose();
			ps.translate(sh.x, sh.y, sh.z);
			ps.mulPose(new Matrix4f().rotateY(armYaw).rotateX(armPitch).rotateZ(armRoll));
			ps.scale(grow * s, grow * s, grow * s * 1.48f);
			submitPartDual(this.axeShaft, ps, collector, tex, swirl, u, w);

			// Giant curving crescent scythe-axe blade (~2.6m arc on end of 1.85m shaft -> ~3.8 blk reach!)
			final float trailAl = (0.55f + slashGlow * 0.45f) * grow;
			final int sgn = side;
			collector.order(2).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
				Matrix4f mat = pose.pose();
				int segs = 12;
				for (int i = 0; i < segs; i++) {
					float f0 = i / (float) segs;
					float f1 = (i + 1) / (float) segs;
					float z0 = 0.72f + f0 * 1.98f;
					float z1 = 0.72f + f1 * 1.98f;
					float curve0 = Mth.sin(f0 * (float) Math.PI) * 0.92f + f0 * f0 * 0.55f;
					float curve1 = Mth.sin(f1 * (float) Math.PI) * 0.92f + f1 * f1 * 0.55f;
					float xIn0 = sgn * (0.14f + curve0 * 0.32f);
					float xOut0 = sgn * (0.28f + curve0 * 1.12f);
					float xEdge0 = sgn * (0.36f + curve0 * 1.38f);
					float xIn1 = sgn * (0.14f + curve1 * 0.32f);
					float xOut1 = sgn * (0.28f + curve1 * 1.12f);
					float xEdge1 = sgn * (0.36f + curve1 * 1.38f);

					// Dark armored inner crescent
					quad2(vc, mat, xIn0, 0.0f, z0, xIn1, 0.0f, z1, xOut1, 0.0f, z1, xOut0, 0.0f, z0,
							dr, dg, db, 0.95f * grow, cr, cg, cb, 0.96f * grow);
					// Razor glowing cutting edge
					quad2(vc, mat, xOut0, 0.0f, z0, xOut1, 0.0f, z1, xEdge1, 0.0f, z1, xEdge0, 0.0f, z0,
							cr, cg, cb, trailAl, kr, kg, kb, trailAl);
					// Vertical blade thickness bevel
					quad2(vc, mat, xOut0, -0.06f, z0, xOut1, -0.06f, z1, xOut1, 0.06f, z1, xOut0, 0.06f, z0,
							cr, cg, cb, 0.85f * grow, kr, kg, kb, 0.85f * grow);
				}
			});
			ps.popPose();
		}

		// Dramatic wide X-arc slash ribbon trails during peak swings!
		if (slashGlow > 0.12f) {
			final float al = slashGlow * 0.82f * grow;
			final float rad = 3.55f * s;
			final float tilt = (st.age < 12.0f ? 0.32f : -0.32f);
			ps.pushPose();
			ps.translate(st.chestRel.x, st.chestRel.y + 0.15, st.chestRel.z);
			ps.mulPose(new Matrix4f().rotateY(baseYaw).rotateZ(tilt));
			collector.order(2).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
				Matrix4f mat = pose.pose();
				int segs = 16;
				for (int i = 0; i < segs; i++) {
					float a0 = -1.35f + i * (2.7f / segs);
					float a1 = -1.35f + (i + 1) * (2.7f / segs);
					float rIn = rad * 0.62f;
					float rOut = rad * 1.08f;
					quad2(vc, mat,
							Mth.sin(a0) * rIn, 0.0f, Mth.cos(a0) * rIn,
							Mth.sin(a1) * rIn, 0.0f, Mth.cos(a1) * rIn,
							Mth.sin(a1) * rOut, 0.0f, Mth.cos(a1) * rOut,
							Mth.sin(a0) * rOut, 0.0f, Mth.cos(a0) * rOut,
							cr, cg, cb, al * 0.35f, kr, kg, kb, al);
				}
			});
			ps.popPose();
		}
	}

	/** 2: Bulging grotesque emerald Mortar Claw Arm with flared glowing maw & sharp recoil! */
	private void submitToxinCannon(State st, PoseStack ps, SubmitNodeCollector collector,
								   Identifier tex, Identifier swirl, float[] pal, float u, float w) {
		float s = st.scale * 1.05f;
		float p = Mth.clamp(st.age / st.life, 0.0f, 1.0f);
		float grow = p < 0.25f ? easeOutCubic(p / 0.25f) : (p > 0.78f ? 1.0f - easeInCubic((p - 0.78f) / 0.22f) : 1.0f);
		if (grow <= 0.03f) return;

		float recoil = 0.0f;
		float blastGlow = 0.0f;
		if (st.actionTick >= 0 && st.age >= st.actionTick) {
			float dt = st.age - st.actionTick;
			recoil = (float) Math.exp(-dt * 0.48f) * 0.68f * s;
			blastGlow = Math.max(0.0f, 1.0f - dt / 8.0f);
		}
		float charge = st.age < 8.0f ? (st.age / 8.0f) : blastGlow;
		float bloat = 1.0f + charge * 0.20f + Mth.sin(st.age * 0.9f) * 0.04f;

		Vec3 fwd = st.localFp ? st.camLook : st.aimDir;
		Vec3 sh = st.rightShoulderRel.subtract(fwd.scale(recoil * 0.55));
		ps.pushPose();
		ps.translate(sh.x, sh.y, sh.z);
		ps.mulPose(buildBasis(fwd, new Vec3(0.0, 1.0, 0.0)));
		ps.translate(0.0f, 0.0f, -recoil * 0.45f);
		ps.scale(grow * s * bloat, grow * s * bloat, grow * s * (1.15f - recoil * 0.2f));
		submitPartDual(this.cannonBarrel, ps, collector, tex, swirl, u, w);

		// Glowing bubbling acid energy core & barrel muzzle rings!
		final float cr = pal[0], cg = pal[1], cb = pal[2];
		final float kr = pal[3], kg = pal[4], kb = pal[5];
		final float ch = charge;
		final float bl = blastGlow;
		final float ageSnap = st.age;
		collector.order(2).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			// Glowing bio-tank strips along flanks
			drawBeamQuad(vc, mat, new Vec3(-0.62, 0.0, 0.05), new Vec3(-0.62, 0.0, 0.65), 0.11f, cr, cg, cb, 0.9f);
			drawBeamQuad(vc, mat, new Vec3(0.62, 0.0, 0.05), new Vec3(0.62, 0.0, 0.65), 0.11f, cr, cg, cb, 0.9f);
			// Glowing acid core deep inside the flared maw!
			Matrix4f ringM = new Matrix4f(mat).translate(0.0f, 0.0f, 1.02f).rotateX((float) (Math.PI * 0.5));
			drawRing(vc, ringM, 0.05f, 0.42f * (0.75f + ch * 0.55f), 0.0f, 16, ageSnap * 0.28f, kr, kg, kb, 0.94f);
			drawRing(vc, ringM, 0.34f, 0.68f * (0.8f + ch * 0.4f), 0.22f, 18, -ageSnap * 0.22f, cr, cg, cb, 0.85f);
			if (bl > 0.05f) {
				float er = (0.65f + (1.0f - bl) * 1.65f);
				drawRing(vc, ringM, Math.max(0.1f, er - 0.32f), er, 0.55f + (1.0f - bl) * 0.9f, 20, ageSnap * 0.35f, kr, kg, kb, bl * 0.92f);
			}
		});
		ps.popPose();
	}

	/** 3: Colossal ~5.5-block Wingspan Anti-Venom Crystal-Feathered Wings + Shoulder Gauntlets + Halo! */
	private void submitAntiVenomWings(State st, PoseStack ps, SubmitNodeCollector collector,
									  Identifier tex, Identifier swirl, float[] pal, float u, float w) {
		float s = st.scale * 1.08f;
		float p = Mth.clamp(st.age / st.life, 0.0f, 1.0f);
		float open = p < 0.18f ? easeOutCubic(p / 0.18f) : (p > 0.82f ? 1.0f - easeInCubic((p - 0.82f) / 0.18f) : 1.0f);
		if (open <= 0.03f) return;

		float flap = Mth.sin(st.age * 0.22f) * 0.18f;
		float baseYaw = (float) Math.atan2(st.flatFwd.x, st.flatFwd.z);
		final float cr = pal[0], cg = pal[1], cb = pal[2];
		final float kr = pal[3], kg = pal[4], kb = pal[5];

		// Back-mounted anchor + rotating radiant halo ring!
		ps.pushPose();
		ps.translate(st.backRel.x, st.backRel.y, st.backRel.z);
		ps.mulPose(new Matrix4f().rotateY(baseYaw));
		ps.scale(open * s, open * s, open * s);

		// Rotating double golden-white halo behind shoulders!
		final float haloRot = st.age * 0.14f;
		final float haloAl = open * 0.88f;
		collector.order(2).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f hm = new Matrix4f(pose.pose()).translate(0.0f, 0.65f, -0.35f).rotateX((float) (Math.PI * 0.5));
			drawRing(vc, hm, 0.92f, 1.18f, 0.0f, 24, haloRot, cr, cg, cb, haloAl);
			drawRing(vc, hm, 1.24f, 1.40f, 0.06f, 20, -haloRot * 1.4f, kr, kg, kb, haloAl * 0.85f);
		});

		// Left & Right Sweeping 3-Segment Wings (~2.75m each -> ~5.5m total wingspan, fanning OUT & BACK behind shoulders!)
		for (int side = -1; side <= 1; side += 2) {
			ps.pushPose();
			ps.translate(side * 0.28f, 0.18f, -0.10f);
			ps.mulPose(new Matrix4f()
					.rotateY(side * (2.05f - flap * 0.35f))
					.rotateZ(side * (0.18f - flap * 0.35f)));

			// 3 articulated armored bone-arm struts arching UP, OUT & BACK!
			float[] segYaw = {-0.12f, -0.18f, -0.24f};
			float[] segPitch = {-0.58f, 0.24f, 0.42f};
			float[] segLen = {0.95f, 1.10f, 0.90f};
			for (int k = 0; k < 3; k++) {
				ps.mulPose(new Matrix4f().rotateY(side * segYaw[k]).rotateX(segPitch[k]));
				ps.pushPose();
				ps.scale(1.0f - k * 0.18f, 1.0f - k * 0.18f, segLen[k]);
				submitPartDual(this.wingBone, ps, collector, tex, swirl, u, w);
				ps.popPose();

				// Crystal-feather blades fanning down from every wing joint!
				final int joint = k;
				final int sgn = side;
				collector.order(2).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
					Matrix4f mat = pose.pose();
					int blades = joint == 2 ? 3 : 2;
					for (int b = 0; b < blades; b++) {
						float zPos = 0.28f + b * 0.36f;
						float fLen = (joint == 2 ? 1.85f : (joint == 1 ? 2.15f : 1.55f)) - b * 0.18f;
						float fw = 0.22f - b * 0.02f;
						float spreadX = sgn * (0.25f + b * 0.18f);
						float dropY = -fLen;
						float sweepZ = 0.35f * b;
						quad2(vc, mat,
								0.0f, 0.0f, zPos - fw,
								0.0f, 0.0f, zPos + fw,
								spreadX, dropY * 0.55f, zPos + sweepZ + fw * 0.5f,
								spreadX, dropY * 0.55f, zPos + sweepZ - fw * 0.5f,
								kr, kg, kb, 0.92f * open, cr, cg, cb, 0.95f * open);
						quad2(vc, mat,
								spreadX, dropY * 0.55f, zPos + sweepZ - fw * 0.5f,
								spreadX, dropY * 0.55f, zPos + sweepZ + fw * 0.5f,
								spreadX * 1.4f, dropY, zPos + sweepZ + 0.18f,
								spreadX * 1.4f, dropY, zPos + sweepZ + 0.18f,
								cr, cg, cb, 0.94f * open, kr, kg, kb, 0.96f * open);
					}
				});
				ps.translate(0.0f, 0.0f, segLen[k] * 0.92f);
			}
			ps.popPose();
		}
		ps.popPose();

		// Radiant shoulder gauntlets (visible framing flanks in 1st person too!)
		for (int side = -1; side <= 1; side += 2) {
			Vec3 sh = side > 0 ? st.rightShoulderRel : st.leftShoulderRel;
			ps.pushPose();
			ps.translate(sh.x, sh.y, sh.z);
			ps.mulPose(new Matrix4f().rotateY(baseYaw).rotateX(0.25f));
			ps.scale(open * s * 0.52f, open * s * 0.52f, open * s * 0.58f);
			submitPartDual(this.wingBone, ps, collector, tex, swirl, u, w);
			ps.popPose();
		}
	}

	/** 4: Twin colossal curving violet-black Shadow Scythes erupting from a jagged spinning Rift Vortex! */
	private void submitPhantomScythes(State st, PoseStack ps, SubmitNodeCollector collector,
									  Identifier tex, Identifier swirl, float[] pal, float u, float w) {
		float s = st.scale * 1.12f;
		float p = Mth.clamp(st.age / st.life, 0.0f, 1.0f);
		float open = p < 0.18f ? easeOutCubic(p / 0.18f) : (p > 0.72f ? 1.0f - easeInCubic((p - 0.72f) / 0.28f) : 1.0f);
		if (open <= 0.03f) return;

		final float cr = pal[0], cg = pal[1], cb = pal[2];
		final float kr = pal[3], kg = pal[4], kb = pal[5];
		final float dr = pal[6], dg = pal[7], db = pal[8];

		ps.pushPose();
		ps.mulPose(buildBasis(st.aimDir, new Vec3(0.0, 1.0, 0.0)));

		// Spinning jagged Void Rift Vortex Portal
		final float ageSnap = st.age;
		collector.order(2).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			float coreR = 1.9f * s * open;
			for (int i = 0; i < 10; i++) {
				float a0 = ageSnap * 0.28f + i * (float) (Math.PI * 2.0 / 10.0);
				float a1 = a0 + 0.42f;
				float tipR = coreR * (1.38f + (i % 2) * 0.34f);
				quad2(vc, mat,
						0.0f, 0.0f, -0.02f,
						Mth.cos(a0) * coreR * 0.72f, Mth.sin(a0) * coreR * 0.72f, 0.02f,
						Mth.cos(a0 + 0.22f) * tipR, Mth.sin(a0 + 0.22f) * tipR, -0.05f,
						Mth.cos(a1) * coreR * 0.56f, Mth.sin(a1) * coreR * 0.56f, 0.04f,
						dr, dg, db, open * 0.96f, cr, cg, cb, open * 0.90f);
			}
			Matrix4f rm = new Matrix4f(mat).rotateX((float) (Math.PI * 0.5));
			drawRing(vc, rm, coreR * 0.85f, coreR * 1.28f, 0.0f, 24, ageSnap * 0.32f, kr, kg, kb, open * 0.92f);
			drawRing(vc, rm, coreR * 1.18f, coreR * 1.54f, 0.12f, 20, -ageSnap * 0.24f, cr, cg, cb, open * 0.76f);
		});

		// Twin Shadow Scythes cross-slashing out of the rift!
		float slashP = st.age < 7.0f
				? easeInCubic(st.age / 7.0f)
				: (st.age < 13.0f ? 1.0f : 1.0f - easeInCubic(Mth.clamp((st.age - 13.0f) / 13.0f, 0.0f, 1.0f)));
		float slashSweep = Mth.lerp(slashP, -0.95f, 1.05f);
		float lungeZ = Mth.lerp(slashP, -0.4f, 1.45f) * s;

		for (int side = -1; side <= 1; side += 2) {
			ps.pushPose();
			ps.translate(side * (1.25f - slashP * 0.48f) * s, side * 0.28f * s, lungeZ);
			ps.mulPose(new Matrix4f()
					.rotateY(-side * (0.45f - slashSweep * 0.55f))
					.rotateZ(side * 0.52f));
			ps.scale(open * s, open * s, open * s * 1.38f);
			submitPartDual(this.axeShaft, ps, collector, tex, swirl, u, w);

			final int sgn = side;
			final float blAl = open * (0.72f + slashP * 0.28f);
			collector.order(2).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
				Matrix4f mat = pose.pose();
				int segs = 12;
				for (int i = 0; i < segs; i++) {
					float f0 = i / (float) segs;
					float f1 = (i + 1) / (float) segs;
					float z0 = 0.72f + f0 * 2.25f;
					float z1 = 0.72f + f1 * 2.25f;
					float c0 = Mth.sin(f0 * (float) Math.PI) * 1.08f + f0 * f0 * 0.42f;
					float c1 = Mth.sin(f1 * (float) Math.PI) * 1.08f + f1 * f1 * 0.42f;
					quad2(vc, mat,
							sgn * (0.12f + c0 * 0.25f), 0.0f, z0,
							sgn * (0.12f + c1 * 0.25f), 0.0f, z1,
							sgn * (0.34f + c1 * 1.25f), 0.0f, z1,
							sgn * (0.34f + c0 * 1.25f), 0.0f, z0,
							dr, dg, db, blAl, cr, cg, cb, blAl);
					quad2(vc, mat,
							sgn * (0.34f + c0 * 1.25f), 0.0f, z0,
							sgn * (0.34f + c1 * 1.25f), 0.0f, z1,
							sgn * (0.42f + c1 * 1.52f), 0.0f, z1,
							sgn * (0.42f + c0 * 1.52f), 0.0f, z0,
							cr, cg, cb, blAl, kr, kg, kb, blAl);
				}
			});
			ps.popPose();
		}
		ps.popPose();
	}

	/** 5: Interlocking ribbed 3D Chitin Armor Cocoon + writhing tendrils + translucent inner shield! */
	private void submitArmorCocoon(State st, PoseStack ps, SubmitNodeCollector collector,
								   Identifier tex, Identifier swirl, float[] pal, float u, float w) {
		float p = Mth.clamp(st.age / st.life, 0.0f, 1.0f);
		float grow = st.age < 6.0f ? easeOutCubic(st.age / 6.0f) : 1.0f;
		float burst = st.age > st.life - 4.0f ? (st.age - (st.life - 4.0f)) / 4.0f : 0.0f;
		float breath = 1.0f + Mth.sin(st.age * 0.22f) * 0.035f;
		float rad = (st.casterWidth * 0.85f + 0.78f + burst * 1.85f) * grow * breath;
		float hMid = st.casterHeight * 0.56f;
		float hScale = (st.casterHeight * 0.62f + 0.28f) * grow * (1.0f - burst * 0.2f);
		float alpha = (1.0f - burst * 0.85f);

		final float cr = pal[0], cg = pal[1], cb = pal[2];
		final float kr = pal[3], kg = pal[4], kb = pal[5];
		final boolean fp = st.localFp;

		ps.pushPose();
		ps.translate(st.casterRel.x, st.casterRel.y + hMid, st.casterRel.z);

		// 10 interlocking curved 3D chitin-shell ribs (skip direct front-center rib in 1st person!)
		for (int i = 0; i < 10; i++) {
			float ang = i * (float) (Math.PI * 2.0 / 10.0) + st.age * 0.015f;
			float rx = Mth.cos(ang);
			float rz = Mth.sin(ang);
			if (fp && (rx * st.camLook.x + rz * st.camLook.z) > 0.62) {
				continue; // Keep center sightline crisp in first-person!
			}
			ps.pushPose();
			ps.translate(rx * rad, 0.0f, rz * rad);
			ps.mulPose(new Matrix4f().rotateY((float) Math.atan2(rx, rz)));
			ps.scale(0.85f * grow, hScale * 0.58f, 0.88f * grow);
			submitPartDual(this.chitinRib, ps, collector, tex, swirl, u, w);
			ps.popPose();
		}

		// 8 criss-crossing writhing spiral tendril ribbons + semi-translucent inner energy shield dome!
		final float radF = rad;
		final float hF = hScale;
		final float ageSnap = st.age;
		final float shieldAl = (fp ? 0.16f : 0.30f) * alpha;
		collector.order(2).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			// Inner faceted translucent egg shield
			int segs = 14;
			int rings = 6;
			for (int r = 0; r < rings; r++) {
				float p0 = (float) (-Math.PI * 0.45 + Math.PI * 0.92 * r / rings);
				float p1 = (float) (-Math.PI * 0.45 + Math.PI * 0.92 * (r + 1) / rings);
				for (int i = 0; i < segs; i++) {
					float t0 = (float) (Math.PI * 2.0 * i / segs) + ageSnap * 0.03f;
					float t1 = (float) (Math.PI * 2.0 * (i + 1) / segs) + ageSnap * 0.03f;
					float r0 = Mth.cos(p0) * radF * 0.94f, y0 = Mth.sin(p0) * hF * 1.15f;
					float r1 = Mth.cos(p1) * radF * 0.94f, y1 = Mth.sin(p1) * hF * 1.15f;
					quad2(vc, mat,
							Mth.cos(t0) * r0, y0, Mth.sin(t0) * r0,
							Mth.cos(t1) * r0, y0, Mth.sin(t1) * r0,
							Mth.cos(t1) * r1, y1, Mth.sin(t1) * r1,
							Mth.cos(t0) * r1, y1, Mth.sin(t0) * r1,
							cr, cg, cb, shieldAl, kr, kg, kb, shieldAl * 0.65f);
				}
			}
			// 8 criss-crossing writhing tendril coils
			for (int strand = 0; strand < 8; strand++) {
				float dir = (strand % 2 == 0) ? 1.0f : -1.0f;
				float phase = strand * 0.785f + ageSnap * 0.04f * dir;
				Vec3 prev = null;
				for (int step = 0; step <= 10; step++) {
					float t = step / 10.0f;
					float phi = (t - 0.5f) * (float) Math.PI * 0.92f;
					float theta = phase + t * 2.8f * dir;
					float rr = Mth.cos(phi) * radF * 1.06f;
					Vec3 cur = new Vec3(Mth.cos(theta) * rr, Mth.sin(phi) * hF * 1.12f, Mth.sin(theta) * rr);
					if (prev != null) {
						drawBeamQuad(vc, mat, prev, cur, 0.055f * grow,
								strand % 2 == 0 ? cr : kr, strand % 2 == 0 ? cg : kg, strand % 2 == 0 ? cb : kb, alpha * 0.88f);
					}
					prev = cur;
				}
			}
		});
		ps.popPose();
	}

	/** 6: 12-link undulating tapered 3D Grapple Whip-Cable + 3-prong barbed grappling claw! */
	private void submitGrappleTendril(State st, PoseStack ps, SubmitNodeCollector collector,
									  Identifier tex, Identifier swirl, float[] pal, float u, float w) {
		float p = Mth.clamp(st.age / st.life, 0.0f, 1.0f);
		float reach = st.age < 3.0f ? easeOutCubic(st.age / 3.0f) : 1.0f;
		float fade = p > 0.75f ? 1.0f - (p - 0.75f) / 0.25f : 1.0f;
		if (fade <= 0.04f) return;

		Vec3 p0 = st.rightShoulderRel;
		Vec3 fullEnd = st.targetRel;
		Vec3 pEnd = lerpVec(p0, fullEnd, reach);
		Vec3 delta = pEnd.subtract(p0);
		double span = Math.max(0.2, delta.length());
		Vec3 dir = delta.scale(1.0 / span);
		Vec3 side = safeNorm(dir.cross(new Vec3(0.0, 1.0, 0.0)), new Vec3(1.0, 0.0, 0.0));
		Vec3 up = safeNorm(side.cross(dir), new Vec3(0.0, 1.0, 0.0));

		float sag = (p < 0.35f ? 0.8f : -0.35f) * fade;
		int links = 12;
		Vec3[] pts = new Vec3[links + 1];
		for (int i = 0; i <= links; i++) {
			float t = i / (float) links;
			float wave = Mth.sin(t * (float) Math.PI * 3.0f - st.age * 0.65f) * 0.22f * fade * Mth.sin(t * (float) Math.PI);
			pts[i] = lerpVec(p0, pEnd, t)
					.add(up.scale(Mth.sin(t * (float) Math.PI) * sag + wave * 0.6f))
					.add(side.scale(wave));
		}

		for (int i = 0; i < links; i++) {
			Vec3 a = pts[i], b = pts[i + 1];
			Vec3 mid = a.add(b).scale(0.5);
			Vec3 seg = b.subtract(a);
			float segLen = (float) Math.max(0.08, seg.length());
			float yaw = (float) Math.atan2(seg.x, seg.z);
			float pitch = (float) -Math.atan2(seg.y, Math.hypot(seg.x, seg.z));
			float t = (i + 0.5f) / links;
			float thick = Mth.lerp(t, 0.92f, 0.42f) * st.scale * fade;

			ps.pushPose();
			ps.translate(mid.x, mid.y, mid.z);
			ps.mulPose(new Matrix4f().rotateY(yaw).rotateX(pitch));
			ps.scale(thick, thick, segLen * 1.15f);
			submitPartDual(this.segThick, ps, collector, tex, swirl, u, w);
			ps.popPose();
		}

		// 2 spiraling glowing vein cables + 3-prong barbed grappling claw clamped onto targetPos!
		final float cr = pal[0], cg = pal[1], cb = pal[2];
		final float kr = pal[3], kg = pal[4], kb = pal[5];
		final float ageSnap = st.age;
		final Vec3[] ptsSnap = pts;
		final Vec3 clawPos = pEnd;
		final Vec3 sideS = side, upS = up, dirS = dir;
		final float fS = fade;
		final float sc = st.scale;
		collector.order(2).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			for (int strand = 0; strand < 2; strand++) {
				Vec3 prev = null;
				for (int i = 0; i <= links; i++) {
					float t = i / (float) links;
					float ang = strand * (float) Math.PI + t * 9.0f + ageSnap * 0.35f;
					float r = Mth.lerp(t, 0.24f, 0.12f) * sc * fS;
					Vec3 cur = ptsSnap[i].add(sideS.scale(Mth.cos(ang) * r)).add(upS.scale(Mth.sin(ang) * r));
					if (prev != null) {
						drawBeamQuad(vc, mat, prev, cur, 0.045f * sc * fS,
								strand == 0 ? cr : kr, strand == 0 ? cg : kg, strand == 0 ? cb : kb, fS * 0.92f);
					}
					prev = cur;
				}
			}
			// 3-prong barbed grappling claw!
			Matrix4f cm = new Matrix4f(mat).translate((float) clawPos.x, (float) clawPos.y, (float) clawPos.z)
					.mul(buildBasis(dirS, new Vec3(0.0, 1.0, 0.0)));
			for (int pr = 0; pr < 3; pr++) {
				float a = pr * (float) (Math.PI * 2.0 / 3.0) + 0.3f;
				float rx = Mth.cos(a) * 0.52f * sc;
				float ry = Mth.sin(a) * 0.52f * sc;
				drawTaperSpike(vc, cm, 0.0f, 0.0f, -0.18f * sc, rx, ry, 0.42f * sc, 0.11f * sc * fS, cr, cg, cb, fS, kr, kg, kb, fS);
				drawTaperSpike(vc, cm, rx, ry, 0.42f * sc, rx * 0.65f, ry * 0.65f, -0.25f * sc, 0.07f * sc * fS, kr, kg, kb, fS, cr, cg, cb, fS);
			}
		});
	}

	/** 7: Terrifying ~2.4-block unhinged 3D Devour Maw with bone fangs, crimson throat & snapping tongue! */
	private void submitDevourMaw(State st, PoseStack ps, SubmitNodeCollector collector,
								 Identifier tex, Identifier swirl, float[] pal, float u, float w) {
		float s = st.scale * 1.15f;
		Vec3 base = st.chestRel;
		Vec3 lungeTarget = st.targetRel;
		Vec3 toTgt = safeNorm(lungeTarget.subtract(base), st.aimDir);

		// Cap lunge length so it always looks massive & attached smoothly
		Vec3 maxReach = base.add(toTgt.scale(Math.min(5.2 * s, Math.max(2.0 * s, lungeTarget.subtract(base).length() - 0.55 * s))));

		Vec3 headPos;
		float jawOpen; // radians
		float biteFlash = 0.0f;
		float gulpBulge = 0.0f;
		if (st.age < 7.0f) {
			float p = easeOutCubic(st.age / 7.0f);
			headPos = lerpVec(base, maxReach, p);
			jawOpen = Mth.lerp(p, 0.15f, 1.18f); // Unhinges WIDE (~68 deg!)
		} else if (st.age < 9.0f) {
			float p = easeInCubic((st.age - 7.0f) / 2.0f);
			headPos = maxReach.add(toTgt.scale(0.35 * s * p));
			jawOpen = Mth.lerp(p, 1.18f, -0.10f); // VIOLENT CHOMP SHUT!
			biteFlash = p;
		} else {
			float dt = st.age - 9.0f;
			float rp = Mth.clamp(dt / Math.max(1.0f, st.life - 9.0f), 0.0f, 1.0f);
			float shake = Math.max(0.0f, 1.0f - rp * 1.6f) * 0.22f * s;
			Vec3 side = safeNorm(toTgt.cross(new Vec3(0.0, 1.0, 0.0)), new Vec3(1.0, 0.0, 0.0));
			headPos = lerpVec(maxReach, base, easeInCubic(rp))
					.add(side.scale(Mth.sin(st.age * 5.8f) * shake))
					.add(0.0, Mth.cos(st.age * 6.4f) * shake * 0.7f, 0.0);
			jawOpen = (st.flag == 1 ? 0.05f : 0.12f) + Math.abs(Mth.sin(st.age * 0.9f)) * 0.18f * (1.0f - rp);
			gulpBulge = st.flag == 1 ? rp : 0.0f;
			biteFlash = Math.max(0.0f, 1.0f - dt / 5.0f);
		}

		// 3 thick twisting neck tendrils (middle swells with swallowed prey on FULL DEVOUR!)
		Vec3 right = safeNorm(toTgt.cross(new Vec3(0.0, 1.0, 0.0)), new Vec3(1.0, 0.0, 0.0));
		Vec3 up = safeNorm(right.cross(toTgt), new Vec3(0.0, 1.0, 0.0));
		for (int t = -1; t <= 1; t++) {
			Vec3 p0 = base.add(right.scale(t * 0.34 * s)).add(up.scale(t == 0 ? 0.0 : -0.18 * s));
			Vec3 mid = lerpVec(p0, headPos, 0.5f)
					.add(right.scale(t * 0.42 * s + Mth.sin(st.age * 0.7f + t) * 0.12))
					.add(up.scale(t == 0 ? 0.22 * s : -0.25 * s));
			float radBoost = (t == 0 && st.flag == 1) ? (1.0f + Mth.sin(gulpBulge * (float) Math.PI) * 0.55f) : 1.0f;
			submitCurvedLimb(p0, mid, headPos, 4, 0.20f * s * radBoost, 0.32f * s * radBoost, tex, swirl, pal, u, w, st.age + t * 2.0f, ps, collector, 1);
		}

		// Unhinged sculpted Upper & Lower Jaws + 14 razor bone fangs + crimson throat + snapping curled tongue!
		ps.pushPose();
		ps.translate(headPos.x, headPos.y, headPos.z);
		ps.mulPose(buildBasis(toTgt, new Vec3(0.0, 1.0, 0.0)));
		ps.scale(s * 1.12f, s * 1.12f, s * 1.12f);

		// Upper Jaw (lifts UP via -rotateX, fangs point DOWN into prey!)
		ps.pushPose();
		ps.mulPose(new Matrix4f().rotateX(-jawOpen * 0.55f));
		submitPartDual(this.mawUpper, ps, collector, tex, swirl, u, w);
		collector.order(2).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			// 7 curved razor upper bone fangs!
			float[] fx = {-0.50f, -0.34f, -0.17f, 0.0f, 0.17f, 0.34f, 0.50f};
			float[] fz = {0.72f, 0.94f, 1.10f, 1.18f, 1.10f, 0.94f, 0.72f};
			for (int i = 0; i < 7; i++) {
				float fl = (i == 1 || i == 5) ? 0.52f : (i == 3 ? 0.34f : 0.42f);
				drawTaperSpike(vc, mat, fx[i], -0.02f, fz[i], fx[i] * 0.92f, -fl, fz[i] + 0.08f,
						0.072f, 0.96f, 0.94f, 0.88f, 0.98f, 1.0f, 1.0f, 1.0f, 1.0f);
			}
		});
		ps.popPose();

		// Lower Mandible Jaw (drops DOWN via +rotateX, fangs point UP into prey!)
		ps.pushPose();
		ps.mulPose(new Matrix4f().rotateX(jawOpen * 0.62f));
		submitPartDual(this.mawLower, ps, collector, tex, swirl, u, w);
		collector.order(2).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			// 7 curved razor lower bone fangs!
			float[] fx = {-0.46f, -0.30f, -0.15f, 0.0f, 0.15f, 0.30f, 0.46f};
			float[] fz = {0.68f, 0.90f, 1.05f, 1.12f, 1.05f, 0.90f, 0.68f};
			for (int i = 0; i < 7; i++) {
				float fl = (i == 1 || i == 5) ? 0.48f : (i == 3 ? 0.30f : 0.38f);
				drawTaperSpike(vc, mat, fx[i], 0.02f, fz[i], fx[i] * 0.92f, fl, fz[i] + 0.08f,
						0.068f, 0.95f, 0.92f, 0.86f, 0.98f, 1.0f, 1.0f, 1.0f, 1.0f);
			}
		});
		ps.popPose();

		// Glowing crimson interior throat cavern + snapping curled whip-tongue + chomp flash ring!
		final float tongueWave = Mth.sin(st.age * 0.95f) * 0.25f;
		final float openSnap = Mth.clamp(jawOpen, 0.0f, 1.2f);
		final float bf = biteFlash;
		final float cr = pal[0], cg = pal[1], cb = pal[2];
		collector.order(2).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
			Matrix4f mat = pose.pose();
			// Deep glowing crimson throat cavern box
			quad2(vc, mat, -0.45f, -0.30f, 0.15f, 0.45f, -0.30f, 0.15f, 0.45f, 0.30f, 0.15f, -0.45f, 0.30f, 0.15f,
					0.82f, 0.04f, 0.12f, 0.94f, 1.0f, 0.28f, 0.32f, 0.96f);
			quad2(vc, mat, -0.45f, -0.30f, 0.15f, 0.45f, -0.30f, 0.15f, 0.56f, -0.36f, 0.88f, -0.56f, -0.36f, 0.88f,
					0.65f, 0.02f, 0.08f, 0.88f, 0.95f, 0.18f, 0.22f, 0.82f);
			// Snapping curled whip-tongue lashing outward when jaw opens!
			if (openSnap > 0.22f) {
				Vec3 prev = new Vec3(0.0, 0.06, 0.25);
				for (int i = 1; i <= 7; i++) {
					float t = i / 7.0f;
					Vec3 cur = new Vec3(
							tongueWave * t * t * 1.4f,
							0.08f - Mth.sin(t * (float) Math.PI * 1.25f) * 0.28f + t * 0.12f,
							0.25f + t * (1.55f + openSnap * 0.55f));
					drawBeamQuad(vc, mat, prev, cur, Mth.lerp(t, 0.16f, 0.055f), 0.94f, 0.10f, 0.20f, 0.95f);
					prev = cur;
				}
			}
			// Violent bite impact flash ring
			if (bf > 0.04f) {
				Matrix4f rm = new Matrix4f(mat).translate(0.0f, 0.0f, 1.05f).rotateX((float) (Math.PI * 0.5));
				float rr = 0.65f + (1.0f - bf) * 1.6f;
				drawRing(vc, rm, Math.max(0.1f, rr - 0.35f), rr, 0.0f, 20, bf * 3.0f, 1.0f, 0.22f, 0.28f, bf * 0.95f);
				drawRing(vc, rm, Math.max(0.1f, rr - 0.15f), rr + 0.22f, 0.06f, 20, -bf * 2.5f, cr, cg, cb, bf * 0.8f);
			}
		});
		ps.popPose();
	}

	private void submitCurvedLimb(Vec3 p0, Vec3 p1, Vec3 p2, int links, float rStart, float rEnd,
								  Identifier tex, Identifier swirl, float[] pal, float u, float w, float age,
								  PoseStack ps, SubmitNodeCollector collector, int veinStrands) {
		Vec3[] pts = new Vec3[links + 1];
		for (int i = 0; i <= links; i++) {
			float t = i / (float) links;
			float it = 1.0f - t;
			pts[i] = p0.scale(it * it).add(p1.scale(2.0f * it * t)).add(p2.scale(t * t));
		}
		for (int i = 0; i < links; i++) {
			Vec3 a = pts[i], b = pts[i + 1];
			Vec3 mid = a.add(b).scale(0.5);
			Vec3 seg = b.subtract(a);
			float segLen = (float) Math.max(0.08, seg.length());
			float yaw = (float) Math.atan2(seg.x, seg.z);
			float pitch = (float) -Math.atan2(seg.y, Math.hypot(seg.x, seg.z));
			float tm = (i + 0.5f) / links;
			float bulge = 1.0f + 0.38f * Mth.sin(tm * (float) Math.PI);
			float rad = Mth.lerp(tm, rStart, rEnd) * bulge / 0.1875f; // segThick half-width = 3/16 = 0.1875

			ps.pushPose();
			ps.translate(mid.x, mid.y, mid.z);
			ps.mulPose(new Matrix4f().rotateY(yaw).rotateX(pitch));
			ps.scale(rad, rad, segLen * 1.18f);
			submitPartDual(this.segThick, ps, collector, tex, swirl, u, w);
			ps.popPose();
		}

		if (veinStrands > 0) {
			final Vec3 dir = safeNorm(p2.subtract(p0), new Vec3(0.0, 0.0, 1.0));
			final Vec3 side = safeNorm(dir.cross(new Vec3(0.0, 1.0, 0.0)), new Vec3(1.0, 0.0, 0.0));
			final Vec3 up = safeNorm(side.cross(dir), new Vec3(0.0, 1.0, 0.0));
			final float cr = pal[0], cg = pal[1], cb = pal[2];
			final float kr = pal[3], kg = pal[4], kb = pal[5];
			final float ageSnap = age;
			final Vec3[] ptsSnap = pts;
			collector.order(2).submitCustomGeometry(ps, RenderTypes.lightning(), (pose, vc) -> {
				Matrix4f mat = pose.pose();
				for (int s = 0; s < veinStrands; s++) {
					float phase = s * 2.094f + ageSnap * 0.24f;
					Vec3 prev = null;
					for (int i = 0; i <= links; i++) {
						float t = i / (float) links;
						float ang = phase + t * 5.8f;
						float rr = Mth.lerp(t, rStart, rEnd) * 1.28f;
						Vec3 cur = ptsSnap[i].add(side.scale(Mth.cos(ang) * rr)).add(up.scale(Mth.sin(ang) * rr));
						if (prev != null) {
							drawBeamQuad(vc, mat, prev, cur, 0.048f,
									s == 0 ? kr : cr, s == 0 ? kg : cg, s == 0 ? kb : cb, 0.88f);
						}
						prev = cur;
					}
				}
			});
		}
	}

	private static void submitPartDual(ModelPart part, PoseStack ps, SubmitNodeCollector collector,
									   Identifier tex, Identifier swirl, float u, float w) {
		collector.order(0).submitModelPart(part, ps, RenderTypes.entityCutout(tex), FULL_BRIGHT, OverlayTexture.NO_OVERLAY, null);
		ps.pushPose();
		ps.scale(1.04f, 1.04f, 1.02f);
		collector.order(1).submitModelPart(part, ps, RenderTypes.energySwirl(swirl, u, w), FULL_BRIGHT, OverlayTexture.NO_OVERLAY, null);
		ps.popPose();
	}

	private static void drawTaperSpike(VertexConsumer vc, Matrix4f mat,
									   float bx, float by, float bz,
									   float tx, float ty, float tz, float w,
									   float r0, float g0, float b0, float a0,
									   float r1, float g1, float b1, float a1) {
		Vec3 d = new Vec3(tx - bx, ty - by, tz - bz);
		if (d.lengthSqr() < 1.0E-6) return;
		Vec3 up = Math.abs(d.normalize().y) > 0.9 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
		Vec3 s = d.cross(up).normalize().scale(w);
		Vec3 p = d.cross(s).normalize().scale(w);
		float[] ox = {(float) -s.x, (float) p.x, (float) s.x, (float) -p.x};
		float[] oy = {(float) -s.y, (float) p.y, (float) s.y, (float) -p.y};
		float[] oz = {(float) -s.z, (float) p.z, (float) s.z, (float) -p.z};
		for (int i = 0; i < 4; i++) {
			int j = (i + 1) & 3;
			quad2(vc, mat,
					bx + ox[i], by + oy[i], bz + oz[i],
					bx + ox[j], by + oy[j], bz + oz[j],
					tx, ty, tz, tx, ty, tz,
					r0, g0, b0, a0, r1, g1, b1, a1);
		}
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
