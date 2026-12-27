package com.smarthorde.system;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.smarthorde.entity.AutoTurretEntity;
import com.smarthorde.entity.SymbioteEntity;
import com.smarthorde.entity.TurretDroneEntity;
import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Symbiote Hive Ecosystem Manager:
 * - Persists world hive progression (totalSplits, totalKills, hiveStage 0..4, knullAwakened) in smarthorde_hive.json.
 * - Maps variants 0..10 to colored spore items (Anti-Venom 2 uses FEAST_SERUM).
 * - Drops glowing colored spores (+ Carnage BLOOD_SPORE bonus), hatches ground spores into live free Symbiotes (~30s).
 * - Fuses live Riot (7) + Lasher (3) + Phage (8) + Agony (4) within 9 blocks into HYBRID (10)!
 * - Provides Scorn (9) tech-hijack helper against AutoTurretEntity & TurretDroneEntity.
 */
public final class SymbioteHiveManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String FILE = "smarthorde_hive.json";
	private static final int SPORE_HATCH_TICKS = 3600; // 3 real minutes on ground before hatching
	private static final int MAX_WILD_SYMBIOTES_NEARBY = 4; // cap per 64-blk radius so world never floods!
	private static final int TECH_DISABLE_TICKS = 200;
	private static final double HYBRID_FUSION_RANGE_SQ = 9.0 * 9.0;

	private static final DustParticleOptions SCORN_PURPLE = new DustParticleOptions(0xFF7B2CFF, 1.45f);
	private static final DustParticleOptions SCORN_CYAN = new DustParticleOptions(0xFF28F0FF, 1.35f);

	private static final class HiveState {
		int totalSplits = 0;
		int totalKills = 0;
		long activeTicks = 0L; // increments ONLY while players are online!
		int hiveStage = 0;
		boolean knullAwakened = false;
	}

	private record DisabledTech(long expireTick, int origMode, float origYaw) {}

	private static final Map<String, HiveState> WORLDS = new HashMap<>();
	private static HiveState ACTIVE_STATE = new HiveState();

	private static final Map<UUID, Integer> SPORE_AGES = new HashMap<>();
	private static final Map<UUID, DisabledTech> DISABLED_TECH = new HashMap<>();
	private static long lastTickGameTime = Long.MIN_VALUE;
	private static String lastTickDim = "";
	private static long lastSave = 0L;

	private SymbioteHiveManager() {
	}

	public static void clear() {
		WORLDS.clear();
		ACTIVE_STATE = new HiveState();
		SPORE_AGES.clear();
		DISABLED_TECH.clear();
		lastTickGameTime = Long.MIN_VALUE;
		lastTickDim = "";
		lastSave = 0L;
	}

	private static String worldKey(ServerLevel sl) {
		return sl.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().toString();
	}

	private static Path statePath(ServerLevel sl) {
		return sl.getServer().getWorldPath(LevelResource.DATA).resolve(FILE);
	}

	private static HiveState getState(ServerLevel sl) {
		HiveState st = WORLDS.computeIfAbsent(worldKey(sl), k -> {
			Path p = statePath(sl);
			if (Files.exists(p)) {
				try {
					HiveState loaded = GSON.fromJson(Files.readString(p), HiveState.class);
					if (loaded != null) {
						loaded.hiveStage = Math.max(0, Math.min(4, loaded.hiveStage));
						return loaded;
					}
				} catch (Exception ignored) {
				}
			}
			return new HiveState();
		});
		ACTIVE_STATE = st;
		return st;
	}

	private static void save(ServerLevel sl) {
		try {
			Files.createDirectories(statePath(sl).getParent());
			Files.writeString(statePath(sl), GSON.toJson(getState(sl)));
		} catch (IOException ignored) {
		}
	}

	public static int getHiveStage() {
		return ACTIVE_STATE.hiveStage;
	}

	public static int getHiveStage(ServerLevel sl) {
		return getState(sl).hiveStage;
	}

	public static void setHiveStage(ServerLevel sl, int stage) {
		HiveState st = getState(sl);
		int clamped = Math.max(0, Math.min(4, stage));
		int prev = st.hiveStage;
		st.hiveStage = clamped;
		if (clamped >= 4) st.knullAwakened = true;
		save(sl);
		if (clamped > prev) {
			announceStageAdvance(sl, clamped);
		}
	}

	public static int getTotalSplits() {
		return ACTIVE_STATE.totalSplits;
	}

	public static int getTotalSplits(ServerLevel sl) {
		return getState(sl).totalSplits;
	}

	public static int getTotalKills(ServerLevel sl) {
		return getState(sl).totalKills;
	}

	public static boolean isKnullAwakened(ServerLevel sl) {
		return getState(sl).knullAwakened;
	}

	public static void setKnullAwakened(ServerLevel sl, boolean awakened) {
		HiveState st = getState(sl);
		st.knullAwakened = awakened;
		if (awakened && st.hiveStage < 4) {
			st.hiveStage = 4;
			announceStageAdvance(sl, 4);
		}
		save(sl);
	}

	public static void recordKill(ServerLevel sl) {
		HiveState st = getState(sl);
		st.totalKills++;
		checkStageAdvance(sl, st);
	}

	public static Item getSporeItem(int variant) {
		return switch (SymbioteSpecies.clamp(variant)) {
			case SymbioteSpecies.VAR_RED -> ModItems.SPORE_RED;
			case SymbioteSpecies.VAR_WHITE -> ModItems.FEAST_SERUM;
			case SymbioteSpecies.VAR_GREEN -> ModItems.SPORE_GREEN;
			case SymbioteSpecies.VAR_PURPLE -> ModItems.SPORE_PURPLE;
			case SymbioteSpecies.VAR_TOXIN -> ModItems.SPORE_TOXIN;
			case SymbioteSpecies.VAR_SCREAM -> ModItems.SPORE_SCREAM;
			case SymbioteSpecies.VAR_RIOT -> ModItems.SPORE_RIOT;
			case SymbioteSpecies.VAR_PHAGE -> ModItems.SPORE_PHAGE;
			case SymbioteSpecies.VAR_SCORN -> ModItems.SPORE_SCORN;
			case SymbioteSpecies.VAR_HYBRID -> ModItems.SPORE_HYBRID;
			default -> ModItems.SPORE_BLACK;
		};
	}

	private static int hatchableVariantOf(Item item) {
		if (item == ModItems.SPORE_BLACK) return SymbioteSpecies.VAR_BLACK;
		if (item == ModItems.SPORE_RED || item == ModItems.BLOOD_SPORE) return SymbioteSpecies.VAR_RED;
		if (item == ModItems.SPORE_GREEN) return SymbioteSpecies.VAR_GREEN;
		if (item == ModItems.SPORE_PURPLE) return SymbioteSpecies.VAR_PURPLE;
		if (item == ModItems.SPORE_TOXIN) return SymbioteSpecies.VAR_TOXIN;
		if (item == ModItems.SPORE_SCREAM) return SymbioteSpecies.VAR_SCREAM;
		if (item == ModItems.SPORE_RIOT) return SymbioteSpecies.VAR_RIOT;
		if (item == ModItems.SPORE_PHAGE) return SymbioteSpecies.VAR_PHAGE;
		if (item == ModItems.SPORE_SCORN) return SymbioteSpecies.VAR_SCORN;
		if (item == ModItems.SPORE_HYBRID) return SymbioteSpecies.VAR_HYBRID;
		return -1;
	}

	public static void spawnBloodSpore(ServerLevel sl, Vec3 pos) {
		var rng = sl.getRandom();
		ItemEntity blood = new ItemEntity(sl, pos.x, pos.y + 0.4, pos.z, new ItemStack(ModItems.BLOOD_SPORE, 1));
		blood.setGlowingTag(true);
		blood.setPickUpDelay(22);
		blood.setDeltaMovement((rng.nextDouble() - 0.5) * 0.26, 0.30 + rng.nextDouble() * 0.12, (rng.nextDouble() - 0.5) * 0.26);
		blood.addTag("smarthorde_spore");
		sl.addFreshEntity(blood);
	}

	public static void spawnSporeDrop(ServerLevel sl, Vec3 pos, int variant, boolean fromSplit) {
		int v = SymbioteSpecies.clamp(variant);
		var rng = sl.getRandom();
		ItemEntity drop = new ItemEntity(sl, pos.x, pos.y + 0.35, pos.z, new ItemStack(getSporeItem(v), 1));
		drop.setGlowingTag(true);
		drop.setPickUpDelay(fromSplit ? 30 : 20);
		drop.setDeltaMovement((rng.nextDouble() - 0.5) * 0.24, 0.28 + rng.nextDouble() * 0.14, (rng.nextDouble() - 0.5) * 0.24);
		drop.addTag("smarthorde_spore");
		sl.addFreshEntity(drop);

		if (fromSplit && v == SymbioteSpecies.VAR_RED && rng.nextFloat() < 0.25f) {
			spawnBloodSpore(sl, pos);
		}

		sl.sendParticles(new DustParticleOptions(SymbioteSpecies.colorHex(v), 1.5f),
				pos.x, pos.y + 0.5, pos.z, fromSplit ? 18 : 10, 0.35, 0.35, 0.35, 0.08);
		if (fromSplit) {
			sl.playSound(null, BlockPos.containing(pos), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.5f, 0.62f);
			HiveState st = getState(sl);
			st.totalSplits++;
			checkStageAdvance(sl, st);
			save(sl);
		}
	}

	private static void checkStageAdvance(ServerLevel sl, HiveState st) {
		if (st.knullAwakened) {
			if (st.hiveStage < 4) {
				st.hiveStage = 4;
				save(sl);
			}
			return;
		}
		if (st.hiveStage >= 3) return; // Stage 4 is ONLY unlocked by Grendel/Knull or /smarthorde hivestage 4!
		int activity = st.totalSplits + st.totalKills;
		long days = st.activeTicks / 24000L; // real online in-game days!
		int targetStage = 0;
		if (days >= 16 && activity >= 400) targetStage = 3;
		else if (days >= 8 && activity >= 160) targetStage = 2;
		else if (days >= 3 && activity >= 50) targetStage = 1;
		// Silent progression — no unprompted chat/thunder spam!
		if (targetStage > st.hiveStage) {
			st.hiveStage = targetStage;
			save(sl);
		}
	}

	private static void announceStageAdvance(ServerLevel sl, int stage) {
		String msg = switch (stage) {
			case 1 -> "§8[Улей] §7Симбиотическая активность пробуждается §8(стадия 1/4)";
			case 2 -> "§5[Улей] §dЗаражение набирает силу — споры мутируют §8(стадия 2/4)";
			case 3 -> "§4[Улей] §cКритический порог биомассы — редкий Токсин пробуждён §8(стадия 3/4)";
			case 4 -> "§4§l[УЛЕЙ — НАЛЛ] §cТьма сгущается. Король симбиотов пробудился! §8(стадия 4/4)";
			default -> "";
		};
		if (msg.isEmpty()) return;
		for (ServerPlayer sp : sl.players()) {
			sp.sendSystemMessage(Component.literal(msg));
			float pitch = Math.max(0.45f, 0.95f - stage * 0.12f);
			sl.playSound(null, sp.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.AMBIENT, 0.55f + stage * 0.18f, pitch);
		}
	}

	public static void tick(ServerLevel sl) {
		long gt = sl.getGameTime();
		String dim = sl.dimension().identifier().toString();
		if (gt == lastTickGameTime && dim.equals(lastTickDim)) {
			return;
		}
		lastTickGameTime = gt;
		lastTickDim = dim;

		HiveState st = getState(sl);
		if (sl.players().isEmpty()) return; // NEVER progress hive or hatch spores on an empty server!

		st.activeTicks++;
		if (gt % 200 == 0) {
			checkStageAdvance(sl, st);
		}

		tickDisabledTech(sl, gt);

		if (gt % 20 == 0) {
			tickSporeHatching(sl, gt);
		}

		if (gt % 100 == 0) {
			tickHybridFusion(sl);
		}

		if (gt - lastSave >= 400) {
			lastSave = gt;
			save(sl);
		}
	}

	private static boolean isValidHatchSurface(BlockState state) {
		return state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT) || state.is(Blocks.COARSE_DIRT)
				|| state.is(Blocks.PODZOL) || state.is(Blocks.MYCELIUM) || state.is(Blocks.SAND)
				|| state.is(Blocks.RED_SAND) || state.is(Blocks.SCULK) || state.is(Blocks.MUD)
				|| state.is(Blocks.STONE) || state.is(Blocks.DEEPSLATE) || state.is(Blocks.COBBLESTONE)
				|| state.is(Blocks.MOSS_BLOCK);
	}

	private static void tickSporeHatching(ServerLevel sl, long gt) {
		Set<UUID> seen = new HashSet<>();
		for (ServerPlayer sp : sl.players()) {
			AABB box = sp.getBoundingBox().inflate(48.0, 24.0, 48.0);
			for (ItemEntity item : sl.getEntitiesOfClass(ItemEntity.class, box, e -> e.isAlive() && !e.getItem().isEmpty())) {
				if (!seen.add(item.getUUID())) continue;
				int variant = hatchableVariantOf(item.getItem().getItem());
				if (variant < 0) continue;
				if (!item.onGround()) continue;
				BlockPos below = item.blockPosition().below();
				if (!sl.isLoaded(below)) continue;
				BlockState ground = sl.getBlockState(below);
				if (!isValidHatchSurface(ground) && !isValidHatchSurface(sl.getBlockState(item.blockPosition()))) {
					continue;
				}
				int age = SPORE_AGES.getOrDefault(item.getUUID(), 0) + 20;
				if (age % 40 == 0 && age < SPORE_HATCH_TICKS) {
					sl.sendParticles(new DustParticleOptions(SymbioteSpecies.colorHex(variant), 1.0f),
							item.getX(), item.getY() + 0.25, item.getZ(), 2, 0.14, 0.12, 0.14, 0.02);
				}
				if (age >= SPORE_HATCH_TICKS) {
					int nearbyWild = sl.getEntitiesOfClass(SymbioteEntity.class, AABB.ofSize(item.position(), 128.0, 64.0, 128.0), Entity::isAlive).size();
					if (nearbyWild >= MAX_WILD_SYMBIOTES_NEARBY) {
						SPORE_AGES.put(item.getUUID(), SPORE_HATCH_TICKS - 400);
						continue;
					}
					SPORE_AGES.remove(item.getUUID());
					Vec3 pos = item.position();
					item.discard();
					SymbioteEntity baby = ModEntities.SYMBIOTE.create(sl, EntitySpawnReason.CONVERSION);
					if (baby != null) {
						baby.setVariant(variant);
						baby.setPos(pos.x, pos.y + 0.15, pos.z);
						baby.setDeltaMovement(0.0, 0.24, 0.0);
						sl.addFreshEntity(baby);
						sl.playSound(null, BlockPos.containing(pos), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.4f, 1.15f);
						sl.playSound(null, BlockPos.containing(pos), SoundEvents.SCULK_CATALYST_BLOOM, SoundSource.HOSTILE, 0.9f, 1.25f);
						sl.sendParticles(ParticleTypes.ITEM_SLIME, pos.x, pos.y + 0.35, pos.z, 12, 0.25, 0.25, 0.25, 0.08);
						sl.sendParticles(new DustParticleOptions(SymbioteSpecies.colorHex(variant), 1.6f),
								pos.x, pos.y + 0.35, pos.z, 18, 0.35, 0.35, 0.35, 0.08);
					}
				} else {
					SPORE_AGES.put(item.getUUID(), age);
				}
			}
		}

		// Periodically prune stale UUIDs
		if (gt % 200 == 0 && SPORE_AGES.size() > 64) {
			SPORE_AGES.keySet().removeIf(id -> {
				Entity e = sl.getEntity(id);
				return e == null || !e.isAlive();
			});
		}
	}

	private static void tickHybridFusion(ServerLevel sl) {
		Set<UUID> seen = new HashSet<>();
		List<LivingEntity> riots = new ArrayList<>();
		List<LivingEntity> lashers = new ArrayList<>();
		List<LivingEntity> phages = new ArrayList<>();
		List<LivingEntity> agonies = new ArrayList<>();

		for (ServerPlayer sp : sl.players()) {
			AABB box = sp.getBoundingBox().inflate(56.0, 28.0, 56.0);
			for (LivingEntity le : sl.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
				if (le instanceof Player) continue;
				int v;
				if (le instanceof SymbioteEntity sym) {
					v = sym.getVariant();
				} else if (le instanceof Mob mob) {
					v = SymbioteHostManager.getHostVariant(mob);
				} else {
					continue;
				}
				if (v != SymbioteSpecies.VAR_RIOT && v != SymbioteSpecies.VAR_GREEN
						&& v != SymbioteSpecies.VAR_PHAGE && v != SymbioteSpecies.VAR_PURPLE) {
					continue;
				}
				if (!seen.add(le.getUUID())) continue;
				switch (v) {
					case SymbioteSpecies.VAR_RIOT -> riots.add(le);
					case SymbioteSpecies.VAR_GREEN -> lashers.add(le);
					case SymbioteSpecies.VAR_PHAGE -> phages.add(le);
					case SymbioteSpecies.VAR_PURPLE -> agonies.add(le);
					default -> {}
				}
			}
		}

		if (riots.isEmpty() || lashers.isEmpty() || phages.isEmpty() || agonies.isEmpty()) return;

		for (LivingEntity r : riots) {
			LivingEntity l = findWithin(r, lashers);
			if (l == null) continue;
			LivingEntity p = findWithin(r, phages);
			if (p == null) continue;
			LivingEntity a = findWithin(r, agonies);
			if (a == null) continue;

			Vec3 center = r.position().add(l.position()).add(p.position()).add(a.position()).scale(0.25);
			consumeForFusion(sl, r);
			consumeForFusion(sl, l);
			consumeForFusion(sl, p);
			consumeForFusion(sl, a);

			SymbioteEntity hybrid = ModEntities.SYMBIOTE.create(sl, EntitySpawnReason.CONVERSION);
			if (hybrid != null) {
				hybrid.setVariant(SymbioteSpecies.VAR_HYBRID);
				hybrid.setPos(center.x, center.y + 0.35, center.z);
				sl.addFreshEntity(hybrid);
			}

			BlockPos bp = BlockPos.containing(center);
			sl.sendParticles(new DustParticleOptions(SymbioteSpecies.colorHex(SymbioteSpecies.VAR_HYBRID), 2.4f),
					center.x, center.y + 1.0, center.z, 64, 1.4, 1.1, 1.4, 0.22);
			sl.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y + 1.0, center.z, 4, 0.8, 0.6, 0.8, 0.0);
			sl.playSound(null, bp, SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 2.0f, 0.72f);
			sl.playSound(null, bp, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.4f, 0.88f);
			for (ServerPlayer sp : sl.players()) {
				if (sp.distanceToSqr(center) <= 64.0 * 64.0) {
					sp.sendSystemMessage(Component.literal("§4§l[СЛИЯНИЕ 4-в-1] §cБунт + Лэшер + Фэйдж + Агония слились в §4Гибрида§c!"));
				}
			}
			return;
		}
	}

	private static LivingEntity findWithin(LivingEntity anchor, List<LivingEntity> candidates) {
		for (LivingEntity c : candidates) {
			if (c != anchor && c.isAlive() && c.distanceToSqr(anchor) <= HYBRID_FUSION_RANGE_SQ) {
				return c;
			}
		}
		return null;
	}

	private static void consumeForFusion(ServerLevel sl, LivingEntity e) {
		if (SymbioteHostManager.getHostVariant(e) >= 0) {
			SymbioteHostManager.broadcast(sl, e.getId(), -1);
		}
		sl.sendParticles(new DustParticleOptions(SymbioteSpecies.colorHex(SymbioteSpecies.VAR_HYBRID), 1.6f),
				e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ(), 18, 0.4, 0.4, 0.4, 0.12);
		e.discard();
	}

	private static void tickDisabledTech(ServerLevel sl, long gt) {
		if (DISABLED_TECH.isEmpty()) return;
		Iterator<Map.Entry<UUID, DisabledTech>> it = DISABLED_TECH.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, DisabledTech> entry = it.next();
			Entity e = sl.getEntity(entry.getKey());
			if (e == null || !e.isAlive()) {
				it.remove();
				continue;
			}
			DisabledTech dt = entry.getValue();
			if (gt >= dt.expireTick) {
				if (e instanceof TurretDroneEntity drone) {
					drone.setMode(dt.origMode);
				} else if (e instanceof AutoTurretEntity turret) {
					turret.setBaseYaw(dt.origYaw);
				}
				it.remove();
				continue;
			}
			if (e instanceof TurretDroneEntity drone) {
				drone.setMode(TurretDroneEntity.MODE_HOLD);
				drone.setDeltaMovement(Vec3.ZERO);
			} else if (e instanceof AutoTurretEntity turret && gt % 10 == 0) {
				turret.setBaseYaw(turret.getBaseYaw() + 45.0f);
			}
			if (gt % 12 == 0) {
				sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, e.getX(), e.getY() + 0.65, e.getZ(), 3, 0.25, 0.25, 0.25, 0.06);
			}
		}
	}

	/**
	 * Scorn (9) Cyber-Symbiote tech-hijack ability:
	 * Blasts purple-cyan lightning dust beams to nearby AutoTurretEntity & TurretDroneEntity.
	 * Friendly machines owned by caster are overclocked (+10 HP); enemy machines are disabled for 10s
	 * and emit an EMP shock harming nearby foes!
	 */
	public static int hijackNearbyTech(ServerLevel sl, LivingEntity caster, double radius) {
		int hijacked = 0;
		long expire = sl.getGameTime() + TECH_DISABLE_TICKS;
		Vec3 from = caster.getEyePosition();
		AABB area = caster.getBoundingBox().inflate(radius);

		for (Mob tech : sl.getEntitiesOfClass(Mob.class, area,
				m -> m.isAlive() && (m instanceof AutoTurretEntity || m instanceof TurretDroneEntity))) {
			if (tech.distanceTo(caster) > radius) continue;
			Vec3 to = tech.getBoundingBox().getCenter();
			drawLightningBeam(sl, from, to);

			UUID ownerId = (tech instanceof AutoTurretEntity t) ? t.getOwnerId() : ((TurretDroneEntity) tech).getOwnerId();
			boolean friendly = (caster instanceof Player && ownerId != null && ownerId.equals(caster.getUUID()));

			if (friendly) {
				tech.heal(10.0f);
				tech.addEffect(new MobEffectInstance(MobEffects.SPEED, 160, 0, false, false, false));
				sl.sendParticles(SCORN_CYAN, to.x, to.y, to.z, 10, 0.3, 0.3, 0.3, 0.06);
			} else {
				if (tech instanceof TurretDroneEntity drone) {
					DISABLED_TECH.putIfAbsent(drone.getUUID(), new DisabledTech(expire, drone.getMode(), drone.getYRot()));
					drone.setMode(TurretDroneEntity.MODE_HOLD);
					drone.setDeltaMovement(Vec3.ZERO);
					drone.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, TECH_DISABLE_TICKS, 5, false, false, false));
					drone.addEffect(new MobEffectInstance(MobEffects.GLOWING, TECH_DISABLE_TICKS, 0, false, false, false));
				} else if (tech instanceof AutoTurretEntity turret) {
					DISABLED_TECH.putIfAbsent(turret.getUUID(), new DisabledTech(expire, 0, turret.getBaseYaw()));
					turret.addEffect(new MobEffectInstance(MobEffects.GLOWING, TECH_DISABLE_TICKS, 0, false, false, false));
					turret.setBaseYaw(turret.getBaseYaw() + 180.0f);
				}
				tech.hurtServer(sl, sl.damageSources().lightningBolt(), 10.0f);
				sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, to.x, to.y, to.z, 16, 0.45, 0.45, 0.45, 0.14);

				for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, tech.getBoundingBox().inflate(4.5), LivingEntity::isAlive)) {
					if (foe == caster || foe == tech) continue;
					if (foe instanceof SymbioteEntity s && s.getVariant() == SymbioteSpecies.VAR_SCORN) continue;
					if (SymbioteHostManager.getHostVariant(foe) == SymbioteSpecies.VAR_SCORN) continue;
					if (caster instanceof Player && foe instanceof Player) continue;
					drawLightningBeam(sl, to, foe.getBoundingBox().getCenter());
					foe.hurtServer(sl, sl.damageSources().lightningBolt(), 8.0f);
				}
			}
			hijacked++;
		}

		if (hijacked > 0) {
			sl.playSound(null, caster.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 1.8f, 1.35f);
			sl.playSound(null, caster.blockPosition(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.HOSTILE, 1.2f, 1.45f);
		}
		return hijacked;
	}

	private static void drawLightningBeam(ServerLevel sl, Vec3 a, Vec3 b) {
		double dist = a.distanceTo(b);
		int steps = Math.max(6, Math.min(36, (int) (dist * 2.2)));
		for (int i = 0; i <= steps; i++) {
			double t = i / (double) steps;
			Vec3 pt = a.lerp(b, t);
			double jx = (sl.getRandom().nextDouble() - 0.5) * 0.22;
			double jy = (sl.getRandom().nextDouble() - 0.5) * 0.22;
			double jz = (sl.getRandom().nextDouble() - 0.5) * 0.22;
			sl.sendParticles((i & 1) == 0 ? SCORN_PURPLE : SCORN_CYAN, pt.x + jx, pt.y + jy, pt.z + jz, 1, 0.01, 0.01, 0.01, 0.0);
			if (i % 4 == 0) {
				sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, pt.x, pt.y, pt.z, 1, 0.04, 0.04, 0.04, 0.02);
			}
		}
	}
}
