package com.smarthorde.system;

import com.smarthorde.SmartHordeMod;
import com.smarthorde.config.ModConfig;
import com.smarthorde.entity.boss.GrendelEntity;
import com.smarthorde.registry.ModEntities;
import com.smarthorde.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.Endermite;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Overhauls the vanilla Ender Dragon fight (100% -> 35% HP) with 5 telegraphed End attacks
 * AND orchestrates the bulletproof, dimension-scoped Symbiote Meteor Strike possession
 * that transforms the Ender Dragon into the 3-phase Grendel boss.
 *
 * Fixes v2.6.0 critical bug: ACTIVE possession events were previously checked with
 * sl.getEntity(id) BEFORE checking dimension ownership, causing Overworld/Hub ticks to
 * immediately delete The End's event 0.001ms after startPossession() and freeze the dragon!
 */
public final class EnderDragonPossessionManager {
	public static final float POSSESSION_THRESHOLD = 0.35f;
	public static final double DRAGON_TARGET_MAX_HP = 320.0;

	private static final String TAG_POSSESSED = "smarthorde_possessed";
	private static final String TAG_BUFFED = "smarthorde_dragon_buffed";

	private static final DustParticleOptions CRIMSON_METEOR = new DustParticleOptions(0xFFC8141E, 4.0f);
	private static final DustParticleOptions VOID_METEOR = new DustParticleOptions(0xFF0A0A12, 4.0f);
	private static final DustParticleOptions END_RING = new DustParticleOptions(0xFFC82BFF, 2.5f);
	private static final DustParticleOptions END_BOLT = new DustParticleOptions(0xFF9E1EFF, 2.2f);
	private static final DustParticleOptions END_VOID = new DustParticleOptions(0xFF1A062A, 2.4f);

	private static final int IMPACT_TICK = 40;
	private static final int TAKEOVER_TICK = 50;

	private static final class PossessionEvent {
		final UUID dragonId;
		final ResourceKey<Level> dimension;
		final Vec3 anchorPos;
		final float anchorYaw;
		int tick = 0;

		PossessionEvent(UUID dragonId, ResourceKey<Level> dimension, Vec3 anchorPos, float anchorYaw) {
			this.dragonId = dragonId;
			this.dimension = dimension;
			this.anchorPos = anchorPos;
			this.anchorYaw = anchorYaw;
		}
	}

	private static final class PlasmaBolt {
		Vec3 pos;
		Vec3 vel;
		int life = 48;

		PlasmaBolt(Vec3 pos, Vec3 vel) {
			this.pos = pos;
			this.vel = vel;
		}
	}

	private static final class DragonCombatState {
		final ResourceKey<Level> dimension;
		// Short opening cooldowns so players experience custom attacks within 3-10 seconds!
		int meteorCd = 55;
		int meteorDelay = 0;
		final List<Vec3> pendingMeteors = new ArrayList<>();

		int volleyCd = 80;
		int volleyShotsLeft = 0;
		int volleyShotGap = 0;
		final List<PlasmaBolt> bolts = new ArrayList<>();

		int shockCd = 125;
		int shockCharge = 0;

		int pullCd = 155;
		int wrathCd = 195;
		boolean announced = false;

		DragonCombatState(ResourceKey<Level> dimension) {
			this.dimension = dimension;
		}
	}

	private static final Map<UUID, PossessionEvent> ACTIVE = new HashMap<>();
	private static final Map<UUID, DragonCombatState> COMBAT = new HashMap<>();
	private static final Set<UUID> POSSESSED_OR_DONE = new HashSet<>();

	private EnderDragonPossessionManager() {
	}

	public static void clear() {
		ACTIVE.clear();
		COMBAT.clear();
		POSSESSED_OR_DONE.clear();
	}

	/** Pure helper: returns true when a hit or current HP should trigger possession takeover. */
	public static boolean shouldTriggerPossession(float currentHp, float maxHp, float incomingDamage) {
		if (maxHp <= 0.0f) return false;
		float clampedIncoming = Math.max(0.0f, incomingDamage);
		return (currentHp - clampedIncoming) <= (maxHp * POSSESSION_THRESHOLD);
	}

	/** Pure helper: preserves current health percentage when boosting max HP mid-fight. */
	public static float computeScaledDragonHealth(float currentHp, float currentMax, float targetMax) {
		if (currentMax <= 0.0f || targetMax <= 0.0f) return targetMax;
		if (currentHp >= currentMax - 1.0f) return targetMax;
		float ratio = Math.max(0.05f, Math.min(1.0f, currentHp / currentMax));
		return Math.max(1.0f, ratio * targetMax);
	}

	/** Pure helper: checks whether a tracked event belongs to the ticking dimension. */
	public static boolean isEventOwnedByDimension(String eventDim, String tickingDim) {
		return eventDim != null && eventDim.equals(tickingDim);
	}

	/**
	 * Called from SmartHordeMod ALLOW_DAMAGE for EnderDragon in FULL mode.
	 * Returns true if the incoming damage MUST be cancelled (already possessed or triggering takeover).
	 */
	public static boolean interceptDragonDamage(ServerLevel sl, EnderDragon dragon, float incomingDamage) {
		if (!ModConfig.INSTANCE.enableSymbioteBosses || !GameModeManager.isFullMode(sl)) {
			return false;
		}
		UUID id = dragon.getUUID();
		if (ACTIVE.containsKey(id) || dragon.entityTags().contains(TAG_POSSESSED)) {
			return true;
		}
		if (POSSESSED_OR_DONE.contains(id)) {
			return false;
		}
		if (shouldTriggerPossession(dragon.getHealth(), dragon.getMaxHealth(), incomingDamage)) {
			float clampHp = Math.max(20.0f, dragon.getMaxHealth() * POSSESSION_THRESHOLD);
			dragon.setHealth(Math.min(dragon.getMaxHealth(), clampHp));
			startPossession(sl, dragon);
			return true;
		}
		return false;
	}

	/**
	 * Belt-and-suspenders hook called from ALLOW_DEATH so even lethal bursts/void-like damage
	 * cannot skip the Symbiote meteor possession.
	 */
	public static boolean interceptDragonDeath(ServerLevel sl, EnderDragon dragon) {
		if (!ModConfig.INSTANCE.enableSymbioteBosses || !GameModeManager.isFullMode(sl)) {
			return false;
		}
		UUID id = dragon.getUUID();
		if (POSSESSED_OR_DONE.contains(id)) {
			return false;
		}
		if (!ACTIVE.containsKey(id)) {
			dragon.setHealth(Math.max(20.0f, dragon.getMaxHealth() * POSSESSION_THRESHOLD));
			startPossession(sl, dragon);
		}
		return true;
	}

	public static void tick(ServerLevel sl) {
		if (!ModConfig.INSTANCE.enableSymbioteBosses) {
			return;
		}

		// Clean up COMBAT states belonging to THIS dimension whose dragon is gone/dead.
		if (!COMBAT.isEmpty()) {
			Iterator<Map.Entry<UUID, DragonCombatState>> cit = COMBAT.entrySet().iterator();
			while (cit.hasNext()) {
				Map.Entry<UUID, DragonCombatState> entry = cit.next();
				DragonCombatState st = entry.getValue();
				if (!isEventOwnedByDimension(st.dimension.identifier().toString(), sl.dimension().identifier().toString())) {
					continue;
				}
				Entity raw = sl.getEntity(entry.getKey());
				if (!(raw instanceof EnderDragon d) || !d.isAlive() || ACTIVE.containsKey(entry.getKey()) || POSSESSED_OR_DONE.contains(entry.getKey())) {
					cit.remove();
				}
			}
		}

		if (!sl.players().isEmpty()) {
			for (EnderDragon dragon : sl.getEntities(EntityTypes.ENDER_DRAGON, LivingEntity::isAlive)) {
				UUID id = dragon.getUUID();
				if (ACTIVE.containsKey(id) || POSSESSED_OR_DONE.contains(id)) {
					continue;
				}
				// Recover any dragon left frozen by the v2.6.0 cross-dimension bug!
				if (dragon.entityTags().contains(TAG_POSSESSED)) {
					SmartHordeMod.LOGGER.info("Recovering stranded possessed EnderDragon {} in {}", id, sl.dimension().identifier());
					startPossession(sl, dragon);
					continue;
				}
				ensureDragonBuffed(dragon);
				if (shouldTriggerPossession(dragon.getHealth(), dragon.getMaxHealth(), 0.0f)) {
					startPossession(sl, dragon);
					continue;
				}
				tickDragonCombat(sl, dragon);
			}
		}

		if (ACTIVE.isEmpty()) {
			return;
		}

		Iterator<Map.Entry<UUID, PossessionEvent>> it = ACTIVE.entrySet().iterator();
		while (it.hasNext()) {
			PossessionEvent ev = it.next().getValue();
			// CRITICAL: NEVER inspect or delete an event that belongs to another ServerLevel!
			if (!isEventOwnedByDimension(ev.dimension.identifier().toString(), sl.dimension().identifier().toString())) {
				continue;
			}
			Entity raw = sl.getEntity(ev.dragonId);
			if (!(raw instanceof EnderDragon dragon) || !dragon.isAlive()) {
				it.remove();
				continue;
			}

			ev.tick++;
			double wobbleY = Math.sin(ev.tick * 0.55) * 0.35;
			dragon.snapTo(ev.anchorPos.x, ev.anchorPos.y + wobbleY, ev.anchorPos.z, ev.anchorYaw, 0.0f);
			dragon.setDeltaMovement(Vec3.ZERO);

			if (ev.tick <= IMPACT_TICK) {
				tickMeteorDescent(sl, ev);
			}
			if (ev.tick == IMPACT_TICK) {
				tickImpact(sl, ev);
			}
			if (ev.tick >= 44 && ev.tick < TAKEOVER_TICK) {
				tickTendrilTakeover(sl, ev);
			}
			if (ev.tick >= TAKEOVER_TICK) {
				completeTakeover(sl, dragon, ev);
				POSSESSED_OR_DONE.add(ev.dragonId);
				COMBAT.remove(ev.dragonId);
				it.remove();
			}
		}
	}

	private static void ensureDragonBuffed(EnderDragon dragon) {
		if (dragon.entityTags().contains(TAG_BUFFED)) {
			return;
		}
		dragon.addTag(TAG_BUFFED);
		AttributeInstance hpAttr = dragon.getAttribute(Attributes.MAX_HEALTH);
		if (hpAttr != null && hpAttr.getBaseValue() < DRAGON_TARGET_MAX_HP) {
			float oldMax = dragon.getMaxHealth();
			float oldHp = dragon.getHealth();
			hpAttr.setBaseValue(DRAGON_TARGET_MAX_HP);
			dragon.setHealth(computeScaledDragonHealth(oldHp, oldMax, (float) DRAGON_TARGET_MAX_HP));
		}
	}

	private static void tickDragonCombat(ServerLevel sl, EnderDragon dragon) {
		List<ServerPlayer> targets = new ArrayList<>();
		for (ServerPlayer sp : sl.players()) {
			if (sp.isAlive() && !sp.isCreative() && !sp.isSpectator() && sp.distanceToSqr(dragon) <= 85.0 * 85.0) {
				targets.add(sp);
			}
		}
		DragonCombatState st = COMBAT.computeIfAbsent(dragon.getUUID(), k -> new DragonCombatState(sl.dimension()));

		// Always finish active plasma bolts & meteor warnings even if player backs out briefly
		tickPlasmaBolts(sl, dragon, st);
		if (st.meteorDelay > 0) {
			tickEndMeteors(sl, dragon, st);
		}
		if (st.shockCharge > 0) {
			tickShockwaveRoar(sl, dragon, st);
		}
		if (targets.isEmpty()) {
			return;
		}

		ServerPlayer primary = targets.get(0);
		double bestSq = primary.distanceToSqr(dragon);
		for (int i = 1; i < targets.size(); i++) {
			double dSq = targets.get(i).distanceToSqr(dragon);
			if (dSq < bestSq) {
				bestSq = dSq;
				primary = targets.get(i);
			}
		}

		if (!st.announced) {
			st.announced = true;
			for (ServerPlayer sp : targets) {
				sp.sendOverlayMessage(Component.literal("§5§l[ПОВЕЛИТЕЛЬ КРАЯ] §dЭндер-Дракон пробуждает силу Пустоты!"));
			}
			sl.playSound(null, dragon.blockPosition(), ModSounds.WAR_HORN, SoundSource.HOSTILE, 2.2f, 0.72f);
		}

		boolean enraged = dragon.getHealth() <= dragon.getMaxHealth() * 0.68f;
		if (st.meteorCd > 0) st.meteorCd--;
		if (st.volleyCd > 0) st.volleyCd--;
		if (st.shockCd > 0) st.shockCd--;
		if (st.pullCd > 0) st.pullCd--;
		if (st.wrathCd > 0) st.wrathCd--;

		// Ambient dark-violet aura around the enhanced Ender Dragon
		if (dragon.tickCount % 3 == 0) {
			sl.sendParticles(END_BOLT, true, true, dragon.getX(), dragon.getY() + 2.0, dragon.getZ(), enraged ? 4 : 2, 2.2, 1.0, 2.2, 0.04);
			if (enraged && dragon.tickCount % 6 == 0) {
				sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, true, true, dragon.getX(), dragon.getY() + 1.8, dragon.getZ(), 2, 1.8, 0.8, 1.8, 0.02);
			}
		}

		// Attack 1: End Meteor Barrage (telegraphed purple warning rings -> sky beam impact!)
		if (st.meteorCd <= 0 && st.meteorDelay <= 0) {
			st.meteorCd = enraged ? 135 : 175;
			startEndMeteors(sl, dragon, st, primary, enraged ? 6 : 4);
		}

		// Attack 2: Plasma Volley (3 staggered End breath bolts fired toward player!)
		if (st.volleyCd <= 0 && st.volleyShotsLeft <= 0) {
			st.volleyCd = enraged ? 110 : 145;
			st.volleyShotsLeft = enraged ? 4 : 3;
			st.volleyShotGap = 0;
		}
		if (st.volleyShotsLeft > 0) {
			if (st.volleyShotGap <= 0) {
				firePlasmaBolt(sl, dragon, st, primary);
				st.volleyShotsLeft--;
				st.volleyShotGap = 9;
			} else {
				st.volleyShotGap--;
			}
		}

		// Attack 3: 360° Shockwave Roar (charge vortex -> blast knocking ground & Stark flyers!)
		if (st.shockCd <= 0 && st.shockCharge <= 0) {
			st.shockCd = enraged ? 170 : 220;
			st.shockCharge = 22;
			sl.playSound(null, dragon.blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.HOSTILE, 3.0f, 0.85f);
			for (ServerPlayer sp : targets) {
				sp.sendOverlayMessage(Component.literal("§5§l[ЭНДЕР-ДРАКОН] §dЗаряжает Ударную Волну Края!"));
			}
		}

		// Attack 4: Void Tether Pull (yanks camping/distant players toward dragon!)
		if (st.pullCd <= 0 && st.shockCharge <= 0 && primary.distanceToSqr(dragon) <= 42.0 * 42.0) {
			st.pullCd = enraged ? 165 : 210;
			performVoidPull(sl, dragon, targets);
		}

		// Attack 5: End Wrath (pillar lightning + Endermite spawn + Enderman aggro!)
		if (st.wrathCd <= 0) {
			st.wrathCd = enraged ? 220 : 280;
			performEndWrath(sl, dragon, primary, enraged);
		}
	}

	private static void startEndMeteors(ServerLevel sl, EnderDragon dragon, DragonCombatState st, ServerPlayer target, int count) {
		st.pendingMeteors.clear();
		st.meteorDelay = 24;
		var rng = sl.getRandom();
		for (int i = 0; i < count; i++) {
			double a = (Math.PI * 2.0 * i) / count + rng.nextDouble() * 0.45;
			double r = i == 0 ? 0.5 : (3.0 + rng.nextDouble() * 8.0);
			double mx = target.getX() + Math.cos(a) * r;
			double mz = target.getZ() + Math.sin(a) * r;
			double gy = resolveSafeY(sl, mx, mz, target.getY());
			st.pendingMeteors.add(new Vec3(mx, gy + 0.25, mz));
		}
		sl.playSound(null, dragon.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 2.8f, 1.15f);
		sl.playSound(null, target.blockPosition(), ModSounds.METEOR_WHISTLE, SoundSource.HOSTILE, 2.0f, 0.9f);
		target.sendOverlayMessage(Component.literal("§5§l[ЭНДЕР-ДРАКОН] §dМетеоры Края — уходи из фиолетовых колец!"));
	}

	private static void tickEndMeteors(ServerLevel sl, EnderDragon dragon, DragonCombatState st) {
		st.meteorDelay--;
		if (st.meteorDelay > 0) {
			if (st.meteorDelay % 3 == 0) {
				for (Vec3 m : st.pendingMeteors) {
					for (int k = 0; k < 8; k++) {
						double a = (Math.PI * 2.0 * k) / 8.0 + st.meteorDelay * 0.14;
						double r = 1.6 + (st.meteorDelay / 24.0) * 1.5;
						sl.sendParticles(END_RING, true, true, m.x + Math.cos(a) * r, m.y + 0.15, m.z + Math.sin(a) * r, 1, 0.05, 0.05, 0.05, 0.0);
					}
				}
			}
			return;
		}
		for (Vec3 m : st.pendingMeteors) {
			for (double y = 18.0; y >= 0.0; y -= 2.0) {
				sl.sendParticles(y > 8.0 ? END_VOID : END_BOLT, true, true, m.x, m.y + y, m.z, 2, 0.22, 0.22, 0.22, 0.03);
			}
			sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, true, m.x, m.y + 0.5, m.z, 1, 0.4, 0.3, 0.4, 0.0);
			sl.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0f), true, true, m.x, m.y + 0.6, m.z, 18, 1.5, 0.4, 1.5, 0.08);
			sl.playSound(null, BlockPos.containing(m), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.8f, 0.92f);

			AABB box = new AABB(m.x - 3.3, m.y - 1.5, m.z - 3.3, m.x + 3.3, m.y + 3.6, m.z + 3.3);
			for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, box, p -> p.isAlive() && !p.isCreative() && !p.isSpectator())) {
				sp.hurtServer(sl, sl.damageSources().mobAttack(dragon), 10.0f);
				Vec3 push = sp.position().subtract(m);
				double len = Math.max(0.2, Math.hypot(push.x, push.z));
				Vec3 knock = new Vec3((push.x / len) * 0.8, 0.45, (push.z / len) * 0.8);
				sp.setDeltaMovement(knock);
				sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), knock));
			}
		}
		st.pendingMeteors.clear();
	}

	private static void firePlasmaBolt(ServerLevel sl, EnderDragon dragon, DragonCombatState st, ServerPlayer target) {
		Vec3 origin = dragon.position().add(0.0, 2.2, 0.0);
		Vec3 aim = target.getBoundingBox().getCenter().add(target.getDeltaMovement().scale(4.0)).subtract(origin);
		Vec3 dir = aim.lengthSqr() > 0.01 ? aim.normalize() : new Vec3(0, -0.3, 1);
		st.bolts.add(new PlasmaBolt(origin, dir.scale(1.45)));
		sl.playSound(null, dragon.blockPosition(), SoundEvents.ENDER_DRAGON_SHOOT, SoundSource.HOSTILE, 2.8f, 0.88f);
	}

	private static void tickPlasmaBolts(ServerLevel sl, EnderDragon dragon, DragonCombatState st) {
		Iterator<PlasmaBolt> it = st.bolts.iterator();
		while (it.hasNext()) {
			PlasmaBolt b = it.next();
			b.life--;
			b.pos = b.pos.add(b.vel);
			sl.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0f), true, true, b.pos.x, b.pos.y, b.pos.z, 4, 0.25, 0.25, 0.25, 0.03);
			sl.sendParticles(ParticleTypes.WITCH, true, true, b.pos.x, b.pos.y, b.pos.z, 2, 0.2, 0.2, 0.2, 0.02);

			boolean hitPlayer = false;
			AABB hitBox = new AABB(b.pos.x - 1.8, b.pos.y - 1.8, b.pos.z - 1.8, b.pos.x + 1.8, b.pos.y + 1.8, b.pos.z + 1.8);
			for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, hitBox, p -> p.isAlive() && !p.isCreative() && !p.isSpectator())) {
				sp.hurtServer(sl, sl.damageSources().mobAttack(dragon), 8.0f);
				sp.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0));
				hitPlayer = true;
			}
			BlockPos bp = BlockPos.containing(b.pos);
			boolean hitSolid = sl.isLoaded(bp) && !sl.getBlockState(bp).isAir() && sl.getBlockState(bp).isSolidRender();
			if (hitPlayer || hitSolid || b.life <= 0) {
				sl.playSound(null, bp, SoundEvents.DRAGON_FIREBALL_EXPLODE, SoundSource.HOSTILE, 1.6f, 0.95f);
				sl.sendParticles(ParticleTypes.EXPLOSION, true, true, b.pos.x, b.pos.y, b.pos.z, 2, 0.6, 0.6, 0.6, 0.0);
				AreaEffectCloud cloud = new AreaEffectCloud(sl, b.pos.x, b.pos.y + 0.2, b.pos.z);
				cloud.setOwner(dragon);
				cloud.setRadius(2.6f);
				cloud.setDuration(70);
				cloud.setWaitTime(6);
				cloud.setCustomParticle(END_BOLT);
				cloud.addEffect(new MobEffectInstance(MobEffects.INSTANT_DAMAGE, 1, 0));
				sl.addFreshEntity(cloud);
				it.remove();
			}
		}
	}

	private static void tickShockwaveRoar(ServerLevel sl, EnderDragon dragon, DragonCombatState st) {
		st.shockCharge--;
		if (st.shockCharge > 0) {
			double r = 2.5 + (st.shockCharge / 22.0) * 5.5;
			for (int k = 0; k < 14; k++) {
				double a = (Math.PI * 2.0 * k) / 14.0 + st.shockCharge * 0.25;
				sl.sendParticles(k % 2 == 0 ? END_RING : END_VOID, true, true,
						dragon.getX() + Math.cos(a) * r, dragon.getY() + 2.0, dragon.getZ() + Math.sin(a) * r,
						2, 0.2, 0.25, 0.2, 0.02);
			}
			return;
		}
		sl.playSound(null, dragon.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 3.2f, 0.8f);
		sl.playSound(null, dragon.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 3.5f, 0.55f);
		for (int k = 0; k < 36; k++) {
			double a = (Math.PI * 2.0 * k) / 36.0;
			for (double r = 4.0; r <= 20.0; r += 5.0) {
				sl.sendParticles(k % 2 == 0 ? END_RING : ParticleTypes.REVERSE_PORTAL, true, true,
						dragon.getX() + Math.cos(a) * r, dragon.getY() + 1.5, dragon.getZ() + Math.sin(a) * r,
						1, 0.25, 0.3, 0.25, 0.05);
			}
		}
		AABB blast = dragon.getBoundingBox().inflate(20.0, 12.0, 20.0);
		for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, blast, p -> p.isAlive() && !p.isCreative() && !p.isSpectator())) {
			sp.hurtServer(sl, sl.damageSources().mobAttack(dragon), 9.0f);
			Vec3 away = sp.position().subtract(dragon.position());
			double len = Math.max(0.2, Math.hypot(away.x, away.z));
			Vec3 knock = new Vec3((away.x / len) * 1.45, 0.55, (away.z / len) * 1.45);
			sp.setDeltaMovement(knock);
			sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), knock));
		}
	}

	private static void performVoidPull(ServerLevel sl, EnderDragon dragon, List<ServerPlayer> targets) {
		sl.playSound(null, dragon.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 2.5f, 0.55f);
		Vec3 from = dragon.position().add(0.0, 2.2, 0.0);
		for (ServerPlayer sp : targets) {
			if (sp.distanceToSqr(dragon) > 38.0 * 38.0) continue;
			Vec3 to = sp.getBoundingBox().getCenter();
			for (int i = 1; i <= 14; i++) {
				Vec3 pt = from.lerp(to, i / 14.0);
				sl.sendParticles(i % 2 == 0 ? END_RING : ParticleTypes.END_ROD, true, true, pt.x, pt.y, pt.z, 2, 0.12, 0.12, 0.12, 0.01);
			}
			Vec3 yank = dragon.position().subtract(sp.position()).normalize().scale(0.82).add(0.0, 0.52, 0.0);
			sp.setDeltaMovement(yank);
			sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), yank));
			sp.hurtServer(sl, sl.damageSources().mobAttack(dragon), 7.0f);
			sp.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 35, 0));
			sp.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 16, 0));
			sp.sendOverlayMessage(Component.literal("§5§l[ЭНДЕР-ДРАКОН] §dРазлом Пустоты притягивает тебя!"));
		}
	}

	private static void performEndWrath(ServerLevel sl, EnderDragon dragon, ServerPlayer target, boolean enraged) {
		var rng = sl.getRandom();
		int bolts = enraged ? 3 : 2;
		for (int i = 0; i < bolts; i++) {
			double lx = target.getX() + (rng.nextDouble() - 0.5) * 14.0;
			double lz = target.getZ() + (rng.nextDouble() - 0.5) * 14.0;
			double ly = resolveSafeY(sl, lx, lz, target.getY());
			LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(sl, EntitySpawnReason.EVENT);
			if (bolt != null) {
				bolt.setPos(lx, ly, lz);
				bolt.setVisualOnly(true);
				sl.addFreshEntity(bolt);
			}
		}
		int nearbyMites = sl.getEntitiesOfClass(Endermite.class, target.getBoundingBox().inflate(32.0), LivingEntity::isAlive).size();
		if (nearbyMites < 6) {
			int spawnN = enraged ? 3 : 2;
			for (int i = 0; i < spawnN; i++) {
				Endermite mite = EntityTypes.ENDERMITE.create(sl, EntitySpawnReason.EVENT);
				if (mite != null) {
					double mx = target.getX() + (rng.nextDouble() - 0.5) * 9.0;
					double mz = target.getZ() + (rng.nextDouble() - 0.5) * 9.0;
					double my = resolveSafeY(sl, mx, mz, target.getY()) + 0.5;
					mite.snapTo(mx, my, mz, rng.nextFloat() * 360.0f, 0.0f);
					mite.setTarget(target);
					sl.addFreshEntity(mite);
					sl.sendParticles(ParticleTypes.PORTAL, true, true, mx, my + 0.4, mz, 14, 0.4, 0.4, 0.4, 0.15);
				}
			}
		}
		int aggroed = 0;
		for (Enderman em : sl.getEntitiesOfClass(Enderman.class, target.getBoundingBox().inflate(24.0), LivingEntity::isAlive)) {
			em.setTarget(target);
			sl.sendParticles(END_RING, true, true, em.getX(), em.getY() + 1.5, em.getZ(), 8, 0.4, 0.6, 0.4, 0.05);
			aggroed++;
			if (aggroed >= 2) break;
		}
		sl.playSound(null, target.blockPosition(), SoundEvents.ENDERMAN_SCREAM, SoundSource.HOSTILE, 2.0f, 0.7f);
	}

	private static double resolveSafeY(ServerLevel sl, double x, double z, double fallbackY) {
		int gy = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
		if (gy <= sl.getMinY() + 2) {
			return fallbackY;
		}
		return gy;
	}

	private static void startPossession(ServerLevel sl, EnderDragon dragon) {
		dragon.addTag(TAG_POSSESSED);
		dragon.setHealth(Math.max(20.0f, Math.min(dragon.getMaxHealth(), dragon.getHealth())));
		dragon.setPermanentlyInvulnerable(true);
		dragon.setNoAi(true);
		dragon.setDeltaMovement(Vec3.ZERO);
		dragon.getPhaseManager().setPhase(EnderDragonPhase.HOVERING);

		Vec3 anchor = dragon.position();
		// Clamp possession anchor comfortably over the main End island if the dragon drifted low
		if (anchor.y < 66.0) {
			anchor = new Vec3(anchor.x, 70.0, anchor.z);
		}
		ACTIVE.put(dragon.getUUID(), new PossessionEvent(dragon.getUUID(), sl.dimension(), anchor, dragon.getYRot()));
		COMBAT.remove(dragon.getUUID());
		SmartHordeMod.LOGGER.info("Started EnderDragon possession at {} in {}", anchor, sl.dimension().identifier());

		Component alert = Component.literal("§4§l[НЕБО РАЗВЕРЗЛОСЬ] §cПылающая чёрно-красная тень падает на Эндер-Дракона...");
		for (ServerPlayer sp : sl.players()) {
			sp.sendSystemMessage(alert);
			sl.playSound(null, sp.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 3.0f, 0.55f);
			sl.playSound(null, sp.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 3.0f, 0.5f);
		}
		sl.playSound(null, BlockPos.containing(anchor), ModSounds.WAR_HORN, SoundSource.HOSTILE, 2.6f, 0.55f);
	}

	private static void tickMeteorDescent(ServerLevel sl, PossessionEvent ev) {
		double p = ev.tick / (double) IMPACT_TICK;
		double eased = 0.55 * p + 0.45 * p * p;
		double meteorY = ev.anchorPos.y + 95.0 * (1.0 - eased);
		double mx = ev.anchorPos.x;
		double mz = ev.anchorPos.z;

		for (int seg = 0; seg < 6; seg++) {
			double ty = meteorY + seg * 2.2;
			double spread = seg == 0 ? 1.1 : 0.75 + seg * 0.25;
			sl.sendParticles(CRIMSON_METEOR, true, true, mx, ty, mz, seg == 0 ? 14 : 6, spread, 0.9, spread, 0.08);
			sl.sendParticles(VOID_METEOR, true, true, mx, ty, mz, seg == 0 ? 12 : 5, spread * 1.1, 0.9, spread * 1.1, 0.06);
			sl.sendParticles(ParticleTypes.FLAME, true, true, mx, ty, mz, seg == 0 ? 10 : 4, spread * 0.75, 0.8, spread * 0.75, 0.09);
			sl.sendParticles(ParticleTypes.PORTAL, true, true, mx, ty, mz, seg == 0 ? 10 : 4, spread, 1.0, spread, 0.25);
		}

		double ang = ev.tick * 0.45;
		double r = 7.5 * (1.0 - p * 0.45);
		sl.sendParticles(CRIMSON_METEOR, true, true,
				mx + Math.cos(ang) * r, ev.anchorPos.y + 1.5, mz + Math.sin(ang) * r, 3, 0.4, 0.4, 0.4, 0.05);
		sl.sendParticles(VOID_METEOR, true, true,
				mx + Math.cos(ang + Math.PI) * r, ev.anchorPos.y + 1.5, mz + Math.sin(ang + Math.PI) * r, 3, 0.4, 0.4, 0.4, 0.05);

		if (ev.tick == 8) {
			sl.playSound(null, BlockPos.containing(ev.anchorPos), ModSounds.METEOR_WHISTLE, SoundSource.HOSTILE, 3.8f, 0.65f);
		}
		if (ev.tick % 6 == 0) {
			float pitch = 0.55f + (float) (p * 0.85);
			sl.playSound(null, BlockPos.containing(ev.anchorPos), SoundEvents.SCULK_SHRIEKER_SHRIEK, SoundSource.HOSTILE, 2.2f, pitch);
			sl.playSound(null, BlockPos.containing(mx, meteorY, mz), SoundEvents.FIRECHARGE_USE, SoundSource.HOSTILE, 2.6f, 0.55f);
		}
	}

	private static void tickImpact(ServerLevel sl, PossessionEvent ev) {
		BlockPos bp = BlockPos.containing(ev.anchorPos);
		LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(sl, EntitySpawnReason.EVENT);
		if (bolt != null) {
			bolt.setPos(ev.anchorPos.x, ev.anchorPos.y, ev.anchorPos.z);
			bolt.setVisualOnly(true);
			sl.addFreshEntity(bolt);
		}

		sl.playSound(null, bp, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 4.5f, 0.55f);
		sl.playSound(null, bp, SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 4.0f, 0.58f);
		sl.playSound(null, bp, ModSounds.MIMIC_LUNGE, SoundSource.HOSTILE, 3.0f, 0.52f);
		sl.playSound(null, bp, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 4.0f, 0.6f);
		sl.playSound(null, bp, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.HOSTILE, 3.5f, 0.55f);

		sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, true,
				ev.anchorPos.x, ev.anchorPos.y + 1.5, ev.anchorPos.z, 6, 2.2, 1.8, 2.2, 0.0);
		sl.sendParticles(CRIMSON_METEOR, true, true,
				ev.anchorPos.x, ev.anchorPos.y + 1.5, ev.anchorPos.z, 65, 3.6, 2.4, 3.6, 0.25);
		sl.sendParticles(VOID_METEOR, true, true,
				ev.anchorPos.x, ev.anchorPos.y + 1.5, ev.anchorPos.z, 65, 3.6, 2.4, 3.6, 0.22);
		sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, true, true,
				ev.anchorPos.x, ev.anchorPos.y + 1.5, ev.anchorPos.z, 40, 2.8, 2.0, 2.8, 0.16);
		sl.sendParticles(ParticleTypes.REVERSE_PORTAL, true, true,
				ev.anchorPos.x, ev.anchorPos.y + 1.5, ev.anchorPos.z, 48, 3.0, 2.2, 3.0, 0.35);

		for (ServerPlayer sp : sl.players()) {
			if (sp.position().distanceToSqr(ev.anchorPos) <= 72.0 * 72.0) {
				sp.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0));
			}
		}
	}

	private static void tickTendrilTakeover(ServerLevel sl, PossessionEvent ev) {
		int step = ev.tick - 44; // 0..5
		double frac = step / 6.0;
		double radius = 8.5 * (1.0 - frac * 0.72);
		for (int arm = 0; arm < 4; arm++) {
			double baseAng = arm * (Math.PI * 0.5) + step * 0.9;
			for (int k = 0; k < 4; k++) {
				double a = baseAng + k * 0.25;
				double r = radius * (1.0 - k * 0.12);
				double py = ev.anchorPos.y + (k - 1.5) * 1.4 + Math.sin(a * 2.0) * 0.8;
				sl.sendParticles(k % 2 == 0 ? CRIMSON_METEOR : VOID_METEOR, true, true,
						ev.anchorPos.x + Math.cos(a) * r, py, ev.anchorPos.z + Math.sin(a) * r,
						2, 0.35, 0.35, 0.35, 0.04);
			}
		}
		if (ev.tick == 44 || ev.tick == 47) {
			sl.playSound(null, BlockPos.containing(ev.anchorPos), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 3.2f, 0.45f);
		}
	}

	private static void completeTakeover(ServerLevel sl, EnderDragon dragon, PossessionEvent ev) {
		Vec3 spawnPos = ev.anchorPos;
		float yaw = ev.anchorYaw;

		GrendelEntity grendel = spawnGrendelInternal(sl, spawnPos, yaw);
		if (grendel == null) {
			// Safety net: never leave a permanently frozen invulnerable vanilla dragon
			dragon.setPermanentlyInvulnerable(false);
			dragon.setNoAi(false);
			SmartHordeMod.LOGGER.error("Failed to create GrendelEntity during takeover in {}", sl.dimension().identifier());
			return;
		}

		// Notify EnderDragonFight so it hides the vanilla boss bar and does NOT respawn a second dragon on top of Grendel!
		var fight = sl.getDragonFight();
		if (fight != null) {
			fight.setDragonKilled(dragon);
		}
		dragon.discard();

		if (!ModConfig.INSTANCE.ancientBuilderUnlocked) {
			ModConfig.INSTANCE.ancientBuilderUnlocked = true;
			ModConfig.save();
		}

		SmartHordeMod.LOGGER.info("Grendel spawned at {} in {}", spawnPos, sl.dimension().identifier());
		Component awakeMsg = Component.literal("§4§l[ГРЕНДЕЛЬ ПРОБУДИЛСЯ] §cСимбиот полностью захватил Эндер-Дракона! §7(Победи его ради Печати Бездны!)");
		for (ServerPlayer sp : sl.players()) {
			sp.sendSystemMessage(awakeMsg);
		}
	}

	/** Direct summon helper for /smarthorde boss grendel */
	public static GrendelEntity spawnGrendelDirect(ServerLevel sl, Vec3 pos) {
		return spawnGrendelInternal(sl, pos, 0.0f);
	}

	private static GrendelEntity spawnGrendelInternal(ServerLevel sl, Vec3 pos, float yaw) {
		GrendelEntity grendel = ModEntities.GRENDEL.create(sl, EntitySpawnReason.EVENT);
		if (grendel == null) {
			return null;
		}
		grendel.snapTo(pos.x, pos.y, pos.z, yaw, 0.0f);
		grendel.yBodyRot = yaw;
		grendel.yHeadRot = yaw;
		grendel.setHealth(grendel.getMaxHealth());
		grendel.setNoGravity(true);
		sl.addFreshEntity(grendel);

		BlockPos bp = BlockPos.containing(pos);
		sl.playSound(null, bp, ModSounds.SYMBIOTE_BOSS_ROAR, SoundSource.HOSTILE, 3.8f, 0.72f);
		sl.playSound(null, bp, SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 3.6f, 0.48f);
		sl.playSound(null, bp, ModSounds.WAR_HORN, SoundSource.HOSTILE, 2.4f, 0.55f);

		sl.sendParticles(PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1.0f), true, true,
				pos.x, pos.y + 1.8, pos.z, 55, 3.2, 2.0, 3.2, 0.20);
		for (int i = 0; i < 36; i++) {
			double a = (Math.PI * 2.0 * i) / 36.0;
			double rx = pos.x + Math.cos(a) * 8.0;
			double rz = pos.z + Math.sin(a) * 8.0;
			sl.sendParticles(i % 2 == 0 ? CRIMSON_METEOR : VOID_METEOR, true, true,
					rx, pos.y + 1.5, rz, 2, 0.5, 0.4, 0.5, 0.08);
		}
		return grendel;
	}
}
