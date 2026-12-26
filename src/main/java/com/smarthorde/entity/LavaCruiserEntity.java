package com.smarthorde.entity;

import com.smarthorde.registry.ModItems;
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
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Armored Nether Lava Cruiser (Лавовый Крейсер):
 * - 120 HP, 100% fire & lava immune, grants rider permanent Fire Resistance while seated!
 * - Glides FAST across Lava & Water (0.78 normal / 1.22 turbo sprint) + amphibious shore crawl (Step Height 1.25)!
 * - Spiked Obsidian Ramming Prow automatically smashes Piglins, Magma Worms, Blazes & Hoglins (16 DMG + knockback)!
 * - Mounted Deck Cannon (RMB while riding): fires explosive molten artillery shells up to 52 blocks!
 * - Shift + RMB when empty picks the cruiser cleanly back up into inventory!
 */
public class LavaCruiserEntity extends PathfinderMob {
	private static final EntityDataAccessor<Integer> DATA_RECOIL =
			SynchedEntityData.defineId(LavaCruiserEntity.class, EntityDataSerializers.INT);

	private int cannonCd = 0;
	private int ramCd = 0;

	public LavaCruiserEntity(EntityType<? extends LavaCruiserEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 120.0)
				.add(Attributes.ARMOR, 16.0)
				.add(Attributes.MOVEMENT_SPEED, 0.45)
				.add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
				.add(Attributes.STEP_HEIGHT, 1.25);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_RECOIL, 0);
	}

	public int getRecoilTicks() {
		return this.entityData.get(DATA_RECOIL);
	}

	@Override
	protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
		return new Vec3(0.0, 0.72, -0.15);
	}

	@Override
	public LivingEntity getControllingPassenger() {
		return this.getFirstPassenger() instanceof Player p ? p : null;
	}

	@Override
	protected Vec3 getRiddenInput(Player player, Vec3 travelVector) {
		return new Vec3(player.xxa, 0.0, player.zza);
	}

	@Override
	protected float getRiddenSpeed(Player player) {
		return player.isSprinting() ? 1.20f : 0.76f;
	}

	private boolean isFluidAt(BlockPos pos) {
		var fs = this.level().getFluidState(pos);
		return fs.is(FluidTags.LAVA) || fs.is(FluidTags.WATER);
	}

	private double findFluidSurfaceY() {
		BlockPos bp = this.blockPosition();
		BlockPos check = null;
		if (isFluidAt(bp)) check = bp;
		else if (isFluidAt(bp.below())) check = bp.below();
		else if (isFluidAt(bp.above())) check = bp.above();
		if (check == null) return Double.NaN;
		for (int i = 0; i < 4 && isFluidAt(check.above()); i++) {
			check = check.above();
		}
		return check.getY() + 0.92;
	}

	@Override
	protected void tickRidden(Player player, Vec3 travelVector) {
		super.tickRidden(player, travelVector);
		this.fallDistance = 0.0f;
		player.fallDistance = 0.0f;
		player.clearFire();
		if (!this.level().isClientSide()) {
			player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 45, 0, false, false, false));
		}

		this.setYRot(player.getYRot());
		this.yRotO = this.getYRot();
		this.yBodyRot = this.getYRot();
		this.yHeadRot = this.getYRot();

		double surfY = findFluidSurfaceY();
		boolean onFluid = !Double.isNaN(surfY);
		this.setNoGravity(onFluid);

		Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot());
		Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);

		double forwardInput = travelVector.z;
		double strafeInput = travelVector.x;
		boolean turbo = player.isSprinting();
		double maxSpd = onFluid ? (turbo ? 1.22 : 0.78) : (turbo ? 0.52 : 0.36);

		Vec3 horiz = Vec3.ZERO;
		if (Math.abs(forwardInput) > 0.01) {
			horiz = horiz.add(fwd.scale(forwardInput * maxSpd));
		}
		if (Math.abs(strafeInput) > 0.01) {
			horiz = horiz.add(right.scale(-strafeInput * (maxSpd * 0.58)));
		}

		double vy;
		if (onFluid) {
			double desiredY = surfY + 0.06 + Mth.sin(this.tickCount * 0.16f) * 0.03;
			vy = Mth.clamp((desiredY - this.getY()) * 0.45, -0.35, 0.45);
		} else {
			vy = this.onGround() ? -0.04 : Math.max(-0.85, this.getDeltaMovement().y - 0.08);
		}

		Vec3 prev = this.getDeltaMovement();
		double smooth = onFluid ? 0.35 : 0.55;
		double vx = Mth.lerp(smooth, prev.x, horiz.x);
		double vz = Mth.lerp(smooth, prev.z, horiz.z);
		this.setDeltaMovement(vx, vy, vz);

		// Wake & thruster exhaust particles on server
		if (this.level() instanceof ServerLevel sl && horiz.horizontalDistanceSqr() > 0.04 && this.tickCount % 2 == 0) {
			Vec3 stern = this.position().subtract(fwd.scale(1.8)).add(0.0, 0.35, 0.0);
			sl.sendParticles(ParticleTypes.FLAME, stern.x, stern.y, stern.z, turbo ? 6 : 3, 0.45, 0.12, 0.45, 0.04);
			sl.sendParticles(ParticleTypes.LARGE_SMOKE, stern.x, stern.y + 0.4, stern.z, 2, 0.35, 0.15, 0.35, 0.02);
			if (onFluid) {
				sl.sendParticles(ParticleTypes.LAVA, stern.x, stern.y - 0.2, stern.z, 2, 0.65, 0.1, 0.65, 0.04);
			}
		}
	}

	@Override
	public void travel(Vec3 travelVector) {
		if (this.isVehicle() && this.getControllingPassenger() instanceof Player) {
			this.move(MoverType.SELF, this.getDeltaMovement());
			this.calculateEntityAnimation(false);
		} else {
			super.travel(travelVector);
		}
	}

	@Override
	public void tick() {
		super.tick();
		this.clearFire();
		if (this.cannonCd > 0) this.cannonCd--;
		if (this.ramCd > 0) this.ramCd--;

		if (this.level() instanceof ServerLevel sl) {
			int r = getRecoilTicks();
			if (r > 0) this.entityData.set(DATA_RECOIL, r - 1);

			// Buoyancy even when parked empty in lava or water!
			if (!this.isVehicle()) {
				double surfY = findFluidSurfaceY();
				if (!Double.isNaN(surfY)) {
					this.setNoGravity(true);
					double desiredY = surfY + 0.06 + Mth.sin(this.tickCount * 0.12f) * 0.03;
					double vy = Mth.clamp((desiredY - this.getY()) * 0.35, -0.25, 0.35);
					Vec3 v = this.getDeltaMovement();
					this.setDeltaMovement(v.x * 0.85, vy, v.z * 0.85);
				} else {
					this.setNoGravity(false);
				}
			} else if (this.getControllingPassenger() instanceof ServerPlayer pilot) {
				// Spiked Obsidian Ramming Prow — automatically smashes hostile mobs in front!
				double spdSq = this.getDeltaMovement().horizontalDistanceSqr();
				if (spdSq > 0.06 && this.ramCd <= 0) {
					Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot());
					Vec3 prow = this.position().add(fwd.scale(1.85)).add(0.0, 0.7, 0.0);
					AABB ramBox = AABB.ofSize(prow, 2.8, 2.2, 2.8);
					boolean hitAny = false;
					for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, ramBox,
							e -> e.isAlive() && e != this && e != pilot && !(e instanceof TurretDroneEntity))) {
						target.hurtServer(sl, sl.damageSources().playerAttack(pilot), 16.0f);
						target.igniteForSeconds(5.0f);
						target.push(fwd.x * 1.75, 0.62, fwd.z * 1.75);
						hitAny = true;
					}
					if (hitAny) {
						this.ramCd = 8;
						sl.playSound(null, this.blockPosition(), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.PLAYERS, 1.5f, 0.85f);
						sl.sendParticles(ParticleTypes.GUST_EMITTER_SMALL, prow.x, prow.y, prow.z, 2, 0.5, 0.3, 0.5, 0.0);
						sl.sendParticles(ParticleTypes.LAVA, prow.x, prow.y, prow.z, 10, 0.6, 0.3, 0.6, 0.12);
					}
				}
			}
		}
	}

	/**
	 * Mounted Deck Cannon triggered by RMB while riding! Fires explosive molten artillery shells up to 54 blocks!
	 */
	public void fireDeckCannon(ServerLevel level, ServerPlayer pilot) {
		if (this.cannonCd > 0) return;
		this.cannonCd = 22; // ~1.1s rapid cannon fire!
		this.entityData.set(DATA_RECOIL, 8);

		Vec3 muzzle = this.position().add(0.0, 1.55, 0.0);
		Vec3 look = pilot.getLookAngle().normalize();
		Vec3 start = muzzle.add(look.scale(1.4));
		Vec3 end = start.add(look.scale(54.0));

		// Check entity hit along ray first, then block hit
		BlockHitResult blockHit = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		Vec3 impact = blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation() : end;

		double bestDist = start.distanceTo(impact);
		AABB search = new AABB(start, impact).inflate(1.5);
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, search,
				ent -> ent.isAlive() && ent != this && ent != pilot && !(ent instanceof TurretDroneEntity))) {
			var opt = e.getBoundingBox().inflate(0.55).clip(start, impact);
			if (opt.isPresent()) {
				double d = start.distanceTo(opt.get());
				if (d < bestDist) {
					bestDist = d;
					impact = opt.get();
				}
			}
		}

		// Fiery molten cannonball tracer trail
		double len = start.distanceTo(impact);
		for (double d = 0.0; d <= len; d += 0.9) {
			Vec3 pt = start.add(look.scale(d));
			level.sendParticles(ParticleTypes.FLAME, pt.x, pt.y, pt.z, 2, 0.08, 0.08, 0.08, 0.01);
			level.sendParticles(ParticleTypes.LARGE_SMOKE, pt.x, pt.y, pt.z, 1, 0.05, 0.05, 0.05, 0.0);
		}

		// Explosive molten shell impact!
		level.playSound(null, this.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.8f, 0.85f);
		level.playSound(null, BlockPos.containing(impact), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 2.2f, 0.72f);
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, impact.x, impact.y + 0.3, impact.z, 1, 0.3, 0.3, 0.3, 0.0);
		level.sendParticles(ParticleTypes.LAVA, impact.x, impact.y + 0.3, impact.z, 16, 0.9, 0.5, 0.9, 0.15);

		for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(impact, 9.0, 7.0, 9.0),
				e -> e.isAlive() && e != this && e != pilot && !(e instanceof TurretDroneEntity))) {
			double d = victim.position().distanceTo(impact);
			if (d <= 4.8) {
				float falloff = (float) Math.max(0.4, 1.0 - d / 6.0);
				victim.hurtServer(level, level.damageSources().playerAttack(pilot), 22.0f * falloff);
				victim.igniteForSeconds(6.0f);
				Vec3 push = victim.position().subtract(impact);
				if (push.lengthSqr() < 0.01) push = look;
				push = push.normalize();
				victim.push(push.x * 1.1, 0.45, push.z * 1.1);
			}
		}
		level.explode(pilot, impact.x, impact.y, impact.z, 2.4f, true, Level.ExplosionInteraction.MOB);
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (!this.level().isClientSide() && player instanceof ServerPlayer sp && this.level() instanceof ServerLevel sl) {
			if (player.isShiftKeyDown() && this.getPassengers().isEmpty()) {
				ItemStack item = new ItemStack(ModItems.LAVA_CRUISER_ITEM);
				if (!player.getInventory().add(item)) {
					player.spawnAtLocation(sl, item);
				}
				sl.playSound(null, this.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 1.0f, 1.0f);
				this.discard();
				return InteractionResult.SUCCESS;
			}
			if (!player.isPassenger() && this.getPassengers().isEmpty()) {
				player.startRiding(this, true, false);
				sp.sendOverlayMessage(Component.literal("§6[Лавовый Крейсер] §fWASD + Ctrl — ход по лаве, §eПКМ §f— пушка, §7Shift — слезть (Shift+ПКМ — забрать)."));
				return InteractionResult.SUCCESS;
			}
		}
		return super.mobInteract(player, hand);
	}

	@Override
	public boolean causeFallDamage(double fallDistance, float damageMultiplier, DamageSource source) {
		return false;
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (this.level() instanceof ServerLevel sl) {
			this.spawnAtLocation(sl, new ItemStack(ModItems.LAVA_CRUISER_ITEM));
		}
	}
}
