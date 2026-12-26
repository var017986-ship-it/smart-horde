package com.smarthorde.entity;

import com.smarthorde.item.BuilderStaffItem;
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
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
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
import net.minecraft.world.inventory.ChestMenu;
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

/**
 * Full Armored Mobile Home RV (Дом на Колёсах):
 * - 200 HP, fire & lava immune, grants riders Fire Resistance!
 * - 2 seats (driver + passenger friend).
 * - Automatically converts into an Armored Boat on Water AND Lava (side pontoons + fast wake)!
 * - Built-in 27-slot Chest (Shift + RMB outside) that collects ore drops from the tunnel drill!
 * - Built-in Front 3x3 Tunnel Drill (G while driving — toggleable!).
 * - Built-in Crafting Table (V), Ender Chest (R), and Bed/Respawn Heal (M) while riding!
 */
public class MobileBaseEntity extends PathfinderMob {
	private static final EntityDataAccessor<Boolean> DATA_DRILL_ON =
			SynchedEntityData.defineId(MobileBaseEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_BOAT_MODE =
			SynchedEntityData.defineId(MobileBaseEntity.class, EntityDataSerializers.BOOLEAN);

	private final SimpleContainer storage = new SimpleContainer(27);
	private int drillCd = 0;
	private int ramCd = 0;
	private int bedCd = 0;

	public MobileBaseEntity(EntityType<? extends MobileBaseEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 200.0)
				.add(Attributes.ARMOR, 18.0)
				.add(Attributes.MOVEMENT_SPEED, 0.42)
				.add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
				.add(Attributes.STEP_HEIGHT, 1.4);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_DRILL_ON, false);
		builder.define(DATA_BOAT_MODE, false);
	}

	public boolean isDrillOn() {
		return this.entityData.get(DATA_DRILL_ON);
	}

	public boolean isBoatMode() {
		return this.entityData.get(DATA_BOAT_MODE);
	}

	public void toggleDrill(ServerLevel level, ServerPlayer pilot) {
		boolean next = !isDrillOn();
		this.entityData.set(DATA_DRILL_ON, next);
		level.playSound(null, this.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 1.1f, next ? 1.4f : 0.7f);
		pilot.sendOverlayMessage(Component.literal("§6[Дом на колёсах] §fПередний бур 3×3: " + (next ? "§aВКЛЮЧЁН" : "§cВЫКЛЮЧЕН")));
	}

	public void openWorkbench(ServerPlayer pilot) {
		BuilderStaffItem.openPortableWorkbench(pilot);
	}

	public void openEnderChest(ServerPlayer pilot) {
		BuilderStaffItem.openPortableEnderChest(pilot);
	}

	public void useBuiltInBed(ServerLevel level, ServerPlayer pilot) {
		if (this.bedCd > 0) {
			pilot.sendOverlayMessage(Component.literal("§e[Кровать] §7Перезарядка отдыха..."));
			return;
		}
		this.bedCd = 100;
		pilot.heal(10.0f);
		pilot.getFoodData().eat(6, 0.6f);
		pilot.removeEffect(MobEffects.POISON);
		pilot.removeEffect(MobEffects.WITHER);
		pilot.clearFire();
		level.playSound(null, this.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.9f, 1.25f);
		level.sendParticles(ParticleTypes.HEART, this.getX(), this.getY() + 2.2, this.getZ(), 8, 0.8, 0.4, 0.8, 0.04);
		pilot.sendOverlayMessage(Component.literal("§a§l[Кровать в Доме на колёсах] §fОтдохнул! (+5 сердец, сытость, сняты яд и огонь)"));
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return this.getPassengers().size() < 2;
	}

	@Override
	protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
		int idx = this.getPassengers().indexOf(passenger);
		double zOff = (idx <= 0) ? -0.45 : 0.85; // Driver in front cab, friend in living cabin!
		return new Vec3(0.0, 1.15, zOff);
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
		return player.isSprinting() ? 1.05f : 0.64f;
	}

	private boolean isFluidAt(BlockPos pos) {
		var fs = this.level().getFluidState(pos);
		return fs.is(FluidTags.WATER) || fs.is(FluidTags.LAVA);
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
		return check.getY() + 0.90;
	}

	@Override
	protected void tickRidden(Player player, Vec3 travelVector) {
		super.tickRidden(player, travelVector);
		this.fallDistance = 0.0f;
		player.fallDistance = 0.0f;
		player.clearFire();
		if (!this.level().isClientSide()) {
			for (Entity pass : this.getPassengers()) {
				if (pass instanceof LivingEntity le) {
					le.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 45, 0, false, false, false));
				}
			}
		}

		this.setYRot(player.getYRot());
		this.yRotO = this.getYRot();
		this.yBodyRot = this.getYRot();
		this.yHeadRot = this.getYRot();

		double surfY = findFluidSurfaceY();
		boolean onFluid = !Double.isNaN(surfY);
		this.setNoGravity(onFluid);
		if (!this.level().isClientSide()) {
			this.entityData.set(DATA_BOAT_MODE, onFluid);
		}

		Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot());
		Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);
		boolean turbo = player.isSprinting();
		double maxSpd = onFluid ? (turbo ? 1.15 : 0.72) : (turbo ? 0.92 : 0.56);

		Vec3 horiz = Vec3.ZERO;
		if (Math.abs(travelVector.z) > 0.01) horiz = horiz.add(fwd.scale(travelVector.z * maxSpd));
		if (Math.abs(travelVector.x) > 0.01) horiz = horiz.add(right.scale(-travelVector.x * maxSpd * 0.62));

		double vy;
		if (onFluid) {
			double desiredY = surfY + 0.08 + Mth.sin(this.tickCount * 0.14f) * 0.03;
			vy = Mth.clamp((desiredY - this.getY()) * 0.45, -0.35, 0.45);
		} else {
			vy = this.onGround() ? -0.05 : Math.max(-0.85, this.getDeltaMovement().y - 0.08);
		}

		Vec3 prev = this.getDeltaMovement();
		this.setDeltaMovement(Mth.lerp(0.42, prev.x, horiz.x), vy, Mth.lerp(0.42, prev.z, horiz.z));

		if (this.level() instanceof ServerLevel sl && horiz.horizontalDistanceSqr() > 0.03 && this.tickCount % 3 == 0) {
			Vec3 stern = this.position().subtract(fwd.scale(2.6)).add(0.0, 0.45, 0.0);
			if (onFluid) {
				sl.sendParticles(ParticleTypes.SPLASH, stern.x, stern.y, stern.z, 4, 0.7, 0.1, 0.7, 0.08);
				sl.sendParticles(ParticleTypes.FLAME, stern.x, stern.y + 0.15, stern.z, 3, 0.35, 0.1, 0.35, 0.03);
			} else {
				sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, stern.x, stern.y + 1.8, stern.z, 1, 0.12, 0.2, 0.12, 0.01);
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
		if (this.drillCd > 0) this.drillCd--;
		if (this.ramCd > 0) this.ramCd--;
		if (this.bedCd > 0) this.bedCd--;

		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}

		if (!this.isVehicle()) {
			double surfY = findFluidSurfaceY();
			boolean onFluid = !Double.isNaN(surfY);
			this.entityData.set(DATA_BOAT_MODE, onFluid);
			if (onFluid) {
				this.setNoGravity(true);
				double desiredY = surfY + 0.08 + Mth.sin(this.tickCount * 0.12f) * 0.03;
				Vec3 v = this.getDeltaMovement();
				this.setDeltaMovement(v.x * 0.85, Mth.clamp((desiredY - this.getY()) * 0.35, -0.25, 0.35), v.z * 0.85);
			} else {
				this.setNoGravity(false);
			}
			return;
		}

		ServerPlayer pilot = this.getControllingPassenger() instanceof ServerPlayer sp ? sp : null;
		if (pilot == null) return;

		Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot());
		Vec3 right = new Vec3(-fwd.z, 0.0, fwd.x);

		// 1. Front 3x3 Tunnel Drill — mines straight ahead & auto-stores loot inside RV 27-slot Chest!
		if (isDrillOn() && this.drillCd <= 0) {
			this.drillCd = 7;
			Vec3 drillHead = this.position().add(fwd.scale(2.9)).add(0.0, 1.0, 0.0);
			boolean brokeAny = false;
			for (int rx = -1; rx <= 1; rx++) {
				for (int ry = 0; ry <= 2; ry++) {
					BlockPos p = BlockPos.containing(
							drillHead.x + right.x * rx,
							this.getY() + ry,
							drillHead.z + right.z * rx
					);
					BlockState st = sl.getBlockState(p);
					if (st.isAir() || !st.getFluidState().isEmpty()) continue;
					float hard = st.getDestroySpeed(sl, p);
					if (hard < 0.0f || hard > 60.0f || sl.getBlockEntity(p) != null) continue;
					if (st.is(Blocks.END_PORTAL_FRAME) || st.is(Blocks.NETHER_PORTAL)) continue;
					List<ItemStack> drops = Block.getDrops(st, sl, p, null, pilot, new ItemStack(Items.NETHERITE_PICKAXE));
					sl.destroyBlock(p, false);
					for (ItemStack d : drops) {
						storeItem(sl, pilot, d);
					}
					brokeAny = true;
				}
			}
			if (brokeAny) {
				sl.playSound(null, BlockPos.containing(drillHead), SoundEvents.STONE_BREAK, SoundSource.PLAYERS, 0.9f, 0.85f);
				sl.sendParticles(ParticleTypes.CRIT, drillHead.x, drillHead.y, drillHead.z, 8, 0.7, 0.7, 0.7, 0.14);
			}
		}

		// 2. Heavy Bumper Ramming at high speed
		if (this.getDeltaMovement().horizontalDistanceSqr() > 0.06 && this.ramCd <= 0) {
			Vec3 bumper = this.position().add(fwd.scale(2.4)).add(0.0, 0.8, 0.0);
			boolean hit = false;
			for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(bumper, 3.2, 2.4, 3.2),
					ent -> ent.isAlive() && ent != this && !this.getPassengers().contains(ent)
							&& !(ent instanceof TurretDroneEntity) && !(ent instanceof CyborgWolfEntity))) {
				e.hurtServer(sl, sl.damageSources().playerAttack(pilot), 14.0f);
				e.push(fwd.x * 1.45, 0.55, fwd.z * 1.45);
				hit = true;
			}
			if (hit) {
				this.ramCd = 10;
				sl.playSound(null, this.blockPosition(), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.PLAYERS, 1.3f, 0.9f);
			}
		}
	}

	private void storeItem(ServerLevel sl, ServerPlayer pilot, ItemStack stack) {
		if (stack.isEmpty()) return;
		ItemStack rem = this.storage.addItem(stack);
		if (!rem.isEmpty()) {
			if (!pilot.getInventory().add(rem)) {
				pilot.spawnAtLocation(sl, rem);
			}
		}
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (!this.level().isClientSide() && this.level() instanceof ServerLevel sl) {
			if (player.isShiftKeyDown()) {
				// Shift + RMB opens the RV's built-in 27-slot Chest!
				player.openMenu(new SimpleMenuProvider(
						(syncId, inv, p) -> ChestMenu.threeRows(syncId, inv, this.storage),
						Component.literal("§6Сундук Дома на колёсах (27 слотов)")
				));
				sl.playSound(null, this.blockPosition(), SoundEvents.CHEST_OPEN, SoundSource.PLAYERS, 1.0f, 0.95f);
				return InteractionResult.SUCCESS;
			}
			if (!player.isPassenger() && this.getPassengers().size() < 2) {
				player.startRiding(this, true, false);
				if (player instanceof ServerPlayer sp) {
					sp.sendOverlayMessage(Component.literal("§6[Дом на колёсах] §eG§f — Бур 3×3 | §eV§f — Верстак | §eR§f — Эндер-сундук | §eM§f — Кровать | На воде/лаве — Катер!"));
				}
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
			for (int i = 0; i < this.storage.getContainerSize(); i++) {
				ItemStack st = this.storage.getItem(i);
				if (!st.isEmpty()) {
					this.spawnAtLocation(sl, st.copy());
					this.storage.setItem(i, ItemStack.EMPTY);
				}
			}
			this.spawnAtLocation(sl, new ItemStack(ModItems.MOBILE_BASE_ITEM));
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putBoolean("DrillOn", isDrillOn());
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.entityData.set(DATA_DRILL_ON, input.getBooleanOr("DrillOn", false));
	}
}
