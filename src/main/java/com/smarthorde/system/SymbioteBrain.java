package com.smarthorde.system;

import com.smarthorde.entity.AutoTurretEntity;
import com.smarthorde.entity.CustomVehicleEntity;
import com.smarthorde.entity.CyborgWolfEntity;
import com.smarthorde.entity.LavaCruiserEntity;
import com.smarthorde.entity.LimbMechEntity;
import com.smarthorde.entity.MobileBaseEntity;
import com.smarthorde.entity.SymbioteEntity;
import com.smarthorde.entity.SymbioteFxEntity;
import com.smarthorde.entity.SymbioteLimbEntity;
import com.smarthorde.entity.TurretDroneEntity;
import com.smarthorde.entity.VenomHandEntity;
import com.smarthorde.entity.meme.BuffVillagerEntity;
import com.smarthorde.entity.meme.SpartanVillagerEntity;
import com.smarthorde.entity.meme.VillageGuardEntity;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerLookAtPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEgg;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Situational Tactical AI Brain for autonomous Symbiote takeover (and White Anti-Venom rescue):
 * - Real hotbar usage: Totem swap to offhand, Water Bucket extinguish, healing apples/potions/food,
 *   best melee weapon switching (with ClientboundSetHeldSlotPacket), Ender Pearls, Bow/Snowball/Egg/Fire Charge,
 *   and real building-block pillaring out of pits!
 * - Dynamic 3D limbs via SymbioteLimbEntity: Venom Fist Slam, Carnage Axes, Toxin Cannon, Anti-Venom Wings,
 *   Phantom Scythes, Armor Cocoon, Tree/Wall/Roof Grapple Parkour, and Devour/Bite Maw healing!
 * - Distinct per-variant personalities across all 11 symbiote species (0..10 via SymbioteSpecies).
 */
public final class SymbioteBrain {
	private static final class BrainState {
		int cocoonCd = 0;
		int fistCd = 0;
		int devourCd = 0;
		int grappleCd = 0;
		int handCd = 0;
		int fxCd = 0;
		int itemCd = 0;
		int pearlCd = 0;
		int blockCd = 0;
		int shieldCd = 0;
		int meleeCd = 0;
		int rangedCd = 0;
		int waterCd = 0;
		int heldSlotLock = 0;
		int whiteSaveCd = 0;
		int weaponMode = 0;

		void tickDown() {
			if (cocoonCd > 0) cocoonCd--;
			if (fistCd > 0) fistCd--;
			if (devourCd > 0) devourCd--;
			if (grappleCd > 0) grappleCd--;
			if (handCd > 0) handCd--;
			if (fxCd > 0) fxCd--;
			if (itemCd > 0) itemCd--;
			if (pearlCd > 0) pearlCd--;
			if (blockCd > 0) blockCd--;
			if (shieldCd > 0) shieldCd--;
			if (meleeCd > 0) meleeCd--;
			if (rangedCd > 0) rangedCd--;
			if (waterCd > 0) waterCd--;
			if (heldSlotLock > 0) heldSlotLock--;
			if (whiteSaveCd > 0) whiteSaveCd--;
		}
	}

	private static final Map<UUID, BrainState> STATES = new HashMap<>();

	private SymbioteBrain() {
	}

	public static void clear() {
		STATES.clear();
	}

	public static void reset(UUID playerId) {
		if (playerId != null) {
			STATES.remove(playerId);
		}
	}

	private static BrainState state(UUID id) {
		return STATES.computeIfAbsent(id, k -> new BrainState());
	}

	/**
	 * White (Anti-Venom) passive guardian: never hijacks player or turns hostile,
	 * automatically fires Radiant Wings + Protective Cocoon when HP drops below 22%.
	 */
	public static void tickWhiteGuardian(ServerLevel sl, ServerPlayer sp) {
		BrainState s = state(sp.getUUID());
		s.tickDown();
		if (sp.isCreative() || sp.isSpectator() || !sp.isAlive()) return;
		float hpFrac = sp.getHealth() / Math.max(1.0f, sp.getMaxHealth());
		if (hpFrac < 0.20f) {
			tryEquipTotem(sl, sp);
		}
		if (hpFrac < 0.22f && s.whiteSaveCd <= 0) {
			s.whiteSaveCd = 240;
			if (sp.isOnFire() || sp.isInLava()) {
				tryExtinguishWithWater(sl, sp, s);
				sp.clearFire();
			}
			sp.heal(12.0f);
			sp.removeEffect(MobEffects.POISON);
			sp.removeEffect(MobEffects.WITHER);
			SymbioteLimbEntity.spawn(sl, sp, SymbiotePlayerManager.VAR_WHITE,
					SymbioteLimbEntity.KIND_ANTI_VENOM_WINGS, sp.getEyePosition(), null, 48, 1.15f);
			SymbioteLimbEntity.spawn(sl, sp, SymbiotePlayerManager.VAR_WHITE,
					SymbioteLimbEntity.KIND_ARMOR_COCOON, sp.position().add(0.0, 1.0, 0.0), null, 56, 1.12f);
			SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_WHITE_PURIFY_NOVA, sp,
					sp.position().add(0.0, 0.1, 0.0), new Vec3(0.0, 1.0, 0.0), 36, 1.08f, 0);
			sl.playSound(null, sp.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.8f, 1.4f);
			sp.sendOverlayMessage(Component.literal("§f[Анти-Веном] §aЭкстренная защита: Крылья и Кокон!"));
		}
	}

	/**
	 * Full situational tactical AI takeover for Black / Red / Green / Purple Symbiotes.
	 */
	public static void tickTakeover(ServerLevel sl, ServerPlayer sp, int variant, int berserkTicks) {
		if (!sp.isAlive() || sp.isSpectator()) return;
		if (variant == SymbiotePlayerManager.VAR_WHITE) {
			tickWhiteGuardian(sl, sp);
			return;
		}

		BrainState s = state(sp.getUUID());
		s.tickDown();

		float hpFrac = sp.getHealth() / Math.max(1.0f, sp.getMaxHealth());
		DustParticleOptions dust = new DustParticleOptions(SymbioteSpecies.colorHex(variant), 1.65f);
		if (berserkTicks % 4 == 0) {
			sl.sendParticles(dust, sp.getX(), sp.getY() + 1.0, sp.getZ(), 6, 0.45, 0.55, 0.45, 0.08);
		}

		// Personality tuning across all 11 symbiote species
		final float cocoonThreshold = switch (variant) {
			case SymbioteSpecies.VAR_RED -> 0.15f;
			case SymbioteSpecies.VAR_PHAGE -> 0.18f;
			case SymbioteSpecies.VAR_TOXIN -> 0.20f;
			case SymbioteSpecies.VAR_SCREAM, SymbioteSpecies.VAR_SCORN -> 0.26f;
			case SymbioteSpecies.VAR_GREEN -> 0.28f;
			case SymbioteSpecies.VAR_HYBRID -> 0.30f;
			case SymbioteSpecies.VAR_PURPLE -> 0.32f;
			case SymbioteSpecies.VAR_RIOT -> 0.35f;
			default -> 0.24f;
		};
		final float devourThreshold = switch (variant) {
			case SymbioteSpecies.VAR_RED -> 0.45f;
			case SymbioteSpecies.VAR_RIOT -> 0.50f;
			case SymbioteSpecies.VAR_TOXIN -> 0.55f;
			case SymbioteSpecies.VAR_HYBRID -> 0.62f;
			case SymbioteSpecies.VAR_PURPLE -> 0.70f;
			default -> 0.60f;
		};
		final int cocoonCdMax = switch (variant) {
			case SymbioteSpecies.VAR_RED, SymbioteSpecies.VAR_PHAGE -> 210;
			case SymbioteSpecies.VAR_RIOT -> 115;
			case SymbioteSpecies.VAR_PURPLE, SymbioteSpecies.VAR_HYBRID -> 140;
			default -> 170;
		};
		final double moveSpeed = switch (variant) {
			case SymbioteSpecies.VAR_SCREAM -> 0.84;
			case SymbioteSpecies.VAR_PHAGE -> 0.82;
			case SymbioteSpecies.VAR_TOXIN -> 0.80;
			case SymbioteSpecies.VAR_RED, SymbioteSpecies.VAR_HYBRID -> 0.78;
			case SymbioteSpecies.VAR_GREEN -> 0.68;
			case SymbioteSpecies.VAR_PURPLE, SymbioteSpecies.VAR_RIOT -> 0.66;
			default -> 0.72;
		};

		// 1. EMERGENCY HOTBAR: Totem of Undying into offhand (HP < 20%)
		if (hpFrac < 0.20f) {
			tryEquipTotem(sl, sp);
		}

		// 2. EMERGENCY: On Fire / In Lava (respects per-species fireMult!)
		if ((sp.isOnFire() || sp.isInLava()) && SymbioteSpecies.fireMult(variant) >= 1.5f) {
			tryExtinguishWithWater(sl, sp, s);
			if (s.cocoonCd <= 0 && !SymbioteLimbEntity.isCocoonProtected(sp.getUUID())) {
				SymbioteLimbEntity.spawn(sl, sp, variant, SymbioteLimbEntity.KIND_ARMOR_COCOON,
						sp.position().add(0.0, 1.0, 0.0), null, 56, 1.12f);
				s.cocoonCd = cocoonCdMax;
				sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.6f, 0.5f);
			}
			if (s.grappleCd <= 0) {
				Vec3 escapeAnchor = findSafeEscapeAnchor(sl, sp);
				if (escapeAnchor != null) {
					fireGrapple(sl, sp, variant, escapeAnchor, 0.95, 0.62);
					s.grappleCd = 55;
				}
			}
		}

		// Gather tactical battlefield awareness
		List<LivingEntity> threats = new ArrayList<>();
		LivingEntity target = null;
		double bestScore = Double.MAX_VALUE;
		boolean rangedNearby = false;
		for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(26.0), LivingEntity::isAlive)) {
			if (!isValidTarget(sp, variant, le)) continue;
			double dist = le.distanceTo(sp);
			if (dist <= 8.5) {
				threats.add(le);
			}
			if (dist <= 22.0 && isRangedThreat(le)) {
				rangedNearby = true;
			}
			boolean combatant = isCombatant(le);
			double weight = combatant ? 0.52 : (hpFrac < devourThreshold && !SymbioteLimbEntity.isBossExcluded(le) ? 0.78 : 1.5);
			double score = dist * weight;
			if (score < bestScore) {
				bestScore = score;
				target = le;
			}
		}
		int enemiesNear = threats.size();
		Vec3 crowdCenter = computeCrowdCenter(threats, target);

		// 3. CRITICAL HP / UNDER ARROW FIRE -> Protective 3D Cocoon + Eat/Drink!
		boolean cocooned = SymbioteLimbEntity.isCocoonProtected(sp.getUUID());
		if (hpFrac < cocoonThreshold || (rangedNearby && hpFrac < cocoonThreshold + 0.14f)) {
			if (s.cocoonCd <= 0 && !cocooned) {
				SymbioteLimbEntity.spawn(sl, sp, variant, SymbioteLimbEntity.KIND_ARMOR_COCOON,
						sp.position().add(0.0, 1.0, 0.0), null, 56, 1.12f);
				s.cocoonCd = cocoonCdMax;
				cocooned = true;
				sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.8f, 0.45f);
				sl.sendParticles(dust, sp.getX(), sp.getY() + 1.0, sp.getZ(), 22, 0.7, 0.8, 0.7, 0.12);
			}
			if (cocooned && s.itemCd <= 0) {
				tryEatHealingItem(sl, sp, s);
			}
		}

		// 4. DEVOUR / BITE-TO-HEAL (non-boss victim within 12 blks)
		if (hpFrac < devourThreshold && s.devourCd <= 0) {
			// If Black is already choking a non-boss target in VenomHand, combo straight into Devour!
			if (variant == SymbiotePlayerManager.VAR_BLACK && VenomHandEntity.hasActiveHand(sp.getUUID())) {
				if (VenomHandEntity.tryDevourHeld(sl, sp)) {
					s.devourCd = 95;
					s.handCd = 42;
					return;
				}
			}
			LivingEntity prey = findBestDevourPrey(sl, sp, variant, hpFrac < 0.40f);
			if (prey != null) {
				double preyDist = prey.distanceTo(sp);
				aimAtEntity(sp, prey);
				if (preyDist <= 5.2) {
					SymbioteLimbEntity.spawn(sl, sp, variant, SymbioteLimbEntity.KIND_DEVOUR_MAW,
							prey.getEyePosition(), prey, 22, 1.15f);
					s.devourCd = variant == SymbiotePlayerManager.VAR_RED ? 75 : 105;
					sl.playSound(null, prey.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 2.0f, 0.42f);
					tickHotbar(sl, sp, s, hpFrac, preyDist, enemiesNear);
					return;
				} else if (preyDist <= 12.5) {
					if (s.grappleCd <= 0) {
						fireGrapple(sl, sp, variant, prey.getEyePosition(), 1.25, 0.36);
						s.grappleCd = 46;
					} else if (variant == SymbiotePlayerManager.VAR_BLACK && s.handCd <= 0
							&& !VenomHandEntity.hasActiveHand(sl, sp)) {
						Vec3 aim = prey.getEyePosition().subtract(sp.getEyePosition()).normalize();
						VenomHandEntity hand = VenomHandEntity.spawn(sl, sp, prey, aim,
								VenomHandEntity.MODE_CRUSH, variant, 1.15f, true);
						if (hand != null) s.handCd = hand.isDry() ? 24 : 52;
					}
					target = prey;
				}
			}
		}

		// No combat targets left -> still top up HP with hotbar food/heal if hurt!
		if (target == null) {
			tickHotbar(sl, sp, s, hpFrac, 99.0, 0);
			return;
		}

		double dist = Math.sqrt(sp.distanceToSqr(target));
		Vec3 eye = sp.getEyePosition();
		Vec3 aimPos = target.getEyePosition();
		Vec3 diff = aimPos.subtract(eye);
		Vec3 look = diff.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.0, 1.0) : diff.normalize();
		double horiz = Math.max(0.05, Math.hypot(diff.x, diff.z));
		Vec3 flatDir = new Vec3(diff.x / horiz, 0.0, diff.z / horiz);

		// Aim-lock smoothly onto target
		aimAtEntity(sp, target);

		// 5. STUCK IN PIT / WALL -> Grapple tree/roof/ledge or pillar with real hotbar block!
		boolean heightGap = target.getY() - sp.getY() >= 3.0;
		if (sp.horizontalCollision || heightGap) {
			if (s.grappleCd <= 0) {
				Vec3 anchor = findParkourOrPitAnchor(sl, sp, target, 5.0, 16.0, 1.5, 11.0);
				if (anchor != null) {
					fireGrapple(sl, sp, variant, anchor, 1.15, 0.72);
					s.grappleCd = 42;
				}
			}
			if (s.grappleCd < 38 && s.blockCd <= 0 && sp.onGround() && sp.horizontalCollision) {
				if (tryPillarUp(sl, sp, s)) {
					s.blockCd = 16;
				}
			}
		}

		boolean shielded = target instanceof VillageGuardEntity || target instanceof SpartanVillagerEntity
				|| target instanceof BuffVillagerEntity || (target instanceof Player tp && tp.isBlocking());
		boolean tanky = shielded || target.getMaxHealth() >= 45.0f;

		// 6. CROWD CONTROL (>= 3 enemies within 8.5 blks)
		if (enemiesNear >= 3) {
			if (variant == SymbioteSpecies.VAR_BLACK) {
				if (!VenomHandEntity.hasActiveHand(sl, sp) && s.handCd <= 0 && dist <= 13.5) {
					VenomHandEntity hand = VenomHandEntity.spawn(sl, sp, target, look,
							VenomHandEntity.MODE_SPIN_THROW, variant, 1.22f, true);
					if (hand != null) s.handCd = hand.isDry() ? 24 : 58;
				} else if (s.fistCd <= 0 && dist <= 5.8) {
					spawnVenomFist(sl, sp, variant, crowdCenter, target, 1.25f);
					s.fistCd = 68;
				}
			} else if (variant == SymbioteSpecies.VAR_RED && s.fxCd <= 0) {
				castRedCarnageAxes(sl, sp, target, look, 1.2f);
				s.fxCd = 34;
			} else if (variant == SymbioteSpecies.VAR_GREEN && s.fxCd <= 0) {
				castLasherMultiWhip(sl, sp, variant, 7.0, 18.0f);
				s.fxCd = 34;
			} else if (variant == SymbioteSpecies.VAR_PURPLE && s.fxCd <= 0) {
				Vec3 cDir = crowdCenter.subtract(eye);
				cDir = cDir.lengthSqr() < 1.0E-4 ? look : cDir.normalize();
				castAgonyAcidMortar(sl, sp, target, cDir, 1.18f);
				s.fxCd = 42;
			} else if (variant == SymbioteSpecies.VAR_TOXIN && s.fxCd <= 0) {
				castToxinWeaponStrike(sl, sp, target, look, s.weaponMode);
				s.weaponMode = (s.weaponMode + 1) % 3;
				s.fxCd = 32;
			} else if (variant == SymbioteSpecies.VAR_SCREAM && s.fxCd <= 0) {
				castScreamHairSnare(sl, sp, target, look, true);
				s.fxCd = 32;
			} else if (variant == SymbioteSpecies.VAR_RIOT && s.fistCd <= 0) {
				castRiotHammerSlam(sl, sp, crowdCenter, target, 1.32f);
				s.fistCd = 60;
			} else if (variant == SymbioteSpecies.VAR_PHAGE && s.fxCd <= 0) {
				castPhageSawFlurry(sl, sp, look, true);
				s.fxCd = 28;
			} else if (variant == SymbioteSpecies.VAR_SCORN && s.fxCd <= 0) {
				castScornCyberShock(sl, sp, look, false);
				s.fxCd = 40;
			} else if (variant == SymbioteSpecies.VAR_HYBRID && s.fxCd <= 0) {
				castHybridFourInOne(sl, sp, target, look);
				s.fxCd = 44;
			}
		}

		// 7. TANKY / SHIELDED ENEMY CLOSE (dist <= 5.0)
		if (dist <= 5.0 && tanky) {
			if ((variant == SymbioteSpecies.VAR_BLACK || variant == SymbioteSpecies.VAR_RIOT) && s.fistCd <= 0) {
				if (variant == SymbioteSpecies.VAR_RIOT) {
					castRiotHammerSlam(sl, sp, target.position(), target, 1.32f);
				} else {
					spawnVenomFist(sl, sp, variant, target.position(), target, 1.2f);
				}
				s.fistCd = variant == SymbioteSpecies.VAR_RIOT ? 58 : 70;
			} else if (variant == SymbioteSpecies.VAR_RED && s.fxCd <= 0) {
				castRedCarnageAxes(sl, sp, target, look, 1.15f);
				s.fxCd = 32;
			} else if (variant == SymbioteSpecies.VAR_GREEN && s.fxCd <= 0) {
				castLasherMultiWhip(sl, sp, variant, 7.0, 18.0f);
				s.fxCd = 32;
			} else if (variant == SymbioteSpecies.VAR_PURPLE) {
				if (s.fxCd <= 0) {
					castAgonyAcidMortar(sl, sp, target, look, 1.15f);
					s.fxCd = 40;
				}
				if (enemiesNear >= 2 && s.shieldCd <= 0) {
					SymbiotePlayerManager.buildTempWall(sl, sp, flatDir, Blocks.SLIME_BLOCK.defaultBlockState(), 100);
					s.shieldCd = 120;
				}
			} else if (variant == SymbioteSpecies.VAR_PHAGE && s.fxCd <= 0) {
				castPhageSawFlurry(sl, sp, look, false);
				s.fxCd = 26;
			} else if (variant == SymbioteSpecies.VAR_TOXIN && s.fxCd <= 0) {
				castToxinWeaponStrike(sl, sp, target, look, 2);
				s.fxCd = 40;
			} else if (variant == SymbioteSpecies.VAR_SCORN && s.fxCd <= 0) {
				castScornCyberShock(sl, sp, look, false);
				s.fxCd = 40;
			} else if (variant == SymbioteSpecies.VAR_HYBRID && s.fxCd <= 0) {
				castHybridFourInOne(sl, sp, target, look);
				s.fxCd = 44;
			} else if (s.fistCd <= 0 && sl.getRandom().nextFloat() < 0.08f) {
				spawnVenomFist(sl, sp, variant, target.position(), target, 1.1f);
				s.fistCd = 150;
			}
		}

		// 8. TREE / ROOF / PARKOUR CHASE & RANGED FLANKING
		boolean facingRanged = isRangedThreat(target) || rangedNearby;
		if (dist > 9.5 || facingRanged) {
			if (facingRanged && s.shieldCd <= 0 && dist >= 5.0 && !SymbioteSpecies.isArrowImmune(variant)) {
				SymbiotePlayerManager.buildTempWall(sl, sp, flatDir,
						(variant == SymbioteSpecies.VAR_GREEN || variant == SymbioteSpecies.VAR_PURPLE)
								? Blocks.SLIME_BLOCK.defaultBlockState()
								: Blocks.OBSIDIAN.defaultBlockState(),
						90);
				s.shieldCd = 130;
			}
			if (s.grappleCd <= 0 && dist > 6.5) {
				Vec3 anchor = findParkourOrPitAnchor(sl, sp, target, 6.0, 18.0, 2.0, 10.0);
				if (anchor != null) {
					fireGrapple(sl, sp, variant, anchor, 1.32, 0.56);
					s.grappleCd = (variant == SymbioteSpecies.VAR_SCREAM || variant == SymbioteSpecies.VAR_TOXIN) ? 46 : 62;
				}
			}
			if (dist > 14.0 && s.pearlCd <= 0) {
				if (tryThrowEnderPearl(sl, sp, target, s)) {
					s.pearlCd = 110;
				}
			}
			if (dist > 13.0 && (target.getY() - sp.getY() > 3.5 || sp.horizontalCollision) && s.rangedCd <= 0) {
				if (tryFireHotbarRanged(sl, sp, target, s)) {
					s.rangedCd = 32;
				}
			}
		}

		// 9. SMART HOTBAR WEAPON & HEAL SELECTION
		tickHotbar(sl, sp, s, hpFrac, dist, enemiesNear);

		// 10. VARIANT COMBAT ABILITIES, GRAB->DEVOUR COMBO & MOVEMENT
		switch (variant) {
			case SymbioteSpecies.VAR_BLACK -> {
				if (s.handCd <= 0 && dist <= 13.5 && !VenomHandEntity.hasActiveHand(sl, sp)) {
					boolean useThrow = enemiesNear >= 2 || shielded;
					VenomHandEntity hand = VenomHandEntity.spawn(sl, sp, target, look,
							useThrow ? VenomHandEntity.MODE_SPIN_THROW : VenomHandEntity.MODE_CRUSH,
							variant, 1.15f, true);
					if (hand != null) s.handCd = hand.isDry() ? 24 : (useThrow ? 56 : 62);
				}
			}
			case SymbioteSpecies.VAR_RED -> {
				if (s.fxCd <= 0) {
					if (dist <= 7.5) {
						castRedCarnageAxes(sl, sp, target, look, 1.12f);
						s.fxCd = 30;
					} else if (dist <= 18.0) {
						castRedDartVolley(sl, sp, look);
						s.fxCd = 34;
					}
				}
			}
			case SymbioteSpecies.VAR_GREEN -> {
				if (s.fxCd <= 0 && dist <= 7.0) {
					castLasherMultiWhip(sl, sp, variant, 7.0, 18.0f);
					s.fxCd = 32;
				}
			}
			case SymbioteSpecies.VAR_PURPLE -> {
				if (s.fxCd <= 0 && dist <= 18.0) {
					castAgonyAcidMortar(sl, sp, target, look, 1.1f);
					s.fxCd = 42;
				}
			}
			case SymbioteSpecies.VAR_TOXIN -> {
				if (s.fxCd <= 0 && dist <= 11.0) {
					castToxinWeaponStrike(sl, sp, target, look, s.weaponMode);
					s.weaponMode = (s.weaponMode + 1) % 3;
					s.fxCd = 30;
				}
			}
			case SymbioteSpecies.VAR_SCREAM -> {
				if (s.fxCd <= 0 && dist <= 16.0) {
					castScreamHairSnare(sl, sp, target, look, false);
					s.fxCd = 32;
				}
			}
			case SymbioteSpecies.VAR_RIOT -> {
				if (s.fistCd <= 0 && dist <= 6.2) {
					castRiotHammerSlam(sl, sp, target.position(), target, 1.28f);
					s.fistCd = 58;
				}
			}
			case SymbioteSpecies.VAR_PHAGE -> {
				if (s.fxCd <= 0 && dist <= 6.0) {
					castPhageSawFlurry(sl, sp, look, false);
					s.fxCd = 26;
				}
			}
			case SymbioteSpecies.VAR_SCORN -> {
				if (s.fxCd <= 0 && dist <= 22.0) {
					castScornCyberShock(sl, sp, look, dist > 9.5);
					s.fxCd = 42;
				}
			}
			case SymbioteSpecies.VAR_HYBRID -> {
				if (s.fxCd <= 0 && dist <= 16.0) {
					castHybridFourInOne(sl, sp, target, look);
					s.fxCd = 44;
				}
			}
			default -> {}
		}

		// Movement & tactical positioning (Agony kites at mid-range; others close and hurdle/jump-slam!)
		double desired = switch (variant) {
			case SymbioteSpecies.VAR_PURPLE -> 8.0;
			case SymbioteSpecies.VAR_SCORN -> 6.8;
			case SymbioteSpecies.VAR_SCREAM -> 5.5;
			case SymbioteSpecies.VAR_GREEN -> 4.8;
			case SymbioteSpecies.VAR_RED, SymbioteSpecies.VAR_PHAGE -> 2.1;
			default -> shielded ? 2.4 : 2.8;
		};
		if (variant == SymbioteSpecies.VAR_PURPLE && dist < 5.5) {
			double vy = sp.getDeltaMovement().y;
			if (sp.onGround() && sp.horizontalCollision) vy = 0.45;
			Vec3 back = new Vec3(-flatDir.x * 0.56, vy, -flatDir.z * 0.56);
			sp.setDeltaMovement(back);
			sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), back));
		} else if (dist > desired) {
			double vy = sp.getDeltaMovement().y;
			if (sp.onGround() && (sp.horizontalCollision || dist > 5.5 || shielded)) {
				vy = 0.48;
			}
			Vec3 move = new Vec3(flatDir.x * moveSpeed, vy, flatDir.z * moveSpeed);
			sp.setDeltaMovement(move);
			sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), move));
		}

		// Heavy vampiric combo strikes!
		if (dist <= (variant == SymbioteSpecies.VAR_GREEN ? 5.2 : 4.3) && s.meleeCd <= 0) {
			s.meleeCd = switch (variant) {
				case SymbioteSpecies.VAR_PHAGE -> 6;
				case SymbioteSpecies.VAR_HYBRID -> 7;
				case SymbioteSpecies.VAR_RED, SymbioteSpecies.VAR_TOXIN -> 8;
				default -> 10;
			};
			sp.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
			double weaponBonus = Math.min(12.0, Math.max(0.0, getWeaponDamage(sp.getMainHandItem()) - 1.0));
			float baseDmg = switch (variant) {
				case SymbioteSpecies.VAR_TOXIN -> 24.0f;
				case SymbioteSpecies.VAR_HYBRID -> 23.0f;
				case SymbioteSpecies.VAR_RIOT -> 22.0f;
				case SymbioteSpecies.VAR_RED -> 20.0f;
				case SymbioteSpecies.VAR_PHAGE -> 19.0f;
				default -> (shielded && !sp.onGround()) ? 24.0f : 18.0f;
			};
			float dmg = baseDmg + (float) (weaponBonus * 0.5);
			if (variant == SymbioteSpecies.VAR_PHAGE) {
				dealArmorPierceSplit(sl, sp, target, dmg);
			} else {
				target.hurtServer(sl, sl.damageSources().playerAttack(sp), dmg);
			}
			if (!target.isAlive()) {
				SymbioteEntity.GLOBAL_INFECTION_KILLS++;
			}
			sp.heal(8.0f);
			sl.playSound(null, target.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.5f, 0.55f);
			sl.sendParticles(dust, target.getX(), target.getY() + 1.0, target.getZ(), 16, 0.4, 0.4, 0.4, 0.14);
		}
	}

	// ---- 3D Ability Dispatchers ----

	private static void spawnVenomFist(ServerLevel sl, ServerPlayer sp, int variant, Vec3 targetPos, LivingEntity target, float scale) {
		SymbioteLimbEntity.spawn(sl, sp, variant, SymbioteLimbEntity.KIND_VENOM_FIST, targetPos, target, 28, scale);
		sl.playSound(null, BlockPos.containing(targetPos), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.HOSTILE, 2.0f, 0.55f);
	}

	static void castRedCarnageAxes(ServerLevel sl, ServerPlayer sp, LivingEntity target, Vec3 look, float scale) {
		Vec3 lunge = look.scale(1.05).add(0.0, 0.22, 0.0);
		sp.setDeltaMovement(lunge);
		sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), lunge));
		Vec3 targetPos = target != null ? target.position().add(0.0, target.getBbHeight() * 0.5, 0.0) : sp.position().add(look.scale(3.0));
		SymbioteLimbEntity.spawn(sl, sp, SymbiotePlayerManager.VAR_RED, SymbioteLimbEntity.KIND_CARNAGE_AXES, targetPos, target, 30, scale);
		SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_RED_BLADE_STORM, sp,
				sp.position().add(0.0, sp.getBbHeight() * 0.55, 0.0), look, 26, 1.08f, 0);
		sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.5f, 0.65f);
		sl.playSound(null, sp.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.8f, 0.65f);
		sl.sendParticles(new DustParticleOptions(0xFFC8141E, 1.8f), sp.getX(), sp.getY() + 1.1, sp.getZ(), 28, 3.2, 0.8, 3.2, 0.14);
		for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(6.0), LivingEntity::isAlive)) {
			if (hit == sp) continue;
			if (hit instanceof SymbioteEntity sym && sym.getVariant() == SymbiotePlayerManager.VAR_RED) continue;
			hit.hurtServer(sl, sl.damageSources().playerAttack(sp), 24.0f);
			hit.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1));
			if (!hit.isAlive()) SymbioteEntity.GLOBAL_INFECTION_KILLS++;
		}
	}

	static void castGreenToxinCannon(ServerLevel sl, ServerPlayer sp, LivingEntity target, Vec3 look, float scale) {
		Vec3 eye = sp.getEyePosition();
		Vec3 aimPt = target != null ? target.getEyePosition() : eye.add(look.scale(10.0));
		SymbioteLimbEntity.spawn(sl, sp, SymbiotePlayerManager.VAR_GREEN, SymbioteLimbEntity.KIND_TOXIN_CANNON, aimPt, target, 28, scale);
		sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.5f, 0.65f);
		sl.playSound(null, sp.blockPosition(), SoundEvents.SPLASH_POTION_THROW, SoundSource.PLAYERS, 1.6f, 0.65f);
		Vec3 right = new Vec3(-look.z, 0.0, look.x);
		right = right.lengthSqr() < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : right.normalize();
		Vec3 origin = eye.add(look.scale(0.95)).add(0.0, -0.25, 0.0);
		for (int g = -1; g <= 1; g++) {
			Vec3 dir = look.add(right.scale(g * 0.16)).normalize();
			Vec3 vel = dir.scale(1.18).add(0.0, 0.24, 0.0);
			SymbioteFxEntity.spawnAcidGlob(sl, sp, origin, vel, g == 0 ? 1.08f : 0.85f, g == 0, 14.0f, 2);
		}
	}

	static void castPurplePhantomBlink(ServerLevel sl, ServerPlayer sp, LivingEntity target, Vec3 look, boolean crowdSlash) {
		Vec3 originRiftPos = sp.position().add(0.0, 1.05, 0.0);
		SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_PURPLE_VOID_RIFT, sp, originRiftPos, look, 30, 1.0f, 0);
		if (target != null) {
			Vec3 tgtLook = target.getLookAngle();
			Vec3 flatBack = new Vec3(tgtLook.x, 0.0, tgtLook.z);
			flatBack = flatBack.lengthSqr() < 1.0E-4 ? look : flatBack.normalize();
			Vec3 back = target.position().subtract(flatBack.scale(1.65));
			sp.teleportTo(back.x, target.getY(), back.z);
			sp.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 80, 0, false, false, false));
			SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_PURPLE_VOID_RIFT, sp,
					back.add(0.0, 1.1, 0.0), flatBack, 30, 1.12f, 1);
			SymbioteLimbEntity.spawn(sl, sp, SymbiotePlayerManager.VAR_PURPLE,
					SymbioteLimbEntity.KIND_PHANTOM_SCYTHES, target.getEyePosition(), target, 30, crowdSlash ? 1.25f : 1.18f);
			if (crowdSlash) {
				for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(4.5), LivingEntity::isAlive)) {
					if (hit == sp || !isValidTarget(sp, SymbiotePlayerManager.VAR_PURPLE, hit)) continue;
					hit.hurtServer(sl, sl.damageSources().playerAttack(sp), 18.0f);
					if (!hit.isAlive()) SymbioteEntity.GLOBAL_INFECTION_KILLS++;
				}
			} else {
				target.hurtServer(sl, sl.damageSources().playerAttack(sp), 22.0f);
				if (!target.isAlive()) SymbioteEntity.GLOBAL_INFECTION_KILLS++;
			}
			sl.sendParticles(ParticleTypes.PORTAL, target.getX(), target.getY() + 1.0, target.getZ(), 28, 0.5, 0.6, 0.5, 0.25);
			sl.playSound(null, target.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.5f, 1.15f);
		} else {
			Vec3 dash = look.scale(1.5).add(0.0, 0.28, 0.0);
			sp.setDeltaMovement(dash);
			sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), dash));
			sl.playSound(null, sp.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.2f, 1.25f);
		}
	}

	/** Red (Carnage) flesh-dart volley: 5 rapid crimson rays piercing up to 20 blocks. */
	static void castRedDartVolley(ServerLevel sl, ServerPlayer sp, Vec3 look) {
		Vec3 eye = sp.getEyePosition();
		Vec3 right = new Vec3(-look.z, 0.0, look.x);
		right = right.lengthSqr() < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : right.normalize();
		DustParticleOptions redDust = new DustParticleOptions(SymbioteSpecies.colorHex(SymbioteSpecies.VAR_RED), 1.35f);
		Map<LivingEntity, Integer> hitCounts = new HashMap<>();

		for (int i = -2; i <= 2; i++) {
			Vec3 dir = look.add(right.scale(i * 0.095)).normalize();
			Vec3 start = eye.add(dir.scale(0.65)).add(0.0, -0.1, 0.0);
			Vec3 end = start.add(dir.scale(20.0));
			BlockHitResult blk = sl.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, sp));
			if (blk.getType() == HitResult.Type.BLOCK) {
				end = blk.getLocation();
			}
			double maxLen = start.distanceTo(end);
			LivingEntity firstHit = null;
			double bestDist = maxLen;
			AABB search = new AABB(start, end).inflate(1.1);
			for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, search, LivingEntity::isAlive)) {
				if (!isValidTarget(sp, SymbioteSpecies.VAR_RED, le)) continue;
				Vec3 to = le.getBoundingBox().getCenter().subtract(start);
				double proj = to.dot(dir);
				if (proj < 0.0 || proj > bestDist) continue;
				Vec3 closest = start.add(dir.scale(proj));
				double perp = closest.distanceTo(le.getBoundingBox().getCenter());
				if (perp <= Math.max(0.85, le.getBbWidth() * 0.75)) {
					bestDist = proj;
					firstHit = le;
				}
			}
			Vec3 beamEnd = firstHit != null ? start.add(dir.scale(bestDist)) : end;
			drawColoredBeam(sl, start, beamEnd, redDust, 18);
			if (firstHit != null) {
				hitCounts.merge(firstHit, 1, Integer::sum);
			}
		}

		for (Map.Entry<LivingEntity, Integer> e : hitCounts.entrySet()) {
			LivingEntity target = e.getKey();
			float totalDmg = 11.0f * e.getValue();
			target.hurtServer(sl, sl.damageSources().playerAttack(sp), totalDmg);
			target.addEffect(new MobEffectInstance(MobEffects.WITHER, 50, 0));
			if (!target.isAlive()) SymbioteEntity.GLOBAL_INFECTION_KILLS++;
		}
		sl.playSound(null, sp.blockPosition(), SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1.4f, 0.75f);
		sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.2f, 0.8f);
	}

	/** White (Anti-Venom) strips all beneficial effects from nearby enemies. */
	static void stripEnemyBeneficialEffects(ServerLevel sl, ServerPlayer sp, double radius) {
		for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(radius), LivingEntity::isAlive)) {
			if (le == sp) continue;
			if (le instanceof Player p && (p.isCreative() || p.isSpectator())) continue;
			List<Holder<MobEffect>> toRemove = new ArrayList<>();
			for (MobEffectInstance inst : le.getActiveEffects()) {
				if (inst.getEffect().value().isBeneficial()) {
					toRemove.add(inst.getEffect());
				}
			}
			for (Holder<MobEffect> eff : toRemove) {
				le.removeEffect(eff);
			}
			if (!toRemove.isEmpty()) {
				sl.sendParticles(ParticleTypes.END_ROD, le.getX(), le.getY() + le.getBbHeight() * 0.6, le.getZ(), 10, 0.35, 0.4, 0.35, 0.08);
			}
		}
	}

	/** Green (Lasher) 12-whip crowd control sweep (7 blk radius, multi-target pull + slow). */
	static void castLasherMultiWhip(ServerLevel sl, ServerPlayer sp, int variant, double radius, float dmg) {
		Vec3 center = sp.position().add(0.0, sp.getBbHeight() * 0.55, 0.0);
		DustParticleOptions dust = new DustParticleOptions(SymbioteSpecies.colorHex(variant), 1.65f);
		int whipped = 0;
		for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(radius), LivingEntity::isAlive)) {
			if (!isValidTarget(sp, variant, hit)) continue;
			if (hit.distanceToSqr(sp) > radius * radius) continue;
			drawColoredBeam(sl, center, hit.position().add(0.0, hit.getBbHeight() * 0.55, 0.0), dust, 14);
			if (dmg > 0.0f) {
				hit.hurtServer(sl, sl.damageSources().playerAttack(sp), dmg);
				if (!hit.isAlive()) SymbioteEntity.GLOBAL_INFECTION_KILLS++;
			}
			hit.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1));
			Vec3 pull = sp.position().subtract(hit.position());
			Vec3 flat = new Vec3(pull.x, 0.0, pull.z);
			if (flat.lengthSqr() > 0.25) {
				Vec3 p = flat.normalize().scale(0.82).add(0.0, 0.25, 0.0);
				hit.setDeltaMovement(p);
				if (hit instanceof ServerPlayer tp) {
					tp.connection.send(new ClientboundSetEntityMotionPacket(tp.getId(), p));
				}
			}
			whipped++;
		}
		// Always radiate 12 visual emerald lash arcs so it visibly feels like 12+ whips!
		for (int i = 0; i < 12; i++) {
			double ang = (Math.PI * 2.0 * i) / 12.0;
			Vec3 tip = center.add(Math.cos(ang) * radius, 0.3 * Math.sin(i * 1.7), Math.sin(ang) * radius);
			drawColoredBeam(sl, center, tip, dust, 12);
		}
		sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.55f, 0.62f);
		sl.playSound(null, sp.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.4f, 0.85f);
		if (whipped > 0 && variant == SymbioteSpecies.VAR_GREEN) {
			sp.sendOverlayMessage(Component.literal("§a[Лэшер] §fХлыстами задето целей: §e" + whipped));
		}
	}

	/** Purple (Agony) acid mortar: fires toxin cannon globs + melts armor durability on hit targets! */
	static void castAgonyAcidMortar(ServerLevel sl, ServerPlayer sp, LivingEntity target, Vec3 look, float scale) {
		Vec3 eye = sp.getEyePosition();
		Vec3 aimPt = target != null ? target.getEyePosition() : eye.add(look.scale(10.0));
		SymbioteLimbEntity.spawn(sl, sp, SymbioteSpecies.VAR_PURPLE, SymbioteLimbEntity.KIND_TOXIN_CANNON, aimPt, target, 28, scale);
		sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.5f, 0.62f);
		sl.playSound(null, sp.blockPosition(), SoundEvents.SPLASH_POTION_THROW, SoundSource.PLAYERS, 1.6f, 0.6f);
		DustParticleOptions agonyDust = new DustParticleOptions(SymbioteSpecies.colorHex(SymbioteSpecies.VAR_PURPLE), 1.85f);
		Vec3 right = new Vec3(-look.z, 0.0, look.x);
		right = right.lengthSqr() < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : right.normalize();
		Vec3 origin = eye.add(look.scale(0.95)).add(0.0, -0.25, 0.0);
		for (int g = -1; g <= 1; g++) {
			Vec3 dir = look.add(right.scale(g * 0.16)).normalize();
			Vec3 vel = dir.scale(1.18).add(0.0, 0.24, 0.0);
			SymbioteFxEntity.spawnAcidGlob(sl, sp, origin, vel, g == 0 ? 1.08f : 0.85f, g == 0, 15.0f, 2);
		}
		// Immediate corrosive splash along close targets & aimed victim (melts armor durability!)
		EquipmentSlot[] armorSlots = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };
		for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(7.5), LivingEntity::isAlive)) {
			if (!isValidTarget(sp, SymbioteSpecies.VAR_PURPLE, hit)) continue;
			boolean inCone = hit == target || hit.position().subtract(sp.position()).normalize().dot(look) > 0.35;
			if (!inCone) continue;
			hit.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 2));
			hit.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0));
			for (EquipmentSlot slot : armorSlots) {
				ItemStack piece = hit.getItemBySlot(slot);
				if (!piece.isEmpty() && piece.isDamageableItem()) {
					piece.hurtAndBreak(8, hit, slot);
				}
			}
			sl.sendParticles(agonyDust, hit.getX(), hit.getY() + hit.getBbHeight() * 0.6, hit.getZ(), 12, 0.35, 0.4, 0.35, 0.1);
		}
	}

	/** Toxin weapon forge strike cycling Sword (0) -> Spear (1) -> Hammer (2, 52 DMG). */
	static void castToxinWeaponStrike(ServerLevel sl, ServerPlayer sp, LivingEntity target, Vec3 look, int mode) {
		Vec3 aimPos = target != null ? target.position().add(0.0, 0.6, 0.0) : sp.position().add(look.scale(3.8));
		if (mode == 2) {
			// Hammer: huge Venom Fist slam (~52 DMG feel)
			SymbioteLimbEntity.spawn(sl, sp, SymbioteSpecies.VAR_TOXIN, SymbioteLimbEntity.KIND_VENOM_FIST,
					aimPos, target, 30, 1.42f);
			if (target != null && target.distanceTo(sp) <= 5.5) {
				target.hurtServer(sl, sl.damageSources().sonicBoom(sp), 2.0f);
			}
			sl.playSound(null, sp.blockPosition(), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.PLAYERS, 2.0f, 0.52f);
			sp.sendOverlayMessage(Component.literal("§c[ТОКСИН] §eКовка: §fМОЛОТ (52 DMG)!"));
		} else if (mode == 1) {
			// Spear: long piercing thrust + lunge up to 10 blks!
			Vec3 lunge = look.scale(1.18).add(0.0, 0.22, 0.0);
			sp.setDeltaMovement(lunge);
			sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), lunge));
			Vec3 start = sp.getEyePosition();
			Vec3 end = start.add(look.scale(10.0));
			drawColoredBeam(sl, start, end, new DustParticleOptions(SymbioteSpecies.colorHex(SymbioteSpecies.VAR_TOXIN), 1.75f), 20);
			SymbioteLimbEntity.spawn(sl, sp, SymbioteSpecies.VAR_TOXIN, SymbioteLimbEntity.KIND_PHANTOM_SCYTHES,
					aimPos, target, 24, 1.3f);
			for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, new AABB(start, end).inflate(1.8), LivingEntity::isAlive)) {
				if (!isValidTarget(sp, SymbioteSpecies.VAR_TOXIN, hit)) continue;
				dealArmorPierceSplit(sl, sp, hit, 32.0f);
				if (!hit.isAlive()) SymbioteEntity.GLOBAL_INFECTION_KILLS++;
			}
			sl.playSound(null, sp.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.7f, 1.25f);
			sp.sendOverlayMessage(Component.literal("§c[ТОКСИН] §eКовка: §fКОПЬЁ (пробивающий выпад)!"));
		} else {
			// Sword: stronger Carnage-style cleave!
			SymbioteLimbEntity.spawn(sl, sp, SymbioteSpecies.VAR_TOXIN, SymbioteLimbEntity.KIND_CARNAGE_AXES,
					aimPos, target, 30, 1.32f);
			SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_RED_BLADE_STORM, sp,
					sp.position().add(0.0, sp.getBbHeight() * 0.55, 0.0), look, 26, 1.18f, 0);
			for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(6.2), LivingEntity::isAlive)) {
				if (!isValidTarget(sp, SymbioteSpecies.VAR_TOXIN, hit)) continue;
				hit.hurtServer(sl, sl.damageSources().playerAttack(sp), 28.0f);
				hit.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1));
				if (!hit.isAlive()) SymbioteEntity.GLOBAL_INFECTION_KILLS++;
			}
			sl.playSound(null, sp.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.8f, 0.72f);
			sp.sendOverlayMessage(Component.literal("§c[ТОКСИН] §eКовка: §fМЕЧ (разрез)!"));
		}
	}

	/** Scream golden hair-whip snare at up to 16 blks (Slowness V + pull + 18 dmg). */
	static void castScreamHairSnare(ServerLevel sl, ServerPlayer sp, LivingEntity target, Vec3 look, boolean aoe) {
		Vec3 eye = sp.getEyePosition();
		DustParticleOptions goldDust = new DustParticleOptions(SymbioteSpecies.colorHex(SymbioteSpecies.VAR_SCREAM), 1.65f);
		DustParticleOptions orangeDust = new DustParticleOptions(0xFFE86A18, 1.4f);

		List<LivingEntity> victims = new ArrayList<>();
		if (target != null && isValidTarget(sp, SymbioteSpecies.VAR_SCREAM, target) && target.distanceTo(sp) <= 16.5) {
			victims.add(target);
			if (aoe) {
				for (LivingEntity extra : sl.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(3.5), LivingEntity::isAlive)) {
					if (extra != target && isValidTarget(sp, SymbioteSpecies.VAR_SCREAM, extra)) {
						victims.add(extra);
					}
				}
			}
		} else if (aoe) {
			for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(10.0), LivingEntity::isAlive)) {
				if (isValidTarget(sp, SymbioteSpecies.VAR_SCREAM, le) && le.position().subtract(sp.position()).normalize().dot(look) > 0.35) {
					victims.add(le);
				}
			}
		}

		if (!victims.isEmpty()) {
			Vec3 anchor = victims.get(0).getEyePosition();
			SymbioteLimbEntity.spawn(sl, sp, SymbioteSpecies.VAR_SCREAM, SymbioteLimbEntity.KIND_GRAPPLE_TENDRIL, anchor, victims.get(0), 22, 1.15f);
			for (LivingEntity v : victims) {
				Vec3 vp = v.position().add(0.0, v.getBbHeight() * 0.6, 0.0);
				drawColoredBeam(sl, eye.add(0.0, -0.15, 0.0), vp, goldDust, 20);
				drawColoredBeam(sl, eye.add(0.0, 0.15, 0.0), vp.add(0.0, 0.3, 0.0), orangeDust, 16);
				v.hurtServer(sl, sl.damageSources().playerAttack(sp), 18.0f);
				v.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 90, 4)); // Slowness V!
				Vec3 pull = sp.position().subtract(v.position());
				Vec3 flat = new Vec3(pull.x, 0.0, pull.z);
				if (flat.lengthSqr() > 0.5) {
					Vec3 vel = flat.normalize().scale(Math.min(1.45, flat.length() * 0.18 + 0.55)).add(0.0, 0.36, 0.0);
					v.setDeltaMovement(vel);
					if (v instanceof ServerPlayer tp) {
						tp.connection.send(new ClientboundSetEntityMotionPacket(tp.getId(), vel));
					}
				}
				if (!v.isAlive()) SymbioteEntity.GLOBAL_INFECTION_KILLS++;
			}
			sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.5f, 1.15f);
			sl.playSound(null, sp.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 1.3f, 0.72f);
			return;
		}

		// No enemy in cone: lash golden hair whips out 16 blks (or grapple onto terrain!)
		Vec3 end = eye.add(look.scale(16.0));
		BlockHitResult hit = sl.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, sp));
		Vec3 tip = hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : end;
		drawColoredBeam(sl, eye.add(0.0, -0.1, 0.0), tip, goldDust, 20);
		if (hit.getType() == HitResult.Type.BLOCK && tip.distanceTo(eye) >= 3.0) {
			SymbioteLimbEntity.spawn(sl, sp, SymbioteSpecies.VAR_SCREAM, SymbioteLimbEntity.KIND_GRAPPLE_TENDRIL, tip, null, 22, 1.1f);
			Vec3 zip = tip.subtract(sp.position()).normalize().scale(1.45).add(0.0, 0.42, 0.0);
			sp.setDeltaMovement(zip);
			sp.fallDistance = 0.0f;
			sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), zip));
		}
		sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.3f, 1.25f);
	}

	/** Riot heavy hammer slam (KIND_VENOM_FIST ~46-50 dmg + shield break + weakness). */
	static void castRiotHammerSlam(ServerLevel sl, ServerPlayer sp, Vec3 targetPos, LivingEntity target, float scale) {
		SymbioteLimbEntity.spawn(sl, sp, SymbioteSpecies.VAR_RIOT, SymbioteLimbEntity.KIND_VENOM_FIST,
				targetPos, target, 28, scale);
		for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(targetPos, 8.0, 4.0, 8.0), LivingEntity::isAlive)) {
			if (!isValidTarget(sp, SymbioteSpecies.VAR_RIOT, hit)) continue;
			hit.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0));
			hit.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 1));
		}
		sl.playSound(null, BlockPos.containing(targetPos), SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.PLAYERS, 2.0f, 0.55f);
	}

	/** Phage rapid serrated saw-claw flurry (3 angled sweeps, 50% armor pierce!). */
	static void castPhageSawFlurry(ServerLevel sl, ServerPlayer sp, Vec3 look, boolean spinWide) {
		Vec3 lunge = look.scale(spinWide ? 1.15 : 0.85).add(0.0, 0.18, 0.0);
		sp.setDeltaMovement(lunge);
		sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), lunge));
		SymbioteLimbEntity.spawn(sl, sp, SymbioteSpecies.VAR_PHAGE, SymbioteLimbEntity.KIND_CARNAGE_AXES,
				sp.position().add(look.scale(2.8)), null, 22, spinWide ? 1.25f : 1.12f);

		DustParticleOptions sawDust = new DustParticleOptions(SymbioteSpecies.colorHex(SymbioteSpecies.VAR_PHAGE), 1.6f);
		double radius = spinWide ? 5.6 : 5.0;
		Vec3 c = sp.position().add(0.0, sp.getBbHeight() * 0.65, 0.0);
		// Draw 3 distinct serrated slash arcs
		for (int slash = -1; slash <= 1; slash++) {
			double tilt = slash * 0.38;
			for (int k = -5; k <= 5; k++) {
				double yaw = Math.atan2(look.z, look.x) + k * 0.22;
				Vec3 p = c.add(Math.cos(yaw) * 3.2, k * tilt * 0.32, Math.sin(yaw) * 3.2);
				sl.sendParticles(sawDust, p.x, p.y, p.z, 1, 0.04, 0.04, 0.04, 0.02);
			}
		}

		for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(radius), LivingEntity::isAlive)) {
			if (!isValidTarget(sp, SymbioteSpecies.VAR_PHAGE, hit)) continue;
			if (!spinWide && hit.distanceToSqr(sp) > 1.44 && hit.position().subtract(sp.position()).normalize().dot(look) < -0.1) continue;
			dealArmorPierceSplit(sl, sp, hit, 30.0f);
			if (!hit.isAlive()) SymbioteEntity.GLOBAL_INFECTION_KILLS++;
		}
		sl.playSound(null, sp.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.5f, 1.0f);
		sl.playSound(null, sp.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.4f, 1.32f);
		sl.playSound(null, sp.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.4f, 1.6f);
	}

	/** Splits damage 50/50 between regular physical attack and armor-piercing sonicBoom. */
	private static void dealArmorPierceSplit(ServerLevel sl, ServerPlayer sp, LivingEntity hit, float totalDmg) {
		float half = totalDmg * 0.5f;
		hit.hurtServer(sl, sl.damageSources().playerAttack(sp), half);
		if (hit.isAlive()) {
			hit.setInvulnerableTime(0);
			hit.hurtServer(sl, sl.damageSources().sonicBoom(sp), half);
		}
	}

	/** Scorn hijacks nearby AutoTurret/TurretDrone (24 blks) + fires cyber-lightning shock! */
	static void castScornCyberShock(ServerLevel sl, ServerPlayer sp, Vec3 look, boolean beamMode) {
		int hijacked = SymbioteHiveManager.hijackNearbyTech(sl, sp, 24.0);
		DustParticleOptions cyan = new DustParticleOptions(0xFF00E5FF, 1.7f);
		DustParticleOptions violet = new DustParticleOptions(0xFF8A3CFF, 1.65f);
		Vec3 center = sp.position().add(0.0, 1.2, 0.0);

		if (beamMode) {
			Vec3 eye = sp.getEyePosition();
			Vec3 end = eye.add(look.scale(24.0));
			drawColoredBeam(sl, eye.add(0.0, -0.15, 0.0), end, cyan, 26);
			drawColoredBeam(sl, eye.add(0.0, 0.15, 0.0), end, violet, 20);
			for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(2.2), LivingEntity::isAlive)) {
				if (!isValidTarget(sp, SymbioteSpecies.VAR_SCORN, hit)) continue;
				float dmg = isTechOrMetal(hit) ? 36.0f : 20.0f;
				hit.hurtServer(sl, sl.damageSources().lightningBolt(), dmg);
				if (!hit.isAlive()) SymbioteEntity.GLOBAL_INFECTION_KILLS++;
			}
		} else {
			double radius = 9.0;
			for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(radius), LivingEntity::isAlive)) {
				if (!isValidTarget(sp, SymbioteSpecies.VAR_SCORN, hit)) continue;
				if (hit.distanceToSqr(sp) > radius * radius) continue;
				float dmg = isTechOrMetal(hit) ? 36.0f : 20.0f;
				hit.hurtServer(sl, sl.damageSources().lightningBolt(), dmg);
				drawColoredBeam(sl, center, hit.position().add(0.0, hit.getBbHeight() * 0.55, 0.0), cyan, 12);
				sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, hit.getX(), hit.getY() + hit.getBbHeight() * 0.5, hit.getZ(), 10, 0.35, 0.4, 0.35, 0.16);
				if (!hit.isAlive()) SymbioteEntity.GLOBAL_INFECTION_KILLS++;
			}
		}

		sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, center.x, center.y, center.z, 28, 2.2, 0.9, 2.2, 0.22);
		sl.sendParticles(violet, center.x, center.y, center.z, 18, 1.8, 0.8, 1.8, 0.14);
		sl.playSound(null, sp.blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 1.15f, 1.45f);
		sl.playSound(null, sp.blockPosition(), SoundEvents.CONDUIT_ACTIVATE, SoundSource.PLAYERS, 1.3f, 1.55f);
		if (hijacked > 0) {
			sp.sendOverlayMessage(Component.literal("§b[СКОРН] §dВзломано тех. единиц: §f" + hijacked));
		}
	}

	private static boolean isTechOrMetal(LivingEntity le) {
		return le instanceof IronGolem
				|| le instanceof AutoTurretEntity
				|| le instanceof TurretDroneEntity
				|| le instanceof CyborgWolfEntity
				|| le instanceof LimbMechEntity
				|| le instanceof CustomVehicleEntity
				|| le instanceof LavaCruiserEntity
				|| le instanceof MobileBaseEntity;
	}

	/** Hybrid 4-in-1 combo: Agony acid mortar + Phage/Carnage axes + 7-blk Lasher multi-whip pull! */
	static void castHybridFourInOne(ServerLevel sl, ServerPlayer sp, LivingEntity target, Vec3 look) {
		Vec3 eye = sp.getEyePosition();
		Vec3 aimPt = target != null ? target.getEyePosition() : eye.add(look.scale(10.0));
		SymbioteLimbEntity.spawn(sl, sp, SymbioteSpecies.VAR_HYBRID, SymbioteLimbEntity.KIND_TOXIN_CANNON, aimPt, target, 26, 1.1f);
		SymbioteLimbEntity.spawn(sl, sp, SymbioteSpecies.VAR_HYBRID, SymbioteLimbEntity.KIND_CARNAGE_AXES, aimPt, target, 26, 1.15f);
		Vec3 origin = eye.add(look.scale(0.95)).add(0.0, -0.25, 0.0);
		SymbioteFxEntity.spawnAcidGlob(sl, sp, origin, look.scale(1.18).add(0.0, 0.24, 0.0), 1.0f, true, 14.0f, 2);
		castLasherMultiWhip(sl, sp, SymbioteSpecies.VAR_HYBRID, 7.0, 14.0f);
		sl.playSound(null, sp.blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.PLAYERS, 0.9f, 1.15f);
	}

	private static void drawColoredBeam(ServerLevel sl, Vec3 a, Vec3 b, DustParticleOptions dust, int steps) {
		for (int i = 1; i <= steps; i++) {
			Vec3 pt = a.lerp(b, i / (double) steps);
			sl.sendParticles(dust, pt.x, pt.y, pt.z, 1, 0.02, 0.02, 0.02, 0.0);
		}
	}

	private static void fireGrapple(ServerLevel sl, ServerPlayer sp, int variant, Vec3 anchor, double horizScale, double upBoost) {
		SymbioteLimbEntity.spawn(sl, sp, variant, SymbioteLimbEntity.KIND_GRAPPLE_TENDRIL, anchor, null, 24, 1.1f);
		Vec3 to = anchor.subtract(sp.position());
		double len = Math.max(0.1, to.length());
		Vec3 dir = to.scale(1.0 / len);
		Vec3 launch = new Vec3(dir.x * horizScale, Math.max(upBoost, Math.min(1.05, dir.y * 1.15 + 0.35)), dir.z * horizScale);
		sp.setDeltaMovement(launch);
		sp.fallDistance = 0.0f;
		sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), launch));
		sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.4f, 0.78f);
	}

	// ---- Real Hotbar Brain ----

	private static void tickHotbar(ServerLevel sl, ServerPlayer sp, BrainState s, float hpFrac, double dist, int enemiesNear) {
		boolean cocooned = SymbioteLimbEntity.isCocoonProtected(sp.getUUID());
		if (hpFrac < 0.55f && s.itemCd <= 0 && (cocooned || dist > 6.5 || enemiesNear <= 1)) {
			if (tryEatHealingItem(sl, sp, s)) {
				return;
			}
		}
		if (s.heldSlotLock <= 0) {
			selectBestMeleeWeapon(sp);
		}
	}

	private static void selectHotbarSlot(ServerPlayer sp, int slot) {
		if (slot < 0 || slot > 8) return;
		Inventory inv = sp.getInventory();
		if (inv.getSelectedSlot() != slot) {
			inv.setSelectedSlot(slot);
			sp.connection.send(new ClientboundSetHeldSlotPacket(slot));
		}
	}

	private static void selectBestMeleeWeapon(ServerPlayer sp) {
		Inventory inv = sp.getInventory();
		int bestSlot = -1;
		double bestDmg = 1.5;
		for (int i = 0; i < 9; i++) {
			ItemStack st = inv.getItem(i);
			if (st.isEmpty()) continue;
			if (st.is(Items.BOW) || st.is(Items.CROSSBOW)) continue;
			double dmg = getWeaponDamage(st);
			if (dmg > bestDmg) {
				bestDmg = dmg;
				bestSlot = i;
			}
		}
		if (bestSlot >= 0) {
			selectHotbarSlot(sp, bestSlot);
		}
	}

	private static double getWeaponDamage(ItemStack stack) {
		if (stack.isEmpty()) return 1.0;
		ItemAttributeModifiers mods = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
		double dmg = 1.0;
		if (mods != null) {
			dmg = mods.compute(Attributes.ATTACK_DAMAGE, 1.0, EquipmentSlot.MAINHAND);
		}
		if (dmg <= 1.0) {
			if (stack.is(ItemTags.SWORDS)) dmg = 5.0;
			else if (stack.is(ItemTags.AXES)) dmg = 6.0;
			else if (stack.is(Items.MACE)) dmg = 6.0;
			else if (stack.is(Items.TRIDENT)) dmg = 9.0;
		}
		return dmg;
	}

	private static boolean tryEquipTotem(ServerLevel sl, ServerPlayer sp) {
		if (sp.getItemBySlot(EquipmentSlot.OFFHAND).is(Items.TOTEM_OF_UNDYING)) {
			return false;
		}
		Inventory inv = sp.getInventory();
		for (int i = 0; i < 9; i++) {
			ItemStack st = inv.getItem(i);
			if (!st.is(Items.TOTEM_OF_UNDYING)) continue;
			ItemStack prevOff = sp.getItemBySlot(EquipmentSlot.OFFHAND).copy();
			sp.setItemSlot(EquipmentSlot.OFFHAND, st.copy());
			inv.setItem(i, prevOff);
			sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.2f, 1.25f);
			sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, sp.getX(), sp.getY() + 1.0, sp.getZ(), 10, 0.35, 0.4, 0.35, 0.12);
			return true;
		}
		return false;
	}

	private static boolean tryExtinguishWithWater(ServerLevel sl, ServerPlayer sp, BrainState s) {
		if (s.waterCd > 0) return false;
		if (sl.dimension().equals(Level.NETHER)) return false;
		Inventory inv = sp.getInventory();
		for (int i = 0; i < 9; i++) {
			ItemStack st = inv.getItem(i);
			if (!st.is(Items.WATER_BUCKET)) continue;
			BlockPos pos = sp.blockPosition();
			selectHotbarSlot(sp, i);
			s.heldSlotLock = 10;
			s.waterCd = 60;
			TemporaryBlockManager.placeTemporary(sl, pos, Blocks.WATER.defaultBlockState(), 60);
			inv.setItem(i, new ItemStack(Items.BUCKET));
			sp.clearFire();
			sl.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.PLAYERS, 1.4f, 1.0f);
			sl.sendParticles(ParticleTypes.SPLASH, sp.getX(), sp.getY() + 0.5, sp.getZ(), 18, 0.5, 0.35, 0.5, 0.1);
			return true;
		}
		return false;
	}

	private static boolean tryEatHealingItem(ServerLevel sl, ServerPlayer sp, BrainState s) {
		Inventory inv = sp.getInventory();
		int egappleSlot = -1;
		int gappleSlot = -1;
		int potionSlot = -1;
		int bestFoodSlot = -1;
		int bestNutrition = 0;

		for (int i = 0; i < 9; i++) {
			ItemStack st = inv.getItem(i);
			if (st.isEmpty()) continue;
			if (st.is(Items.ENCHANTED_GOLDEN_APPLE) && egappleSlot < 0) {
				egappleSlot = i;
			} else if (st.is(Items.GOLDEN_APPLE) && gappleSlot < 0) {
				gappleSlot = i;
			} else if (st.is(Items.POTION) && potionSlot < 0 && isHealingPotion(st)) {
				potionSlot = i;
			} else {
				FoodProperties fp = st.get(DataComponents.FOOD);
				if (fp != null && !isUnsafeFood(st) && fp.nutrition() > bestNutrition) {
					bestNutrition = fp.nutrition();
					bestFoodSlot = i;
				}
			}
		}

		if (egappleSlot >= 0) {
			ItemStack st = inv.getItem(egappleSlot);
			selectHotbarSlot(sp, egappleSlot);
			st.shrink(1);
			sp.getFoodData().eat(4, 9.6f);
			sp.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 400, 1));
			sp.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 6000, 0));
			sp.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 6000, 0));
			sp.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 2400, 3));
			sp.heal(8.0f);
			sl.playSound(null, sp.blockPosition(), SoundEvents.GENERIC_EAT.value(), SoundSource.PLAYERS, 1.3f, 0.95f);
			s.itemCd = 42;
			s.heldSlotLock = 12;
			return true;
		}
		if (gappleSlot >= 0) {
			ItemStack st = inv.getItem(gappleSlot);
			selectHotbarSlot(sp, gappleSlot);
			st.shrink(1);
			sp.getFoodData().eat(4, 9.6f);
			sp.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1));
			sp.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 2400, 0));
			sp.heal(4.0f);
			sl.playSound(null, sp.blockPosition(), SoundEvents.GENERIC_EAT.value(), SoundSource.PLAYERS, 1.25f, 1.0f);
			s.itemCd = 40;
			s.heldSlotLock = 12;
			return true;
		}
		if (potionSlot >= 0) {
			ItemStack st = inv.getItem(potionSlot);
			PotionContents pc = st.get(DataComponents.POTION_CONTENTS);
			selectHotbarSlot(sp, potionSlot);
			if (pc != null) {
				for (MobEffectInstance inst : pc.getAllEffects()) {
					if (inst.getEffect().equals(MobEffects.INSTANT_HEALTH)) {
						sp.heal(4.0f * (inst.getAmplifier() + 1));
					} else {
						sp.addEffect(new MobEffectInstance(inst));
					}
				}
			}
			st.shrink(1);
			ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
			if (!inv.add(bottle)) {
				sp.spawnAtLocation(sl, bottle);
			}
			sl.playSound(null, sp.blockPosition(), SoundEvents.GENERIC_DRINK.value(), SoundSource.PLAYERS, 1.25f, 1.0f);
			s.itemCd = 38;
			s.heldSlotLock = 12;
			return true;
		}
		if (bestFoodSlot >= 0) {
			ItemStack st = inv.getItem(bestFoodSlot);
			FoodProperties fp = st.get(DataComponents.FOOD);
			if (fp != null) {
				selectHotbarSlot(sp, bestFoodSlot);
				st.shrink(1);
				sp.getFoodData().eat(fp.nutrition(), fp.saturation());
				sp.heal(Math.min(8.0f, fp.nutrition() * 0.75f));
				sl.playSound(null, sp.blockPosition(), SoundEvents.GENERIC_EAT.value(), SoundSource.PLAYERS, 1.2f, 0.9f);
				s.itemCd = 40;
				s.heldSlotLock = 10;
				return true;
			}
		}
		return false;
	}

	private static boolean isHealingPotion(ItemStack st) {
		PotionContents pc = st.get(DataComponents.POTION_CONTENTS);
		if (pc == null) return false;
		for (MobEffectInstance inst : pc.getAllEffects()) {
			if (inst.getEffect().equals(MobEffects.INSTANT_HEALTH) || inst.getEffect().equals(MobEffects.REGENERATION)) {
				return true;
			}
		}
		return false;
	}

	private static boolean isUnsafeFood(ItemStack st) {
		return st.is(Items.SPIDER_EYE) || st.is(Items.PUFFERFISH) || st.is(Items.POISONOUS_POTATO)
				|| st.is(Items.ROTTEN_FLESH) || st.is(Items.CHORUS_FRUIT);
	}

	private static boolean tryPillarUp(ServerLevel sl, ServerPlayer sp, BrainState s) {
		BlockPos feet = sp.blockPosition();
		if (!sl.getBlockState(feet.above(2)).isAir()) return false;
		Inventory inv = sp.getInventory();
		int blockSlot = -1;
		for (int i = 0; i < 9; i++) {
			ItemStack st = inv.getItem(i);
			if (st.getItem() instanceof BlockItem bi) {
				BlockState bs = bi.getBlock().defaultBlockState();
				if (bs.isSolid() && !bs.is(Blocks.TNT) && !bs.is(Blocks.SAND) && !bs.is(Blocks.GRAVEL)) {
					blockSlot = i;
					break;
				}
			}
		}
		if (blockSlot >= 0) {
			ItemStack st = inv.getItem(blockSlot);
			BlockItem bi = (BlockItem) st.getItem();
			BlockState placeState = bi.getBlock().defaultBlockState();
			if (sl.getBlockState(feet).isAir() || sl.getBlockState(feet).canBeReplaced()) {
				selectHotbarSlot(sp, blockSlot);
				s.heldSlotLock = 10;
				sl.setBlockAndUpdate(feet, placeState);
				st.shrink(1);
				Vec3 up = new Vec3(sp.getDeltaMovement().x * 0.4, 0.56, sp.getDeltaMovement().z * 0.4);
				sp.teleportTo(sp.getX(), feet.getY() + 1.04, sp.getZ());
				sp.setDeltaMovement(up);
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), up));
				sl.playSound(null, feet, SoundEvents.STONE_PLACE, SoundSource.PLAYERS, 1.1f, 0.9f);
				return true;
			}
		} else {
			if (TemporaryBlockManager.placeTemporary(sl, feet, Blocks.OBSIDIAN.defaultBlockState(), 80)) {
				Vec3 up = new Vec3(sp.getDeltaMovement().x * 0.4, 0.56, sp.getDeltaMovement().z * 0.4);
				sp.teleportTo(sp.getX(), feet.getY() + 1.04, sp.getZ());
				sp.setDeltaMovement(up);
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), up));
				sl.playSound(null, feet, SoundEvents.STONE_PLACE, SoundSource.PLAYERS, 1.2f, 0.7f);
				return true;
			}
		}
		return false;
	}

	private static boolean tryThrowEnderPearl(ServerLevel sl, ServerPlayer sp, LivingEntity target, BrainState s) {
		Inventory inv = sp.getInventory();
		for (int i = 0; i < 9; i++) {
			ItemStack st = inv.getItem(i);
			if (!st.is(Items.ENDER_PEARL)) continue;
			selectHotbarSlot(sp, i);
			s.heldSlotLock = 10;
			Vec3 eye = sp.getEyePosition();
			Vec3 aim = target.getEyePosition().subtract(eye);
			double horiz = Math.hypot(aim.x, aim.z);
			ThrownEnderpearl pearl = new ThrownEnderpearl(sl, sp, st.copyWithCount(1));
			pearl.setPos(eye.x, eye.y - 0.1, eye.z);
			pearl.shoot(aim.x, aim.y + horiz * 0.16, aim.z, 1.55f, 1.0f);
			sl.addFreshEntity(pearl);
			st.shrink(1);
			sl.playSound(null, sp.blockPosition(), SoundEvents.ENDER_PEARL_THROW, SoundSource.PLAYERS, 1.2f, 0.9f);
			return true;
		}
		return false;
	}

	private static boolean tryFireHotbarRanged(ServerLevel sl, ServerPlayer sp, LivingEntity target, BrainState s) {
		Inventory inv = sp.getInventory();
		Vec3 eye = sp.getEyePosition();
		Vec3 aim = target.getEyePosition().subtract(eye);
		double horiz = Math.hypot(aim.x, aim.z);

		// Bow + arrow in inventory
		int bowSlot = -1;
		for (int i = 0; i < 9; i++) {
			if (inv.getItem(i).is(Items.BOW)) {
				bowSlot = i;
				break;
			}
		}
		if (bowSlot >= 0) {
			int arrowSlot = findItemAnywhere(inv, Items.ARROW);
			if (arrowSlot >= 0) {
				ItemStack arrowStack = inv.getItem(arrowSlot);
				ItemStack bowStack = inv.getItem(bowSlot);
				selectHotbarSlot(sp, bowSlot);
				s.heldSlotLock = 12;
				Arrow arrow = new Arrow(sl, sp, arrowStack.copyWithCount(1), bowStack.copyWithCount(1));
				arrow.pickup = AbstractArrow.Pickup.ALLOWED;
				arrow.setBaseDamage(4.0);
				arrow.shoot(aim.x, aim.y + horiz * 0.18, aim.z, 2.4f, 1.2f);
				sl.addFreshEntity(arrow);
				arrowStack.shrink(1);
				sl.playSound(null, sp.blockPosition(), SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1.2f, 1.0f);
				return true;
			}
		}

		// Throwable fallbacks: Fire Charge / Snowball / Egg
		for (int i = 0; i < 9; i++) {
			ItemStack st = inv.getItem(i);
			if (st.is(Items.FIRE_CHARGE)) {
				selectHotbarSlot(sp, i);
				s.heldSlotLock = 10;
				Vec3 dir = aim.lengthSqr() < 1.0E-4 ? sp.getLookAngle() : aim.normalize();
				SmallFireball fb = new SmallFireball(sl, sp, dir);
				fb.setPos(eye.x + dir.x * 0.9, eye.y - 0.15, eye.z + dir.z * 0.9);
				sl.addFreshEntity(fb);
				st.shrink(1);
				sl.playSound(null, sp.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1.1f, 1.0f);
				return true;
			}
			if (st.is(Items.SNOWBALL)) {
				selectHotbarSlot(sp, i);
				s.heldSlotLock = 10;
				Snowball sb = new Snowball(sl, sp, st.copyWithCount(1));
				sb.setPos(eye.x, eye.y - 0.1, eye.z);
				sb.shoot(aim.x, aim.y + horiz * 0.14, aim.z, 1.6f, 1.0f);
				sl.addFreshEntity(sb);
				st.shrink(1);
				sl.playSound(null, sp.blockPosition(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 1.1f, 1.0f);
				return true;
			}
			if (st.is(Items.EGG)) {
				selectHotbarSlot(sp, i);
				s.heldSlotLock = 10;
				ThrownEgg egg = new ThrownEgg(sl, sp, st.copyWithCount(1));
				egg.setPos(eye.x, eye.y - 0.1, eye.z);
				egg.shoot(aim.x, aim.y + horiz * 0.14, aim.z, 1.6f, 1.0f);
				sl.addFreshEntity(egg);
				st.shrink(1);
				sl.playSound(null, sp.blockPosition(), SoundEvents.EGG_THROW, SoundSource.PLAYERS, 1.1f, 1.0f);
				return true;
			}
		}
		return false;
	}

	private static int findItemAnywhere(Inventory inv, net.minecraft.world.item.Item item) {
		for (int i = 0; i < 36; i++) {
			if (inv.getItem(i).is(item)) return i;
		}
		return -1;
	}

	// ---- Anchor & Target Helpers ----

	private static Vec3 findSafeEscapeAnchor(ServerLevel sl, ServerPlayer sp) {
		BlockPos origin = sp.blockPosition();
		Vec3 best = null;
		double bestScore = -1.0;
		for (int i = 0; i < 12; i++) {
			double ang = (Math.PI * 2.0 * i) / 12.0;
			for (int r = 8; r <= 16; r += 4) {
				int x = origin.getX() + (int) Math.round(Math.cos(ang) * r);
				int z = origin.getZ() + (int) Math.round(Math.sin(ang) * r);
				for (int dy = 1; dy <= 7; dy += 2) {
					BlockPos bp = new BlockPos(x, origin.getY() + dy, z);
					if (!sl.isLoaded(bp)) continue;
					BlockState bs = sl.getBlockState(bp);
					if (!bs.isSolid() && !bs.is(BlockTags.LOGS) && !bs.is(BlockTags.LEAVES)) continue;
					if (isHazardous(sl, bp.above())) continue;
					if (!sl.getBlockState(bp.above()).isAir() && !bs.is(BlockTags.LEAVES)) continue;
					double score = r + dy * 1.2 + (bs.is(BlockTags.LOGS) || bs.is(BlockTags.LEAVES) ? 5.0 : 0.0);
					if (score > bestScore) {
						bestScore = score;
						best = Vec3.atCenterOf(bp);
					}
				}
			}
		}
		return best;
	}

	private static Vec3 findParkourOrPitAnchor(ServerLevel sl, ServerPlayer sp, LivingEntity target,
											   double minDist, double maxDist, double minDy, double maxDy) {
		BlockPos origin = sp.blockPosition();
		Vec3 toTarget = target.position().subtract(sp.position());
		Vec3 tHoriz = new Vec3(toTarget.x, 0.0, toTarget.z);
		tHoriz = tHoriz.lengthSqr() < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : tHoriz.normalize();
		double baseAng = Math.atan2(tHoriz.z, tHoriz.x);

		Vec3 best = null;
		double bestScore = -100.0;
		for (int ai = -3; ai <= 3; ai++) {
			double ang = baseAng + ai * 0.36;
			double cos = Math.cos(ang);
			double sin = Math.sin(ang);
			for (double r = minDist; r <= maxDist; r += 2.5) {
				int x = origin.getX() + (int) Math.round(cos * r);
				int z = origin.getZ() + (int) Math.round(sin * r);
				for (int dy = (int) Math.ceil(minDy); dy <= (int) Math.floor(maxDy); dy += 2) {
					BlockPos bp = new BlockPos(x, origin.getY() + dy, z);
					if (!sl.isLoaded(bp)) continue;
					BlockState bs = sl.getBlockState(bp);
					boolean isTree = bs.is(BlockTags.LOGS) || bs.is(BlockTags.LEAVES);
					if (!isTree && !bs.isSolid()) continue;
					if (!isTree && !sl.getBlockState(bp.above()).isAir()) continue;
					if (isHazardous(sl, bp.above())) continue;
					double align = Math.cos(ai * 0.36);
					double score = align * 12.0 + (isTree ? 8.0 : 2.0) + dy * 0.8 - Math.abs(r - 10.0) * 0.3;
					if (score > bestScore) {
						bestScore = score;
						best = Vec3.atCenterOf(bp);
					}
				}
			}
		}
		return best;
	}

	private static boolean isHazardous(ServerLevel sl, BlockPos bp) {
		BlockState st = sl.getBlockState(bp);
		return st.is(Blocks.FIRE) || st.is(Blocks.SOUL_FIRE) || st.is(Blocks.LAVA)
				|| st.getFluidState().is(FluidTags.LAVA);
	}

	private static LivingEntity findBestDevourPrey(ServerLevel sl, ServerPlayer sp, int variant, boolean preferWeak) {
		LivingEntity best = null;
		double bestScore = Double.MAX_VALUE;
		for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(12.5), LivingEntity::isAlive)) {
			if (!isValidTarget(sp, variant, le)) continue;
			if (SymbioteLimbEntity.isBossExcluded(le)) continue;
			if (!VenomHandEntity.canGrab(sp, le, variant)) continue;
			double dist = le.distanceTo(sp);
			boolean weak = le.getHealth() <= 24.0f || le.getHealth() <= le.getMaxHealth() * 0.45f;
			double score = dist * (preferWeak && weak ? 0.48 : 1.0);
			if (score < bestScore) {
				bestScore = score;
				best = le;
			}
		}
		return best;
	}

	private static boolean isValidTarget(ServerPlayer sp, int variant, LivingEntity le) {
		if (le == sp || !le.isAlive()) return false;
		if (le instanceof Player p && (p.isCreative() || p.isSpectator())) return false;
		if (le instanceof SymbioteEntity sym && sym.getVariant() == variant) return false;
		if (SymbioteHostManager.getHostVariant(le) == variant) return false;
		return true;
	}

	private static boolean isCombatant(LivingEntity le) {
		return le instanceof VillageGuardEntity || le instanceof SpartanVillagerEntity
				|| le instanceof BuffVillagerEntity || le instanceof Monster
				|| le instanceof Player || le.getMaxHealth() >= 45.0f;
	}

	private static boolean isRangedThreat(LivingEntity le) {
		if (le instanceof AbstractSkeleton || le instanceof Pillager || le instanceof RangedAttackMob) return true;
		if (le instanceof Player p) {
			ItemStack main = p.getMainHandItem();
			ItemStack off = p.getOffhandItem();
			return main.is(Items.BOW) || main.is(Items.CROSSBOW) || off.is(Items.BOW) || off.is(Items.CROSSBOW);
		}
		return false;
	}

	private static Vec3 computeCrowdCenter(List<LivingEntity> threats, LivingEntity fallback) {
		if (threats.isEmpty()) {
			return fallback != null ? fallback.position() : Vec3.ZERO;
		}
		double sx = 0.0, sy = 0.0, sz = 0.0;
		for (LivingEntity le : threats) {
			sx += le.getX();
			sy += le.getY() + le.getBbHeight() * 0.4;
			sz += le.getZ();
		}
		double n = threats.size();
		return new Vec3(sx / n, sy / n, sz / n);
	}

	private static void aimAtEntity(ServerPlayer sp, LivingEntity target) {
		Vec3 diff = target.getEyePosition().subtract(sp.getEyePosition());
		double horiz = Math.max(0.05, Math.hypot(diff.x, diff.z));
		float yaw = (float) (-Math.atan2(diff.x, diff.z) * (180.0 / Math.PI));
		float pitch = (float) (-Math.atan2(diff.y, horiz) * (180.0 / Math.PI));
		sp.setYRot(yaw);
		sp.setXRot(pitch);
		sp.yHeadRot = yaw;
		sp.connection.send(new ClientboundPlayerLookAtPacket(EntityAnchorArgument.Anchor.EYES, target, EntityAnchorArgument.Anchor.EYES));
	}
}
