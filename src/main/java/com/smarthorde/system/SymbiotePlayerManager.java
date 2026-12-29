package com.smarthorde.system;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.block.BioIncubatorBlock;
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
import net.minecraft.world.item.ItemStack;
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
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Persistent Player Powers Manager supporting all 11 Symbiote species (0..10):
 *   0 = Black (Venom)      — organic web on Z, giant hand & fist slam, crouch stealth cloak
 *   1 = Red (Carnage)      — twin axes + dart volley, arrow-immune, high bell resist
 *   2 = White (Anti-Venom) — synthesis-only, burns symbiotes, full fire+bell immunity, strips buffs
 *   3 = Green (Lasher)     — 12-whip crowd control (7 blk radius), extra reach
 *   4 = Purple (Agony)     — acid mortar (melts armor), chem-immune, converts poisons to Strength
 *   5 = Toxin              — strongest stats, weapon forge cycle, 80-blk scent glow, low fire mult
 *   6 = Scream             — golden hair-whips snare (16 blks), Speed II + Jump II
 *   7 = Riot               — heavy hammer slam (46 dmg) & armor shield, max armor & knockback resist
 *   8 = Phage              — serrated saw-claw flurry, Haste II + Attack Speed, 50% armor pierce
 *   9 = Scorn              — hijacks nearby turrets/drones + cyber-lightning, fire-immune, water penalty
 *  10 = Hybrid (4-in-1)    — acid + multi-whips + heavy shield + smooth airborne wing gliding
 */
public final class SymbiotePlayerManager {
	public static final int VAR_NONE = -1;
	public static final int VAR_BLACK = SymbioteSpecies.VAR_BLACK;
	public static final int VAR_RED = SymbioteSpecies.VAR_RED;
	public static final int VAR_WHITE = SymbioteSpecies.VAR_WHITE;
	public static final int VAR_GREEN = SymbioteSpecies.VAR_GREEN;
	public static final int VAR_PURPLE = SymbioteSpecies.VAR_PURPLE;
	public static final int VAR_TOXIN = SymbioteSpecies.VAR_TOXIN;
	public static final int VAR_SCREAM = SymbioteSpecies.VAR_SCREAM;
	public static final int VAR_RIOT = SymbioteSpecies.VAR_RIOT;
	public static final int VAR_PHAGE = SymbioteSpecies.VAR_PHAGE;
	public static final int VAR_SCORN = SymbioteSpecies.VAR_SCORN;
	public static final int VAR_HYBRID = SymbioteSpecies.VAR_HYBRID;

	private static final Identifier HP_MOD_ID = SmartHordeMod.id("symbiote_max_hp");
	private static final Identifier DMG_MOD_ID = SmartHordeMod.id("symbiote_attack_dmg");
	private static final Identifier SPIDER_DMG_MOD_ID = SmartHordeMod.id("spider_attack_dmg");
	private static final Identifier ARMOR_MOD_ID = SmartHordeMod.id("symbiote_armor");
	private static final Identifier TOUGH_MOD_ID = SmartHordeMod.id("symbiote_toughness");
	private static final Identifier KB_MOD_ID = SmartHordeMod.id("symbiote_kb_resist");
	private static final Identifier ATK_SPD_MOD_ID = SmartHordeMod.id("symbiote_attack_speed");
	private static final Identifier REACH_MOD_ID = SmartHordeMod.id("symbiote_reach");

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String FILE = "smarthorde_powers.json";
	private static final Type MAP_TYPE = new TypeToken<Map<String, PowerData>>() {}.getType();

	private static final class PowerData {
		int symbiote = -1;
		boolean suitActive = true;
		int spider = 0;
		int weaponMode = 0; // Toxin weapon forge cycle: 0=Sword, 1=Spear, 2=Hammer
		public static final int ABILITY_CD_TICKS = 500; // 25s cooldown for ALL active abilities
		public static final int DEVOUR_CD_TICKS = 1200; // 60s (1 min) cooldown for Devour / Bite-to-heal
		transient int berserkTicks = 0;
		transient boolean berserkForced = false;
		transient int berserkCd = 0;
		transient int whipCd = 0;
		transient int devourCd = 0;
		transient int webCd = 0;
		transient int senseCd = 0;
		transient int scentCd = 0;
		transient int shieldCd = 0;
	}

	private static final Map<String, Map<String, PowerData>> WORLDS = new HashMap<>();
	private static final Map<UUID, PowerData> SIEGE_TEMP = new HashMap<>();
	private static long lastSave = 0L;

	private SymbiotePlayerManager() {
	}

	public static void clear() {
		WORLDS.clear();
		SIEGE_TEMP.clear();
		VenomHandEntity.clearAll();
		SymbioteLimbEntity.clearAll();
		SymbioteBrain.clear();
		SymbioteHiveManager.clear();
		BioIncubatorBlock.clear();
		lastSave = 0L;
	}

	public static int variantColorHex(int v) {
		return v < 0 ? 0xFF141824 : SymbioteSpecies.colorHex(v);
	}

	public static String variantName(int v) {
		return v < 0 ? "Нет" : SymbioteSpecies.nameRu(v);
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

	private static PowerData getActiveData(ServerLevel sl, UUID id) {
		if (GameModeManager.isArcade(sl)) {
			PowerData temp = SIEGE_TEMP.get(id);
			if (temp != null) return temp;
		}
		return getData(sl, id);
	}

	private static boolean isAllowedHere(ServerLevel sl, Player p) {
		return GameModeManager.isFullMode(sl) || (GameModeManager.isArcade(sl) && SIEGE_TEMP.containsKey(p.getUUID()));
	}

	public static boolean hasTempSiegeSymbiote(UUID id) {
		return SIEGE_TEMP.containsKey(id);
	}

	/** Bonds a REAL temporary Symbiote suit & abilities inside Arena Siege (never alters live-world save data!). */
	public static void bondTempSiegeSymbiote(ServerLevel sl, ServerPlayer sp, int variant) {
		variant = SymbioteSpecies.clamp(variant);
		PowerData d = new PowerData();
		d.symbiote = variant;
		d.suitActive = true;
		SIEGE_TEMP.put(sp.getUUID(), d);
		SymbioteBrain.reset(sp.getUUID());
		applySuitAttributes(sp, variant, true);
		syncToAll(sl, sp, d);
		sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.8f, 0.55f);
		sl.playSound(null, sp.blockPosition(), ModSounds.MIMIC_LUNGE, SoundSource.PLAYERS, 1.0f, 0.72f);
		sl.sendParticles(new DustParticleOptions(variantColorHex(variant), 1.9f), sp.getX(), sp.getY() + 1.0, sp.getZ(), 36, 0.6, 0.85, 0.6, 0.14);
		sp.sendSystemMessage(Component.literal("§d§l[СИМБИОТ] §fСлит с §e" + variantName(variant)
				+ " §7на этот матч! §eX/ПКМ§f — способность | §eShift+X§f — альт | §eK§f — скрыть костюм!"));
	}

	/** Strips temporary Arena Siege Symbiote cleanly on exit/death/match end. */
	public static void clearTempSiegeSymbiote(ServerLevel sl, ServerPlayer sp) {
		if (SIEGE_TEMP.remove(sp.getUUID()) != null) {
			SymbioteBrain.reset(sp.getUUID());
			applySuitAttributes(sp, -1, false);
			PlayerPowersSyncPayload pkt = new PlayerPowersSyncPayload(sp.getId(), -1, 0, false, false);
			if (sl != null) {
				for (ServerPlayer viewer : sl.players()) {
					ServerPlayNetworking.send(viewer, pkt);
				}
			} else {
				ServerPlayNetworking.send(sp, pkt);
			}
		}
	}

	public static int getSymbiote(ServerLevel sl, Player p) { return getActiveData(sl, p.getUUID()).symbiote; }
	public static int getSpiderPower(ServerLevel sl, Player p) { return getActiveData(sl, p.getUUID()).spider; }
	public static boolean isSuitActive(ServerLevel sl, Player p) { return getActiveData(sl, p.getUUID()).suitActive; }

	public static boolean isArrowImmune(ServerLevel sl, Player p) {
		if (!isAllowedHere(sl, p)) return false;
		PowerData d = getActiveData(sl, p.getUUID());
		return d.symbiote >= 0 && d.suitActive && SymbioteSpecies.isArrowImmune(d.symbiote);
	}

	public static boolean isChemImmune(ServerLevel sl, Player p) {
		PowerData d = getActiveData(sl, p.getUUID());
		return d.symbiote >= 0 && d.suitActive && SymbioteSpecies.isChemImmune(d.symbiote);
	}

	public static boolean isFireImmune(ServerLevel sl, Player p) {
		if (!isAllowedHere(sl, p)) return false;
		PowerData d = getActiveData(sl, p.getUUID());
		return d.symbiote >= 0 && d.suitActive
				&& (d.symbiote == VAR_WHITE || d.symbiote == VAR_SCORN || SymbioteSpecies.fireMult(d.symbiote) <= 0.0f);
	}

	public static float getFireMult(ServerLevel sl, Player p) {
		PowerData d = getData(sl, p.getUUID());
		if (d.symbiote < 0 || !d.suitActive) return 1.0f;
		if (d.symbiote == VAR_WHITE || d.symbiote == VAR_SCORN) return 0.0f;
		return SymbioteSpecies.fireMult(d.symbiote);
	}

	/** Helper for FEAST_SERUM right-click: converts bonded Venom (0) directly into Anti-Venom (2)! */
	public static boolean tryUseFeastSerum(ServerLevel sl, ServerPlayer sp, ItemStack stack) {
		if (!GameModeManager.isFullMode(sl)) {
			sp.sendOverlayMessage(Component.literal("§cДоступно только в режиме «С дополнениями»!"));
			return false;
		}
		if (getSymbiote(sl, sp) != VAR_BLACK) {
			sp.sendOverlayMessage(Component.literal(
					"§f[Сыворотка FEAST] §7Используй с §8Веномом §7или положи с его спорой в §bБио-Инкубатор§7!"
			));
			return false;
		}
		if (!sp.isCreative()) {
			stack.shrink(1);
		}
		bondSymbiote(sl, sp, VAR_WHITE);
		sl.playSound(null, sp.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.8f, 1.45f);
		sl.sendParticles(ParticleTypes.END_ROD, sp.getX(), sp.getY() + 1.0, sp.getZ(), 36, 0.7, 1.2, 0.7, 0.14);
		sp.sendOverlayMessage(Component.literal("§f§l[FEAST] §eВеном очищен и перерождён в §fАнти-Венома§e!"));
		return true;
	}

	public static void bondSymbiote(ServerLevel sl, ServerPlayer sp, int variant) {
		variant = SymbioteSpecies.clamp(variant);
		PowerData d = getData(sl, sp.getUUID());
		d.symbiote = variant;
		d.suitActive = true;
		d.weaponMode = 0;
		d.scentCd = 0;
		d.berserkTicks = 0;
		d.berserkForced = false;
		SymbioteBrain.reset(sp.getUUID());
		applySuitAttributes(sp, variant, true);
		save(sl);
		syncToAll(sl, sp, d);
		sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.8f, 0.55f);
		sl.playSound(null, sp.blockPosition(), ModSounds.MIMIC_LUNGE, SoundSource.PLAYERS, 1.0f, variant == VAR_WHITE ? 1.25f : 0.72f);
		sl.sendParticles(new DustParticleOptions(variantColorHex(variant), 1.8f), sp.getX(), sp.getY() + 1.0, sp.getZ(), 32, 0.55, 0.8, 0.55, 0.14);
		sp.sendOverlayMessage(Component.literal("§d§l[СИМБИОТ] §f" + variantName(variant)
				+ " §7| §eПКМ/X§f — способность | §eShift+X/ПКМ§f — альт | §eK§f — снять | §eShift+K§f — выкинуть!"));
	}

	/** Temporarily strips active symbiote & spider attributes/visuals when entering HUB or FUN mode (saved data preserved!). */
	public static void neutralizeForNonFull(ServerPlayer sp) {
		applySuitAttributes(sp, -1, false);
		applySpiderAttributes(sp, 0);
		ServerPlayNetworking.send(sp, new PlayerPowersSyncPayload(sp.getId(), -1, 0, false, false));
	}

	/** Re-applies saved symbiote & spider attributes/visuals when returning to FULL mode. */
	public static void restoreForFull(ServerLevel sl, ServerPlayer sp) {
		if (!GameModeManager.isFullMode(sl)) return;
		PowerData d = getData(sl, sp.getUUID());
		applySuitAttributes(sp, d.symbiote, d.suitActive);
		applySpiderAttributes(sp, d.spider);
		syncToAll(sl, sp, d);
	}

	public static void toggleSuit(ServerLevel sl, ServerPlayer sp) {
		if (!isAllowedHere(sl, sp)) return;
		PowerData d = getActiveData(sl, sp.getUUID());
		if (d.symbiote < 0 || d.berserkTicks > 0) return;
		d.suitActive = !d.suitActive;
		applySuitAttributes(sp, d.symbiote, d.suitActive);
		if (GameModeManager.isFullMode(sl)) save(sl);
		syncToAll(sl, sp, d);
		sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.2f, d.suitActive ? 0.65f : 1.35f);
		sl.sendParticles(new DustParticleOptions(variantColorHex(d.symbiote), 1.5f), sp.getX(), sp.getY() + 1.0, sp.getZ(), 20, 0.45, 0.65, 0.45, 0.1);
		int hpText = (int) Math.round(SymbioteSpecies.hpBonus(d.symbiote) * 0.42);
		sp.sendOverlayMessage(Component.literal(d.suitActive
				? "§d[СИМБИОТ] §aКостюм ВКЛ §7(+" + hpText + " HP)"
				: "§7[СИМБИОТ] Оболочка скрыта (K — вернуть)"));
	}

	public static void ejectSymbiote(ServerLevel sl, ServerPlayer sp) {
		if (!GameModeManager.isFullMode(sl)) return;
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
		d.weaponMode = 0;
		d.scentCd = 0;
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
		applySpiderAttributes(sp, tier);
		save(sl);
		syncToAll(sl, sp, d);
		// Silent acquisition — NO spoiler chat/overlay announcement!
		sl.playSound(null, sp.blockPosition(), SoundEvents.SPIDER_AMBIENT, SoundSource.PLAYERS, 0.7f, 1.35f);
	}

	private static void applySpiderAttributes(ServerPlayer sp, int spiderTier) {
		var dmg = sp.getAttribute(Attributes.ATTACK_DAMAGE);
		if (dmg != null) {
			dmg.removeModifier(SPIDER_DMG_MOD_ID);
			if (spiderTier >= 1) {
				// 1.0 base bare-hand + 6.0 = 7.0 HP per punch (7x normal human strength!)
				dmg.addPermanentModifier(new AttributeModifier(SPIDER_DMG_MOD_ID, 6.0, AttributeModifier.Operation.ADD_VALUE));
			}
		}
	}

	public static void clearAll(ServerLevel sl, ServerPlayer sp) {
		PowerData d = getData(sl, sp.getUUID());
		d.symbiote = -1;
		d.suitActive = false;
		d.spider = 0;
		d.weaponMode = 0;
		d.scentCd = 0;
		d.berserkTicks = 0;
		d.berserkForced = false;
		SymbioteBrain.reset(sp.getUUID());
		applySuitAttributes(sp, -1, false);
		applySpiderAttributes(sp, 0);
		save(sl);
		syncToAll(sl, sp, d);
		sp.sendOverlayMessage(Component.literal("§7Все способности симбиота и паука сброшены."));
	}

	private static void applySuitAttributes(ServerPlayer sp, int variant, boolean active) {
		var hp = sp.getAttribute(Attributes.MAX_HEALTH);
		var dmg = sp.getAttribute(Attributes.ATTACK_DAMAGE);
		var armor = sp.getAttribute(Attributes.ARMOR);
		var tough = sp.getAttribute(Attributes.ARMOR_TOUGHNESS);
		var kb = sp.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
		var atkSpd = sp.getAttribute(Attributes.ATTACK_SPEED);
		var reach = sp.getAttribute(Attributes.ENTITY_INTERACTION_RANGE);

		if (hp != null) {
			hp.removeModifier(HP_MOD_ID);
			if (active && variant >= 0) {
				double playerHp = Math.round(SymbioteSpecies.hpBonus(variant) * 0.42);
				hp.addPermanentModifier(new AttributeModifier(HP_MOD_ID, playerHp, AttributeModifier.Operation.ADD_VALUE));
			} else if (sp.getHealth() > sp.getMaxHealth()) {
				sp.setHealth(sp.getMaxHealth());
			}
		}
		if (dmg != null) {
			dmg.removeModifier(DMG_MOD_ID);
			if (active && variant >= 0) {
				dmg.addPermanentModifier(new AttributeModifier(DMG_MOD_ID, SymbioteSpecies.dmgBonus(variant), AttributeModifier.Operation.ADD_VALUE));
			}
		}
		if (armor != null) {
			armor.removeModifier(ARMOR_MOD_ID);
			if (active && variant >= 0) {
				armor.addPermanentModifier(new AttributeModifier(ARMOR_MOD_ID, SymbioteSpecies.armorBonus(variant), AttributeModifier.Operation.ADD_VALUE));
			}
		}
		if (tough != null) {
			tough.removeModifier(TOUGH_MOD_ID);
			if (active && variant >= 0) {
				double bonus = variant == VAR_RIOT ? 8.0 : (variant == VAR_TOXIN || variant == VAR_HYBRID ? 6.0 : 4.0);
				tough.addPermanentModifier(new AttributeModifier(TOUGH_MOD_ID, bonus, AttributeModifier.Operation.ADD_VALUE));
			}
		}
		if (kb != null) {
			kb.removeModifier(KB_MOD_ID);
			if (active && variant >= 0) {
				double bonus = variant == VAR_RIOT ? 0.85 : (variant == VAR_HYBRID ? 0.55 : (variant == VAR_TOXIN ? 0.45 : 0.0));
				if (bonus > 0.0) {
					kb.addPermanentModifier(new AttributeModifier(KB_MOD_ID, bonus, AttributeModifier.Operation.ADD_VALUE));
				}
			}
		}
		if (atkSpd != null) {
			atkSpd.removeModifier(ATK_SPD_MOD_ID);
			if (active && variant >= 0) {
				double bonus = variant == VAR_PHAGE ? 1.6 : (variant == VAR_TOXIN ? 0.6 : 0.0);
				if (bonus > 0.0) {
					atkSpd.addPermanentModifier(new AttributeModifier(ATK_SPD_MOD_ID, bonus, AttributeModifier.Operation.ADD_VALUE));
				}
			}
		}
		if (reach != null) {
			reach.removeModifier(REACH_MOD_ID);
			if (active && variant >= 0) {
				double bonus = variant == VAR_GREEN ? 1.0 : (variant == VAR_HYBRID ? 0.75 : 0.0);
				if (bonus > 0.0) {
					reach.addPermanentModifier(new AttributeModifier(REACH_MOD_ID, bonus, AttributeModifier.Operation.ADD_VALUE));
				}
			}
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
				if (d.symbiote < 0) continue;
				if (SymbioteSpecies.isBellImmune(d.symbiote)) {
					if (d.symbiote == VAR_WHITE) {
						sp.sendOverlayMessage(Component.literal("§f[Анти-Веном] §aПолный иммунитет к звуку колокола!"));
					} else {
						sp.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 25, 0, false, false, false));
						sp.sendOverlayMessage(Component.literal("§e[" + variantName(d.symbiote) + "] §aВысокое сопротивление колоколу!"));
					}
					continue;
				}
				if (SymbioteSpecies.bellResist(d.symbiote) >= 0.5f || d.symbiote == VAR_RED || d.symbiote == VAR_TOXIN) {
					float resist = SymbioteSpecies.bellResist(d.symbiote);
					int stunTicks = resist >= 0.7f ? 30 : 50;
					sp.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, stunTicks, 1, false, false, false));
					sp.hurtServer(sl, sl.damageSources().magic(), resist >= 0.7f ? 6.0f : 10.0f);
					sl.sendParticles(new DustParticleOptions(variantColorHex(d.symbiote), 1.5f),
							sp.getX(), sp.getY() + 1.0, sp.getZ(), 14, 0.45, 0.6, 0.45, 0.1);
					sp.sendOverlayMessage(Component.literal("§c[" + variantName(d.symbiote) + "] §eКолокол лишь оглушил симбиота!"));
					continue;
				}
				removeSymbiote(sl, sp, true);
			}
		}
	}

	public static void tick(ServerLevel sl) {
		com.smarthorde.entity.WebLineEntity.tickSafety(sl);
		if (!GameModeManager.isFullMode(sl)) {
			long gtArc = sl.getGameTime();
			for (ServerPlayer sp : sl.players()) {
				PowerData d = getActiveData(sl, sp.getUUID());
				if (d.webCd > 0) d.webCd--;
				// Tick temporary Arena Siege bonded Symbiotes (real cooldowns, passives & suit sync!)
				if (GameModeManager.isArcade(sl) && SIEGE_TEMP.containsKey(sp.getUUID()) && sp.isAlive()) {
					if (d.whipCd > 0) d.whipCd--;
					if (d.devourCd > 0) d.devourCd--;
					if (d.scentCd > 0) d.scentCd--;
					if (d.shieldCd > 0) d.shieldCd--;
					if (gtArc % 20 == 0) {
						applySuitAttributes(sp, d.symbiote, d.suitActive);
						if (d.suitActive) applyPassiveBuffs(sl, sp, d.symbiote, gtArc);
					}
					if (gtArc % 40 == 0) syncToAll(sl, sp, d);
					if (d.suitActive) tickContinuousPassives(sl, sp, d, gtArc);
				}
			}
			return;
		}
		long gt = sl.getGameTime();
		VenomHandEntity.tickHurled(sl);
		for (ServerPlayer sp : sl.players()) {
			if (!sp.isAlive()) continue;
			PowerData d = getData(sl, sp.getUUID());
			if (d.berserkCd > 0) d.berserkCd--;
			if (d.whipCd > 0) d.whipCd--;
			if (d.devourCd > 0) d.devourCd--;
			if (d.webCd > 0) d.webCd--;
			if (d.senseCd > 0) d.senseCd--;
			if (d.scentCd > 0) d.scentCd--;
			if (d.shieldCd > 0) d.shieldCd--;

			if (gt % 40 == 0) {
				syncToAll(sl, sp, d);
			}

			// Spider Powers (1 = Red, 2 = Organic)
			if (d.spider >= 1) {
				sp.fallDistance = 0.0f;
				if (gt % 20 == 0) {
					applySpiderAttributes(sp, d.spider);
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

			// Symbiote Powers (0..10)
			if (d.symbiote >= 0) {
				if (gt % 20 == 0) {
					applySuitAttributes(sp, d.symbiote, d.suitActive);
					if (d.suitActive) {
						applyPassiveBuffs(sl, sp, d.symbiote, gt);
					}
				}

				if (d.suitActive) {
					tickContinuousPassives(sl, sp, d, gt);
					if (sp.horizontalCollision && sp.getDeltaMovement().y < 0.28 && !sp.onGround()) {
						sp.setDeltaMovement(sp.getDeltaMovement().x, 0.34, sp.getDeltaMovement().z);
						sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), sp.getDeltaMovement()));
					}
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

	private static void applyPassiveBuffs(ServerLevel sl, ServerPlayer sp, int v, long gt) {
		int regenAmp = (v == VAR_WHITE || v == VAR_TOXIN) ? 1 : 0;
		sp.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 45, regenAmp, false, false, false));
		sp.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 45, 1, false, false, false));
		switch (v) {
			case VAR_RED -> sp.addEffect(new MobEffectInstance(MobEffects.SPEED, 45, 0, false, false, false));
			case VAR_GREEN -> sp.addEffect(new MobEffectInstance(MobEffects.SPEED, 45, 0, false, false, false));
			case VAR_TOXIN -> sp.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 45, 0, false, false, false));
			case VAR_SCREAM -> {
				sp.addEffect(new MobEffectInstance(MobEffects.SPEED, 45, 1, false, false, false));
				sp.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 45, 1, false, false, false));
			}
			case VAR_RIOT -> sp.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 45, 0, false, false, false));
			case VAR_PHAGE -> sp.addEffect(new MobEffectInstance(MobEffects.HASTE, 45, 1, false, false, false));
			case VAR_SCORN -> {
				if (sp.isInWaterOrRain()) {
					sp.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 35, 0, false, false, false));
					sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, sp.getX(), sp.getY() + 1.0, sp.getZ(), 6, 0.35, 0.5, 0.35, 0.08);
				}
			}
			case VAR_HYBRID -> {
				sp.addEffect(new MobEffectInstance(MobEffects.SPEED, 45, 0, false, false, false));
				sp.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 45, 0, false, false, false));
			}
			default -> {}
		}
	}

	private static void tickContinuousPassives(ServerLevel sl, ServerPlayer sp, PowerData d, long gt) {
		int v = d.symbiote;

		// BLACK (Venom): crouch cloak / stealth!
		if (v == VAR_BLACK && sp.isCrouching() && gt % 10 == 0) {
			sp.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 30, 0, false, false, false));
		}

		// WHITE (Anti-Venom): full fire/poison/wither/darkness purge!
		if (v == VAR_WHITE) {
			if (sp.isOnFire()) sp.clearFire();
			if (gt % 10 == 0) {
				sp.removeEffect(MobEffects.POISON);
				sp.removeEffect(MobEffects.WITHER);
				sp.removeEffect(MobEffects.DARKNESS);
				sp.removeEffect(MobEffects.BLINDNESS);
				sp.removeEffect(MobEffects.NAUSEA);
				sp.removeEffect(MobEffects.WEAKNESS);
				sp.removeEffect(MobEffects.HUNGER);
				sp.removeEffect(MobEffects.MINING_FATIGUE);
			}
		}

		// PURPLE (Agony): chem-immune — converts poisons/nausea/wither into Strength I (80t)!
		if (v == VAR_PURPLE || SymbioteSpecies.isChemImmune(v)) {
			boolean converted = false;
			if (sp.removeEffect(MobEffects.POISON)) converted = true;
			if (sp.removeEffect(MobEffects.NAUSEA)) converted = true;
			if (sp.removeEffect(MobEffects.WITHER)) converted = true;
			if (sp.removeEffect(MobEffects.WEAKNESS)) converted = true;
			if (sp.removeEffect(MobEffects.HUNGER)) converted = true;
			if (converted && v == VAR_PURPLE) {
				sp.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 80, 0, false, false, false));
				sl.playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9f, 1.35f);
				sl.sendParticles(new DustParticleOptions(SymbioteSpecies.colorHex(VAR_PURPLE), 1.4f),
						sp.getX(), sp.getY() + 1.0, sp.getZ(), 10, 0.35, 0.5, 0.35, 0.08);
			}
		}

		// TOXIN: scent-tracking GLOWING pulse onto closest/hostile enemies within 80 blocks every 35t!
		if (v == VAR_TOXIN && d.scentCd <= 0) {
			d.scentCd = 35;
			List<LivingEntity> tracked = sl.getEntitiesOfClass(
					LivingEntity.class,
					sp.getBoundingBox().inflate(80.0),
					le -> le != sp && le.isAlive() && isScentTrackTarget(le)
			);
			if (!tracked.isEmpty()) {
				tracked.sort(Comparator.comparingDouble(le -> le.distanceToSqr(sp)));
				int cap = Math.min(16, tracked.size());
				for (int i = 0; i < cap; i++) {
					tracked.get(i).addEffect(new MobEffectInstance(MobEffects.GLOWING, 45, 0, false, false, false));
				}
			}
		}

		// SCORN: fire-immune + subtle water short-circuit penalty
		if (v == VAR_SCORN) {
			if (sp.isOnFire()) sp.clearFire();
			if (gt % 30 == 0 && sp.isInWater() && !sp.isCreative()) {
				sp.hurtServer(sl, sl.damageSources().lightningBolt(), 1.0f);
				sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, sp.getX(), sp.getY() + 0.9, sp.getZ(), 8, 0.4, 0.45, 0.4, 0.12);
			}
		}

		// HYBRID (4-in-1): smooth wing-membrane gliding while airborne!
		if (v == VAR_HYBRID && !sp.onGround() && !sp.isCrouching() && !sp.getAbilities().flying && !sp.isInWater()) {
			Vec3 vm = sp.getDeltaMovement();
			if (vm.y < -0.18) {
				Vec3 look = sp.getLookAngle();
				Vec3 flatLook = new Vec3(look.x, 0.0, look.z);
				double len = flatLook.length();
				double vx = vm.x;
				double vz = vm.z;
				if (len > 1.0E-4) {
					double fx = flatLook.x / len;
					double fz = flatLook.z / len;
					vx += fx * 0.032;
					vz += fz * 0.032;
					double hSpd = Math.hypot(vx, vz);
					if (hSpd > 0.56) {
						double scale = 0.56 / hSpd;
						vx *= scale;
						vz *= scale;
					}
				}
				Vec3 glide = new Vec3(vx, Math.max(vm.y, -0.18), vz);
				sp.setDeltaMovement(glide);
				sp.fallDistance = 0.0f;
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), glide));
				if (gt % 4 == 0) {
					sl.sendParticles(new DustParticleOptions(SymbioteSpecies.colorHex(VAR_HYBRID), 1.05f),
							sp.getX(), sp.getY() + 0.25, sp.getZ(), 3, 0.35, 0.1, 0.35, 0.02);
				}
			}
		}
	}

	private static boolean isScentTrackTarget(LivingEntity le) {
		if (le instanceof Monster) return true;
		if (le instanceof Player p) return !p.isCreative() && !p.isSpectator();
		if (le instanceof SymbioteEntity s) return s.getVariant() != VAR_TOXIN;
		int hv = SymbioteHostManager.getHostVariant(le);
		return hv >= 0 && hv != VAR_TOXIN;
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
		if (!isAllowedHere(sl, sp)) return;
		PowerData d = getActiveData(sl, sp.getUUID());
		if (d.symbiote < 0 || !d.suitActive) return;
		// Combo Grab -> DEVOUR/BITE for Black Venom (requires 60s devourCd!)
		if (!alt && d.symbiote == VAR_BLACK && VenomHandEntity.hasActiveHand(sl, sp)) {
			if (d.devourCd > 0) {
				int sec = (d.devourCd + 19) / 20;
				sp.sendOverlayMessage(Component.literal("§7Поглощение перезаряжается: §e" + sec + "с"));
				return;
			}
			if (VenomHandEntity.tryDevourHeld(sl, sp)) {
				d.devourCd = PowerData.DEVOUR_CD_TICKS;
				d.whipCd = PowerData.ABILITY_CD_TICKS;
			}
			return;
		}
		if (d.whipCd > 0) {
			int sec = (d.whipCd + 19) / 20;
			sp.sendOverlayMessage(Component.literal("§7Способность перезаряжается: §e" + sec + "с"));
			return;
		}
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

		switch (v) {
			case VAR_RED -> {
				// RED (CARNAGE): Shift+X w/ close prey -> Devour Maw; Shift+X at range -> 5-Dart Volley; X -> Twin Axes!
				if (alt && !aiCaster) {
					LivingEntity prey = findTargetInCone(sl, sp, eye, look, 6.2, 0.55);
					if (prey != null && !SymbioteLimbEntity.isBossExcluded(prey)) {
						if (d.devourCd > 0) {
							int sec = (d.devourCd + 19) / 20;
							sp.sendOverlayMessage(Component.literal("§7Поглощение перезаряжается: §e" + sec + "с"));
							return;
						}
						d.devourCd = PowerData.DEVOUR_CD_TICKS;
						d.whipCd = PowerData.ABILITY_CD_TICKS;
						SymbioteLimbEntity.spawn(sl, sp, VAR_RED, SymbioteLimbEntity.KIND_DEVOUR_MAW,
								prey.getEyePosition(), prey, 22, 1.2f);
						sl.playSound(null, prey.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 2.0f, 0.42f);
						return;
					}
					d.whipCd = PowerData.ABILITY_CD_TICKS;
					SymbioteBrain.castRedDartVolley(sl, sp, look);
					return;
				}
				d.whipCd = PowerData.ABILITY_CD_TICKS;
				LivingEntity tgt = forcedTarget != null ? forcedTarget : findTargetInCone(sl, sp, eye, look, 8.0, 0.5);
				SymbioteBrain.castRedCarnageAxes(sl, sp, tgt, look, 1.2f);
			}
			case VAR_WHITE -> {
				// WHITE (ANTI-VENOM): Shift+X -> Radiant Cocoon + buff strip; X -> Wings + Purification Nova + buff strip!
				sp.removeEffect(MobEffects.POISON);
				sp.removeEffect(MobEffects.WITHER);
				sp.clearFire();
				if (alt) {
					d.whipCd = PowerData.ABILITY_CD_TICKS;
					sp.heal(8.0f);
					SymbioteLimbEntity.spawn(sl, sp, VAR_WHITE, SymbioteLimbEntity.KIND_ARMOR_COCOON,
							sp.position().add(0.0, 1.0, 0.0), null, 56, 1.12f);
					SymbioteBrain.stripEnemyBeneficialEffects(sl, sp, 4.5);
					sl.playSound(null, sp.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.5f, 1.55f);
					return;
				}
				d.whipCd = PowerData.ABILITY_CD_TICKS;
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
				SymbioteBrain.stripEnemyBeneficialEffects(sl, sp, 7.5);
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
			}
			case VAR_GREEN -> {
				// GREEN (LASHER): 12+ whip crowd control (7 blk radius); Shift+X -> Cocoon + Slime wall!
				if (alt) {
					d.whipCd = PowerData.ABILITY_CD_TICKS;
					SymbioteLimbEntity.spawn(sl, sp, VAR_GREEN, SymbioteLimbEntity.KIND_ARMOR_COCOON,
							sp.position().add(0.0, 1.0, 0.0), null, 56, 1.12f);
					buildTempWall(sl, sp, look, Blocks.SLIME_BLOCK.defaultBlockState(), 100);
					sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.6f, 0.5f);
					return;
				}
				d.whipCd = PowerData.ABILITY_CD_TICKS;
				if (sp.isCrouching()) {
					buildTempWall(sl, sp, look, Blocks.SLIME_BLOCK.defaultBlockState(), 100);
				}
				SymbioteBrain.castLasherMultiWhip(sl, sp, VAR_GREEN, 7.0, 18.0f);
			}
			case VAR_PURPLE -> {
				// PURPLE (AGONY): acid mortar (melts armor); Shift+X with no target -> Grapple Tendril or Cocoon!
				LivingEntity tgt = forcedTarget != null ? forcedTarget : findTargetInCone(sl, sp, eye, look, 20.0, 0.62);
				if (alt && tgt == null && !aiCaster) {
					BlockHitResult hit = sl.clip(new ClipContext(eye, eye.add(look.scale(22.0)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, sp));
					if (hit.getType() == HitResult.Type.BLOCK && hit.getLocation().distanceTo(eye) >= 3.0) {
						d.whipCd = PowerData.ABILITY_CD_TICKS;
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
				if (alt && sp.isCrouching()) {
					d.whipCd = PowerData.ABILITY_CD_TICKS;
					SymbioteLimbEntity.spawn(sl, sp, VAR_PURPLE, SymbioteLimbEntity.KIND_ARMOR_COCOON,
							sp.position().add(0.0, 1.0, 0.0), null, 56, 1.12f);
					return;
				}
				d.whipCd = PowerData.ABILITY_CD_TICKS;
				SymbioteBrain.castAgonyAcidMortar(sl, sp, tgt, look, 1.18f);
			}
			case VAR_TOXIN -> {
				// TOXIN: multi-weapon forge (Sword -> Spear -> Hammer); Shift+X -> quick mode swap or Devour Maw!
				if (alt) {
					LivingEntity prey = findTargetInCone(sl, sp, eye, look, 6.2, 0.55);
					if (prey != null && !SymbioteLimbEntity.isBossExcluded(prey)) {
						if (d.devourCd > 0) {
							int sec = (d.devourCd + 19) / 20;
							sp.sendOverlayMessage(Component.literal("§7Поглощение перезаряжается: §e" + sec + "с"));
							return;
						}
						d.devourCd = PowerData.DEVOUR_CD_TICKS;
						d.whipCd = PowerData.ABILITY_CD_TICKS;
						SymbioteLimbEntity.spawn(sl, sp, VAR_TOXIN, SymbioteLimbEntity.KIND_DEVOUR_MAW,
								prey.getEyePosition(), prey, 22, 1.28f);
						sl.playSound(null, prey.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 2.0f, 0.42f);
						return;
					}
					d.weaponMode = (d.weaponMode + 1) % 3;
					d.whipCd = 10;
					String modeName = switch (d.weaponMode) {
						case 1 -> "Копьё";
						case 2 -> "Молот (52 DMG)";
						default -> "Меч";
					};
					sl.playSound(null, sp.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.85f, 1.35f);
					sp.sendOverlayMessage(Component.literal("§c[ТОКСИН] §eФорма оружия: §f" + modeName));
					return;
				}
				LivingEntity tgt = forcedTarget != null ? forcedTarget : findTargetInCone(sl, sp, eye, look, 12.0, 0.55);
				int usedMode = d.weaponMode;
				d.weaponMode = (d.weaponMode + 1) % 3;
				SymbioteBrain.castToxinWeaponStrike(sl, sp, tgt, look, usedMode);
				d.whipCd = PowerData.ABILITY_CD_TICKS;
			}
			case VAR_SCREAM -> {
				// SCREAM: golden hair-whip snare at up to 16 blks (Slowness V + pull + 18 dmg)!
				LivingEntity tgt = forcedTarget != null ? forcedTarget : findTargetInCone(sl, sp, eye, look, 16.0, 0.65);
				d.whipCd = PowerData.ABILITY_CD_TICKS;
				SymbioteBrain.castScreamHairSnare(sl, sp, tgt, look, alt);
			}
			case VAR_RIOT -> {
				// RIOT: heavy hammer fist slam (46 dmg) & iron-grey armor shield cocoon!
				if (alt) {
					d.whipCd = PowerData.ABILITY_CD_TICKS;
					sp.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 80, 1, false, false, false));
					sp.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 100, 1, false, false, false));
					SymbioteLimbEntity.spawn(sl, sp, VAR_RIOT, SymbioteLimbEntity.KIND_ARMOR_COCOON,
							sp.position().add(0.0, 1.0, 0.0), null, 60, 1.18f);
					sl.playSound(null, sp.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 1.35f, 0.75f);
					return;
				}
				d.whipCd = PowerData.ABILITY_CD_TICKS;
				LivingEntity tgt = forcedTarget != null ? forcedTarget : findTargetInCone(sl, sp, eye, look, 7.0, 0.45);
				Vec3 slamPt = tgt != null ? tgt.position() : sp.position().add(look.scale(3.4));
				SymbioteBrain.castRiotHammerSlam(sl, sp, slamPt, tgt, 1.32f);
			}
			case VAR_PHAGE -> {
				// PHAGE: serrated saw-claw flurry (3 visual slashes, 50% armor pierce!)
				d.whipCd = PowerData.ABILITY_CD_TICKS;
				SymbioteBrain.castPhageSawFlurry(sl, sp, look, alt);
			}
			case VAR_SCORN -> {
				// SCORN: hijacks nearby AutoTurret/TurretDrone (24 blks) + cyber-lightning!
				d.whipCd = PowerData.ABILITY_CD_TICKS;
				SymbioteBrain.castScornCyberShock(sl, sp, look, alt);
			}
			case VAR_HYBRID -> {
				// HYBRID (4-in-1): acid mortar + carnage axes + 7-blk Lasher pull; Shift+X -> heavy Riot cocoon!
				if (alt) {
					d.whipCd = PowerData.ABILITY_CD_TICKS;
					sp.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 80, 1, false, false, false));
					SymbioteLimbEntity.spawn(sl, sp, VAR_HYBRID, SymbioteLimbEntity.KIND_ARMOR_COCOON,
							sp.position().add(0.0, 1.0, 0.0), null, 60, 1.18f);
					sl.playSound(null, sp.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 1.25f, 0.85f);
					return;
				}
				d.whipCd = PowerData.ABILITY_CD_TICKS;
				LivingEntity tgt = forcedTarget != null ? forcedTarget : findTargetInCone(sl, sp, eye, look, 18.0, 0.55);
				SymbioteBrain.castHybridFourInOne(sl, sp, tgt, look);
			}
			default -> {
				// BLACK (VENOM):
				// - X / RMB: if holding victim -> Devour combo; crouch looking down -> Obsidian wall; else Giant 3D CRUSH Hand!
				// - Shift+X / Shift+RMB: crouch looking down -> 3D Armor Cocoon; target -> SPIN_THROW; aimed wall -> GRAPPLE_TENDRIL!
				if (!aiCaster && sp.isCrouching() && sp.getXRot() > 50.0f) {
					if (alt) {
						d.whipCd = PowerData.ABILITY_CD_TICKS;
						SymbioteLimbEntity.spawn(sl, sp, VAR_BLACK, SymbioteLimbEntity.KIND_ARMOR_COCOON,
								sp.position().add(0.0, 1.0, 0.0), null, 56, 1.12f);
						sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.6f, 0.45f);
					} else {
						d.whipCd = PowerData.ABILITY_CD_TICKS;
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
						d.whipCd = PowerData.ABILITY_CD_TICKS;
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
					d.whipCd = hand.isDry() ? 60 : PowerData.ABILITY_CD_TICKS;
				}
			}
		}
	}

	/** Real 3D Web-Swing (solid blocks ONLY — never sky!) OR Shift+RMB Hard Wall/Floor Web-Pin (6.0s)! Returns true if a web actually attached. */
	public static boolean triggerWebShoot(ServerLevel sl, ServerPlayer sp, boolean organic) {
		if (GameModeManager.isHub(sl)) return false;
		boolean arcadeSym = GameModeManager.isArcade(sl) && SIEGE_TEMP.containsKey(sp.getUUID());
		if (organic && !GameModeManager.isFullMode(sl) && !arcadeSym) return false;
		PowerData d = getActiveData(sl, sp.getUUID());
		boolean venomFreeWeb = d.symbiote == VAR_BLACK && d.suitActive;
		if (organic && d.spider < 2 && !venomFreeWeb) return false;
		if (d.webCd > 0) return false;

		int webColor = (organic && d.spider < 2 && venomFreeWeb) ? 0xFFE6EEF8 : (organic ? 0xFFFFF2BC : 0xFFFFFFFF);
		if (sp.isCrouching()) {
			if (com.smarthorde.entity.WebLineEntity.firePin(sl, sp, webColor)) {
				d.webCd = 20; // 1.0s cooldown
				return true;
			}
			// Fallback if crouched looking at a wall with no enemy: shoot swing!
		}
		boolean fired = com.smarthorde.entity.WebLineEntity.fireSwing(sl, sp, webColor);
		d.webCd = 20; // 1.0s cooldown
		return fired;
	}

	private static void drawWebLine(ServerLevel sl, Vec3 a, Vec3 b, int color, boolean organic) {
		DustParticleOptions web = new DustParticleOptions(color, organic ? 1.15f : 0.95f);
		int steps = (int) Math.min(48, Math.max(8, a.distanceTo(b) * 1.8));
		for (int i = 1; i <= steps; i++) {
			Vec3 pt = a.lerp(b, i / (double) steps);
			sl.sendParticles(web, pt.x, pt.y, pt.z, 1, 0.02, 0.02, 0.02, 0.0);
		}
	}
}
