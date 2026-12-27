package com.smarthorde.system;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.smarthorde.SmartHordeMod;
import com.smarthorde.network.PlayerPowersSyncPayload;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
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
 * Persistent Player Powers Manager (Симбиоты + Силы Красного и Органического Паука):
 * - Symbiote Bonding (0=Black Venom, 1=Red Carnage, 2=White Anti-Venom, 3=Green Toxin, 4=Purple Phantom)
 * - Spider Powers (1=Red Radioactive Spider, 2=0.1% Ultra-Rare Organic Web Spider!)
 * - FULL BLACKOUT BERSERK: when bonded to non-White Symbiote and HP <= 25%, blinds player for 6.5s
 *   and forcibly hijacks movement/attacks against the nearest living target (even friends/villagers!)
 *   with vampiric healing!
 * - Reusable Web-Swing / Web-Snare shooting for both craftable Web Shooters and Organic Spider power!
 */
public final class SymbiotePlayerManager {
	public static final int VAR_NONE = -1;
	public static final int VAR_BLACK = 0;
	public static final int VAR_RED = 1;
	public static final int VAR_WHITE = 2;
	public static final int VAR_GREEN = 3;
	public static final int VAR_PURPLE = 4;

	private static final Identifier HP_MOD_ID = SmartHordeMod.id("symbiote_max_hp");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String FILE = "smarthorde_powers.json";
	private static final Type MAP_TYPE = new TypeToken<Map<String, PowerData>>() {}.getType();

	private static final class PowerData {
		int symbiote = -1;
		int spider = 0;
		transient int berserkTicks = 0;
		transient int berserkCd = 0;
		transient int whipCd = 0;
		transient int webCd = 0;
		transient int senseCd = 0;
	}

	private static final Map<String, Map<String, PowerData>> WORLDS = new HashMap<>();
	private static long lastSave = 0L;

	private SymbiotePlayerManager() {
	}

	public static void clear() {
		WORLDS.clear();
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
			case VAR_GREEN -> "Зелёный (Яд)";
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
		d.berserkTicks = 0;
		applyMaxHp(sp, variant >= 0);
		save(sl);
		syncToAll(sl, sp, d);
		sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.8f, 0.55f);
		sl.playSound(null, sp.blockPosition(), ModSounds.MIMIC_LUNGE, SoundSource.PLAYERS, 1.1f, variant == VAR_WHITE ? 1.25f : 0.72f);
		DustParticleOptions dust = new DustParticleOptions(variantColorHex(variant), 1.6f);
		sl.sendParticles(dust, sp.getX(), sp.getY() + 1.0, sp.getZ(), 28, 0.5, 0.7, 0.5, 0.12);
		sp.sendOverlayMessage(Component.literal("§d§l[СИМБИОТ] §fСлияние: §e" + variantName(variant) + " §7(X — хлысты!)"));
	}

	public static void removeSymbiote(ServerLevel sl, ServerPlayer sp, boolean notify) {
		PowerData d = getData(sl, sp.getUUID());
		if (d.symbiote < 0) return;
		d.symbiote = -1;
		d.berserkTicks = 0;
		applyMaxHp(sp, false);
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
		if (tier >= 2) {
			sp.sendOverlayMessage(Component.literal("§6§l[ОРГАНИЧЕСКИЙ ПАУК 0.1%] §fБесконечная органическая паутина открыта! §e(Z — паутина!)"));
		} else {
			sp.sendOverlayMessage(Component.literal("§c§l[КРАСНЫЙ ПАУК] §fПаучье чутьё, бег по стенам и иммунитет к падению!"));
		}
	}

	public static void clearAll(ServerLevel sl, ServerPlayer sp) {
		PowerData d = getData(sl, sp.getUUID());
		d.symbiote = -1;
		d.spider = 0;
		d.berserkTicks = 0;
		applyMaxHp(sp, false);
		save(sl);
		syncToAll(sl, sp, d);
		sp.sendOverlayMessage(Component.literal("§7Все способности симбиота и паука сброшены."));
	}

	private static void applyMaxHp(ServerPlayer sp, boolean active) {
		var attr = sp.getAttribute(Attributes.MAX_HEALTH);
		if (attr == null) return;
		attr.removeModifier(HP_MOD_ID);
		if (active) {
			attr.addPermanentModifier(new AttributeModifier(HP_MOD_ID, 40.0, AttributeModifier.Operation.ADD_VALUE));
		} else if (sp.getHealth() > sp.getMaxHealth()) {
			sp.setHealth(sp.getMaxHealth());
		}
	}

	public static void syncToAll(ServerLevel sl, ServerPlayer subject, PowerData d) {
		PlayerPowersSyncPayload pkt = new PlayerPowersSyncPayload(subject.getId(), d.symbiote, d.spider, d.berserkTicks > 0);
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
		for (ServerPlayer sp : sl.players()) {
			if (!sp.isAlive()) continue;
			PowerData d = getData(sl, sp.getUUID());
			if (d.berserkCd > 0) d.berserkCd--;
			if (d.whipCd > 0) d.whipCd--;
			if (d.webCd > 0) d.webCd--;
			if (d.senseCd > 0) d.senseCd--;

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
				// Wall-climbing when pressed against a solid wall!
				if (sp.horizontalCollision && sp.getDeltaMovement().y < 0.25 && !sp.onGround()) {
					sp.setDeltaMovement(sp.getDeltaMovement().x, 0.28, sp.getDeltaMovement().z);
					sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), sp.getDeltaMovement()));
				}
				// Spider-Sense: highlight enemy sneaking up behind you!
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
					sp.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 45, d.symbiote == VAR_WHITE ? 1 : 0, false, false, false));
					sp.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 45, 1, false, false, false));
					applyMaxHp(sp, true);
				}
				if (sp.horizontalCollision && sp.getDeltaMovement().y < 0.28 && !sp.onGround()) {
					sp.setDeltaMovement(sp.getDeltaMovement().x, 0.32, sp.getDeltaMovement().z);
					sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), sp.getDeltaMovement()));
				}

				// FULL BLACKOUT BERSERK MODE (non-White Symbiotes when HP <= 25%!)
				if (d.symbiote != VAR_WHITE && !sp.isCreative() && !sp.isSpectator()) {
					if (d.berserkTicks <= 0 && d.berserkCd <= 0 && sp.getHealth() <= sp.getMaxHealth() * 0.25f) {
						d.berserkTicks = 130; // 6.5s full blackout takeover!
						d.berserkCd = 900;    // 45s cooldown
						sp.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 130, 0, false, false, false));
						sp.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 130, 0, false, false, false));
						sl.playSound(null, sp.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 2.5f, 0.85f);
						sl.playSound(null, sp.blockPosition(), ModSounds.MIMIC_LUNGE, SoundSource.HOSTILE, 2.0f, 0.65f);
						syncToAll(sl, sp, d);
					}
					if (d.berserkTicks > 0) {
						d.berserkTicks--;
						runBerserkTick(sl, sp, d);
						if (d.berserkTicks == 0 || sp.getHealth() > sp.getMaxHealth() * 0.70f) {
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

	private static void runBerserkTick(ServerLevel sl, ServerPlayer sp, PowerData d) {
		// Find ANY nearest living creature (hostiles, animals, villagers, even other players/friends!)
		LivingEntity target = null;
		double bestSq = 24.0 * 24.0;
		for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(24.0), LivingEntity::isAlive)) {
			if (le == sp) continue;
			if (le instanceof Player p && (p.isCreative() || p.isSpectator())) continue;
			double distSq = le.distanceToSqr(sp);
			if (distSq < bestSq) {
				bestSq = distSq;
				target = le;
			}
		}
		DustParticleOptions dust = new DustParticleOptions(variantColorHex(d.symbiote), 1.5f);
		if (d.berserkTicks % 4 == 0) {
			sl.sendParticles(dust, sp.getX(), sp.getY() + 1.0, sp.getZ(), 6, 0.4, 0.5, 0.4, 0.08);
		}
		if (target != null) {
			Vec3 to = target.position().subtract(sp.position());
			double horiz = Math.max(0.1, Math.hypot(to.x, to.z));
			if (horiz > 2.2) {
				sp.setDeltaMovement(to.x / horiz * 0.62, sp.onGround() && to.y > 0.5 ? 0.42 : sp.getDeltaMovement().y, to.z / horiz * 0.62);
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), sp.getDeltaMovement()));
			}
			if (bestSq <= 4.2 * 4.2 && d.berserkTicks % 12 == 0) {
				target.hurtServer(sl, sl.damageSources().playerAttack(sp), 14.0f);
				if (!target.isAlive()) {
					com.smarthorde.entity.SymbioteEntity.GLOBAL_INFECTION_KILLS++;
				}
				sp.heal(6.0f); // Vampiric symbiote frenzy heal!
				sl.playSound(null, target.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.5f, 0.5f);
				sl.sendParticles(dust, target.getX(), target.getY() + 1.0, target.getZ(), 14, 0.4, 0.4, 0.4, 0.14);
			}
		}
	}

	/** Active Symbiote Whip Strike (bound to X key)! */
	public static void triggerSymbioteWhip(ServerLevel sl, ServerPlayer sp) {
		PowerData d = getData(sl, sp.getUUID());
		if (d.symbiote < 0 || d.whipCd > 0) return;
		d.whipCd = d.symbiote == VAR_RED ? 24 : 34;

		Vec3 eye = sp.getEyePosition();
		Vec3 look = sp.getLookAngle().normalize();
		DustParticleOptions dust = new DustParticleOptions(variantColorHex(d.symbiote), 1.8f);
		sl.playSound(null, sp.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.5f, 0.65f);
		sl.playSound(null, sp.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.2f, 0.7f);

		for (int i = 1; i <= 14; i++) {
			Vec3 pt = eye.add(look.scale(i * 0.7));
			sl.sendParticles(dust, pt.x, pt.y - 0.1, pt.z, 3, 0.18, 0.18, 0.18, 0.02);
		}
		// Purple Phantom dash!
		if (d.symbiote == VAR_PURPLE) {
			sp.setDeltaMovement(look.scale(1.35).add(0.0, 0.25, 0.0));
			sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), sp.getDeltaMovement()));
		}
		// Anti-Venom heal pulse!
		if (d.symbiote == VAR_WHITE) {
			sp.heal(6.0f);
		}

		AABB box = AABB.ofSize(eye.add(look.scale(5.0)), 6.0, 4.0, 6.0);
		for (LivingEntity hit : sl.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
			if (hit == sp) continue;
			Vec3 to = hit.position().add(0, 0.8, 0).subtract(eye).normalize();
			if (to.dot(look) < 0.45) continue;
			float dmg = d.symbiote == VAR_RED ? 20.0f : 15.0f;
			hit.hurtServer(sl, sl.damageSources().playerAttack(sp), dmg);
			if (d.symbiote == VAR_GREEN) {
				hit.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1));
			} else if (d.symbiote == VAR_BLACK) {
				// Pull victim closer with Venom tendril!
				Vec3 pull = sp.position().subtract(hit.position()).normalize().scale(0.95);
				hit.push(pull.x, 0.35, pull.z);
			}
			sl.sendParticles(dust, hit.getX(), hit.getY() + 1.0, hit.getZ(), 12, 0.3, 0.3, 0.3, 0.1);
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

		// Check if aiming at a mob when sneaking -> Web Wad snare/yank!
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
				target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 90, 5)); // pinned in silk!
				Vec3 pull = sp.position().subtract(target.position()).normalize().scale(1.1);
				target.push(pull.x, 0.38, pull.z);
				sl.playSound(null, sp.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 1.2f, 1.7f);
				return;
			}
		}

		// Elastic Web-Swing / Zip toward solid block (up to 52 blocks)!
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