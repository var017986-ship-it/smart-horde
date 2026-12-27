package com.smarthorde.entity.boss;

import com.smarthorde.entity.SymbioteEntity;
import com.smarthorde.entity.SymbioteFxEntity;
import com.smarthorde.entity.SymbioteLimbEntity;
import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModItems;
import com.smarthorde.registry.ModSounds;
import com.smarthorde.system.SymbioteHiveManager;
import com.smarthorde.system.SymbiotePlayerManager;
import com.smarthorde.system.SymbioteSpecies;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Final Boss: Knull — God of the Symbiotes and Living Abyss (НАЛЛ — Бог Симбиотов и Живой Бездны).
 * - 1500 HP, 1.35 x 3.3 silhouette, wields colossal ~4.5-block black-crimson Necrosword!
 * - Sets SymbioteHiveManager.setKnullAwakened(sl, true) + setHiveStage(sl, 4) on spawn.
 * - Phase 1 (100-66%): Necrosword Duel (dashing 20 dmg sweeping arcs + Wither II + clears webs/levitation/slow-fall for 3s).
 * - Phase 2 (66-33%): Horde Master (WAR_HORN, rallies wild symbiotes + summons 3 elite Black/Red/Toxin minions).
 * - Phase 3 (<33%): Abyss Fury (black-crimson sky lightning pillars, CARNAGE_AXES + VENOM_FIST slams, rear teleports).
 * - Anti-Venom Counter: pulsing Abyss Shield cuts normal damage to 0.55x; any VAR_WHITE player deals 2.0x and shatters it for 4s!
 */
public class KnullEntity extends Monster {
	private static final EntityDataAccessor<Integer> DATA_PHASE =
			SynchedEntityData.defineId(KnullEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_SHIELD_BROKEN =
			SynchedEntityData.defineId(KnullEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_SLASH_TICK =
			SynchedEntityData.defineId(KnullEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ROAR_TICK =
			SynchedEntityData.defineId(KnullEntity.class, EntityDataSerializers.INT);

	private static final DustParticleOptions ABYSS_RED = new DustParticleOptions(0xFFC01020, 2.2f);
	private static final DustParticleOptions ABYSS_DARK = new DustParticleOptions(0xFF140208, 2.4f);
	private static final DustParticleOptions ANTI_WHITE = new DustParticleOptions(0xFFF6F9FF, 2.0f);

	private final ServerBossEvent bossEvent = new ServerBossEvent(
			this.getUUID(),
			Component.literal("§4§lНАЛЛ — Бог Симбиотов и Живой Бездны"),
			BossEvent.BossBarColor.RED,
			BossEvent.BossBarOverlay.NOTCHED_20
	);

	private boolean hiveTriggered = false;
	private int shieldBrokenTicks = 0;
	private int slashCd = 50;
	private int hordeCd = 220;
	private int pillarCd = 85;
	private int limbCd = 110;
	private int teleportCd = 125;
	private final Map<UUID, Long> groundedUntil = new HashMap<>();

	public KnullEntity(EntityType<? extends KnullEntity> type, Level level) {
		super(type, level);
		this.xpReward = 1200;
		this.bossEvent.setDarkenScreen(true);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 1500.0)
				.add(Attributes.ARMOR, 18.0)
				.add(Attributes.ARMOR_TOUGHNESS, 10.0)
				.add(Attributes.ATTACK_DAMAGE, 20.0)
				.add(Attributes.MOVEMENT_SPEED, 0.36)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.95)
				.add(Attributes.FOLLOW_RANGE, 64.0)
				.add(Attributes.STEP_HEIGHT, 2.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_PHASE, 1);
		builder.define(DATA_SHIELD_BROKEN, false);
		builder.define(DATA_SLASH_TICK, 0);
		builder.define(DATA_ROAR_TICK, 0);
	}

	public int getPhase() {
		return this.entityData.get(DATA_PHASE);
	}

	public boolean isShieldBroken() {
		return this.entityData.get(DATA_SHIELD_BROKEN);
	}

	public int getSlashTick() {
		return this.entityData.get(DATA_SLASH_TICK);
	}

	public int getRoarTick() {
		return this.entityData.get(DATA_ROAR_TICK);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.32, true));
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.85));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 36.0f));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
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
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (source.is(DamageTypeTags.IS_FIRE)) {
			amount *= 0.5f;
		}
		if (source.is(DamageTypeTags.WITCH_RESISTANT_TO)) {
			amount *= 0.5f;
		}

		boolean antiVenomStrike = false;
		if (source.getEntity() instanceof Player p && SymbiotePlayerManager.getSymbiote(level, p) == SymbioteSpecies.VAR_WHITE) {
			antiVenomStrike = true;
		}

		if (antiVenomStrike) {
			// Anti-Venom ignores Abyss Shield, deals 2.0x damage & shatters the shield for 4 seconds!
			amount *= 2.0f;
			boolean newlyShattered = this.shieldBrokenTicks <= 0;
			this.shieldBrokenTicks = 80;
			this.entityData.set(DATA_SHIELD_BROKEN, true);
			level.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.8, this.getZ(), 28, 1.0, 1.2, 1.0, 0.18);
			level.sendParticles(ANTI_WHITE, this.getX(), this.getY() + 1.8, this.getZ(), 24, 1.1, 1.1, 1.1, 0.14);
			if (newlyShattered) {
				level.playSound(null, this.blockPosition(), SoundEvents.SHIELD_BREAK.value(), SoundSource.HOSTILE, 2.2f, 0.72f);
				level.playSound(null, this.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.8f, 1.55f);
				if (source.getEntity() instanceof ServerPlayer sp) {
					sp.sendOverlayMessage(Component.literal("§f§l[АНТИ-ВЕНОМ] §eЩит Бездны Налла РАСКОЛОТ на 4 сек! (§c2x урон§e)"));
				}
			}
		} else if (this.shieldBrokenTicks <= 0) {
			// Pulsing dark Abyss Shield absorbs 45% of normal damage
			amount *= 0.55f;
			level.sendParticles(ABYSS_DARK, this.getX(), this.getY() + 1.7, this.getZ(), 10, 0.9, 1.0, 0.9, 0.06);
			level.sendParticles(ABYSS_RED, this.getX(), this.getY() + 1.7, this.getZ(), 6, 0.8, 0.9, 0.8, 0.05);
		}

		return super.hurtServer(level, source, amount);
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel sl) || !this.isAlive()) {
			return;
		}

		if (!this.hiveTriggered) {
			this.hiveTriggered = true;
			SymbioteHiveManager.setKnullAwakened(sl, true);
			SymbioteHiveManager.setHiveStage(sl, 4);
			this.entityData.set(DATA_ROAR_TICK, 40);
			sl.playSound(null, this.blockPosition(), ModSounds.WAR_HORN, SoundSource.HOSTILE, 3.0f, 0.55f);
			sl.playSound(null, this.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 2.6f, 0.52f);
			sl.sendParticles(ABYSS_RED, this.getX(), this.getY() + 1.8, this.getZ(), 70, 2.0, 1.6, 2.0, 0.25);
			sl.sendParticles(ABYSS_DARK, this.getX(), this.getY() + 1.8, this.getZ(), 60, 1.8, 1.5, 1.8, 0.2);
			for (ServerPlayer sp : sl.players()) {
				if (sp.distanceToSqr(this) <= 96.0 * 96.0) {
					sp.sendSystemMessage(Component.literal("§4§l[НАЛЛ] §cТьма старше звёзд пробудилась! Берегитесь Некромеч!"));
				}
			}
		}

		float hpRatio = Mth.clamp(this.getHealth() / this.getMaxHealth(), 0.0f, 1.0f);
		this.bossEvent.setProgress(hpRatio);
		this.removeEffect(MobEffects.WITHER);
		this.removeEffect(MobEffects.POISON);

		if (this.shieldBrokenTicks > 0) {
			this.shieldBrokenTicks--;
			if (this.shieldBrokenTicks == 0) {
				this.entityData.set(DATA_SHIELD_BROKEN, false);
				sl.playSound(null, this.blockPosition(), SoundEvents.WITHER_AMBIENT, SoundSource.HOSTILE, 1.6f, 0.62f);
				sl.sendParticles(ABYSS_DARK, this.getX(), this.getY() + 1.8, this.getZ(), 24, 1.1, 1.2, 1.1, 0.12);
			}
		}

		int st = getSlashTick();
		if (st > 0) this.entityData.set(DATA_SLASH_TICK, st - 1);
		int rt = getRoarTick();
		if (rt > 0) this.entityData.set(DATA_ROAR_TICK, rt - 1);

		if (this.slashCd > 0) this.slashCd--;
		if (this.hordeCd > 0) this.hordeCd--;
		if (this.pillarCd > 0) this.pillarCd--;
		if (this.limbCd > 0) this.limbCd--;
		if (this.teleportCd > 0) this.teleportCd--;

		tickGroundedPlayers(sl);

		// Ambient dark-crimson abyss aura
		if (this.tickCount % 6 == 0) {
			sl.sendParticles(this.shieldBrokenTicks > 0 ? ANTI_WHITE : ABYSS_RED,
					this.getX(), this.getY() + 1.6, this.getZ(), 3, 0.9, 1.1, 0.9, 0.04);
		}

		// Phase Transitions
		int phase = getPhase();
		if (phase == 1 && hpRatio <= 0.66f) {
			enterPhase2(sl);
			phase = 2;
		}
		if (phase <= 2 && hpRatio < 0.33f) {
			enterPhase3(sl);
			phase = 3;
		}

		LivingEntity target = this.getTarget();
		if (target == null || !target.isAlive()
				|| (target instanceof Player p && (p.isCreative() || p.isSpectator()))) {
			return;
		}

		double dist = this.distanceTo(target);
		Vec3 flatTo = target.position().subtract(this.position());
		Vec3 flatDir = new Vec3(flatTo.x, 0.0, flatTo.z);
		if (flatDir.lengthSqr() > 1.0E-4) {
			flatDir = flatDir.normalize();
		} else {
			flatDir = Vec3.directionFromRotation(0.0f, this.getYRot());
		}

		// All phases: Necrosword dashing sweeping duel slash!
		if (this.slashCd <= 0 && dist <= 12.5) {
			this.slashCd = phase == 3 ? 52 : (phase == 2 ? 62 : 68);
			performNecroswordSlash(sl, target, flatDir);
		}

		// Phase 2+: Horde Master rallies nearby symbiotes & replenishes minions!
		if (phase >= 2 && this.hordeCd <= 0) {
			this.hordeCd = phase == 3 ? 280 : 240;
			int nearby = sl.getEntitiesOfClass(SymbioteEntity.class, this.getBoundingBox().inflate(48.0), LivingEntity::isAlive).size();
			rallyNearbySymbiotes(sl, target);
			if (nearby < 3) {
				summonEliteMinions(sl, phase == 3 ? 2 : 3);
			}
		}

		// Phase 3: Abyss Fury — black-crimson sky lightning pillars, limb slams & rear teleports!
		if (phase == 3) {
			if (this.pillarCd <= 0) {
				this.pillarCd = 90;
				unleashAbyssPillars(sl, target);
			}
			if (this.limbCd <= 0 && dist <= 14.0) {
				this.limbCd = 115;
				if (sl.getRandom().nextBoolean()) {
					SymbioteLimbEntity.spawn(sl, this, SymbioteSpecies.VAR_RED, SymbioteLimbEntity.KIND_CARNAGE_AXES,
							target.getEyePosition(), target, 30, 1.5f);
				} else {
					SymbioteLimbEntity.spawn(sl, this, SymbioteSpecies.VAR_BLACK, SymbioteLimbEntity.KIND_VENOM_FIST,
							target.position(), target, 28, 1.48f);
				}
			}
			if (this.teleportCd <= 0 && dist >= 4.0 && dist <= 34.0) {
				this.teleportCd = 130;
				teleportBehindTarget(sl, target, flatDir);
			}
		}
	}

	private void enterPhase2(ServerLevel sl) {
		this.entityData.set(DATA_PHASE, 2);
		this.entityData.set(DATA_ROAR_TICK, 36);
		this.hordeCd = 220;
		sl.playSound(null, this.blockPosition(), ModSounds.WAR_HORN, SoundSource.HOSTILE, 3.0f, 0.62f);
		sl.playSound(null, this.blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 2.8f, 0.58f);
		sl.sendParticles(ABYSS_RED, this.getX(), this.getY() + 1.8, this.getZ(), 72, 2.4, 1.6, 2.4, 0.25);
		LivingEntity target = this.getTarget();
		if (target != null) {
			rallyNearbySymbiotes(sl, target);
		}
		summonEliteMinions(sl, 3);
		for (ServerPlayer sp : sl.players()) {
			if (sp.distanceToSqr(this) <= 80.0 * 80.0) {
				sp.sendSystemMessage(Component.literal("§4§l[НАЛЛ] §cВосстань, мой РОЙ! Поглотите свет и его носителей!"));
			}
		}
	}

	private void enterPhase3(ServerLevel sl) {
		this.entityData.set(DATA_PHASE, 3);
		this.entityData.set(DATA_ROAR_TICK, 42);
		this.pillarCd = 35;
		this.limbCd = 65;
		this.teleportCd = 90;
		sl.playSound(null, this.blockPosition(), ModSounds.WAR_HORN, SoundSource.HOSTILE, 3.2f, 0.48f);
		sl.playSound(null, this.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 3.0f, 0.52f);
		sl.sendParticles(ABYSS_DARK, this.getX(), this.getY() + 2.0, this.getZ(), 90, 2.8, 2.0, 2.8, 0.3);
		sl.sendParticles(ABYSS_RED, this.getX(), this.getY() + 2.0, this.getZ(), 90, 2.8, 2.0, 2.8, 0.3);
		SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_RED_BLADE_STORM, this,
				this.position().add(0.0, 1.8, 0.0), new Vec3(0.0, 0.0, 1.0), 42, 1.45f, 0);
		for (ServerPlayer sp : sl.players()) {
			if (sp.distanceToSqr(this) <= 80.0 * 80.0) {
				sp.sendSystemMessage(Component.literal("§4§l[НАЛЛ] §4§lЯРОСТЬ ЖИВОЙ БЕЗДНЫ! НЕБЕСА ПОЧЕРНЕЮТ!"));
			}
		}
	}

	private void performNecroswordSlash(ServerLevel sl, LivingEntity target, Vec3 flatDir) {
		this.entityData.set(DATA_SLASH_TICK, 18);
		this.setDeltaMovement(flatDir.x * 1.18, 0.24, flatDir.z * 1.18);
		sl.playSound(null, this.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 2.4f, 0.45f);
		sl.playSound(null, this.blockPosition(), SoundEvents.WITHER_HURT, SoundSource.HOSTILE, 1.8f, 0.62f);

		Vec3 right = new Vec3(-flatDir.z, 0.0, flatDir.x);
		Vec3 arcCenter = this.position().add(0.0, 1.7, 0.0);
		for (int i = -6; i <= 6; i++) {
			double ang = i * 0.22;
			Vec3 pt = arcCenter
					.add(flatDir.scale(Math.cos(ang) * 4.4))
					.add(right.scale(Math.sin(ang) * 4.4));
			sl.sendParticles(i % 2 == 0 ? ABYSS_RED : ABYSS_DARK, pt.x, pt.y, pt.z, 3, 0.2, 0.35, 0.2, 0.08);
			if (i % 2 == 0) {
				sl.sendParticles(ParticleTypes.SWEEP_ATTACK, pt.x, pt.y, pt.z, 1, 0.0, 0.0, 0.0, 0.0);
			}
		}

		double reach = 5.4;
		for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(reach + 1.0, 3.0, reach + 1.0), LivingEntity::isAlive)) {
			if (hit == this || hit instanceof SymbioteEntity) continue;
			if (hit instanceof Player p && (p.isCreative() || p.isSpectator())) continue;
			Vec3 to = hit.position().subtract(this.position());
			double hDistSq = to.x * to.x + to.z * to.z;
			double maxR = reach + hit.getBbWidth() * 0.5;
			if (hDistSq > maxR * maxR) continue;
			if (hDistSq > 1.2 * 1.2) {
				Vec3 toFlat = new Vec3(to.x, 0.0, to.z).normalize();
				if (toFlat.dot(flatDir) < 0.12) continue;
			}

			hit.hurtServer(sl, sl.damageSources().mobAttack(this), 20.0f);
			hit.addEffect(new MobEffectInstance(MobEffects.WITHER, 100, 1));

			if (hit instanceof Player p) {
				stripWebsAndFloat(sl, p);
			}

			Vec3 kb = new Vec3(flatDir.x * 1.05, 0.36, flatDir.z * 1.05);
			hit.setDeltaMovement(kb);
			if (hit instanceof ServerPlayer sp) {
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), kb));
			}
		}
	}

	private void stripWebsAndFloat(ServerLevel sl, Player p) {
		p.removeEffect(MobEffects.LEVITATION);
		p.removeEffect(MobEffects.SLOW_FALLING);
		this.groundedUntil.put(p.getUUID(), sl.getGameTime() + 60L);
		BlockPos bp = p.blockPosition();
		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = 0; dy <= 2; dy++) {
				for (int dz = -1; dz <= 1; dz++) {
					BlockPos w = bp.offset(dx, dy, dz);
					if (sl.isLoaded(w) && sl.getBlockState(w).is(Blocks.COBWEB)) {
						sl.destroyBlock(w, false);
					}
				}
			}
		}
	}

	private void tickGroundedPlayers(ServerLevel sl) {
		if (this.groundedUntil.isEmpty()) return;
		long now = sl.getGameTime();
		Iterator<Map.Entry<UUID, Long>> it = this.groundedUntil.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Long> entry = it.next();
			if (now >= entry.getValue()) {
				it.remove();
				continue;
			}
			Entity e = sl.getEntity(entry.getKey());
			if (e instanceof Player p && p.isAlive()) {
				p.removeEffect(MobEffects.LEVITATION);
				p.removeEffect(MobEffects.SLOW_FALLING);
			}
		}
	}

	private void rallyNearbySymbiotes(ServerLevel sl, LivingEntity target) {
		for (SymbioteEntity sym : sl.getEntitiesOfClass(SymbioteEntity.class, this.getBoundingBox().inflate(48.0), LivingEntity::isAlive)) {
			if (sym.getVariant() == SymbioteSpecies.VAR_WHITE) continue;
			sym.setTarget(target);
			sl.sendParticles(ABYSS_RED, sym.getX(), sym.getY() + 1.2, sym.getZ(), 10, 0.4, 0.5, 0.4, 0.08);
		}
	}

	private void summonEliteMinions(ServerLevel sl, int count) {
		int[] strains = {SymbioteSpecies.VAR_BLACK, SymbioteSpecies.VAR_RED, SymbioteSpecies.VAR_TOXIN};
		LivingEntity target = this.getTarget();
		for (int i = 0; i < count; i++) {
			SymbioteEntity minion = ModEntities.SYMBIOTE.create(sl, EntitySpawnReason.EVENT);
			if (minion == null) continue;
			double a = (Math.PI * 2.0 * i) / Math.max(1, count) + sl.getRandom().nextDouble() * 0.4;
			double mx = this.getX() + Math.cos(a) * 4.5;
			double mz = this.getZ() + Math.sin(a) * 4.5;
			minion.setVariant(strains[i % strains.length]);
			minion.setPos(mx, this.getY() + 0.5, mz);
			sl.addFreshEntity(minion);
			minion.becomeHost(sl);
			if (target != null && target.isAlive()) {
				minion.setTarget(target);
			}
			sl.sendParticles(ABYSS_DARK, mx, this.getY() + 1.2, mz, 20, 0.6, 0.9, 0.6, 0.14);
		}
	}

	private void unleashAbyssPillars(ServerLevel sl, LivingEntity primaryTarget) {
		sl.playSound(null, this.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 2.8f, 0.48f);
		for (int i = 0; i < 3; i++) {
			double ox = i == 0 ? 0.0 : (sl.getRandom().nextDouble() - 0.5) * 9.0;
			double oz = i == 0 ? 0.0 : (sl.getRandom().nextDouble() - 0.5) * 9.0;
			Vec3 base = new Vec3(primaryTarget.getX() + ox, primaryTarget.getY(), primaryTarget.getZ() + oz);

			for (double y = 0.0; y <= 14.0; y += 0.65) {
				sl.sendParticles(y % 1.3 < 0.65 ? ABYSS_RED : ABYSS_DARK,
						base.x, base.y + y, base.z, 3, 0.35, 0.15, 0.35, 0.06);
			}
			SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_PURPLE_VOID_RIFT, this,
					base.add(0.0, 1.0, 0.0), new Vec3(0.0, 1.0, 0.0), 28, 1.25f, 1);

			for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class,
					net.minecraft.world.phys.AABB.ofSize(base.add(0.0, 2.5, 0.0), 5.2, 6.0, 5.2),
					LivingEntity::isAlive)) {
				if (hit == this || hit instanceof SymbioteEntity) continue;
				if (hit instanceof Player p && (p.isCreative() || p.isSpectator())) continue;
				hit.hurtServer(sl, sl.damageSources().lightningBolt(), 16.0f);
				hit.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1));
			}
		}
	}

	private void teleportBehindTarget(ServerLevel sl, LivingEntity target, Vec3 flatDir) {
		Vec3 oldPos = this.position();
		SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_PURPLE_VOID_RIFT, this,
				oldPos.add(0.0, 1.5, 0.0), flatDir, 24, 1.15f, 0);
		Vec3 tgtLook = Vec3.directionFromRotation(0.0f, target.getYRot());
		Vec3 behind = target.position().subtract(tgtLook.scale(2.6));
		this.teleportTo(behind.x, target.getY(), behind.z);
		this.setYRot(target.getYRot());
		this.yBodyRot = target.getYRot();
		this.yHeadRot = target.getYRot();
		sl.playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 2.0f, 0.55f);
		sl.sendParticles(ABYSS_DARK, this.getX(), this.getY() + 1.6, this.getZ(), 32, 0.8, 1.2, 0.8, 0.16);
		this.slashCd = 6; // immediately unleash a follow-up Necrosword arc!
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean ok = super.doHurtTarget(level, target);
		if (ok && target instanceof LivingEntity le) {
			le.addEffect(new MobEffectInstance(MobEffects.WITHER, 100, 1));
			if (le instanceof Player p) {
				stripWebsAndFloat(level, p);
			}
			level.sendParticles(ABYSS_RED, le.getX(), le.getY() + 1.2, le.getZ(), 14, 0.4, 0.5, 0.4, 0.1);
		}
		return ok;
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		this.bossEvent.removeAllPlayers();
		if (this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.WITHER_DEATH, SoundSource.HOSTILE, 3.0f, 0.55f);
			sl.playSound(null, this.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 2.8f, 0.65f);
			sl.sendParticles(ABYSS_RED, this.getX(), this.getY() + 1.8, this.getZ(), 90, 2.0, 1.6, 2.0, 0.3);
			sl.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 1.8, this.getZ(), 56, 1.6, 1.4, 1.6, 0.25);
			this.spawnAtLocation(sl, new ItemStack(ModItems.NECROSWORD, 1));
			this.spawnAtLocation(sl, new ItemStack(ModItems.ABYSS_CROWN, 1));
			this.spawnAtLocation(sl, new ItemStack(Items.NETHER_STAR, 1));
			this.spawnAtLocation(sl, new ItemStack(ModItems.SPORE_TOXIN, 1));
			for (ServerPlayer sp : sl.players()) {
				if (sp.distanceToSqr(this) <= 128.0 * 128.0) {
					sp.sendSystemMessage(Component.literal("§f§l[ПОБЕДА] §eБог Симбиотов §4Налл §eповержен! §5Некромеч §eи §dКорона Бездны §eпринадлежат тебе!"));
				}
			}
		}
	}

	@Override
	public void remove(Entity.RemovalReason reason) {
		super.remove(reason);
		this.bossEvent.removeAllPlayers();
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putBoolean("HiveTriggered", this.hiveTriggered);
		output.putInt("Phase", getPhase());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.hiveTriggered = input.getBooleanOr("HiveTriggered", false);
		this.entityData.set(DATA_PHASE, Math.max(1, Math.min(3, input.getIntOr("Phase", 1))));
	}
}
