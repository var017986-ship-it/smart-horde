package com.smarthorde.mixin;

import com.smarthorde.config.ModConfig;
import com.smarthorde.entity.MinerZombieEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Zombie.class)
public abstract class ZombieShieldMixin extends Monster {
	@Unique
	private int smarthorde$shieldStunTicks = 0;
	@Unique
	private int smarthorde$shieldToggleTicks = 0;

	protected ZombieShieldMixin(EntityType<? extends Monster> type, Level level) {
		super(type, level);
	}

	@Inject(method = "populateDefaultEquipmentSlots", at = @At("TAIL"))
	private void smarthorde$equipShield(RandomSource random, DifficultyInstance difficulty, CallbackInfo ci) {
		if (!com.smarthorde.system.GameModeManager.isFullMode(this.level())) return;
		Zombie self = (Zombie) (Object) this;
		if (self instanceof MinerZombieEntity || self.isBaby()) {
			return;
		}
		if (random.nextDouble() < ModConfig.INSTANCE.zombieShieldChance) {
			this.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
		}
	}

	@Inject(method = "tick", at = @At("TAIL"))
	private void smarthorde$proShieldBehavior(CallbackInfo ci) {
		if (this.level().isClientSide() || !com.smarthorde.system.GameModeManager.isFullMode(this.level()) || this.isNoAi() || !this.isAlive()) {
			return;
		}
		if (!this.getOffhandItem().is(Items.SHIELD)) {
			return;
		}
		if (this.smarthorde$shieldStunTicks > 0) {
			this.smarthorde$shieldStunTicks--;
			if (this.isUsingItem()) {
				this.stopUsingItem();
			}
			return;
		}

		LivingEntity target = this.getTarget();
		if (target == null || !target.isAlive()) {
			if (this.isUsingItem()) {
				this.stopUsingItem();
			}
			return;
		}

		double distSq = this.distanceToSqr(target);
		ItemStack targetWeapon = target.getMainHandItem();
		boolean targetAimingRanged = targetWeapon.is(Items.BOW) || targetWeapon.is(Items.CROSSBOW) || targetWeapon.is(Items.TRIDENT);

		// Raise shield like a pro when closing against ranged or pulsing defense between melee swings!
		boolean shouldRaise = targetAimingRanged || (distSq <= 16.0 && this.smarthorde$shieldToggleTicks < 28);
		if (distSq <= 5.5 && this.smarthorde$shieldToggleTicks >= 28) {
			shouldRaise = false; // Brief attack window!
		}
		this.smarthorde$shieldToggleTicks = (this.smarthorde$shieldToggleTicks + 1) % 44;

		if (shouldRaise) {
			if (!this.isUsingItem()) {
				this.startUsingItem(InteractionHand.OFF_HAND);
			}
		} else if (this.isUsingItem()) {
			this.stopUsingItem();
		}
	}

	@Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
	private void smarthorde$blockFrontalHits(ServerLevel level, DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
		if (!this.getOffhandItem().is(Items.SHIELD) || this.smarthorde$shieldStunTicks > 0 || !this.isUsingItem()) {
			return;
		}
		if (source.is(DamageTypeTags.BYPASSES_SHIELD)) {
			return;
		}
		Entity attacker = source.getDirectEntity() != null ? source.getDirectEntity() : source.getEntity();
		if (attacker == null) {
			return;
		}
		Vec3 toAttacker = attacker.position().subtract(this.position()).multiply(1.0, 0.0, 1.0).normalize();
		Vec3 look = this.getLookAngle().multiply(1.0, 0.0, 1.0).normalize();
		if (toAttacker.dot(look) < 0.25) {
			return; // Hit from behind or flank bypasses shield!
		}

		// Real PvP counterplay: Axes stun zombie shield for 2.5s!
		if (source.getEntity() instanceof LivingEntity living && living.getMainHandItem().is(ItemTags.AXES)) {
			this.smarthorde$shieldStunTicks = 50;
			this.stopUsingItem();
			level.playSound(null, this.blockPosition(), SoundEvents.SHIELD_BREAK.value(), SoundSource.HOSTILE, 1.1f, 0.9f);
			return;
		}

		level.playSound(null, this.blockPosition(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.HOSTILE, 1.1f, 0.95f + this.getRandom().nextFloat() * 0.15f);
		level.sendParticles(ParticleTypes.CRIT, this.getX() + look.x * 0.5, this.getY() + 1.1, this.getZ() + look.z * 0.5, 6, 0.15, 0.15, 0.15, 0.1);
		// Knock projectile/attacker back slightly & negate frontal damage!
		if (source.getEntity() instanceof LivingEntity melee && !source.is(DamageTypeTags.IS_PROJECTILE)) {
			melee.push(toAttacker.x * 0.35, 0.08, toAttacker.z * 0.35);
		}
		cir.setReturnValue(false);
	}
}
