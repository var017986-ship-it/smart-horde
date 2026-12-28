package com.smarthorde.entity.boss;

import com.smarthorde.entity.SymbioteEntity;
import com.smarthorde.registry.ModItems;
import com.smarthorde.registry.ModSounds;
import com.smarthorde.system.SymbioteHiveManager;
import com.smarthorde.system.SymbioteHostManager;
import com.smarthorde.system.SymbioteSpecies;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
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

import java.util.ArrayList;
import java.util.List;

/**
 * Boss: Mega-Scorn — Sector-X Techno-Parasite (Мега-Скорн — Техно-Паразит Сектора-X).
 * - 520 HP, 1.25 x 2.9 silhouette.
 * - Every 140t: hijacks nearby AutoTurret/TurretDrone via SymbioteHiveManager.hijackNearbyTech(..., 26.0)
 *   and unleashes violet-cyan EMP lightning arcs (14.0f dmg + Slowness!).
 * - Server-Node Shield: takes 0.6x damage while within 16 blks of any AMETHYST_BLOCK server node.
 * - Fire-resistant (0.75x), weak to water & lightning (2.2x)!
 */
public class MegaScornEntity extends Monster {
	private static final EntityDataAccessor<Boolean> DATA_SHIELDED =
			SynchedEntityData.defineId(MegaScornEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_NODE_COUNT =
			SynchedEntityData.defineId(MegaScornEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_EMP_PULSE =
			SynchedEntityData.defineId(MegaScornEntity.class, EntityDataSerializers.INT);

	private static final DustParticleOptions VIOLET_DUST = new DustParticleOptions(0xFF9C2CFF, 1.85f);
	private static final DustParticleOptions CYAN_DUST = new DustParticleOptions(0xFF28F0FF, 1.65f);

	private static final double NODE_RADIUS = 16.0;
	private static final int HIJACK_INTERVAL = 140;

	private final ServerBossEvent bossEvent = new ServerBossEvent(
			this.getUUID(),
			Component.literal("§d§lМЕГА-СКОРН — Техно-Паразит Сектора-X"),
			BossEvent.BossBarColor.PINK,
			BossEvent.BossBarOverlay.NOTCHED_10
	);

	private int hijackCd = 100;
	private int scanCd = 0;
	private boolean hintSent = false;
	private final List<BlockPos> linkedNodes = new ArrayList<>();

	public MegaScornEntity(EntityType<? extends MegaScornEntity> type, Level level) {
		super(type, level);
		this.xpReward = 420;
		this.bossEvent.setDarkenScreen(false);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 520.0)
				.add(Attributes.ARMOR, 14.0)
				.add(Attributes.ARMOR_TOUGHNESS, 6.0)
				.add(Attributes.ATTACK_DAMAGE, 15.0)
				.add(Attributes.MOVEMENT_SPEED, 0.31)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.85)
				.add(Attributes.FOLLOW_RANGE, 52.0)
				.add(Attributes.STEP_HEIGHT, 1.6);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_SHIELDED, false);
		builder.define(DATA_NODE_COUNT, 0);
		builder.define(DATA_EMP_PULSE, 0);
	}

	public boolean isShielded() {
		return this.entityData.get(DATA_SHIELDED);
	}

	public int getNodeCount() {
		return this.entityData.get(DATA_NODE_COUNT);
	}

	public int getEmpPulse() {
		return this.entityData.get(DATA_EMP_PULSE);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2, true));
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
		this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 28.0f));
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
		if (source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_EXPLOSION)) {
			amount *= 0.75f;
		}
		if (source.is(DamageTypeTags.IS_LIGHTNING) || source.is(DamageTypeTags.IS_DROWNING) || this.isInWaterOrRain()) {
			amount *= 2.2f;
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 1.5, this.getZ(), 18, 0.55, 0.8, 0.55, 0.16);
		}
		if (isShielded()) {
			amount *= 0.6f;
			level.sendParticles(VIOLET_DUST, this.getX(), this.getY() + 1.4, this.getZ(), 10, 0.7, 0.7, 0.7, 0.08);
			maybeSendNodeHint(level);
		}
		return super.hurtServer(level, source, amount);
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel sl) || !this.isAlive()) {
			return;
		}

		this.bossEvent.setProgress(Mth.clamp(this.getHealth() / this.getMaxHealth(), 0.0f, 1.0f));

		int pulse = getEmpPulse();
		if (pulse > 0) this.entityData.set(DATA_EMP_PULSE, pulse - 1);

		if (this.isInWaterOrRain() && this.tickCount % 25 == 0) {
			sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.getX(), this.getY() + 1.2, this.getZ(), 10, 0.45, 0.6, 0.45, 0.12);
			this.hurtServer(sl, sl.damageSources().drown(), 2.0f);
		}

		if (this.scanCd <= 0) {
			this.scanCd = 20;
			scanAmethystNodes(sl);
		} else {
			this.scanCd--;
		}

		// Render pulsing violet-cyan data tethers from linked amethyst server nodes!
		if (!this.linkedNodes.isEmpty() && this.tickCount % 8 == 0) {
			Vec3 body = this.position().add(0.0, 1.6, 0.0);
			for (BlockPos node : this.linkedNodes) {
				drawArc(sl, Vec3.atCenterOf(node), body, 0.12, 8);
			}
		}

		if (this.hijackCd > 0) {
			this.hijackCd--;
		} else {
			this.hijackCd = HIJACK_INTERVAL;
			triggerCyberHijackEmp(sl);
		}
	}

	private void scanAmethystNodes(ServerLevel sl) {
		this.linkedNodes.clear();
		BlockPos origin = this.blockPosition();
		int r = (int) NODE_RADIUS;
		int rSq = r * r;
		List<BlockPos> clusters = new ArrayList<>();

		for (int dx = -r; dx <= r; dx += 1) {
			for (int dz = -r; dz <= r; dz += 1) {
				if (dx * dx + dz * dz > rSq) continue;
				for (int dy = -6; dy <= 10; dy += 1) {
					BlockPos p = origin.offset(dx, dy, dz);
					if (!sl.isLoaded(p)) continue;
					if (!sl.getBlockState(p).is(Blocks.AMETHYST_BLOCK)) continue;
					// Group adjacent amethyst pillar blocks into distinct server nodes
					boolean sameCluster = false;
					for (BlockPos c : clusters) {
						if (c.distSqr(p) <= 12.0) {
							sameCluster = true;
							break;
						}
					}
					if (!sameCluster) {
						clusters.add(p.immutable());
						if (clusters.size() >= 3) break;
					}
				}
				if (clusters.size() >= 3) break;
			}
			if (clusters.size() >= 3) break;
		}

		this.linkedNodes.addAll(clusters);
		boolean nowShielded = !clusters.isEmpty();
		boolean wasShielded = isShielded();
		this.entityData.set(DATA_SHIELDED, nowShielded);
		this.entityData.set(DATA_NODE_COUNT, clusters.size());

		if (wasShielded && !nowShielded) {
			sl.playSound(null, this.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 2.0f, 0.72f);
			sl.playSound(null, this.blockPosition(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.HOSTILE, 2.0f, 0.65f);
			sl.sendParticles(CYAN_DUST, this.getX(), this.getY() + 1.5, this.getZ(), 42, 1.4, 1.2, 1.4, 0.2);
			for (ServerPlayer sp : sl.players()) {
				if (sp.distanceToSqr(this) <= 48.0 * 48.0) {
					sp.sendSystemMessage(Component.literal("§b§l[Мега-Скорн] §fКибер-щит СНЯТ! Все аметистовые узлы разрушены!"));
				}
			}
		} else if (nowShielded && !this.hintSent && this.getTarget() instanceof Player) {
			maybeSendNodeHint(sl);
		}
	}

	private void maybeSendNodeHint(ServerLevel sl) {
		if (this.hintSent) return;
		this.hintSent = true;
		for (ServerPlayer sp : sl.players()) {
			if (sp.distanceToSqr(this) <= 48.0 * 48.0) {
				sp.sendSystemMessage(Component.literal("§d[Мега-Скорн] §7Разбей 3 аметистовых узла, чтобы снять кибер-щит!"));
			}
		}
	}

	private void triggerCyberHijackEmp(ServerLevel sl) {
		this.entityData.set(DATA_EMP_PULSE, 22);
		int hijacked = SymbioteHiveManager.hijackNearbyTech(sl, this, 26.0);

		Vec3 center = this.position().add(0.0, 1.55, 0.0);
		sl.playSound(null, this.blockPosition(), ModSounds.SYMBIOTE_BOSS_ROAR, SoundSource.HOSTILE, 2.2f, 1.15f);
		sl.playSound(null, this.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 1.9f, 1.38f);
		sl.playSound(null, this.blockPosition(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.HOSTILE, 1.6f, 1.25f);
		sl.sendParticles(VIOLET_DUST, center.x, center.y, center.z, 36, 1.8, 1.0, 1.8, 0.2);
		sl.sendParticles(CYAN_DUST, center.x, center.y, center.z, 28, 1.5, 0.8, 1.5, 0.18);

		for (int i = 0; i < 20; i++) {
			double a = (Math.PI * 2.0 * i) / 20.0;
			sl.sendParticles(i % 2 == 0 ? VIOLET_DUST : CYAN_DUST,
					center.x + Math.cos(a) * 6.5, center.y - 0.5, center.z + Math.sin(a) * 6.5,
					2, 0.15, 0.15, 0.15, 0.04);
		}

		// Blast violet-cyan EMP lightning arcs to nearby foes within 16 blocks!
		double empRadius = 16.0;
		for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(empRadius), LivingEntity::isAlive)) {
			if (hit == this) continue;
			if (hit instanceof SymbioteEntity s && s.getVariant() == SymbioteSpecies.VAR_SCORN) continue;
			if (SymbioteHostManager.getHostVariant(hit) == SymbioteSpecies.VAR_SCORN) continue;
			if (hit instanceof Player p && (p.isCreative() || p.isSpectator())) continue;
			if (!(hit instanceof Player) && hit != this.getTarget()) continue;
			if (hit.distanceTo(this) > empRadius) continue;

			drawArc(sl, center, hit.getBoundingBox().getCenter(), 0.24, 18);
			hit.hurtServer(sl, sl.damageSources().lightningBolt(), 14.0f);
			hit.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 1));
			sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, hit.getX(), hit.getY() + 1.0, hit.getZ(), 14, 0.4, 0.5, 0.4, 0.14);
		}

		if (hijacked > 0) {
			for (ServerPlayer sp : sl.players()) {
				if (sp.distanceToSqr(this) <= 40.0 * 40.0) {
					sp.sendOverlayMessage(Component.literal("§d§l[МЕГА-СКОРН] §bПерехвачено устройств: " + hijacked + "!"));
				}
			}
		}
	}

	private static void drawArc(ServerLevel sl, Vec3 a, Vec3 b, double jitter, int maxSteps) {
		double dist = a.distanceTo(b);
		int steps = Math.max(5, Math.min(maxSteps, (int) (dist * 1.4)));
		for (int i = 0; i <= steps; i++) {
			double t = i / (double) steps;
			Vec3 pt = a.lerp(b, t);
			double jx = (sl.getRandom().nextDouble() - 0.5) * jitter;
			double jy = (sl.getRandom().nextDouble() - 0.5) * jitter;
			double jz = (sl.getRandom().nextDouble() - 0.5) * jitter;
			sl.sendParticles((i & 1) == 0 ? VIOLET_DUST : CYAN_DUST, pt.x + jx, pt.y + jy, pt.z + jz, 1, 0.02, 0.02, 0.02, 0.0);
		}
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean ok = super.doHurtTarget(level, target);
		if (ok && target instanceof LivingEntity le) {
			le.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 0));
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, le.getX(), le.getY() + 1.0, le.getZ(), 10, 0.35, 0.4, 0.35, 0.1);
		}
		return ok;
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		this.bossEvent.removeAllPlayers();
		if (this.level() instanceof ServerLevel sl) {
			sl.playSound(null, this.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 2.2f, 0.65f);
			sl.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.8f, 0.85f);
			sl.sendParticles(VIOLET_DUST, this.getX(), this.getY() + 1.5, this.getZ(), 56, 1.5, 1.2, 1.5, 0.25);
			sl.sendParticles(CYAN_DUST, this.getX(), this.getY() + 1.5, this.getZ(), 42, 1.2, 1.0, 1.2, 0.22);
			this.spawnAtLocation(sl, new ItemStack(ModItems.CYBER_CORE, 2));
			this.spawnAtLocation(sl, new ItemStack(ModItems.SPORE_SCORN, 1));
			this.spawnAtLocation(sl, new ItemStack(Items.REDSTONE_BLOCK, 2));
			this.spawnAtLocation(sl, new ItemStack(Items.IRON_BLOCK, 2));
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
		output.putBoolean("HintSent", this.hintSent);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.hintSent = input.getBooleanOr("HintSent", false);
	}
}
