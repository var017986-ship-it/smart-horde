package com.smarthorde.entity;

import com.smarthorde.ai.InvestigateNoiseGoal;
import com.smarthorde.ai.MineBlockGoal;
import com.smarthorde.config.ModConfig;
import com.smarthorde.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;

public class MinerZombieEntity extends Zombie {
	public MinerZombieEntity(EntityType<? extends MinerZombieEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Zombie.createAttributes()
				.add(Attributes.MAX_HEALTH, 24.0)
				.add(Attributes.MOVEMENT_SPEED, 0.25)
				.add(Attributes.ATTACK_DAMAGE, 4.5)
				.add(Attributes.FOLLOW_RANGE, 36.0);
	}

	@Override
	protected void registerGoals() {
		super.registerGoals();
		this.goalSelector.addGoal(1, new MineBlockGoal(this));
		this.goalSelector.addGoal(4, new InvestigateNoiseGoal(this, 1.05));
	}

	@Override
	protected void populateDefaultEquipmentSlots(RandomSource random, DifficultyInstance difficulty) {
		this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_PICKAXE));
	}

	public static boolean checkCaveSpawnRules(
			EntityType<MinerZombieEntity> type,
			ServerLevelAccessor level,
			EntitySpawnReason reason,
			BlockPos pos,
			RandomSource random
	) {
		if (pos.getY() >= ModConfig.INSTANCE.minerZombieMaxY) {
			return false;
		}
		if (level.canSeeSky(pos)) {
			return false;
		}
		return checkMonsterSpawnRules(type, level, reason, pos, random);
	}

	@Override
	public void die(DamageSource damageSource) {
		super.die(damageSource);
		if (this.level() instanceof ServerLevel serverLevel && this.getRandom().nextFloat() < 0.15f) {
			this.spawnAtLocation(serverLevel, new ItemStack(ModItems.MINER_BOOMERANG));
		}
	}
}
