package com.smarthorde.block;

import com.smarthorde.entity.CustomVehicleEntity;
import com.smarthorde.registry.ModBlocks;
import com.smarthorde.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;

/**
 * Pilot Seat / Steering Wheel block (Кресло Пилота / Руль):
 * Right-click to assemble up to 128 connected non-terrain blocks (requires >=1 Tire or Pontoon)
 * into a REAL drivable 3D CustomVehicleEntity with persistent chests, drills, workbench, beds & boat/lava mode!
 */
public class VehicleSeatBlock extends Block {
	public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	private static final int MAX_PASS1_NODES = 160;
	private static final int MAX_PARTS = 128;

	public VehicleSeatBlock(Properties properties) {
		super(properties);
		this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.SOUTH));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext ctx) {
		return this.defaultBlockState().setValue(FACING, ctx.getHorizontalDirection());
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.rotate(mirror.getRotation(state.getValue(FACING)));
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!(level instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
			return InteractionResult.SUCCESS;
		}
		if (!com.smarthorde.config.ModConfig.INSTANCE.enableVehicles) {
			sp.sendOverlayMessage(Component.literal("§c[Smart Horde] Конструктор транспорта отключён в настройках (/smarthorde config)."));
			return InteractionResult.FAIL;
		}
		if (tryAssemble(sl, pos, state, sp)) {
			return InteractionResult.SUCCESS;
		}
		return InteractionResult.SUCCESS;
	}

	public static Rotation toCanonicalRotation(Direction seatFacing) {
		return switch (seatFacing) {
			case WEST -> Rotation.COUNTERCLOCKWISE_90;
			case NORTH -> Rotation.CLOCKWISE_180;
			case EAST -> Rotation.CLOCKWISE_90;
			default -> Rotation.NONE;
		};
	}

	public static Rotation fromCanonicalRotation(Direction targetFacing) {
		return switch (targetFacing) {
			case WEST -> Rotation.CLOCKWISE_90;
			case NORTH -> Rotation.CLOCKWISE_180;
			case EAST -> Rotation.COUNTERCLOCKWISE_90;
			default -> Rotation.NONE;
		};
	}

	private static boolean inBounds(BlockPos origin, BlockPos p) {
		int dx = p.getX() - origin.getX();
		int dy = p.getY() - origin.getY();
		int dz = p.getZ() - origin.getZ();
		return dx >= -5 && dx <= 5 && dy >= -3 && dy <= 6 && dz >= -5 && dz <= 5;
	}

	private static boolean isNaturalTerrainOrForbidden(ServerLevel sl, BlockPos p, BlockState st) {
		if (st.isAir() || !st.getFluidState().isEmpty()) {
			return true;
		}
		float hard = st.getDestroySpeed(sl, p);
		if (hard < 0.0f) {
			return true;
		}
		if (st.is(Blocks.SPAWNER) || st.is(Blocks.END_PORTAL) || st.is(Blocks.NETHER_PORTAL)
				|| st.is(Blocks.END_PORTAL_FRAME) || st.is(Blocks.BARRIER)) {
			return true;
		}
		if (st.is(BlockTags.REPLACEABLE) || st.is(BlockTags.FLOWERS) || st.is(BlockTags.LEAVES)
				|| st.is(BlockTags.SAPLINGS) || st.is(BlockTags.DIRT) || st.is(BlockTags.SAND)
				|| st.is(BlockTags.BASE_STONE_OVERWORLD) || st.is(BlockTags.BASE_STONE_NETHER)) {
			return true;
		}
		return st.is(Blocks.GRAVEL) || st.is(Blocks.CLAY) || st.is(Blocks.SNOW) || st.is(Blocks.SNOW_BLOCK)
				|| st.is(Blocks.ICE) || st.is(Blocks.PACKED_ICE) || st.is(Blocks.BLUE_ICE)
				|| st.is(Blocks.SANDSTONE) || st.is(Blocks.RED_SANDSTONE) || st.is(Blocks.END_STONE)
				|| st.is(Blocks.SOUL_SAND) || st.is(Blocks.SOUL_SOIL) || st.is(Blocks.BASALT)
				|| st.is(Blocks.BLACKSTONE) || st.is(Blocks.CALCITE) || st.is(Blocks.DRIPSTONE_BLOCK);
	}

	private static boolean tryAssemble(ServerLevel sl, BlockPos origin, BlockState seatState, ServerPlayer sp) {
		// Pass 1: find attached Tire & Pontoon support blocks so we never rip up ground/dock floors below them!
		int tireCount = 0;
		int pontoonCount = 0;
		int minSupportY = origin.getY();
		Set<BlockPos> seen1 = new HashSet<>();
		Queue<BlockPos> q1 = new ArrayDeque<>();
		seen1.add(origin);
		q1.add(origin);
		while (!q1.isEmpty() && seen1.size() <= MAX_PASS1_NODES) {
			BlockPos cur = q1.poll();
			BlockState st = sl.getBlockState(cur);
			if (st.is(ModBlocks.TIRE_BLOCK)) {
				tireCount++;
				minSupportY = Math.min(minSupportY, cur.getY());
			} else if (st.is(ModBlocks.PONTOON_BLOCK)) {
				pontoonCount++;
				minSupportY = Math.min(minSupportY, cur.getY());
			}
			for (Direction dir : Direction.values()) {
				BlockPos next = cur.relative(dir);
				if (seen1.contains(next) || !inBounds(origin, next)) continue;
				BlockState ns = sl.getBlockState(next);
				if (isNaturalTerrainOrForbidden(sl, next, ns)) continue;
				seen1.add(next);
				q1.add(next);
			}
		}

		if (tireCount + pontoonCount == 0) {
			sp.sendOverlayMessage(Component.literal("§c[Транспорт] §fПрикрепи к постройке хотя бы 1 §eШину§f или §bПонтон-Двигатель§f!"));
			sl.playSound(null, origin, SoundEvents.VILLAGER_NO, SoundSource.BLOCKS, 1.0f, 0.9f);
			return false;
		}

		// Pass 2: collect up to 128 connected blocks at Y >= minSupportY
		List<BlockPos> assembledPos = new ArrayList<>();
		Set<BlockPos> seen2 = new HashSet<>();
		Queue<BlockPos> q2 = new ArrayDeque<>();
		seen2.add(origin);
		q2.add(origin);
		while (!q2.isEmpty() && assembledPos.size() < MAX_PARTS) {
			BlockPos cur = q2.poll();
			assembledPos.add(cur);
			for (Direction dir : Direction.values()) {
				BlockPos next = cur.relative(dir);
				if (next.getY() < minSupportY || seen2.contains(next) || !inBounds(origin, next)) continue;
				BlockState ns = sl.getBlockState(next);
				if (isNaturalTerrainOrForbidden(sl, next, ns)) continue;
				seen2.add(next);
				q2.add(next);
			}
		}

		int minBlockY = origin.getY();
		for (BlockPos bp : assembledPos) {
			minBlockY = Math.min(minBlockY, bp.getY());
		}

		Direction seatFacing = seatState.getValue(FACING);
		float initYaw = seatFacing.toYRot();
		double rad = Math.toRadians(initYaw);
		int cos = (int) Math.round(Math.cos(rad));
		int sin = (int) Math.round(Math.sin(rad));
		Rotation toCanonical = toCanonicalRotation(seatFacing);

		List<CustomVehicleEntity.VehiclePart> parts = new ArrayList<>(assembledPos.size());
		List<CustomVehicleEntity.StoredContainer> containers = new ArrayList<>();

		for (BlockPos p : assembledPos) {
			BlockState bs = sl.getBlockState(p);
			int dx = p.getX() - origin.getX();
			int dz = p.getZ() - origin.getZ();
			int lx = dx * cos + dz * sin;
			int lz = -dx * sin + dz * cos;
			int ly = p.getY() - minBlockY;
			BlockState rotatedState = bs.rotate(toCanonical);
			parts.add(new CustomVehicleEntity.VehiclePart(lx, ly, lz, rotatedState));

			BlockEntity be = sl.getBlockEntity(p);
			if (be instanceof Container cont && cont.getContainerSize() > 0) {
				SimpleContainer copy = new SimpleContainer(cont.getContainerSize());
				for (int i = 0; i < cont.getContainerSize(); i++) {
					ItemStack st = cont.getItem(i);
					if (!st.isEmpty()) {
						copy.setItem(i, st.copy());
					}
				}
				containers.add(new CustomVehicleEntity.StoredContainer(lx, ly, lz, copy));
				cont.clearContent();
				sl.removeBlockEntity(p);
			}
		}

		// Clear blocks using flag 18 (UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE) so beds/torches/doors don't pop & duplicate!
		for (BlockPos p : assembledPos) {
			sl.setBlock(p, Blocks.AIR.defaultBlockState(), 18);
		}
		// Trigger light/shape update around vacated spots once cleared
		for (BlockPos p : assembledPos) {
			sl.sendBlockUpdated(p, Blocks.AIR.defaultBlockState(), Blocks.AIR.defaultBlockState(), 3);
		}

		CustomVehicleEntity vehicle = ModEntities.CUSTOM_VEHICLE.create(sl, EntitySpawnReason.EVENT);
		if (vehicle == null) {
			return false;
		}
		vehicle.setPos(origin.getX() + 0.5, minBlockY, origin.getZ() + 0.5);
		vehicle.setYRot(initYaw);
		vehicle.yRotO = initYaw;
		vehicle.yBodyRot = initYaw;
		vehicle.yHeadRot = initYaw;
		vehicle.setBlueprint(parts, containers, origin.getY() - minBlockY);
		sl.addFreshEntity(vehicle);

		sl.playSound(null, origin, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 1.0f, 1.15f);
		sl.playSound(null, origin, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 1.1f, 0.9f);
		sl.sendParticles(ParticleTypes.CLOUD, origin.getX() + 0.5, minBlockY + 0.8, origin.getZ() + 0.5, 16, 1.2, 0.6, 1.2, 0.05);
		sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, origin.getX() + 0.5, origin.getY() + 0.6, origin.getZ() + 0.5, 14, 0.8, 0.5, 0.8, 0.12);

		sp.startRiding(vehicle, true, false);
		sp.sendOverlayMessage(Component.literal(
				"§a[Транспорт: " + parts.size() + " бл.] §fШины:" + vehicle.getTireCount()
						+ " Понт:" + vehicle.getPontoonCount() + " Двиг:" + vehicle.getEngineCount()
						+ " Бур:" + vehicle.getDrillCount()
						+ " | §eWASD§f-Руль/Газ §eCtrl§f-Турбо §eПробел§f-Нитро §eG§f-Бур §eShift§f-Выйти и припарковать"
		));
		return true;
	}
}
