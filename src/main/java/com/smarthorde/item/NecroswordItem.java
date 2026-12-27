package com.smarthorde.item;

import com.smarthorde.entity.SymbioteFxEntity;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Legendary Drop from Knull: The Necrosword (Некромеч — All-Black the Necrosword).
 * - Register in ModItems with .sword(OBSIDIAN_TOOL, 18.0f, -2.1f).rarity(Rarity.EPIC).fireResistant()
 * - Melee hurtEnemy: ignites dark-crimson Wither II (100t), deals +8.0f bonus void slash damage,
 *   plays WITHER_HURT + PLAYER_ATTACK_SWEEP & dark-crimson slash particles!
 * - Right-click (RMB, 5s cooldown): launches a sweeping 3D Abyss Slash wave (SymbioteFxEntity)
 *   dealing 24.0f damage + Wither II + disabling shields to all enemies in a 10-block cone!
 */
public class NecroswordItem extends Item {
	private static final int WAVE_COOLDOWN_TICKS = 100; // 5s
	private static final double WAVE_RANGE = 10.0;
	private static final double WAVE_MIN_DOT = 0.45;
	private static final float VOID_BONUS_DAMAGE = 8.0f;
	private static final float WAVE_DAMAGE = 24.0f;

	private static final DustParticleOptions CRIMSON_ABYSS = new DustParticleOptions(0xFFC01028, 2.0f);
	private static final DustParticleOptions OBSIDIAN_VOID = new DustParticleOptions(0xFF1A020C, 2.2f);

	public NecroswordItem(Properties properties) {
		super(properties);
	}

	@Override
	public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		super.hurtEnemy(stack, target, attacker);
		if (!(target.level() instanceof ServerLevel sl)) {
			return;
		}

		target.addEffect(new MobEffectInstance(MobEffects.WITHER, 100, 1));

		// Apply bonus +8.0f void slash damage cleanly without being swallowed by vanilla hit invulnerability frames
		if (target.isAlive()) {
			target.setInvulnerableTime(0);
			target.hurtServer(sl, sl.damageSources().wither(), VOID_BONUS_DAMAGE);
		}

		sl.playSound(null, target.blockPosition(), SoundEvents.WITHER_HURT, SoundSource.PLAYERS, 1.15f, 0.65f);
		sl.playSound(null, target.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.4f, 0.55f);
		sl.sendParticles(CRIMSON_ABYSS, target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(), 14, 0.45, 0.45, 0.45, 0.12);
		sl.sendParticles(OBSIDIAN_VOID, target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(), 10, 0.35, 0.35, 0.35, 0.08);
		sl.sendParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(), 2, 0.25, 0.2, 0.25, 0.0);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (player.getCooldowns().isOnCooldown(stack)) {
			return InteractionResult.FAIL;
		}
		if (level instanceof ServerLevel sl) {
			if (!player.isCreative()) {
				player.getCooldowns().addCooldown(stack, WAVE_COOLDOWN_TICKS);
			}

			Vec3 eye = player.getEyePosition();
			Vec3 look = player.getLookAngle().normalize();
			Vec3 flatLook = new Vec3(look.x, 0.0, look.z);
			if (flatLook.lengthSqr() > 1.0E-4) {
				flatLook = flatLook.normalize();
			} else {
				flatLook = Vec3.directionFromRotation(0.0f, player.getYRot());
			}
			Vec3 right = new Vec3(-flatLook.z, 0.0, flatLook.x);

			// Spawn 3D Abyss Slash FX wave (crimson blade storm + dark void rift ahead!)
			SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_RED_BLADE_STORM, player,
					player.position().add(0.0, 1.25, 0.0), look, 24, 1.35f, 0);
			SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_PURPLE_VOID_RIFT, player,
					eye.add(flatLook.scale(4.6)).subtract(0.0, 0.35, 0.0), look, 26, 1.2f, 1);

			sl.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 2.2f, 0.42f);
			sl.playSound(null, player.blockPosition(), SoundEvents.WITHER_HURT, SoundSource.PLAYERS, 1.8f, 0.58f);

			for (double d = 1.6; d <= WAVE_RANGE; d += 1.2) {
				double spread = d * 0.42;
				for (int s = -2; s <= 2; s++) {
					Vec3 pt = eye.add(flatLook.scale(d)).add(right.scale(s * spread * 0.45)).subtract(0.0, 0.35, 0.0);
					sl.sendParticles((s & 1) == 0 ? CRIMSON_ABYSS : OBSIDIAN_VOID, pt.x, pt.y, pt.z, 2, 0.14, 0.18, 0.14, 0.04);
				}
				sl.sendParticles(ParticleTypes.SWEEP_ATTACK,
						eye.x + flatLook.x * d, eye.y - 0.25, eye.z + flatLook.z * d,
						1, 0.3, 0.15, 0.3, 0.0);
			}

			AABB box = AABB.ofSize(eye.add(look.scale(WAVE_RANGE * 0.5)), WAVE_RANGE * 2.0, 7.0, WAVE_RANGE * 2.0);
			for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
				if (hit == player) continue;
				if (hit instanceof Player other && (other.isCreative() || other.isSpectator())) continue;
				Vec3 to = hit.getBoundingBox().getCenter().subtract(eye);
				double dist = to.length();
				if (dist > WAVE_RANGE + hit.getBbWidth() * 0.5) continue;
				if (dist > 1.2 && to.normalize().dot(look) < WAVE_MIN_DOT) continue;

				disableShield(sl, hit);
				hit.hurtServer(sl, sl.damageSources().playerAttack(player), WAVE_DAMAGE);
				hit.addEffect(new MobEffectInstance(MobEffects.WITHER, 100, 1));

				Vec3 kb = new Vec3(flatLook.x * 1.1, 0.35, flatLook.z * 1.1);
				hit.setDeltaMovement(hit.getDeltaMovement().add(kb));
				if (hit instanceof ServerPlayer sp) {
					sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), hit.getDeltaMovement()));
				}
				sl.sendParticles(CRIMSON_ABYSS, hit.getX(), hit.getY() + 1.0, hit.getZ(), 12, 0.35, 0.45, 0.35, 0.1);
			}
			player.swing(hand, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
		}
		return InteractionResult.SUCCESS;
	}

	private static void disableShield(ServerLevel sl, LivingEntity target) {
		boolean broke = false;
		if (target.isBlocking()) {
			broke = true;
			ItemStack held = target.getUseItem();
			target.stopUsingItem();
			if (target instanceof Player ph) {
				ph.getCooldowns().addCooldown(held.is(Items.SHIELD) ? held : new ItemStack(Items.SHIELD), 100);
			}
		} else if (target instanceof Player ph && ph.isUsingItem() && ph.getUseItem().is(Items.SHIELD)) {
			broke = true;
			ItemStack held = ph.getUseItem();
			ph.stopUsingItem();
			ph.getCooldowns().addCooldown(held, 100);
		}
		if (broke) {
			sl.playSound(null, target.blockPosition(), SoundEvents.SHIELD_BREAK.value(), SoundSource.PLAYERS, 1.5f, 0.85f);
		}
	}
}
