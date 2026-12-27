package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.client.SymbioteHostState;
import net.minecraft.client.model.EntityModel;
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
 * UNIVERSAL PER-SPECIES 3D Symbiote Host RenderLayer (v1.7.1):
 * - Wraps EVERY real mob's native 3D model in animated liquid-slime (RenderTypes.energySwirl)!
 * - Renders a UNIQUE, species-specific 3D Symbiote mutation silhouette for EACH creature:
 *     * ZOMBIE:   mutated blade-arm claw + jagged dorsal spine ridge + 2 arching shoulder tendrils!
 *     * SPIDER:   massive pulsing dorsal crystal sac + 4 overarching arachnid-scythe blades!
 *     * VILLAGER/GUARD/SPARTAN: high royal predator collar + 4 wide crossed wing-tendrils + crest!
 *     * GIGA-VILLAGER/GOLEM:    colossal twin titan horns + spiked pauldrons + 6 massive tendrils!
 *     * COW:      swept mutated bull-horns + bloated rib-sacs + whipping tail + 2 forward shoulder whips!
 *     * CHICKEN:  wide razor-bat mutated wings + spiky tail-plume + horn crest + 2 neck feelers!
 *     * SHEEP:    bristling halo of 8 thorny wool-tendril quills radiating all around the fleece!
 *     * PIG:      armored jagged boar spine-ridge + oversized curving snout tusks + rear spikes!
 *     * SKELETON: floating bone-rib wings + jagged dorsal spinal shards!
 */
public class SymbioteMobLayer<S extends LivingEntityRenderState, M extends EntityModel<S>> extends RenderLayer<S, M> {
	private static final Identifier[] SWIRL = {
			SmartHordeMod.id("textures/entity/symbiote_swirl_black.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_red.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_white.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_green.png"),
			SmartHordeMod.id("textures/entity/symbiote_swirl_purple.png")
	};
	private static final Identifier[] TEX = {
			SmartHordeMod.id("textures/entity/symbiote_black.png"),
			SmartHordeMod.id("textures/entity/symbiote_red.png"),
			SmartHordeMod.id("textures/entity/symbiote_white.png"),
			SmartHordeMod.id("textures/entity/symbiote_green.png"),
			SmartHordeMod.id("textures/entity/symbiote_purple.png")
	};
	private static final Identifier[] EYES = {
			SmartHordeMod.id("textures/entity/symbiote_black_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_red_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_white_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_green_eyes.png"),
			SmartHordeMod.id("textures/entity/symbiote_purple_eyes.png")
	};

	public enum Archetype {
		DEFAULT, ZOMBIE, SPIDER, VILLAGER, GIGA, COW, CHICKEN, SHEEP, PIG, SKELETON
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
		if (path.contains("buff_villager") || path.contains("golem") || path.contains("zombie_scientist") || path.contains("warden")) {
			return Archetype.GIGA;
		}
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

		// 1. Animated rippling liquid-slime swirl wrapping the mob's EXACT real 3D model!
		float t = st.ageInTicks;
		float u = (t * 0.014f) % 1.0f;
		float w = (t * 0.009f) % 1.0f;
		ps.pushPose();
		ps.scale(1.04f, 1.04f, 1.04f);
		col.order(1).submitModel(this.getParentModel(), st, ps,
				RenderTypes.energySwirl(SWIRL[v], u, w), 0x00F000F0, OverlayTexture.NO_OVERLAY, st.outlineColor);
		ps.popPose();

		// 2. Species-specific bespoke 3D Symbiote horror anatomy!
		Archetype arch = resolveArchetype(st.entityType);
		SpeciesSymbioteModel<S> model = this.models[arch.ordinal()];
		ps.pushPose();
		// Align root cleanly around mob center-ground (ground y=1.501 in MC model space)
		float hScale = (arch == Archetype.GIGA || arch == Archetype.CHICKEN || arch == Archetype.SHEEP
				|| arch == Archetype.COW || arch == Archetype.PIG || arch == Archetype.SPIDER)
				? 1.0f
				: Mth.clamp(st.boundingBoxHeight / 1.9f, 0.7f, 1.4f);
		if (arch == Archetype.DEFAULT) {
			ps.translate(0.0f, 1.501f - st.boundingBoxHeight * 0.58f, st.boundingBoxWidth * 0.30f);
			float s = Mth.clamp(st.boundingBoxHeight / 1.85f, 0.45f, 1.55f);
			ps.scale(s, s, s);
		} else {
			ps.translate(0.0f, 0.0f, 0.0f);
			ps.scale(hScale, hScale, hScale);
		}
		model.setupAnim(st);
		col.order(2).submitModel(model, st, ps, RenderTypes.entityCutout(TEX[v]), light, OverlayTexture.NO_OVERLAY, st.outlineColor);
		col.order(3).submitModel(model, st, ps, RenderTypes.eyes(EYES[v]), 0x00F000F0, OverlayTexture.NO_OVERLAY, st.outlineColor);
		ps.popPose();
	}

	/** Distinct sculpted 3D Symbiote mutation anatomy per mob archetype (256x256 UV)! */
	public static final class SpeciesSymbioteModel<S extends LivingEntityRenderState> extends EntityModel<S> {
		private final Archetype arch;
		private final ModelPart group;

		SpeciesSymbioteModel(Archetype arch, ModelPart root) {
			super(root);
			this.arch = arch;
			this.group = root.getChild("g");
		}

		private static void addTentacle(PartDefinition parent, String name, float ox, float oy, float oz,
										float bx, float by, float bz, float l1, float l2, float l3) {
			PartDefinition tb = parent.addOrReplaceChild(name,
					CubeListBuilder.create().texOffs(0, 52).addBox(-1.5f, -l1, -1.5f, 3, (int) l1, 3),
					PartPose.offsetAndRotation(ox, oy, oz, bx, by, bz)
			);
			PartDefinition tm = tb.addOrReplaceChild("mid",
					CubeListBuilder.create().texOffs(18, 52).addBox(-1.0f, -l2, -1.0f, 2, (int) l2, 2),
					PartPose.offset(0.0f, -l1 + 1.0f, 0.0f)
			);
			tm.addOrReplaceChild("tip",
					CubeListBuilder.create().texOffs(32, 52).addBox(-0.8f, -l3, -0.8f, 2, (int) l3, 2),
					PartPose.offset(0.0f, -l2 + 1.0f, 0.0f)
			);
		}

		public static LayerDefinition build(Archetype arch) {
			MeshDefinition mesh = new MeshDefinition();
			PartDefinition g = mesh.getRoot().addOrReplaceChild("g", CubeListBuilder.create(), PartPose.ZERO);

			switch (arch) {
				case ZOMBIE -> {
					// Huge mutated blade-claw replacing right arm + hunched jagged dorsal spine + 2 over-shoulder whips!
					g.addOrReplaceChild("claw_blade",
							CubeListBuilder.create()
									.texOffs(84, 24).addBox(-9.5f, 1.0f, -3.5f, 4, 8, 6)
									.texOffs(32, 52).addBox(-9.0f, 8.5f, -8.5f, 3, 2, 13)
									.texOffs(32, 52).addBox(-8.5f, 10.5f, -12.0f, 2, 2, 9),
							PartPose.ZERO
					);
					g.addOrReplaceChild("spine_ridge",
							CubeListBuilder.create()
									.texOffs(84, 24).addBox(-1.5f, -2.5f, 2.2f, 3, 4, 5)
									.texOffs(84, 24).addBox(-1.5f, 2.5f, 2.5f, 3, 4, 5)
									.texOffs(84, 24).addBox(-1.5f, 7.0f, 2.2f, 3, 3, 4),
							PartPose.ZERO
					);
					addTentacle(g, "t0", 3.5f, 1.0f, 2.8f, -0.35f, 0.0f, 0.65f, 11, 10, 9);
					addTentacle(g, "t1", -3.5f, 1.0f, 2.8f, -0.35f, 0.0f, -0.65f, 11, 10, 9);
				}
				case SPIDER -> {
					// Bloated spiked egg-sac dorsal crown + 4 towering arachnid scythe-blades + glowing fang horns!
					g.addOrReplaceChild("sac",
							CubeListBuilder.create()
									.texOffs(0, 24).addBox(-4.5f, 6.0f, 2.0f, 9, 6, 10)
									.texOffs(84, 24).addBox(-3.0f, 3.0f, 4.0f, 2, 4, 3)
									.texOffs(84, 24).addBox(1.5f, 2.0f, 7.0f, 2, 5, 3),
							PartPose.ZERO
					);
					addTentacle(g, "t0", 4.5f, 12.0f, 2.0f, -0.45f, 0.35f, 0.85f, 10, 10, 8);
					addTentacle(g, "t1", -4.5f, 12.0f, 2.0f, -0.45f, -0.35f, -0.85f, 10, 10, 8);
					addTentacle(g, "t2", 4.0f, 12.0f, 8.0f, -0.75f, -0.25f, 0.72f, 11, 9, 8);
					addTentacle(g, "t3", -4.0f, 12.0f, 8.0f, -0.75f, 0.25f, -0.72f, 11, 9, 8);
				}
				case VILLAGER -> {
					// Royal Predator collar + jagged head-crest + 4 wide crossed wing-tendrils!
					g.addOrReplaceChild("collar",
							CubeListBuilder.create()
									.texOffs(84, 24).addBox(-7.5f, -2.5f, -2.5f, 3, 6, 6)
									.texOffs(84, 24).addBox(4.5f, -2.5f, -2.5f, 3, 6, 6)
									.texOffs(84, 24).addBox(-5.0f, -4.5f, 1.5f, 10, 5, 3)
									// Tall jagged symbiote crown over head!
									.texOffs(32, 52).addBox(-1.2f, -15.0f, -1.0f, 2, 6, 3)
									.texOffs(32, 52).addBox(-4.5f, -13.0f, -0.5f, 2, 5, 2)
									.texOffs(32, 52).addBox(2.5f, -13.0f, -0.5f, 2, 5, 2),
							PartPose.ZERO
					);
					addTentacle(g, "t0", 4.0f, 1.0f, 3.0f, -0.2f, 0.0f, 0.92f, 12, 11, 9);
					addTentacle(g, "t1", -4.0f, 1.0f, 3.0f, -0.2f, 0.0f, -0.92f, 12, 11, 9);
					addTentacle(g, "t2", 3.2f, 6.0f, 3.0f, -0.35f, 0.0f, 1.15f, 10, 10, 8);
					addTentacle(g, "t3", -3.2f, 6.0f, 3.0f, -0.35f, 0.0f, -1.15f, 10, 10, 8);
				}
				case GIGA -> {
					// COLOSSAL TITAN: twin giant horns, battering-ram shoulder spikes, chest rib-fins + 6 massive tendrils!
					g.addOrReplaceChild("titan_armor",
							CubeListBuilder.create()
									.texOffs(84, 24).addBox(-14.0f, -16.0f, -5.0f, 5, 9, 9)
									.texOffs(84, 24).addBox(9.0f, -16.0f, -5.0f, 5, 9, 9)
									// Giant titan curved horns rising above skull!
									.texOffs(0, 52).addBox(-8.5f, -29.0f, -2.0f, 4, 14, 4)
									.texOffs(0, 52).addBox(4.5f, -29.0f, -2.0f, 4, 14, 4)
									// Jagged chest crest fins
									.texOffs(84, 24).addBox(-7.0f, -8.0f, -9.0f, 14, 5, 3),
							PartPose.ZERO
					);
					for (int i = 0; i < 6; i++) {
						float side = (i % 2 == 0) ? 1.0f : -1.0f;
						float row = (i / 2);
						addTentacle(g, "t" + i, side * (8.0f - row * 1.2f), -12.0f + row * 7.0f, 5.5f,
								-0.3f - row * 0.15f, 0.0f, side * (0.55f + row * 0.28f), 16, 15, 13);
					}
				}
				case COW -> {
					// Swept mutated bull-horns + bloated rib-sacs + whipping tail + 2 forward impaling shoulder whips!
					g.addOrReplaceChild("cow_horns",
							CubeListBuilder.create()
									.texOffs(32, 52).addBox(-6.5f, 0.0f, -15.5f, 2, 2, 8)
									.texOffs(32, 52).addBox(4.5f, 0.0f, -15.5f, 2, 2, 8)
									.texOffs(84, 24).addBox(-8.0f, 5.0f, -2.0f, 3, 6, 8)
									.texOffs(84, 24).addBox(5.0f, 5.0f, -2.0f, 3, 6, 8),
							PartPose.ZERO
					);
					addTentacle(g, "t0", 4.5f, 6.0f, -4.5f, 0.55f, 0.35f, 0.65f, 10, 9, 8);
					addTentacle(g, "t1", -4.5f, 6.0f, -4.5f, 0.55f, -0.35f, -0.65f, 10, 9, 8);
					addTentacle(g, "t2", 0.0f, 6.5f, 9.0f, -1.05f, 0.0f, 0.0f, 12, 11, 9);
				}
				case CHICKEN -> {
					// Wide jagged razor-bat wings + spiky tail plume + sharp crest horn + 2 twitching feelers!
					g.addOrReplaceChild("wings",
							CubeListBuilder.create()
									.texOffs(84, 24).addBox(3.5f, 13.0f, -2.0f, 9, 2, 7)
									.texOffs(32, 52).addBox(11.5f, 12.5f, -4.0f, 2, 2, 10)
									.texOffs(84, 24).addBox(-12.5f, 13.0f, -2.0f, 9, 2, 7)
									.texOffs(32, 52).addBox(-13.5f, 12.5f, -4.0f, 2, 2, 10)
									// Razor head crest
									.texOffs(32, 52).addBox(-1.0f, 7.0f, -5.0f, 2, 5, 4),
							PartPose.ZERO
					);
					addTentacle(g, "t0", 1.8f, 14.0f, 3.5f, -0.85f, 0.3f, 0.45f, 6, 6, 5);
					addTentacle(g, "t1", -1.8f, 14.0f, 3.5f, -0.85f, -0.3f, -0.45f, 6, 6, 5);
				}
				case SHEEP -> {
					// Halo of 8 thorny wool-tendril quills radiating all around the fleece!
					for (int i = 0; i < 8; i++) {
						float ang = (float) (i * Math.PI * 2.0 / 8.0);
						float ox = Mth.cos(ang) * 5.2f;
						float oz = Mth.sin(ang) * 6.5f;
						addTentacle(g, "t" + i, ox, 8.5f, oz,
								Mth.sin(ang) * 0.65f, 0.0f, Mth.cos(ang) * 0.65f, 7, 7, 6);
					}
				}
				case PIG -> {
					// Armored jagged boar spine-ridge + oversized curving snout tusks + side whip-tusks!
					g.addOrReplaceChild("boar",
							CubeListBuilder.create()
									.texOffs(84, 24).addBox(-1.5f, 7.0f, -6.0f, 3, 4, 13)
									.texOffs(84, 24).addBox(-1.0f, 4.0f, -3.0f, 2, 4, 8)
									// Oversized curving snout tusks!
									.texOffs(32, 52).addBox(-4.2f, 10.5f, -15.5f, 2, 2, 6)
									.texOffs(32, 52).addBox(2.2f, 10.5f, -15.5f, 2, 2, 6),
							PartPose.ZERO
					);
					addTentacle(g, "t0", 4.5f, 10.5f, 2.0f, -0.4f, 0.0f, 0.85f, 8, 7, 6);
					addTentacle(g, "t1", -4.5f, 10.5f, 2.0f, -0.4f, 0.0f, -0.85f, 8, 7, 6);
				}
				case SKELETON -> {
					// Floating bone-rib wings + jagged dorsal spine shards!
					g.addOrReplaceChild("rib_wings",
							CubeListBuilder.create()
									.texOffs(84, 24).addBox(-1.2f, -4.0f, 2.5f, 2, 16, 2)
									.texOffs(32, 52).addBox(2.0f, 0.0f, 2.8f, 10, 2, 2)
									.texOffs(32, 52).addBox(-12.0f, 0.0f, 2.8f, 10, 2, 2)
									.texOffs(32, 52).addBox(2.0f, 4.0f, 2.8f, 9, 2, 2)
									.texOffs(32, 52).addBox(-11.0f, 4.0f, 2.8f, 9, 2, 2)
									.texOffs(32, 52).addBox(2.0f, 8.0f, 2.8f, 7, 2, 2)
									.texOffs(32, 52).addBox(-9.0f, 8.0f, 2.8f, 7, 2, 2),
							PartPose.ZERO
					);
					addTentacle(g, "t0", 3.5f, -1.0f, 3.0f, -0.25f, 0.0f, 0.72f, 11, 10, 9);
					addTentacle(g, "t1", -3.5f, -1.0f, 3.0f, -0.25f, 0.0f, -0.72f, 11, 10, 9);
				}
				default -> {
					for (int i = 0; i < 4; i++) {
						float side = (i % 2 == 0) ? 1.0f : -1.0f;
						addTentacle(g, "t" + i, side * 3.0f, (i < 2 ? -2.0f : 2.5f), 0.0f,
								-0.35f, 0.0f, side * (i < 2 ? 0.58f : 0.92f), 11, 10, 9);
					}
				}
			}

			return LayerDefinition.create(mesh, 256, 256);
		}

		@Override
		public void setupAnim(S st) {
			float a = st.ageInTicks;
			int n = switch (this.arch) {
				case GIGA -> 6;
				case SHEEP -> 8;
				case SPIDER, VILLAGER, DEFAULT -> 4;
				case COW -> 3;
				case ZOMBIE, CHICKEN, PIG, SKELETON -> 2;
			};
			for (int i = 0; i < n; i++) {
				if (!this.group.hasChild("t" + i)) continue;
				ModelPart tb = this.group.getChild("t" + i);
				ModelPart tm = tb.getChild("mid");
				ModelPart tt = tm.getChild("tip");
				float phase = a * 0.22f + i * 1.15f;
				tm.xRot = -0.38f + Mth.sin(phase) * 0.26f;
				tm.zRot = Mth.cos(phase * 0.9f) * 0.16f;
				tt.xRot = -0.52f + Mth.cos(phase * 1.25f) * 0.32f;
			}
		}
	}
}