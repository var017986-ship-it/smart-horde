package com.smarthorde.system;

import com.smarthorde.entity.SymbioteEntity;
import com.smarthorde.entity.SymbioteFxEntity;
import com.smarthorde.entity.SymbioteLimbEntity;
import com.smarthorde.entity.VenomHandEntity;
import com.smarthorde.entity.meme.BuffVillagerEntity;
import com.smarthorde.entity.meme.SpartanVillagerEntity;
import com.smarthorde.entity.meme.VillageGuardEntity;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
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
 * - Distinct per-variant personalities (Black / Red / Green / Purple / White guardian).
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
		DustParticleOptions dust = new DustParticleOptions(SymbiotePlayerManager.variantColorHex(variant), 1.65f);
		if (berserkTicks % 4 == 0) {
			sl.sendParticles(dust, sp.getX(), sp.getY() + 1.0, sp.getZ(), 6, 0.45, 0.55, 0.45, 0.08);
		}

		// Personality tuning per variant
		final float cocoonThreshold = switch (variant) {
			case SymbiotePlayerManager.VAR_RED -> 0.15f;
			case SymbiotePlayerManager.VAR_GREEN -> 0.32f;
			default -> 0.24f;
		};
		final float devourThreshold = switch (variant) {
			case SymbiotePlayerManager.VAR_RED -> 0.45f;
			case SymbiotePlayerManager.VAR_GREEN -> 0.70f;
			default -> 0.60f;
		};
		final int cocoonCdMax = switch (variant) {
			case SymbiotePlayerManager.VAR_RED -> 210;
			case SymbiotePlayerManager.VAR_GREEN -> 140;
			default -> 170;
		};
		final double moveSpeed = switch (variant) {
			case SymbiotePlayerManager.VAR_RED -> 0.78;
			case SymbiotePlayerManager.VAR_PURPLE -> 0.78;
			case SymbiotePlayerManager.VAR_GREEN -> 0.62;
			default -> 0.72;
		};

		// 1. EMERGENCY HOTBAR: Totem of Undying into offhand (HP < 20%)
		if (hpFrac < 0.20f) {
			tryEquipTotem(sl, sp);
		}

		// 2. EMERGENCY: On Fire / In Lava (2.5x lethal weakness!)
		if (sp.isOnFire() || sp.isInLava()) {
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
			if (variant == SymbiotePlayerManager.VAR_BLACK) {
				if (!VenomHandEntity.hasActiveHand(sl, sp) && s.handCd <= 0 && dist <= 13.5) {
					VenomHandEntity hand = VenomHandEntity.spawn(sl, sp, target, look,
							VenomHandEntity.MODE_SPIN_THROW, variant, 1.22f, true);
					if (hand != null) s.handCd = hand.isDry() ? 24 : 58;
				} else if (s.fistCd <= 0 && dist <= 5.8) {
					spawnVenomFist(sl, sp, variant, crowdCenter, target, 1.25f);
					s.fistCd = 68;
				}
			} else if (variant == SymbiotePlayerManager.VAR_RED && s.fxCd <= 0) {
				castRedCarnageAxes(sl, sp, target, look, 1.2f);
				s.fxCd = 34;
			} else if (variant == SymbiotePlayerManager.VAR_GREEN && s.fxCd <= 0) {
				Vec3 cDir = crowdCenter.subtract(eye);
				cDir = cDir.lengthSqr() < 1.0E-4 ? look : cDir.normalize();
				castGreenToxinCannon(sl, sp, target, cDir, 1.15f);
				s.fxCd = 42;
			} else if (variant == SymbiotePlayerManager.VAR_PURPLE && s.fxCd <= 0) {
				castPurplePhantomBlink(sl, sp, target, look, true);
				s.fxCd = 42;
			}
		}

		// 7. TANKY / SHIELDED ENEMY CLOSE (dist <= 5.0)
		if (dist <= 5.0 && tanky) {
			if (variant == SymbiotePlayerManager.VAR_BLACK && s.fistCd <= 0) {
				spawnVenomFist(sl, sp, variant, target.position(), target, 1.2f);
				s.fistCd = 70;
			} else if (variant == SymbiotePlayerManager.VAR_RED && s.fxCd <= 0) {
				castRedCarnageAxes(sl, sp, target, look, 1.15f);
				s.fxCd = 32;
			} else if (variant == SymbiotePlayerManager.VAR_GREEN) {
				if (s.fxCd <= 0) {
					castGreenToxinCannon(sl, sp, target, look, 1.1f);
					s.fxCd = 42;
				}
				if (enemiesNear >= 2 && s.shieldCd <= 0) {
					SymbiotePlayerManager.buildTempWall(sl, sp, flatDir, Blocks.SLIME_BLOCK.defaultBlockState(), 100);
					s.shieldCd = 120;
				}
			} else if (variant == SymbiotePlayerManager.VAR_PURPLE && s.fxCd <= 0) {
				castPurplePhantomBlink(sl, sp, target, look, false);
				s.fxCd = 42;
			} else if (s.fistCd <= 0 && sl.getRandom().nextFloat() < 0.08f) {
				// Rare non-Black heavy slam surprise against stubborn tanks!
				spawnVenomFist(sl, sp, variant, target.position(), target, 1.1f);
				s.fistCd = 150;
			}
		}

		// 8. TREE / ROOF / PARKOUR CHASE & RANGED FLANKING
		boolean facingRanged = isRangedThreat(target) || rangedNearby;
		if (dist > 9.5 || facingRanged) {
			if (facingRanged && s.shieldCd <= 0 && dist >= 5.0) {
				SymbiotePlayerManager.buildTempWall(sl, sp, flatDir,
						variant == SymbiotePlayerManager.VAR_GREEN
								? Blocks.SLIME_BLOCK.defaultBlockState()
								: Blocks.OBSIDIAN.defaultBlockState(),
						90);
				s.shieldCd = 130;
			}
			if (s.grappleCd <= 0 && dist > 6.5) {
				Vec3 anchor = findParkourOrPitAnchor(sl, sp, target, 6.0, 18.0, 2.0, 10.0);
				if (anchor != null) {
					fireGrapple(sl, sp, variant, anchor, 1.32, 0.56);
					s.grappleCd = variant == SymbiotePlayerManager.VAR_PURPLE ? 46 : 62;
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
		if (variant == SymbiotePlayerManager.VAR_BLACK) {
			if (s.handCd <= 0 && dist <= 13.5 && !VenomHandEntity.hasActiveHand(sl, sp)) {
				boolean useThrow = enemiesNear >= 2 || shielded;
				VenomHandEntity hand = VenomHandEntity.spawn(sl, sp, target, look,
						useThrow ? VenomHandEntity.MODE_SPIN_THROW : VenomHandEntity.MODE_CRUSH,
						variant, 1.15f, true);
				if (hand != null) s.handCd = hand.isDry() ? 24 : (useThrow ? 56 : 62);
			}
		} else if (variant == SymbiotePlayerManager.VAR_RED) {
			if (s.fxCd <= 0 && dist <= 7.5) {
				castRedCarnageAxes(sl, sp, target, look, 1.12f);
				s.fxCd = 30;
			}
		} else if (variant == SymbiotePlayerManager.VAR_GREEN) {
			if (s.fxCd <= 0 && dist <= 18.0) {
				castGreenToxinCannon(sl, sp, target, look, 1.05f);
				s.fxCd = 42;
			}
		} else if (variant == SymbiotePlayerManager.VAR_PURPLE) {
			if (s.fxCd <= 0 && dist <= 16.0) {
				castPurplePhantomBlink(sl, sp, target, look, false);
				s.fxCd = 42;
			}
		}

		// Movement & tactical positioning (Green kites at mid-range; others close and hurdle/jump-slam!)
		double desired = switch (variant) {
			case SymbiotePlayerManager.VAR_GREEN -> 8.2;
			case SymbiotePlayerManager.VAR_RED -> 2.2;
			default -> shielded ? 2.4 : 2.8;
		};
		if (variant == SymbiotePlayerManager.VAR_GREEN && dist < 5.5) {
			double vy = sp.getDeltaMovement().y;
			if (sp.onGround() && sp.horizontalCollision) vy = 0.45;
			Vec3 back = new Vec3(-flatDir.x * 0.56, vy, -flatDir.z * 0.56);
			sp.setDeltaMovement(back);
			sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), back));
		} else if (dist > desired) {
			double vy = sp.getDeltaMovement().y;
			if (sp.onGround() && (sp.horizontalCollision || dist > 5.5 || shielded)) {
				vy = 0.48; // hurdle walls OR jump-slam straight over shields!
			}
			Vec3 move = new Vec3(flatDir.x * moveSpeed, vy, flatDir.z * moveSpeed);
			sp.setDeltaMovement(move);
			sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), move));
		}

		// Heavy vampiric combo strikes!
		if (dist <= 4.3 && s.meleeCd <= 0) {
			s.meleeCd = variant == SymbiotePlayerManager.VAR_RED ? 8 : 10;
			sp.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
			double weaponBonus = Math.min(12.0, Math.max(0.0, getWeaponDamage(sp.getMainHandItem()) - 1.0));
			float baseDmg = (shielded && !sp.onGround()) ? 24.0f : (variant == SymbiotePlayerManager.VAR_RED ? 20.0f : 18.0f);
			float dmg = baseDmg + (float) (weaponBonus * 0.5);
			target.hurtServer(sl, sl.damageSources().playerAttack(sp), dmg);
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
