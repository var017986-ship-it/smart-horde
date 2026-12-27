package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.SymbioteHostState;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;

/**
 * UNIVERSAL PER-SPECIES 3D Symbiote Host RenderLayer (v1.8.0):
 * - Dedicated 256x256 organic wet muscle / chitin / bone / membrane / bio-sac UV atlases (symbiote_mob_*).
 * - Sculpted multi-segment tapered curved anatomy attached tightly to every host's real MC geometry:
 *     * ZOMBIE:        Venom mask + hinged jaw + mutated blade-arm w/ 3 scythe claws + dorsal spine-fins + 2 S-whips
 *     * SPIDER:        6-eyed chitin crest + curved fangs + glowing dorsal brood-sac + 4 Iron-Spider scythes
 *     * VILLAGER:      Predator mask/nose-ridge + hinged jaw + swept royal collar/hood + 4 winged cloak-tendrils
 *     * GIGA:          (BuffVillager) Tiny fierce mask + giant curved demon horns + spiked pauldrons + chest core + 6 whips
 *     * GOLEM:         IronGolem-fitted titan horns, shoulder armor, chest core, 6 whips
 *     * SCIENTIST:     ZombieScientist-fitted dome mask, yoke pauldrons, 6 whips around tanks
 *     * COW:           Skull mask + jaw + curved bull-horns + armored hump + clinging ribs + 2 lunge-whips + tail-whip
 *     * CHICKEN:       Raptor mask + toothed beak + curved crest + articulated bat-harpy membrane wings + tail-scythes
 *     * SHEEP:         Ram-horned mask + split-open infected fleece + 8 curved thorny rib-quills + 2 coiled whips
 *     * PIG:           Skull mask + jaw + sweeping curved boar tusks + armored hump + 5 spine-fins + 2 lash-whips + tail
 *     * SKELETON:      Hooded wraith mask + jaw + 3 pairs of curved bone-rib membrane wings + 2 arching wraith-tendrils
 */
public class SymbioteMobLayer<S extends LivingEntityRenderState, M extends EntityModel<S>> extends RenderLayer<S, M> {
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
	private static final Identifier[] TEX = {
			SmartHordeMod.id("textures/entity/symbiote_mob_black.png"),
			SmartHordeMod.id("textures/entity/symbiote_mob_red.png"),
			SmartHordeMod.id("textures/entity/symbiote_mob_white.png"),
			SmartHordeMod.id("textures/entity/symbiote_mob_green.png"),
			SmartHordeMod.id("textures/entity/symbiote_mob_purple.png"),
			SmartHordeMod.id("textures/entity/symbiote_mob_toxin.png"),
			SmartHordeMod.id("textures/entity/symbiote_mob_scream.png"),
			SmartHordeMod.id("textures/entity/symbiote_mob_riot.png"),
			SmartHordeMod.id("textures/entity/symbiote_mob_phage.png"),
			SmartHordeMod.id("textures/entity/symbiote_mob_scorn.png"),
			SmartHordeMod.id("textures/entity/symbiote_mob_hybrid.png")
	};
	private static final Identifier[] EYES = {
			SmartHordeMod.id("textures/entity/symbiote_mob_black_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_mob_red_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_mob_white_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_mob_green_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_mob_purple_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_mob_toxin_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_mob_scream_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_mob_riot_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_mob_phage_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_mob_scorn_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_mob_hybrid_eyes.png")
	};

	public enum Archetype {
		DEFAULT, ZOMBIE, SPIDER, VILLAGER, GIGA, GOLEM, SCIENTIST, COW, CHICKEN, SHEEP, PIG, SKELETON
	}

	private final SpeciesSymbioteModel<S>[] models;

	@SuppressWarnings("unchecked")
	public SymbioteMobLayer(RenderLayerParent<S, M> parent) {
		super(parent);
		Archetype[] vals = Archetype.values();
		this.models = new SpeciesSymbioteModel[vals.length];
		for (int i = 0; i < vals.length; i++) {
			this.models[i] = new SpeciesSymbioteModel<>(vals[i], SpeciesSymbioteModel.build(vals[i]).bakeRoot());
		}
	}

	private static Archetype resolveArchetype(EntityType<?> type) {
		String path = BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
		if (path.contains("zombie_scientist")) return Archetype.SCIENTIST;
		if (path.contains("golem") || path.contains("warden")) return Archetype.GOLEM;
		if (path.contains("buff_villager")) return Archetype.GIGA;
		if (path.contains("spider")) return Archetype.SPIDER;
		if (path.contains("chicken")) return Archetype.CHICKEN;
		if (path.contains("sheep")) return Archetype.SHEEP;
		if (path.contains("cow") || path.contains("mooshroom")) return Archetype.COW;
		if (path.contains("pig") && !path.contains("piglin")) return Archetype.PIG;
		if (path.contains("skeleton") || path.contains("stray") || path.contains("frost_archer") || path.contains("shielder")) return Archetype.SKELETON;
		if (path.contains("villager") || path.contains("village_guard") || path.contains("spartan") || path.contains("pillager") || path.contains("vindicator")) {
			return Archetype.VILLAGER;
		}
		if (path.contains("zombie") || path.contains("husk") || path.contains("drowned") || path.contains("sapper")) {
			return Archetype.ZOMBIE;
		}
		return Archetype.DEFAULT;
	}

	@Override
	public void submit(PoseStack ps, SubmitNodeCollector col, int light, S st, float yRot, float xRot) {
		if (!(st instanceof SymbioteHostState ext)) return;
		int v = ext.smarthorde$getSymbioteHost();
		if (v < 0) return;
		v = Math.max(0, Math.min(SWIRL.length - 1, v));

		// 1. Subtle animated liquid-slime sheen wrapping the mob's exact native 3D model
		float t = st.ageInTicks;
		float u = (t * 0.014f) % 1.0f;
		float w = (t * 0.009f) % 1.0f;
		ps.pushPose();
		ps.scale(1.035f, 1.035f, 1.035f);
		col.order(1).submitModel(this.getParentModel(), st, ps,
				RenderTypes.energySwirl(SWIRL[v], u, w), 0x00F000F0, OverlayTexture.NO_OVERLAY, st.outlineColor);
		ps.popPose();

		// 2. Bespoke organic 3D Symbiote horror anatomy
		Archetype arch = resolveArchetype(st.entityType);
		SpeciesSymbioteModel<S> model = this.models[arch.ordinal()];
		ps.pushPose();
		if (arch == Archetype.DEFAULT) {
			ps.translate(0.0f, 1.501f - st.boundingBoxHeight * 0.58f, st.boundingBoxWidth * 0.28f);
			float s = Mth.clamp(st.boundingBoxHeight / 1.85f, 0.45f, 1.55f);
			ps.scale(s, s, s);
		} else if (arch == Archetype.ZOMBIE || arch == Archetype.SKELETON || arch == Archetype.VILLAGER) {
			float hScale = Mth.clamp(st.boundingBoxHeight / 1.95f, 0.78f, 1.30f);
			ps.scale(hScale, hScale, hScale);
		}
		model.setupAnim(st);
		// Sync articulated head mask & mutated right blade-arm with HumanoidModel hosts!
		if (this.getParentModel() instanceof HumanoidModel<?> hm) {
			model.syncHumanoidParts(hm);
		}
		col.order(2).submitModel(model, st, ps, RenderTypes.entityCutout(TEX[v]), light, OverlayTexture.NO_OVERLAY, st.outlineColor);
		col.order(3).submitModel(model, st, ps, RenderTypes.eyes(EYES[v]), 0x00F000F0, OverlayTexture.NO_OVERLAY, st.outlineColor);
		ps.popPose();
	}

	/** Sculpted multi-segment organic Symbiote anatomy per species (dedicated 256x256 UV atlas). */
	public static final class SpeciesSymbioteModel<S extends LivingEntityRenderState> extends EntityModel<S> {
		// Atlas UV constants matching gen_v180_symbiote_textures.py
		private static final int U_MUSCLE = 0, V_MUSCLE = 0;
		private static final int U_CHITIN = 64, V_CHITIN = 0;
		private static final int U_TEND_B = 128, V_TEND_B = 0;
		private static final int U_TEND_M = 152, V_TEND_M = 0;
		private static final int U_TEND_T = 172, V_TEND_T = 0;
		private static final int U_HORN_UP = 192, V_HORN_UP = 0;
		private static final int U_HORN_DN = 224, V_HORN_DN = 0;
		private static final int U_HORN_HZ = 192, V_HORN_HZ = 32;
		private static final int U_GUMS = 32, V_GUMS = 64;
		private static final int U_MEM = 128, V_MEM = 64;
		private static final int U_SAC = 192, V_SAC = 64;
		private static final int U_SPINE = 0, V_SPINE = 128;
		private static final int U_BLADE = 192, V_BLADE = 128;

		private static final int U_MASK_HUM = 64, V_MASK_HUM = 64;
		private static final int U_MASK_SPI = 64, V_MASK_SPI = 84;
		private static final int U_MASK_QUD = 64, V_MASK_QUD = 96;
		private static final int U_MASK_CHK = 64, V_MASK_CHK = 110;
		private static final int U_MASK_GIG = 94, V_MASK_GIG = 84;
		private static final int U_MASK_SHP = 94, V_MASK_SHP = 100;
		private static final int U_MAW_HUM = 0, V_MAW_HUM = 64;
		private static final int U_MAW_QUD = 0, V_MAW_QUD = 76;
		private static final int U_MAW_GIG = 0, V_MAW_GIG = 86;
		private static final int U_CREST_GIG = 128, V_CREST_GIG = 128;

		private final Archetype arch;
		private final ModelPart group;
		private final ModelPart headPart;
		private final ModelPart jawPart;
		private final ModelPart rArmPart;
		private final ModelPart wingL;
		private final ModelPart wingR;
		private final ModelPart[] whips;
		private final float[][] whipBaseRot;

		SpeciesSymbioteModel(Archetype arch, ModelPart root) {
			super(root);
			this.arch = arch;
			this.group = root.getChild("g");
			this.headPart = this.group.hasChild("head") ? this.group.getChild("head") : null;
			this.jawPart = (this.headPart != null && this.headPart.hasChild("jaw")) ? this.headPart.getChild("jaw") : null;
			this.rArmPart = this.group.hasChild("r_arm") ? this.group.getChild("r_arm") : null;
			this.wingL = this.group.hasChild("wing_l") ? this.group.getChild("wing_l") : null;
			this.wingR = this.group.hasChild("wing_r") ? this.group.getChild("wing_r") : null;

			int count = 0;
			while (this.group.hasChild("t" + count)) count++;
			this.whips = new ModelPart[count];
			this.whipBaseRot = new float[count][3];
			for (int i = 0; i < count; i++) {
				ModelPart tb = this.group.getChild("t" + i);
				this.whips[i] = tb;
				this.whipBaseRot[i][0] = tb.xRot;
				this.whipBaseRot[i][1] = tb.yRot;
				this.whipBaseRot[i][2] = tb.zRot;
			}
		}

		void syncHumanoidParts(HumanoidModel<?> hm) {
			if (this.headPart != null) {
				this.headPart.x = hm.head.x;
				this.headPart.y = hm.head.y;
				this.headPart.z = hm.head.z;
				this.headPart.xRot = hm.head.xRot;
				this.headPart.yRot = hm.head.yRot;
				this.headPart.zRot = hm.head.zRot;
			}
			if (this.rArmPart != null) {
				this.rArmPart.x = hm.rightArm.x;
				this.rArmPart.y = hm.rightArm.y;
				this.rArmPart.z = hm.rightArm.z;
				this.rArmPart.xRot = hm.rightArm.xRot;
				this.rArmPart.yRot = hm.rightArm.yRot;
				this.rArmPart.zRot = hm.rightArm.zRot;
			}
		}

		/** Tapered 4-segment S-curved organic Venom tendril growing along -Y with seamless overlapping joints. */
		private static void addWhip4(PartDefinition parent, String name,
									 float ox, float oy, float oz,
									 float rx0, float ry0, float rz0,
									 float s1, float l1, float x1, float z1,
									 float s2, float l2, float x2, float z2,
									 float s3, float l3, float x3, float z3,
									 float s4, float l4, float x4, float z4) {
			PartDefinition p0 = parent.addOrReplaceChild(name,
					CubeListBuilder.create().texOffs(U_TEND_B, V_TEND_B)
							.addBox(-s1 * 0.5f, -l1, -s1 * 0.5f, s1, l1, s1),
					PartPose.offsetAndRotation(ox, oy, oz, rx0, ry0, rz0));
			PartDefinition p1 = p0.addOrReplaceChild("s1",
					CubeListBuilder.create().texOffs(U_TEND_B, V_TEND_B)
							.addBox(-s2 * 0.5f, -l2, -s2 * 0.5f, s2, l2, s2),
					PartPose.offsetAndRotation(0.0f, -l1 + 0.85f, 0.0f, x1, 0.0f, z1));
			PartDefinition p2 = p1.addOrReplaceChild("s2",
					CubeListBuilder.create().texOffs(U_TEND_M, V_TEND_M)
							.addBox(-s3 * 0.5f, -l3, -s3 * 0.5f, s3, l3, s3),
					PartPose.offsetAndRotation(0.0f, -l2 + 0.75f, 0.0f, x2, 0.0f, z2));
			PartDefinition p3 = p2.addOrReplaceChild("s3",
					CubeListBuilder.create().texOffs(U_TEND_T, V_TEND_T)
							.addBox(-s4 * 0.5f, -l4, -s4 * 0.5f, s4, l4, s4),
					PartPose.offsetAndRotation(0.0f, -l3 + 0.65f, 0.0f, x3, 0.0f, z3));
			// Optional sharp hooked blade tip extending slightly past s3
			if (l4 > 0.0f && (x4 != 0.0f || z4 != 0.0f)) {
				p3.addOrReplaceChild("hook",
						CubeListBuilder.create().texOffs(U_BLADE, V_BLADE)
								.addBox(-s4 * 0.35f, -l4 * 0.65f, -s4 * 0.55f, s4 * 0.7f, l4 * 0.65f, s4 * 1.1f),
						PartPose.offsetAndRotation(0.0f, -l4 + 0.5f, 0.0f, x4, 0.0f, z4));
			}
		}

		/** Smooth 3-segment curved bone/keratin horn, tusk, spine-fin, or claw growing along -Y. */
		private static void addCurvedHorn3(PartDefinition parent, String name,
										   float ox, float oy, float oz,
										   float rx0, float ry0, float rz0,
										   float w1, float h1, float d1,
										   float w2, float h2, float d2, float rx2, float rz2,
										   float w3, float h3, float d3, float rx3, float rz3,
										   int u, int v) {
			PartDefinition b = parent.addOrReplaceChild(name,
					CubeListBuilder.create().texOffs(u, v)
							.addBox(-w1 * 0.5f, -h1, -d1 * 0.5f, w1, h1, d1),
					PartPose.offsetAndRotation(ox, oy, oz, rx0, ry0, rz0));
			PartDefinition m = b.addOrReplaceChild("m",
					CubeListBuilder.create().texOffs(u, v)
							.addBox(-w2 * 0.5f, -h2, -d2 * 0.5f, w2, h2, d2),
					PartPose.offsetAndRotation(0.0f, -h1 + 0.7f, 0.0f, rx2, 0.0f, rz2));
			m.addOrReplaceChild("t",
					CubeListBuilder.create().texOffs(u, v)
							.addBox(-w3 * 0.5f, -h3, -d3 * 0.5f, w3, h3, d3),
					PartPose.offsetAndRotation(0.0f, -h2 + 0.6f, 0.0f, rx3, 0.0f, rz3));
		}

		/** Curved downward/forward razor scythe claw growing along +Y (used for blade-arms & spider fangs). */
		private static void addCurvedClaw3(PartDefinition parent, String name,
										   float ox, float oy, float oz,
										   float rx0, float ry0, float rz0,
										   float w1, float h1, float d1,
										   float w2, float h2, float d2, float rx2, float rz2,
										   float w3, float h3, float d3, float rx3, float rz3) {
			PartDefinition b = parent.addOrReplaceChild(name,
					CubeListBuilder.create().texOffs(U_HORN_DN, V_HORN_DN)
							.addBox(-w1 * 0.5f, 0.0f, -d1 * 0.5f, w1, h1, d1),
					PartPose.offsetAndRotation(ox, oy, oz, rx0, ry0, rz0));
			PartDefinition m = b.addOrReplaceChild("m",
					CubeListBuilder.create().texOffs(U_BLADE, V_BLADE)
							.addBox(-w2 * 0.5f, 0.0f, -d2 * 0.5f, w2, h2, d2),
					PartPose.offsetAndRotation(0.0f, h1 - 0.65f, 0.0f, rx2, 0.0f, rz2));
			m.addOrReplaceChild("t",
					CubeListBuilder.create().texOffs(U_HORN_DN, V_HORN_DN)
							.addBox(-w3 * 0.5f, 0.0f, -d3 * 0.5f, w3, h3, d3),
					PartPose.offsetAndRotation(0.0f, h2 - 0.55f, 0.0f, rx3, 0.0f, rz3));
		}

		/** Shared Giga titan body builder adapted cleanly for BuffVillager, IronGolem & ZombieScientist. */
		private static void buildGigaArmor(PartDefinition g, float torsoTopY, float shoulderX, float chestZ,
										   float backZ, float hornBaseY, float headPivotY, float headPivotZ,
										   float headBoxY, float headBoxZ) {
			PartDefinition head = g.addOrReplaceChild("head",
					CubeListBuilder.create()
							.texOffs(U_MASK_GIG, V_MASK_GIG).addBox(-3.5f, headBoxY, headBoxZ, 7, 7, 7),
					PartPose.offset(0.0f, headPivotY, headPivotZ));
			head.addOrReplaceChild("jaw",
					CubeListBuilder.create().texOffs(U_MAW_GIG, V_MAW_GIG).addBox(-3.5f, 0.0f, headBoxZ - 1.1f, 7, 4, 5),
					PartPose.offsetAndRotation(0.0f, headBoxY + 5.2f, -0.3f, 0.22f, 0.0f, 0.0f));
			// Twin colossal swept-back curved demon/titan horns!
			for (int s = -1; s <= 1; s += 2) {
				addCurvedHorn3(head, s < 0 ? "horn_r" : "horn_l",
						s * 3.0f, hornBaseY, headBoxZ + 3.1f,
						-0.25f, 0.0f, s * 0.78f,
						2.8f, 6.5f, 2.8f,
						2.1f, 6.0f, 2.1f, -0.42f, -s * 0.36f,
						1.2f, 6.0f, 1.3f, -0.32f, -s * 0.42f,
						U_HORN_UP, V_HORN_UP);
			}
			// Swept cranial crown ridge
			head.addOrReplaceChild("crown",
					CubeListBuilder.create().texOffs(U_SPINE, V_SPINE).addBox(-1.4f, -3.2f, headBoxZ + 1.0f, 2.8f, 3.2f, 6.0f),
					PartPose.offsetAndRotation(0.0f, headBoxY + 0.5f, 0.5f, 0.34f, 0.0f, 0.0f));

			// Giant sculpted shoulder pauldrons clinging tightly over huge delts!
			for (int s = -1; s <= 1; s += 2) {
				float sx = s * shoulderX;
				PartDefinition pld = g.addOrReplaceChild(s < 0 ? "pauldron_r" : "pauldron_l",
						CubeListBuilder.create()
								.texOffs(U_CHITIN, V_CHITIN).addBox(-3.5f, -2.5f, -5.2f, 7, 5, 10)
								.texOffs(U_MUSCLE, V_MUSCLE).addBox(s < 0 ? -4.8f : -2.2f, 1.2f, -4.5f, 7, 4, 9),
						PartPose.offsetAndRotation(sx, torsoTopY + 1.0f, 0.0f, 0.0f, 0.0f, s * 0.28f));
				addCurvedHorn3(pld, "sp0", s * 1.8f, -1.5f, -1.0f, -0.25f, 0.0f, s * 0.62f,
						2.2f, 4.5f, 2.2f, 1.5f, 4.0f, 1.5f, -0.25f, -s * 0.15f, 0.9f, 3.5f, 1.0f, -0.2f, -s * 0.12f,
						U_HORN_UP, V_HORN_UP);
				addCurvedHorn3(pld, "sp1", s * 2.2f, -0.5f, 2.2f, -0.48f, 0.0f, s * 0.85f,
						2.0f, 4.2f, 2.0f, 1.4f, 3.6f, 1.4f, -0.22f, -s * 0.18f, 0.8f, 3.0f, 0.9f, -0.15f, -s * 0.15f,
						U_HORN_UP, V_HORN_UP);
			}

			// Ribbed chest bio-harness & glowing central bio-core hugging front chest (proud of pecs — ZERO z-fighting!)
			g.addOrReplaceChild("chest_crest",
					CubeListBuilder.create()
							.texOffs(U_CREST_GIG, V_CREST_GIG).addBox(-8.0f, torsoTopY + 0.5f, chestZ - 2.2f, 16, 8, 2)
							.texOffs(U_SAC, V_SAC).addBox(-3.0f, torsoTopY + 2.0f, chestZ - 3.0f, 6, 5, 2)
							// Armored ribcage flanks & lower abdominal wrap
							.texOffs(U_CHITIN, V_CHITIN).addBox(-9.5f, torsoTopY + 0.2f, chestZ - 1.2f, 3, 8, 12)
							.texOffs(U_CHITIN, V_CHITIN).addBox(6.5f, torsoTopY + 0.2f, chestZ - 1.2f, 3, 8, 12)
							.texOffs(U_SPINE, V_SPINE).addBox(-6.4f, torsoTopY + 8.0f, chestZ + 0.8f, 13, 7, 9),
					PartPose.ZERO);
			for (int s = -1; s <= 1; s += 2) {
				g.addOrReplaceChild(s < 0 ? "ab_strap_r" : "ab_strap_l",
						CubeListBuilder.create().texOffs(U_TEND_B, V_TEND_B).addBox(-1.2f, 0.0f, -1.0f, 2.4f, 11.0f, 2.0f),
						PartPose.offsetAndRotation(s * 5.2f, torsoTopY + 6.5f, chestZ + 0.8f, 0.12f, 0.0f, s * 0.42f));
			}
			// Back spine carapace hugging upper back
			g.addOrReplaceChild("back_shell",
					CubeListBuilder.create()
							.texOffs(U_CHITIN, V_CHITIN).addBox(-7.5f, torsoTopY - 0.5f, backZ - 0.6f, 15, 11, 3),
					PartPose.ZERO);
			for (int i = 0; i < 3; i++) {
				addCurvedHorn3(g, "d_sp_" + i, 0.0f, torsoTopY + 0.5f + i * 3.8f, backZ + 1.8f,
						-0.88f - i * 0.08f, 0.0f, 0.0f,
						2.4f, 4.2f, 2.4f, 1.6f, 3.6f, 1.6f, -0.28f, 0.0f, 0.9f, 3.0f, 1.0f, -0.24f, 0.0f,
						U_HORN_UP, V_HORN_UP);
			}

			// 6 colossal 4-segment S-curved back whip-tendrils framing the titan silhouette!
			for (int i = 0; i < 6; i++) {
				float side = (i % 2 == 0) ? 1.0f : -1.0f;
				int row = i / 2;
				float ox = side * (6.2f - row * 0.8f);
				float oy = torsoTopY + 1.0f + row * 4.2f;
				addWhip4(g, "t" + i, ox, oy, backZ + 1.6f,
						-0.36f - row * 0.14f, side * (0.18f - row * 0.08f), side * (0.48f + row * 0.24f),
						3.4f, 9.0f,  0.10f, side * 0.18f,
						2.6f, 9.0f,  0.34f, -side * 0.28f,
						1.8f, 8.0f,  0.48f, -side * 0.34f,
						1.2f, 7.0f,  0.38f, -side * 0.18f);
			}
		}

		public static LayerDefinition build(Archetype arch) {
			MeshDefinition mesh = new MeshDefinition();
			PartDefinition g = mesh.getRoot().addOrReplaceChild("g", CubeListBuilder.create(), PartPose.ZERO);

			switch (arch) {
				case ZOMBIE -> {
					// Tight Venom mask + hinged fanged jaw + swept cranial spikes!
					PartDefinition head = g.addOrReplaceChild("head",
							CubeListBuilder.create()
									.texOffs(U_MASK_HUM, V_MASK_HUM).addBox(-4.5f, -8.5f, -4.5f, 9, 9, 9),
							PartPose.ZERO);
					head.addOrReplaceChild("jaw",
							CubeListBuilder.create()
									.texOffs(U_MAW_HUM, V_MAW_HUM).addBox(-4.0f, 0.0f, -5.7f, 8, 4, 6),
							PartPose.offsetAndRotation(0.0f, -2.3f, 0.4f, 0.22f, 0.0f, 0.0f));
					for (int s = -1; s <= 1; s += 2) {
						addCurvedHorn3(head, s < 0 ? "cr_r" : "cr_l",
								s * 3.0f, -6.2f, 2.2f,
								-0.95f, s * 0.28f, s * 0.25f,
								2.0f, 4.0f, 2.0f, 1.4f, 3.8f, 1.4f, -0.25f, s * 0.08f, 0.9f, 3.2f, 0.9f, -0.18f, 0.0f,
								U_SPINE, V_SPINE);
					}
					addCurvedHorn3(head, "cr_mid", 0.0f, -7.8f, 1.5f,
							-1.05f, 0.0f, 0.0f,
							2.0f, 3.6f, 2.6f, 1.4f, 3.5f, 2.0f, -0.22f, 0.0f, 0.8f, 3.0f, 1.2f, -0.15f, 0.0f,
							U_HORN_UP, V_HORN_UP);

					// Colossal Mutated Right Mauler/Blade-Arm (synced to hm.rightArm in-game!)
					PartDefinition rArm = g.addOrReplaceChild("r_arm",
							CubeListBuilder.create()
									// Bulging infected brood-tumor clinging over right shoulder
									.texOffs(U_SAC, V_SAC).addBox(-4.2f, -3.5f, -3.2f, 6, 7, 7)
									// Twisted armored forearm carapace sheath
									.texOffs(U_CHITIN, V_CHITIN).addBox(-3.6f, 2.5f, -2.8f, 5, 7, 6)
									// Heavy clawed wrist cuff
									.texOffs(U_MUSCLE, V_MUSCLE).addBox(-4.0f, 8.2f, -3.2f, 6, 4, 6),
							PartPose.offsetAndRotation(-5.0f, 2.0f, 0.0f, -1.05f, 0.0f, 0.0f));
					// 3 fanned curved razor scythe-claws arcing forward-downward!
					addCurvedClaw3(rArm, "cl_mid", -1.2f, 11.2f, -2.0f, -0.35f, 0.0f, 0.0f,
							1.8f, 4.5f, 2.6f, 1.2f, 5.2f, 2.0f, 0.28f, 0.0f, 0.7f, 4.8f, 1.2f, 0.42f, 0.0f);
					addCurvedClaw3(rArm, "cl_out", -3.0f, 11.0f, -1.2f, -0.22f, -0.18f, 0.22f,
							1.4f, 4.0f, 2.2f, 1.0f, 4.2f, 1.7f, 0.30f, -0.10f, 0.6f, 3.8f, 1.1f, 0.40f, -0.12f);
					addCurvedClaw3(rArm, "cl_in", 0.5f, 11.0f, -1.2f, -0.25f, 0.16f, -0.20f,
							1.4f, 3.8f, 2.0f, 1.0f, 4.0f, 1.6f, 0.28f, 0.10f, 0.6f, 3.5f, 1.0f, 0.38f, 0.10f);

					// Left shoulder organic collar + crawling sleeve cuff + diagonal torso tendril wrap
					g.addOrReplaceChild("torso_armor",
							CubeListBuilder.create()
									.texOffs(U_CHITIN, V_CHITIN).addBox(-4.6f, -0.5f, -2.6f, 9, 5, 5)
									.texOffs(U_MUSCLE, V_MUSCLE).addBox(2.5f, -1.5f, -2.8f, 4, 5, 6)
									.texOffs(U_SPINE, V_SPINE).addBox(-3.2f, -0.8f, 1.5f, 6, 11, 3),
							PartPose.ZERO);
					g.addOrReplaceChild("l_arm_cuff",
							CubeListBuilder.create()
									.texOffs(U_CHITIN, V_CHITIN).addBox(-1.4f, -2.0f, -2.4f, 5, 5, 5)
									.texOffs(U_TEND_B, V_TEND_B).addBox(-0.8f, 2.5f, -2.2f, 4, 5, 4),
							PartPose.offsetAndRotation(5.0f, 2.0f, 0.0f, -1.22f, 0.0f, 0.0f));
					// 4 backward-curved tapered spine-fins marching down the spine
					for (int i = 0; i < 4; i++) {
						addCurvedHorn3(g, "sp_" + i, 0.0f, 0.2f + i * 2.8f, 3.2f,
								-0.95f - i * 0.10f, 0.0f, 0.0f,
								1.8f, 3.4f, 1.9f, 1.3f, 2.8f, 1.4f, -0.25f, 0.0f, 0.7f, 2.4f, 0.9f, -0.22f, 0.0f,
								U_HORN_UP, V_HORN_UP);
					}
					// 2 thick 4-segment S-curved Venom back tendrils arching over head!
					addWhip4(g, "t0", 3.0f, 1.2f, 2.8f, -0.25f, 0.15f, 0.56f,
							2.8f, 7.5f,  0.14f, 0.22f,
							2.1f, 7.5f,  0.42f, -0.34f,
							1.5f, 7.0f,  0.58f, -0.32f,
							1.0f, 5.5f,  0.46f, -0.15f);
					addWhip4(g, "t1", -3.0f, 1.2f, 2.8f, -0.25f, -0.15f, -0.56f,
							2.8f, 7.5f,  0.14f, -0.22f,
							2.1f, 7.5f,  0.42f, 0.34f,
							1.5f, 7.0f,  0.58f, 0.32f,
							1.0f, 5.5f,  0.46f, 0.15f);
				}

				case SPIDER -> {
					// Wrapped 6-eyed chitin crest + twin giant curved mandible fangs!
					PartDefinition head = g.addOrReplaceChild("head",
							CubeListBuilder.create()
									.texOffs(U_MASK_SPI, V_MASK_SPI).addBox(-4.2f, -4.4f, -8.5f, 8, 5, 6)
									.texOffs(U_CHITIN, V_CHITIN).addBox(-4.4f, -4.8f, -3.5f, 9, 4, 4),
							PartPose.offset(0.0f, 15.0f, -3.0f));
					for (int s = -1; s <= 1; s += 2) {
						addCurvedClaw3(head, s < 0 ? "fang_r" : "fang_l",
								s * 2.4f, 0.6f, -8.0f,
								-0.55f, s * 0.25f, s * 0.18f,
								1.9f, 3.8f, 2.2f, 1.3f, 3.8f, 1.6f, 0.45f, -s * 0.32f, 0.8f, 3.4f, 1.0f, 0.52f, -s * 0.35f);
						addCurvedHorn3(head, s < 0 ? "b_r" : "b_l",
								s * 3.4f, -4.0f, -5.2f,
								-0.78f, s * 0.35f, s * 0.45f,
								1.6f, 3.5f, 1.6f, 1.1f, 3.2f, 1.1f, -0.25f, 0.0f, 0.7f, 2.6f, 0.7f, -0.2f, 0.0f,
								U_HORN_UP, V_HORN_UP);
					}

					// Bulbous armored dorsal brood-sac hugging abdomen smoothly + chitin side-clamps
					g.addOrReplaceChild("brood_sac",
							CubeListBuilder.create()
									.texOffs(U_SAC, V_SAC).addBox(-4.8f, 7.6f, 2.6f, 10, 6, 11)
									.texOffs(U_SAC, V_SAC).addBox(-3.6f, 6.4f, 4.4f, 7, 2, 7)
									.texOffs(U_CHITIN, V_CHITIN).addBox(-5.6f, 10.2f, 3.4f, 2, 5, 9)
									.texOffs(U_CHITIN, V_CHITIN).addBox(3.6f, 10.2f, 3.4f, 2, 5, 9)
									// Thorax chitin collar
									.texOffs(U_CHITIN, V_CHITIN).addBox(-3.6f, 10.8f, -3.2f, 7, 4, 6),
							PartPose.ZERO);
					// 3 backward-curved dorsal bio-spurs along sac spine
					addCurvedHorn3(g, "sp0", 0.0f, 7.2f, 4.6f, -0.68f, 0.0f, 0.0f,
							2.0f, 4.0f, 2.2f, 1.3f, 3.6f, 1.5f, -0.28f, 0.0f, 0.8f, 3.0f, 0.9f, -0.25f, 0.0f, U_HORN_UP, V_HORN_UP);
					addCurvedHorn3(g, "sp1", 0.0f, 7.2f, 8.2f, -0.92f, 0.0f, 0.0f,
							2.2f, 4.6f, 2.4f, 1.4f, 4.0f, 1.6f, -0.32f, 0.0f, 0.8f, 3.4f, 0.9f, -0.25f, 0.0f, U_HORN_UP, V_HORN_UP);
					addCurvedHorn3(g, "sp2", 0.0f, 8.0f, 11.4f, -1.18f, 0.0f, 0.0f,
							1.8f, 3.6f, 2.0f, 1.2f, 3.2f, 1.4f, -0.28f, 0.0f, 0.7f, 2.6f, 0.8f, -0.22f, 0.0f, U_HORN_UP, V_HORN_UP);

					// 4 terrifying Iron-Spider / Carnage 4-segment scythe-tendrils arching HIGH forward over head!
					addWhip4(g, "t0", 3.6f, 11.8f, 1.0f, -0.18f, 0.32f, 0.72f,
							2.4f, 7.5f,  0.22f, 0.25f,
							1.9f, 8.0f,  0.62f, -0.38f,
							1.3f, 8.0f,  0.72f, -0.32f,
							0.9f, 6.2f,  0.52f, -0.10f);
					addWhip4(g, "t1", -3.6f, 11.8f, 1.0f, -0.18f, -0.32f, -0.72f,
							2.4f, 7.5f,  0.22f, -0.25f,
							1.9f, 8.0f,  0.62f, 0.38f,
							1.3f, 8.0f,  0.72f, 0.32f,
							0.9f, 6.2f,  0.52f, 0.10f);
					addWhip4(g, "t2", 4.2f, 11.6f, 6.2f, -0.52f, 0.12f, 0.88f,
							2.5f, 8.0f,  0.18f, 0.18f,
							2.0f, 8.2f,  0.55f, -0.36f,
							1.4f, 7.8f,  0.68f, -0.28f,
							0.9f, 6.0f,  0.48f, -0.10f);
					addWhip4(g, "t3", -4.2f, 11.6f, 6.2f, -0.52f, -0.12f, -0.88f,
							2.5f, 8.0f,  0.18f, -0.18f,
							2.0f, 8.2f,  0.55f, 0.36f,
							1.4f, 7.8f,  0.68f, 0.28f,
							0.9f, 6.0f,  0.48f, 0.10f);
				}

				case VILLAGER -> {
					// Fierce hooded face-mask wrapping Villager nose cleanly + hinged jaw + swept curved horns!
					PartDefinition head = g.addOrReplaceChild("head",
							CubeListBuilder.create()
									.texOffs(U_MASK_HUM, V_MASK_HUM).addBox(-4.5f, -8.8f, -4.5f, 9, 9, 9)
									// Armored predator bridge covering Villager/Spartan nose!
									.texOffs(U_CHITIN, V_CHITIN).addBox(-1.6f, -5.0f, -6.4f, 3, 5, 3)
									// Hooded cowl rim
									.texOffs(U_MUSCLE, V_MUSCLE).addBox(-4.8f, -9.8f, -2.5f, 10, 3, 8),
							PartPose.ZERO);
					head.addOrReplaceChild("jaw",
							CubeListBuilder.create().texOffs(U_MAW_HUM, V_MAW_HUM).addBox(-4.0f, 0.0f, -5.8f, 8, 4, 6),
							PartPose.offsetAndRotation(0.0f, -2.3f, 0.5f, 0.22f, 0.0f, 0.0f));
					// Swept-back curved crown horns (replaces goofy floating pink blocks!)
					for (int s = -1; s <= 1; s += 2) {
						addCurvedHorn3(head, s < 0 ? "vh_r" : "vh_l",
								s * 3.6f, -8.2f, -0.8f,
								-0.52f, s * 0.22f, s * 0.42f,
								2.0f, 4.4f, 2.2f, 1.4f, 4.0f, 1.5f, -0.35f, -s * 0.20f, 0.8f, 3.6f, 0.9f, -0.28f, -s * 0.16f,
								U_HORN_UP, V_HORN_UP);
					}
					addCurvedHorn3(head, "hood_fin", 0.0f, -9.2f, 0.8f,
							-0.92f, 0.0f, 0.0f,
							2.2f, 4.6f, 3.0f, 1.5f, 4.4f, 2.2f, -0.26f, 0.0f, 0.8f, 3.8f, 1.3f, -0.22f, 0.0f,
							U_HORN_UP, V_HORN_UP);

					// Swept royal predator collar + curved shoulder pauldrons + chest tendril harness
					g.addOrReplaceChild("mantle",
							CubeListBuilder.create()
									.texOffs(U_CHITIN, V_CHITIN).addBox(-5.2f, -2.5f, 1.8f, 10, 6, 3)
									.texOffs(U_CHITIN, V_CHITIN).addBox(-7.4f, -1.8f, -3.2f, 4, 5, 6)
									.texOffs(U_CHITIN, V_CHITIN).addBox(3.4f, -1.8f, -3.2f, 4, 5, 6)
									// Tattered back mantle cloak
									.texOffs(U_MEM, V_MEM).addBox(-4.6f, 2.0f, 2.6f, 9, 13, 1),
							PartPose.ZERO);
					g.addOrReplaceChild("harness_l",
							CubeListBuilder.create().texOffs(U_TEND_B, V_TEND_B).addBox(-0.8f, -0.5f, -3.6f, 2, 12, 1),
							PartPose.offsetAndRotation(-2.2f, 0.0f, 0.0f, 0.0f, 0.0f, -0.45f));
					g.addOrReplaceChild("harness_r",
							CubeListBuilder.create().texOffs(U_TEND_B, V_TEND_B).addBox(-0.8f, -0.5f, -3.6f, 2, 12, 1),
							PartPose.offsetAndRotation(2.2f, 0.0f, 0.0f, 0.0f, 0.0f, 0.45f));

					// Upper pair of sleek cloak-wings with dark tattered bio-membrane fins!
					for (int s = -1; s <= 1; s += 2) {
						PartDefinition wing = g.addOrReplaceChild(s < 0 ? "wing_r" : "wing_l",
								CubeListBuilder.create()
										.texOffs(U_MEM, V_MEM).addBox(s > 0 ? 0.0f : -9.0f, -6.0f, 0.0f, 9, 8, 1),
								PartPose.offsetAndRotation(s * 3.8f, 1.5f, 3.0f, -0.25f, -s * 0.42f, s * 0.45f));
						addCurvedHorn3(wing, "spar", s * 0.5f, -1.0f, 0.4f, -0.18f, 0.0f, s * 1.15f,
								1.6f, 5.5f, 1.6f, 1.2f, 5.0f, 1.2f, -0.15f, -s * 0.18f, 0.7f, 4.5f, 0.8f, -0.15f, -s * 0.12f,
								U_HORN_UP, V_HORN_UP);
					}

					// 4 sleek 4-segment arched wing-cloak tendrils!
					addWhip4(g, "t0", 3.4f, 1.5f, 3.0f, -0.22f, 0.18f, 0.86f,
							2.5f, 8.0f,  0.08f, 0.18f,
							1.9f, 8.0f,  0.26f, -0.28f,
							1.3f, 7.5f,  0.34f, -0.24f,
							0.9f, 6.0f,  0.24f, -0.14f);
					addWhip4(g, "t1", -3.4f, 1.5f, 3.0f, -0.22f, -0.18f, -0.86f,
							2.5f, 8.0f,  0.08f, -0.18f,
							1.9f, 8.0f,  0.26f, 0.28f,
							1.3f, 7.5f,  0.34f, 0.24f,
							0.9f, 6.0f,  0.24f, 0.14f);
					addWhip4(g, "t2", 2.8f, 6.8f, 3.0f, -0.40f, 0.22f, 1.10f,
							2.2f, 7.0f,  0.10f, 0.15f,
							1.7f, 7.2f,  0.28f, -0.24f,
							1.2f, 6.6f,  0.36f, -0.22f,
							0.8f, 5.2f,  0.28f, -0.12f);
					addWhip4(g, "t3", -2.8f, 6.8f, 3.0f, -0.40f, -0.22f, -1.10f,
							2.2f, 7.0f,  0.10f, -0.15f,
							1.7f, 7.2f,  0.28f, 0.24f,
							1.2f, 6.6f,  0.36f, 0.22f,
							0.8f, 5.2f,  0.28f, 0.12f);
				}

				case GIGA -> // BuffVillagerModel exact coordinates!
						buildGigaArmor(g, -10.5f, 11.8f, -6.1f, 5.8f, -5.2f, -9.0f, -1.0f, -6.5f, -3.5f);

				case GOLEM -> // Vanilla IronGolem exact coordinates!
						buildGigaArmor(g, -9.5f, 11.2f, -6.0f, 5.0f, -10.8f, -7.0f, -2.0f, -12.2f, -5.5f);

				case SCIENTIST -> // ZombieScientistModel exact coordinates (tanks sit at z=6..11.5)!
						buildGigaArmor(g, -12.0f, 11.5f, -6.2f, 10.6f, -9.2f, -11.0f, 0.0f, -9.0f, -4.0f);

				case COW -> {
					// Vanilla Cow head pivot (0, 4, -8), box (-4,-4,-6, 8,8,6)
					PartDefinition head = g.addOrReplaceChild("head",
							CubeListBuilder.create()
									.texOffs(U_MASK_QUD, V_MASK_QUD).addBox(-4.2f, -4.3f, -6.5f, 8, 6, 6)
									.texOffs(U_CHITIN, V_CHITIN).addBox(-3.6f, -5.0f, -4.8f, 7, 2, 5),
							PartPose.offset(0.0f, 4.0f, -8.0f));
					head.addOrReplaceChild("jaw",
							CubeListBuilder.create().texOffs(U_MAW_QUD, V_MAW_QUD).addBox(-3.8f, 0.0f, -5.4f, 8, 3, 5),
							PartPose.offsetAndRotation(0.0f, 1.3f, -1.0f, 0.14f, 0.0f, 0.0f));
					// Thick 3-segment swept curved bull-horns: OUT -> FORWARD -> UP sharply!
					for (int s = -1; s <= 1; s += 2) {
						addCurvedHorn3(head, s < 0 ? "bh_r" : "bh_l",
								s * 3.8f, -2.4f, -3.4f,
								0.42f, 0.0f, s * 1.18f,
								2.3f, 4.2f, 2.3f,
								1.7f, 4.2f, 1.7f, 0.58f, -s * 0.48f,
								1.0f, 4.2f, 1.1f, 0.36f, -s * 0.52f,
								U_HORN_UP, V_HORN_UP);
					}

					// Muscular armored shoulder hump + ribbed spine crest hugging neck & back (y=1.2..4.5, z=-7.5..8.5)
					g.addOrReplaceChild("hump",
							CubeListBuilder.create()
									.texOffs(U_CHITIN, V_CHITIN).addBox(-5.6f, 0.4f, -7.8f, 11, 4, 9)
									.texOffs(U_SPINE, V_SPINE).addBox(-4.4f, 1.0f, 0.6f, 9, 3, 8),
							PartPose.ZERO);
					// Angled alien rib-claws gripping tightly down both cow flanks (ZERO vertical stripes!)
					for (int s = -1; s <= 1; s += 2) {
						for (int r = 0; r < 3; r++) {
							g.addOrReplaceChild("rib_" + (s < 0 ? "r" : "l") + r,
									CubeListBuilder.create().texOffs(U_HORN_DN, V_HORN_DN).addBox(-0.6f, 0.0f, -0.9f, 1.2f, 6.2f - r * 0.7f, 1.8f),
									PartPose.offsetAndRotation(s * 6.1f, 2.2f + r * 0.4f, -5.2f + r * 3.8f, 0.34f + r * 0.06f, 0.0f, -s * 0.14f));
						}
					}
					// 4 backward-curved dorsal spine-fins along back
					for (int i = 0; i < 4; i++) {
						addCurvedHorn3(g, "cs_" + i, 0.0f, 0.8f + i * 0.25f, -5.6f + i * 3.8f,
								-0.65f - i * 0.14f, 0.0f, 0.0f,
								1.9f, 3.6f - i * 0.2f, 2.1f,
								1.3f, 3.2f - i * 0.2f, 1.4f, -0.32f, 0.0f,
								0.7f, 2.8f, 0.9f, -0.26f, 0.0f,
								U_HORN_UP, V_HORN_UP);
					}
					// 2 thick curved forward-lunging shoulder tendrils + barbed scorpion tail-whip!
					addWhip4(g, "t0", 4.4f, 3.2f, -4.6f, 0.35f, 0.32f, 0.72f,
							2.5f, 6.2f,  0.24f, 0.14f,
							1.9f, 6.0f,  0.48f, -0.34f,
							1.3f, 5.5f,  0.52f, -0.28f,
							0.9f, 4.5f,  0.42f, -0.15f);
					addWhip4(g, "t1", -4.4f, 3.2f, -4.6f, 0.35f, -0.32f, -0.72f,
							2.5f, 6.2f,  0.24f, -0.14f,
							1.9f, 6.0f,  0.48f, 0.34f,
							1.3f, 5.5f,  0.52f, 0.28f,
							0.9f, 4.5f,  0.42f, 0.15f);
					addWhip4(g, "t2", 0.0f, 3.4f, 8.2f, -0.82f, 0.0f, 0.0f,
							2.4f, 6.5f,  0.28f, 0.0f,
							1.8f, 6.5f,  0.52f, 0.0f,
							1.3f, 6.0f,  0.58f, 0.0f,
							0.9f, 4.8f,  0.44f, 0.0f);
				}

				case CHICKEN -> {
					// Vanilla Chicken head pivot (0, 15, -4), box (-2,-6,-2, 4,6,3), beak (-2,-4,-4, 4,2,2)
					PartDefinition head = g.addOrReplaceChild("head",
							CubeListBuilder.create()
									.texOffs(U_MASK_CHK, V_MASK_CHK).addBox(-2.2f, -6.2f, -2.5f, 4, 5, 4),
							PartPose.offset(0.0f, 15.0f, -4.0f));
					head.addOrReplaceChild("beak_top",
							CubeListBuilder.create().texOffs(U_HORN_HZ, V_HORN_HZ).addBox(-1.9f, -0.4f, -3.2f, 3.8f, 1.8f, 3.4f),
							PartPose.offsetAndRotation(0.0f, -4.0f, -2.0f, 0.22f, 0.0f, 0.0f));
					head.addOrReplaceChild("jaw",
							CubeListBuilder.create().texOffs(U_GUMS, V_GUMS).addBox(-1.7f, 0.0f, -4.3f, 3.4f, 1.5f, 3.0f),
							PartPose.offsetAndRotation(0.0f, -2.4f, -0.2f, 0.26f, 0.0f, 0.0f));
					// Swept-back curved talon crest (NOT a brick mohawk!)
					addCurvedHorn3(head, "crest", 0.0f, -5.8f, -0.8f, -0.78f, 0.0f, 0.0f,
							1.4f, 3.0f, 1.8f, 1.0f, 2.8f, 1.3f, -0.35f, 0.0f, 0.6f, 2.4f, 0.8f, -0.25f, 0.0f,
							U_HORN_UP, V_HORN_UP);
					addCurvedHorn3(head, "crest2", 0.0f, -4.6f, 0.6f, -1.18f, 0.0f, 0.0f,
							1.1f, 2.4f, 1.4f, 0.8f, 2.2f, 1.0f, -0.30f, 0.0f, 0.5f, 1.8f, 0.6f, -0.20f, 0.0f,
							U_HORN_UP, V_HORN_UP);

					// Dark clawed breastplate ridge hugging front chest
					g.addOrReplaceChild("breast",
							CubeListBuilder.create()
									.texOffs(U_CHITIN, V_CHITIN).addBox(-2.8f, 12.6f, -4.3f, 6, 4, 5)
									.texOffs(U_SPINE, V_SPINE).addBox(-1.6f, 12.4f, -0.5f, 3, 2, 5),
							PartPose.ZERO);

					// Articulated multi-segment jagged bat/harpy wings with thin tattered capillary membranes!
					for (int s = -1; s <= 1; s += 2) {
						PartDefinition wing = g.addOrReplaceChild(s < 0 ? "wing_r" : "wing_l",
								CubeListBuilder.create(),
								PartPose.offsetAndRotation(s * 2.8f, 13.8f, -1.0f, 0.25f, -s * 0.28f, -s * 0.32f));
						// Inner arm-bone + membrane web
						PartDefinition w1 = wing.addOrReplaceChild("arm1",
								CubeListBuilder.create()
										.texOffs(U_CHITIN, V_CHITIN).addBox(s > 0 ? 0.0f : -6.0f, -1.0f, -1.0f, 6, 2, 2)
										.texOffs(U_MEM, V_MEM).addBox(s > 0 ? 0.2f : -6.2f, 0.0f, -0.2f, 6, 6, 0.6f),
								PartPose.offsetAndRotation(0.0f, 0.0f, 0.0f, 0.0f, -s * 0.15f, -s * 0.38f));
						// Outer elbow joint angled slightly back-out
						PartDefinition w2 = w1.addOrReplaceChild("arm2",
								CubeListBuilder.create()
										.texOffs(U_HORN_HZ, V_HORN_HZ).addBox(s > 0 ? 0.0f : -7.5f, -0.9f, -0.8f, 7.5f, 1.6f, 1.6f)
										.texOffs(U_MEM, V_MEM).addBox(s > 0 ? 0.0f : -7.5f, 0.2f, -0.1f, 7.5f, 6.2f, 0.6f),
								PartPose.offsetAndRotation(s * 5.6f, -0.2f, 0.0f, 0.08f, -s * 0.36f, s * 0.56f));
						// 3 slender jagged wing-finger talons fanning off elbow!
						addCurvedHorn3(w2, "f0", s * 6.8f, -0.2f, 0.0f, 0.12f, -s * 0.25f, s * 1.48f,
								1.1f, 2.8f, 1.1f, 0.8f, 2.6f, 0.8f, 0.15f, s * 0.15f, 0.5f, 2.2f, 0.5f, 0.12f, 0.12f * s,
								U_BLADE, V_BLADE);
						addCurvedHorn3(w2, "f1", s * 4.5f, 0.8f, 0.2f, 0.35f, -s * 0.10f, s * 1.92f,
								0.9f, 2.6f, 0.9f, 0.7f, 2.4f, 0.7f, 0.18f, 0.0f, 0.4f, 2.0f, 0.4f, 0.14f, 0.0f,
								U_HORN_UP, V_HORN_UP);
						addCurvedHorn3(w2, "f2", s * 2.0f, 1.0f, 0.3f, 0.45f, 0.0f, s * 2.28f,
								0.9f, 2.4f, 0.9f, 0.6f, 2.2f, 0.6f, 0.18f, 0.0f, 0.4f, 1.8f, 0.4f, 0.15f, 0.0f,
								U_HORN_UP, V_HORN_UP);
					}

					// 3 curving fanned scythe-tail plumes curling smoothly upward!
					addWhip4(g, "t0", 1.2f, 14.4f, 3.6f, -0.72f, 0.25f, 0.38f,
							1.5f, 3.5f, 0.16f, 0.10f, 1.1f, 3.5f, 0.32f, -0.15f, 0.8f, 3.2f, 0.36f, -0.12f, 0.5f, 2.5f, 0.25f, 0.0f);
					addWhip4(g, "t1", -1.2f, 14.4f, 3.6f, -0.72f, -0.25f, -0.38f,
							1.5f, 3.5f, 0.16f, -0.10f, 1.1f, 3.5f, 0.32f, 0.15f, 0.8f, 3.2f, 0.36f, 0.12f, 0.5f, 2.5f, 0.25f, 0.0f);
					addCurvedHorn3(g, "tail_mid", 0.0f, 14.0f, 3.8f, -0.60f, 0.0f, 0.0f,
							1.5f, 3.6f, 1.6f, 1.0f, 3.4f, 1.1f, 0.28f, 0.0f, 0.6f, 3.0f, 0.7f, 0.32f, 0.0f,
							U_HORN_UP, V_HORN_UP);
				}

				case SHEEP -> {
					// Vanilla Sheep head pivot (0, 6, -8), box (-3,-4,-6, 6,6,8); wool spans x±5.75, y=4.25..13.75, z=-9.75..9.75!
					PartDefinition head = g.addOrReplaceChild("head",
							CubeListBuilder.create()
									.texOffs(U_MASK_SHP, V_MASK_SHP).addBox(-3.5f, -4.3f, -6.5f, 7, 5, 6),
							PartPose.offset(0.0f, 6.0f, -8.0f));
					head.addOrReplaceChild("jaw",
							CubeListBuilder.create().texOffs(U_MAW_GIG, V_MAW_GIG).addBox(-3.2f, 0.0f, -5.6f, 7, 3, 5),
							PartPose.offsetAndRotation(-0.3f, 0.8f, -0.6f, 0.24f, 0.0f, 0.0f));
					// Twin curling ram-horns wrapping temples & curving back-out-down!
					for (int s = -1; s <= 1; s += 2) {
						addCurvedHorn3(head, s < 0 ? "rh_r" : "rh_l",
								s * 3.1f, -2.5f, -2.8f,
								-0.35f, -s * 0.25f, s * 1.18f,
								2.0f, 3.6f, 2.0f,
								1.5f, 3.6f, 1.5f, -0.78f, s * 0.42f,
								1.0f, 3.4f, 1.1f, -0.65f, s * 0.52f,
								U_HORN_UP, V_HORN_UP);
					}

					// Split-open infected fleece sitting RIGHT on top of wool (y=3.4..5.2)!
					g.addOrReplaceChild("split_fleece",
							CubeListBuilder.create()
									.texOffs(U_SAC, V_SAC).addBox(-2.8f, 3.6f, -7.2f, 6, 2, 15)
									.texOffs(U_CHITIN, V_CHITIN).addBox(-5.8f, 3.8f, -6.8f, 3, 2, 14)
									.texOffs(U_CHITIN, V_CHITIN).addBox(2.8f, 3.8f, -6.8f, 3, 2, 14),
							PartPose.ZERO);
					for (int s = -1; s <= 1; s += 2) {
						g.addOrReplaceChild("sf_l" + (s < 0 ? "r" : "l"),
								CubeListBuilder.create().texOffs(U_TEND_B, V_TEND_B).addBox(-0.6f, 0.0f, -0.9f, 1.2f, 6.2f, 1.8f),
								PartPose.offsetAndRotation(s * 6.0f, 4.6f, -4.0f, 0.36f, 0.0f, -s * 0.12f));
						g.addOrReplaceChild("sf_b" + (s < 0 ? "r" : "l"),
								CubeListBuilder.create().texOffs(U_TEND_B, V_TEND_B).addBox(-0.6f, 0.0f, -0.9f, 1.2f, 5.8f, 1.8f),
								PartPose.offsetAndRotation(s * 6.0f, 4.9f, 2.2f, 0.42f, 0.0f, -s * 0.12f));
					}

					// 8 asymmetrically angled, gracefully backward-curved thorny rib-quills (NO vertical candy sticks!)
					float[][] quills = {
							{ 2.6f, 4.2f, -5.2f, -0.55f,  0.22f,  0.62f, 4.4f},
							{-2.8f, 4.2f, -4.6f, -0.62f, -0.18f, -0.68f, 4.8f},
							{ 3.8f, 4.4f, -1.2f, -0.68f,  0.15f,  0.88f, 5.0f},
							{-3.6f, 4.4f, -0.6f, -0.62f, -0.25f, -0.82f, 4.6f},
							{ 3.4f, 4.4f,  2.8f, -0.82f,  0.10f,  0.76f, 4.5f},
							{-3.6f, 4.4f,  3.4f, -0.88f, -0.12f, -0.78f, 4.9f},
							{ 0.4f, 3.9f, -2.5f, -0.78f,  0.08f,  0.14f, 4.6f},
							{-0.5f, 3.9f,  4.8f, -1.05f, -0.10f, -0.12f, 4.4f},
					};
					for (int i = 0; i < quills.length; i++) {
						float[] q = quills[i];
						addCurvedHorn3(g, "q" + i, q[0], q[1], q[2], q[3], q[4], q[5],
								1.8f, q[6], 1.8f,
								1.2f, q[6] * 0.85f, 1.2f, -0.34f, -q[5] * 0.22f,
								0.7f, q[6] * 0.72f, 0.8f, -0.28f, -q[5] * 0.18f,
								U_HORN_UP, V_HORN_UP);
					}
					// 2 thicker sinuous coiled whip-tendrils erupting from the shoulders!
					addWhip4(g, "t0", 4.6f, 4.8f, -3.5f, -0.28f, 0.25f, 0.92f,
							2.2f, 5.5f, 0.22f, 0.18f,
							1.7f, 5.5f, 0.45f, -0.32f,
							1.2f, 5.0f, 0.48f, -0.25f,
							0.8f, 4.0f, 0.35f, -0.15f);
					addWhip4(g, "t1", -4.6f, 4.8f, -3.5f, -0.28f, -0.25f, -0.92f,
							2.2f, 5.5f, 0.22f, -0.18f,
							1.7f, 5.5f, 0.45f, 0.32f,
							1.2f, 5.0f, 0.48f, 0.25f,
							0.8f, 4.0f, 0.35f, 0.15f);
				}

				case PIG -> {
					// Vanilla Pig head pivot (0, 12, -6), box (-4,-4,-8, 8,8,8), snout (-2,0,-9, 4,3,1)
					PartDefinition head = g.addOrReplaceChild("head",
							CubeListBuilder.create()
									.texOffs(U_MASK_QUD, V_MASK_QUD).addBox(-4.2f, -4.4f, -8.5f, 8, 6, 6)
									.texOffs(U_CHITIN, V_CHITIN).addBox(-4.3f, -4.8f, -3.5f, 9, 5, 4)
									// Armored muzzle bridge covering pink snout!
									.texOffs(U_CHITIN, V_CHITIN).addBox(-2.6f, -0.4f, -9.2f, 5.2f, 3.0f, 2.2f),
							PartPose.offset(0.0f, 12.0f, -6.0f));
					head.addOrReplaceChild("jaw",
							CubeListBuilder.create().texOffs(U_MAW_QUD, V_MAW_QUD).addBox(-3.8f, 0.0f, -7.8f, 8, 3, 5),
							PartPose.offsetAndRotation(0.0f, 1.5f, -1.0f, 0.14f, 0.0f, 0.0f));
					// Massive 3-segment swept-up curved boar tusks erupting organically from lower cheek corners!
					for (int s = -1; s <= 1; s += 2) {
						addCurvedHorn3(head, s < 0 ? "tusk_r" : "tusk_l",
								s * 3.6f, 2.0f, -7.2f,
								1.15f, -s * 0.25f, s * 0.65f,
								2.0f, 3.8f, 2.0f,
								1.4f, 3.8f, 1.4f, -0.58f, -s * 0.28f,
								0.9f, 3.5f, 0.9f, -0.52f, -s * 0.22f,
								U_HORN_UP, V_HORN_UP);
					}

					// Hunched muscular boar shoulder hump + clinging angled flank rib-claws!
					g.addOrReplaceChild("hump",
							CubeListBuilder.create()
									.texOffs(U_CHITIN, V_CHITIN).addBox(-4.8f, 8.2f, -7.6f, 9.6f, 3, 8)
									.texOffs(U_SPINE, V_SPINE).addBox(-3.2f, 9.0f, -0.2f, 6.4f, 2, 8),
							PartPose.ZERO);
					for (int s = -1; s <= 1; s += 2) {
						g.addOrReplaceChild("pf_" + (s < 0 ? "r" : "l") + "0",
								CubeListBuilder.create().texOffs(U_TEND_B, V_TEND_B).addBox(-0.6f, 0.0f, -0.9f, 1.2f, 5.2f, 1.8f),
								PartPose.offsetAndRotation(s * 5.2f, 10.2f, -4.2f, 0.36f, 0.0f, -s * 0.14f));
						g.addOrReplaceChild("pf_" + (s < 0 ? "r" : "l") + "1",
								CubeListBuilder.create().texOffs(U_TEND_B, V_TEND_B).addBox(-0.6f, 0.0f, -0.9f, 1.2f, 4.8f, 1.8f),
								PartPose.offsetAndRotation(s * 5.2f, 10.6f, 1.4f, 0.42f, 0.0f, -s * 0.14f));
					}
					// 5 backward-swept razor dorsal spine-fins stepping cleanly head -> tail!
					for (int i = 0; i < 5; i++) {
						float len = 3.8f - i * 0.35f;
						addCurvedHorn3(g, "ps_" + i, 0.0f, 8.6f + i * 0.35f, -6.2f + i * 3.1f,
								-0.68f - i * 0.11f, 0.0f, 0.0f,
								1.7f, len, 1.9f,
								1.2f, len * 0.86f, 1.3f, -0.28f, 0.0f,
								0.7f, len * 0.72f, 0.8f, -0.22f, 0.0f,
								U_HORN_UP, V_HORN_UP);
					}
					// 2 coiled lash-tendrils sweeping out & forward + barbed tail-whip!
					addWhip4(g, "t0", 4.2f, 10.6f, -1.8f, 0.12f, 0.25f, 0.85f,
							2.1f, 5.2f, 0.22f, 0.16f,
							1.6f, 5.0f, 0.45f, -0.32f,
							1.1f, 4.6f, 0.48f, -0.26f,
							0.7f, 3.8f, 0.38f, -0.14f);
					addWhip4(g, "t1", -4.2f, 10.6f, -1.8f, 0.12f, -0.25f, -0.85f,
							2.1f, 5.2f, 0.22f, -0.16f,
							1.6f, 5.0f, 0.45f, 0.32f,
							1.1f, 4.6f, 0.48f, 0.26f,
							0.7f, 3.8f, 0.38f, 0.14f);
					addWhip4(g, "t2", 0.0f, 11.4f, 7.6f, -0.88f, 0.0f, 0.0f,
							1.8f, 4.5f, 0.30f, 0.0f,
							1.3f, 4.5f, 0.56f, 0.0f,
							0.9f, 4.2f, 0.62f, 0.0f,
							0.6f, 3.2f, 0.42f, 0.0f);
				}

				case SKELETON -> {
					// Hooded wraith mask + extended jagged jaw + swept dark cranial spikes
					PartDefinition head = g.addOrReplaceChild("head",
							CubeListBuilder.create()
									.texOffs(U_MASK_HUM, V_MASK_HUM).addBox(-4.5f, -8.5f, -4.5f, 9, 9, 9)
									.texOffs(U_CHITIN, V_CHITIN).addBox(-4.8f, -9.2f, -1.8f, 10, 3, 7),
							PartPose.ZERO);
					head.addOrReplaceChild("jaw",
							CubeListBuilder.create().texOffs(U_MAW_HUM, V_MAW_HUM).addBox(-4.0f, 0.0f, -5.7f, 8, 4, 6),
							PartPose.offsetAndRotation(0.0f, -2.3f, 0.4f, 0.22f, 0.0f, 0.0f));
					for (int s = -1; s <= 1; s += 2) {
						addCurvedHorn3(head, s < 0 ? "sk_r" : "sk_l",
								s * 3.4f, -7.8f, 1.0f,
								-0.78f, s * 0.25f, s * 0.35f,
								1.6f, 3.8f, 1.7f, 1.1f, 3.6f, 1.2f, -0.28f, -s * 0.14f, 0.6f, 3.0f, 0.7f, -0.22f, 0.0f,
								U_HORN_UP, V_HORN_UP);
					}

					// Dark flesh-bound spine, hooded mantle & exposed bone-rib harness gripping front chest!
					g.addOrReplaceChild("wraith_spine",
							CubeListBuilder.create()
									.texOffs(U_SPINE, V_SPINE).addBox(-2.2f, -2.0f, 1.6f, 4, 14, 3)
									.texOffs(U_CHITIN, V_CHITIN).addBox(-4.6f, -0.8f, -2.4f, 9.2f, 4.2f, 6.2f)
									.texOffs(U_MUSCLE, V_MUSCLE).addBox(-4.2f, 3.2f, -2.2f, 8.4f, 9.0f, 4.4f)
									// Glowing central lich rib-core + exposed ivory rib straps
									.texOffs(U_SAC, V_SAC).addBox(-1.8f, 3.0f, -2.8f, 3.6f, 4.0f, 1.2f)
									.texOffs(U_HORN_HZ, V_HORN_HZ).addBox(-4.4f, 3.8f, -2.7f, 8.8f, 1.2f, 1.2f)
									.texOffs(U_HORN_HZ, V_HORN_HZ).addBox(-4.2f, 6.2f, -2.6f, 8.4f, 1.1f, 1.1f)
									.texOffs(U_HORN_HZ, V_HORN_HZ).addBox(-3.6f, 8.4f, -2.5f, 7.2f, 1.0f, 1.0f)
									// Tattered wraith waist drape
									.texOffs(U_MEM, V_MEM).addBox(-3.8f, 11.4f, -2.3f, 7.6f, 5.5f, 4.8f),
							PartPose.ZERO);

					// 3 pairs of sweeping multi-segment curved bone-rib scythe-wings opened WIDE!
					for (int s = -1; s <= 1; s += 2) {
						PartDefinition wing = g.addOrReplaceChild(s < 0 ? "wing_r" : "wing_l",
								CubeListBuilder.create()
										.texOffs(U_MEM, V_MEM).addBox(s > 0 ? 0.5f : -9.5f, -3.5f, 0.4f, 9, 12, 0.6f),
								PartPose.offsetAndRotation(s * 2.2f, 0.5f, 2.8f, -0.14f, -s * 0.16f, 0.0f));
						float[][] ribs = {
								{ 0.0f, -0.5f, 1.38f, 5.8f, 5.5f, 4.6f},
								{ 0.0f,  3.2f, 1.48f, 5.2f, 4.8f, 4.0f},
								{ 0.0f,  6.8f, 1.60f, 4.2f, 3.8f, 3.2f},
						};
						for (int r = 0; r < ribs.length; r++) {
							float[] rb = ribs[r];
							addCurvedHorn3(wing, "rib_" + r, s * 0.6f, rb[1], 0.0f,
									-0.25f, 0.0f, s * rb[2],
									1.5f, rb[3], 1.5f,
									1.1f, rb[4], 1.1f, -0.18f, -s * 0.34f,
									0.6f, rb[5], 0.7f, -0.14f, -s * 0.36f,
									U_HORN_UP, V_HORN_UP);
						}
					}

					// 2 tall sinuous 4-segment wraith-tendrils arching over the shoulders!
					addWhip4(g, "t0", 3.0f, -0.5f, 2.8f, -0.22f, 0.16f, 0.58f,
							2.4f, 7.8f, 0.12f, 0.20f,
							1.8f, 7.6f, 0.38f, -0.32f,
							1.2f, 7.0f, 0.54f, -0.28f,
							0.8f, 5.5f, 0.42f, -0.12f);
					addWhip4(g, "t1", -3.0f, -0.5f, 2.8f, -0.22f, -0.16f, -0.58f,
							2.4f, 7.8f, 0.12f, -0.20f,
							1.8f, 7.6f, 0.38f, 0.32f,
							1.2f, 7.0f, 0.54f, 0.28f,
							0.8f, 5.5f, 0.42f, 0.12f);
				}

				default -> {
					g.addOrReplaceChild("shoulder",
							CubeListBuilder.create()
									.texOffs(U_CHITIN, V_CHITIN).addBox(-4.5f, -3.0f, -2.5f, 9, 6, 5),
							PartPose.ZERO);
					for (int i = 0; i < 4; i++) {
						float side = (i % 2 == 0) ? 1.0f : -1.0f;
						addWhip4(g, "t" + i, side * 3.0f, (i < 2 ? -2.0f : 2.5f), 1.5f,
								-0.30f, side * 0.15f, side * (i < 2 ? 0.58f : 0.92f),
								2.4f, 7.2f, 0.14f, side * 0.18f,
								1.8f, 7.0f, 0.38f, -side * 0.28f,
								1.3f, 6.4f, 0.48f, -side * 0.24f,
								0.8f, 5.0f, 0.34f, -side * 0.12f);
					}
				}
			}

			return LayerDefinition.create(mesh, 256, 256);
		}

		@Override
		public void setupAnim(S st) {
			float a = st.ageInTicks;

			// Fallback head tracking (overridden cleanly by HumanoidModel sync when available)
			if (this.headPart != null) {
				this.headPart.yRot = st.yRot * Mth.DEG_TO_RAD;
				this.headPart.xRot = st.xRot * Mth.DEG_TO_RAD;
				this.headPart.zRot = 0.0f;
			}
			// Breathing/snapping jaw animation!
			if (this.jawPart != null) {
				float seed = (st.entityType != null ? st.entityType.hashCode() : 0) * 0.1f;
				float bite = Math.max(0.0f, Mth.sin(a * 0.22f + seed));
				this.jawPart.xRot = 0.16f + bite * bite * 0.34f;
			}
			// Wing breathing / flapping motion for Chicken, Villager mantle & Skeleton rib-wings!
			if (this.wingL != null && this.wingR != null) {
				float flapAmp = (this.arch == Archetype.CHICKEN) ? 0.34f : 0.14f;
				float flapSpd = (this.arch == Archetype.CHICKEN) ? 0.38f : 0.14f;
				float flap = Mth.sin(a * flapSpd) * flapAmp;
				this.wingL.yRot = -0.35f - flap * 0.6f;
				this.wingR.yRot = 0.35f + flap * 0.6f;
				this.wingL.zRot = (this.arch == Archetype.CHICKEN ? -0.32f : 0.22f) + flap;
				this.wingR.zRot = (this.arch == Archetype.CHICKEN ? 0.32f : -0.22f) - flap;
			}
			// Organic multi-phase writhing along all 4-segment tentacles!
			for (int i = 0; i < this.whips.length; i++) {
				ModelPart p0 = this.whips[i];
				float side = (i % 2 == 0) ? 1.0f : -1.0f;
				float phase = a * 0.17f + i * 1.37f;
				p0.xRot = this.whipBaseRot[i][0] + Mth.sin(phase) * 0.16f;
				p0.zRot = this.whipBaseRot[i][2] + Mth.cos(phase * 0.85f) * 0.14f * side;
				if (p0.hasChild("s1")) {
					ModelPart p1 = p0.getChild("s1");
					p1.xRot = 0.18f + Mth.sin(phase + 0.8f) * 0.22f;
					if (p1.hasChild("s2")) {
						ModelPart p2 = p1.getChild("s2");
						p2.xRot = 0.38f + Mth.cos(phase * 1.15f + 1.2f) * 0.26f;
						if (p2.hasChild("s3")) {
							p2.getChild("s3").xRot = 0.48f + Mth.sin(phase * 1.35f + 1.9f) * 0.30f;
						}
					}
				}
			}
		}
	}
}
