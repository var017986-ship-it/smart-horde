package com.smarthorde.system;

import com.smarthorde.entity.projectile.TentacleWhipEntity;
import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Abyssal Tentacle whip combo.
 *
 * Grabs a mob and slams it into the floor / left wall / right wall up to 10 times.
 * Only REAL impacts (solid floor or solid wall actually hit) count, and every counted impact
 * adds +2 seconds (40 ticks) to the weapon cooldown.
 *
 * IMPORTANT: tick() is invoked once per loaded dimension, so a grab must only be processed
 * while its own dimension is ticking (never cancelled by another dimension's tick).
 */
public final class AbyssalTentacleManager {
	public static final int MAX_SLAMS = 10;
	public static final int COOLDOWN_PER_IMPACT_TICKS = 40;

	private static final int CYCLE = 16;        // ticks per slam
	private static final int WINDUP = 9;        // ticks hoisting to the apex
	private static final int STRIKE_END = 12;   // tick when victim reaches the impact point
	private static final int MAX_CYCLES = 18;   // safety cap (whiffs in open air don't count)

	private static final Map<UUID, ActiveGrab> ACTIVE = new HashMap<>();

	private static final class ActiveGrab {
		final ResourceKey<Level> dim;
		final UUID targetId;
		final boolean wasNoAi;
		final boolean wasNoGravity;
		UUID whipId;
		int ticks = 0;
		int impacts = 0;
		Vec3 from;
		Vec3 apex;
		Vec3 impact;
		boolean impactValid = false;
		boolean wallHit = false;
		boolean impactDone = false;

		ActiveGrab(ResourceKey<Level> dim, LivingEntity target) {
			this.dim = dim;
			this.targetId = target.getUUID();
			this.wasNoAi = target instanceof Mob m && m.isNoAi();
			this.wasNoGravity = target.isNoGravity();
			this.from = target.position();
			this.apex = target.position();
			this.impact = target.position();
		}
	}

	private AbyssalTentacleManager() {
	}

	public static void clear() {
		ACTIVE.clear();
	}

	public static boolean isGrabbing(UUID playerId) {
		return ACTIVE.containsKey(playerId);
	}

	public static void cancelGrab(ServerLevel level, ServerPlayer player) {
		ActiveGrab grab = ACTIVE.get(player.getUUID());
		if (grab == null) {
			return;
		}
		ACTIVE.remove(player.getUUID());
		finish(level, player, grab);
	}

	public static void startGrab(ServerLevel level, ServerPlayer player, LivingEntity target) {
		cancelGrab(level, player);
		ActiveGrab grab = new ActiveGrab(level.dimension(), target);

		TentacleWhipEntity whip = ModEntities.TENTACLE_WHIP.create(level, EntitySpawnReason.COMMAND);
		if (whip != null) {
			whip.setPos(player.getX(), player.getY() + 1.2, player.getZ());
			whip.bindEntities(player.getId(), target.getId());
			level.addFreshEntity(whip);
			grab.whipId = whip.getUUID();
		}

		// Freeze the victim's AI/gravity so it cannot fight the tentacle's movement.
		if (target instanceof Mob m) {
			m.setNoAi(true);
			m.getNavigation().stop();
		}
		target.setNoGravity(true);
		target.setDeltaMovement(Vec3.ZERO);

		ACTIVE.put(player.getUUID(), grab);
		level.playSound(null, target.blockPosition(), SoundEvents.SQUID_SQUIRT, SoundSource.PLAYERS, 1.8f, 0.55f);
		level.sendParticles(ParticleTypes.SQUID_INK, target.getX(), target.getY() + 1.0, target.getZ(), 18, 0.45, 0.5, 0.45, 0.08);
	}

	public static void tick(ServerLevel level) {
		if (ACTIVE.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, ActiveGrab>> it = ACTIVE.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, ActiveGrab> entry = it.next();
			ActiveGrab grab = entry.getValue();
			// Other dimensions' ticks must NOT touch this grab.
			if (!grab.dim.equals(level.dimension())) {
				continue;
			}
			ServerPlayer player = level.getServer().getPlayerList().getPlayer(entry.getKey());
			if (player == null || !player.isAlive() || player.level() != level) {
				finish(level, null, grab);
				it.remove();
				continue;
			}
			boolean holding = player.getMainHandItem().is(ModItems.ABYSSAL_TENTACLE)
					|| player.getOffhandItem().is(ModItems.ABYSSAL_TENTACLE);
			Entity targetEnt = level.getEntity(grab.targetId);
			if (!holding || !(targetEnt instanceof LivingEntity target) || !target.isAlive()) {
				finish(level, player, grab);
				it.remove();
				continue;
			}

			int t = grab.ticks % CYCLE;
			int cycleIdx = grab.ticks / CYCLE;
			if (t == 0) {
				planCycle(level, player, target, grab, cycleIdx);
			}

			Vec3 pos;
			if (t < WINDUP) {
				float f = (t + 1) / (float) WINDUP;
				float ease = 1.0f - (1.0f - f) * (1.0f - f);
				pos = lerp(grab.from, grab.apex, ease);
			} else if (t < STRIKE_END) {
				float f = (t - WINDUP + 1) / (float) (STRIKE_END - WINDUP);
				pos = lerp(grab.apex, grab.impact, f * f);
			} else {
				pos = grab.impact;
			}
			moveTarget(level, target, pos);

			if (t == STRIKE_END - 1 && !grab.impactDone) {
				doImpact(level, player, target, grab);
			}
			if (t == CYCLE - 1) {
				grab.from = grab.impact;
			}
			grab.ticks++;

			if (grab.impacts >= MAX_SLAMS || cycleIdx >= MAX_CYCLES) {
				finish(level, player, grab);
				it.remove();
			}
		}
	}

	private static void planCycle(ServerLevel level, ServerPlayer player, LivingEntity target, ActiveGrab grab, int cycleIdx) {
		grab.impactDone = false;
		grab.wallHit = false;
		grab.impactValid = false;

		Vec3 look = player.getLookAngle();
		Vec3 flatFwd = new Vec3(look.x, 0.0, look.z);
		flatFwd = flatFwd.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.0, 1.0) : flatFwd.normalize();
		Vec3 right = new Vec3(-flatFwd.z, 0.0, flatFwd.x);
		double halfW = target.getBbWidth() * 0.5 + 0.2;

		// Anchor point in front of the player, never inside a block.
		Vec3 eye = player.getEyePosition();
		Vec3 wantA = eye.add(flatFwd.scale(3.6));
		BlockHitResult toA = level.clip(new ClipContext(eye, wantA, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		Vec3 a = toA.getType() == HitResult.Type.BLOCK ? toA.getLocation().subtract(flatFwd.scale(halfW + 0.3)) : wantA;

		double groundY = findGroundY(level, a.x, player.getY() + 1.5, a.z);
		boolean groundFound = !Double.isNaN(groundY);
		if (!groundFound) {
			groundY = player.getY();
		}

		int kind = cycleIdx % 3; // 0 = floor, 1 = right wall, 2 = left wall
		boolean wallPlanned = false;
		if (kind != 0) {
			Vec3 dir = right.scale(kind == 1 ? 1.0 : -1.0);
			Vec3 origin = new Vec3(a.x, groundY + 1.1, a.z);
			BlockHitResult hit = level.clip(new ClipContext(origin, origin.add(dir.scale(6.5)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
			if (hit.getType() == HitResult.Type.BLOCK) {
				Vec3 hitPos = hit.getLocation();
				grab.impact = new Vec3(hitPos.x - dir.x * (halfW + 0.05), groundY + 0.35, hitPos.z - dir.z * (halfW + 0.05));
				grab.apex = grab.impact.subtract(dir.scale(3.4)).add(0.0, 2.0, 0.0);
				grab.apex = clampApex(level, player, target, grab.impact, grab.apex);
				grab.wallHit = true;
				grab.impactValid = true;
				wallPlanned = true;
			}
		}
		if (!wallPlanned) {
			grab.impact = new Vec3(a.x, groundY, a.z);
			grab.apex = clampApex(level, player, target, grab.impact, new Vec3(a.x, groundY + 4.6, a.z));
			grab.impactValid = groundFound;
		}
	}

	/** Keep the apex below any ceiling so the victim never gets pushed into blocks. */
	private static Vec3 clampApex(ServerLevel level, ServerPlayer player, LivingEntity target, Vec3 impact, Vec3 apex) {
		Vec3 up = new Vec3(apex.x, apex.y, apex.z);
		BlockHitResult hit = level.clip(new ClipContext(
				new Vec3(impact.x, impact.y + 0.4, impact.z), new Vec3(apex.x, apex.y + target.getBbHeight(), apex.z),
				ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		if (hit.getType() == HitResult.Type.BLOCK) {
			double maxY = hit.getLocation().y - target.getBbHeight() - 0.15;
			up = new Vec3(apex.x, Math.max(impact.y + 0.6, Math.min(apex.y, maxY)), apex.z);
		}
		return up;
	}

	/** Y of the top of the first solid block below (x, startY, z), or NaN if none within 8 blocks. */
	private static double findGroundY(ServerLevel level, double x, double startY, double z) {
		int bx = Mth.floor(x);
		int bz = Mth.floor(z);
		int by = Mth.floor(startY);
		for (int dy = 0; dy <= 8; dy++) {
			BlockPos pos = new BlockPos(bx, by - dy, bz);
			BlockState st = level.getBlockState(pos);
			var shape = st.getCollisionShape(level, pos);
			if (!shape.isEmpty()) {
				return pos.getY() + shape.max(Direction.Axis.Y);
			}
		}
		return Double.NaN;
	}

	private static void doImpact(ServerLevel level, ServerPlayer player, LivingEntity target, ActiveGrab grab) {
		grab.impactDone = true;
		Vec3 p = grab.impact;
		if (!grab.impactValid) {
			// Whiffed in open air: no damage, no cooldown penalty.
			level.playSound(null, target.blockPosition(), SoundEvents.SQUID_SQUIRT, SoundSource.PLAYERS, 0.8f, 0.5f);
			return;
		}
		grab.impacts++;
		target.hurtServer(level, level.damageSources().playerAttack(player), grab.wallHit ? 6.5f : 5.5f);
		level.playSound(null, target.blockPosition(), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.PLAYERS, 1.9f, 0.72f + grab.impacts * 0.04f);
		level.playSound(null, target.blockPosition(), SoundEvents.SQUID_SQUIRT, SoundSource.PLAYERS, 1.1f, 0.6f);
		level.sendParticles(ParticleTypes.EXPLOSION, p.x, p.y + 0.5, p.z, 1, 0.25, 0.2, 0.25, 0.0);
		level.sendParticles(ParticleTypes.SPLASH, p.x, p.y + 0.5, p.z, 18, 0.55, 0.35, 0.55, 0.14);
		level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, p.x, p.y + 0.3, p.z, 6, 0.45, 0.2, 0.45, 0.04);
	}

	private static void moveTarget(ServerLevel level, LivingEntity target, Vec3 p) {
		if (target instanceof ServerPlayer sp) {
			sp.teleportTo(level, p.x, p.y, p.z, Set.of(), sp.getYRot(), sp.getXRot(), false);
		} else {
			target.snapTo(p.x, p.y, p.z);
			if (target instanceof Mob m) {
				m.getNavigation().stop();
			}
		}
		target.setDeltaMovement(Vec3.ZERO);
		target.fallDistance = 0.0f;
	}

	private static Vec3 lerp(Vec3 a, Vec3 b, float t) {
		return new Vec3(Mth.lerp(t, a.x, b.x), Mth.lerp(t, a.y, b.y), Mth.lerp(t, a.z, b.z));
	}

	private static void finish(ServerLevel level, ServerPlayer playerOrNull, ActiveGrab grab) {
		Entity targetEnt = level.getEntity(grab.targetId);
		if (targetEnt instanceof LivingEntity target) {
			target.setNoGravity(grab.wasNoGravity);
			if (target instanceof Mob m) {
				m.setNoAi(grab.wasNoAi);
			}
			target.fallDistance = 0.0f;
			if (playerOrNull != null) {
				Vec3 fling = playerOrNull.getLookAngle().normalize().scale(0.85);
				target.push(fling.x, 0.45, fling.z);
			}
		}
		if (grab.whipId != null) {
			Entity whip = level.getEntity(grab.whipId);
			if (whip != null) {
				whip.discard();
			}
		}
		if (playerOrNull != null) {
			// Every counted floor/wall impact adds +2 seconds of cooldown.
			int totalCd = Math.max(COOLDOWN_PER_IMPACT_TICKS, grab.impacts * COOLDOWN_PER_IMPACT_TICKS);
			ItemStack stack = playerOrNull.getMainHandItem().is(ModItems.ABYSSAL_TENTACLE)
					? playerOrNull.getMainHandItem()
					: (playerOrNull.getOffhandItem().is(ModItems.ABYSSAL_TENTACLE)
							? playerOrNull.getOffhandItem()
							: new ItemStack(ModItems.ABYSSAL_TENTACLE));
			playerOrNull.getCooldowns().addCooldown(stack, totalCd);
		}
	}
}
