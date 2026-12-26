package com.smarthorde.entity.boss;

import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModItems;
import com.smarthorde.system.CombatStateTracker;
import com.smarthorde.system.TemporaryBlockManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Endermite;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public class AncientBuilderEntity extends Monster {
	private static final EntityDataAccessor<Boolean> DATA_PHASE2 =
			SynchedEntityData.defineId(AncientBuilderEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_CLONE_SHIELD =
			SynchedEntityData.defineId(AncientBuilderEntity.class, EntityDataSerializers.BOOLEAN);

	private final ServerBossEvent bossEvent = new ServerBossEvent(
			this.getUUID(),
			Component.translatable("entity.smarthorde.ancient_builder"),
			BossEvent.BossBarColor.PURPLE,
			BossEvent.BossBarOverlay.PROGRESS
	);

	private int shulkerCd = 80;
	private int voidRiftCd = 160;
	private int constructCd = 260;
	private int barrierCd = 220;
	private int potionCd = 200;
	private int sonicBoomCd = 150;
	private int cloneCd = 340;
	private int maceCd = 180;
	private int maceAirTimer = 0;
	private boolean macePendingSmash = false;
	private int potionsLeft = 3;

	public AncientBuilderEntity(EntityType<? extends AncientBuilderEntity> type, Level level) {
		super(type, level);
		this.xpReward = 250;
		this.bossEvent.setDarkenScreen(true);
		this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.BUILDER_STAFF));
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 600.0)
				.add(Attributes.MOVEMENT_SPEED, 0.29)
				.add(Attributes.ATTACK_DAMAGE, 9.0)
				.add(Attributes.ARMOR, 8.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.75)
				.add(Attributes.FOLLOW_RANGE, 48.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_PHASE2, false);
		builder.define(DATA_CLONE_SHIELD, false);
	}

	public boolean isPhase2() {
		return this.entityData.get(DATA_PHASE2);
	}

	public boolean hasCloneShield() {
		return this.entityData.get(DATA_CLONE_SHIELD);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.12, false));
		this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.9));
		this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 16.0f));
		this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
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
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (hasActiveClones(level)) {
			// Invulnerable while illusion clones exist!
			level.playSound(null, this.blockPosition(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.HOSTILE, 1.2f, 1.4f);
			level.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 1.5, this.getZ(), 8, 0.4, 0.6, 0.4, 0.05);
			return false;
		}
		if (source.is(DamageTypeTags.IS_FALL)) {
			return false; // Immune to fall damage from Mace Slam!
		}
		// Blink Step: react to arrow/projectile hits by teleporting behind player (unless Void Harpoon locked!)
		if (source.is(DamageTypeTags.IS_PROJECTILE) && source.getEntity() instanceof LivingEntity attacker
				&& !CombatStateTracker.isTeleportLocked(this.getUUID(), level.getGameTime())
				&& this.getRandom().nextFloat() < 0.72f) {
			blinkBehind(level, attacker);
		}
		// Occasional shield block against melee hits
		if (!source.is(DamageTypeTags.BYPASSES_SHIELD) && !source.is(DamageTypeTags.IS_PROJECTILE) && this.getRandom().nextFloat() < 0.22f) {
			level.playSound(null, this.blockPosition(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.HOSTILE, 1.3f, 0.9f);
			return false;
		}
		return super.hurtServer(level, source, amount);
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel level)) {
			return;
		}

		this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
		if (this.isNoAi()) {
			return;
		}

		// Update clone shield flag
		boolean cloneShield = hasActiveClones(level);
		if (cloneShield != hasCloneShield()) {
			this.entityData.set(DATA_CLONE_SHIELD, cloneShield);
		}

		// Ambient void/sculk aura particles
		if (this.tickCount % 4 == 0) {
			level.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.5, this.getZ(), 3, 0.5, 0.8, 0.5, 0.04);
			if (isPhase2()) {
				level.sendParticles(ParticleTypes.SCULK_SOUL, this.getX(), this.getY() + 2.2, this.getZ(), 2, 0.4, 0.4, 0.4, 0.02);
			}
		}

		// Phase 2 transition at 50% HP!
		if (!isPhase2() && this.getHealth() <= this.getMaxHealth() * 0.5f) {
			enterPhase2(level);
		}

		// Mace aerial smash sequence handling
		if (this.macePendingSmash) {
			tickMaceSmash(level);
			return;
		}

		LivingEntity target = this.getTarget();
		if (target == null || !target.isAlive()) {
			return;
		}

		// Tick all cooldowns
		if (--this.shulkerCd <= 0) {
			castGravityPulse(level, target);
			this.shulkerCd = isPhase2() ? 85 : 110;
		}
		if (--this.voidRiftCd <= 0) {
			castVoidRift(level, target);
			this.voidRiftCd = isPhase2() ? 150 : 210;
		}
		if (--this.barrierCd <= 0) {
			castBarrierOrTrap(level, target);
			this.barrierCd = 240;
		}
		if (--this.constructCd <= 0) {
			summonConstructs(level, target);
			this.constructCd = isPhase2() ? 240 : 320;
		}
		if (--this.potionCd <= 0) {
			useInventoryPotion(level, target);
			this.potionCd = 220;
		}

		if (isPhase2()) {
			if (--this.sonicBoomCd <= 0) {
				fireSonicBoom(level, target);
				this.sonicBoomCd = 165;
			}
			if (--this.cloneCd <= 0 && !cloneShield) {
				summonIllusionClones(level, target);
				this.cloneCd = 380;
			}
			if (--this.maceCd <= 0 && !CombatStateTracker.isTeleportLocked(this.getUUID(), level.getGameTime())) {
				startMaceJump(level, target);
				this.maceCd = 210;
			}
		}
	}

	private void enterPhase2(ServerLevel level) {
		this.entityData.set(DATA_PHASE2, true);
		this.bossEvent.setColor(BossEvent.BossBarColor.PINK);
		this.bossEvent.setOverlay(BossEvent.BossBarOverlay.NOTCHED_10);
		level.playSound(null, this.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 2.5f, 0.75f);
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY() + 1.5, this.getZ(), 2, 0.5, 0.5, 0.5, 0.0);

		// Spawn 3 orbiting End crystal shards that heal him until destroyed!
		for (int i = 0; i < 3; i++) {
			BuilderShardEntity shard = ModEntities.BUILDER_SHARD.create(level, EntitySpawnReason.EVENT);
			if (shard != null) {
				shard.bindToBoss(this, i * (Math.PI * 2.0 / 3.0));
				shard.setPos(this.getX(), this.getY() + 2.6, this.getZ());
				level.addFreshEntity(shard);
			}
		}
		summonIllusionClones(level, this.getTarget());
	}

	private void blinkBehind(ServerLevel level, LivingEntity attacker) {
		Vec3 back = attacker.position().subtract(attacker.getLookAngle().multiply(1.0, 0.0, 1.0).normalize().scale(3.2));
		level.sendParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY() + 1.2, this.getZ(), 18, 0.4, 0.8, 0.4, 0.05);
		level.playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.4f, 0.9f);
		this.teleportTo(back.x, attacker.getY() + 0.2, back.z);
		level.playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.4f, 1.1f);
		level.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 1.2, this.getZ(), 18, 0.4, 0.8, 0.4, 0.05);
	}

	private void castGravityPulse(ServerLevel level, LivingEntity target) {
		int count = isPhase2() ? 2 : 1;
		for (int i = 0; i < count; i++) {
			ShulkerBullet bullet = new ShulkerBullet(level, this, target, Direction.Axis.Y);
			bullet.setPos(this.getX() + (i - 0.5) * 0.8, this.getEyeY() + 0.4, this.getZ());
			level.addFreshEntity(bullet);
		}
		level.playSound(null, this.blockPosition(), SoundEvents.WIND_CHARGE_BURST.value(), SoundSource.HOSTILE, 1.2f, 0.8f);
	}

	private void castVoidRift(ServerLevel level, LivingEntity target) {
		level.playSound(null, target.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 0.8f, 0.5f);
		for (int r = 1; r <= 4; r++) {
			for (int a = 0; a < 8; a++) {
				double ang = a * Math.PI / 4.0;
				double px = target.getX() + Math.cos(ang) * r;
				double pz = target.getZ() + Math.sin(ang) * r;
				level.sendParticles(ParticleTypes.SCULK_SOUL, px, target.getY() + 0.2, pz, 2, 0.1, 0.1, 0.1, 0.03);
				level.sendParticles(ParticleTypes.WITCH, px, target.getY() + 0.4, pz, 1, 0.1, 0.1, 0.1, 0.02);
			}
		}
		List<Player> players = level.getEntitiesOfClass(Player.class, target.getBoundingBox().inflate(4.5));
		for (Player p : players) {
			p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 1));
			p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 120, 0));
			p.hurtServer(level, level.damageSources().magic(), 5.0f);
		}
	}

	private void castBarrierOrTrap(ServerLevel level, LivingEntity target) {
		if (this.getRandom().nextBoolean()) {
			// Build a temporary obsidian wall arc facing the player
			Vec3 dir = target.position().subtract(this.position()).normalize();
			Vec3 side = new Vec3(-dir.z, 0, dir.x);
			BlockPos front = BlockPos.containing(this.position().add(dir.scale(2.2)));
			for (int s = -1; s <= 1; s++) {
				for (int y = 0; y <= 2; y++) {
					BlockPos wallPos = front.offset((int) Math.round(side.x * s), y, (int) Math.round(side.z * s));
					TemporaryBlockManager.placeTemporary(level, wallPos, Blocks.CRYING_OBSIDIAN.defaultBlockState(), 110);
				}
			}
		} else {
			// Place temporary soul sand trap patch right beneath the target
			BlockPos under = target.blockPosition().below();
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					TemporaryBlockManager.placeTemporary(level, under.offset(dx, 1, dz), Blocks.SOUL_SAND.defaultBlockState(), 100);
				}
			}
		}
		level.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.HOSTILE, 1.3f, 0.6f);
	}

	private void summonConstructs(ServerLevel level, LivingEntity target) {
		if (this.getRandom().nextBoolean()) {
			PurpurGolemEntity golem = ModEntities.PURPUR_GOLEM.create(level, EntitySpawnReason.EVENT);
			if (golem != null) {
				golem.setPos(this.getX() + 1.5, this.getY(), this.getZ());
				golem.setTarget(target);
				level.addFreshEntity(golem);
			}
		} else {
			for (int i = 0; i < 3; i++) {
				Endermite mite = EntityTypes.ENDERMITE.create(level, EntitySpawnReason.EVENT);
				if (mite != null) {
					mite.setPos(this.getX() + (i - 1) * 1.1, this.getY() + 0.3, this.getZ());
					mite.setTarget(target);
					level.addFreshEntity(mite);
				}
			}
		}
	}

	private void useInventoryPotion(ServerLevel level, LivingEntity target) {
		if (this.getHealth() < this.getMaxHealth() * 0.7f && this.potionsLeft > 0) {
			this.potionsLeft--;
			this.heal(36.0f);
			this.addEffect(new MobEffectInstance(MobEffects.SPEED, 160, 1));
			level.sendParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 1.6, this.getZ(), 16, 0.4, 0.6, 0.4, 0.05);
			level.playSound(null, this.blockPosition(), SoundEvents.SPLASH_POTION_THROW, SoundSource.HOSTILE, 1.2f, 1.1f);
		} else {
			// Throw Splash Potion of Weakness at player
			ItemStack potion = PotionContents.createItemStack(Items.SPLASH_POTION, Potions.WEAKNESS);
			ThrownSplashPotion thrown = new ThrownSplashPotion(level, this, potion);
			Vec3 d = target.getEyePosition().subtract(this.getEyePosition());
			thrown.shoot(d.x, d.y + Math.sqrt(d.x * d.x + d.z * d.z) * 0.2, d.z, 0.85f, 3.0f);
			level.addFreshEntity(thrown);
			level.playSound(null, this.blockPosition(), SoundEvents.SPLASH_POTION_THROW, SoundSource.HOSTILE, 1.2f, 1.0f);
		}
	}

	private void fireSonicBoom(ServerLevel level, LivingEntity target) {
		Vec3 start = this.getEyePosition();
		Vec3 dir = target.getEyePosition().subtract(start).normalize();
		level.playSound(null, this.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 2.2f, 0.95f);
		double dist = Math.min(24.0, start.distanceTo(target.getEyePosition()) + 2.0);
		for (int i = 1; i <= (int) dist; i++) {
			Vec3 p = start.add(dir.scale(i));
			level.sendParticles(ParticleTypes.SONIC_BOOM, p.x, p.y, p.z, 1, 0, 0, 0, 0);
		}
		target.hurtServer(level, level.damageSources().sonicBoom(this), 11.0f);
		target.push(dir.x * 1.4, 0.45, dir.z * 1.4);
	}

	private void summonIllusionClones(ServerLevel level, LivingEntity target) {
		int count = 2 + this.getRandom().nextInt(2); // 2 or 3 clones
		for (int i = 0; i < count; i++) {
			double ang = i * (Math.PI * 2.0 / count);
			BuilderCloneEntity clone = ModEntities.BUILDER_CLONE.create(level, EntitySpawnReason.EVENT);
			if (clone != null) {
				clone.bindToBoss(this);
				clone.setPos(this.getX() + Math.cos(ang) * 3.5, this.getY(), this.getZ() + Math.sin(ang) * 3.5);
				if (target != null) {
					clone.setTarget(target);
				}
				level.addFreshEntity(clone);
			}
		}
		level.playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.6f, 0.7f);
	}

	private void startMaceJump(ServerLevel level, LivingEntity target) {
		// Equip MACE and teleport HIGH above the player!
		this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.MACE));
		this.macePendingSmash = true;
		this.maceAirTimer = 18; // ~0.9s telegraph before slamming down!
		this.setNoGravity(true);
		level.playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.6f, 1.2f);
		this.teleportTo(target.getX(), target.getY() + 9.5, target.getZ());
		this.setDeltaMovement(Vec3.ZERO);
		level.sendParticles(ParticleTypes.GUST_EMITTER_SMALL, this.getX(), this.getY(), this.getZ(), 4, 0.4, 0.2, 0.4, 0.0);
		level.playSound(null, this.blockPosition(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.HOSTILE, 1.5f, 0.85f);
	}

	private void tickMaceSmash(ServerLevel level) {
		if (this.maceAirTimer > 0) {
			this.maceAirTimer--;
			this.setDeltaMovement(Vec3.ZERO);
			level.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() - 0.5, this.getZ(), 4, 0.3, 0.2, 0.3, 0.05);
			if (this.maceAirTimer == 0) {
				this.setNoGravity(false);
				this.setDeltaMovement(0.0, -2.4, 0.0);
			}
			return;
		}

		// Plunging down with the MACE!
		this.setDeltaMovement(0.0, -2.4, 0.0);
		if (this.onGround() || this.verticalCollision) {
			this.macePendingSmash = false;
			this.setNoGravity(false);
			level.playSound(null, this.blockPosition(), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.HOSTILE, 2.8f, 0.9f);
			level.sendParticles(ParticleTypes.GUST_EMITTER_LARGE, this.getX(), this.getY() + 0.3, this.getZ(), 2, 0.5, 0.1, 0.5, 0.0);
			level.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY() + 0.3, this.getZ(), 10, 1.8, 0.3, 1.8, 0.05);

			List<Player> hit = level.getEntitiesOfClass(Player.class, this.getBoundingBox().inflate(5.5, 2.5, 5.5));
			for (Player p : hit) {
				p.hurtServer(level, level.damageSources().mobAttack(this), 16.0f);
				Vec3 push = p.position().subtract(this.position()).normalize();
				p.push(push.x * 1.5, 0.65, push.z * 1.5);
			}
			// Switch back to the Ancient Builder Staff!
			this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.BUILDER_STAFF));
		}
	}

	private boolean hasActiveClones(ServerLevel level) {
		return !level.getEntitiesOfClass(
				BuilderCloneEntity.class,
				this.getBoundingBox().inflate(48.0),
				c -> c.isAlive() && this.getUUID().equals(c.getOwnerBossId())
		).isEmpty();
	}

	@Override
	public void die(DamageSource damageSource) {
		super.die(damageSource);
		if (this.level() instanceof ServerLevel level) {
			// Guaranteed reward drop: Staff of the Ancient Builder!
			this.spawnAtLocation(level, new ItemStack(ModItems.BUILDER_STAFF));
			this.spawnAtLocation(level, new ItemStack(Items.NETHERITE_INGOT, 2));
			level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, this.getX(), this.getY() + 1.5, this.getZ(), 3, 0.8, 0.8, 0.8, 0.0);
		}
	}
}
