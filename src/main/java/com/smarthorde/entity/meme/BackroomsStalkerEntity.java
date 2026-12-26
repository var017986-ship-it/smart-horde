package com.smarthorde.entity.meme;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Rare elongated pitch-black Backrooms Stalker lurking in deep caves (Y < 0).
 * - Watches silently from afar; vanishes into black smoke if you look straight at it!
 * - Quietly extinguishes torches behind your back while you aren't looking!
 * - Applies Darkness & vanishes if you walk straight into it.
 */
public class BackroomsStalkerEntity extends Monster {
	private int staredTicks = 0;
	private int torchCd = 45;
	private int lifeTicks = 0;

	public BackroomsStalkerEntity(EntityType<? extends BackroomsStalkerEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 40.0)
				.add(Attributes.MOVEMENT_SPEED, 0.25)
				.add(Attributes.ATTACK_DAMAGE, 4.0)
				.add(Attributes.FOLLOW_RANGE, 48.0);
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel level) || !this.isAlive() || this.isNoAi()) {
			return;
		}
		if (++this.lifeTicks > 2400) { // gently vanishes after 2 minutes
			vanish(level, false);
			return;
		}

		Player p = level.getNearestPlayer(this, 42.0);
		if (p == null || p.isCreative() || p.isSpectator()) {
			return;
		}

		// Always silently stare straight at the player
		double dx = p.getX() - this.getX();
		double dz = p.getZ() - this.getZ();
		float yaw = (float) (Math.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
		this.setYRot(yaw);
		this.yBodyRot = yaw;
		this.yHeadRot = yaw;

		double dist = this.distanceTo(p);
		Vec3 toStalker = this.getEyePosition().subtract(p.getEyePosition()).normalize();
		double dot = p.getLookAngle().normalize().dot(toStalker);

		// Vanish cleanly when player aims/looks right at it!
		if (dot > 0.89 && p.hasLineOfSight(this)) {
			if (++this.staredTicks >= 4) {
				vanish(level, true);
				return;
			}
		} else {
			this.staredTicks = 0;
		}

		// Jumpscare Darkness if player somehow walks right up to it
		if (dist < 3.6) {
			p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 90, 0));
			extinguishNearbyTorches(level, p, 8, 4, true);
			level.playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_SCREAM, SoundSource.HOSTILE, 0.7f, 0.4f);
			vanish(level, false);
			return;
		}

		// Quietly snuff out torches BEHIND the player's back to leave them in darkness!
		if (--this.torchCd <= 0) {
			this.torchCd = 50;
			extinguishNearbyTorches(level, p, 14, 2, false);
		}
	}

	private void extinguishNearbyTorches(ServerLevel level, Player player, int radius, int maxCount, boolean allowFront) {
		int removed = 0;
		BlockPos base = player.blockPosition();
		Vec3 look = player.getLookAngle().normalize();

		for (int i = 0; i < 120 && removed < maxCount; i++) {
			int ox = this.getRandom().nextInt(radius * 2 + 1) - radius;
			int oy = this.getRandom().nextInt(7) - 3;
			int oz = this.getRandom().nextInt(radius * 2 + 1) - radius;
			BlockPos pos = base.offset(ox, oy, oz);
			Block b = level.getBlockState(pos).getBlock();
			if (b != Blocks.TORCH && b != Blocks.WALL_TORCH && b != Blocks.SOUL_TORCH && b != Blocks.SOUL_WALL_TORCH) {
				continue;
			}
			if (!allowFront) {
				Vec3 toTorch = Vec3.atCenterOf(pos).subtract(player.getEyePosition()).normalize();
				if (look.dot(toTorch) > 0.2) {
					continue; // ONLY remove torches behind the player!
				}
			}
			level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
			level.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 6, 0.1, 0.15, 0.1, 0.02);
			level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.AMBIENT, 0.45f, 0.7f);
			removed++;
		}
	}

	private void vanish(ServerLevel level, boolean spookSound) {
		level.sendParticles(ParticleTypes.SQUID_INK, this.getX(), this.getY() + 1.8, this.getZ(), 24, 0.35, 1.4, 0.35, 0.04);
		if (spookSound) {
			level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_TENDRIL_CLICKS, SoundSource.AMBIENT, 0.9f, 0.45f);
		}
		this.discard();
	}
}
