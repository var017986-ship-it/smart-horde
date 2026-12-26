package com.smarthorde.entity;

import com.smarthorde.entity.meme.BuffVillagerEntity;
import com.smarthorde.entity.meme.SpartanVillagerEntity;
import com.smarthorde.entity.meme.VillageGuardEntity;
import com.smarthorde.entity.projectile.GrenadeProjectileEntity;
import com.smarthorde.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/**
 * Modular Combat & Utility Drone supporting 6 distinct variants:
 *   0 = BULLET   (turret_drone_item)   — rapid 3-round golden tracer bursts (5.5 dmg)
 *   1 = LASER    (laser_drone_item)    — continuous burning ruby laser beam (3.5 dmg/5t + fire)
 *   2 = GRENADE  (grenade_drone_item)  — lobs mini-grenades every 2.1s for AoE blasts
 *   3 = BUZZSAW  (saw_drone_item)      — rushes into melee range & shreds with spinning saw (4.5 dmg/5t!)
 *   4 = HEALER   (healer_drone_item)   — flies up to 50 blocks to heal owner & teammates + cleanse & trauma shield!
 *   5 = MINER    (miner_drone_item)    — flies up to 50 blocks from owner, laser-mines ores/logs/blocks & delivers loot straight to owner!
 */
public class TurretDroneEntity extends PathfinderMob {
	private static final EntityDataAccessor<Integer> DATA_MODE =
			SynchedEntityData.defineId(TurretDroneEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_DRONE_TYPE =
			SynchedEntityData.defineId(TurretDroneEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_FIRING =
			SynchedEntityData.defineId(TurretDroneEntity.class, EntityDataSerializers.BOOLEAN);

	public static final int TYPE_BULLET = 0;
	public static final int TYPE_LASER = 1;
	public static final int TYPE_GRENADE = 2;
	public static final int TYPE_SAW = 3;
	public static final int TYPE_HEALER = 4;
	public static final int TYPE_MINER = 5;

	public static final int MODE_GUARD = 0;
	public static final int MODE_ATTACK_ALL = 1;
	public static final int MODE_HOLD = 2;

	private static final double UTILITY_RANGE = 50.0;
	private static final DustParticleOptions RED_LASER = new DustParticleOptions(0xFFFF1820, 1.15f);
	private static final DustParticleOptions HEAL_BEAM = new DustParticleOptions(0xFF28FF78, 1.25f);
	private static final DustParticleOptions MINE_BEAM = new DustParticleOptions(0xFFFFB020, 1.25f);

	private UUID ownerId;
	private int burstRemaining = 0;
	private int actionCd = 0;
	private int burstCd = 0;
	private int emergencyHealCd = 0;
	private UUID currentTargetId = null;

	// Miner Drone state
	private BlockPos mineTarget = null;
	private int mineProgress = 0;
	private int scanCd = 0;
	private int stuckTicks = 0;

	public TurretDroneEntity(EntityType<? extends TurretDroneEntity> type, Level level) {
		super(type, level);
		this.setNoGravity(true);
		this.noPhysics = false;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 40.0)
				.add(Attributes.ARMOR, 8.0)
				.add(Attributes.MOVEMENT_SPEED, 0.35)
				.add(Attributes.KNOCKBACK_RESISTANCE, 0.85)
				.add(Attributes.FOLLOW_RANGE, 50.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_MODE, MODE_GUARD);
		builder.define(DATA_DRONE_TYPE, TYPE_BULLET);
		builder.define(DATA_FIRING, false);
	}

	public void setOwner(Player owner) { this.ownerId = owner.getUUID(); }
	public UUID getOwnerId() { return this.ownerId; }
	public int getMode() { return this.entityData.get(DATA_MODE); }
	public void setMode(int mode) { this.entityData.set(DATA_MODE, Mth.clamp(mode, 0, 2)); }
	public int getDroneType() { return this.entityData.get(DATA_DRONE_TYPE); }
	public void setDroneType(int type) { this.entityData.set(DATA_DRONE_TYPE, Mth.clamp(type, 0, 5)); }
	public boolean isFiring() { return this.entityData.get(DATA_FIRING); }

	@Override
	public boolean causeFallDamage(double fallDistance, float damageMultiplier, DamageSource source) {
		return false;
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (this.level() instanceof ServerLevel sl && this.ownerId != null) {
			com.smarthorde.system.DroneSlotManager.onDroneDestroyed(sl, this.ownerId);
		}
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (this.level() instanceof ServerLevel sl && (this.ownerId == null || this.ownerId.equals(player.getUUID()))) {
			if (this.ownerId == null) this.ownerId = player.getUUID();
			int next = (getMode() + 1) % 3;
			this.entityData.set(DATA_MODE, next);
			this.mineTarget = null;
			this.mineProgress = 0;
			com.smarthorde.system.DroneSlotManager.updateMode(sl, this.ownerId, next);
			int dtype = getDroneType();
			String label;
			if (dtype == TYPE_HEALER) {
				label = switch (next) {
					case MODE_ATTACK_ALL -> "§aТОЛЬКО ХОЗЯИН (усиленный хил)";
					case MODE_HOLD -> "§eМЕД-СТАНЦИЯ (на месте)";
					default -> "§aХИЛ ХОЗЯИНА И ДРУЗЕЙ (до 50 бл.)";
				};
			} else if (dtype == TYPE_MINER) {
				label = switch (next) {
					case MODE_ATTACK_ALL -> "§6БУР: ВСЕ БЛОКИ И РУДЫ (до 50 бл.)";
					case MODE_HOLD -> "§eСБОРЩИК ЛУТА (не ломает блоки)";
					default -> "§aДОБЫЧА РУД И ДЕРЕВА (до 50 бл.)";
				};
			} else {
				label = switch (next) {
					case MODE_ATTACK_ALL -> "§cАТАКА ВСЕХ";
					case MODE_HOLD -> "§eСТОП (турель)";
					default -> "§aОХРАНА";
				};
			}
			player.sendOverlayMessage(Component.literal("§b[Дрон] §fРежим: " + label));
			sl.playSound(null, this.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 1.0f, 1.35f);
			return InteractionResult.SUCCESS;
		}
		return super.mobInteract(player, hand);
	}

	@Override
	public void tick() {
		super.tick();
		this.setNoGravity(true);
		this.fallDistance = 0.0f;
		if (!(this.level() instanceof ServerLevel level) || !this.isAlive()) {
			return;
		}
		if (this.actionCd > 0) this.actionCd--;
		if (this.burstCd > 0) this.burstCd--;
		if (this.emergencyHealCd > 0) this.emergencyHealCd--;
		if (this.scanCd > 0) this.scanCd--;

		ServerPlayer owner = this.ownerId != null ? level.getServer().getPlayerList().getPlayer(this.ownerId) : null;
		int mode = getMode();
		int dtype = getDroneType();

		// Dedicated AI loops for Healer Drone (4) and Miner Drone (5) — up to 50-block working radius!
		if (dtype == TYPE_HEALER) {
			tickHealerDrone(level, owner, mode);
			return;
		}
		if (dtype == TYPE_MINER) {
			tickMinerDrone(level, owner, mode);
			return;
		}

		// Acquire best visible target inside 22 blocks
		LivingEntity target = this.currentTargetId != null && level.getEntity(this.currentTargetId) instanceof LivingEntity le && isValidTarget(le, owner, mode)
				? le
				: findTarget(level, owner, mode);

		// Movement: Saw Drone rockets straight onto target! Others orbit owner shoulder cleanly!
		if (dtype == TYPE_SAW && target != null && mode != MODE_HOLD) {
			Vec3 desired = target.getBoundingBox().getCenter().add(0.0, 0.2, 0.0);
			Vec3 delta = desired.subtract(this.position());
			double dist = delta.length();
			this.setDeltaMovement(dist > 0.35 ? delta.normalize().scale(Math.min(0.62, dist * 0.45)) : Vec3.ZERO);
		} else if (mode != MODE_HOLD && owner != null && owner.level() == level) {
			double dist = this.distanceTo(owner);
			if (dist > 34.0) {
				this.teleportTo(owner.getX(), owner.getY() + 2.2, owner.getZ());
			} else {
				orbitOwnerShoulder(owner);
			}
		} else {
			this.setDeltaMovement(0.0, Mth.sin(this.tickCount * 0.12f) * 0.02, 0.0);
		}

		if (target == null) {
			this.currentTargetId = null;
			this.burstRemaining = 0;
			this.entityData.set(DATA_FIRING, false);
			return;
		}

		this.currentTargetId = target.getUUID();
		facePoint(target.getEyePosition());

		DamageSource src = owner != null ? level.damageSources().playerAttack(owner) : level.damageSources().mobAttack(this);

		switch (dtype) {
			case TYPE_LASER -> {
				this.entityData.set(DATA_FIRING, true);
				if (this.actionCd <= 0) {
					this.actionCd = 5;
					fireLaser(level, src, target);
				}
			}
			case TYPE_GRENADE -> {
				if (this.burstCd <= 0 && this.hasLineOfSight(target)) {
					this.burstCd = 42; // ~2.1s
					this.entityData.set(DATA_FIRING, true);
					fireMiniGrenade(level, owner, target);
				} else if (this.burstCd < 34) {
					this.entityData.set(DATA_FIRING, false);
				}
			}
			case TYPE_SAW -> {
				this.entityData.set(DATA_FIRING, true);
				if (this.distanceTo(target) <= 2.4 && this.actionCd <= 0) {
					this.actionCd = 5; // 18 DPS shredding buzzsaw!
					target.hurtServer(level, src, 4.5f);
					level.playSound(null, this.blockPosition(), SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.9f, 1.45f);
					level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + 1.0, target.getZ(), 6, 0.25, 0.25, 0.25, 0.14);
					level.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY() + 1.0, target.getZ(), 5, 0.25, 0.25, 0.25, 0.12);
				}
			}
			default -> {
				if (this.burstRemaining <= 0 && this.burstCd <= 0) {
					this.burstRemaining = 3;
					this.burstCd = 22;
					this.entityData.set(DATA_FIRING, true);
					target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 45, 0, false, false, false));
				}
				if (this.burstRemaining > 0 && this.actionCd <= 0) {
					this.actionCd = 3;
					this.burstRemaining--;
					fireBullet(level, src, target);
					if (this.burstRemaining == 0) this.entityData.set(DATA_FIRING, false);
				}
			}
		}
	}

	private void orbitOwnerShoulder(ServerPlayer owner) {
		Vec3 right = Vec3.directionFromRotation(0.0f, owner.getYRot() + 90.0f);
		double bob = Mth.sin(this.tickCount * 0.14f) * 0.16;
		Vec3 desired = owner.position().add(right.scale(1.55)).add(0.0, 2.15 + bob, 0.0);
		Vec3 delta = desired.subtract(this.position());
		double speed = delta.length() > 4.0 ? 0.36 : 0.22;
		this.setDeltaMovement(delta.scale(speed));
	}

	private void facePoint(Vec3 point) {
		Vec3 to = point.subtract(this.getEyePosition());
		double horiz = Math.max(0.001, Math.hypot(to.x, to.z));
		float yaw = (float) (-Math.atan2(to.x, to.z) * (180.0 / Math.PI));
		float pitch = (float) (-Math.atan2(to.y, horiz) * (180.0 / Math.PI));
		this.setYRot(yaw);
		this.yHeadRot = yaw;
		this.yBodyRot = yaw;
		this.setXRot(pitch);
	}

	// =========================================================================
	// TYPE 4: HEALER DRONE (Дрон-Хильщик — до 50 блоков от хозяина)
	// =========================================================================
	private void tickHealerDrone(ServerLevel level, ServerPlayer owner, int mode) {
		if (owner != null && owner.level() == level && mode != MODE_HOLD && this.distanceTo(owner) > 58.0) {
			this.teleportTo(owner.getX(), owner.getY() + 2.2, owner.getZ());
		}

		// Pick best injured patient: owner first, then any injured teammate within 50 blocks of owner!
		Player patient = null;
		if (owner != null && owner.isAlive() && owner.level() == level && !owner.isSpectator()
				&& (owner.getHealth() < owner.getMaxHealth() - 0.1f || owner.isOnFire()
				|| owner.hasEffect(MobEffects.POISON) || owner.hasEffect(MobEffects.WITHER))) {
			if (mode != MODE_HOLD || this.distanceTo(owner) <= 15.0) {
				patient = owner;
			}
		}
		if (patient == null && mode != MODE_ATTACK_ALL) {
			double bestMissing = 0.0;
			Vec3 anchor = (owner != null && owner.level() == level) ? owner.position() : this.position();
			double maxDist = (mode == MODE_HOLD) ? 15.0 : UTILITY_RANGE;
			for (ServerPlayer sp : level.players()) {
				if (!sp.isAlive() || sp.isSpectator()) continue;
				if (sp.position().distanceTo(anchor) > maxDist) continue;
				double missing = sp.getMaxHealth() - sp.getHealth();
				if (missing > bestMissing || (missing > 0.05 && patient == null)) {
					bestMissing = missing;
					patient = sp;
				}
			}
		}

		if (patient != null) {
			facePoint(patient.getEyePosition());
			if (mode != MODE_HOLD) {
				double bob = Mth.sin(this.tickCount * 0.16f) * 0.2;
				Vec3 desired = patient.position().add(0.0, 2.5 + bob, 0.0);
				Vec3 delta = desired.subtract(this.position());
				double dist = delta.length();
				if (dist > 2.6) {
					this.setDeltaMovement(delta.normalize().scale(Math.min(0.58, dist * 0.28)));
				} else {
					this.setDeltaMovement(delta.scale(0.18));
				}
			} else {
				this.setDeltaMovement(0.0, Mth.sin(this.tickCount * 0.12f) * 0.02, 0.0);
			}

			if (this.distanceTo(patient) <= 14.5) {
				this.entityData.set(DATA_FIRING, true);
				if (this.tickCount % 4 == 0) {
					drawParticleBeam(level, this.position().add(0.0, 0.35, 0.0), patient.getBoundingBox().getCenter(), HEAL_BEAM, 0.55);
				}
				// Emergency Trauma Shield when patient drops below 4 hearts!
				if (patient.getHealth() <= 8.0f && this.emergencyHealCd <= 0) {
					this.emergencyHealCd = 240; // 12s cd
					patient.heal(6.0f);
					patient.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 160, 0, false, true, true));
					patient.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 80, 0, false, true, true));
					patient.removeEffect(MobEffects.POISON);
					patient.removeEffect(MobEffects.WITHER);
					patient.clearFire();
					level.playSound(null, patient.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.7f, 1.55f);
					level.sendParticles(ParticleTypes.HEART, patient.getX(), patient.getY() + 1.3, patient.getZ(), 10, 0.5, 0.5, 0.5, 0.05);
				} else if (this.actionCd <= 0) {
					this.actionCd = (mode == MODE_ATTACK_ALL) ? 20 : 28; // 1.0s..1.4s
					float healAmt = (patient == owner && mode == MODE_ATTACK_ALL) ? 3.5f : 2.5f;
					patient.heal(healAmt);
					patient.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 65, 0, false, false, true));
					if (patient.isOnFire()) patient.clearFire();
					if (patient.hasEffect(MobEffects.POISON)) patient.removeEffect(MobEffects.POISON);
					if (patient.hasEffect(MobEffects.WITHER)) patient.removeEffect(MobEffects.WITHER);
					level.playSound(null, patient.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.65f, 1.45f);
					level.sendParticles(ParticleTypes.HEART, patient.getX(), patient.getY() + 1.4, patient.getZ(), 4, 0.35, 0.3, 0.35, 0.04);
					level.sendParticles(ParticleTypes.HAPPY_VILLAGER, patient.getX(), patient.getY() + 1.0, patient.getZ(), 6, 0.4, 0.4, 0.4, 0.04);
				}
			} else {
				this.entityData.set(DATA_FIRING, false);
			}
		} else {
			this.entityData.set(DATA_FIRING, false);
			if (mode != MODE_HOLD && owner != null && owner.level() == level) {
				orbitOwnerShoulder(owner);
			} else {
				this.setDeltaMovement(0.0, Mth.sin(this.tickCount * 0.12f) * 0.02, 0.0);
			}
			if (this.tickCount % 30 == 0) {
				level.sendParticles(ParticleTypes.HAPPY_VILLAGER, this.getX(), this.getY() + 0.5, this.getZ(), 2, 0.25, 0.2, 0.25, 0.02);
			}
		}
	}

	// =========================================================================
	// TYPE 5: MINER DRONE (Дрон-Добыватель — летает и ломает блоки до 50 бл.)
	// =========================================================================
	private void tickMinerDrone(ServerLevel level, ServerPlayer owner, int mode) {
		if (owner == null || !owner.isAlive() || owner.level() != level) {
			this.entityData.set(DATA_FIRING, false);
			this.setDeltaMovement(0.0, Mth.sin(this.tickCount * 0.12f) * 0.02, 0.0);
			return;
		}
		if (this.distanceTo(owner) > 58.0) {
			this.mineTarget = null;
			this.mineProgress = 0;
			this.teleportTo(owner.getX(), owner.getY() + 2.2, owner.getZ());
		}

		// Auto-vacuum any dropped items within 8 blocks of the drone & deliver straight to owner!
		if (this.tickCount % 8 == 0) {
			vacuumLootNear(level, owner, this.position(), mode == MODE_HOLD ? 14.0 : 7.5);
		}

		// Mode HOLD: Collector-only mode — flies to dropped items up to 50 blocks or orbits owner!
		if (mode == MODE_HOLD) {
			this.mineTarget = null;
			this.entityData.set(DATA_FIRING, false);
			ItemEntity drop = findNearestItemDrop(level, owner);
			if (drop != null) {
				Vec3 delta = drop.position().add(0.0, 0.6, 0.0).subtract(this.position());
				facePoint(drop.position());
				this.setDeltaMovement(delta.length() > 0.4 ? delta.normalize().scale(0.55) : Vec3.ZERO);
				if (this.distanceTo(drop) <= 3.0) {
					deliverItemToOwner(level, owner, drop.getItem().copy());
					drop.discard();
				}
			} else {
				orbitOwnerShoulder(owner);
			}
			return;
		}

		// Validate current mine target (must still be valid & within 50 blocks of owner!)
		boolean mineAll = (mode == MODE_ATTACK_ALL);
		if (this.mineTarget != null) {
			double ownerDistSq = owner.position().distanceToSqr(this.mineTarget.getX() + 0.5, this.mineTarget.getY() + 0.5, this.mineTarget.getZ() + 0.5);
			BlockState st = level.getBlockState(this.mineTarget);
			if (ownerDistSq > UTILITY_RANGE * UTILITY_RANGE || !isMineableTarget(level, this.mineTarget, st, mineAll)) {
				this.mineTarget = null;
				this.mineProgress = 0;
				this.stuckTicks = 0;
			}
		}

		// Find next block to mine up to 50 blocks from owner!
		if (this.mineTarget == null && this.scanCd <= 0) {
			this.scanCd = 14;
			this.mineTarget = findBestMineBlock(level, owner, mineAll);
			this.mineProgress = 0;
			this.stuckTicks = 0;
		}

		if (this.mineTarget == null) {
			this.entityData.set(DATA_FIRING, false);
			orbitOwnerShoulder(owner);
			return;
		}

		Vec3 blockCenter = Vec3.atCenterOf(this.mineTarget);
		facePoint(blockCenter);
		double distToBlock = this.position().distanceTo(blockCenter);

		// Fly swiftly toward the block (or hover right next to it while laser-drilling!)
		if (distToBlock > 4.2) {
			Vec3 desired = blockCenter.add(0.0, 1.2, 0.0);
			Vec3 delta = desired.subtract(this.position());
			// Slight phase-assist when traversing narrow caves so the drone never gets permanently trapped behind 1 corner
			this.noPhysics = (this.stuckTicks > 24);
			this.setDeltaMovement(delta.normalize().scale(0.56));
			this.stuckTicks++;
			this.entityData.set(DATA_FIRING, false);
			if (this.stuckTicks > 90) {
				// Give up unreachable block & pick a fresh one!
				this.noPhysics = false;
				this.mineTarget = null;
				this.stuckTicks = 0;
			}
		} else {
			this.noPhysics = false;
			this.stuckTicks = 0;
			this.setDeltaMovement(0.0, Mth.sin(this.tickCount * 0.22f) * 0.03, 0.0);
			this.entityData.set(DATA_FIRING, true);
			this.mineProgress++;

			if (this.tickCount % 3 == 0) {
				drawParticleBeam(level, this.position().add(0.0, 0.35, 0.0), blockCenter, MINE_BEAM, 0.45);
				level.sendParticles(ParticleTypes.ELECTRIC_SPARK, blockCenter.x, blockCenter.y, blockCenter.z, 3, 0.3, 0.3, 0.3, 0.08);
			}
			if (this.mineProgress % 6 == 0) {
				level.playSound(null, this.mineTarget, SoundEvents.STONE_HIT, SoundSource.PLAYERS, 0.65f, 1.35f);
			}

			BlockState st = level.getBlockState(this.mineTarget);
			int needed = getMineTicksNeeded(st);
			if (this.mineProgress >= needed) {
				List<ItemStack> drops = Block.getDrops(st, level, this.mineTarget, level.getBlockEntity(this.mineTarget), owner, new ItemStack(Items.NETHERITE_PICKAXE));
				level.destroyBlock(this.mineTarget, false);
				level.sendParticles(ParticleTypes.CRIT, blockCenter.x, blockCenter.y, blockCenter.z, 8, 0.35, 0.35, 0.35, 0.12);
				level.playSound(null, this.mineTarget, SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 0.65f, 1.15f);
				for (ItemStack drop : drops) {
					if (!drop.isEmpty()) {
						deliverItemToOwner(level, owner, drop);
					}
				}
				// Also chain immediately to adjacent ore/log in the same vein!
				BlockPos nextVein = findAdjacentVein(level, this.mineTarget, owner, mineAll);
				this.mineTarget = nextVein;
				this.mineProgress = 0;
				this.scanCd = nextVein == null ? 6 : 0;
			}
		}
	}

	private void deliverItemToOwner(ServerLevel level, ServerPlayer owner, ItemStack stack) {
		if (stack.isEmpty()) return;
		if (!owner.getInventory().add(stack)) {
			owner.spawnAtLocation(level, stack);
		}
		if (this.tickCount % 6 == 0) {
			level.playSound(null, owner.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.35f, 1.45f);
		}
	}

	private void vacuumLootNear(ServerLevel level, ServerPlayer owner, Vec3 center, double radius) {
		for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, AABB.ofSize(center, radius * 2.0, radius * 2.0, radius * 2.0),
				e -> e.isAlive() && !e.hasPickUpDelay() && !e.getItem().isEmpty())) {
			deliverItemToOwner(level, owner, item.getItem().copy());
			level.sendParticles(ParticleTypes.END_ROD, item.getX(), item.getY() + 0.3, item.getZ(), 2, 0.1, 0.1, 0.1, 0.02);
			item.discard();
		}
	}

	private ItemEntity findNearestItemDrop(ServerLevel level, ServerPlayer owner) {
		ItemEntity best = null;
		double bestD = Double.MAX_VALUE;
		for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, owner.getBoundingBox().inflate(UTILITY_RANGE, 24.0, UTILITY_RANGE),
				e -> e.isAlive() && !e.getItem().isEmpty())) {
			double d = this.distanceToSqr(item);
			if (d < bestD) { bestD = d; best = item; }
		}
		return best;
	}

	private boolean isMineableTarget(ServerLevel level, BlockPos pos, BlockState st, boolean mineAll) {
		if (st.isAir() || !st.getFluidState().isEmpty()) return false;
		float hard = st.getDestroySpeed(level, pos);
		if (hard < 0.0f || hard > 35.0f) return false; // Never touch bedrock, portals, obsidian
		if (level.getBlockEntity(pos) != null) return false; // Never break chests, furnaces, spawners, beds, beacons!
		if (st.is(BlockTags.BEDS) || st.is(BlockTags.DOORS) || st.is(BlockTags.FENCE_GATES) || st.is(Blocks.OBSIDIAN)
				|| st.is(Blocks.CRYING_OBSIDIAN) || st.is(Blocks.STONE_BRICKS) || st.is(Blocks.MOSSY_STONE_BRICKS)
				|| st.is(Blocks.DEEPSLATE_BRICKS) || st.is(Blocks.BELL) || st.is(Blocks.CRAFTING_TABLE)) {
			return false;
		}
		if (getBlockPriority(st) > 0) return true;
		if (!mineAll) return false;
		return st.is(BlockTags.BASE_STONE_OVERWORLD) || st.is(BlockTags.BASE_STONE_NETHER)
				|| st.is(BlockTags.DIRT) || st.is(BlockTags.SAND) || st.is(Blocks.GRAVEL)
				|| st.is(Blocks.CLAY) || st.is(Blocks.SANDSTONE) || st.is(Blocks.NETHERRACK)
				|| st.is(Blocks.BLACKSTONE) || st.is(Blocks.BASALT) || st.is(Blocks.SOUL_SAND)
				|| st.is(Blocks.SOUL_SOIL) || st.is(Blocks.END_STONE);
	}

	private int getBlockPriority(BlockState st) {
		if (st.is(Blocks.ANCIENT_DEBRIS)
				|| st.is(Blocks.DIAMOND_ORE) || st.is(Blocks.DEEPSLATE_DIAMOND_ORE)
				|| st.is(Blocks.EMERALD_ORE) || st.is(Blocks.DEEPSLATE_EMERALD_ORE)) return 100;
		if (st.is(Blocks.GOLD_ORE) || st.is(Blocks.DEEPSLATE_GOLD_ORE) || st.is(Blocks.NETHER_GOLD_ORE)
				|| st.is(Blocks.LAPIS_ORE) || st.is(Blocks.DEEPSLATE_LAPIS_ORE)
				|| st.is(Blocks.REDSTONE_ORE) || st.is(Blocks.DEEPSLATE_REDSTONE_ORE)) return 80;
		if (st.is(Blocks.IRON_ORE) || st.is(Blocks.DEEPSLATE_IRON_ORE)
				|| st.is(Blocks.NETHER_QUARTZ_ORE) || st.is(Blocks.AMETHYST_CLUSTER)) return 65;
		if (st.is(Blocks.COAL_ORE) || st.is(Blocks.DEEPSLATE_COAL_ORE)
				|| st.is(Blocks.COPPER_ORE) || st.is(Blocks.DEEPSLATE_COPPER_ORE)
				|| st.is(Blocks.GLOWSTONE)) return 45;
		if (st.is(BlockTags.LOGS)) return 30;
		return 0;
	}

	private int getMineTicksNeeded(BlockState st) {
		int p = getBlockPriority(st);
		if (p >= 100) return 18;
		if (p >= 65) return 13;
		return 9;
	}

	private BlockPos findAdjacentVein(ServerLevel level, BlockPos origin, ServerPlayer owner, boolean mineAll) {
		BlockPos best = null;
		int bestP = -1;
		for (int dx = -2; dx <= 2; dx++) {
			for (int dy = -2; dy <= 2; dy++) {
				for (int dz = -2; dz <= 2; dz++) {
					if (dx == 0 && dy == 0 && dz == 0) continue;
					BlockPos p = origin.offset(dx, dy, dz);
					if (owner.position().distanceToSqr(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5) > UTILITY_RANGE * UTILITY_RANGE) continue;
					BlockState st = level.getBlockState(p);
					int pr = getBlockPriority(st);
					if (pr > bestP && isMineableTarget(level, p, st, mineAll)) {
						bestP = pr;
						best = p;
					}
				}
			}
		}
		return best;
	}

	private BlockPos findBestMineBlock(ServerLevel level, ServerPlayer owner, boolean mineAll) {
		BlockPos best = null;
		double bestScore = -1.0;
		BlockPos center = this.blockPosition();
		// 1. Fast local scan around drone (radius 9, dy -4..+6)
		for (int dx = -9; dx <= 9; dx += 2) {
			for (int dy = -4; dy <= 6; dy += 2) {
				for (int dz = -9; dz <= 9; dz += 2) {
					BlockPos p = center.offset(dx, dy, dz);
					if (owner.position().distanceToSqr(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5) > UTILITY_RANGE * UTILITY_RANGE) continue;
					BlockState st = level.getBlockState(p);
					if (!isMineableTarget(level, p, st, mineAll)) continue;
					int pr = getBlockPriority(st);
					double score = (pr > 0 ? pr * 10.0 : 25.0) - Math.sqrt(this.distanceToSqr(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5));
					if (score > bestScore) { bestScore = score; best = p.immutable(); }
				}
			}
		}
		if (best != null && bestScore > 250.0) return best;

		// 2. Wide 50-block smart probe around owner (random-strided samples so TPS stays 20.0!)
		var rng = level.getRandom();
		BlockPos ownerPos = owner.blockPosition();
		for (int i = 0; i < 260; i++) {
			double ang = rng.nextDouble() * Math.PI * 2.0;
			double rad = 3.0 + rng.nextDouble() * (UTILITY_RANGE - 3.0);
			int rx = ownerPos.getX() + (int) Math.round(Math.cos(ang) * rad);
			int rz = ownerPos.getZ() + (int) Math.round(Math.sin(ang) * rad);
			int ry = ownerPos.getY() + rng.nextInt(25) - 10;
			BlockPos p = new BlockPos(rx, ry, rz);
			if (!level.isLoaded(p)) continue;
			BlockState st = level.getBlockState(p);
			if (!isMineableTarget(level, p, st, mineAll)) continue;
			int pr = getBlockPriority(st);
			double dist = Math.sqrt(this.distanceToSqr(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5));
			double score = (pr > 0 ? pr * 10.0 : 15.0) - dist * 1.4;
			if (score > bestScore) { bestScore = score; best = p; }
		}
		return best;
	}

	private void drawParticleBeam(ServerLevel level, Vec3 from, Vec3 to, DustParticleOptions dust, double stepSize) {
		Vec3 dir = to.subtract(from);
		double dist = dir.length();
		if (dist < 0.05) return;
		Vec3 step = dir.scale(1.0 / dist);
		for (double d = 0.35; d <= dist; d += stepSize) {
			Vec3 pt = from.add(step.scale(d));
			level.sendParticles(dust, pt.x, pt.y, pt.z, 1, 0.02, 0.02, 0.02, 0.0);
		}
	}

	private boolean isValidTarget(LivingEntity e, ServerPlayer owner, int mode) {
		if (!e.isAlive() || e == this || e instanceof TurretDroneEntity || e instanceof Player) return false;
		if (this.distanceTo(e) > 22.0) return false;
		if (e instanceof Villager || e instanceof LimbMechEntity || e instanceof AutoTurretEntity
				|| e instanceof CustomVehicleEntity || e instanceof MobileBaseEntity || e instanceof CyborgWolfEntity) return false;
		if (e instanceof BuffVillagerEntity bv && bv.isAppeased()) return false;
		if (e instanceof SpartanVillagerEntity sv && sv.isAppeased()) return false;
		if (e instanceof VillageGuardEntity vg && vg.isAppeased()) return false;
		if (mode == MODE_ATTACK_ALL) return true;
		if (e instanceof Enemy) return true;
		return owner != null && e instanceof PathfinderMob pm && pm.getTarget() == owner;
	}

	private LivingEntity findTarget(ServerLevel level, ServerPlayer owner, int mode) {
		LivingEntity best = null;
		double bestDist = 999.0;
		for (LivingEntity cand : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(22.0),
				e -> isValidTarget(e, owner, mode))) {
			double d = this.distanceToSqr(cand);
			if (d < bestDist && this.hasLineOfSight(cand)) {
				bestDist = d;
				best = cand;
			}
		}
		return best;
	}

	private void fireBullet(ServerLevel level, DamageSource src, LivingEntity target) {
		Vec3 muzzle = this.position().add(0.0, 0.38, 0.0);
		Vec3 aim = target.getBoundingBox().getCenter();
		Vec3 dir = aim.subtract(muzzle);
		double dist = dir.length();
		if (dist < 0.05) return;
		Vec3 step = dir.scale(1.0 / dist);
		for (double d = 0.6; d <= dist; d += 0.85) {
			Vec3 pt = muzzle.add(step.scale(d));
			level.sendParticles(ParticleTypes.CRIT, pt.x, pt.y, pt.z, 1, 0.02, 0.02, 0.02, 0.0);
			if (((int) (d * 2)) % 2 == 0) level.sendParticles(ParticleTypes.END_ROD, pt.x, pt.y, pt.z, 1, 0.01, 0.01, 0.01, 0.0);
		}
		level.playSound(null, this.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 0.9f, 1.85f);
		target.hurtServer(level, src, 5.5f);
		target.push(step.x * 0.28, 0.08, step.z * 0.28);
	}

	private void fireLaser(ServerLevel level, DamageSource src, LivingEntity target) {
		Vec3 muzzle = this.position().add(0.0, 0.4, 0.0);
		Vec3 aim = target.getBoundingBox().getCenter();
		drawParticleBeam(level, muzzle, aim, RED_LASER, 0.45);
		level.sendParticles(ParticleTypes.FLAME, aim.x, aim.y, aim.z, 2, 0.12, 0.12, 0.12, 0.02);
		level.playSound(null, this.blockPosition(), SoundEvents.GUARDIAN_ATTACK, SoundSource.PLAYERS, 0.45f, 1.75f);
		target.igniteForSeconds(3.0f);
		target.hurtServer(level, src, 3.5f);
	}

	private void fireMiniGrenade(ServerLevel level, ServerPlayer owner, LivingEntity target) {
		GrenadeProjectileEntity g = ModEntities.GRENADE_PROJECTILE.create(level, EntitySpawnReason.EVENT);
		if (g != null) {
			Vec3 spawn = this.position().add(0.0, 0.2, 0.0);
			g.setPos(spawn.x, spawn.y, spawn.z);
			if (owner != null) g.setOwner(owner);
			Vec3 to = target.getBoundingBox().getCenter().subtract(spawn);
			double h = Math.hypot(to.x, to.z);
			g.shoot(to.x, to.y + h * 0.16, to.z, 1.35f, 2.0f);
			level.addFreshEntity(g);
			level.playSound(null, this.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.1f, 1.35f);
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("Mode", getMode());
		output.putInt("DroneType", getDroneType());
		if (this.ownerId != null) output.putString("Owner", this.ownerId.toString());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.entityData.set(DATA_MODE, Mth.clamp(input.getIntOr("Mode", MODE_GUARD), 0, 2));
		this.entityData.set(DATA_DRONE_TYPE, Mth.clamp(input.getIntOr("DroneType", TYPE_BULLET), 0, 5));
		String o = input.getStringOr("Owner", "");
		if (!o.isEmpty()) {
			try { this.ownerId = UUID.fromString(o); } catch (Exception ignored) {}
		}
	}
}
