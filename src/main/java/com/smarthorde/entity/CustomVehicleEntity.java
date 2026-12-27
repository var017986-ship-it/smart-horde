package com.smarthorde.entity;

import com.smarthorde.block.VehicleSeatBlock;
import com.smarthorde.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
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
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * REAL Modular Player-Built Vehicle & Boat (Кастомный Транспорт / Катер):
 * - Assembled dynamically from any connected blocks attached to VehicleSeatBlock!
 * - More Tire blocks -> faster land speed & hill-climbing (step height 1.45).
 * - Pontoon blocks -> floats & races fast on Water AND Lava (grants riders Fire Resistance!).
 * - Drill blocks -> spin & bore tunnels directly ahead of EVERY mounted drill (G to toggle!).
 * - Crafting Table (V), Ender Chest / Chests / Barrels / Furnaces (R), Bed rest (M)!
 * - Shift + RMB outside parks & re-places ALL blocks + container contents back into the world!
 */
public class CustomVehicleEntity extends PathfinderMob {
	public record VehiclePart(int lx, int ly, int lz, BlockState state) {}
	public record StoredContainer(int lx, int ly, int lz, SimpleContainer inv) {}

	private static final EntityDataAccessor<String> DATA_PARTS_SYNC =
			SynchedEntityData.defineId(CustomVehicleEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<Boolean> DATA_DRILL_ON =
			SynchedEntityData.defineId(CustomVehicleEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_BOAT_MODE =
			SynchedEntityData.defineId(CustomVehicleEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Float> DATA_SEAT_Y =
			SynchedEntityData.defineId(CustomVehicleEntity.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> DATA_TIRE_COUNT =
			SynchedEntityData.defineId(CustomVehicleEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_PONTOON_COUNT =
			SynchedEntityData.defineId(CustomVehicleEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ENGINE_COUNT =
			SynchedEntityData.defineId(CustomVehicleEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_NITRO_TICKS =
			SynchedEntityData.defineId(CustomVehicleEntity.class, EntityDataSerializers.INT);

	private final List<VehiclePart> parts = new ArrayList<>();
	private final List<StoredContainer> containers = new ArrayList<>();
	private final Map<Long, Integer> burningParts = new HashMap<>();
	private String cachedOffsetSync = "";
	private final List<int[]> cachedPartOffsets = new ArrayList<>();
	private int tireCount = 0;
	private int drillCount = 0;
	private int pontoonCount = 0;
	private int engineCount = 0;
	private int seatLocalY = 0;
	private int drillCd = 0;
	private int ramCd = 0;
	private int nitroTicks = 0;
	private int nitroCd = 0;
	private double currentSpeed = 0.0;
	private boolean wasRidden = false;
	private int autoParkTicks = 0;
	private UUID lastDriverId = null;

	public CustomVehicleEntity(EntityType<? extends CustomVehicleEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 200.0)
				.add(Attributes.ARMOR, 14.0)
				.add(Attributes.MOVEMENT_SPEED, 0.42)
				.add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
				.add(Attributes.STEP_HEIGHT, 1.45);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_PARTS_SYNC, "");
		builder.define(DATA_DRILL_ON, false);
		builder.define(DATA_BOAT_MODE, false);
		builder.define(DATA_SEAT_Y, 0.0f);
		builder.define(DATA_TIRE_COUNT, 0);
		builder.define(DATA_PONTOON_COUNT, 0);
		builder.define(DATA_ENGINE_COUNT, 0);
		builder.define(DATA_NITRO_TICKS, 0);
	}

	public String getPartsSync() { return this.entityData.get(DATA_PARTS_SYNC); }
	public boolean isDrillOn() { return this.entityData.get(DATA_DRILL_ON); }
	public boolean isBoatMode() { return this.entityData.get(DATA_BOAT_MODE); }
	public float getSeatY() { return this.entityData.get(DATA_SEAT_Y); }

	public void setBlueprint(List<VehiclePart> newParts, List<StoredContainer> newContainers, int seatY) {
		this.parts.clear();
		this.parts.addAll(newParts);
		this.containers.clear();
		this.containers.addAll(newContainers);
		this.seatLocalY = seatY;
		this.entityData.set(DATA_SEAT_Y, (float) seatY);
		recomputeCapabilities();
		rebuildSyncString();
	}

	private void recomputeCapabilities() {
		this.tireCount = 0;
		this.drillCount = 0;
		this.pontoonCount = 0;
		this.engineCount = 0;
		for (VehiclePart p : this.parts) {
			BlockState st = p.state();
			if (st.is(ModBlocks.TIRE_BLOCK)) this.tireCount++;
			else if (st.is(ModBlocks.DRILL_BLOCK)) this.drillCount++;
			else if (st.is(ModBlocks.PONTOON_BLOCK)) this.pontoonCount++;
			else if (st.is(ModBlocks.ENGINE_BLOCK)) this.engineCount++;
		}
		this.entityData.set(DATA_TIRE_COUNT, this.tireCount);
		this.entityData.set(DATA_PONTOON_COUNT, this.pontoonCount);
		this.entityData.set(DATA_ENGINE_COUNT, this.engineCount);
		var stepAttr = this.getAttribute(Attributes.STEP_HEIGHT);
		if (stepAttr != null) {
			stepAttr.setBaseValue(this.tireCount > 0 ? 1.45 : 0.6);
		}
		if (this.drillCount == 0 && isDrillOn()) {
			this.entityData.set(DATA_DRILL_ON, false);
		}
	}

	private void rebuildSyncString() {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < this.parts.size(); i++) {
			VehiclePart p = this.parts.get(i);
			if (i > 0) sb.append(';');
			Identifier id = BuiltInRegistries.BLOCK.getKey(p.state().getBlock());
			int facingVal = -1;
			if (p.state().hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
				facingVal = p.state().getValue(BlockStateProperties.HORIZONTAL_FACING).get3DDataValue();
			} else if (p.state().hasProperty(BlockStateProperties.FACING)) {
				facingVal = p.state().getValue(BlockStateProperties.FACING).get3DDataValue();
			}
			sb.append(p.lx()).append(',').append(p.ly()).append(',').append(p.lz()).append(',')
					.append(id).append(',').append(facingVal);
		}
		this.entityData.set(DATA_PARTS_SYNC, sb.toString());
	}

	public void toggleDrill(ServerLevel level, ServerPlayer pilot) {
		if (this.drillCount == 0) {
			pilot.sendOverlayMessage(Component.literal("§c[Бур] §fПрикрепи к транспорту блок §eБур-Модуль§f!"));
			return;
		}
		boolean next = !isDrillOn();
		this.entityData.set(DATA_DRILL_ON, next);
		level.playSound(null, this.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 1.2f, next ? 1.4f : 0.7f);
		pilot.sendOverlayMessage(Component.literal("§6[Транспорт] §fБуры (" + this.drillCount + " шт.): " + (next ? "§aВКЛЮЧЕНЫ" : "§cВЫКЛЮЧЕНЫ")));
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return this.getPassengers().size() < 2;
	}

	@Override
	protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
		int idx = this.getPassengers().indexOf(passenger);
		float sy = getSeatY();
		if (idx <= 0) {
			return new Vec3(0.0, sy + 0.55, 0.0);
		}
		return new Vec3(0.0, sy + 0.55, -1.15);
	}

	@Override
	public LivingEntity getControllingPassenger() {
		return this.getFirstPassenger() instanceof Player p ? p : null;
	}

	@Override
	protected Vec3 getRiddenInput(Player player, Vec3 travelVector) {
		return new Vec3(player.xxa, 0.0, player.zza);
	}

	public void triggerNitroBoost(ServerLevel sl, ServerPlayer pilot) {
		int engines = getEngineCount();
		if (engines == 0) {
			if (this.nitroCd <= 0) {
				this.nitroCd = 40;
				pilot.sendOverlayMessage(Component.literal("§c[Нитро] §fПрикрепи к транспорту §6Турбо-Двигатель§f чтобы ускоряться на Пробел!"));
			}
			return;
		}
		if (this.nitroCd > 0) return;
		this.nitroTicks = 34;
		this.entityData.set(DATA_NITRO_TICKS, 34);
		this.nitroCd = 70;
		Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot());
		Vec3 stern = this.position().subtract(fwd.scale(2.1)).add(0.0, 0.5, 0.0);
		sl.playSound(null, this.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.4f, 1.15f);
		sl.playSound(null, this.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.1f, 0.85f);
		sl.sendParticles(ParticleTypes.FLAME, stern.x, stern.y, stern.z, 22, 0.55, 0.25, 0.55, 0.16);
		sl.sendParticles(ParticleTypes.GUST_EMITTER_SMALL, stern.x, stern.y, stern.z, 2, 0.4, 0.2, 0.4, 0.0);
		pilot.sendOverlayMessage(Component.literal("§6§l[НИТРО ×" + engines + "] §eТУРБО-УСКОРЕНИЕ!"));
	}

	@Override
	protected float getRiddenSpeed(Player player) {
		int tires = getTireCount();
		int engines = getEngineCount();
		double engineBonus = Math.min(engines, 8) * 0.26;
		double base = (tires > 0 ? (0.44 + Math.min(tires, 6) * 0.06) : 0.18) + engineBonus;
		return (float) (player.isSprinting() ? base * 1.35 : base);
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
		this.wasRidden = true;
		this.autoParkTicks = 0;
		this.lastDriverId = player.getUUID();

		// Real A/D steering (no crab-strafing, no mouse-snapping the whole house!)
		float turnRate = (Math.abs(this.currentSpeed) > 0.05 ? 4.8f : 3.2f);
		if (Math.abs(travelVector.x) > 0.01) {
			float steerSign = this.currentSpeed < -0.05 ? -1.0f : 1.0f;
			float deltaYaw = (float) (-Math.signum(travelVector.x) * turnRate * steerSign);
			this.setYRot(this.getYRot() + deltaYaw);
			player.setYRot(player.getYRot() + deltaYaw);
			player.yRotO += deltaYaw;
		}
		this.yBodyRot = this.getYRot();
		this.yHeadRot = this.getYRot();

		int tires = getTireCount();
		int pontoons = getPontoonCount();
		int engines = getEngineCount();
		int nitro = getNitroTicks();

		double surfY = pontoons > 0 ? findFluidSurfaceY() : Double.NaN;
		boolean onFluid = !Double.isNaN(surfY);
		this.setNoGravity(onFluid);
		if (!this.level().isClientSide()) {
			this.entityData.set(DATA_BOAT_MODE, onFluid);
			if (pontoons > 0) {
				player.clearFire();
				for (Entity pass : this.getPassengers()) {
					if (pass instanceof LivingEntity le) {
						le.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 45, 0, false, false, false));
					}
				}
			}
		}

		Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot());
		boolean turbo = player.isSprinting();
		double engineBonus = Math.min(engines, 8) * 0.26;
		double maxFwd;
		if (onFluid) {
			double boatBase = 0.65 + Math.min(pontoons, 6) * 0.07 + engineBonus;
			maxFwd = turbo ? Math.min(2.7, boatBase * 1.35) : Math.min(2.3, boatBase);
		} else {
			double landBase = (tires > 0 ? (0.44 + Math.min(tires, 6) * 0.06) : 0.18) + engineBonus;
			maxFwd = turbo ? Math.min(2.6, landBase * 1.35) : Math.min(2.2, landBase);
		}
		double maxRev = maxFwd * 0.45;
		double accel = 0.07 + Math.min(engines, 8) * 0.03;

		// Smooth W/S throttle, braking, coasting & reverse!
		if (travelVector.z > 0.01) {
			this.currentSpeed = Math.min(maxFwd, this.currentSpeed + accel);
		} else if (travelVector.z < -0.01) {
			if (this.currentSpeed > 0.05) {
				this.currentSpeed = Math.max(0.0, this.currentSpeed - accel * 2.2);
			} else {
				this.currentSpeed = Math.max(-maxRev, this.currentSpeed - accel * 0.8);
			}
		} else {
			this.currentSpeed *= onFluid ? 0.94 : 0.88;
			if (Math.abs(this.currentSpeed) < 0.015) this.currentSpeed = 0.0;
		}

		double nitroExtra = nitro > 0 ? (0.85 + Math.min(engines, 6) * 0.18) : 0.0;
		double totalSpd = this.currentSpeed + nitroExtra;
		Vec3 horiz = fwd.scale(totalSpd);

		double vy;
		if (onFluid) {
			double desiredY = surfY + 0.05 + Mth.sin(this.tickCount * 0.14f) * 0.03;
			vy = Mth.clamp((desiredY - this.getY()) * 0.45, -0.35, 0.45);
		} else if (pontoons == 0 && (this.isInWater() || this.isInLava())) {
			vy = Math.max(-0.45, this.getDeltaMovement().y - 0.06);
		} else {
			vy = this.onGround() ? -0.05 : Math.max(-0.85, this.getDeltaMovement().y - 0.08);
		}

		this.setDeltaMovement(horiz.x, vy, horiz.z);

		if (this.level() instanceof ServerLevel sl && player instanceof ServerPlayer pilot) {
			if (isDrillOn() && this.drillCount > 0 && this.drillCd <= 0) {
				runDrills(sl, pilot);
			}
			if (horiz.horizontalDistanceSqr() > 0.03 && this.tickCount % 2 == 0) {
				Vec3 stern = this.position().subtract(fwd.scale(2.1)).add(0.0, 0.4, 0.0);
				if (nitro > 0) {
					sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, stern.x, stern.y + 0.15, stern.z, 6, 0.45, 0.15, 0.45, 0.09);
					sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, stern.x, stern.y + 0.15, stern.z, 5, 0.45, 0.2, 0.45, 0.14);
				} else if (engines > 0) {
					sl.sendParticles(ParticleTypes.FLAME, stern.x, stern.y + 0.15, stern.z, Math.min(5, engines + 1), 0.35, 0.1, 0.35, 0.04);
				}
				if (onFluid) {
					sl.sendParticles(ParticleTypes.SPLASH, stern.x, stern.y, stern.z, 5, 0.65, 0.1, 0.65, 0.08);
				} else if (tires > 0 && this.tickCount % 4 == 0) {
					sl.sendParticles(ParticleTypes.CLOUD, stern.x, stern.y, stern.z, 2, 0.45, 0.1, 0.45, 0.02);
				}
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
	public boolean showVehicleHealth() {
		return false; // No mob HP bar — real per-block fire, lava & explosion physics instead!
	}

	@Override
	public boolean hurtServer(ServerLevel sl, DamageSource source, float amount) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return super.hurtServer(sl, source, amount);
		}
		if (source.is(DamageTypeTags.IS_EXPLOSION)) {
			handleExplosionBlocks(sl, source.getSourcePosition());
			return false;
		}
		if (source.is(DamageTypeTags.IS_FIRE)) {
			igniteRandomFlammable(sl);
			return false;
		}
		return false;
	}

	private static boolean isFlammablePart(BlockState st) {
		if (st.is(ModBlocks.VEHICLE_SEAT_BLOCK) || st.is(ModBlocks.TIRE_BLOCK)
				|| st.is(ModBlocks.DRILL_BLOCK) || st.is(ModBlocks.PONTOON_BLOCK)
				|| st.is(ModBlocks.ENGINE_BLOCK)) {
			return false;
		}
		return st.ignitedByLava() || st.is(BlockTags.PLANKS) || st.is(BlockTags.LOGS)
				|| st.is(BlockTags.WOOL) || st.is(BlockTags.BEDS) || st.is(Blocks.CRAFTING_TABLE)
				|| st.is(Blocks.CHEST) || st.is(Blocks.BARREL) || st.is(Blocks.HAY_BLOCK)
				|| st.is(Blocks.BAMBOO_BLOCK);
	}

	private void igniteRandomFlammable(ServerLevel sl) {
		List<VehiclePart> flammables = new ArrayList<>();
		for (VehiclePart p : this.parts) {
			if (isFlammablePart(p.state()) && !this.burningParts.containsKey(BlockPos.asLong(p.lx(), p.ly(), p.lz()))) {
				flammables.add(p);
			}
		}
		if (!flammables.isEmpty()) {
			VehiclePart pick = flammables.get(sl.getRandom().nextInt(flammables.size()));
			this.burningParts.put(BlockPos.asLong(pick.lx(), pick.ly(), pick.lz()), 0);
		}
	}

	private void dropAndRemoveContainerAt(ServerLevel sl, int lx, int ly, int lz) {
		Iterator<StoredContainer> it = this.containers.iterator();
		while (it.hasNext()) {
			StoredContainer sc = it.next();
			if (sc.lx() == lx && sc.ly() == ly && sc.lz() == lz) {
				for (int i = 0; i < sc.inv().getContainerSize(); i++) {
					ItemStack st = sc.inv().getItem(i);
					if (!st.isEmpty()) {
						this.spawnAtLocation(sl, st.copy());
					}
				}
				it.remove();
			}
		}
	}

	private void handleExplosionBlocks(ServerLevel sl, Vec3 sourcePos) {
		if (this.parts.isEmpty()) return;
		double rad = Math.toRadians(this.getYRot());
		double cos = Math.cos(rad);
		double sin = Math.sin(rad);

		List<VehiclePart> candidates = new ArrayList<>();
		for (VehiclePart p : this.parts) {
			BlockState st = p.state();
			if (st.is(ModBlocks.VEHICLE_SEAT_BLOCK) || st.is(Blocks.OBSIDIAN)
					|| st.is(Blocks.CRYING_OBSIDIAN) || st.is(Blocks.NETHERITE_BLOCK)
					|| st.is(Blocks.ANCIENT_DEBRIS) || st.getDestroySpeed(sl, this.blockPosition()) >= 50.0f) {
				continue;
			}
			candidates.add(p);
		}
		if (candidates.isEmpty()) return;

		if (sourcePos != null) {
			candidates.sort((a, b) -> {
				Vec3 wa = new Vec3(this.getX() + a.lx() * cos - a.lz() * sin, this.getY() + a.ly() + 0.5, this.getZ() + a.lx() * sin + a.lz() * cos);
				Vec3 wb = new Vec3(this.getX() + b.lx() * cos - b.lz() * sin, this.getY() + b.ly() + 0.5, this.getZ() + b.lx() * sin + b.lz() * cos);
				return Double.compare(wa.distanceToSqr(sourcePos), wb.distanceToSqr(sourcePos));
			});
		}

		int breakCount = Math.min(candidates.size(), 1 + sl.getRandom().nextInt(3));
		for (int i = 0; i < breakCount; i++) {
			VehiclePart victim = candidates.get(i);
			double wx = this.getX() + victim.lx() * cos - victim.lz() * sin;
			double wy = this.getY() + victim.ly() + 0.5;
			double wz = this.getZ() + victim.lx() * sin + victim.lz() * cos;
			this.parts.remove(victim);
			this.burningParts.remove(BlockPos.asLong(victim.lx(), victim.ly(), victim.lz()));
			dropAndRemoveContainerAt(sl, victim.lx(), victim.ly(), victim.lz());
			ItemStack drop = new ItemStack(victim.state().getBlock());
			if (!drop.isEmpty()) {
				this.spawnAtLocation(sl, drop);
			}
			sl.sendParticles(ParticleTypes.SMOKE, wx, wy, wz, 5, 0.25, 0.25, 0.25, 0.05);
		}
		sl.playSound(null, this.blockPosition(), SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 1.3f, 0.8f);
		recomputeCapabilities();
		rebuildSyncString();
		if (this.getControllingPassenger() instanceof ServerPlayer pilot) {
			pilot.sendOverlayMessage(Component.literal("§c[Взрыв!] §fОторвано блоков: " + breakCount + "! §7(Обсидиан/незерит держат взрывы)"));
		}
	}

	private void tickBlockHazards(ServerLevel sl) {
		if (this.parts.isEmpty()) return;
		if (this.isInWater() || sl.isRainingAt(this.blockPosition().above())) {
			if (!this.burningParts.isEmpty()) {
				this.burningParts.clear();
				sl.playSound(null, this.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.1f, 1.0f);
				sl.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 1.0, this.getZ(), 14, 1.2, 0.6, 1.2, 0.04);
				if (this.getControllingPassenger() instanceof ServerPlayer pilot) {
					pilot.sendOverlayMessage(Component.literal("§b[Транспорт] §fОгонь потушен водой!"));
				}
			}
			return;
		}

		double rad = Math.toRadians(this.getYRot());
		double cos = Math.cos(rad);
		double sin = Math.sin(rad);

		Map<Long, VehiclePart> byKey = new HashMap<>(this.parts.size() * 2);
		for (VehiclePart p : this.parts) {
			long key = BlockPos.asLong(p.lx(), p.ly(), p.lz());
			byKey.put(key, p);
			if (!isFlammablePart(p.state()) || this.burningParts.containsKey(key)) continue;

			double wx = this.getX() + p.lx() * cos - p.lz() * sin;
			double wy = this.getY() + p.ly() + 0.5;
			double wz = this.getZ() + p.lx() * sin + p.lz() * cos;
			BlockPos wp = BlockPos.containing(wx, wy, wz);
			boolean hit = sl.getFluidState(wp).is(FluidTags.LAVA)
					|| sl.getFluidState(wp.above()).is(FluidTags.LAVA)
					|| sl.getBlockState(wp).is(BlockTags.FIRE)
					|| sl.getBlockState(wp.above()).is(BlockTags.FIRE);
			if (!hit && (this.pontoonCount == 0 || p.ly() == 0)) {
				hit = sl.getFluidState(wp.below()).is(FluidTags.LAVA) || sl.getBlockState(wp.below()).is(BlockTags.FIRE);
			}
			if (hit) {
				this.burningParts.put(key, 0);
			}
		}

		if (this.burningParts.isEmpty()) return;

		boolean changed = false;
		boolean anyBurnedOut = false;
		List<Long> newlyIgnited = new ArrayList<>();
		Iterator<Map.Entry<Long, Integer>> it = this.burningParts.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<Long, Integer> e = it.next();
			long key = e.getKey();
			VehiclePart p = byKey.get(key);
			if (p == null) {
				it.remove();
				continue;
			}
			int ticks = e.getValue() + 5;
			double wx = this.getX() + p.lx() * cos - p.lz() * sin;
			double wy = this.getY() + p.ly() + 0.5;
			double wz = this.getZ() + p.lx() * sin + p.lz() * cos;

			sl.sendParticles(ParticleTypes.FLAME, wx, wy + 0.35, wz, 2, 0.25, 0.22, 0.25, 0.02);
			sl.sendParticles(ParticleTypes.LARGE_SMOKE, wx, wy + 0.45, wz, 1, 0.2, 0.2, 0.2, 0.02);
			if (ticks % 20 == 0) {
				sl.playSound(null, BlockPos.containing(wx, wy, wz), SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 0.9f, 1.0f);
			}
			if (ticks >= 40 && sl.getRandom().nextFloat() < 0.18f) {
				int[][] dirs = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
				for (int[] d : dirs) {
					long nk = BlockPos.asLong(p.lx() + d[0], p.ly() + d[1], p.lz() + d[2]);
					VehiclePart np = byKey.get(nk);
					if (np != null && isFlammablePart(np.state()) && !this.burningParts.containsKey(nk)) {
						newlyIgnited.add(nk);
					}
				}
			}
			if (ticks >= 100) {
				it.remove();
				this.parts.remove(p);
				dropAndRemoveContainerAt(sl, p.lx(), p.ly(), p.lz());
				sl.sendParticles(ParticleTypes.FLAME, wx, wy, wz, 8, 0.3, 0.3, 0.3, 0.05);
				sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, wx, wy + 0.3, wz, 4, 0.25, 0.25, 0.25, 0.03);
				sl.playSound(null, BlockPos.containing(wx, wy, wz), SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.95f, 1.2f);
				changed = true;
				anyBurnedOut = true;
			} else {
				e.setValue(ticks);
			}
		}
		for (Long nk : newlyIgnited) {
			this.burningParts.putIfAbsent(nk, 0);
		}
		if (anyBurnedOut && this.getControllingPassenger() instanceof ServerPlayer pilot) {
			pilot.sendOverlayMessage(Component.literal("§c[Пожар!] §fГорючие блоки сгорают! Заедь в воду, чтобы потушить!"));
		}
		if (changed) {
			recomputeCapabilities();
			rebuildSyncString();
			if (this.parts.isEmpty()) {
				this.ejectPassengers();
				this.discard();
			}
		}
	}

	@Override
	public void tick() {
		super.tick();
		this.clearFire();
		this.setHealth(this.getMaxHealth());
		if (this.drillCd > 0) this.drillCd--;
		if (this.ramCd > 0) this.ramCd--;
		if (this.nitroCd > 0) this.nitroCd--;

		// Run push-out on BOTH client AND server so the car visibly slides out of walls/hillsides when stopping!
		if (Math.abs(this.currentSpeed) < 0.22) {
			pushOutOfBlocks(this.level());
		}

		if (!(this.level() instanceof ServerLevel sl)) {
			return;
		}
		if (this.nitroTicks > 0) {
			this.nitroTicks--;
			this.entityData.set(DATA_NITRO_TICKS, this.nitroTicks);
		}
		if (this.tickCount % 5 == 0) {
			tickBlockHazards(sl);
		}
		if (!this.isVehicle()) {
			if (this.wasRidden) {
				this.currentSpeed *= 0.65;
				this.autoParkTicks++;
				if (this.autoParkTicks >= 4) {
					ServerPlayer driver = this.lastDriverId != null ? sl.getServer().getPlayerList().getPlayer(this.lastDriverId) : null;
					parkAndUnpack(sl, driver);
					return;
				}
			}
			double surfY = this.pontoonCount > 0 ? findFluidSurfaceY() : Double.NaN;
			boolean onFluid = !Double.isNaN(surfY);
			this.entityData.set(DATA_BOAT_MODE, onFluid);
			if (onFluid) {
				this.setNoGravity(true);
				double desiredY = surfY + 0.05 + Mth.sin(this.tickCount * 0.12f) * 0.03;
				Vec3 v = this.getDeltaMovement();
				this.setDeltaMovement(v.x * 0.85, Mth.clamp((desiredY - this.getY()) * 0.35, -0.25, 0.35), v.z * 0.85);
			} else {
				this.setNoGravity(false);
			}
			return;
		}
		ServerPlayer pilot = this.getControllingPassenger() instanceof ServerPlayer sp ? sp : null;
		if (pilot == null) return;
		if (isDrillOn() && this.drillCount > 0 && this.drillCd <= 0) {
			runDrills(sl, pilot);
		}
		if (this.getDeltaMovement().horizontalDistanceSqr() > 0.08 && this.ramCd <= 0) {
			Vec3 fwd = Vec3.directionFromRotation(0.0f, this.getYRot());
			Vec3 bumper = this.position().add(fwd.scale(2.2)).add(0.0, 0.9, 0.0);
			boolean hit = false;
			for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(bumper, 3.0, 2.4, 3.0),
					ent -> ent.isAlive() && ent != this && !this.getPassengers().contains(ent)
							&& !(ent instanceof TurretDroneEntity) && !(ent instanceof CyborgWolfEntity)
							&& !(ent instanceof AutoTurretEntity))) {
				e.hurtServer(sl, sl.damageSources().playerAttack(pilot), 14.0f);
				e.push(fwd.x * 1.35, 0.45, fwd.z * 1.35);
				hit = true;
			}
			if (hit) {
				this.ramCd = 10;
				sl.playSound(null, this.blockPosition(), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.PLAYERS, 1.15f, 0.95f);
			}
		}
	}

	private void runDrills(ServerLevel sl, ServerPlayer pilot) {
		this.drillCd = 2;
		double rad = Math.toRadians(this.getYRot());
		double cos = Math.cos(rad);
		double sin = Math.sin(rad);
		Vec3 fwd = new Vec3(-sin, 0.0, cos);
		Vec3 left = new Vec3(cos, 0.0, sin);
		int minY = (int) Math.floor(this.getY());
		boolean brokeAny = false;
		Vec3 lastFx = this.position().add(fwd.scale(2.2)).add(0.0, 1.0, 0.0);

		for (VehiclePart part : this.parts) {
			if (!part.state().is(ModBlocks.DRILL_BLOCK)) continue;
			Vec3 drillWorld = new Vec3(
					this.getX() + part.lx() * cos - part.lz() * sin,
					this.getY() + part.ly() + 0.5,
					this.getZ() + part.lx() * sin + part.lz() * cos
			);
			lastFx = drillWorld.add(fwd.scale(1.6));
			for (double dist = 1.0; dist <= 2.8; dist += 0.9) {
				Vec3 slice = drillWorld.add(fwd.scale(dist));
				for (int rx = -1; rx <= 1; rx++) {
					for (int ry = -1; ry <= 1; ry++) {
						int py = (int) Math.floor(slice.y + ry);
						if (py < minY) continue;
						BlockPos p = BlockPos.containing(slice.x + left.x * rx, py, slice.z + left.z * rx);
						BlockState st = sl.getBlockState(p);
						if (st.isAir() || !st.getFluidState().isEmpty()) continue;
						float hard = st.getDestroySpeed(sl, p);
						if (hard < 0.0f || hard > 60.0f || sl.getBlockEntity(p) != null) continue;
						if (st.is(Blocks.END_PORTAL_FRAME) || st.is(Blocks.NETHER_PORTAL)
								|| st.is(Blocks.OBSIDIAN) || st.is(Blocks.CRYING_OBSIDIAN)) continue;
						List<ItemStack> drops = Block.getDrops(st, sl, p, null, pilot, new ItemStack(Items.NETHERITE_PICKAXE));
						sl.destroyBlock(p, false);
						for (ItemStack d : drops) {
							storeItem(sl, pilot, d);
						}
						brokeAny = true;
					}
				}
			}
		}

		if (brokeAny) {
			sl.playSound(null, BlockPos.containing(lastFx), SoundEvents.STONE_BREAK, SoundSource.PLAYERS, 0.85f, 0.9f);
			sl.sendParticles(ParticleTypes.CRIT, lastFx.x, lastFx.y, lastFx.z, 8, 0.8, 0.8, 0.8, 0.14);
			sl.sendParticles(ParticleTypes.CLOUD, lastFx.x, lastFx.y, lastFx.z, 4, 0.6, 0.6, 0.6, 0.04);
		}
	}

	private void storeItem(ServerLevel sl, ServerPlayer pilot, ItemStack stack) {
		if (stack.isEmpty()) return;
		ItemStack rem = stack;
		for (StoredContainer sc : this.containers) {
			if (sc.inv().getContainerSize() < 9) continue; // Prefer chests/barrels/hoppers over furnaces
			rem = sc.inv().addItem(rem);
			if (rem.isEmpty()) return;
		}
		if (!pilot.getInventory().add(rem)) {
			pilot.spawnAtLocation(sl, rem);
		}
	}

	private List<int[]> getPartOffsets() {
		String sync = getPartsSync();
		if (!sync.equals(this.cachedOffsetSync)) {
			this.cachedOffsetSync = sync;
			this.cachedPartOffsets.clear();
			if (!sync.isEmpty()) {
				for (String entry : sync.split(";")) {
					String[] f = entry.split(",");
					if (f.length < 3) continue;
					try {
						this.cachedPartOffsets.add(new int[]{
								Integer.parseInt(f[0]),
								Integer.parseInt(f[1]),
								Integer.parseInt(f[2])
						});
					} catch (Exception ignored) {}
				}
			}
		}
		return this.cachedPartOffsets;
	}

	private void pushOutOfBlocks(Level lvl) {
		List<int[]> offsets = getPartOffsets();
		if (offsets.isEmpty()) return;
		double rad = Math.toRadians(this.getYRot());
		double cos = Math.cos(rad);
		double sin = Math.sin(rad);
		int blockedCount = 0;
		double pushX = 0.0;
		double pushZ = 0.0;
		boolean needsStepUp = false;

		for (int[] off : offsets) {
			double rx = off[0] * cos - off[2] * sin;
			double rz = off[0] * sin + off[2] * cos;
			BlockPos wp = BlockPos.containing(this.getX() + rx, this.getY() + off[1] + 0.5, this.getZ() + rz);
			if (!lvl.getBlockState(wp).getCollisionShape(lvl, wp).isEmpty()) {
				blockedCount++;
				pushX -= rx;
				pushZ -= rz;
				if (off[1] == 0 && lvl.getBlockState(wp.above()).getCollisionShape(lvl, wp.above()).isEmpty()) {
					needsStepUp = true;
				}
			}
		}

		if (blockedCount > 0) {
			double len = Math.hypot(pushX, pushZ);
			double mx = len > 0.05 ? (pushX / len) * 0.34 : 0.0;
			double mz = len > 0.05 ? (pushZ / len) * 0.34 : 0.0;
			double my = (needsStepUp && len <= 0.05) ? 0.35 : (needsStepUp ? 0.12 : 0.0);
			this.move(MoverType.SELF, new Vec3(mx, my, mz));
		}
	}

	private BlockPos findBestParkBase(ServerLevel sl, BlockPos start, int cos, int sin) {
		int[] ys = {0, 1, 2, -1, 3};
		List<int[]> offsets = new ArrayList<>();
		for (int oy : ys) {
			for (int ox = -4; ox <= 4; ox++) {
				for (int oz = -4; oz <= 4; oz++) {
					if (ox * ox + oz * oz <= 16) {
						offsets.add(new int[]{ox, oy, oz});
					}
				}
			}
		}
		offsets.sort(Comparator.comparingInt(o -> Math.abs(o[1]) * 6 + (o[1] < 0 ? 4 : 0) + (o[0] * o[0] + o[2] * o[2])));

		BlockPos bestBase = start;
		int bestConflicts = Integer.MAX_VALUE;
		for (int[] off : offsets) {
			BlockPos cand = start.offset(off[0], off[1], off[2]);
			int conflicts = 0;
			for (VehiclePart p : this.parts) {
				int dx = p.lx() * cos - p.lz() * sin;
				int dz = p.lx() * sin + p.lz() * cos;
				BlockPos tp = cand.offset(dx, p.ly(), dz);
				BlockState existing = sl.getBlockState(tp);
				if (existing.getDestroySpeed(sl, tp) < 0.0f
						|| (!existing.isAir() && !existing.canBeReplaced() && existing.getFluidState().isEmpty())) {
					conflicts++;
					if (conflicts >= bestConflicts) break;
				}
			}
			if (conflicts == 0) {
				return cand;
			}
			if (conflicts < bestConflicts) {
				bestConflicts = conflicts;
				bestBase = cand;
			}
		}
		return bestBase;
	}

	private boolean parkAndUnpack(ServerLevel sl, ServerPlayer sp) {
		if (this.parts.isEmpty()) {
			return false;
		}
		this.ejectPassengers();

		Direction targetFacing = Direction.fromYRot(this.getYRot());
		Rotation fromCanonical = VehicleSeatBlock.fromCanonicalRotation(targetFacing);
		double rad = Math.toRadians(targetFacing.toYRot());
		int cos = (int) Math.round(Math.cos(rad));
		int sin = (int) Math.round(Math.sin(rad));

		BlockPos base = findBestParkBase(sl, this.blockPosition(), cos, sin);

		// Place supporting blocks first (ascending local Y) so lanterns/torches/beds stay intact!
		List<VehiclePart> sortedParts = new ArrayList<>(this.parts);
		sortedParts.sort(Comparator.comparingInt(VehiclePart::ly));
		for (VehiclePart part : sortedParts) {
			int dx = part.lx() * cos - part.lz() * sin;
			int dz = part.lx() * sin + part.lz() * cos;
			BlockPos tp = base.offset(dx, part.ly(), dz);
			BlockState existing = sl.getBlockState(tp);
			if (existing.getDestroySpeed(sl, tp) < 0.0f) continue;
			if (!existing.isAir() && !existing.canBeReplaced() && existing.getFluidState().isEmpty()) {
				// Don't erase player bases — drop the part safely as an item if blocked!
				for (ItemStack drop : Block.getDrops(part.state(), sl, tp, null)) {
					this.spawnAtLocation(sl, drop);
				}
				continue;
			}
			BlockState placed = part.state().rotate(fromCanonical);
			sl.setBlock(tp, placed, 18);
		}

		// Restore EVERY container's saved inventory back into the placed BlockEntity!
		for (StoredContainer sc : this.containers) {
			int dx = sc.lx() * cos - sc.lz() * sin;
			int dz = sc.lx() * sin + sc.lz() * cos;
			BlockPos tp = base.offset(dx, sc.ly(), dz);
			BlockEntity be = sl.getBlockEntity(tp);
			if (be instanceof Container cont) {
				int limit = Math.min(cont.getContainerSize(), sc.inv().getContainerSize());
				for (int i = 0; i < limit; i++) {
					ItemStack st = sc.inv().getItem(i);
					if (!st.isEmpty()) {
						cont.setItem(i, st.copy());
					}
				}
				be.setChanged();
			} else {
				// Safety fallback: drop items so loot is NEVER lost!
				for (int i = 0; i < sc.inv().getContainerSize(); i++) {
					ItemStack st = sc.inv().getItem(i);
					if (!st.isEmpty()) this.spawnAtLocation(sl, st.copy());
				}
			}
		}

		// Sync block states to clients
		for (VehiclePart part : this.parts) {
			int dx = part.lx() * cos - part.lz() * sin;
			int dz = part.lx() * sin + part.lz() * cos;
			BlockPos tp = base.offset(dx, part.ly(), dz);
			BlockState st = sl.getBlockState(tp);
			sl.sendBlockUpdated(tp, st, st, 3);
		}

		sl.playSound(null, base, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.9f, 1.1f);
		sl.sendParticles(ParticleTypes.CLOUD, base.getX() + 0.5, base.getY() + 0.8, base.getZ() + 0.5, 16, 1.1, 0.6, 1.1, 0.04);
		if (sp != null && sp.isAlive() && sp.distanceToSqr(this) < 64.0) {
			BlockPos pFeet = sp.blockPosition();
			BlockPos pHead = pFeet.above();
			if (!sl.getBlockState(pFeet).getCollisionShape(sl, pFeet).isEmpty()
					|| !sl.getBlockState(pHead).getCollisionShape(sl, pHead).isEmpty()) {
				sp.teleportTo(base.getX() + 0.5, base.getY() + this.seatLocalY + 1.0, base.getZ() + 0.5);
			}
		}
		if (sp != null) {
			sp.sendOverlayMessage(Component.literal("§a[Транспорт] §fПрипаркован — пользуйся реальными блоками, сундуками и кроватью! §7(ПКМ по креслу чтобы снова поехать)"));
		}
		this.discard();
		return true;
	}

	public int getTireCount() { return this.entityData.get(DATA_TIRE_COUNT); }
	public int getPontoonCount() { return this.entityData.get(DATA_PONTOON_COUNT); }
	public int getEngineCount() { return this.entityData.get(DATA_ENGINE_COUNT); }
	public int getNitroTicks() { return this.entityData.get(DATA_NITRO_TICKS); }
	public int getDrillCount() { return this.drillCount; }

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (!this.level().isClientSide() && this.level() instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
			if (player.isShiftKeyDown()) {
				parkAndUnpack(sl, sp);
				return InteractionResult.SUCCESS;
			}
			if (!player.isPassenger() && this.getPassengers().size() < 2) {
				player.startRiding(this, true, false);
				sp.sendOverlayMessage(Component.literal(
						"§6[Транспорт] §fШины:" + this.tireCount + " Понт:" + this.pontoonCount
								+ " Двиг:" + this.engineCount + " Бур:" + this.drillCount
								+ " | §eWASD§f-Руль/Газ §eCtrl§f-Турбо §eПробел§f-Нитро §eG§f-Бур §eShift§f-Выйти и припарковать"
				));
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
			for (StoredContainer sc : this.containers) {
				for (int i = 0; i < sc.inv().getContainerSize(); i++) {
					ItemStack st = sc.inv().getItem(i);
					if (!st.isEmpty()) {
						this.spawnAtLocation(sl, st.copy());
						sc.inv().setItem(i, ItemStack.EMPTY);
					}
				}
			}
			for (VehiclePart p : this.parts) {
				ItemStack item = new ItemStack(p.state().getBlock());
				if (!item.isEmpty()) {
					this.spawnAtLocation(sl, item);
				}
			}
		}
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("SeatY", this.seatLocalY);
		output.putBoolean("DrillOn", isDrillOn());

		ValueOutput.ValueOutputList partsList = output.childrenList("Parts");
		for (VehiclePart p : this.parts) {
			ValueOutput c = partsList.addChild();
			c.putInt("x", p.lx());
			c.putInt("y", p.ly());
			c.putInt("z", p.lz());
			c.store("state", BlockState.CODEC, p.state());
		}

		ValueOutput.ValueOutputList contList = output.childrenList("Containers");
		for (StoredContainer sc : this.containers) {
			ValueOutput c = contList.addChild();
			c.putInt("x", sc.lx());
			c.putInt("y", sc.ly());
			c.putInt("z", sc.lz());
			int sz = sc.inv().getContainerSize();
			c.putInt("size", sz);
			NonNullList<ItemStack> items = NonNullList.withSize(sz, ItemStack.EMPTY);
			for (int i = 0; i < sz; i++) {
				items.set(i, sc.inv().getItem(i));
			}
			ContainerHelper.saveAllItems(c, items);
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.seatLocalY = input.getIntOr("SeatY", 0);
		this.entityData.set(DATA_SEAT_Y, (float) this.seatLocalY);
		this.entityData.set(DATA_DRILL_ON, input.getBooleanOr("DrillOn", false));

		this.parts.clear();
		for (ValueInput child : input.childrenListOrEmpty("Parts")) {
			int lx = child.getIntOr("x", 0);
			int ly = child.getIntOr("y", 0);
			int lz = child.getIntOr("z", 0);
			BlockState st = child.read("state", BlockState.CODEC).orElse(Blocks.AIR.defaultBlockState());
			if (!st.isAir()) {
				this.parts.add(new VehiclePart(lx, ly, lz, st));
			}
		}

		this.containers.clear();
		for (ValueInput child : input.childrenListOrEmpty("Containers")) {
			int lx = child.getIntOr("x", 0);
			int ly = child.getIntOr("y", 0);
			int lz = child.getIntOr("z", 0);
			int sz = Math.max(1, child.getIntOr("size", 27));
			SimpleContainer sc = new SimpleContainer(sz);
			NonNullList<ItemStack> items = NonNullList.withSize(sz, ItemStack.EMPTY);
			ContainerHelper.loadAllItems(child, items);
			for (int i = 0; i < sz; i++) {
				sc.setItem(i, items.get(i));
			}
			this.containers.add(new StoredContainer(lx, ly, lz, sc));
		}

		recomputeCapabilities();
		rebuildSyncString();
	}
}
