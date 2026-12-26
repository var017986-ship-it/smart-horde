package com.smarthorde.item;

import com.smarthorde.system.CombatStateTracker;
import com.smarthorde.system.GrappleManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public class VoidHarpoonItem extends Item {
	private static final double RANGE = 70.0;

	public VoidHarpoonItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (player.getCooldowns().isOnCooldown(stack)) {
			return InteractionResult.FAIL;
		}
		if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
			return InteractionResult.SUCCESS;
		}

		Vec3 eye = player.getEyePosition();
		Vec3 dir = player.getLookAngle().normalize();
		Vec3 maxEnd = eye.add(dir.scale(RANGE));

		BlockHitResult blockHit = serverLevel.clip(new ClipContext(eye, maxEnd, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
		double maxDist = blockHit.getType() == HitResult.Type.BLOCK ? eye.distanceTo(blockHit.getLocation()) : RANGE;

		LivingEntity hitMob = findEntityAlongRay(serverLevel, player, eye, dir, maxDist);
		if (hitMob != null) {
			if (!(hitMob instanceof Player)) {
				hitMob.hurtServer(serverLevel, serverLevel.damageSources().playerAttack(player), 6.0f);
			}
			// Lock Enderman / Boss teleport for 3 seconds!
			CombatStateTracker.lockTeleport(hitMob.getUUID(), serverLevel.getGameTime(), 60);
			// Smoothly reel the mob OR player straight through the air toward the shooter!
			GrappleManager.startMobPull(serverLevel, serverPlayer, hitMob);
			serverLevel.playSound(null, hitMob.blockPosition(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 1.1f, 0.8f);
			player.getCooldowns().addCooldown(stack, 44); // 2.2s
			return InteractionResult.SUCCESS;
		}

		// Reel the PLAYER rapidly toward the hooked block (Shift releases mid-flight!)
		if (blockHit.getType() == HitResult.Type.BLOCK) {
			Vec3 anchor = blockHit.getLocation().add(
					blockHit.getDirection().getStepX() * 0.6,
					blockHit.getDirection().getStepY() * 0.6 + 0.5,
					blockHit.getDirection().getStepZ() * 0.6
			);
			GrappleManager.startPlayerPull(serverLevel, serverPlayer, anchor);
			player.getCooldowns().addCooldown(stack, 40); // 2.0s
			return InteractionResult.SUCCESS;
		}

		return InteractionResult.PASS;
	}

	private LivingEntity findEntityAlongRay(ServerLevel level, Player shooter, Vec3 start, Vec3 dir, double maxDist) {
		LivingEntity closest = null;
		double bestDist = maxDist;
		AABB searchBox = shooter.getBoundingBox().expandTowards(dir.scale(maxDist)).inflate(1.5);
		List<LivingEntity> list = level.getEntitiesOfClass(LivingEntity.class, searchBox, e -> e != shooter && e.isAlive());
		for (LivingEntity e : list) {
			AABB box = e.getBoundingBox().inflate(0.75);
			var opt = box.clip(start, start.add(dir.scale(maxDist)));
			if (opt.isPresent()) {
				double d = start.distanceTo(opt.get());
				if (d < bestDist) {
					bestDist = d;
					closest = e;
				}
			}
		}
		return closest;
	}
}
