package com.smarthorde.mixin;

import com.smarthorde.ai.InvestigateNoiseGoal;
import com.smarthorde.ai.PreciseRangedAttackGoal;
import com.smarthorde.config.ModConfig;
import com.smarthorde.entity.MiniSkeletonEntity;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSkeleton.class)
public abstract class SkeletonLoadoutMixin extends Monster {
	protected SkeletonLoadoutMixin(EntityType<? extends Monster> type, Level level) {
		super(type, level);
	}

	@Inject(method = "registerGoals", at = @At("TAIL"))
	private void smarthorde$addTacticalSkeletonGoals(CallbackInfo ci) {
		AbstractSkeleton self = (AbstractSkeleton) (Object) this;
		if (!(self instanceof MiniSkeletonEntity)) {
			this.goalSelector.addGoal(1, new PreciseRangedAttackGoal(self, 1.0, 26, 18.0f));
		}
		this.goalSelector.addGoal(5, new InvestigateNoiseGoal(self, 1.05));
		this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(self, Villager.class, true));
	}

	@Inject(method = "populateDefaultEquipmentSlots", at = @At("TAIL"))
	private void smarthorde$assignVariedWeapons(RandomSource random, DifficultyInstance difficulty, CallbackInfo ci) {
		AbstractSkeleton self = (AbstractSkeleton) (Object) this;
		if (self instanceof MiniSkeletonEntity) {
			return;
		}
		ModConfig cfg = ModConfig.INSTANCE;
		double total = cfg.skeletonBowWeight + cfg.skeletonCrossbowWeight + cfg.skeletonTridentWeight + cfg.skeletonMeleeWeight;
		if (total <= 0.0) {
			return;
		}
		double roll = random.nextDouble() * total;
		if (roll < cfg.skeletonBowWeight) {
			this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
		} else if (roll < cfg.skeletonBowWeight + cfg.skeletonCrossbowWeight) {
			this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
		} else if (roll < cfg.skeletonBowWeight + cfg.skeletonCrossbowWeight + cfg.skeletonTridentWeight) {
			this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TRIDENT));
		} else {
			this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(random.nextBoolean() ? Items.IRON_AXE : Items.IRON_SWORD));
		}
		self.reassessWeaponGoal();
	}
}
