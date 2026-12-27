package com.smarthorde.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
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
 * Colossal Sculpted 3D Black-Crimson Symbiote Dragon: Grendel (~11.5 block wingspan at 1.85x scale).
 * - Horned angular Symbiote skull with swept-back twin demon horns, huge hinged fanged jaw & brow plates.
 * - Long sinuous 3-segment neck + ribbed armored torso with crimson chest heart backing + tucked talons.
 * - Huge articulated 2-joint bat-symbiote wings with razor clawed tips & torn membrane strips.
 * - 4 writhing 3-segment dorsal tendrils arching behind the spine.
 * - Long barbed 3-segment whipping tail terminating in twin curved scythe blades.
 * Uses pure dark-muscle UV regions on symbiote_black.png (256x256) with zero spider/eye bleed.
 */
public class GrendelModel extends EntityModel<GrendelModel.State> {
	public static class State extends LivingEntityRenderState {
		public float age;
		public boolean breathing;
		public boolean diving;
		public float flapSpeed = 1.0f;
	}

	private final ModelPart bodyRoot;
	private final ModelPart torso;
	private final ModelPart[] neck = new ModelPart[3];
	private final ModelPart head;
	private final ModelPart jaw;
	private final ModelPart wingLeftIn;
	private final ModelPart wingLeftOut;
	private final ModelPart wingRightIn;
	private final ModelPart wingRightOut;
	private final ModelPart[] tail = new ModelPart[3];
	private final ModelPart[] tendrilBase = new ModelPart[4];
	private final ModelPart[] tendrilMid = new ModelPart[4];
	private final ModelPart[] tendrilTip = new ModelPart[4];
	private final ModelPart legLeft;
	private final ModelPart legRight;

	public GrendelModel(ModelPart root) {
		super(root);
		this.bodyRoot = root.getChild("body_root");
		this.torso = this.bodyRoot.getChild("torso");

		this.neck[0] = this.torso.getChild("neck_0");
		this.neck[1] = this.neck[0].getChild("neck_1");
		this.neck[2] = this.neck[1].getChild("neck_2");
		this.head = this.neck[2].getChild("head");
		this.jaw = this.head.getChild("jaw");

		this.wingLeftIn = this.torso.getChild("wing_l_in");
		this.wingLeftOut = this.wingLeftIn.getChild("wing_l_out");
		this.wingRightIn = this.torso.getChild("wing_r_in");
		this.wingRightOut = this.wingRightIn.getChild("wing_r_out");

		this.tail[0] = this.torso.getChild("tail_0");
		this.tail[1] = this.tail[0].getChild("tail_1");
		this.tail[2] = this.tail[1].getChild("tail_2");

		for (int i = 0; i < 4; i++) {
			this.tendrilBase[i] = this.torso.getChild("tendril_" + i);
			this.tendrilMid[i] = this.tendrilBase[i].getChild("mid");
			this.tendrilTip[i] = this.tendrilMid[i].getChild("tip");
		}
		this.legLeft = this.torso.getChild("leg_l");
		this.legRight = this.torso.getChild("leg_r");
	}

	private static void addSweptHorn(PartDefinition parent, String name,
									 float ox, float oy, float oz, float rx, float ry, float rz,
									 float s1, float l1, float s2, float l2, float s3, float l3) {
		PartDefinition b = parent.addOrReplaceChild(name,
				CubeListBuilder.create().texOffs(128, 0).addBox(-s1 * 0.5f, -l1, -s1 * 0.5f, s1, l1, s1),
				PartPose.offsetAndRotation(ox, oy, oz, rx, ry, rz));
		PartDefinition m = b.addOrReplaceChild("m",
				CubeListBuilder.create().texOffs(128, 0).addBox(-s2 * 0.5f, -l2, -s2 * 0.5f, s2, l2, s2),
				PartPose.offsetAndRotation(0.0f, -l1 + 0.6f, 0.0f, -0.30f, 0.0f, 0.0f));
		m.addOrReplaceChild("t",
				CubeListBuilder.create().texOffs(192, 0).addBox(-s3 * 0.5f, -l3, -s3 * 0.5f, s3, l3, s3),
				PartPose.offsetAndRotation(0.0f, -l2 + 0.5f, 0.0f, -0.26f, 0.0f, 0.0f));
	}

	private static void buildWing(PartDefinition torso, String prefix, float side) {
		// Joint 1: Inner wing arm extending outward along side * X
		float wIn = 22.0f;
		PartDefinition wingIn = torso.addOrReplaceChild(prefix + "_in",
				CubeListBuilder.create()
						// Muscular leading-edge humerus bone (22 x 3 x 3)
						.texOffs(0, 228).addBox(side > 0 ? 0.0f : -wIn, -1.6f, -1.6f, wIn, 3.0f, 3.0f)
						// Broad dark inner membrane stretching behind bone (+Z)
						.texOffs(0, 176).addBox(side > 0 ? 0.0f : -wIn + 1.0f, -0.4f, 0.8f, wIn - 1.0f, 0.8f, 14.0f)
						// Inner membrane rib bone
						.texOffs(18, 52).addBox(side > 0 ? 9.5f : -11.5f, -1.0f, 1.0f, 2.0f, 1.8f, 14.5f)
						// Trailing torn dark membrane strips (2 jagged strips flapping behind)
						.texOffs(168, 176).addBox(side > 0 ? 2.5f : -7.5f, -0.35f, 14.5f, 5.0f, 0.65f, 6.5f)
						.texOffs(168, 176).addBox(side > 0 ? 12.0f : -18.0f, -0.35f, 14.5f, 6.0f, 0.65f, 8.0f),
				PartPose.offset(side * 5.6f, -3.4f, -4.5f)
		);
		// Shoulder razor bone spur
		wingIn.addOrReplaceChild("shoulder_spur",
				CubeListBuilder.create().texOffs(192, 0).addBox(-0.8f, -1.0f, -4.8f, 1.6f, 2.0f, 4.8f),
				PartPose.offsetAndRotation(side * 3.5f, -1.0f, -1.2f, -0.25f, side * 0.25f, 0.0f));

		// Joint 2: Outer articulated wing arm (24 units long)
		float wOut = 24.0f;
		PartDefinition wingOut = wingIn.addOrReplaceChild(prefix + "_out",
				CubeListBuilder.create()
						// Forearm leading-edge wing bone (24 x 2 x 2)
						.texOffs(60, 228).addBox(side > 0 ? 0.0f : -wOut, -1.2f, -1.2f, wOut, 2.2f, 2.2f)
						// Massive sweeping outer bat-symbiote membrane
						.texOffs(80, 176).addBox(side > 0 ? 0.0f : -wOut + 1.0f, -0.35f, 0.6f, wOut - 1.0f, 0.7f, 17.0f)
						// 3 radiating jagged wing-finger rib bones
						.texOffs(18, 52).addBox(side > 0 ? 5.0f : -6.6f, -0.9f, 0.8f, 1.6f, 1.6f, 19.0f)
						.texOffs(18, 52).addBox(side > 0 ? 12.5f : -14.1f, -0.9f, 0.8f, 1.6f, 1.6f, 20.5f)
						.texOffs(18, 52).addBox(side > 0 ? 20.0f : -21.6f, -0.8f, 0.8f, 1.6f, 1.4f, 18.0f)
						// 3 jagged trailing torn membrane strips
						.texOffs(168, 176).addBox(side > 0 ? 1.5f : -7.0f, -0.3f, 17.0f, 5.5f, 0.6f, 8.5f)
						.texOffs(168, 176).addBox(side > 0 ? 9.5f : -15.5f, -0.3f, 17.0f, 6.0f, 0.6f, 10.0f)
						.texOffs(168, 176).addBox(side > 0 ? 17.0f : -23.0f, -0.3f, 17.0f, 6.0f, 0.6f, 7.5f),
				PartPose.offset(side * (wIn - 1.0f), 0.0f, 0.0f)
		);
		// Curved twin razor wrist talons & wing-tip claw!
		wingOut.addOrReplaceChild("wrist_claw_a",
				CubeListBuilder.create().texOffs(192, 0).addBox(-0.75f, -0.75f, -7.2f, 1.5f, 1.5f, 7.2f),
				PartPose.offsetAndRotation(side * 1.2f, -0.4f, -1.0f, -0.22f, side * 0.28f, 0.0f));
		wingOut.addOrReplaceChild("wrist_claw_b",
				CubeListBuilder.create().texOffs(192, 0).addBox(-0.6f, -0.6f, -5.8f, 1.2f, 1.2f, 5.8f),
				PartPose.offsetAndRotation(side * 2.8f, 0.2f, -0.9f, 0.16f, side * 0.45f, 0.0f));
		wingOut.addOrReplaceChild("tip_claw",
				CubeListBuilder.create().texOffs(192, 0).addBox(side > 0 ? 0.0f : -7.5f, -0.65f, -1.1f, 7.5f, 1.3f, 1.8f),
				PartPose.offsetAndRotation(side * (wOut - 0.5f), -0.1f, -0.2f, 0.0f, side * -0.42f, side * -0.16f));
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();

		PartDefinition bodyRoot = root.addOrReplaceChild("body_root", CubeListBuilder.create(), PartPose.offset(0.0f, 11.0f, 0.0f));

		// Ribbed armored torso (nose faces -Z, tail faces +Z)
		PartDefinition torso = bodyRoot.addOrReplaceChild("torso",
				CubeListBuilder.create()
						// Main heavy muscular chest cavity (12 x 10 x 20)
						.texOffs(0, 140).addBox(-6.0f, -5.0f, -10.0f, 12.0f, 10.0f, 20.0f)
						// Tapered muscular abdomen / pelvis (9 x 7 x 12)
						.texOffs(72, 140).addBox(-4.5f, -3.5f, 8.5f, 9.0f, 7.0f, 12.0f)
						// Armored dorsal sternum ridge
						.texOffs(84, 24).addBox(-4.5f, -6.4f, -8.5f, 9.0f, 2.0f, 17.0f)
						// Sunken crimson fleshy heart backing on chest underside/front
						.texOffs(138, 82).addBox(-2.8f, -1.5f, -10.7f, 5.6f, 4.2f, 1.6f)
						// Dorsal jagged spine plates running down back
						.texOffs(128, 0).addBox(-1.0f, -10.2f, -7.2f, 2.0f, 4.8f, 3.2f)
						.texOffs(128, 0).addBox(-0.9f, -11.0f, -1.5f, 1.8f, 5.6f, 3.0f)
						.texOffs(128, 0).addBox(-0.9f, -10.2f, 4.2f, 1.8f, 4.8f, 3.0f)
						.texOffs(128, 0).addBox(-0.8f, -8.2f, 10.8f, 1.6f, 5.0f, 2.8f)
						.texOffs(128, 0).addBox(-0.7f, -7.4f, 16.0f, 1.4f, 4.2f, 2.6f),
				PartPose.ZERO
		);

		// 3 pairs of protruding armored rib ridges along flanks
		for (int r = 0; r < 3; r++) {
			float rz = -5.5f + r * 4.6f;
			for (int s = -1; s <= 1; s += 2) {
				torso.addOrReplaceChild("rib_" + (s < 0 ? "r" : "l") + "_" + r,
						CubeListBuilder.create().texOffs(84, 24).addBox(-1.2f, -4.2f, -1.2f, 2.4f, 8.4f, 2.2f),
						PartPose.offsetAndRotation(s * 6.4f, 0.2f, rz, 0.22f, 0.0f, s * 0.22f));
			}
		}

		// Sleek tucked predatory clawed hind-legs + compact fore-talons
		for (int s = -1; s <= 1; s += 2) {
			PartDefinition leg = torso.addOrReplaceChild(s < 0 ? "leg_r" : "leg_l",
					CubeListBuilder.create()
							.texOffs(60, 24).addBox(-2.0f, -1.0f, -2.5f, 4.0f, 9.0f, 5.0f)
							.texOffs(0, 52).addBox(-1.5f, 6.8f, -1.5f, 3.0f, 7.5f, 3.2f)
							.texOffs(192, 0).addBox(-1.6f, 13.0f, -4.8f, 1.0f, 1.6f, 4.2f)
							.texOffs(192, 0).addBox(0.6f, 13.0f, -4.8f, 1.0f, 1.6f, 4.2f),
					PartPose.offsetAndRotation(s * 5.2f, 2.2f, 12.2f, 0.65f, 0.0f, s * 0.14f)
			);
			leg.addOrReplaceChild("rear_spur",
					CubeListBuilder.create().texOffs(192, 0).addBox(-0.6f, -0.6f, 0.0f, 1.2f, 1.4f, 3.8f),
					PartPose.offsetAndRotation(0.0f, 12.6f, 1.2f, -0.35f, 0.0f, 0.0f));

			torso.addOrReplaceChild(s < 0 ? "fore_r" : "fore_l",
					CubeListBuilder.create()
							.texOffs(0, 52).addBox(-1.4f, 0.0f, -1.6f, 2.8f, 7.0f, 3.2f)
							.texOffs(192, 0).addBox(-1.3f, 6.0f, -4.2f, 0.9f, 1.5f, 3.8f)
							.texOffs(192, 0).addBox(0.4f, 6.0f, -4.2f, 0.9f, 1.5f, 3.8f),
					PartPose.offsetAndRotation(s * 5.4f, 3.4f, -5.2f, 0.78f, 0.0f, s * 0.18f));
		}

		// Long sinuous 3-segment neck extending forward (-Z)
		PartDefinition n0 = torso.addOrReplaceChild("neck_0",
				CubeListBuilder.create()
						.texOffs(120, 140).addBox(-3.5f, -3.5f, -8.5f, 7.0f, 7.0f, 9.0f)
						.texOffs(128, 0).addBox(-0.7f, -7.2f, -6.2f, 1.4f, 4.2f, 2.6f),
				PartPose.offset(0.0f, -1.8f, -9.2f)
		);
		PartDefinition n1 = n0.addOrReplaceChild("neck_1",
				CubeListBuilder.create()
						.texOffs(160, 140).addBox(-3.0f, -3.0f, -8.0f, 6.0f, 6.0f, 8.0f)
						.texOffs(128, 0).addBox(-0.6f, -6.6f, -5.8f, 1.2f, 4.0f, 2.4f),
				PartPose.offset(0.0f, -0.5f, -8.0f)
		);
		PartDefinition n2 = n1.addOrReplaceChild("neck_2",
				CubeListBuilder.create()
						.texOffs(196, 140).addBox(-2.5f, -2.5f, -7.5f, 5.0f, 5.0f, 8.0f)
						.texOffs(128, 0).addBox(-0.55f, -5.8f, -5.2f, 1.1f, 3.6f, 2.2f),
				PartPose.offset(0.0f, -0.3f, -7.5f)
		);

		// Horned angular Symbiote dragon skull
		PartDefinition head = n2.addOrReplaceChild("head",
				CubeListBuilder.create()
						// Angular broad cranium (9 x 6 x 9)
						.texOffs(140, 200).addBox(-4.5f, -3.6f, -8.2f, 9.0f, 6.0f, 9.0f)
						// Tapered upper snout (6 x 4 x 8)
						.texOffs(184, 200).addBox(-3.0f, -2.0f, -15.6f, 6.0f, 4.0f, 8.0f)
						// Slanted armored brow ridges framing glowing eyes
						.texOffs(84, 24).addBox(-4.9f, -3.8f, -8.6f, 3.6f, 1.5f, 5.0f)
						.texOffs(84, 24).addBox(1.3f, -3.8f, -8.6f, 3.6f, 1.5f, 5.0f)
						// Upturned nasal horn crest
						.texOffs(192, 0).addBox(-0.8f, -4.6f, -14.8f, 1.6f, 3.2f, 2.4f)
						// Inner crimson throat/palate backing
						.texOffs(138, 82).addBox(-2.3f, 1.2f, -13.0f, 4.6f, 1.2f, 5.2f),
				PartPose.offset(0.0f, -0.4f, -6.8f)
		);

		// 6 gleaming upper razor fangs
		for (int i = 0; i < 3; i++) {
			float fz = -9.5f - i * 2.2f;
			head.addOrReplaceChild("uf_l_" + i,
					CubeListBuilder.create().texOffs(192, 0).addBox(-0.35f, 0.0f, -0.35f, 0.7f, 2.1f, 0.7f),
					PartPose.offset(2.45f, 1.8f, fz));
			head.addOrReplaceChild("uf_r_" + i,
					CubeListBuilder.create().texOffs(192, 0).addBox(-0.35f, 0.0f, -0.35f, 0.7f, 2.1f, 0.7f),
					PartPose.offset(-2.45f, 1.8f, fz));
		}

		// Swept-back twin demon horns (3-segment curved taper) + twin cheek horns
		addSweptHorn(head, "horn_l",  3.2f, -3.0f, -2.0f, -1.05f,  0.22f,  0.34f, 2.4f, 5.8f, 1.7f, 5.2f, 0.9f, 4.6f);
		addSweptHorn(head, "horn_r", -3.2f, -3.0f, -2.0f, -1.05f, -0.22f, -0.34f, 2.4f, 5.8f, 1.7f, 5.2f, 0.9f, 4.6f);
		addSweptHorn(head, "cheek_l",  4.2f,  0.2f, -3.0f, -1.28f,  0.48f,  0.65f, 1.4f, 3.2f, 1.0f, 2.8f, 0.55f, 2.4f);
		addSweptHorn(head, "cheek_r", -4.2f,  0.2f, -3.0f, -1.28f, -0.48f, -0.65f, 1.4f, 3.2f, 1.0f, 2.8f, 0.55f, 2.4f);

		// Huge hinged fanged lower jaw
		PartDefinition jaw = head.addOrReplaceChild("jaw",
				CubeListBuilder.create()
						.texOffs(216, 200).addBox(-3.0f, 0.0f, -8.2f, 6.0f, 2.8f, 8.2f)
						// Crimson fleshy inner jaw strip
						.texOffs(138, 82).addBox(-2.2f, -0.4f, -7.2f, 4.4f, 0.9f, 6.0f),
				PartPose.offset(0.0f, 1.8f, -6.2f)
		);
		for (int i = 0; i < 3; i++) {
			float fz = -2.2f - i * 2.2f;
			jaw.addOrReplaceChild("lf_l_" + i,
					CubeListBuilder.create().texOffs(192, 0).addBox(-0.35f, -1.8f, -0.35f, 0.7f, 1.9f, 0.7f),
					PartPose.offset(2.35f, 0.1f, fz));
			jaw.addOrReplaceChild("lf_r_" + i,
					CubeListBuilder.create().texOffs(192, 0).addBox(-0.35f, -1.8f, -0.35f, 0.7f, 1.9f, 0.7f),
					PartPose.offset(-2.35f, 0.1f, fz));
		}

		// HUGE articulated 2-joint bat-symbiote wings
		buildWing(torso, "wing_l", 1.0f);
		buildWing(torso, "wing_r", -1.0f);

		// 4 writhing 3-segment dorsal tendrils arching behind spine
		float[][] tPos = {{3.8f, -4.4f, 0.5f}, {-3.8f, -4.4f, 0.5f}, {3.0f, -3.8f, 7.2f}, {-3.0f, -3.8f, 7.2f}};
		for (int i = 0; i < 4; i++) {
			float side = (i % 2 == 0) ? 1.0f : -1.0f;
			PartDefinition tb = torso.addOrReplaceChild("tendril_" + i,
					CubeListBuilder.create().texOffs(0, 52).addBox(-1.2f, -10.5f, -1.2f, 2.4f, 10.5f, 2.4f),
					PartPose.offsetAndRotation(tPos[i][0], tPos[i][1], tPos[i][2], -0.62f, side * 0.16f, side * (i < 2 ? 0.52f : 0.72f)));
			PartDefinition tm = tb.addOrReplaceChild("mid",
					CubeListBuilder.create().texOffs(18, 52).addBox(-0.85f, -9.5f, -0.85f, 1.7f, 9.5f, 1.7f),
					PartPose.offsetAndRotation(0.0f, -9.8f, 0.0f, -0.36f, 0.0f, -side * 0.22f));
			tm.addOrReplaceChild("tip",
					CubeListBuilder.create()
							.texOffs(32, 52).addBox(-0.55f, -8.5f, -0.55f, 1.1f, 8.5f, 1.1f)
							.texOffs(192, 0).addBox(-0.9f, -11.5f, -0.35f, 1.8f, 3.6f, 0.7f),
					PartPose.offsetAndRotation(0.0f, -8.8f, 0.0f, -0.28f, 0.0f, -side * 0.14f));
		}

		// Long barbed 3-segment whipping tail extending toward +Z
		PartDefinition tail0 = torso.addOrReplaceChild("tail_0",
				CubeListBuilder.create()
						.texOffs(0, 200).addBox(-3.0f, -2.5f, 0.0f, 6.0f, 5.0f, 16.0f)
						.texOffs(128, 0).addBox(-0.7f, -6.2f, 4.5f, 1.4f, 4.0f, 2.8f)
						.texOffs(128, 0).addBox(-0.6f, -5.8f, 10.5f, 1.2f, 3.6f, 2.6f),
				PartPose.offset(0.0f, -0.5f, 19.5f)
		);
		PartDefinition tail1 = tail0.addOrReplaceChild("tail_1",
				CubeListBuilder.create()
						.texOffs(50, 200).addBox(-2.0f, -2.0f, 0.0f, 4.0f, 4.0f, 15.0f)
						.texOffs(128, 0).addBox(-0.55f, -5.0f, 5.0f, 1.1f, 3.4f, 2.4f)
						.texOffs(128, 0).addBox(-0.5f, -4.6f, 10.5f, 1.0f, 3.0f, 2.2f),
				PartPose.offset(0.0f, 0.0f, 15.2f)
		);
		PartDefinition tail2 = tail1.addOrReplaceChild("tail_2",
				CubeListBuilder.create()
						.texOffs(96, 200).addBox(-1.5f, -1.5f, 0.0f, 3.0f, 3.0f, 14.0f),
				PartPose.offset(0.0f, 0.0f, 14.2f)
		);
		// Giant lethal twin curved scythe tail barbs
		tail2.addOrReplaceChild("barb_l",
				CubeListBuilder.create().texOffs(192, 0).addBox(-0.6f, -0.7f, 0.0f, 3.8f, 1.4f, 9.5f),
				PartPose.offsetAndRotation(0.8f, 0.0f, 11.2f, 0.0f, 0.58f, 0.0f));
		tail2.addOrReplaceChild("barb_r",
				CubeListBuilder.create().texOffs(192, 0).addBox(-3.2f, -0.7f, 0.0f, 3.8f, 1.4f, 9.5f),
				PartPose.offsetAndRotation(-0.8f, 0.0f, 11.2f, 0.0f, -0.58f, 0.0f));
		tail2.addOrReplaceChild("barb_tip",
				CubeListBuilder.create().texOffs(192, 0).addBox(-0.8f, -0.7f, 0.0f, 1.6f, 1.4f, 7.5f),
				PartPose.offset(0.0f, 0.0f, 13.5f));

		return LayerDefinition.create(mesh, 256, 256);
	}

	@Override
	public void setupAnim(State state) {
		super.setupAnim(state);
		float t = state.age;
		float flapRate = 0.22f * Math.max(0.7f, state.flapSpeed);
		float flapPhase = t * flapRate;

		// Smooth hover bobbing & dynamic pitch/bank
		this.bodyRoot.y = 11.0f + Mth.sin(flapPhase) * 2.1f;
		float pitchDeg = Mth.clamp(state.xRot, -42.0f, 42.0f);
		this.bodyRoot.xRot = pitchDeg * Mth.DEG_TO_RAD + (state.diving ? 0.34f : 0.0f);
		this.bodyRoot.zRot = Mth.sin(t * 0.08f) * (state.diving ? 0.06f : 0.09f);

		// Huge bat-symbiote 2-joint wing flap physics
		if (state.diving) {
			float tuck = Mth.sin(t * 0.42f) * 0.14f;
			this.wingLeftIn.zRot = -0.55f + tuck;
			this.wingRightIn.zRot = 0.55f - tuck;
			this.wingLeftIn.yRot = -0.58f;
			this.wingRightIn.yRot = 0.58f;
			this.wingLeftOut.zRot = -0.35f;
			this.wingRightOut.zRot = 0.35f;
			this.wingLeftOut.yRot = -0.32f;
			this.wingRightOut.yRot = 0.32f;
		} else {
			float inFlap = Mth.sin(flapPhase) * 0.62f;
			float outFlap = Mth.sin(flapPhase - 0.85f) * 0.58f;
			this.wingLeftIn.zRot = -0.10f + inFlap;
			this.wingRightIn.zRot = 0.10f - inFlap;
			this.wingLeftIn.yRot = -0.10f + Mth.cos(flapPhase) * 0.10f;
			this.wingRightIn.yRot = 0.10f - Mth.cos(flapPhase) * 0.10f;
			this.wingLeftOut.zRot = -0.16f + outFlap;
			this.wingRightOut.zRot = 0.16f - outFlap;
			this.wingLeftOut.yRot = -0.08f;
			this.wingRightOut.yRot = 0.08f;
		}

		// Sinuous 3-segment neck wave + dynamic head look
		float neckAmp = state.breathing ? 0.05f : 0.10f;
		float headYaw = Mth.clamp(state.yRot * Mth.DEG_TO_RAD, -0.65f, 0.65f);
		for (int i = 0; i < 3; i++) {
			this.neck[i].yRot = Mth.sin(t * 0.13f - i * 0.7f) * neckAmp + headYaw * 0.22f;
			this.neck[i].xRot = (state.breathing ? 0.05f : -0.04f) + Mth.cos(t * 0.15f - i * 0.6f) * 0.08f;
		}
		this.head.yRot = headYaw * 0.34f;
		this.head.xRot = state.breathing ? 0.14f : (state.diving ? -0.18f : 0.05f);

		// Huge hinged jaw opens wide during dark flame breath & snarls during dives!
		if (state.breathing) {
			this.jaw.xRot = 0.72f + Mth.sin(t * 0.9f) * 0.10f;
		} else if (state.diving) {
			this.jaw.xRot = 0.48f + Mth.sin(t * 0.55f) * 0.08f;
		} else {
			this.jaw.xRot = 0.12f + Math.max(0.0f, Mth.sin(t * 0.14f)) * 0.18f;
		}

		// Whipping barbed 3-segment tail
		float tailSpeed = state.diving ? 0.34f : 0.16f;
		float tailAmp = state.diving ? 0.28f : 0.20f;
		for (int i = 0; i < 3; i++) {
			this.tail[i].yRot = Mth.sin(t * tailSpeed - i * 0.85f) * (tailAmp + i * 0.07f);
			this.tail[i].xRot = -0.06f + Mth.cos(t * tailSpeed * 0.9f - i * 0.7f) * 0.11f;
		}

		// 4 writhing 3-segment dorsal tendrils
		float tendSpd = (state.diving || state.breathing) ? 0.36f : 0.20f;
		for (int i = 0; i < 4; i++) {
			float side = (i % 2 == 0) ? 1.0f : -1.0f;
			float spread = (i < 2) ? 0.52f : 0.72f;
			this.tendrilBase[i].xRot = -0.62f + (state.diving ? -0.42f : 0.0f) + Mth.sin(t * tendSpd + i * 1.3f) * 0.24f;
			this.tendrilBase[i].zRot = side * (spread + Mth.cos(t * tendSpd * 0.9f + i * 1.1f) * 0.22f);
			this.tendrilMid[i].xRot = -0.36f + Mth.cos(t * tendSpd * 1.2f + i) * 0.28f;
			this.tendrilTip[i].xRot = -0.28f + Mth.sin(t * tendSpd * 1.4f + i * 0.8f) * 0.32f;
		}

		// Tucked predatory hind legs reacting subtly to flaps
		float legSwing = Mth.sin(flapPhase) * 0.12f;
		this.legLeft.xRot = (state.diving ? 0.95f : 0.65f) + legSwing;
		this.legRight.xRot = (state.diving ? 0.95f : 0.65f) - legSwing;
	}

	/** Bone chain helpers so GrendelRenderer locks glowing eyes, chest core, wing veins & breath glow cleanly! */
	public void applyTorsoTransform(PoseStack ps) {
		this.bodyRoot.translateAndRotate(ps);
		this.torso.translateAndRotate(ps);
	}

	public void applyHeadTransform(PoseStack ps) {
		applyTorsoTransform(ps);
		for (ModelPart n : this.neck) {
			n.translateAndRotate(ps);
		}
		this.head.translateAndRotate(ps);
	}

	public void applyJawTransform(PoseStack ps) {
		applyHeadTransform(ps);
		this.jaw.translateAndRotate(ps);
	}

	public void applyWingInTransform(PoseStack ps, boolean left) {
		applyTorsoTransform(ps);
		(left ? this.wingLeftIn : this.wingRightIn).translateAndRotate(ps);
	}

	public void applyWingOutTransform(PoseStack ps, boolean left) {
		applyWingInTransform(ps, left);
		(left ? this.wingLeftOut : this.wingRightOut).translateAndRotate(ps);
	}
}
