package com.smarthorde.item;

import com.smarthorde.system.AbyssalTentacleManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Guaranteed drop from the Kraken boss:
 * Wields a colossal curled Kraken tentacle.
 * Right-click grabs a mob (up to 14 blocks away) and slams it violently into
 * floors & walls UP TO 10 TIMES (+2s cooldown per actual impact!).
 */
public class AbyssalTentacleItem extends Item {
	private static final double GRAB_RANGE = 14.0;

	public AbyssalTentacleItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
			return InteractionResult.SUCCESS;
		}
		if (AbyssalTentacleManager.isGrabbing(serverPlayer.getUUID())) {
			AbyssalTentacleManager.cancelGrab(serverLevel, serverPlayer);
			return InteractionResult.SUCCESS;
		}
		if (player.getCooldowns().isOnCooldown(stack)) {
			return InteractionResult.FAIL;
		}

		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle();
		Vec3 end = eye.add(look.scale(GRAB_RANGE));
		AABB box = player.getBoundingBox().expandTowards(look.scale(GRAB_RANGE)).inflate(1.2);
		EntityHitResult hit = ProjectileUtil.getEntityHitResult(
				player, eye, end, box,
				e -> e instanceof LivingEntity && e != player && e.isAlive() && !e.isSpectator(),
				GRAB_RANGE * GRAB_RANGE
		);

		LivingEntity victim = null;
		if (hit != null && hit.getEntity() instanceof LivingEntity living) {
			victim = living;
		} else {
			// Generous fallback: nearest mob in cone within 9 blocks so whipping feels snappy!
			double best = 999.0;
			for (LivingEntity cand : serverLevel.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(9.0),
					e -> e != player && e.isAlive() && !e.isSpectator())) {
				if (cand instanceof Player p && p.isCreative()) continue;
				Vec3 to = cand.getEyePosition().subtract(eye).normalize();
				if (look.dot(to) > 0.72) {
					double d = cand.distanceToSqr(player);
					if (d < best) {
						best = d;
						victim = cand;
					}
				}
			}
		}

		if (victim == null) {
			return InteractionResult.PASS;
		}
		AbyssalTentacleManager.startGrab(serverLevel, serverPlayer, victim);
		return InteractionResult.SUCCESS;
	}
}
