package com.smarthorde.entity;

import com.smarthorde.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Magma Worm (Магмовый Червь, ~150 HP):
 * - Fireproof armored basalt/lava worm crawling through the Nether.
 * - Shoots blazing fireballs from range.
 * - Periodically burrows underground and erupts right underneath the player!
 * - At ultra-low HP (<= 22 HP), leaps straight at the player and EXPLODES together with them,
 *   leaving behind 10-20 exclusive Magma Scales for crafting Magma Armor!
 */
public class MagmaWormEntity extends Monster {
	private static final EntityDataAccessor<Boolean> DATA_BURROWED =
			SynchedEntityData.defineId(MagmaWormEntity.class, EntityDataSerializers.BOOLEAN);

	private int shootCd = 55;
	private int burrowCd = 150;
	private int burrowTicks = 0;
	private boolean kamikazeTriggered = false;
	private int kamikazeFuse = 0;
	private boolean exploded = false;

	public MagmaWormEntity(EntityType<? extends MagmaWormEntity> type, Level level) {
		super(type, level);
		this.xpReward = 95;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_BURROWED, false);
	}

	public boolean isBurrowed() {
		return this.entityData.get(DATA_BURROWED);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 150.0)
				.add(Attributes.MOVEMENT_SPEED, 0.27)
				.add(Attributes.ATTACK_DAMAGE, 10.0)
				.add(Attributes.ARMOR, 10.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.75)
				.add(Attributes.STEP_HEIGHT, 1.25)
				.add(Attributes.FOLLOW_RANGE, 40.0);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, true));
		this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8));
		this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 16.0f));
		this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override
	public boolean fireImmune() {
		return true;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (isBurrowed()) {
			return false; // Protected underground while burrowed!
		}
		return super.hurtServer(level, source, amount);
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel level) || !this.isAlive() || this.isNoAi() || this.exploded) {
			return;
		}
		if (this.shootCd > 0) this.shootCd--;
		if (this.burrowCd > 0) this.burrowCd--;

		LivingEntity target = this.getTarget();
		if (target == null || !target.isAlive() || (target instanceof Player p && (p.isCreative() || p.isSpectator()))) {
			if (isBurrowed()) {
				emerge(level, null);
			}
			return;
		}

		// Ambient molten drips
		if (this.tickCount % 4 == 0) {
			level.sendParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 0.5, this.getZ(), 1, 0.5, 0.25, 0.5, 0.02);
		}

		// 1. ULTRA-LOW HP KAMIKAZE LEAP (<= 22 HP): jumps onto the player & explodes leaving 10-20 Magma Scales!
		if (this.kamikazeTriggered) {
			this.kamikazeFuse--;
			level.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 0.8, this.getZ(), 6, 0.4, 0.4, 0.4, 0.1);
			level.sendParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 0.8, this.getZ(), 4, 0.35, 0.35, 0.35, 0.08);
			if (this.kamikazeFuse <= 0 || this.distanceTo(target) < 2.4) {
				kamikazeDetonate(level);
			}
			return;
		}
		if (!isBurrowed() && this.getHealth() <= 22.0f && this.distanceTo(target) < 22.0) {
			this.kamikazeTriggered = true;
			this.kamikazeFuse = 28; // ~1.4s blazing leap arc!
			Vec3 to = target.position().subtract(this.position());
			double h = Math.max(0.1, Math.hypot(to.x, to.z));
			this.setDeltaMovement(to.x / h * 1.15, 0.72, to.z / h * 1.15);
			level.playSound(null, this.blockPosition(), SoundEvents.BLAZE_DEATH, SoundSource.HOSTILE, 2.2f, 0.55f);
			level.playSound(null, this.blockPosition(), SoundEvents.TNT_PRIMED, SoundSource.HOSTILE, 2.2f, 0.9f);
			return;
		}

		// 2. BURROWED PHASE: tunnels underground & erupts right beneath the player!
		if (isBurrowed()) {
			this.burrowTicks--;
			this.setInvisible(true);
			this.getNavigation().stop();
			// Rumbling eruption trail racing under the target
			Vec3 step = target.position().subtract(this.position());
			double h = Math.hypot(step.x, step.z);
			if (h > 1.2) {
				Vec3 next = this.position().add(step.x / h * 0.48, 0.0, step.z / h * 0.48);
				this.setPos(next.x, target.getY(), next.z);
			}
			level.sendParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 0.15, this.getZ(), 5, 0.45, 0.1, 0.45, 0.08);
			level.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 0.25, this.getZ(), 3, 0.4, 0.15, 0.4, 0.03);
			if (this.burrowTicks % 10 == 0) {
				level.playSound(null, this.blockPosition(), SoundEvents.LAVA_POP, SoundSource.HOSTILE, 1.5f, 0.6f);
			}
			if (this.burrowTicks <= 0 || h < 1.8) {
				emerge(level, target);
			}
			return;
		}

		double dist = this.distanceTo(target);

		// 3. Start burrow attack every ~8-9 seconds when target is 5..26 blocks away
		if (this.burrowCd <= 0 && dist >= 5.0 && dist <= 26.0) {
			this.burrowCd = 190;
			this.burrowTicks = 48; // 2.4s underground race!
			this.entityData.set(DATA_BURROWED, true);
			this.setInvisible(true);
			level.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.3f, 0.6f);
			level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, this.getX(), this.getY() + 0.4, this.getZ(), 18, 0.8, 0.3, 0.8, 0.08);
			level.sendParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 0.4, this.getZ(), 16, 0.7, 0.3, 0.7, 0.1);
			return;
		}

		// 4. Ranged magma fireball shot!
		if (this.shootCd <= 0 && dist >= 5.5 && dist <= 28.0 && this.hasLineOfSight(target)) {
			this.shootCd = 65;
			Vec3 dir = target.getEyePosition().subtract(this.getEyePosition()).normalize();
			SmallFireball fb = new SmallFireball(level, this, dir);
			fb.setPos(this.getX() + dir.x * 1.1, this.getEyeY(), this.getZ() + dir.z * 1.1);
			level.addFreshEntity(fb);
			level.playSound(null, this.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE, 1.8f, 0.75f);
			level.sendParticles(ParticleTypes.FLAME, this.getX() + dir.x, this.getEyeY(), this.getZ() + dir.z, 10, 0.25, 0.25, 0.25, 0.08);
		}
	}

	private void emerge(ServerLevel level, LivingEntity target) {
		this.entityData.set(DATA_BURROWED, false);
		this.setInvisible(false);
		this.burrowTicks = 0;
		level.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.8f, 0.7f);
		level.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY() + 0.5, this.getZ(), 2, 0.6, 0.3, 0.6, 0.0);
		level.sendParticles(ParticleTypes.LAVA, this.getX(), this.getY() + 0.5, this.getZ(), 26, 1.0, 0.9, 1.0, 0.14);
		if (target != null && this.distanceTo(target) < 4.5) {
			target.hurtServer(level, level.damageSources().mobAttack(this), 8.0f);
			target.igniteForSeconds(4.0f);
			Vec3 pop = new Vec3(0.0, 0.82, 0.0);
			target.setDeltaMovement(pop);
			if (target instanceof ServerPlayer sp) {
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), pop));
			}
		}
	}

	private void kamikazeDetonate(ServerLevel level) {
		if (this.exploded) {
			return;
		}
		this.exploded = true;
		double x = this.getX(), y = this.getY(), z = this.getZ();
		int count = 10 + level.getRandom().nextInt(11); // 10-20 Magma Scales!
		level.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 2.5f, 0.62f);
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, x, y + 0.6, z, 2, 0.6, 0.4, 0.6, 0.0);
		level.sendParticles(ParticleTypes.LAVA, x, y + 0.8, z, 45, 1.4, 1.2, 1.4, 0.2);
		// Explode FIRST, then drop scales so the blast NEVER destroys its own loot!
		level.explode(this, x, y + 0.5, z, 4.2f, Level.ExplosionInteraction.MOB);
		var drop = this.spawnAtLocation(level, new ItemStack(ModItems.MAGMA_SCALE, count));
		if (drop != null) {
			drop.setDeltaMovement((level.getRandom().nextDouble() - 0.5) * 0.25, 0.45, (level.getRandom().nextDouble() - 0.5) * 0.25);
		}
		this.discard();
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (!this.exploded && this.level() instanceof ServerLevel level) {
			this.spawnAtLocation(level, new ItemStack(ModItems.MAGMA_SCALE, 10));
		}
	}
}
