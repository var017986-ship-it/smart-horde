package com.smarthorde.mixin;

import com.smarthorde.ai.BreachWallGoal;
import com.smarthorde.ai.InvestigateNoiseGoal;
import com.smarthorde.ai.StealthCreeperGoal;
import com.smarthorde.config.ModConfig;
import com.smarthorde.entity.JohnCenaCreeperEntity;
import com.smarthorde.registry.ModSounds;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Creeper.class)
public abstract class CreeperStealthMixin extends Monster {
	@Shadow
	private int maxSwell;

	protected CreeperStealthMixin(EntityType<? extends Monster> type, Level level) {
		super(type, level);
	}

	@Inject(method = "registerGoals", at = @At("TAIL"))
	private void smarthorde$addStealthAndBreachGoals(CallbackInfo ci) {
		Creeper self = (Creeper) (Object) this;
		this.goalSelector.addGoal(2, new BreachWallGoal(self));
		this.goalSelector.addGoal(3, new StealthCreeperGoal(self));
		this.goalSelector.addGoal(5, new InvestigateNoiseGoal(self, 1.05));
	}

	@Inject(method = "tick", at = @At("HEAD"))
	private void smarthorde$applyFastFuse(CallbackInfo ci) {
		Creeper self = (Creeper) (Object) this;
		int desired = self instanceof JohnCenaCreeperEntity
				? 38 // ~1.9s so the blast hits RIGHT on the "JOHN CENA!" horn drop!
				: Math.max(8, ModConfig.INSTANCE.stealthCreeperFuseTicks);
		if (this.maxSwell != desired) {
			this.maxSwell = desired;
		}
	}

	@Redirect(
			method = "tick",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/world/entity/monster/Creeper;playSound(Lnet/minecraft/sounds/SoundEvent;FF)V"
			)
	)
	private void smarthorde$quietStealthFuse(Creeper self, SoundEvent sound, float volume, float pitch) {
		if (self instanceof JohnCenaCreeperEntity) {
			// John CenaCreeperEntity handles its own booming arena fanfare!
			return;
		}
		self.playSound(ModSounds.STEALTH_FUSE, ModConfig.INSTANCE.stealthCreeperSoundVolume, 0.95f + self.getRandom().nextFloat() * 0.1f);
	}

	@Inject(method = "explodeCreeper", at = @At("HEAD"), cancellable = true)
	private void smarthorde$customJohnCenaExplosion(CallbackInfo ci) {
		Creeper self = (Creeper) (Object) this;
		if (self instanceof JohnCenaCreeperEntity cena) {
			cena.triggerChampionExplosion();
			ci.cancel();
		}
	}

	@Override
	protected void playStepSound(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
		// Nearly silent footsteps for all creepers
		this.playSound(state.getSoundType().getStepSound(), ModConfig.INSTANCE.stealthCreeperSoundVolume * 0.45f, 0.9f);
	}
}
