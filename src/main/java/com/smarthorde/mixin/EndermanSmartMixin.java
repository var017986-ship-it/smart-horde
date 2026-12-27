package com.smarthorde.mixin;

import com.smarthorde.system.CombatStateTracker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Pose;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

@Mixin(Enderman.class)
public abstract class EndermanSmartMixin extends Monster {
	@Unique
	private int smarthorde$boatSwapCd = 0;
	@Unique
	private int smarthorde$shulkerCd = 0;
	@Unique
	private int smarthorde$airComboCd = 0;
	@Unique
	private int smarthorde$antiRoofCd = 0;
	@Unique
	private double smarthorde$comboAngle = 0.0;

	protected EndermanSmartMixin(EntityType<? extends Monster> type, Level level) {
		super(type, level);
	}

	@Inject(method = "customServerAiStep", at = @At("TAIL"))
	private void smarthorde$smartEndermanTactics(ServerLevel level, CallbackInfo ci) {
		if (!com.smarthorde.system.GameModeManager.isFullMode(level)) {
			return;
		}
		Enderman self = (Enderman) (Object) this;
		if (self.isNoAi() || !self.isAlive()) {
			return;
		}
		if (this.smarthorde$boatSwapCd > 0) this.smarthorde$boatSwapCd--;
		if (this.smarthorde$shulkerCd > 0) this.smarthorde$shulkerCd--;
		if (this.smarthorde$airComboCd > 0) this.smarthorde$airComboCd--;
		if (this.smarthorde$antiRoofCd > 0) this.smarthorde$antiRoofCd--;

		LivingEntity target = self.getTarget();
		if (CombatStateTracker.isTeleportLocked(self.getUUID(), level.getGameTime())) {
			return; // Pinned down by Void Harpoon!
		}

		// 1. BOAT / MINECART TRAP SWAP: swap places and trap the player inside!
		Entity vehicle = self.getVehicle();
		if (vehicle != null && (vehicle instanceof AbstractBoat || vehicle instanceof AbstractMinecart) && this.smarthorde$boatSwapCd <= 0) {
			Player victim = target instanceof Player p ? p : level.getNearestPlayer(self, 14.0);
			if (victim instanceof ServerPlayer serverVictim && !serverVictim.isSpectator()) {
				this.smarthorde$boatSwapCd = 80;
				Vec3 boatPos = vehicle.position();
				Vec3 victimPos = serverVictim.position();

				level.sendParticles(ParticleTypes.REVERSE_PORTAL, boatPos.x, boatPos.y + 1.0, boatPos.z, 18, 0.4, 0.6, 0.4, 0.05);
				level.sendParticles(ParticleTypes.PORTAL, victimPos.x, victimPos.y + 1.0, victimPos.z, 18, 0.4, 0.6, 0.4, 0.05);
				level.playSound(null, self.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.4f, 0.85f);

				self.stopRiding();
				self.teleportTo(victimPos.x, victimPos.y, victimPos.z);

				serverVictim.teleportTo(level, boatPos.x, boatPos.y + 0.15, boatPos.z, Set.of(), serverVictim.getYRot(), serverVictim.getXRot(), false);
				serverVictim.startRiding(vehicle, true, false);
				self.setTarget(serverVictim);
				return;
			}
		}

		if (target == null || !target.isAlive() || (target instanceof Player p && (p.isCreative() || p.isSpectator()))) {
			return;
		}

		// 2. WATER ANTI-CHEESE: fire Shulker levitation bullet when player hides in water!
		if ((target.isInWater() || target.isUnderWater()) && this.smarthorde$shulkerCd <= 0 && self.distanceToSqr(target) < 900.0) {
			this.smarthorde$shulkerCd = 65;
			ShulkerBullet bullet = new ShulkerBullet(level, self, target, Direction.Axis.Y);
			bullet.setPos(self.getX(), self.getEyeY() + 0.25, self.getZ());
			level.addFreshEntity(bullet);
			level.playSound(null, self.blockPosition(), SoundEvents.WIND_CHARGE_BURST.value(), SoundSource.HOSTILE, 1.2f, 0.9f);
		}

		// 3. MID-AIR TELEPORT COMBO: while aggroed target is airborne, swap sides and juggle!
		boolean airborne = !target.onGround()
				&& !target.isInWater()
				&& (target.hasEffect(MobEffects.LEVITATION) || level.getBlockState(target.blockPosition().below(2)).isAir());

		if (airborne && this.smarthorde$airComboCd <= 0 && self.distanceToSqr(target) < 1024.0) {
			this.smarthorde$airComboCd = 14;
			this.smarthorde$comboAngle += Math.PI * 0.78; // alternates flanks dramatically!

			double tx = target.getX() + Math.cos(this.smarthorde$comboAngle) * 1.65;
			double tz = target.getZ() + Math.sin(this.smarthorde$comboAngle) * 1.65;
			double ty = target.getY();

			level.sendParticles(ParticleTypes.REVERSE_PORTAL, self.getX(), self.getY() + 1.2, self.getZ(), 10, 0.3, 0.6, 0.3, 0.04);
			self.setPos(tx, ty, tz);
			self.getLookControl().setLookAt(target, 60.0f, 60.0f);
			level.playSound(null, self.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.1f, 1.25f);
			level.sendParticles(ParticleTypes.PORTAL, tx, ty + 1.2, tz, 12, 0.3, 0.6, 0.3, 0.05);

			// Combo strike + small upward pop to keep juggling!
			target.hurtServer(level, level.damageSources().mobAttack(self), 4.5f);
			target.push((this.random.nextDouble() - 0.5) * 0.25, 0.34, (this.random.nextDouble() - 0.5) * 0.25);
			level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + 1.0, target.getZ(), 8, 0.25, 0.25, 0.25, 0.12);
		}

		// 4. ANTI-2-BLOCK-ROOF CHEESE: crouch & rip out the ceiling block straight over player's head!
		BlockPos roofPos = target.blockPosition().above(2);
		boolean underLowRoof = !level.getBlockState(roofPos).isAir()
				&& level.getBlockState(target.blockPosition()).isAir()
				&& level.getBlockState(target.blockPosition().above()).isAir();
		if (underLowRoof && self.distanceToSqr(target) < 100.0) {
			self.setPose(Pose.CROUCHING);
			if (this.smarthorde$antiRoofCd <= 0) {
				this.smarthorde$antiRoofCd = 45;
				float hard = level.getBlockState(roofPos).getDestroySpeed(level, roofPos);
				if (hard >= 0.0f && hard < 50.0f) {
					level.destroyBlock(roofPos, true);
					level.playSound(null, roofPos, SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.3f, 0.8f);
					level.sendParticles(ParticleTypes.PORTAL, roofPos.getX() + 0.5, roofPos.getY() + 0.5, roofPos.getZ() + 0.5, 14, 0.35, 0.35, 0.35, 0.05);
				}
			}
		} else if (self.getPose() == Pose.CROUCHING) {
			self.setPose(Pose.STANDING);
		}
	}
}
