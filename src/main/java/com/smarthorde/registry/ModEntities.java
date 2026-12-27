package com.smarthorde.registry;

import com.smarthorde.SmartHordeMod;
import com.smarthorde.entity.AutoTurretEntity;
import com.smarthorde.entity.BlackHoleEntity;
import com.smarthorde.entity.BlackMerchantEntity;
import com.smarthorde.entity.BomberZombieEntity;
import com.smarthorde.entity.CarrierSkeletonEntity;
import com.smarthorde.entity.CreepyTrapperEntity;
import com.smarthorde.entity.CustomVehicleEntity;
import com.smarthorde.entity.CyborgWolfEntity;
import com.smarthorde.entity.FrostArcherEntity;
import com.smarthorde.entity.FrostSpiderEntity;
import com.smarthorde.entity.FrostZombieEntity;
import com.smarthorde.entity.HalfInfectedVillagerEntity;
import com.smarthorde.entity.JohnCenaCreeperEntity;
import com.smarthorde.entity.LavaCruiserEntity;
import com.smarthorde.entity.LimbMechEntity;
import com.smarthorde.entity.MagmaWormEntity;
import com.smarthorde.entity.MeteorEntity;
import com.smarthorde.entity.MimicEntity;
import com.smarthorde.entity.MinerZombieEntity;
import com.smarthorde.entity.MiniSkeletonEntity;
import com.smarthorde.entity.MobileBaseEntity;
import com.smarthorde.entity.MutatedSpiderEntity;
import com.smarthorde.entity.OrbitalBeamEntity;
import com.smarthorde.entity.OrbitalSatelliteEntity;
import com.smarthorde.entity.SiegeSapperEntity;
import com.smarthorde.entity.SilverBoardEntity;
import com.smarthorde.entity.SkeletonShielderEntity;
import com.smarthorde.entity.SymbioteEntity;
import com.smarthorde.entity.SymbioteFxEntity;
import com.smarthorde.entity.SymbioteLimbEntity;
import com.smarthorde.entity.TornadoEntity;
import com.smarthorde.entity.TurretDroneEntity;
import com.smarthorde.entity.VenomHandEntity;
import com.smarthorde.entity.WarCommanderEntity;
import com.smarthorde.entity.WebLineEntity;
import com.smarthorde.entity.ZombieScientistEntity;
import com.smarthorde.entity.boss.AncientBuilderEntity;
import com.smarthorde.entity.boss.BuilderCloneEntity;
import com.smarthorde.entity.boss.BuilderShardEntity;
import com.smarthorde.entity.boss.GrendelEntity;
import com.smarthorde.entity.boss.HybridBossEntity;
import com.smarthorde.entity.boss.KnullEntity;
import com.smarthorde.entity.boss.KrakenEntity;
import com.smarthorde.entity.boss.MegaScornEntity;
import com.smarthorde.entity.boss.ObsidianGolemEntity;
import com.smarthorde.entity.boss.PurpurGolemEntity;
import com.smarthorde.entity.boss.SilverSurferEntity;
import com.smarthorde.entity.livestock.ZombieChickenEntity;
import com.smarthorde.entity.livestock.ZombieCowEntity;
import com.smarthorde.entity.livestock.ZombiePigEntity;
import com.smarthorde.entity.livestock.ZombieSheepEntity;
import com.smarthorde.entity.livestock.ZombieSmartHorseEntity;
import com.smarthorde.entity.meme.BackroomsStalkerEntity;
import com.smarthorde.entity.meme.BonkDogeEntity;
import com.smarthorde.entity.meme.BuffVillagerEntity;
import com.smarthorde.entity.meme.DoppelgangerEntity;
import com.smarthorde.entity.meme.GigachadZombieEntity;
import com.smarthorde.entity.meme.SpartanVillagerEntity;
import com.smarthorde.entity.meme.SusCreeperEntity;
import com.smarthorde.entity.meme.VillageGuardEntity;
import com.smarthorde.entity.projectile.BoomerangProjectileEntity;
import com.smarthorde.entity.projectile.GrenadeProjectileEntity;
import com.smarthorde.entity.projectile.NukeEntity;
import com.smarthorde.entity.projectile.TentacleWhipEntity;
import com.smarthorde.entity.projectile.VillagerMissileEntity;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class ModEntities {
	public static final EntityType<JohnCenaCreeperEntity> JOHN_CENA_CREEPER = register(
			"john_cena_creeper",
			EntityType.Builder.of(JohnCenaCreeperEntity::new, MobCategory.MONSTER)
					.sized(0.72f, 1.92f)
					.clientTrackingRange(10)
	);

	public static final EntityType<CarrierSkeletonEntity> CARRIER_SKELETON = register(
			"carrier_skeleton",
			EntityType.Builder.of(CarrierSkeletonEntity::new, MobCategory.MONSTER)
					.sized(0.66f, 2.05f)
					.clientTrackingRange(8)
	);

	public static final EntityType<MiniSkeletonEntity> MINI_SKELETON = register(
			"mini_skeleton",
			EntityType.Builder.of(MiniSkeletonEntity::new, MobCategory.MONSTER)
					.sized(0.42f, 1.05f)
					.eyeHeight(0.88f)
					.clientTrackingRange(8)
	);

	public static final EntityType<MinerZombieEntity> MINER_ZOMBIE = register(
			"miner_zombie",
			EntityType.Builder.of(MinerZombieEntity::new, MobCategory.MONSTER)
					.sized(0.6f, 1.95f)
					.clientTrackingRange(8)
	);

	public static final EntityType<BomberZombieEntity> BOMBER_ZOMBIE = register(
			"bomber_zombie",
			EntityType.Builder.of(BomberZombieEntity::new, MobCategory.MONSTER)
					.sized(0.6f, 1.95f)
					.clientTrackingRange(10)
	);

	public static final EntityType<ZombieCowEntity> ZOMBIE_COW = register(
			"zombie_cow",
			EntityType.Builder.of(ZombieCowEntity::new, MobCategory.MONSTER)
					.sized(0.9f, 1.4f)
					.clientTrackingRange(8)
	);

	public static final EntityType<ZombieSheepEntity> ZOMBIE_SHEEP = register(
			"zombie_sheep",
			EntityType.Builder.of(ZombieSheepEntity::new, MobCategory.MONSTER)
					.sized(0.9f, 1.3f)
					.clientTrackingRange(8)
	);

	public static final EntityType<ZombiePigEntity> ZOMBIE_PIG = register(
			"zombie_pig",
			EntityType.Builder.of(ZombiePigEntity::new, MobCategory.MONSTER)
					.sized(0.9f, 0.9f)
					.clientTrackingRange(8)
	);

	public static final EntityType<ZombieChickenEntity> ZOMBIE_CHICKEN = register(
			"zombie_chicken",
			EntityType.Builder.of(ZombieChickenEntity::new, MobCategory.MONSTER)
					.sized(0.4f, 0.7f)
					.clientTrackingRange(8)
	);

	public static final EntityType<ZombieSmartHorseEntity> ZOMBIE_HORSE = register(
			"zombie_horse",
			EntityType.Builder.of(ZombieSmartHorseEntity::new, MobCategory.MONSTER)
					.sized(1.3964844f, 1.6f)
					.clientTrackingRange(10)
	);

	public static final EntityType<AncientBuilderEntity> ANCIENT_BUILDER = register(
			"ancient_builder",
			EntityType.Builder.of(AncientBuilderEntity::new, MobCategory.MONSTER)
					.sized(0.9f, 2.75f)
					.eyeHeight(2.35f)
					.clientTrackingRange(16)
	);

	public static final EntityType<BuilderShardEntity> BUILDER_SHARD = register(
			"builder_shard",
			EntityType.Builder.of(BuilderShardEntity::new, MobCategory.MONSTER)
					.sized(0.65f, 0.9f)
					.clientTrackingRange(12)
	);

	public static final EntityType<BuilderCloneEntity> BUILDER_CLONE = register(
			"builder_clone",
			EntityType.Builder.of(BuilderCloneEntity::new, MobCategory.MONSTER)
					.sized(0.75f, 2.3f)
					.clientTrackingRange(12)
	);

	public static final EntityType<PurpurGolemEntity> PURPUR_GOLEM = register(
			"purpur_golem",
			EntityType.Builder.of(PurpurGolemEntity::new, MobCategory.MONSTER)
					.sized(0.95f, 1.85f)
					.clientTrackingRange(10)
	);

	public static final EntityType<HalfInfectedVillagerEntity> HALF_INFECTED_VILLAGER = register(
			"half_infected_villager",
			EntityType.Builder.of(HalfInfectedVillagerEntity::new, MobCategory.MONSTER)
					.sized(0.6f, 1.95f)
					.clientTrackingRange(8)
	);

	public static final EntityType<GrenadeProjectileEntity> GRENADE_PROJECTILE = register(
			"grenade_projectile",
			EntityType.Builder.<GrenadeProjectileEntity>of(GrenadeProjectileEntity::new, MobCategory.MISC)
					.sized(0.28f, 0.28f)
					.clientTrackingRange(6)
	);

	public static final EntityType<BoomerangProjectileEntity> BOOMERANG_PROJECTILE = register(
			"boomerang_projectile",
			EntityType.Builder.<BoomerangProjectileEntity>of(BoomerangProjectileEntity::new, MobCategory.MISC)
					.sized(0.45f, 0.45f)
					.clientTrackingRange(6)
	);

	// Colossal Sea Monster: The Kraken
	public static final EntityType<KrakenEntity> KRAKEN = register(
			"kraken",
			EntityType.Builder.of(KrakenEntity::new, MobCategory.WATER_CREATURE)
					.sized(4.8f, 4.8f)
					.eyeHeight(2.6f)
					.clientTrackingRange(16)
	);

	// Meme Mobs
	public static final EntityType<GigachadZombieEntity> GIGACHAD_ZOMBIE = register(
			"gigachad_zombie",
			EntityType.Builder.of(GigachadZombieEntity::new, MobCategory.MONSTER)
					.sized(0.76f, 2.22f)
					.clientTrackingRange(10)
	);

	public static final EntityType<BonkDogeEntity> BONK_DOGE = register(
			"bonk_doge",
			EntityType.Builder.of(BonkDogeEntity::new, MobCategory.MONSTER)
					.sized(0.68f, 0.92f)
					.clientTrackingRange(8)
	);

	public static final EntityType<SusCreeperEntity> SUS_CREEPER = register(
			"sus_creeper",
			EntityType.Builder.of(SusCreeperEntity::new, MobCategory.MONSTER)
					.sized(0.75f, 1.48f)
					.clientTrackingRange(8)
	);

	public static final EntityType<BuffVillagerEntity> BUFF_VILLAGER = register(
			"buff_villager",
			EntityType.Builder.of(BuffVillagerEntity::new, MobCategory.MONSTER)
					.sized(1.65f, 3.25f)
					.clientTrackingRange(12)
	);

	public static final EntityType<BackroomsStalkerEntity> BACKROOMS_STALKER = register(
			"backrooms_stalker",
			EntityType.Builder.of(BackroomsStalkerEntity::new, MobCategory.MONSTER)
					.sized(0.65f, 3.45f)
					.clientTrackingRange(14)
	);

	public static final EntityType<DoppelgangerEntity> DOPPELGANGER = register(
			"doppelganger",
			EntityType.Builder.of(DoppelgangerEntity::new, MobCategory.MISC)
					.sized(0.6f, 1.8f)
					.clientTrackingRange(14)
	);

	public static final EntityType<BlackMerchantEntity> BLACK_MERCHANT = register(
			"black_merchant",
			EntityType.Builder.of(BlackMerchantEntity::new, MobCategory.CREATURE)
					.sized(0.6f, 1.95f)
					.clientTrackingRange(10)
	);

	public static final EntityType<TentacleWhipEntity> TENTACLE_WHIP = register(
			"tentacle_whip",
			EntityType.Builder.of(TentacleWhipEntity::new, MobCategory.MISC)
					.sized(0.5f, 0.5f)
					.clientTrackingRange(16)
	);

	public static final EntityType<VillagerMissileEntity> VILLAGER_MISSILE = register(
			"villager_missile",
			EntityType.Builder.of(VillagerMissileEntity::new, MobCategory.MISC)
					.sized(0.85f, 0.85f)
					.clientTrackingRange(20)
	);

	public static final EntityType<ObsidianGolemEntity> OBSIDIAN_GOLEM = register(
			"obsidian_golem",
			EntityType.Builder.of(ObsidianGolemEntity::new, MobCategory.MONSTER)
					.sized(1.9f, 4.1f)
					.clientTrackingRange(14)
	);

	public static final EntityType<LimbMechEntity> LIMB_MECH = register(
			"limb_mech",
			EntityType.Builder.of(LimbMechEntity::new, MobCategory.MISC)
					.sized(2.1f, 3.8f)
					.clientTrackingRange(14)
	);

	public static final EntityType<MagmaWormEntity> MAGMA_WORM = register(
			"magma_worm",
			EntityType.Builder.of(MagmaWormEntity::new, MobCategory.MONSTER)
					.sized(1.4f, 1.3f)
					.fireImmune()
					.clientTrackingRange(14)
	);

	public static final EntityType<NukeEntity> NUKE = register(
			"nuke",
			EntityType.Builder.of(NukeEntity::new, MobCategory.MISC)
					.sized(1.1f, 1.1f)
					.clientTrackingRange(16)
	);

	public static final EntityType<SpartanVillagerEntity> SPARTAN_VILLAGER = register(
			"spartan_villager",
			EntityType.Builder.of(SpartanVillagerEntity::new, MobCategory.MONSTER)
					.sized(0.68f, 2.05f)
					.clientTrackingRange(12)
	);

	public static final EntityType<VillageGuardEntity> VILLAGE_GUARD = register(
			"village_guard",
			EntityType.Builder.of(VillageGuardEntity::new, MobCategory.MONSTER)
					.sized(0.6f, 1.95f)
					.clientTrackingRange(12)
	);

	public static final EntityType<TurretDroneEntity> TURRET_DRONE = register(
			"turret_drone",
			EntityType.Builder.of(TurretDroneEntity::new, MobCategory.MISC)
					.sized(0.75f, 0.75f)
					.clientTrackingRange(14)
	);

	public static final EntityType<SilverSurferEntity> SILVER_SURFER = register(
			"silver_surfer",
			EntityType.Builder.of(SilverSurferEntity::new, MobCategory.MONSTER)
					.sized(1.1f, 2.3f)
					.fireImmune()
					.clientTrackingRange(16)
	);

	public static final EntityType<SilverBoardEntity> SILVER_BOARD = register(
			"silver_board",
			EntityType.Builder.of(SilverBoardEntity::new, MobCategory.MISC)
					.sized(1.4f, 0.45f)
					.fireImmune()
					.clientTrackingRange(16)
	);

	public static final EntityType<OrbitalSatelliteEntity> ORBITAL_SATELLITE = register(
			"orbital_satellite",
			EntityType.Builder.of(OrbitalSatelliteEntity::new, MobCategory.MISC)
					.sized(1.8f, 3.8f)
					.fireImmune()
					.clientTrackingRange(24)
	);

	public static final EntityType<OrbitalBeamEntity> ORBITAL_BEAM = register(
			"orbital_beam",
			EntityType.Builder.of(OrbitalBeamEntity::new, MobCategory.MISC)
					.sized(2.0f, 2.0f)
					.fireImmune()
					.clientTrackingRange(28)
	);

	public static final EntityType<LavaCruiserEntity> LAVA_CRUISER = register(
			"lava_cruiser",
			EntityType.Builder.of(LavaCruiserEntity::new, MobCategory.MISC)
					.sized(2.4f, 1.35f)
					.fireImmune()
					.clientTrackingRange(16)
	);

	public static final EntityType<CyborgWolfEntity> CYBORG_WOLF = register(
			"cyborg_wolf",
			EntityType.Builder.of(CyborgWolfEntity::new, MobCategory.MISC)
					.sized(0.95f, 1.05f)
					.fireImmune()
					.clientTrackingRange(14)
	);

	public static final EntityType<BlackHoleEntity> BLACK_HOLE = register(
			"black_hole",
			EntityType.Builder.of(BlackHoleEntity::new, MobCategory.MISC)
					.sized(1.5f, 1.5f)
					.fireImmune()
					.clientTrackingRange(32)
	);

	public static final EntityType<MobileBaseEntity> MOBILE_BASE = register(
			"mobile_base",
			EntityType.Builder.of(MobileBaseEntity::new, MobCategory.MISC)
					.sized(2.8f, 2.5f)
					.fireImmune()
					.clientTrackingRange(18)
	);

	public static final EntityType<CreepyTrapperEntity> CREEPY_TRAPPER = register(
			"creepy_trapper",
			EntityType.Builder.of(CreepyTrapperEntity::new, MobCategory.MONSTER)
					.sized(0.68f, 2.02f)
					.clientTrackingRange(14)
	);

	public static final EntityType<CustomVehicleEntity> CUSTOM_VEHICLE = register(
			"custom_vehicle",
			EntityType.Builder.of(CustomVehicleEntity::new, MobCategory.MISC)
					.sized(2.2f, 1.8f)
					.fireImmune()
					.clientTrackingRange(20)
	);

	public static final EntityType<AutoTurretEntity> AUTO_TURRET = register(
			"auto_turret",
			EntityType.Builder.of(AutoTurretEntity::new, MobCategory.MISC)
					.sized(0.95f, 1.35f)
					.fireImmune()
					.clientTrackingRange(16)
	);

	public static final EntityType<ZombieScientistEntity> ZOMBIE_SCIENTIST = register(
			"zombie_scientist",
			EntityType.Builder.of(ZombieScientistEntity::new, MobCategory.MONSTER)
					.sized(1.15f, 2.65f)
					.clientTrackingRange(16)
	);

	public static final EntityType<MimicEntity> MIMIC = register(
			"mimic",
			EntityType.Builder.of(MimicEntity::new, MobCategory.MONSTER)
					.sized(0.9f, 0.9f)
					.clientTrackingRange(14)
	);

	// Winter Horde (v1.5.0)
	public static final EntityType<FrostZombieEntity> FROST_ZOMBIE = register(
			"frost_zombie",
			EntityType.Builder.of(FrostZombieEntity::new, MobCategory.MONSTER)
					.sized(0.72f, 2.15f)
					.clientTrackingRange(12)
	);
	public static final EntityType<FrostSpiderEntity> FROST_SPIDER = register(
			"frost_spider",
			EntityType.Builder.of(FrostSpiderEntity::new, MobCategory.MONSTER)
					.sized(1.5f, 0.95f)
					.clientTrackingRange(12)
	);
	public static final EntityType<FrostArcherEntity> FROST_ARCHER = register(
			"frost_archer",
			EntityType.Builder.of(FrostArcherEntity::new, MobCategory.MONSTER)
					.sized(0.65f, 1.98f)
					.clientTrackingRange(12)
	);

	// 3D Natural Disasters (v1.5.0)
	public static final EntityType<TornadoEntity> TORNADO = register(
			"tornado",
			EntityType.Builder.of(TornadoEntity::new, MobCategory.MISC)
					.sized(3.2f, 16.0f)
					.fireImmune()
					.clientTrackingRange(28)
	);
	public static final EntityType<MeteorEntity> METEOR = register(
			"meteor",
			EntityType.Builder.of(MeteorEntity::new, MobCategory.MISC)
					.sized(3.0f, 3.0f)
					.fireImmune()
					.clientTrackingRange(32)
	);

	// Smart Village War Army (v1.5.0)
	public static final EntityType<WarCommanderEntity> WAR_COMMANDER = register(
			"war_commander",
			EntityType.Builder.of(WarCommanderEntity::new, MobCategory.MONSTER)
					.sized(0.85f, 2.45f)
					.clientTrackingRange(16)
	);
	public static final EntityType<SiegeSapperEntity> SIEGE_SAPPER = register(
			"siege_sapper",
			EntityType.Builder.of(SiegeSapperEntity::new, MobCategory.MONSTER)
					.sized(0.65f, 1.98f)
					.clientTrackingRange(14)
	);
	public static final EntityType<SkeletonShielderEntity> SKELETON_SHIELDER = register(
			"skeleton_shielder",
			EntityType.Builder.of(SkeletonShielderEntity::new, MobCategory.MONSTER)
					.sized(0.68f, 2.02f)
					.clientTrackingRange(14)
	);

	// Symbiotes & Mutated Spiders (v1.6.0)
	public static final EntityType<SymbioteEntity> SYMBIOTE = register(
			"symbiote",
			EntityType.Builder.of(SymbioteEntity::new, MobCategory.MONSTER)
					.sized(0.85f, 0.7f)
					.clientTrackingRange(16)
	);
	public static final EntityType<MutatedSpiderEntity> MUTATED_SPIDER = register(
			"mutated_spider",
			EntityType.Builder.of(MutatedSpiderEntity::new, MobCategory.MONSTER)
					.sized(1.4f, 0.9f)
					.clientTrackingRange(14)
	);
	public static final EntityType<VenomHandEntity> VENOM_HAND = register(
			"venom_hand",
			EntityType.Builder.of(VenomHandEntity::new, MobCategory.MISC)
					.sized(0.8f, 0.8f)
					.fireImmune()
					.clientTrackingRange(24)
	);
	public static final EntityType<SymbioteFxEntity> SYMBIOTE_FX = register(
			"symbiote_fx",
			EntityType.Builder.of(SymbioteFxEntity::new, MobCategory.MISC)
					.sized(0.6f, 0.6f)
					.fireImmune()
					.clientTrackingRange(24)
	);
	public static final EntityType<SymbioteLimbEntity> SYMBIOTE_LIMB = register(
			"symbiote_limb",
			EntityType.Builder.of(SymbioteLimbEntity::new, MobCategory.MISC)
					.sized(0.9f, 0.9f)
					.fireImmune()
					.clientTrackingRange(24)
	);
	public static final EntityType<WebLineEntity> WEB_LINE = register(
			"web_line",
			EntityType.Builder.of(WebLineEntity::new, MobCategory.MISC)
					.sized(0.4f, 0.4f)
					.fireImmune()
					.clientTrackingRange(28)
	);

	// Symbiote Universe Bosses (v2.0.0)
	public static final EntityType<HybridBossEntity> HYBRID_BOSS = register(
			"hybrid_boss",
			EntityType.Builder.of(HybridBossEntity::new, MobCategory.MONSTER)
					.sized(1.2f, 2.85f)
					.eyeHeight(2.4f)
					.clientTrackingRange(20)
	);
	public static final EntityType<MegaScornEntity> MEGA_SCORN = register(
			"mega_scorn",
			EntityType.Builder.of(MegaScornEntity::new, MobCategory.MONSTER)
					.sized(1.25f, 2.9f)
					.eyeHeight(2.45f)
					.clientTrackingRange(20)
	);
	public static final EntityType<GrendelEntity> GRENDEL = register(
			"grendel",
			EntityType.Builder.of(GrendelEntity::new, MobCategory.MONSTER)
					.sized(4.6f, 3.2f)
					.eyeHeight(2.2f)
					.fireImmune()
					.clientTrackingRange(32)
	);
	public static final EntityType<KnullEntity> KNULL = register(
			"knull",
			EntityType.Builder.of(KnullEntity::new, MobCategory.MONSTER)
					.sized(1.35f, 3.3f)
					.eyeHeight(2.85f)
					.fireImmune()
					.clientTrackingRange(24)
	);

	private static <T extends Entity> EntityType<T> register(String name, EntityType.Builder<T> builder) {
		Identifier id = SmartHordeMod.id(name);
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, id);
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
	}

	public static void init() {
		FabricDefaultAttributeRegistry.register(JOHN_CENA_CREEPER, JohnCenaCreeperEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(CARRIER_SKELETON, CarrierSkeletonEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(MINI_SKELETON, MiniSkeletonEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(MINER_ZOMBIE, MinerZombieEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(BOMBER_ZOMBIE, BomberZombieEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(ZOMBIE_COW, ZombieCowEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(ZOMBIE_SHEEP, ZombieSheepEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(ZOMBIE_PIG, ZombiePigEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(ZOMBIE_CHICKEN, ZombieChickenEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(ZOMBIE_HORSE, ZombieSmartHorseEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(ANCIENT_BUILDER, AncientBuilderEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(BUILDER_SHARD, BuilderShardEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(BUILDER_CLONE, BuilderCloneEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(PURPUR_GOLEM, PurpurGolemEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(HALF_INFECTED_VILLAGER, HalfInfectedVillagerEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(KRAKEN, KrakenEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(GIGACHAD_ZOMBIE, GigachadZombieEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(BONK_DOGE, BonkDogeEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(SUS_CREEPER, SusCreeperEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(BUFF_VILLAGER, BuffVillagerEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(BACKROOMS_STALKER, BackroomsStalkerEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(DOPPELGANGER, DoppelgangerEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(BLACK_MERCHANT, BlackMerchantEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(OBSIDIAN_GOLEM, ObsidianGolemEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(LIMB_MECH, LimbMechEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(MAGMA_WORM, MagmaWormEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(SPARTAN_VILLAGER, SpartanVillagerEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(VILLAGE_GUARD, VillageGuardEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(TURRET_DRONE, TurretDroneEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(SILVER_SURFER, SilverSurferEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(SILVER_BOARD, SilverBoardEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(LAVA_CRUISER, LavaCruiserEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(CYBORG_WOLF, CyborgWolfEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(MOBILE_BASE, MobileBaseEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(CREEPY_TRAPPER, CreepyTrapperEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(CUSTOM_VEHICLE, CustomVehicleEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(AUTO_TURRET, AutoTurretEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(ZOMBIE_SCIENTIST, ZombieScientistEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(MIMIC, MimicEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(FROST_ZOMBIE, FrostZombieEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(FROST_SPIDER, FrostSpiderEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(FROST_ARCHER, FrostArcherEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(WAR_COMMANDER, WarCommanderEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(SIEGE_SAPPER, SiegeSapperEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(SKELETON_SHIELDER, SkeletonShielderEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(SYMBIOTE, SymbioteEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(MUTATED_SPIDER, MutatedSpiderEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(HYBRID_BOSS, HybridBossEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(MEGA_SCORN, MegaScornEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(GRENDEL, GrendelEntity.createAttributes());
		FabricDefaultAttributeRegistry.register(KNULL, KnullEntity.createAttributes());
	}
}
