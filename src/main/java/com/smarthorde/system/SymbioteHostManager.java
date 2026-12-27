package com.smarthorde.system;

import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.AutoTurretEntity;
import com.smarthorde.entity.CustomVehicleEntity;
import com.smarthorde.entity.CyborgWolfEntity;
import com.smarthorde.entity.LavaCruiserEntity;
import com.smarthorde.entity.LimbMechEntity;
import com.smarthorde.entity.MobileBaseEntity;
import com.smarthorde.entity.SilverBoardEntity;
import com.smarthorde.entity.SymbioteEntity;
import com.smarthorde.entity.SymbioteFxEntity;
import com.smarthorde.entity.TurretDroneEntity;
import com.smarthorde.entity.VenomHandEntity;
import com.smarthorde.entity.WarCommanderEntity;
import com.smarthorde.entity.boss.AncientBuilderEntity;
import com.smarthorde.entity.boss.KrakenEntity;
import com.smarthorde.entity.boss.SilverSurferEntity;
import com.smarthorde.network.SymbioteHostSyncPayload;
import com.smarthorde.registry.ModEntities;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Universal Symbiote Mob Possession System (works on EVERY real living mob in Minecraft!):
 * - Keeps the REAL mob alive (Pig, Chicken, Cow, Sheep, Villager, Guard, Spartan, Iron Golem, Spider, Creeper, etc.)!
 * - Tags it with "smarthorde_symbiote_host:<0..4>" so possession survives chunk unloads & server restarts!
 * - Syncs variant to all clients -> SymbioteMobLayer wraps the mob's EXACT real 3D model in a living animated
 *   liquid-slime shell + 4 thick scaled 3-segment curving back tentacles!
 * - Gives EVERY host (even passive Pigs & Chickens!) aggressive combat AI, leaps, +85..120 HP, +8 armor,
 *   kill-scaled uncapped world infection, and a 55% chance to release a live Symbiote when slain!
 */
public final class SymbioteHostManager {
	public static final String TAG_PREFIX = "smarthorde_symbiote_host:";
	private static final Identifier HP_MOD = SmartHordeMod.id("symbiote_host_hp");
	private static final Identifier ARMOR_MOD = SmartHordeMod.id("symbiote_host_armor");
	private static final Identifier DMG_MOD = SmartHordeMod.id("symbiote_host_dmg");
	private static final Identifier SPD_MOD = SmartHordeMod.id("symbiote_host_spd");

	private static final Map<UUID, Integer> ATTACK_CDS = new HashMap<>();
	private static final Map<UUID, Integer> LEAP_CDS = new HashMap<>();
	private static final Map<UUID, Integer> ABILITY_CDS = new HashMap<>();

	private SymbioteHostManager() {
	}

	public static void clear() {
		ATTACK_CDS.clear();
		LEAP_CDS.clear();
		ABILITY_CDS.clear();
	}

	public static boolean canPossess(LivingEntity le) {
		if (!(le instanceof Mob)) return false;
		if (le instanceof SymbioteEntity) return false;
		if (getHostVariant(le) >= 0) return false; // Already possessed!
		if (le instanceof LimbMechEntity || le instanceof CustomVehicleEntity || le instanceof MobileBaseEntity
				|| le instanceof LavaCruiserEntity || le instanceof AutoTurretEntity || le instanceof TurretDroneEntity
				|| le instanceof CyborgWolfEntity || le instanceof SilverBoardEntity) return false;
		if (le instanceof KrakenEntity || le instanceof AncientBuilderEntity
				|| le instanceof SilverSurferEntity || le instanceof WarCommanderEntity) return false;
		return true;
	}

	public static int getHostVariant(LivingEntity le) {
		for (String tag : le.entityTags()) {
			if (tag.startsWith(TAG_PREFIX)) {
				try {
					return Integer.parseInt(tag.substring(TAG_PREFIX.length()));
				} catch (Exception ignored) {}
			}
		}
		return -1;
	}

	public static void possess(ServerLevel sl, Mob host, int variant) {
		if (!host.isAlive() || getHostVariant(host) >= 0) return;
		variant = Math.max(0, Math.min(4, variant));
		host.addTag(TAG_PREFIX + variant);
		host.setPersistenceRequired();

		double hpBonus = switch (variant) {
			case SymbiotePlayerManager.VAR_RED -> 120.0;
			case SymbiotePlayerManager.VAR_GREEN -> 110.0;
			case SymbiotePlayerManager.VAR_WHITE -> 90.0;
			case SymbiotePlayerManager.VAR_PURPLE -> 85.0;
			default -> 95.0;
		};
		var hp = host.getAttribute(Attributes.MAX_HEALTH);
		if (hp != null) {
			hp.removeModifier(HP_MOD);
			hp.addPermanentModifier(new AttributeModifier(HP_MOD, hpBonus, AttributeModifier.Operation.ADD_VALUE));
			host.setHealth(host.getMaxHealth());
		}
		var armor = host.getAttribute(Attributes.ARMOR);
		if (armor != null) {
			armor.removeModifier(ARMOR_MOD);
			armor.addPermanentModifier(new AttributeModifier(ARMOR_MOD, variant == SymbiotePlayerManager.VAR_GREEN ? 10.0 : 8.0, AttributeModifier.Operation.ADD_VALUE));
		}
		var dmg = host.getAttribute(Attributes.ATTACK_DAMAGE);
		if (dmg != null) {
			dmg.removeModifier(DMG_MOD);
			dmg.addPermanentModifier(new AttributeModifier(DMG_MOD, variant == SymbiotePlayerManager.VAR_RED ? 10.0 : 7.0, AttributeModifier.Operation.ADD_VALUE));
		}
		var spd = host.getAttribute(Attributes.MOVEMENT_SPEED);
		if (spd != null) {
			spd.removeModifier(SPD_MOD);
			spd.addPermanentModifier(new AttributeModifier(SPD_MOD, 0.06, AttributeModifier.Operation.ADD_VALUE));
		}

		SymbioteEntity.GLOBAL_INFECTION_KILLS++;
		broadcast(sl, host.getId(), variant);
		sl.playSound(null, host.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.8f, 0.5f);
		sl.playSound(null, host.blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 1.15f, 0.9f);
		sl.sendParticles(new DustParticleOptions(SymbiotePlayerManager.variantColorHex(variant), 1.8f),
				host.getX(), host.getY() + host.getBbHeight() * 0.5, host.getZ(), 28, 0.55, 0.65, 0.55, 0.14);
	}

	public static void broadcast(ServerLevel sl, int entityId, int variant) {
		SymbioteHostSyncPayload pkt = new SymbioteHostSyncPayload(entityId, variant);
		for (ServerPlayer sp : sl.players()) {
			ServerPlayNetworking.send(sp, pkt);
		}
	}

	public static void onDeath(ServerLevel sl, LivingEntity dead) {
		int v = getHostVariant(dead);
		if (v < 0) return;
		broadcast(sl, dead.getId(), -1);
		ATTACK_CDS.remove(dead.getUUID());
		LEAP_CDS.remove(dead.getUUID());
		ABILITY_CDS.remove(dead.getUUID());
		// 55% chance the living Symbiote crawls out of the slain host looking for a new victim!
		if (sl.getRandom().nextFloat() < 0.55f) {
			SymbioteEntity free = ModEntities.SYMBIOTE.create(sl, EntitySpawnReason.CONVERSION);
			if (free != null) {
				free.setVariant(v);
				free.setPos(dead.getX(), dead.getY() + 0.4, dead.getZ());
				sl.addFreshEntity(free);
			}
		}
	}

	public static void tick(ServerLevel sl) {
		long gt = sl.getGameTime();
		if (sl.players().isEmpty()) return;

		for (ServerPlayer viewer : sl.players()) {
			for (Mob host : sl.getEntitiesOfClass(Mob.class, viewer.getBoundingBox().inflate(48.0), m -> m.isAlive() && getHostVariant(m) >= 0)) {
				int v = getHostVariant(host);
				if (gt % 20 == 0) {
					broadcast(sl, host.getId(), v);
				}

				// Run universal aggressive combat AI (works EVEN on possessed Pigs, Sheep, Chickens, Villagers!)
				LivingEntity target = findTarget(sl, host, v);
				if (target != null) {
					host.getLookControl().setLookAt(target, 30.0f, 30.0f);
					double dist = host.distanceTo(target);
					boolean handActive = VenomHandEntity.hasActiveHand(sl, host);
					if (gt % 6 == 0 && dist > 2.2 && !handActive) {
						host.getNavigation().moveTo(target, 1.32);
					}
					int abCd = ABILITY_CDS.getOrDefault(host.getUUID(), 80) - 1;
					if (abCd <= 0 && dist >= 3.5 && dist <= 13.0 && !handActive) {
						castHostAbility(sl, host, target, v);
						abCd = 130 + sl.getRandom().nextInt(51);
					}
					ABILITY_CDS.put(host.getUUID(), Math.max(0, abCd));

					int lcd = LEAP_CDS.getOrDefault(host.getUUID(), 0) - 1;
					if (lcd <= 0 && !handActive && dist >= 4.0 && dist <= 11.5 && host.onGround()) {
						lcd = v == SymbiotePlayerManager.VAR_PURPLE ? 40 : 68;
						Vec3 to = target.position().subtract(host.position()).normalize();
						host.setDeltaMovement(to.x * 0.82, 0.46, to.z * 0.82);
					}
					LEAP_CDS.put(host.getUUID(), Math.max(0, lcd));

					int acd = ATTACK_CDS.getOrDefault(host.getUUID(), 0) - 1;
					double reach = Math.max(2.3, host.getBbWidth() * 1.45 + 1.1);
					if (acd <= 0 && dist <= reach) {
						acd = 18;
						float dmg = v == SymbiotePlayerManager.VAR_RED ? 15.0f : 11.0f;
						target.hurtServer(sl, sl.damageSources().mobAttack(host), dmg);
						if (v == SymbiotePlayerManager.VAR_GREEN) {
							target.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1));
						} else if (v == SymbiotePlayerManager.VAR_RED) {
							target.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0));
						}
						sl.sendParticles(new DustParticleOptions(SymbiotePlayerManager.variantColorHex(v), 1.4f),
								target.getX(), target.getY() + 0.8, target.getZ(), 10, 0.3, 0.3, 0.3, 0.1);
						if (!target.isAlive() && v != SymbiotePlayerManager.VAR_WHITE) {
							SymbioteEntity.GLOBAL_INFECTION_KILLS++;
						}
					}
					ATTACK_CDS.put(host.getUUID(), Math.max(0, acd));
				}

				// Uncapped kill-scaled world infection from every possessed host mob!
				if (v != SymbiotePlayerManager.VAR_WHITE) {
					int kills = SymbioteEntity.GLOBAL_INFECTION_KILLS;
					int interval = kills >= 30 ? 20 : (kills >= 10 ? 38 : 65);
					if (gt % interval == 0) {
						int rad = kills >= 30 ? 3 : (kills >= 10 ? 2 : 1);
						BlockPos p = host.blockPosition().below().offset(
								sl.getRandom().nextInt(rad * 2 + 1) - rad,
								sl.getRandom().nextInt(3) - 1,
								sl.getRandom().nextInt(rad * 2 + 1) - rad);
						if (sl.isLoaded(p)) {
							BlockState st = sl.getBlockState(p);
							if (st.is(Blocks.GRASS_BLOCK) || st.is(Blocks.DIRT) || st.is(Blocks.SAND) || st.is(Blocks.STONE) || st.is(Blocks.COBBLESTONE)) {
								sl.setBlock(p, sl.getRandom().nextFloat() < 0.72f ? Blocks.SCULK.defaultBlockState() : Blocks.OBSIDIAN.defaultBlockState(), 2);
							}
						}
					}
				} else if (gt % 40 == 0) {
					BlockPos p = host.blockPosition().below();
					if (sl.isLoaded(p) && sl.getBlockState(p).is(Blocks.SCULK)) {
						sl.setBlock(p, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
					}
				}

				// Faint dripping alien slime particles
				if (gt % 8 == 0) {
					sl.sendParticles(new DustParticleOptions(SymbiotePlayerManager.variantColorHex(v), 1.0f),
							host.getX(), host.getY() + host.getBbHeight() * 0.55, host.getZ(), 1, 0.35, 0.35, 0.35, 0.02);
				}
			}
		}
	}

	private static void castHostAbility(ServerLevel sl, Mob host, LivingEntity target, int v) {
		Vec3 eye = host.getEyePosition();
		Vec3 dir = target.getEyePosition().subtract(eye);
		dir = dir.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.0, 1.0) : dir.normalize();
		float fxScale = 0.72f;

		if (v == SymbiotePlayerManager.VAR_BLACK) {
			int mode = sl.getRandom().nextFloat() < 0.60f ? VenomHandEntity.MODE_CRUSH : VenomHandEntity.MODE_SPIN_THROW;
			float handScale = Mth.clamp(host.getBbHeight() * 0.58f, 0.72f, 1.35f);
			VenomHandEntity.spawn(sl, host, target, dir, mode, v, handScale, true);
			return;
		}
		if (v == SymbiotePlayerManager.VAR_RED) {
			host.setDeltaMovement(dir.scale(0.85).add(0.0, 0.24, 0.0));
			SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_RED_BLADE_STORM, host,
					host.position().add(0.0, host.getBbHeight() * 0.55, 0.0), dir, 26, fxScale, 0);
			sl.playSound(null, host.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.5f, 0.72f);
			for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, host.getBoundingBox().inflate(4.2), LivingEntity::isAlive)) {
				if (hit == host || !VenomHandEntity.canGrab(host, hit, v)) continue;
				hit.hurtServer(sl, sl.damageSources().mobAttack(host), 11.0f);
				hit.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1));
			}
			return;
		}
		if (v == SymbiotePlayerManager.VAR_GREEN) {
			Vec3 right = new Vec3(-dir.z, 0.0, dir.x);
			right = right.lengthSqr() < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : right.normalize();
			Vec3 origin = eye.add(dir.scale(0.7));
			sl.playSound(null, host.blockPosition(), SoundEvents.SPLASH_POTION_THROW, SoundSource.HOSTILE, 1.3f, 0.72f);
			for (int g = 0; g < 2; g++) {
				Vec3 d = dir.add(right.scale(g == 0 ? 0.0 : 0.18)).normalize();
				SymbioteFxEntity.spawnAcidGlob(sl, host, origin, d.scale(0.95).add(0.0, 0.26, 0.0), fxScale, g == 0, 8.0f, 1);
			}
			return;
		}
		if (v == SymbiotePlayerManager.VAR_WHITE) {
			host.heal(8.0f);
			SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_WHITE_PURIFY_NOVA, host,
					host.position().add(0.0, 0.1, 0.0), new Vec3(0.0, 1.0, 0.0), 36, fxScale, 0);
			sl.playSound(null, host.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.2f, 1.4f);
			for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, host.getBoundingBox().inflate(5.5), LivingEntity::isAlive)) {
				if (hit == host) continue;
				if ((hit instanceof SymbioteEntity s && s.getVariant() != SymbiotePlayerManager.VAR_WHITE)
						|| (getHostVariant(hit) >= 0 && getHostVariant(hit) != SymbiotePlayerManager.VAR_WHITE)) {
					hit.hurtServer(sl, sl.damageSources().magic(), 24.0f);
				}
			}
			return;
		}
		// PURPLE (PHANTOM)
		SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_PURPLE_VOID_RIFT, host,
				host.position().add(0.0, host.getBbHeight() * 0.55, 0.0), dir, 30, fxScale, 0);
		Vec3 tLook = target.getLookAngle();
		Vec3 flatBack = new Vec3(tLook.x, 0.0, tLook.z);
		flatBack = flatBack.lengthSqr() < 1.0E-4 ? dir : flatBack.normalize();
		Vec3 back = target.position().subtract(flatBack.scale(1.5));
		host.teleportTo(back.x, target.getY(), back.z);
		SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_PURPLE_VOID_RIFT, host,
				back.add(0.0, host.getBbHeight() * 0.55, 0.0), flatBack, 30, fxScale * 1.05f, 1);
		target.hurtServer(sl, sl.damageSources().mobAttack(host), 12.0f);
		sl.playSound(null, target.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.3f, 1.2f);
	}

	private static LivingEntity findTarget(ServerLevel sl, Mob host, int v) {
		LivingEntity best = null;
		double bestSq = 24.0 * 24.0;
		for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, host.getBoundingBox().inflate(24.0), LivingEntity::isAlive)) {
			if (le == host) continue;
			if (le instanceof Player p && (p.isCreative() || p.isSpectator())) continue;
			int otherV = getHostVariant(le);
			if (v == SymbiotePlayerManager.VAR_WHITE) {
				if (otherV < 0 && !(le instanceof SymbioteEntity s && s.getVariant() != SymbiotePlayerManager.VAR_WHITE)) continue;
				if (otherV == SymbiotePlayerManager.VAR_WHITE) continue;
			} else {
				if (otherV == v || (le instanceof SymbioteEntity s && s.getVariant() == v)) continue;
			}
			double dSq = le.distanceToSqr(host);
			if (dSq < bestSq) {
				bestSq = dSq;
				best = le;
			}
		}
		return best;
	}
}