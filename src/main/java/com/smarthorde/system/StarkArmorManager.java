package com.smarthorde.system;

import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.projectile.NukeEntity;
import com.smarthorde.entity.projectile.VillagerMissileEntity;
import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModItems;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Stark Mark-85 Exo-Armor Manager:
 * - Full set grants 100 MAX HP (+80 HP bonus), powered creative-style FLIGHT with jet flames,
 *   and full underwater life support (Water Breathing + Night Vision + Dolphin's Grace).
 * - R key: twin salvo of strong homing missiles!
 * - Q key: drops/launches a 3D Nuclear Bomb (20s cooldown)!
 */
public final class StarkArmorManager {
	private static final Identifier HP_MOD_ID = SmartHordeMod.id("stark_armor_hp");
	private static final AttributeModifier HP_BONUS = new AttributeModifier(HP_MOD_ID, 80.0, AttributeModifier.Operation.ADD_VALUE);

	private static final Set<UUID> FLIGHT_GRANTED = new HashSet<>();
	private static final Map<UUID, Long> MISSILE_CD = new HashMap<>();
	private static final Map<UUID, Long> NUKE_CD = new HashMap<>();

	private StarkArmorManager() {
	}

	public static void clear() {
		FLIGHT_GRANTED.clear();
		MISSILE_CD.clear();
		NUKE_CD.clear();
	}

	public static boolean isWearingFullStark(Player player) {
		return player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.STARK_HELMET)
				&& player.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.STARK_CHESTPLATE)
				&& player.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.STARK_LEGGINGS)
				&& player.getItemBySlot(EquipmentSlot.FEET).is(ModItems.STARK_BOOTS);
	}

	public static void tick(ServerLevel level) {
		for (ServerPlayer player : level.players()) {
			UUID id = player.getUUID();
			boolean full = isWearingFullStark(player);
			AttributeInstance hpAttr = player.getAttribute(Attributes.MAX_HEALTH);

			if (full) {
				if (hpAttr != null && !hpAttr.hasModifier(HP_MOD_ID)) {
					hpAttr.addTransientModifier(HP_BONUS);
					player.heal(80.0f);
				}
				// Powered flight!
				if (!player.getAbilities().mayfly) {
					player.getAbilities().mayfly = true;
					player.onUpdateAbilities();
					FLIGHT_GRANTED.add(id);
				}
				// Underwater life support & night vision
				if (player.isInWater() || player.isUnderWater()) {
					player.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 45, 0, false, false, false));
					player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 220, 0, false, false, false));
					player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 45, 0, false, false, false));
				}
				// Repulsor jet-boot flame trail while flying!
				if (player.getAbilities().flying && level.getGameTime() % 2 == 0) {
					level.sendParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 0.1, player.getZ(), 3, 0.2, 0.08, 0.2, 0.02);
					level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 0.05, player.getZ(), 1, 0.18, 0.05, 0.18, 0.01);
				}
				player.fallDistance = 0.0f;
			} else {
				if (hpAttr != null && hpAttr.hasModifier(HP_MOD_ID)) {
					hpAttr.removeModifier(HP_MOD_ID);
					if (player.getHealth() > player.getMaxHealth()) {
						player.setHealth(player.getMaxHealth());
					}
				}
				if (FLIGHT_GRANTED.remove(id) && !player.isCreative() && !player.isSpectator()) {
					player.getAbilities().mayfly = false;
					player.getAbilities().flying = false;
					player.onUpdateAbilities();
				}
			}
		}
	}

	public static void fireMissiles(ServerLevel level, ServerPlayer pilot) {
		if (!isWearingFullStark(pilot)) return;
		long now = level.getGameTime();
		if (now < MISSILE_CD.getOrDefault(pilot.getUUID(), 0L)) return;
		MISSILE_CD.put(pilot.getUUID(), now + 40L); // 2s cooldown

		Vec3 look = pilot.getLookAngle().normalize();
		Vec3 right = new Vec3(-look.z, 0.0, look.x);
		if (right.lengthSqr() < 0.001) right = new Vec3(1.0, 0.0, 0.0);
		right = right.normalize();

		// Find nearest living enemy roughly in front of crosshair for soft homing
		LivingEntity bestTarget = null;
		double bestScore = 0.4;
		for (LivingEntity cand : level.getEntitiesOfClass(LivingEntity.class, pilot.getBoundingBox().inflate(48.0),
				e -> e != pilot && e.isAlive())) {
			Vec3 to = cand.getEyePosition().subtract(pilot.getEyePosition()).normalize();
			double dot = look.dot(to);
			if (dot > bestScore) {
				bestScore = dot;
				bestTarget = cand;
			}
		}

		for (int side = -1; side <= 1; side += 2) {
			VillagerMissileEntity m = ModEntities.VILLAGER_MISSILE.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
			if (m != null) {
				Vec3 spawn = pilot.getEyePosition().add(right.scale(side * 0.75)).add(look.scale(1.2));
				m.setPos(spawn.x, spawn.y, spawn.z);
				Vec3 vel = look.scale(0.95).add(right.scale(side * 0.08));
				if (bestTarget != null) {
					m.configure(pilot, bestTarget, vel, false);
				} else {
					m.configure(pilot, pilot, vel, false);
				}
				level.addFreshEntity(m);
			}
		}
		level.playSound(null, pilot.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 2.0f, 0.75f);
		level.sendParticles(ParticleTypes.FLAME, pilot.getX() + look.x * 1.2, pilot.getEyeY(), pilot.getZ() + look.z * 1.2, 14, 0.4, 0.2, 0.4, 0.08);
	}

	public static void launchNuke(ServerLevel level, ServerPlayer pilot) {
		if (!isWearingFullStark(pilot)) return;
		long now = level.getGameTime();
		long readyAt = NUKE_CD.getOrDefault(pilot.getUUID(), 0L);
		if (now < readyAt) {
			long secs = Math.max(1L, (readyAt - now) / 20L);
			pilot.sendOverlayMessage(Component.literal("§cЯдерная бомба перезаряжается: §f" + secs + " сек."));
			return;
		}
		NUKE_CD.put(pilot.getUUID(), now + 400L); // 20s cooldown

		NukeEntity nuke = ModEntities.NUKE.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
		if (nuke != null) {
			Vec3 look = pilot.getLookAngle().normalize();
			Vec3 spawn = pilot.getEyePosition().add(look.scale(1.8)).add(0.0, -0.4, 0.0);
			nuke.setPos(spawn.x, spawn.y, spawn.z);
			nuke.configure(pilot, look.scale(1.05).add(0.0, 0.22, 0.0));
			level.addFreshEntity(nuke);
		}
		level.playSound(null, pilot.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 2.0f, 1.2f);
		level.playSound(null, pilot.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 2.2f, 0.5f);
		pilot.sendOverlayMessage(Component.literal("§6§lЯДЕРНАЯ БОМБА ЗАПУЩЕНА!"));
	}
}
