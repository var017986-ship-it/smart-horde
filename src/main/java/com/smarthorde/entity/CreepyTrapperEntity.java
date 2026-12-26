package com.smarthorde.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * 2-block-tall Horror Stalker & Trap Prankster (Улыбчивый Дуркач / Шут-Траппер):
 * - Silently stalks players from behind with a creepy tilted smiling mask & long twitching arms.
 * - Jumpscares with layered scream + Warden heartbeat + Darkness/Blindness flash + creepy overlay whispers,
 *   then blinks away into the shadows to strike again!
 * - Plants sneaky traps around players: Cobweb snares, fake-hiss knockback pop mines, and blinding fog rings!
 */
public class CreepyTrapperEntity extends Monster {
	private static final EntityDataAccessor<Boolean> DATA_SCARING =
			SynchedEntityData.defineId(CreepyTrapperEntity.class, EntityDataSerializers.BOOLEAN);

	private int scareCd = 0;
	private int trapCd = 0;
	private int scarePoseTicks = 0;

	private static final String[] WHISPERS = {
			"§4§lОБЕРНИСЬ...",
			"§c§lЯ ТЕБЯ ВИЖУ!",
			"§5§lХЕ-ХЕ-ХЕ... ПОПАЛСЯ!",
			"§4§lНЕ СМОТРИ НАЗАД...",
			"§c§lСМОТРИ ПОД НОГИ!"
	};

	public CreepyTrapperEntity(EntityType<? extends CreepyTrapperEntity> type, Level level) {
		super(type, level);
		this.xpReward = 22;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 45.0)
				.add(Attributes.MOVEMENT_SPEED, 0.34)
				.add(Attributes.ATTACK_DAMAGE, 5.0)
				.add(Attributes.FOLLOW_RANGE, 40.0)
				.add(Attributes.STEP_HEIGHT, 1.1);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_SCARING, false);
	}

	public boolean isScaring() {
		return this.entityData.get(DATA_SCARING);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.18, true));
		this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.85));
		this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 24.0f));
		this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel level) || !this.isAlive() || this.isNoAi()) {
			return;
		}
		if (this.scareCd > 0) this.scareCd--;
		if (this.trapCd > 0) this.trapCd--;
		if (this.scarePoseTicks > 0) {
			this.scarePoseTicks--;
			if (this.scarePoseTicks == 0) {
				this.entityData.set(DATA_SCARING, false);
			}
		}

		LivingEntity target = this.getTarget();
		if (!(target instanceof ServerPlayer player) || !player.isAlive() || player.isCreative() || player.isSpectator()) {
			return;
		}

		double dist = this.distanceTo(player);

		// 1. Creepy ambient footsteps & distant whisper when stalking (12..26 blocks)
		if (dist > 11.0 && dist < 26.0 && this.tickCount % 70 == 0) {
			level.playSound(null, player.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 0.9f, 0.85f);
			if (level.getRandom().nextFloat() < 0.35f) {
				level.playSound(null, player.blockPosition(), SoundEvents.AMBIENT_CAVE.value(), SoundSource.HOSTILE, 1.1f, 0.6f);
			}
		}

		// 2. Plant sneaky TRAPS around the player (8..18 blocks)
		if (this.trapCd <= 0 && dist >= 4.0 && dist <= 18.0) {
			this.trapCd = 110 + level.getRandom().nextInt(70); // every ~5.5..9s
			plantTrap(level, player);
		}

		// 3. Sudden JUMPSCARE when close (<= 4.2 blocks)
		if (this.scareCd <= 0 && dist <= 4.2) {
			triggerJumpscare(level, player);
		} else if (this.scareCd == 0 && dist > 14.0 && dist < 28.0 && level.getRandom().nextFloat() < 0.015f) {
			// Sneaky blink right behind the player's back!
			Vec3 look = player.getLookAngle();
			Vec3 flat = new Vec3(look.x, 0.0, look.z);
			if (flat.lengthSqr() > 0.01) {
				flat = flat.normalize();
				Vec3 behind = player.position().subtract(flat.scale(2.8));
				BlockPos bp = BlockPos.containing(behind.x, player.getY(), behind.z);
				if (level.getBlockState(bp).isAir() && level.getBlockState(bp.above()).isAir()) {
					this.teleportTo(behind.x, player.getY(), behind.z);
					this.getLookControl().setLookAt(player, 180.0f, 30.0f);
					level.playSound(null, bp, SoundEvents.CREEPER_PRIMED, SoundSource.HOSTILE, 0.9f, 1.65f);
				}
			}
		}
	}

	private void plantTrap(ServerLevel level, ServerPlayer player) {
		int roll = level.getRandom().nextInt(3);
		BlockPos feet = player.blockPosition();
		if (roll == 0) {
			// Cobweb + Slowness snare directly under player's feet!
			if (level.getBlockState(feet).isAir()) {
				level.setBlock(feet, Blocks.COBWEB.defaultBlockState(), 3);
			}
			player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 2));
			level.playSound(null, feet, SoundEvents.SPIDER_AMBIENT, SoundSource.HOSTILE, 1.4f, 0.5f);
			level.sendParticles(ParticleTypes.SMOKE, player.getX(), player.getY() + 0.3, player.getZ(), 12, 0.6, 0.2, 0.6, 0.04);
			player.sendOverlayMessage(Component.literal("§5§l[ЛОВУШКА!] §7Ты влип в паутину..."));
		} else if (roll == 1) {
			// Fake hiss & knockback prank mine (zero block grief!)
			level.playSound(null, feet, SoundEvents.CREEPER_PRIMED, SoundSource.HOSTILE, 1.6f, 0.8f);
			level.playSound(null, feet, SoundEvents.WITCH_CELEBRATE, SoundSource.HOSTILE, 1.3f, 0.65f);
			level.sendParticles(ParticleTypes.EXPLOSION, player.getX(), player.getY() + 0.6, player.getZ(), 3, 0.7, 0.4, 0.7, 0.0);
			player.push((level.getRandom().nextDouble() - 0.5) * 1.1, 0.55, (level.getRandom().nextDouble() - 0.5) * 1.1);
			player.sendOverlayMessage(Component.literal("§c§lБУМ! §eШут-Траппер тебя разыграл!"));
		} else {
			// Darkness & Sculk fog trap
			player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0));
			level.playSound(null, feet, SoundEvents.BELL_BLOCK, SoundSource.HOSTILE, 1.5f, 0.45f);
			level.sendParticles(ParticleTypes.SCULK_SOUL, player.getX(), player.getY() + 1.0, player.getZ(), 18, 1.2, 0.8, 1.2, 0.05);
			player.sendOverlayMessage(Component.literal("§4§lСВЕТ ПОГАС... §7Он где-то рядом."));
		}
	}

	private void triggerJumpscare(ServerLevel level, ServerPlayer player) {
		this.scareCd = 160; // 8s cooldown before next jumpscare
		this.scarePoseTicks = 28;
		this.entityData.set(DATA_SCARING, true);

		// Layered horrifying audio burst!
		level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_SCREAM, SoundSource.HOSTILE, 2.2f, 0.55f);
		level.playSound(null, player.blockPosition(), SoundEvents.GHAST_SCREAM, SoundSource.HOSTILE, 1.6f, 0.6f);
		level.playSound(null, player.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 2.2f, 1.3f);

		player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0));
		player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 85, 0));
		player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 90, 0));
		player.hurtServer(level, level.damageSources().mobAttack(this), 6.0f);

		String whisper = WHISPERS[level.getRandom().nextInt(WHISPERS.length)];
		player.sendOverlayMessage(Component.literal(whisper));
		level.sendParticles(ParticleTypes.SCULK_SOUL, this.getX(), this.getY() + 1.4, this.getZ(), 22, 0.5, 0.8, 0.5, 0.08);
		level.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 1.0, this.getZ(), 16, 0.6, 0.8, 0.6, 0.05);

		// Vanish & laugh from a nearby spot so it feels like a real horror prank!
		double ang = level.getRandom().nextDouble() * Math.PI * 2.0;
		double tx = player.getX() + Math.cos(ang) * 14.0;
		double tz = player.getZ() + Math.sin(ang) * 14.0;
		BlockPos dest = BlockPos.containing(tx, player.getY(), tz);
		if (level.getBlockState(dest).isAir() && level.getBlockState(dest.above()).isAir()) {
			this.teleportTo(tx, player.getY(), tz);
		}
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		boolean ok = super.hurtServer(level, source, amount);
		if (ok && this.isAlive() && level.getRandom().nextFloat() < 0.35f) {
			level.playSound(null, this.blockPosition(), SoundEvents.WITCH_AMBIENT, SoundSource.HOSTILE, 1.3f, 0.55f);
			level.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 1.0, this.getZ(), 12, 0.4, 0.6, 0.4, 0.04);
		}
		return ok;
	}
}
