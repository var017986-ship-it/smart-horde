package com.smarthorde.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Tactical Siege Engineer / Sapper (Зомби-Инженер / Сапёр):
 * - Carries a glowing 3D explosive breach keg on his back!
 * - Against village walls/gates: either plants a vertical LADDER column to scale the fortress
 *   OR detonates a controlled breach blast (skipping chests/obsidian/bedrock!) so the horde pours inside!
 */
public class SiegeSapperEntity extends Monster {
	private int actionCd = 55;
	private boolean usedBreach = false;
	private BlockPos siegeTarget = null;

	public SiegeSapperEntity(EntityType<? extends SiegeSapperEntity> type, Level level) {
		super(type, level);
		this.xpReward = 16;
	}

	public void setSiegeTarget(BlockPos center) {
		this.siegeTarget = center;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 36.0)
				.add(Attributes.ARMOR, 4.0)
				.add(Attributes.MOVEMENT_SPEED, 0.27)
				.add(Attributes.ATTACK_DAMAGE, 6.0)
				.add(Attributes.FOLLOW_RANGE, 48.0);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, true));
		this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.9));
		this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Villager.class, true));
		this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel sl) || !this.isAlive()) {
			return;
		}
		if (this.tickCount % 6 == 0 && !this.usedBreach) {
			sl.sendParticles(ParticleTypes.FLAME, this.getX(), this.getY() + 1.85, this.getZ(), 1, 0.12, 0.08, 0.12, 0.01);
		}
		if (this.actionCd > 0) {
			this.actionCd--;
			return;
		}
		if (this.siegeTarget != null && this.getNavigation().isDone() && this.distanceToSqr(this.siegeTarget.getX(), this.getY(), this.siegeTarget.getZ()) > 100.0) {
			this.getNavigation().moveTo(this.siegeTarget.getX(), this.siegeTarget.getY(), this.siegeTarget.getZ(), 1.18);
		}

		// Check solid wall block right in front of the sapper!
		Direction facing = this.getDirection();
		BlockPos ahead = this.blockPosition().relative(facing);
		BlockState st = sl.getBlockState(ahead);
		BlockState stUp = sl.getBlockState(ahead.above());
		boolean wallBlocking = (!st.isAir() && st.getDestroySpeed(sl, ahead) >= 0.0f && st.getDestroySpeed(sl, ahead) <= 6.0f)
				|| (!stUp.isAir() && stUp.getDestroySpeed(sl, ahead.above()) >= 0.0f && stUp.getDestroySpeed(sl, ahead.above()) <= 6.0f);

		if (wallBlocking && sl.getBlockEntity(ahead) == null) {
			if (!this.usedBreach && (st.is(Blocks.STONE_BRICKS) || st.is(Blocks.MOSSY_STONE_BRICKS)
					|| st.is(Blocks.DEEPSLATE_BRICKS) || st.is(Blocks.OAK_FENCE_GATE) || st.is(Blocks.IRON_BARS)
					|| st.is(Blocks.COBBLESTONE))) {
				// Breach the gate/wall!
				this.usedBreach = true;
				this.actionCd = 80;
				breachWall(sl, ahead);
			} else {
				// Place a vertical ladder to climb over the wall!
				this.actionCd = 70;
				placeLadderColumn(sl, this.blockPosition(), facing.getOpposite());
			}
		}
	}

	private void breachWall(ServerLevel sl, BlockPos center) {
		sl.playSound(null, center, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 2.5f, 0.85f);
		sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.getX() + 0.5, center.getY() + 1.0, center.getZ() + 0.5, 4, 0.8, 0.8, 0.8, 0.0);
		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = 0; dy <= 2; dy++) {
				for (int dz = -1; dz <= 1; dz++) {
					BlockPos p = center.offset(dx, dy, dz);
					BlockState s = sl.getBlockState(p);
					if (s.isAir() || sl.getBlockEntity(p) != null || s.getDestroySpeed(sl, p) < 0.0f || s.is(Blocks.OBSIDIAN) || s.is(Blocks.BEDROCK)) continue;
					sl.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
				}
			}
		}
	}

	private void placeLadderColumn(ServerLevel sl, BlockPos base, Direction attachFace) {
		sl.playSound(null, base, SoundEvents.LADDER_PLACE, SoundSource.HOSTILE, 1.2f, 1.0f);
		for (int dy = 0; dy < 5; dy++) {
			BlockPos p = base.above(dy);
			if (sl.getBlockState(p).isAir()) {
				sl.setBlockAndUpdate(p, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, attachFace));
			}
		}
	}

	@Override
	public void die(DamageSource source) {
		super.die(source);
		if (this.level() instanceof ServerLevel sl) {
			this.spawnAtLocation(sl, new ItemStack(Items.GUNPOWDER, 2 + sl.getRandom().nextInt(3)));
			this.spawnAtLocation(sl, new ItemStack(Items.LADDER, 2));
		}
	}
}