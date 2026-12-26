package com.smarthorde.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.smarthorde.entity.CustomVehicleEntity;
import com.smarthorde.registry.ModBlocks;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Renders EVERY real block inside a player-built CustomVehicleEntity smoothly rotating in 3D,
 * with spinning Tires when driving and spinning Drills when drilling!
 */
public class CustomVehicleRenderer extends EntityRenderer<CustomVehicleEntity, CustomVehicleRenderer.State> {
	public static class ClientPart {
		public final int lx, ly, lz;
		public final BlockState blockState;
		public final boolean isTire;
		public final boolean isDrill;
		public final BlockModelRenderState modelState = new BlockModelRenderState();

		public ClientPart(int lx, int ly, int lz, BlockState bs) {
			this.lx = lx;
			this.ly = ly;
			this.lz = lz;
			this.blockState = bs;
			this.isTire = bs.is(ModBlocks.TIRE_BLOCK);
			this.isDrill = bs.is(ModBlocks.DRILL_BLOCK);
		}
	}

	public static class State extends EntityRenderState {
		public String syncKey = "";
		public float yRot;
		public float wheelSpin;
		public float drillSpin;
		public boolean drillOn;
		public final List<ClientPart> parts = new ArrayList<>();
	}

	private final BlockModelResolver blockModelResolver;
	private static final BlockDisplayContext DISPLAY_CONTEXT = BlockDisplayContext.create();

	public CustomVehicleRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.blockModelResolver = context.getBlockModelResolver();
	}

	@Override
	protected boolean affectedByCulling(CustomVehicleEntity entity) {
		return false; // Multi-block vehicles can extend several blocks past entity center
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(CustomVehicleEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.yRot = Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
		state.drillOn = entity.isDrillOn();
		Vec3 fwd = Vec3.directionFromRotation(0.0f, entity.getYRot());
		double signedSpeed = entity.getDeltaMovement().dot(fwd);
		double wheelDir = Math.abs(signedSpeed) > 0.01 ? Math.signum(signedSpeed) : 0.0;
		state.wheelSpin = (float) ((entity.tickCount + partialTick) * Math.min(2.4, Math.abs(signedSpeed) * 1.65) * wheelDir);
		state.drillSpin = state.drillOn ? (entity.tickCount + partialTick) * 0.65f : 0.0f;

		String sync = entity.getPartsSync();
		if (!sync.equals(state.syncKey)) {
			state.syncKey = sync;
			state.parts.clear();
			if (!sync.isEmpty()) {
				String[] entries = sync.split(";");
				for (String e : entries) {
					String[] f = e.split(",");
					if (f.length < 5) continue;
					try {
						int lx = Integer.parseInt(f[0]);
						int ly = Integer.parseInt(f[1]);
						int lz = Integer.parseInt(f[2]);
						Identifier bid = Identifier.tryParse(f[3]);
						if (bid == null) continue;
						Block block = BuiltInRegistries.BLOCK.getValue(bid);
						BlockState bs = block.defaultBlockState();
						int facingVal = Integer.parseInt(f[4]);
						if (facingVal >= 0 && facingVal < 6) {
							Direction d = Direction.from3DDataValue(facingVal);
							if (bs.hasProperty(BlockStateProperties.HORIZONTAL_FACING) && d.getAxis().isHorizontal()) {
								bs = bs.setValue(BlockStateProperties.HORIZONTAL_FACING, d);
							} else if (bs.hasProperty(BlockStateProperties.FACING)) {
								bs = bs.setValue(BlockStateProperties.FACING, d);
							}
						}
						ClientPart cp = new ClientPart(lx, ly, lz, bs);
						this.blockModelResolver.update(cp.modelState, cp.blockState, DISPLAY_CONTEXT);
						state.parts.add(cp);
					} catch (Exception ignored) {
					}
				}
			}
		} else {
			for (ClientPart cp : state.parts) {
				if (cp.modelState.isEmpty()) {
					this.blockModelResolver.update(cp.modelState, cp.blockState, DISPLAY_CONTEXT);
				}
			}
		}
	}

	@Override
	public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		if (state.parts.isEmpty()) {
			return;
		}
		poseStack.pushPose();
		poseStack.mulPose(new Matrix4f().rotateY((float) Math.toRadians(-state.yRot)));
		for (ClientPart part : state.parts) {
			poseStack.pushPose();
			if (part.isTire) {
				poseStack.translate(part.lx, part.ly + 0.5f, part.lz);
				poseStack.mulPose(new Matrix4f().rotateX(state.wheelSpin));
				poseStack.translate(-0.5f, -0.5f, -0.5f);
			} else if (part.isDrill && state.drillOn) {
				poseStack.translate(part.lx, part.ly + 0.5f, part.lz);
				poseStack.mulPose(new Matrix4f().rotateZ(state.drillSpin));
				poseStack.translate(-0.5f, -0.5f, -0.5f);
			} else {
				poseStack.translate(part.lx - 0.5f, part.ly, part.lz - 0.5f);
			}
			part.modelState.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
			poseStack.popPose();
		}
		poseStack.popPose();
	}
}
