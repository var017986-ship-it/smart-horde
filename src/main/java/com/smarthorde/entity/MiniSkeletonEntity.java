package com.smarthorde.entity;

import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import com.smarthorde.registry.ModItems;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class MiniSkeletonEntity extends Skeleton {
	private static final EntityDimensions MINI_DIMENSIONS = EntityDimensions.scalable(0.42f, 1.05f).withEyeHeight(0.88f);

	public MiniSkeletonEntity(EntityType<? extends MiniSkeletonEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return AbstractSkeleton.createAttributes()
				.add(Attributes.MAX_HEALTH, 10.0)
				.add(Attributes.MOVEMENT_SPEED, 0.34)
				.add(Attributes.ATTACK_DAMAGE, 3.5)
				.add(Attributes.FOLLOW_RANGE, 28.0);
	}

	@Override
	protected void registerGoals() {
		super.registerGoals();
		this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.28, false));
	}

	@Override
	protected void populateDefaultEquipmentSlots(RandomSource random, DifficultyInstance difficulty) {
		this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.BONE_DAGGER));
	}

	@Override
	public void reassessWeaponGoal() {
		// Always stays a fast melee fighter
	}

	@Override
	public EntityDimensions getDefaultDimensions(Pose pose) {
		return MINI_DIMENSIONS;
	}
}
