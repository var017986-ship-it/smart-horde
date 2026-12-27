package com.smarthorde.system;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.SymbioteEntity;
import com.smarthorde.entity.SymbioteFxEntity;
import com.smarthorde.entity.VenomHandEntity;
import com.smarthorde.entity.meme.SpartanVillagerEntity;
import com.smarthorde.entity.meme.VillageGuardEntity;
import com.smarthorde.network.PlayerPowersSyncPayload;
import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerLookAtPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Persistent Player Powers Manager v1.6.1 (Full-Body Symbiote Suit + Toggle/Eject + Autonomous PvP AI!):
 * - Real Attribute Buffs when transformed: +40 Max HP, +9..11 Attack Damage, +10 Armor, +4 Toughness!
 * - Toggle Suit ON/OFF with K; Eject Symbiote as a live entity with Shift+K (plus Bell / Anti-Venom Serum!).
 * - 5 Distinct Signature Active Powers (X key OR empty-hand RMB!):
 *     0 Black (Venom): Grapple-Slam pull + crouch Obsidian shield wall
 *     1 Red (Carnage): Crimson Blade-Storm cleave + Wither II + lunge
 *     2 White (Anti-Venom): Purification Nova (+12 HP, reverts Sculk, 38 dmg to enemy Symbiotes!)
 *     3 Green (Toxin): 3 Exploding Acid Globs + Poison III Acid Pool + crouch Slime barrier!
 *     4 Purple (Phantom): Shadow Blink-Strike behind target (16 blks) + Invisibility!
 * - Autonomous PvP Brain during Blackout Berserk (HP <= 25%, 8.0s): auto-aims, climbs/leaps, builds
 *   temporary Obsidian shield pillars, breaks Guard/Spartan shields, casts signature powers & spawns ally!
 */
public final class SymbiotePlayerManager {
	public static final int VAR_NONE = -1;
	public static final int VAR_BLACK = 0;
	public static final int VAR_RED = 1;
	public static final int VAR_WHITE = 2;
	public static final int VAR_GREEN = 3;
	public static final int VAR_PURPLE = 4;

	private static final Identifier HP_MOD_ID = SmartHordeMod.id("symbiote_max_hp");
	private static final Identifier DMG_MOD_ID = SmartHordeMod.id("symbiote_attack_dmg");
	private static final Identifier ARMOR_MOD_ID = SmartHordeMod.id("symbiote_armor");
	private static final Identifier TOUGH_MOD_ID = SmartHordeMod.id("symbiote_toughness");

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String FILE = "smarthorde_powers.json";
	private static final Type MAP_TYPE = new TypeToken<Map<String, PowerData>>() {}.getType();

	private static final class PowerData {
		int symbiote = -1;
		boolean suitActive = true;
		int spider = 0;
		transient int berserkTicks = 0;
		transient int berserkCd = 0;
		transient int whipCd = 0;
		transient int webCd = 0;
		transient int senseCd = 0;
		transient int shieldCd = 0;
	}

	private static final Map<String, Map<String, PowerData>> WORLDS = new HashMap<>();
	private static long lastSave = 0L;

	private SymbiotePlayerManager() {
	}

	public static void clear() {
		WORLDS.clear();
		VenomHandEntity.clearAll();
		lastSave = 0L;
	}

	public static int variantColorHex(int v) {
		return switch (v) {
			case VAR_RED -> 0xFFC8141E;
			case VAR_WHITE -> 0xFFF2F6FF;
			case VAR_GREEN -> 0xFF3CD448;
			case VAR_PURPLE -> 0xFF9E3CE6;
			default -> 0xFF141824;
		};
	}

	public static String variantName(int v) {
		return switch (v) {
			case VAR_BLACK -> "Чёрный (Веном)";
			case VAR_RED -> "Красный (Карнаж)";
			case VAR_WHITE -> "Белый (Анти-Веном)";
			case VAR_GREEN -> "Зелёный (Яд / Кислота)";
			case VAR_PURPLE -> "Фиолетовый (Фантом)";
			default -> "Нет";
		};
	}

	private static String worldKey(ServerLevel sl) {
		return sl.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().toString();
	}

	private static Path statePath(ServerLevel sl) {
		return sl.getServer().getWorldPath(LevelResource.DATA).resolve(FILE);
	}

	private static Map<String, PowerData> getWorld(ServerLevel sl) {
		return WORLDS.computeIfAbsent(worldKey(sl), k -> {
			Path p = statePath(sl);
			if (Files.exists(p)) {
				try {
					Map<String, PowerData> loaded = GSON.fromJson(Files.readString(p), MAP_TYPE);
					if (loaded != null) return new HashMap<>(loaded);
				} catch (Exception ignored) {}
			}
			return new HashMap<>();
		});
	}

	private static void save(ServerLevel sl) {
		try {
			Files.createDirectories(statePath(sl).getParent());
			Files.writeString(statePath(sl), GSON.toJson(getWorld(sl)));
		} catch (IOException ignored) {}
	}

	private static PowerData getData(ServerLevel sl, UUID id) {
		return getWorld(sl).computeIfAbsent(id.toString(), k -> new PowerData());
	}

	public static int getSymbiote(ServerLevel sl, Player p) { return getData(sl, p.getUUID()).symbiote; }
	public static int getSpiderPower(ServerLevel sl, Player p) { return getData(sl, p.getUUID()).spider; }

	public static void bondSymbiote(ServerLevel sl, ServerPlayer sp, int variant) {
		PowerData d = getData(sl, sp.getUUID());
		d.symbiote = variant;
		d.suitActive = true;
		d.berserkTicks = 0;
		applySuitAttributes(sp, variant, true);
		save(sl);
		syncToAll(sl, sp, d);
		sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.8f, 0.55f);
		sl.playSound(null, sp.blockPosition(), ModSounds.MIMIC_LUNGE, SoundSource.PLAYERS, 1.0f, variant == VAR_WHITE ? 1.25f : 0.72f);
		sl.sendParticles(new DustParticleOptions(variantColorHex(variant), 1.8f), sp.getX(), sp.getY() + 1.0, sp.getZ(), 32, 0.55, 0.8, 0.55, 0.14);
		sp.sendOverlayMessage(Component.literal("§d§l[СИМБИОТ] §f" + variantName(variant) + " §7| §eПКМ/X§f — способность | §eShift+X/ПКМ§f — бросок | §eK§f — снять | §eShift+K§f — выкинуть!"));
	}

	public static void toggleSuit(ServerLevel sl, ServerPlayer sp) {
		PowerData d = getData(sl, sp.getUUID());
		if (d.symbiote < 0 || d.berserkTicks > 0) return;
		d.suitActive = !d.suitActive;
		applySuitAttributes(sp, d.symbiote, d.suitActive);
		save(sl);
		syncToAll(sl, sp, d);
		sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.2f, d.suitActive ? 0.65f : 1.35f);
		sl.sendParticles(new DustParticleOptions(variantColorHex(d.symbiote), 1.5f), sp.getX(), sp.getY() + 1.0, sp.getZ(), 20, 0.45, 0.65, 0.45, 0.1);
		sp.sendOverlayMessage(Component.literal(d.suitActive
				? "§d[СИМБИОТ] §aТрансформация ВКЛ §7(+40 HP, +урон, +броня | ПКМ/X — сила)"
				: "§7[СИМБИОТ] Оболочка скрыта (нажми K чтобы вернуть)"));
	}

	public static void ejectSymbiote(ServerLevel sl, ServerPlayer sp) {
		PowerData d = getData(sl, sp.getUUID());
		if (d.symbiote < 0) return;
		int v = d.symbiote;
		removeSymbiote(sl, sp, false);
		SymbioteEntity spawned = ModEntities.SYMBIOTE.create(sl, EntitySpawnReason.EVENT);
		if (spawned != null) {
			Vec3 fwd = sp.getLookAngle().normalize();
			spawned.setVariant(v);
			spawned.setPos(sp.getX() + fwd.x * 2.8, sp.getY() + 0.5, sp.getZ() + fwd.z * 2.8);
			spawned.setDeltaMovement(fwd.scale(0.55).add(0.0, 0.35, 0.0));
			sl.addFreshEntity(spawned);
		}
		sp.sendOverlayMessage(Component.literal("§e[СИМБИОТ] §fВырван и сброшен перед тобой!"));
	}

	public static void removeSymbiote(ServerLevel sl, ServerPlayer sp, boolean notify) {
		PowerData d = getData(sl, sp.getUUID());
		if (d.symbiote < 0) return;
		d.symbiote = -1;
		d.suitActive = false;
		d.berserkTicks = 0;
		applySuitAttributes(sp, -1, false);
		save(sl);
		syncToAll(sl, sp, d);
		sl.playSound(null, sp.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 1.8f, 1.15f);
		if (notify) {
			sp.sendOverlayMessage(Component.literal("§f[Анти-Веном] §aСимбиот отделён!"));
		}
	}

	public static void grantSpiderPower(ServerLevel sl, ServerPlayer sp, int tier) {
		PowerData d = getData(sl, sp.getUUID());
		if (tier <= d.spider) return;
		d.spider = tier;
		save(sl);
		syncToAll(sl, sp, d);
		sl.playSound(null, sp.blockPosition(), SoundEvents.SPIDER_AMBIENT, SoundSource.PLAYERS, 1.4f, 1.2f);
		sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, sp.getX(), sp.getY() + 1.0, sp.getZ(), 24, 0.5, 0.7, 0.5, 0.15);
		sp.sendOverlayMessage(Component.literal(tier >= 2
				? "§6§l[ОРГАНИЧЕСКИЙ ПАУК 0.1%] §fБесконечная органическая паутина на §eZ§f!"
				: "§c§l[КРАСНЫЙ ПАУК] §fПаучье чутьё, бег по стенам и иммунитет к падению!"));
	}

	public static void clearAll(ServerLevel sl, ServerPlayer sp) {
		PowerData d = getData(sl, sp.getUUID());
		d.symbiote = -1;
		d.suitActive = false;
		d.spider = 0;
		d.berserkTicks = 0;
		applySuitAttributes(sp, -1, false);
		save(sl);
		syncToAll(sl, sp, d);
		sp.sendOverlayMessage(Component.literal("§7Все способности симбиота и паука сброшены."));
	}

	private static void applySuitAttributes(ServerPlayer sp, int variant, boolean active) {
		var hp = sp.getAttribute(Attributes.MAX_HEALTH);
		var dmg = sp.getAttribute(Attributes.ATTACK_DAMAGE);
		var armor = sp.getAttribute(Attributes.ARMOR);
		var tough = sp.getAttribute(Attributes.ARMOR_TOUGHNESS);
		if (hp != null) {
			hp.removeModifier(HP_MOD_ID);
			if (active && variant >= 0) hp.addPermanentModifier(new AttributeModifier(HP_MOD_ID, 40.0, AttributeModifier.Operation.ADD_VALUE));
			else if (sp.getHealth() > sp.getMaxHealth()) sp.setHealth(sp.getMaxHealth());
		}
		if (dmg != null) {
			dmg.removeModifier(DMG_MOD_ID);
			if (active && variant >= 0) {
				double bonus = variant == VAR_RED ? 11.0 : (variant == VAR_BLACK ? 9.5 : 8.5);
				dmg.addPermanentModifier(new AttributeModifier(DMG_MOD_ID, bonus, AttributeModifier.Operation.ADD_VALUE));
			}
		}
		if (armor != null) {
			armor.removeModifier(ARMOR_MOD_ID);
			if (active && variant >= 0) armor.addPermanentModifier(new AttributeModifier(ARMOR_MOD_ID, variant == VAR_GREEN ? 12.0 : 10.0, AttributeModifier.Operation.ADD_VALUE));
		}
		if (tough != null) {
			tough.removeModifier(TOUGH_MOD_ID);
			if (active && variant >= 0) tough.addPermanentModifier(new AttributeModifier(TOUGH_MOD_ID, 4.0, AttributeModifier.Operation.ADD_VALUE));
		}
	}

	public static void syncToAll(ServerLevel sl, ServerPlayer subject, PowerData d) {
		PlayerPowersSyncPayload pkt = new PlayerPowersSyncPayload(subject.getId(), d.symbiote, d.spider, d.berserkTicks > 0, d.suitActive);
		for (ServerPlayer viewer : sl.players()) {
			ServerPlayNetworking.send(viewer, pkt);
		}
	}

	public static void onBellRungNear(ServerLevel sl, BlockPos bellPos) {
		for (ServerPlayer sp : sl.players()) {
			if (sp.distanceToSqr(bellPos.getX(), bellPos.getY(), bellPos.getZ()) <= 14.0 * 14.0) {
				PowerData d = getData(sl, sp.getUUID());
				if (d.symbiote >= 0 && d.symbiote != VAR_WHITE) {
					removeSymbiote(sl, sp, true);
				}
			}
		}
	}

	public static void tick(ServerLevel sl) {
		long gt = sl.getGameTime();
		VenomHandEntity.tickHurled(sl);
		for (ServerPlayer sp : sl.players()) {
			if (!sp.isAlive()) continue;
			PowerData d = getData(sl, sp.getUUID());
			if (d.berserkCd > 0) d.berserkCd--;
			if (d.whipCd > 0) d.whipCd--;
			if (d.webCd > 0) d.webCd--;
			if (d.senseCd > 0) d.senseCd--;
			if (d.shieldCd > 0) d.shieldCd--;

			if (gt % 40 == 0) {
				syncToAll(sl, sp, d);
			}

			// Spider Powers (1 = Red, 2 = Organic)
			if (d.spider >= 1) {
				sp.fallDistance = 0.0f;
				if (gt % 20 == 0) {
					sp.addEffect(new MobEffectInstance(MobEffects.SPEED, 45, 0, false, false, false));
					sp.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 45, 1, false, false, false));
				}
				if (sp.horizontalCollision && sp.getDeltaMovement().y < 0.26 && !sp.onGround()) {
					sp.setDeltaMovement(sp.getDeltaMovement().x, 0.28, sp.getDeltaMovement().z);
					sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), sp.getDeltaMovement()));
				}
				if (d.senseCd <= 0) {
					Vec3 look = sp.getLookAngle().normalize();
					for (Monster m : sl.getEntitiesOfClass(Monster.class, sp.getBoundingBox().inflate(10.0), LivingEntity::isAlive)) {
						Vec3 toM = m.position().subtract(sp.position()).normalize();
						if (look.dot(toM) < -0.15) {
							d.senseCd = 80;
							m.addEffect(new MobEffectInstance(MobEffects.GLOWING, 50, 0, false, false, false));
							sl.playSound(null, sp.blockPosition(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.65f, 1.85f);
							break;
						}
					}
				}
			}

			// Symbiote Powers
			if (d.symbiote >= 0) {
				if (gt % 20 == 0) {
					applySuitAttributes(sp, d.symbiote, d.suitActive);
					if (d.suitActive) {
						sp.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 45, d.symbiote == VAR_WHITE ? 1 : 0, false, false, false));
						sp.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 45, 1, false, false, false));
					}
				}
				if (d.suitActive && sp.horizontalCollision && sp.getDeltaMovement().y < 0.28 && !sp.onGround()) {
					sp.setDeltaMovement(sp.getDeltaMovement().x, 0.34, sp.getDeltaMovement().z);
					sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), sp.getDeltaMovement()));
				}

				// AUTONOMOUS PvP BLACKOUT BERSERK (non-White Symbiotes when HP <= 25%!)
				if (d.symbiote != VAR_WHITE && !sp.isCreative() && !sp.isSpectator()) {
					if (d.berserkTicks <= 0 && d.berserkCd <= 0 && sp.getHealth() <= sp.getMaxHealth() * 0.25f) {
						d.berserkTicks = 160; // 8.0s full autonomous PvP takeover!
						d.berserkCd = 900;
						d.suitActive = true;
						applySuitAttributes(sp, d.symbiote, true);
						sp.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 160, 0, false, false, false));
						sp.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 160, 0, false, false, false));
						sp.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 160, 1, false, false, false));
						sp.addEffect(new MobEffectInstance(MobEffects.SPEED, 160, 1, false, false, false));
						sp.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 160, 0, false, false, false));
						sl.playSound(null, sp.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 2.5f, 0.85f);
						sl.playSound(null, sp.blockPosition(), ModSounds.MIMIC_LUNGE, SoundSource.HOSTILE, 2.0f, 0.65f);
						// Spawn 1 mini ally Symbiote construct right next to you to overwhelm enemies!
						SymbioteEntity minion = ModEntities.SYMBIOTE.create(sl, EntitySpawnReason.EVENT);
						if (minion != null) {
							minion.setVariant(d.symbiote);
							minion.setPos(sp.getX() + 1.5, sp.getY() + 0.3, sp.getZ());
							sl.addFreshEntity(minion);
						}
						syncToAll(sl, sp, d);
					}
					if (d.berserkTicks > 0) {
						d.berserkTicks--;
						runAutonomousPvpBrain(sl, sp, d);
						if (d.berserkTicks == 0 || sp.getHealth() > sp.getMaxHealth() * 0.78f) {
							d.berserkTicks = 0;
							sp.removeEffect(MobEffects.BLINDNESS);
							sp.removeEffect(MobEffects.DARKNESS);
							syncToAll(sl, sp, d);
						}
					}
				}
			}
		}

		if (gt - lastSave >= 200) {
			lastSave = gt;
			save(sl);
		}
	}

	/**
	 * TRUE Autonomous PvP AI takeover:
	 * - Smooth aim-lock onto highest-priority threat (Guards, Spartans, Hostiles, Players/Friends!)
	 * - Builds temporary Obsidian shield wall when facing threats at critical HP!
	 * - Auto-jumps walls, performs shield-breaking jump slams, auto-casts signature powers!
	 * - Vampiric heal (+7 HP/hit) & advances world infection!
	 */
	private static void runAutonomousPvpBrain(ServerLevel sl, ServerPlayer sp, PowerData d) {
		LivingEntity target = null;
		double bestScore = Double.MAX_VALUE;
		for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(26.0), LivingEntity::isAlive)) {
			if (le == sp) continue;
			if (le instanceof Player p && (p.isCreative() || p.isSpectator())) continue;
			if (le instanceof SymbioteEntity sym && sym.getVariant() == d.symbiote) continue;
			double dist = le.distanceTo(sp);
			// Prioritize active combatants (Guards, Spartans, Monsters, Players) over passive sheep!
			double weight = (le instanceof VillageGuardEntity || le instanceof SpartanVillagerEntity
					|| le instanceof Monster || le instanceof Player) ? 0.55 : 1.5;
			if (dist * weight < bestScore) {
				bestScore = dist * weight;
				target = le;
			}
		}

		DustParticleOptions dust = new DustParticleOptions(variantColorHex(d.symbiote), 1.65f);
		if (d.berserkTicks % 4 == 0) {
			sl.sendParticles(dust, sp.getX(), sp.getY() + 1.0, sp.getZ(), 6, 0.45, 0.55, 0.45, 0.08);
		}
		if (target == null) return;

		// 1. Real aim-lock straight at target's chest/eyes!
		Vec3 aimPos = target.getEyePosition();
		Vec3 diff = aimPos.subtract(sp.getEyePosition());
		double horiz = Math.max(0.05, Math.hypot(diff.x, diff.z));
		float yaw = (float) (-Math.atan2(diff.x, diff.z) * (180.0 / Math.PI));
		float pitch = (float) (-Math.atan2(diff.y, horiz) * (180.0 / Math.PI));
		sp.setYRot(yaw);
		sp.setXRot(pitch);
		sp.yHeadRot = yaw;
		sp.connection.send(new ClientboundPlayerLookAtPacket(EntityAnchorArgument.Anchor.EYES, target, EntityAnchorArgument.Anchor.EYES));

		// 2. Tactical temporary Obsidian shield wall between player & target when HP is super low!
		double dist = Math.sqrt(sp.distanceToSqr(target));
		if (d.shieldCd <= 0 && sp.getHealth() < sp.getMaxHealth() * 0.22f && dist >= 5.0) {
			d.shieldCd = 140;
			buildTempWall(sl, sp, diff.normalize(), Blocks.OBSIDIAN.defaultBlockState(), 100);
		}

		// 3. Auto-cast the Symbiote's signature 3D active ability!
		boolean shielded = target instanceof VillageGuardEntity || target instanceof SpartanVillagerEntity
				|| (target instanceof Player tp && tp.isBlocking());
		if (d.whipCd <= 0 && dist <= 14.5) {
			if (d.symbiote == VAR_BLACK) {
				if (!VenomHandEntity.hasActiveHand(sl, sp)) {
					int threats = sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(8.0),
							le -> le != sp && VenomHandEntity.canGrab(sp, le, VAR_BLACK)).size();
					boolean useThrow = threats >= 2 || shielded;
					executeAbility(sl, sp, d, target, useThrow);
				}
			} else {
				executeAbility(sl, sp, d, target, false);
			}
		}

		// 4. Smart movement: obstacle leap / gap-close / shield-break jump-slam!
		double desired = shielded ? 2.4 : 2.8;
		if (dist > desired) {
			double vy = sp.getDeltaMovement().y;
			if (sp.onGround() && (sp.horizontalCollision || dist > 5.5 || shielded)) {
				vy = 0.48; // hurdle walls OR jump-slam straight over shields!
			}
			sp.setDeltaMovement(diff.x / horiz * 0.72, vy, diff.z / horiz * 0.72);
			sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), sp.getDeltaMovement()));
		}

		// 5. Heavy vampiric combo strikes!
		if (dist <= 4.3 && d.berserkTicks % 10 == 0) {
			float dmg = (shielded && !sp.onGround()) ? 24.0f : 18.0f;
			target.hurtServer(sl, sl.damageSources().playerAttack(sp), dmg);
			if (!target.isAlive()) {
				SymbioteEntity.GLOBAL_INFECTION_KILLS++;
			}
			sp.heal(7.0f);
			sl.playSound(null, target.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.5f, 0.55f);
			sl.sendParticles(dust, target.getX(), target.getY() + 1.0, target.getZ(), 16, 0.4, 0.4, 0.4, 0.14);
		}
	}

	private static void buildTempWall(ServerLevel sl, ServerPlayer sp, Vec3 dir, net.minecraft.world.level.block.state.BlockState block, int ticks) {
		Vec3 right = new Vec3(-dir.z, 0.0, dir.x).normalize();
		BlockPos base = BlockPos.containing(sp.getX() + dir.x * 2.2, sp.getY(), sp.getZ() + dir.z * 2.2);
		for (int w = -1; w <= 1; w++) {
			for (int h = 0; h < 2; h++) {
				BlockPos p = base.offset((int) Math.round(right.x * w), h, (int) Math.round(right.z * w));
				TemporaryBlockManager.placeTemporary(sl, p, block, ticks);
			}
		}
		sl.playSound(null, base, SoundEvents.STONE_PLACE, SoundSource.PLAYERS, 1.5f, 0.65f);
	}

	/** Active Symbiote Ability (bound to X / empty-hand RMB; alt = Shift+X / Shift+RMB!) */
	public static void triggerSymbioteWhip(ServerLevel sl, ServerPlayer sp) {
		triggerSymbioteAbility(sl, sp, false);
	}

	public static void triggerSymbioteAbility(ServerLevel sl, ServerPlayer sp, boolean alt) {
		PowerData d = getData(sl, sp.getUUID());
		if (d.symbiote < 0 || !d.suitActive || d.whipCd > 0) return;
		executeAbility(sl, sp, d, null, alt);
	}

	private static void executeAbility(ServerLevel sl, ServerPlayer sp, PowerData d, LivingEntity forcedTarget, boolean alt) {
		int v = d.symbiote;
		boolean aiCaster = forcedTarget != null;
		Vec3 eye = sp.getEyePosition();
		Vec3 look = (forcedTarget != null)
				? forcedTarget.getEyePosition().subtract(eye).normalize()
				: sp.getLookAngle().normalize();
		DustParticleOptions dust = new DustParticleOptions(variantColorHex(v), 1.9f);

		if (v == VAR_GREEN) {
			// GREEN (TOXIN): 3 real arcing 3D Acid Globs -> Poison III Acid Pool + 3D emerald spires!
			d.whipCd = 42;
			if (alt || sp.isCrouching()) {
				buildTempWall(sl, sp, look, Blocks.SLIME_BLOCK.defaultBlockState(), 100);
			}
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
			return;
		}

		if (v == VAR_PURPLE) {
			// PURPLE (PHANTOM): Origin 3D Void Rift -> Blink behind target -> Dest Rift + twin shadow-lances!
			d.whipCd = 42;
			LivingEntity tgt = forcedTarget;
			if (tgt == null) {
				double best = 16.0;
				for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(eye.add(look.scale(8.0)), 14.0, 8.0, 14.0), LivingEntity::isAlive)) {
					if (le == sp) continue;
					Vec3 to = le.getEyePosition().subtract(eye);
					if (to.length() < best && to.normalize().dot(look) > 0.72) {
						best = to.length();
						tgt = le;
					}
				}
			}
			Vec3 originRiftPos = sp.position().add(0.0, 1.05, 0.0);
			SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_PURPLE_VOID_RIFT, sp, originRiftPos, look, 30, 1.0f, 0);
			if (tgt != null) {
				Vec3 tgtLook = tgt.getLookAngle();
				Vec3 flatBack = new Vec3(tgtLook.x, 0.0, tgtLook.z);
				flatBack = flatBack.lengthSqr() < 1.0E-4 ? look : flatBack.normalize();
				Vec3 back = tgt.position().subtract(flatBack.scale(1.65));
				sp.teleportTo(back.x, tgt.getY(), back.z);
				sp.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 80, 0, false, false, false));
				tgt.hurtServer(sl, sl.damageSources().playerAttack(sp), 22.0f);
				SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_PURPLE_VOID_RIFT, sp,
						back.add(0.0, 1.1, 0.0), flatBack, 30, 1.12f, 1);
				sl.sendParticles(ParticleTypes.PORTAL, tgt.getX(), tgt.getY() + 1.0, tgt.getZ(), 28, 0.5, 0.6, 0.5, 0.25);
				sl.playSound(null, tgt.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.5f, 1.15f);
			} else {
				sp.setDeltaMovement(look.scale(1.5).add(0.0, 0.28, 0.0));
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), sp.getDeltaMovement()));
				sl.playSound(null, sp.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.2f, 1.25f);
			}
			return;
		}

		if (v == VAR_WHITE) {
			// WHITE (ANTI-VENOM): Purification Nova 3D pearl-gold dome + sky pillar + Sculk purge!
			d.whipCd = 42;
			sp.heal(12.0f);
			sp.removeEffect(MobEffects.POISON);
			sp.removeEffect(MobEffects.WITHER);
			sp.clearFire();
			SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_WHITE_PURIFY_NOVA, sp,
					sp.position().add(0.0, 0.1, 0.0), new Vec3(0.0, 1.0, 0.0), 36, 1.08f, 0);
			sl.playSound(null, sp.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.6f, 1.45f);
			sl.sendParticles(ParticleTypes.END_ROD, sp.getX(), sp.getY() + 1.0, sp.getZ(), 36, 3.0, 1.2, 3.0, 0.12);
			BlockPos c = sp.blockPosition().below();
			for (int dx = -4; dx <= 4; dx++) {
				for (int dz = -4; dz <= 4; dz++) {
					BlockPos bp = c.offset(dx, 0, dz);
					if (sl.getBlockState(bp).is(Blocks.SCULK)) sl.setBlock(bp, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
				}
			}
			for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(7.5), LivingEntity::isAlive)) {
				if (hit == sp) continue;
				if (hit instanceof SymbioteEntity sym && sym.getVariant() != VAR_WHITE) {
					hit.hurtServer(sl, sl.damageSources().magic(), 38.0f);
				} else if (SymbioteHostManager.getHostVariant(hit) >= 0 && SymbioteHostManager.getHostVariant(hit) != VAR_WHITE) {
					hit.hurtServer(sl, sl.damageSources().magic(), 38.0f);
				} else if (hit instanceof Monster) {
					hit.hurtServer(sl, sl.damageSources().playerAttack(sp), 14.0f);
				}
			}
			return;
		}

		if (v == VAR_RED) {
			// RED (CARNAGE): 3D Crimson Blade-Storm (6 spinning scythes!) + Wither II bleed + forward lunge!
			d.whipCd = 28;
			sp.setDeltaMovement(look.scale(1.05).add(0.0, 0.22, 0.0));
			sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), sp.getDeltaMovement()));
			SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_RED_BLADE_STORM, sp,
					sp.position().add(0.0, sp.getBbHeight() * 0.55, 0.0), look, 26, 1.06f, 0);
			sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.5f, 0.65f);
			sl.playSound(null, sp.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.8f, 0.65f);
			sl.sendParticles(dust, sp.getX(), sp.getY() + 1.1, sp.getZ(), 28, 3.2, 0.8, 3.2, 0.14);
			for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(6.0), LivingEntity::isAlive)) {
				if (hit == sp) continue;
				hit.hurtServer(sl, sl.damageSources().playerAttack(sp), 24.0f);
				hit.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1));
			}
			return;
		}

		// BLACK (VENOM):
		// - Normal (X / RMB): crouch looking steep down -> Obsidian shield wall; otherwise GIANT 3D CRUSH HAND!
		// - Alt (Shift+X / Shift+RMB): GIANT 3D SPIN & HURL HAND (~35-45 blk throw!)
		if (!alt && !aiCaster && sp.isCrouching() && sp.getXRot() > 50.0f) {
			d.whipCd = 42;
			buildTempWall(sl, sp, look, Blocks.OBSIDIAN.defaultBlockState(), 100);
			sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.5f, 0.55f);
			sl.sendParticles(dust, sp.getX() + look.x * 2.0, sp.getY() + 0.6, sp.getZ() + look.z * 2.0, 20, 1.2, 0.6, 1.2, 0.12);
			return;
		}
		if (VenomHandEntity.hasActiveHand(sl, sp)) {
			return;
		}
		int mode = alt ? VenomHandEntity.MODE_SPIN_THROW : VenomHandEntity.MODE_CRUSH;
		VenomHandEntity hand = VenomHandEntity.spawn(sl, sp, forcedTarget, look, mode, VAR_BLACK, 1.15f, aiCaster);
		if (hand != null) {
			d.whipCd = hand.isDry() ? 26 : (alt ? 54 : 62);
		}
	}

	/** Elastic Web-Swing OR Web-Wad Snare/Pull (used by Web Shooters AND 0.1% Organic Spider power!) */
	public static void triggerWebShoot(ServerLevel sl, ServerPlayer sp, boolean organic) {
		PowerData d = getData(sl, sp.getUUID());
		if (organic && d.spider < 2) return;
		if (d.webCd > 0) return;
		d.webCd = organic ? 8 : 12;

		Vec3 eye = sp.getEyePosition();
		Vec3 look = sp.getLookAngle().normalize();
		Vec3 end = eye.add(look.scale(52.0));

		if (sp.isCrouching()) {
			LivingEntity target = null;
			double best = 24.0;
			for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(eye.add(look.scale(10.0)), 14.0, 10.0, 14.0), LivingEntity::isAlive)) {
				if (le == sp) continue;
				Vec3 to = le.getEyePosition().subtract(eye);
				double dist = to.length();
				if (dist < best && to.normalize().dot(look) > 0.85) {
					best = dist;
					target = le;
				}
			}
			if (target != null) {
				drawWebLine(sl, eye.add(0, -0.2, 0), target.position().add(0, 1.0, 0), organic);
				target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 90, 5));
				Vec3 pull = sp.position().subtract(target.position()).normalize().scale(1.1);
				target.push(pull.x, 0.38, pull.z);
				sl.playSound(null, sp.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 1.2f, 1.7f);
				return;
			}
		}

		BlockHitResult hit = sl.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, sp));
		Vec3 anchor = hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : eye.add(look.scale(26.0));
		drawWebLine(sl, eye.add(0, -0.2, 0), anchor, organic);
		Vec3 zip = anchor.subtract(sp.position()).normalize().scale(1.65).add(0.0, 0.35, 0.0);
		sp.setDeltaMovement(zip);
		sp.fallDistance = 0.0f;
		sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), sp.getDeltaMovement()));
		sl.playSound(null, sp.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 1.1f, 1.55f);
	}

	private static void drawWebLine(ServerLevel sl, Vec3 a, Vec3 b, boolean organic) {
		DustParticleOptions web = new DustParticleOptions(organic ? 0xFFFFEFA8 : 0xFFFFFFFF, organic ? 1.15f : 0.95f);
		int steps = (int) Math.min(48, Math.max(8, a.distanceTo(b) * 1.8));
		for (int i = 1; i <= steps; i++) {
			Vec3 pt = a.lerp(b, i / (double) steps);
			sl.sendParticles(web, pt.x, pt.y, pt.z, 1, 0.02, 0.02, 0.02, 0.0);
		}
	}
}