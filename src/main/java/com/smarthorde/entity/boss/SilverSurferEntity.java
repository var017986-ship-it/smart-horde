package com.smarthorde.entity.boss;

import com.smarthorde.registry.ModItems;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Cosmic Herald Boss: The Silver Surfer (Серебряный Сёрфер):
 * - Liquid-chrome cosmic warrior dynamically surfing mid-air on his sleek silver board!
 * - 260 HP, fireproof, no fall damage, white-silver boss bar.
 * - Attacks:
 *     1. Cosmic Beam (every ~3.5s): blazing silver-white beam blast from his outstretched hand.
 *     2. Comet Dive Dash (every ~6.5s): high-speed diagonal swoop slamming through the target.
 *     3. Supernova Ring (below 50% HP): expanding ring of starlight knocking back everyone in 12 blocks!
 * - Guaranteed 100% drop: his rideable flying Silver Surfboard Glider (silver_board_item)!
 */
public class SilverSurferEntity extends Monster {
	private final ServerBossEvent bossEvent = new ServerBossEvent(
			this.getUUID(),
			Component.translatable("entity.smarthorde.silver_surfer"),
			BossEvent.BossBarColor.WHITE,
			BossEvent.BossBarOverlay.PROGRESS
	);

	private int beamCd = 50;
	private int diveCd = 110;
	private int novaCd = 150;
	private int diveTicks = 0;
	private Vec3 diveDir = Vec3.ZERO;
	private float orbitAngle = 0.0f;

	public SilverSurferEntity(EntityType<? extends SilverSurferEntity> type, Level level) {
		super(type, level);
		this.xpReward = 220;
		this.setNoGravity(true);
		this.bossEvent.setDarkenScreen(false);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 260.0)
				.add(Attributes.MOVEMENT_SPEED, 0.42)
				.add(Attributes.ATTACK_DAMAGE, 12.0)
				.add(Attributes.ARMOR, 10.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.85)
				.add(Attributes.FOLLOW_RANGE, 64.0);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 32.0f));
		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override
	public boolean causeFallDamage(double fallDistance, float damageMultiplier, DamageSource source) {
		return false;
	}

	@Override
	public void startSeenByPlayer(ServerPlayer player) {
		super.startSeenByPlayer(player);
		this.bossEvent.addPlayer(player);
	}

	@Override
	public void stopSeenByPlayer(ServerPlayer player) {
		super.stopSeenByPlayer(player);
		this.bossEvent.removePlayer(player);
	}

	@Override
	public void tick() {
		super.tick();
		this.setNoGravity(true);
		this.fallDistance = 0.0f;
		if (!(this.level() instanceof ServerLevel level) || !this.isAlive()) {
			return;
		}
		this.bossEvent.setProgress(Mth.clamp(this.getHealth() / this.getMaxHealth(), 0.0f, 1.0f));

		if (this.beamCd > 0) this.beamCd--;
		if (this.diveCd > 0) this.diveCd--;
		if (this.novaCd > 0) this.novaCd--;

		// Continuous shimmering liquid-silver starlight trail behind the board!
		Vec3 back = Vec3.directionFromRotation(0.0f, this.getYRot()).scale(-1.1);
		level.sendParticles(ParticleTypes.END_ROD, this.getX() + back.x, this.getY() + 0.15, this.getZ() + back.z, 2, 0.25, 0.08, 0.25, 0.02);
		if (this.tickCount % 2 == 0) {
			level.sendParticles(ParticleTypes.CLOUD, this.getX() + back.x, this.getY() + 0.1, this.getZ() + back.z, 1, 0.18, 0.05, 0.18, 0.01);
		}

		LivingEntity target = this.getTarget();
		if (target == null || !target.isAlive()
				|| (target instanceof Player p && (p.isCreative() || p.isSpectator()))) {
			// Gentle cosmic hover drift when idle
			this.orbitAngle += 0.04f;
			this.setDeltaMovement(Math.cos(this.orbitAngle) * 0.12, Math.sin(this.tickCount * 0.08f) * 0.04, Math.sin(this.orbitAngle) * 0.12);
			return;
		}

		// Face target dynamically
		Vec3 to = target.getEyePosition().subtract(this.getEyePosition());
		float yaw = (float) (-Math.atan2(to.x, to.z) * (180.0 / Math.PI));
		this.setYRot(yaw);
		this.yBodyRot = yaw;
		this.yHeadRot = yaw;

		// Active Comet Dive Dash!
		if (this.diveTicks > 0) {
			this.diveTicks--;
			this.setDeltaMovement(this.diveDir.scale(1.15));
			level.sendParticles(ParticleTypes.SWEEP_ATTACK, this.getX(), this.getY() + 0.8, this.getZ(), 1, 0.2, 0.2, 0.2, 0.0);
			level.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 0.3, this.getZ(), 4, 0.4, 0.2, 0.4, 0.05);
			for (LivingEntity hit : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(1.6),
					e -> e != this && e.isAlive())) {
				hit.hurtServer(level, level.damageSources().mobAttack(this), 14.0f);
				Vec3 knock = this.diveDir.normalize().scale(1.35).add(0.0, 0.65, 0.0);
				hit.push(knock.x, knock.y, knock.z);
				if (hit instanceof ServerPlayer sp) {
					sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), hit.getDeltaMovement()));
				}
				level.playSound(null, hit.blockPosition(), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.HOSTILE, 1.8f, 1.1f);
				level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, hit.getX(), hit.getY() + 0.5, hit.getZ(), 2, 0.5, 0.3, 0.5, 0.0);
				this.diveTicks = 0;
				break;
			}
			return;
		}

		// Graceful high-speed aerial orbiting 3..7 blocks above target!
		this.orbitAngle += 0.065f;
		double orbitRad = 9.5;
		double hoverY = target.getY() + 4.5 + Math.sin(this.tickCount * 0.07f) * 1.8;
		Vec3 desired = new Vec3(
				target.getX() + Math.cos(this.orbitAngle) * orbitRad,
				hoverY,
				target.getZ() + Math.sin(this.orbitAngle) * orbitRad
		);
		Vec3 move = desired.subtract(this.position());
		double speed = Math.min(0.62, move.length() * 0.22);
		this.setDeltaMovement(move.lengthSqr() > 0.01 ? move.normalize().scale(speed) : Vec3.ZERO);

		// Ability 1: Cosmic Beam from outstretched hand!
		if (this.beamCd <= 0 && this.distanceTo(target) <= 32.0 && this.hasLineOfSight(target)) {
			this.beamCd = this.getHealth() < this.getMaxHealth() * 0.5f ? 52 : 70;
			fireCosmicBeam(level, target);
		}

		// Ability 2: Comet Board Dive Dash!
		if (this.diveCd <= 0 && this.distanceTo(target) <= 22.0) {
			this.diveCd = this.getHealth() < this.getMaxHealth() * 0.5f ? 95 : 130;
			this.diveDir = target.position().add(0.0, 0.6, 0.0).subtract(this.position()).normalize();
			this.diveTicks = 22;
			level.playSound(null, this.blockPosition(), SoundEvents.TRIDENT_RIPTIDE_3.value(), SoundSource.HOSTILE, 2.2f, 1.35f);
			level.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.0, this.getZ(), 18, 0.4, 0.4, 0.4, 0.16);
			level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, this.getX(), this.getY() + 1.0, this.getZ(), 1, 0.2, 0.2, 0.2, 0.0);
		}

		// Ability 3: Cosmic Supernova Ring (Phase 2, below 50% HP!)
		if (this.getHealth() < this.getMaxHealth() * 0.5f && this.novaCd <= 0) {
			this.novaCd = 160;
			triggerCosmicNova(level);
		}
	}

	private void fireCosmicBeam(ServerLevel level, LivingEntity target) {
		Vec3 start = this.getEyePosition().add(Vec3.directionFromRotation(0.0f, this.getYRot()).scale(0.9));
		Vec3 end = target.getBoundingBox().getCenter();
		Vec3 dir = end.subtract(start);
		double len = dir.length();
		if (len < 0.1) return;
		Vec3 step = dir.scale(1.0 / len);

		for (double d = 0.0; d <= len; d += 0.65) {
			Vec3 pt = start.add(step.scale(d));
			level.sendParticles(ParticleTypes.END_ROD, pt.x, pt.y, pt.z, 2, 0.06, 0.06, 0.06, 0.01);
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, pt.x, pt.y, pt.z, 1, 0.08, 0.08, 0.08, 0.02);
		}
		level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 1.8f, 1.6f);
		level.sendParticles(ParticleTypes.GUST_EMITTER_SMALL, end.x, end.y, end.z, 2, 0.3, 0.3, 0.3, 0.0);
		target.hurtServer(level, level.damageSources().mobAttack(this), 10.0f);
		target.push(step.x * 1.15, 0.35, step.z * 1.15);
		if (target instanceof ServerPlayer sp) {
			sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), target.getDeltaMovement()));
		}
	}

	private void triggerCosmicNova(ServerLevel level) {
		double x = this.getX(), y = this.getY() + 0.8, z = this.getZ();
		level.playSound(null, this.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 2.8f, 0.65f);
		level.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 2.2f, 1.35f);
		for (int i = 0; i < 36; i++) {
			double ang = (Math.PI * 2.0 * i) / 36.0;
			double rx = x + Math.cos(ang) * 9.0;
			double rz = z + Math.sin(ang) * 9.0;
			level.sendParticles(ParticleTypes.END_ROD, rx, y, rz, 3, 0.2, 0.4, 0.2, 0.12);
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, rx, y + 0.4, rz, 2, 0.25, 0.3, 0.25, 0.15);
		}
		for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(12.0),
				e -> e != this && e.isAlive())) {
			Vec3 push = near.position().subtract(this.position()).normalize();
			near.hurtServer(level, level.damageSources().mobAttack(this), 9.0f);
			near.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 28, 1));
			near.push(push.x * 1.4, 0.65, push.z * 1.4);
			if (near instanceof ServerPlayer sp) {
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), near.getDeltaMovement()));
			}
		}
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		this.bossEvent.removeAllPlayers();
		if (this.level() instanceof ServerLevel level) {
			level.playSound(null, this.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 2.6f, 1.25f);
			level.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.0, this.getZ(), 48, 1.2, 1.2, 1.2, 0.28);
			// GUARANTEED Silver Surfer Glider Board trophy drop!
			this.spawnAtLocation(level, new ItemStack(ModItems.SILVER_BOARD_ITEM));
			this.spawnAtLocation(level, new ItemStack(Items.ECHO_SHARD, 4));
			this.spawnAtLocation(level, new ItemStack(Items.DIAMOND, 12));
			this.spawnAtLocation(level, new ItemStack(Items.NETHERITE_INGOT, 1));
		}
	}

	@Override
	public void remove(Entity.RemovalReason reason) {
		super.remove(reason);
		this.bossEvent.removeAllPlayers();
	}
}
