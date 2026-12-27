package com.smarthorde.item;

import com.smarthorde.entity.SymbioteEntity;
import com.smarthorde.registry.ModSounds;
import com.smarthorde.system.SymbioteSpecies;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Legendary Relic from Knull: Crown of the Abyss (Корона Бездны).
 * - Holding it in inventory/offhand grants RESISTANCE I + NIGHT_VISION, tags player "smarthorde_abyss_crown",
 *   and pacifies nearby wild SymbioteEntity mobs so they obey instead of attacking.
 * - Right-click (RMB): commands all wild SymbioteEntity mobs within 40 blocks to rally & attack the enemy
 *   you are looking at (or gather around you if no target is aimed at)!
 */
public class AbyssCrownItem extends Item {
	public static final String TAG_ABYSS_CROWN = "smarthorde_abyss_crown";
	private static final double COMMAND_RADIUS = 40.0;
	private static final double AIM_RANGE = 48.0;
	private static final int COOLDOWN_TICKS = 40;

	private static final DustParticleOptions CROWN_RED = new DustParticleOptions(0xFFC81428, 1.75f);
	private static final DustParticleOptions CROWN_DARK = new DustParticleOptions(0xFF18040E, 1.9f);

	public AbyssCrownItem(Properties properties) {
		super(properties);
	}

	@Override
	public void inventoryTick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
		if (!com.smarthorde.system.GameModeManager.isFullMode(level)) return;
		if (!(entity instanceof ServerPlayer sp) || !sp.isAlive()) {
			return;
		}
		if (level.getGameTime() % 20L != 0L) {
			return;
		}
		applyCrownBlessing(level, sp);
	}

	private static void applyCrownBlessing(ServerLevel sl, ServerPlayer sp) {
		sp.addTag(TAG_ABYSS_CROWN);
		sp.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 60, 0, false, false, false));
		sp.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0, false, false, false));

		// Pacify any wild Symbiotes trying to target the bearer of the Abyss Crown
		for (SymbioteEntity sym : sl.getEntitiesOfClass(SymbioteEntity.class, sp.getBoundingBox().inflate(COMMAND_RADIUS), LivingEntity::isAlive)) {
			if (sym.getVariant() == SymbioteSpecies.VAR_WHITE) continue;
			if (sym.getTarget() == sp) {
				sym.setTarget(null);
			}
		}
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (player.getCooldowns().isOnCooldown(stack)) {
			return InteractionResult.FAIL;
		}
		if (level instanceof ServerLevel sl && player instanceof ServerPlayer sp) {
			if (!com.smarthorde.system.GameModeManager.isFullMode(sl)) {
				sp.sendOverlayMessage(Component.literal("§c[Корона Бездны] Доступна только в режиме «С дополнениями»!"));
				return InteractionResult.FAIL;
			}
			if (!player.isCreative()) {
				player.getCooldowns().addCooldown(stack, COOLDOWN_TICKS);
			}
			applyCrownBlessing(sl, sp);

			LivingEntity target = findLookedTarget(sl, sp);
			List<SymbioteEntity> horde = sl.getEntitiesOfClass(
					SymbioteEntity.class,
					sp.getBoundingBox().inflate(COMMAND_RADIUS),
					s -> s.isAlive() && s.getVariant() != SymbioteSpecies.VAR_WHITE
			);

			sl.playSound(null, sp.blockPosition(), ModSounds.WAR_HORN, SoundSource.PLAYERS, 1.4f, 0.88f);
			sl.playSound(null, sp.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.6f, 0.8f);
			sl.sendParticles(CROWN_RED, sp.getX(), sp.getY() + 2.1, sp.getZ(), 18, 0.55, 0.25, 0.55, 0.08);

			int rallied = 0;
			for (SymbioteEntity sym : horde) {
				if (sym.distanceTo(sp) > COMMAND_RADIUS) continue;
				if (target != null && target != sym) {
					sym.setTarget(target);
					drawCommandPulse(sl, sym.getEyePosition(), target.getBoundingBox().getCenter());
				} else {
					sym.setTarget(null);
					sym.getNavigation().moveTo(sp.getX(), sp.getY(), sp.getZ(), 1.3);
					sl.sendParticles(CROWN_DARK, sym.getX(), sym.getY() + 1.0, sym.getZ(), 8, 0.35, 0.4, 0.35, 0.05);
				}
				rallied++;
			}

			if (target != null) {
				sp.sendOverlayMessage(Component.literal("§4§l[Корона Бездны] §cРой (" + rallied + ") брошен в атаку на §f"
						+ target.getName().getString() + "§c!"));
			} else {
				sp.sendOverlayMessage(Component.literal("§4§l[Корона Бездны] §7Призвано симбиотов: §f" + rallied));
			}
			player.swing(hand, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
		}
		return InteractionResult.SUCCESS;
	}

	private static LivingEntity findLookedTarget(ServerLevel sl, ServerPlayer sp) {
		Vec3 eye = sp.getEyePosition();
		Vec3 look = sp.getLookAngle().normalize();
		AABB box = AABB.ofSize(eye.add(look.scale(AIM_RANGE * 0.5)), AIM_RANGE, 18.0, AIM_RANGE);

		LivingEntity best = null;
		double bestScore = Double.MAX_VALUE;
		for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
			if (le == sp || le instanceof SymbioteEntity) continue;
			if (le instanceof Player other && (other.isCreative() || other.isSpectator())) continue;
			Vec3 to = le.getBoundingBox().getCenter().subtract(eye);
			double dist = to.length();
			if (dist < 1.0 || dist > AIM_RANGE) continue;
			double dot = to.normalize().dot(look);
			if (dot < 0.88) continue;
			double score = dist * (1.2 - dot);
			if (score < bestScore) {
				bestScore = score;
				best = le;
			}
		}
		return best;
	}

	private static void drawCommandPulse(ServerLevel sl, Vec3 from, Vec3 to) {
		int steps = Math.max(4, Math.min(12, (int) (from.distanceTo(to) * 0.6)));
		for (int i = 0; i <= steps; i++) {
			Vec3 pt = from.lerp(to, i / (double) steps);
			sl.sendParticles((i & 1) == 0 ? CROWN_RED : CROWN_DARK, pt.x, pt.y, pt.z, 1, 0.05, 0.05, 0.05, 0.01);
		}
	}
}
