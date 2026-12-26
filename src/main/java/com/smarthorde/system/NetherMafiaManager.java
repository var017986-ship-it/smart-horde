package com.smarthorde.system;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Strider;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Nether Piglin Mafia ("Пиглины-Охотники"):
 * - If a survival player enters/stays in the Nether WITHOUT wearing ANY piece of gold armor:
 *   1. Nearby Piglins immediately turn hostile and call reinforcements.
 *   2. Periodically summons 2 Strider-mounted Piglin Hunters (crossbow + golden sword).
 *   3. Piglins throw flaming Chain Harpoons from 6..26 blocks away to yank players off bridges!
 */
public final class NetherMafiaManager {
	private static final Map<UUID, Long> REINFORCE_CD = new HashMap<>();
	private static final Map<UUID, Long> HARPOON_CD = new HashMap<>();

	private NetherMafiaManager() {
	}

	public static void clear() {
		REINFORCE_CD.clear();
		HARPOON_CD.clear();
	}

	public static void tick(ServerLevel level) {
		if (level.dimension() != Level.NETHER || level.getGameTime() % 20 != 0) {
			return;
		}
		long now = level.getGameTime();

		for (ServerPlayer player : level.players()) {
			if (!player.isAlive() || player.isCreative() || player.isSpectator()) {
				continue;
			}
			if (isWearingAnyGold(player)) {
				continue;
			}

			var piglins = level.getEntitiesOfClass(Piglin.class, player.getBoundingBox().inflate(28.0), p -> p.isAlive() && !p.isNoAi());
			if (piglins.isEmpty()) {
				continue;
			}

			UUID pid = player.getUUID();
			for (Piglin piglin : piglins) {
				if (piglin.getTarget() == null) {
					piglin.setTarget(player);
				}
			}

			// 1. Chain Harpoon pull from a Piglin 6..26 blocks away!
			if (now >= HARPOON_CD.getOrDefault(pid, 0L)) {
				Piglin shooter = null;
				for (Piglin p : piglins) {
					double d = p.distanceTo(player);
					if (d >= 6.0 && d <= 26.0 && p.hasLineOfSight(player)) {
						shooter = p;
						break;
					}
				}
				if (shooter != null) {
					HARPOON_CD.put(pid, now + 120L); // 6s cooldown
					throwPiglinHarpoon(level, shooter, player);
				}
			}

			// 2. Summon 2 Strider-mounted Piglin Hunters every 45s!
			if (now >= REINFORCE_CD.getOrDefault(pid, 0L) && piglins.size() < 10) {
				REINFORCE_CD.put(pid, now + 900L);
				spawnStriderHunters(level, player);
			}
		}
	}

	private static boolean isWearingAnyGold(ServerPlayer player) {
		return player.getItemBySlot(EquipmentSlot.HEAD).is(Items.GOLDEN_HELMET)
				|| player.getItemBySlot(EquipmentSlot.CHEST).is(Items.GOLDEN_CHESTPLATE)
				|| player.getItemBySlot(EquipmentSlot.LEGS).is(Items.GOLDEN_LEGGINGS)
				|| player.getItemBySlot(EquipmentSlot.FEET).is(Items.GOLDEN_BOOTS);
	}

	private static void throwPiglinHarpoon(ServerLevel level, Piglin shooter, ServerPlayer target) {
		Vec3 from = shooter.getEyePosition();
		Vec3 to = target.getEyePosition();
		Vec3 diff = from.subtract(to);
		double len = Math.max(0.1, diff.length());
		for (double d = 0.7; d < len; d += 0.85) {
			Vec3 pt = to.add(diff.scale(d / len));
			level.sendParticles(ParticleTypes.CRIT, pt.x, pt.y, pt.z, 1, 0, 0, 0, 0);
			level.sendParticles(ParticleTypes.FLAME, pt.x, pt.y, pt.z, 1, 0.04, 0.04, 0.04, 0.01);
		}
		Vec3 pull = diff.normalize().scale(Math.min(1.65, 0.85 + len * 0.05));
		Vec3 yank = new Vec3(pull.x, 0.42, pull.z);
		target.setDeltaMovement(yank);
		target.connection.send(new ClientboundSetEntityMotionPacket(target.getId(), yank));
		target.hurtServer(level, level.damageSources().mobAttack(shooter), 3.0f);
		level.playSound(null, shooter.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.HOSTILE, 1.8f, 0.65f);
		level.playSound(null, target.blockPosition(), SoundEvents.CHAIN_PLACE, SoundSource.HOSTILE, 1.8f, 0.7f);
	}

	private static void spawnStriderHunters(ServerLevel level, ServerPlayer player) {
		level.playSound(null, player.blockPosition(), SoundEvents.PIGLIN_ANGRY, SoundSource.HOSTILE, 2.2f, 0.6f);
		for (int side = -1; side <= 1; side += 2) {
			double angle = level.getRandom().nextDouble() * Math.PI * 2.0;
			int sx = player.blockPosition().getX() + (int) Math.round(Math.cos(angle) * (10.0 + side * 2.0));
			int sz = player.blockPosition().getZ() + (int) Math.round(Math.sin(angle) * (10.0 + side * 2.0));
			int sy = player.blockPosition().getY();
			BlockPos pos = new BlockPos(sx, sy, sz);
			for (int dy = 4; dy >= -4; dy--) {
				BlockPos cand = pos.above(dy);
				if (level.getBlockState(cand).isAir() && (!level.getBlockState(cand.below()).isAir() || !level.getFluidState(cand.below()).isEmpty())) {
					pos = cand;
					break;
				}
			}

			Strider strider = EntityTypes.STRIDER.create(level, EntitySpawnReason.EVENT);
			Piglin hunter = EntityTypes.PIGLIN.create(level, EntitySpawnReason.EVENT);
			if (strider != null && hunter != null) {
				strider.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
				hunter.setPos(pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5);
				hunter.setImmuneToZombification(true);
				hunter.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(side < 0 ? Items.CROSSBOW : Items.GOLDEN_SWORD));
				hunter.setTarget(player);
				level.addFreshEntity(strider);
				level.addFreshEntity(hunter);
				hunter.startRiding(strider, true, false);
				level.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 16, 0.5, 0.4, 0.5, 0.08);
			}
		}
	}
}
