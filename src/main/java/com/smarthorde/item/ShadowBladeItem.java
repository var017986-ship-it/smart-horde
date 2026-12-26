package com.smarthorde.item;

import com.smarthorde.registry.ModItems;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shadow Blade (Клинок Тени):
 * - Right-click (RMB): Vanish into shadows for 10 full seconds (Invisibility + Speed I, drops mob aggro!).
 * - First melee strike while invisible uses native Item.getAttackDamageBonus() to deal EXACT 2x damage
 *   in one clean vanilla hit, then breaks stealth with Blindness & shadow burst!
 */
public class ShadowBladeItem extends Item {
	private static final int STEALTH_TICKS = 200;  // 10 seconds
	private static final int COOLDOWN_TICKS = 240; // 12 seconds

	private static final Map<UUID, Long> AMBUSH_UNTIL = new ConcurrentHashMap<>();

	public ShadowBladeItem(Properties properties) {
		super(properties);
	}

	public static void clear() {
		AMBUSH_UNTIL.clear();
	}

	public static boolean isShadowAmbushActive(Player player) {
		Long until = AMBUSH_UNTIL.get(player.getUUID());
		if (until == null) return false;
		if (player.level().getGameTime() > until) {
			AMBUSH_UNTIL.remove(player.getUUID());
			return false;
		}
		return true;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (player.getCooldowns().isOnCooldown(stack)) {
			return InteractionResult.FAIL;
		}
		if (level instanceof ServerLevel sl) {
			long until = sl.getGameTime() + STEALTH_TICKS;
			AMBUSH_UNTIL.put(player.getUUID(), until);

			player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, STEALTH_TICKS, 0, false, false, true));
			player.addEffect(new MobEffectInstance(MobEffects.SPEED, STEALTH_TICKS, 0, false, false, true));
			if (!player.isCreative()) {
				player.getCooldowns().addCooldown(stack, COOLDOWN_TICKS);
			}

			// Drop aggro from nearby monsters so stealth truly works even while wearing armor!
			for (Mob mob : sl.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(24.0), m -> m.isAlive() && m.getTarget() == player)) {
				mob.setTarget(null);
			}

			sl.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.1f, 0.72f);
			sl.playSound(null, player.blockPosition(), SoundEvents.PHANTOM_FLAP, SoundSource.PLAYERS, 1.0f, 1.25f);
			sl.sendParticles(ParticleTypes.LARGE_SMOKE, player.getX(), player.getY() + 0.9, player.getZ(), 18, 0.45, 0.7, 0.45, 0.04);
			sl.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY() + 1.0, player.getZ(), 20, 0.4, 0.7, 0.4, 0.08);
			if (player instanceof ServerPlayer sp) {
				sp.sendOverlayMessage(Component.literal("§5[Клинок Тени] §fНевидимость §d10 сек §7— первый удар нанесёт §c2x урон!"));
			}
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public float getAttackDamageBonus(Entity target, float baseAttackDamage, DamageSource damageSource) {
		if (damageSource.getEntity() instanceof Player attacker && isShadowAmbushActive(attacker)) {
			// Exact +100% bonus on the first strike out of stealth = TRUE 2x damage!
			return baseAttackDamage;
		}
		return 0.0f;
	}

	/**
	 * Called from ServerLivingEntityEvents.AFTER_DAMAGE right after the doubled first strike lands:
	 * Consumes the 10-second Shadow Ambush buff, breaks stealth, blinds target, and plays shadow crit FX!
	 */
	public static void finishShadowStrike(ServerLevel level, LivingEntity target, Player attacker, float totalDealt) {
		if (totalDealt <= 0.0f || target == attacker) {
			return;
		}
		if (!attacker.getMainHandItem().is(ModItems.SHADOW_BLADE) || !isShadowAmbushActive(attacker)) {
			return;
		}
		AMBUSH_UNTIL.remove(attacker.getUUID());
		attacker.removeEffect(MobEffects.INVISIBILITY);

		if (target.isAlive()) {
			target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0));
		}

		level.playSound(null, target.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.5f, 0.85f);
		level.playSound(null, target.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0f, 1.45f);
		level.sendParticles(ParticleTypes.REVERSE_PORTAL, target.getX(), target.getY() + 1.0, target.getZ(), 24, 0.45, 0.65, 0.45, 0.12);
		level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + 1.1, target.getZ(), 16, 0.4, 0.5, 0.4, 0.18);
		if (attacker instanceof ServerPlayer sp) {
			sp.sendOverlayMessage(Component.literal("§5§l[УДАР ИЗ ТЕНИ!] §c2x УРОН! §7(" + Math.round(totalDealt) + " ед.)"));
		}
	}
}
