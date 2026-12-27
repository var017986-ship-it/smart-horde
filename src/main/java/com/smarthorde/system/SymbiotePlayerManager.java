package com.smarthorde.system;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.SymbioteEntity;
import com.smarthorde.entity.SymbioteFxEntity;
import com.smarthorde.entity.SymbioteLimbEntity;
import com.smarthorde.entity.VenomHandEntity;
import com.smarthorde.network.PlayerPowersSyncPayload;
import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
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
		transient boolean berserkForced = false;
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
		SymbioteLimbEntity.clearAll();
		SymbioteBrain.clear();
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
		d.berserkForced = false;
		SymbioteBrain.reset(sp.getUUID());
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
		d.berserkForced = false;
		SymbioteBrain.reset(sp.getUUID());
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
		d.berserkForced = false;
		SymbioteBrain.reset(sp.getUUID());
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

				// White Anti-Venom auto-guardian (saves player at <22% HP without turning hostile!)
				if (d.symbiote == VAR_WHITE && !sp.isCreative() && !sp.isSpectator()) {
					SymbioteBrain.tickWhiteGuardian(sl, sp);
				}

				// AUTONOMOUS PvP BLACKOUT BERSERK (non-White Symbiotes when HP <= 25% OR /smarthorde berserk!)
				if (d.symbiote != VAR_WHITE && !sp.isSpectator()) {
					if (d.berserkTicks <= 0 && !sp.isCreative() && d.berserkCd <= 0 && sp.getHealth() <= sp.getMaxHealth() * 0.25f) {
						d.berserkTicks = 160; // 8.0s full autonomous PvP takeover!
						d.berserkForced = false;
						d.berserkCd = 900;
						d.suitActive = true;
						SymbioteBrain.reset(sp.getUUID());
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
					if (d.berserkTicks > 0 && (d.berserkForced || !sp.isCreative())) {
						d.berserkTicks--;
						runAutonomousPvpBrain(sl, sp, d);
						if (d.berserkTicks == 0 || (!d.berserkForced && sp.getHealth() > sp.getMaxHealth() * 0.78f)) {
							d.berserkTicks = 0;
							d.berserkForced = false;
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
	 * Immediately activates the situational AI takeover (used by /smarthorde berserk).
	 * Does NOT apply Blindness/Darkness so the player can watch the full 3D tactical AI in action!
	 * White Anti-Venom never turns hostile — triggers Radiant Wings + Cocoon rescue instead.
	 */
	public static void forceBerserk(ServerLevel sl, ServerPlayer sp, int ticks) {
		PowerData d = getData(sl, sp.getUUID());
		if (d.symbiote < 0) {
			sp.sendOverlayMessage(Component.literal("§c[СИМБИОТ] Сначала надень симбиота!"));
			return;
		}
		if (d.symbiote == VAR_WHITE) {
			d.suitActive = true;
			applySuitAttributes(sp, d.symbiote, true);
			sp.heal(16.0f);
			sp.clearFire();
			sp.removeEffect(MobEffects.POISON);
			sp.removeEffect(MobEffects.WITHER);
			SymbioteLimbEntity.spawn(sl, sp, VAR_WHITE, SymbioteLimbEntity.KIND_ANTI_VENOM_WINGS,
					sp.getEyePosition(), null, 50, 1.2f);
			SymbioteLimbEntity.spawn(sl, sp, VAR_WHITE, SymbioteLimbEntity.KIND_ARMOR_COCOON,
					sp.position().add(0.0, 1.0, 0.0), null, 56, 1.12f);
			SymbioteFxEntity.spawnFx(sl, SymbioteFxEntity.KIND_WHITE_PURIFY_NOVA, sp,
					sp.position().add(0.0, 0.1, 0.0), new Vec3(0.0, 1.0, 0.0), 36, 1.1f, 0);
			sl.playSound(null, sp.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.8f, 1.4f);
			syncToAll(sl, sp, d);
			sp.sendOverlayMessage(Component.literal("§f[Анти-Веном] §aБелый симбиот не становится враждебным — Крылья и Кокон защиты!"));
			return;
		}
		int dur = Math.max(40, ticks);
		d.berserkTicks = dur;
		d.berserkForced = true;
		d.berserkCd = 0;
		d.suitActive = true;
		SymbioteBrain.reset(sp.getUUID());
		applySuitAttributes(sp, d.symbiote, true);
		sp.addEffect(new MobEffectInstance(MobEffects.STRENGTH, dur, 1, false, false, false));
		sp.addEffect(new MobEffectInstance(MobEffects.SPEED, dur, 1, false, false, false));
		sp.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, dur, 0, false, false, false));
		sl.playSound(null, sp.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 2.2f, 0.85f);
		sl.playSound(null, sp.blockPosition(), ModSounds.MIMIC_LUNGE, SoundSource.HOSTILE, 1.8f, 0.65f);
		syncToAll(sl, sp, d);
		sp.sendOverlayMessage(Component.literal("§d§l[ИИ-БЕРСЕРК] §f" + variantName(d.symbiote) + " §eперехватил управление на " + (dur / 20) + "с!"));
	}

	/**
	 * Delegates autonomous PvP takeover to SymbioteBrain (full situational AI + real hotbar + 3D limbs!).
	 */
	private static void runAutonomousPvpBrain(ServerLevel sl, ServerPlayer sp, PowerData d) {
		SymbioteBrain.tickTakeover(sl, sp, d.symbiote, d.berserkTicks);
	}

	static void buildTempWall(ServerLevel sl, ServerPlayer sp, Vec3 dir, net.minecraft.world.level.block.state.BlockState block, int ticks) {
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
		if (d.symbiote < 0 || !d.suitActive) return;
		// Combo Grab -> DEVOUR/BITE! Allow pressing X/RMB while choking someone in VenomHand even during whipCd.
		if (!alt && d.symbiote == VAR_BLACK && VenomHandEntity.hasActiveHand(sl, sp)) {
			if (VenomHandEntity.tryDevourHeld(sl, sp)) {
				d.whipCd = 36;
			}
			return;
		}
		if (d.whipCd > 0) return;
		executeAbility(sl, sp, d, null, alt);
	}

	private static LivingEntity findTargetInCone(ServerLevel sl, ServerPlayer sp, Vec3 eye, Vec3 look, double maxDist, double minDot) {
		LivingEntity tgt = null;
		double best = maxDist;
		for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(eye.add(look.scale(maxDist * 0.5)), maxDist + 4.0, 9.0, maxDist + 4.0), LivingEntity::isAlive)) {
			if (le == sp) continue;
			Vec3 to = le.getEyePosition().subtract(eye);
			double len = to.length();
			if (len > 0.2 && len < best && to.normalize().dot(look) > minDot) {
				best = len;
				tgt = le;
			}
		}
		return tgt;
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
			// GREEN (TOXIN): Shift+X/RMB -> 3D Protective Cocoon + Slime wall; X/RMB -> Giant 3D Toxin Cannon + 3 Acid Globs!
			if (alt) {
				d.whipCd = 48;
				SymbioteLimbEntity.spawn(sl, sp, VAR_GREEN, SymbioteLimbEntity.KIND_ARMOR_COCOON,
						sp.position().add(0.0, 1.0, 0.0), null, 56, 1.12f);
				buildTempWall(sl, sp, look, Blocks.SLIME_BLOCK.defaultBlockState(), 100);
				sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.6f, 0.5f);
				return;
			}
			d.whipCd = 42;
			if (sp.isCrouching()) {
				buildTempWall(sl, sp, look, Blocks.SLIME_BLOCK.defaultBlockState(), 100);
			}
			LivingEntity aimTgt = forcedTarget != null ? forcedTarget : findTargetInCone(sl, sp, eye, look, 20.0, 0.65);
			SymbioteBrain.castGreenToxinCannon(sl, sp, aimTgt, look, 1.15f);
			return;
		}

		if (v == VAR_PURPLE) {
			// PURPLE (PHANTOM): Shift+X/RMB with no target -> Grapple Tendril swing! Otherwise Void Rift + Twin Phantom Scythes!
			LivingEntity tgt = forcedTarget != null ? forcedTarget : findTargetInCone(sl, sp, eye, look, 16.0, 0.72);
			if (alt && tgt == null && !aiCaster) {
				BlockHitResult hit = sl.clip(new ClipContext(eye, eye.add(look.scale(22.0)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, sp));
				if (hit.getType() == HitResult.Type.BLOCK && hit.getLocation().distanceTo(eye) >= 3.0) {
					d.whipCd = 24;
					Vec3 anchor = hit.getLocation();
					SymbioteLimbEntity.spawn(sl, sp, VAR_PURPLE, SymbioteLimbEntity.KIND_GRAPPLE_TENDRIL, anchor, null, 24, 1.1f);
					Vec3 zip = anchor.subtract(sp.position()).normalize().scale(1.45).add(0.0, 0.42, 0.0);
					sp.setDeltaMovement(zip);
					sp.fallDistance = 0.0f;
					sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), zip));
					sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.4f, 0.8f);
					return;
				}
			}
			d.whipCd = 42;
			SymbioteBrain.castPurplePhantomBlink(sl, sp, tgt, look, false);
			return;
		}

		if (v == VAR_WHITE) {
			// WHITE (ANTI-VENOM): Shift+X/RMB -> Radiant Cocoon shell; X/RMB -> Radiant Wings + Purification Nova!
			sp.removeEffect(MobEffects.POISON);
			sp.removeEffect(MobEffects.WITHER);
			sp.clearFire();
			if (alt) {
				d.whipCd = 46;
				sp.heal(8.0f);
				SymbioteLimbEntity.spawn(sl, sp, VAR_WHITE, SymbioteLimbEntity.KIND_ARMOR_COCOON,
						sp.position().add(0.0, 1.0, 0.0), null, 56, 1.12f);
				sl.playSound(null, sp.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.5f, 1.55f);
				return;
			}
			d.whipCd = 42;
			sp.heal(12.0f);
			SymbioteLimbEntity.spawn(sl, sp, VAR_WHITE, SymbioteLimbEntity.KIND_ANTI_VENOM_WINGS,
					sp.getEyePosition(), null, 48, 1.15f);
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
			// RED (CARNAGE): Shift+X/RMB w/ prey <= 6 blks -> Devour Maw bite! Otherwise Giant Twin Carnage Axes + Blade Storm!
			if (alt && !aiCaster) {
				LivingEntity prey = findTargetInCone(sl, sp, eye, look, 6.2, 0.55);
				if (prey != null && !SymbioteLimbEntity.isBossExcluded(prey)) {
					d.whipCd = 38;
					SymbioteLimbEntity.spawn(sl, sp, VAR_RED, SymbioteLimbEntity.KIND_DEVOUR_MAW,
							prey.getEyePosition(), prey, 22, 1.2f);
					sl.playSound(null, prey.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 2.0f, 0.42f);
					return;
				}
			}
			d.whipCd = 28;
			LivingEntity tgt = forcedTarget != null ? forcedTarget : findTargetInCone(sl, sp, eye, look, 8.0, 0.5);
			SymbioteBrain.castRedCarnageAxes(sl, sp, tgt, look, 1.2f);
			return;
		}

		// BLACK (VENOM):
		// - X / RMB: if holding victim -> Devour combo (handled above); crouch looking down -> Obsidian wall; else Giant 3D CRUSH Hand!
		// - Shift+X / Shift+RMB: crouch looking down -> 3D Armor Cocoon; target in cone -> SPIN_THROW; aimed wall/tree -> 3D GRAPPLE_TENDRIL!
		if (!aiCaster && sp.isCrouching() && sp.getXRot() > 50.0f) {
			if (alt) {
				d.whipCd = 48;
				SymbioteLimbEntity.spawn(sl, sp, VAR_BLACK, SymbioteLimbEntity.KIND_ARMOR_COCOON,
						sp.position().add(0.0, 1.0, 0.0), null, 56, 1.12f);
				sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.6f, 0.45f);
			} else {
				d.whipCd = 42;
				buildTempWall(sl, sp, look, Blocks.OBSIDIAN.defaultBlockState(), 100);
				sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.5f, 0.55f);
				sl.sendParticles(dust, sp.getX() + look.x * 2.0, sp.getY() + 0.6, sp.getZ() + look.z * 2.0, 20, 1.2, 0.6, 1.2, 0.12);
			}
			return;
		}
		if (VenomHandEntity.hasActiveHand(sl, sp)) {
			return;
		}
		if (alt && !aiCaster && VenomHandEntity.findBestTarget(sl, sp, look, VenomHandEntity.MAX_RANGE, VAR_BLACK) == null) {
			BlockHitResult hit = sl.clip(new ClipContext(eye, eye.add(look.scale(24.0)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, sp));
			if (hit.getType() == HitResult.Type.BLOCK && hit.getLocation().distanceTo(eye) >= 3.5) {
				d.whipCd = 24;
				Vec3 anchor = hit.getLocation();
				SymbioteLimbEntity.spawn(sl, sp, VAR_BLACK, SymbioteLimbEntity.KIND_GRAPPLE_TENDRIL, anchor, null, 24, 1.1f);
				Vec3 zip = anchor.subtract(sp.position()).normalize().scale(1.45).add(0.0, 0.42, 0.0);
				sp.setDeltaMovement(zip);
				sp.fallDistance = 0.0f;
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), zip));
				sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.4f, 0.8f);
				return;
			}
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