package com.smarthorde.system;

import com.smarthorde.config.ModConfig;
import com.smarthorde.entity.boss.ObsidianGolemEntity;
import com.smarthorde.entity.livestock.ZombieChickenEntity;
import com.smarthorde.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Coordinates wild world events & vanilla-feel horror:
 * 1. Delayed Obsidian Mega-Golem revenge spawn (15s after killing an Iron Golem!).
 * 2. Cow Stampede wedge charging & smashing wooden fences!
 * 3. Chicken Airborne Drops (parachuting baby zombies / creepers from above!).
 * 4. Eerie fake footsteps & stone breaks behind you in deep caves!
 * 5. Unlocked-house Bed Nightmares (wake up at midnight in Darkness with 1 torch & door knocks!).
 */
public final class WorldEventsDirector {
	private static final List<PendingGolem> PENDING_GOLEMS = new ArrayList<>();
	private static final List<StampedeCow> STAMPEDES = new ArrayList<>();

	private record PendingGolem(ResourceKey<Level> dim, UUID playerId, BlockPos pos, long spawnAt) {}
	private static final class StampedeCow {
		final ResourceKey<Level> dim;
		final UUID cowId;
		final UUID targetId;
		int ticks = 110;
		StampedeCow(ResourceKey<Level> dim, UUID cowId, UUID targetId) {
			this.dim = dim;
			this.cowId = cowId;
			this.targetId = targetId;
		}
	}

	private WorldEventsDirector() {
	}

	public static void clear() {
		PENDING_GOLEMS.clear();
		STAMPEDES.clear();
	}

	public static void scheduleObsidianGolem(ServerLevel level, ServerPlayer killer, BlockPos pos) {
		PENDING_GOLEMS.add(new PendingGolem(level.dimension(), killer.getUUID(), pos, level.getGameTime() + 300L)); // 15s!
	}

	public static void triggerCowStampede(ServerLevel level, ServerPlayer attacker, Cow hitCow) {
		if (level.getRandom().nextDouble() > ModConfig.INSTANCE.cowStampedeChance) {
			return;
		}
		List<Cow> herd = level.getEntitiesOfClass(Cow.class, hitCow.getBoundingBox().inflate(18.0), Cow::isAlive);
		if (herd.size() < 2) {
			return;
		}
		boolean ralliedAny = false;
		for (Cow cow : herd) {
			UUID id = cow.getUUID();
			boolean alreadyCharging = false;
			for (StampedeCow existing : STAMPEDES) {
				if (existing.cowId.equals(id)) {
					alreadyCharging = true;
					break;
				}
			}
			if (alreadyCharging) {
				continue;
			}
			STAMPEDES.add(new StampedeCow(level.dimension(), id, attacker.getUUID()));
			level.sendParticles(ParticleTypes.ANGRY_VILLAGER, cow.getX(), cow.getY() + 1.4, cow.getZ(), 4, 0.35, 0.25, 0.35, 0.02);
			ralliedAny = true;
		}
		if (ralliedAny) {
			level.playSound(null, hitCow.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.5f, 1.35f);
		}
	}

	public static void handleBedNightmare(ServerLevel level, ServerPlayer player, BlockPos bedPos) {
		if (!ModConfig.INSTANCE.enableBedNightmare || level.getRandom().nextDouble() > 0.16) {
			return;
		}
		// "Unlocked house" = open wooden door OR no wooden/iron door within 8 blocks of the bed!
		boolean hasClosedDoor = false;
		boolean hasOpenDoor = false;
		for (int dx = -8; dx <= 8; dx++) {
			for (int dy = -2; dy <= 3; dy++) {
				for (int dz = -8; dz <= 8; dz++) {
					BlockPos p = bedPos.offset(dx, dy, dz);
					BlockState st = level.getBlockState(p);
					if (st.is(BlockTags.WOODEN_DOORS)) {
						if (Boolean.TRUE.equals(st.getValue(DoorBlock.OPEN))) {
							hasOpenDoor = true;
						} else {
							hasClosedDoor = true;
						}
					}
				}
			}
		}
		if (hasClosedDoor && !hasOpenDoor) {
			return; // Properly locked house stays safe!
		}
		player.stopSleeping();
		player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 200, 0));
		if (!player.getInventory().contains(new ItemStack(Items.TORCH))) {
			player.getInventory().add(new ItemStack(Items.TORCH, 1));
		}
		// Slow creepy knocking right outside!
		BlockPos knockPos = bedPos.offset(level.getRandom().nextInt(5) - 2, 0, level.getRandom().nextInt(5) - 2);
		level.playSound(null, knockPos, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.AMBIENT, 1.1f, 0.55f);
		level.playSound(null, knockPos, SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 0.9f, 0.6f);
	}

	public static void tick(ServerLevel level) {
		long time = level.getGameTime();

		// 1. Spawn delayed Obsidian Mega-Golems!
		Iterator<PendingGolem> git = PENDING_GOLEMS.iterator();
		while (git.hasNext()) {
			PendingGolem pg = git.next();
			if (!pg.dim.equals(level.dimension())) continue;
			if (time < pg.spawnAt) continue;
			git.remove();

			ObsidianGolemEntity golem = ModEntities.OBSIDIAN_GOLEM.create(level, EntitySpawnReason.EVENT);
			if (golem != null) {
				ServerPlayer killer = level.getServer().getPlayerList().getPlayer(pg.playerId);
				BlockPos spawn = killer != null ? killer.blockPosition().offset(6, 0, 6) : pg.pos;
				golem.setPos(spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5);
				golem.setVengeful(true);
				if (killer != null && killer.isAlive() && !killer.isCreative()) {
					golem.setTarget(killer);
				}
				level.addFreshEntity(golem);
				level.playSound(null, spawn, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 2.0f, 0.6f);
				level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, spawn.getX() + 0.5, spawn.getY() + 1.0, spawn.getZ() + 0.5, 2, 0.6, 0.5, 0.6, 0.0);
			}
		}

		// 2. Cow Stampede wedge charging & smashing wooden fences!
		Iterator<StampedeCow> cit = STAMPEDES.iterator();
		while (cit.hasNext()) {
			StampedeCow sc = cit.next();
			if (!sc.dim.equals(level.dimension())) continue;
			if (--sc.ticks <= 0) {
				cit.remove();
				continue;
			}
			var cowEnt = level.getEntity(sc.cowId);
			ServerPlayer target = level.getServer().getPlayerList().getPlayer(sc.targetId);
			if (!(cowEnt instanceof Cow cow) || !cow.isAlive() || target == null || !target.isAlive() || target.isCreative()) {
				cit.remove();
				continue;
			}
			Vec3 dir = target.position().subtract(cow.position());
			double dist = Math.hypot(dir.x, dir.z);
			cow.getNavigation().stop();
			if (dist > 0.4) {
				double vy = (cow.horizontalCollision && cow.onGround()) ? 0.44 : cow.getDeltaMovement().y;
				Vec3 charge = new Vec3(dir.x / dist * 0.42, vy, dir.z / dist * 0.42);
				cow.setDeltaMovement(charge);
				cow.setYRot((float) (Math.atan2(dir.z, dir.x) * (180.0 / Math.PI)) - 90.0f);
				cow.yBodyRot = cow.getYRot();
			}
			if (sc.ticks % 4 == 0) {
				level.sendParticles(ParticleTypes.CLOUD, cow.getX(), cow.getY() + 0.25, cow.getZ(), 2, 0.25, 0.1, 0.25, 0.02);
			}
			// Smash straight through wooden fences & fence gates!
			BlockPos front = cow.blockPosition().relative(cow.getDirection());
			BlockState frontState = level.getBlockState(front);
			if (frontState.is(BlockTags.WOODEN_FENCES) || frontState.is(BlockTags.FENCE_GATES)) {
				level.destroyBlock(front, true);
				level.playSound(null, front, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.HOSTILE, 0.9f, 1.0f);
			}
			BlockPos frontAbove = front.above();
			BlockState frontAboveState = level.getBlockState(frontAbove);
			if (frontAboveState.is(BlockTags.WOODEN_FENCES) || frontAboveState.is(BlockTags.FENCE_GATES)) {
				level.destroyBlock(frontAbove, true);
				level.playSound(null, frontAbove, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.HOSTILE, 0.9f, 1.0f);
			}
			if (dist < 2.2) {
				target.hurtServer(level, level.damageSources().mobAttack(cow), 4.0f);
				Vec3 push = dir.normalize().scale(1.2);
				target.push(push.x, 0.45, push.z);
				target.connection.send(new ClientboundSetEntityMotionPacket(target.getId(), target.getDeltaMovement()));
				sc.ticks = 0;
			}
		}

		// 3. Cave Echo Sound Traps & Chicken Airborne Drops
		if (time % 200 != 0 || level.dimension() != Level.OVERWORLD) {
			return;
		}
		RandomSource rng = level.getRandom();
		for (ServerPlayer player : level.players()) {
			if (player.isCreative() || player.isSpectator()) continue;

			// Eerie fake footsteps & stone breaking behind player in caves!
			if (ModConfig.INSTANCE.enableCaveEchoes && player.getY() < 32 && rng.nextDouble() < 0.25) {
				Vec3 behind = player.getLookAngle().normalize().scale(-(8.0 + rng.nextDouble() * 5.0));
				BlockPos ep = BlockPos.containing(player.getX() + behind.x, player.getY(), player.getZ() + behind.z);
				boolean breakSound = rng.nextBoolean();
				level.playSound(null, ep, breakSound ? SoundEvents.STONE_BREAK : SoundEvents.STONE_STEP, SoundSource.AMBIENT, 0.55f, 0.85f);
			}

			// Rare Chicken Airborne Drop: zombie chicken drops a parachuting baby zombie or creeper!
			if (rng.nextDouble() < 0.045) {
				List<ZombieChickenEntity> birds = level.getEntitiesOfClass(ZombieChickenEntity.class, player.getBoundingBox().inflate(32.0));
				if (!birds.isEmpty()) {
					BlockPos drop = player.blockPosition().offset(rng.nextInt(9) - 4, 14, rng.nextInt(9) - 4);
					Mob payload = rng.nextBoolean()
							? EntityTypes.ZOMBIE.create(level, EntitySpawnReason.EVENT)
							: EntityTypes.CREEPER.create(level, EntitySpawnReason.EVENT);
					if (payload != null) {
						if (payload instanceof Zombie z) z.setBaby(true);
						payload.setPos(drop.getX() + 0.5, drop.getY(), drop.getZ() + 0.5);
						payload.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 160, 0));
						payload.setTarget(player);
						level.addFreshEntity(payload);
						level.sendParticles(ParticleTypes.CLOUD, drop.getX() + 0.5, drop.getY(), drop.getZ() + 0.5, 16, 0.6, 0.3, 0.6, 0.06);
					}
				}
			}
		}
	}
}
