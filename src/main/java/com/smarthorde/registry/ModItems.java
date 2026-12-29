package com.smarthorde.registry;

import com.smarthorde.SmartHordeMod;
import com.smarthorde.item.AbyssalTentacleItem;
import com.smarthorde.item.AbyssCrownItem;
import com.smarthorde.item.AutoTurretItem;
import com.smarthorde.item.BioSerumItem;
import com.smarthorde.item.BlackHoleGrenadeItem;
import com.smarthorde.item.BoneDaggerItem;
import com.smarthorde.item.BoneShotgunItem;
import com.smarthorde.item.BuilderStaffItem;
import com.smarthorde.item.ChampionHammerItem;
import com.smarthorde.item.ChainLauncherItem;
import com.smarthorde.item.ChainTrolleyItem;
import com.smarthorde.item.CyborgWolfItem;
import com.smarthorde.item.GunpowderGrenadeItem;
import com.smarthorde.item.InfectionScytheItem;
import com.smarthorde.item.LavaCruiserItem;
import com.smarthorde.item.MeteorSwordItem;
import com.smarthorde.item.MinerBoomerangItem;
import com.smarthorde.item.MobileBaseItem;
import com.smarthorde.item.NecroswordItem;
import com.smarthorde.item.ObsidianCleaverItem;
import com.smarthorde.item.OrbitalDesignatorItem;
import com.smarthorde.item.OrbitalSatelliteItem;
import com.smarthorde.item.PowderLauncherItem;
import com.smarthorde.item.SculkSpearItem;
import com.smarthorde.item.SeismicShieldItem;
import com.smarthorde.item.ShadowBladeItem;
import com.smarthorde.item.SilverBoardItem;
import com.smarthorde.item.SymbioteSporeItem;
import com.smarthorde.item.TurretDroneItem;
import com.smarthorde.item.VoidHarpoonItem;
import com.smarthorde.item.WebShooterItem;
import com.smarthorde.system.SymbioteSpecies;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.equipment.ArmorType;

public final class ModItems {
	public static final ToolMaterial OBSIDIAN_TOOL = new ToolMaterial(
			BlockTags.INCORRECT_FOR_NETHERITE_TOOL,
			2800,
			11.0f,
			5.0f,
			14,
			ItemTags.REPAIRS_NETHERITE_ARMOR
	);
	// Original 5 weapons
	public static final Item BUILDER_STAFF = register(
			"builder_staff",
			new BuilderStaffItem(
					baseProps("builder_staff").stacksTo(1).rarity(Rarity.EPIC).fireResistant()
			)
	);

	public static final Item OBSIDIAN_CLEAVER = register(
			"obsidian_cleaver",
			new ObsidianCleaverItem(
					baseProps("obsidian_cleaver").sword(ToolMaterial.NETHERITE, 6.0f, -2.9f).rarity(Rarity.RARE).fireResistant()
			)
	);

	public static final Item BONE_DAGGER = register(
			"bone_dagger",
			new BoneDaggerItem(
					baseProps("bone_dagger").sword(ToolMaterial.IRON, 3.5f, -1.5f).rarity(Rarity.UNCOMMON)
			)
	);

	public static final Item SCULK_SPEAR = register(
			"sculk_spear",
			new SculkSpearItem(
					baseProps("sculk_spear").sword(ToolMaterial.DIAMOND, 4.5f, -2.4f).rarity(Rarity.RARE)
			)
	);

	public static final Item CHAMPION_HAMMER = register(
			"champion_hammer",
			new ChampionHammerItem(
					baseProps("champion_hammer").axe(ToolMaterial.GOLD, 9.0f, -3.1f).durability(1200).rarity(Rarity.EPIC)
			)
	);

	// 7 New Weapons + Ammo + Rare Drop
	public static final Item VOID_HARPOON = register(
			"void_harpoon",
			new VoidHarpoonItem(
					baseProps("void_harpoon").stacksTo(1).durability(650).rarity(Rarity.RARE)
			)
	);

	public static final Item SHADOW_BLADE = register(
			"shadow_blade",
			new ShadowBladeItem(
					baseProps("shadow_blade").sword(ToolMaterial.NETHERITE, 4.5f, -1.8f).rarity(Rarity.EPIC).fireResistant()
			)
	);

	public static final Item POWDER_LAUNCHER = register(
			"powder_launcher",
			new PowderLauncherItem(
					baseProps("powder_launcher").stacksTo(1).durability(420).rarity(Rarity.RARE)
			)
	);

	public static final Item GUNPOWDER_GRENADE = register(
			"gunpowder_grenade",
			new GunpowderGrenadeItem(
					baseProps("gunpowder_grenade").stacksTo(32)
			)
	);

	public static final Item BONE_SHOTGUN = register(
			"bone_shotgun",
			new BoneShotgunItem(
					baseProps("bone_shotgun").stacksTo(1).durability(512).rarity(Rarity.UNCOMMON)
			)
	);

	public static final Item MINER_BOOMERANG = register(
			"miner_boomerang",
			new MinerBoomerangItem(
					baseProps("miner_boomerang").axe(ToolMaterial.IRON, 5.5f, -2.5f).durability(450).rarity(Rarity.RARE)
			)
	);

	// Buffed to 15 HP total damage (ToolMaterial.NETHERITE base 1 + 4 = 5 -> +10 = 15 total dmg!)
	public static final Item INFECTION_SCYTHE = register(
			"infection_scythe",
			new InfectionScytheItem(
					baseProps("infection_scythe").sword(ToolMaterial.NETHERITE, 10.0f, -2.4f).rarity(Rarity.EPIC).fireResistant()
			)
	);

	public static final Item SEISMIC_SHIELD = register(
			"seismic_shield",
			new SeismicShieldItem(
					baseProps("seismic_shield").stacksTo(1).durability(900).rarity(Rarity.EPIC).fireResistant()
			)
	);

	public static final Item HALF_INFECTED_FLESH = register(
			"half_infected_flesh",
			new Item(
					baseProps("half_infected_flesh").rarity(Rarity.RARE)
			)
	);

	// Obsidian Juggernaut Armor (huge defense + heavy slowness trade-off!)
	public static final Item OBSIDIAN_HELMET = register(
			"obsidian_helmet",
			new Item(baseProps("obsidian_helmet").humanoidArmor(ModArmorMaterials.OBSIDIAN, ArmorType.HELMET).rarity(Rarity.RARE).fireResistant())
	);

	public static final Item OBSIDIAN_CHESTPLATE = register(
			"obsidian_chestplate",
			new Item(baseProps("obsidian_chestplate").humanoidArmor(ModArmorMaterials.OBSIDIAN, ArmorType.CHESTPLATE).rarity(Rarity.RARE).fireResistant())
	);

	public static final Item OBSIDIAN_LEGGINGS = register(
			"obsidian_leggings",
			new Item(baseProps("obsidian_leggings").humanoidArmor(ModArmorMaterials.OBSIDIAN, ArmorType.LEGGINGS).rarity(Rarity.RARE).fireResistant())
	);

	public static final Item OBSIDIAN_BOOTS = register(
			"obsidian_boots",
			new Item(baseProps("obsidian_boots").humanoidArmor(ModArmorMaterials.OBSIDIAN, ArmorType.BOOTS).rarity(Rarity.RARE).fireResistant())
	);

	// Full Obsidian Tool Set (durable 2800, strong heavy feel!)
	public static final Item OBSIDIAN_SWORD = register(
			"obsidian_sword",
			new Item(baseProps("obsidian_sword").sword(OBSIDIAN_TOOL, 4.0f, -2.5f).rarity(Rarity.RARE).fireResistant())
	);

	public static final Item OBSIDIAN_PICKAXE = register(
			"obsidian_pickaxe",
			new Item(baseProps("obsidian_pickaxe").pickaxe(OBSIDIAN_TOOL, 1.5f, -2.8f).rarity(Rarity.RARE).fireResistant())
	);

	public static final Item OBSIDIAN_AXE = register(
			"obsidian_axe",
			new Item(baseProps("obsidian_axe").axe(OBSIDIAN_TOOL, 6.5f, -3.1f).rarity(Rarity.RARE).fireResistant())
	);

	public static final Item OBSIDIAN_SHOVEL = register(
			"obsidian_shovel",
			new Item(baseProps("obsidian_shovel").shovel(OBSIDIAN_TOOL, 1.5f, -3.0f).rarity(Rarity.RARE).fireResistant())
	);

	public static final Item OBSIDIAN_HOE = register(
			"obsidian_hoe",
			new Item(baseProps("obsidian_hoe").hoe(OBSIDIAN_TOOL, -4.0f, 0.0f).rarity(Rarity.RARE).fireResistant())
	);

	// Guaranteed Kraken Boss Trophy Weapon: grabs a mob & slams it up to 10 times (+2s cooldown per hit!)
	public static final Item ABYSSAL_TENTACLE = register(
			"abyssal_tentacle",
			new AbyssalTentacleItem(
					baseProps("abyssal_tentacle").stacksTo(1).durability(900).rarity(Rarity.EPIC).fireResistant()
			)
	);

	// Butcher Knife: deals exact 5 HP total damage (Iron base 1 + 2 = 3 -> +2 bonus = 5 HP!) & harvests Mob Limbs!
	public static final Item BUTCHER_KNIFE = register(
			"butcher_knife",
			new Item(baseProps("butcher_knife").sword(ToolMaterial.IRON, 2.0f, -2.2f).rarity(Rarity.UNCOMMON))
	);

	// Stackable Mob Limb harvested with the Butcher Knife (50 -> 1 Limb Block; 6 Blocks -> giant Mech!)
	public static final Item MOB_LIMB = register(
			"mob_limb",
			new Item(baseProps("mob_limb").stacksTo(64).rarity(Rarity.UNCOMMON))
	);

	// Miner's Helmet with real dynamic level-15 headlight (works in air & water!)
	public static final Item MINER_HELMET = register(
			"miner_helmet",
			new Item(baseProps("miner_helmet").humanoidArmor(ModArmorMaterials.MINER, ArmorType.HELMET).rarity(Rarity.UNCOMMON))
	);

	// Chain Launcher (shoots IRON_CHAIN ziplines up to 64 blocks) & rideable Chain Trolley!
	public static final Item CHAIN_LAUNCHER = register(
			"chain_launcher",
			new ChainLauncherItem(baseProps("chain_launcher").stacksTo(1).durability(480).rarity(Rarity.RARE))
	);

	public static final Item CHAIN_TROLLEY = register(
			"chain_trolley",
			new ChainTrolleyItem(baseProps("chain_trolley").stacksTo(1).durability(600).rarity(Rarity.UNCOMMON))
	);

	// Exclusive Magma Worm drop & fire-resistant Magma Armor set!
	public static final Item MAGMA_SCALE = register(
			"magma_scale",
			new Item(baseProps("magma_scale").stacksTo(64).rarity(Rarity.RARE).fireResistant())
	);

	public static final Item MAGMA_HELMET = register(
			"magma_helmet",
			new Item(baseProps("magma_helmet").humanoidArmor(ModArmorMaterials.MAGMA, ArmorType.HELMET).rarity(Rarity.RARE).fireResistant())
	);

	public static final Item MAGMA_CHESTPLATE = register(
			"magma_chestplate",
			new Item(baseProps("magma_chestplate").humanoidArmor(ModArmorMaterials.MAGMA, ArmorType.CHESTPLATE).rarity(Rarity.RARE).fireResistant())
	);

	public static final Item MAGMA_LEGGINGS = register(
			"magma_leggings",
			new Item(baseProps("magma_leggings").humanoidArmor(ModArmorMaterials.MAGMA, ArmorType.LEGGINGS).rarity(Rarity.RARE).fireResistant())
	);

	public static final Item MAGMA_BOOTS = register(
			"magma_boots",
			new Item(baseProps("magma_boots").humanoidArmor(ModArmorMaterials.MAGMA, ArmorType.BOOTS).rarity(Rarity.RARE).fireResistant())
	);

	// Stark Mark-85 Exo-Armor (full set: 100 HP, flight, underwater life support, R=missiles, Q=Nuclear Bomb!)
	public static final Item STARK_HELMET = register(
			"stark_helmet",
			new Item(baseProps("stark_helmet").humanoidArmor(ModArmorMaterials.STARK, ArmorType.HELMET).rarity(Rarity.EPIC).fireResistant())
	);

	public static final Item STARK_CHESTPLATE = register(
			"stark_chestplate",
			new Item(baseProps("stark_chestplate").humanoidArmor(ModArmorMaterials.STARK, ArmorType.CHESTPLATE).rarity(Rarity.EPIC).fireResistant())
	);

	public static final Item STARK_LEGGINGS = register(
			"stark_leggings",
			new Item(baseProps("stark_leggings").humanoidArmor(ModArmorMaterials.STARK, ArmorType.LEGGINGS).rarity(Rarity.EPIC).fireResistant())
	);

	public static final Item STARK_BOOTS = register(
			"stark_boots",
			new Item(baseProps("stark_boots").humanoidArmor(ModArmorMaterials.STARK, ArmorType.BOOTS).rarity(Rarity.EPIC).fireResistant())
	);

	// 4 Modular Flying Combat Drones (Bullet, Laser, Mini-Grenade, Buzzsaw)!
	public static final Item TURRET_DRONE_ITEM = register(
			"turret_drone_item",
			new TurretDroneItem(baseProps("turret_drone_item").stacksTo(4).rarity(Rarity.RARE), 0)
	);
	public static final Item LASER_DRONE_ITEM = register(
			"laser_drone_item",
			new TurretDroneItem(baseProps("laser_drone_item").stacksTo(4).rarity(Rarity.RARE), 1)
	);
	public static final Item GRENADE_DRONE_ITEM = register(
			"grenade_drone_item",
			new TurretDroneItem(baseProps("grenade_drone_item").stacksTo(4).rarity(Rarity.RARE), 2)
	);
	public static final Item SAW_DRONE_ITEM = register(
			"saw_drone_item",
			new TurretDroneItem(baseProps("saw_drone_item").stacksTo(4).rarity(Rarity.RARE), 3)
	);
	public static final Item HEALER_DRONE_ITEM = register(
			"healer_drone_item",
			new TurretDroneItem(baseProps("healer_drone_item").stacksTo(4).rarity(Rarity.RARE), 4)
	);
	public static final Item MINER_DRONE_ITEM = register(
			"miner_drone_item",
			new TurretDroneItem(baseProps("miner_drone_item").stacksTo(4).rarity(Rarity.RARE), 5)
	);

	// Moon Orbital Satellite & Colossal Orbital Laser Cannon Designator!
	public static final Item ORBITAL_SATELLITE_ITEM = register(
			"orbital_satellite_item",
			new OrbitalSatelliteItem(baseProps("orbital_satellite_item").stacksTo(4).rarity(Rarity.EPIC).fireResistant())
	);
	public static final Item ORBITAL_DESIGNATOR_ITEM = register(
			"orbital_designator_item",
			new OrbitalDesignatorItem(baseProps("orbital_designator_item").stacksTo(1).rarity(Rarity.EPIC).fireResistant())
	);

	// Armored Nether Lava Cruiser warship with spiked ram & deck cannon!
	public static final Item LAVA_CRUISER_ITEM = register(
			"lava_cruiser_item",
			new LavaCruiserItem(baseProps("lava_cruiser_item").stacksTo(1).rarity(Rarity.EPIC).fireResistant())
	);

	// Cyborg Wolf companion / Cyber-Bike / 27-slot backpack!
	public static final Item CYBORG_WOLF_ITEM = register(
			"cyborg_wolf_item",
			new CyborgWolfItem(baseProps("cyborg_wolf_item").stacksTo(1).rarity(Rarity.EPIC).fireResistant())
	);

	// Black Hole Gravity Anomaly Grenade!
	public static final Item BLACK_HOLE_GRENADE_ITEM = register(
			"black_hole_grenade_item",
			new BlackHoleGrenadeItem(baseProps("black_hole_grenade_item").stacksTo(16).rarity(Rarity.EPIC).fireResistant())
	);

	// Full Mobile Home RV (drill, boat/lava mode, bed, crafting, ender chest, 27-slot chest, 2 seats!)
	public static final Item MOBILE_BASE_ITEM = register(
			"mobile_base_item",
			new MobileBaseItem(baseProps("mobile_base_item").stacksTo(1).rarity(Rarity.EPIC).fireResistant())
	);

	// Portable Handheld Flashlight (dynamic level-15 light in air & water in either hand!)
	public static final Item FLASHLIGHT = register(
			"flashlight",
			new Item(baseProps("flashlight").stacksTo(1).rarity(Rarity.UNCOMMON))
	);

	// Placeable 360-degree rotating Auto-Turret (defends base from hostile mobs within 32 blocks!)
	public static final Item AUTO_TURRET_ITEM = register(
			"auto_turret_item",
			new AutoTurretItem(baseProps("auto_turret_item").stacksTo(8).rarity(Rarity.RARE).fireResistant())
	);

	// Guaranteed Silver Surfer Boss trophy: rideable flying liquid-chrome surfboard glider!
	public static final Item SILVER_BOARD_ITEM = register(
			"silver_board_item",
			new SilverBoardItem(baseProps("silver_board_item").stacksTo(1).rarity(Rarity.EPIC).fireResistant())
	);

	// Exclusive 3D Meteorite Loot, Armor & Fiery Shockwave Sword!
	public static final Item METEOR_SHARD = register(
			"meteor_shard",
			new Item(baseProps("meteor_shard").stacksTo(64).rarity(Rarity.RARE).fireResistant())
	);
	public static final Item METEOR_CORE = register(
			"meteor_core",
			new Item(baseProps("meteor_core").stacksTo(16).rarity(Rarity.EPIC).fireResistant())
	);
	public static final Item METEOR_SWORD = register(
			"meteor_sword",
			new MeteorSwordItem(baseProps("meteor_sword").sword(OBSIDIAN_TOOL, 7.0f, -2.2f).rarity(Rarity.EPIC).fireResistant())
	);
	public static final Item METEOR_HELMET = register(
			"meteor_helmet",
			new Item(baseProps("meteor_helmet").humanoidArmor(ModArmorMaterials.METEOR, ArmorType.HELMET).rarity(Rarity.EPIC).fireResistant())
	);
	public static final Item METEOR_CHESTPLATE = register(
			"meteor_chestplate",
			new Item(baseProps("meteor_chestplate").humanoidArmor(ModArmorMaterials.METEOR, ArmorType.CHESTPLATE).rarity(Rarity.EPIC).fireResistant())
	);
	public static final Item METEOR_LEGGINGS = register(
			"meteor_leggings",
			new Item(baseProps("meteor_leggings").humanoidArmor(ModArmorMaterials.METEOR, ArmorType.LEGGINGS).rarity(Rarity.EPIC).fireResistant())
	);
	public static final Item METEOR_BOOTS = register(
			"meteor_boots",
			new Item(baseProps("meteor_boots").humanoidArmor(ModArmorMaterials.METEOR, ArmorType.BOOTS).rarity(Rarity.EPIC).fireResistant())
	);

	// Symbiotes, Radioactive & Organic Spiders, Web Shooters (v1.6.0; 60 charges v2.1.3)
	public static final Item WEB_SHOOTER = register(
			"web_shooter",
			new WebShooterItem(baseProps("web_shooter").stacksTo(1).durability(60).rarity(Rarity.EPIC))
	);
	public static final Item RADIOACTIVE_SILK = register(
			"radioactive_silk",
			new Item(baseProps("radioactive_silk").stacksTo(64).rarity(Rarity.RARE))
	);
	public static final Item SPIDER_GLAND = register(
			"spider_gland",
			new BioSerumItem(baseProps("spider_gland").stacksTo(8).rarity(Rarity.EPIC), 1)
	);
	public static final Item ORGANIC_GLAND = register(
			"organic_gland",
			new BioSerumItem(baseProps("organic_gland").stacksTo(8).rarity(Rarity.EPIC), 2)
	);
	public static final Item ANTI_VENOM_SERUM = register(
			"anti_venom_serum",
			new BioSerumItem(baseProps("anti_venom_serum").stacksTo(8).rarity(Rarity.RARE), 0)
	);

	// Symbiote Universe v2.0.0: Spores, Synthesis Catalysts & Boss Relics
	public static final Item SPORE_BLACK = register("spore_black",
			new SymbioteSporeItem(baseProps("spore_black").stacksTo(16).rarity(Rarity.RARE), SymbioteSpecies.VAR_BLACK));
	public static final Item SPORE_RED = register("spore_red",
			new SymbioteSporeItem(baseProps("spore_red").stacksTo(16).rarity(Rarity.RARE), SymbioteSpecies.VAR_RED));
	public static final Item SPORE_GREEN = register("spore_green",
			new SymbioteSporeItem(baseProps("spore_green").stacksTo(16).rarity(Rarity.RARE), SymbioteSpecies.VAR_GREEN));
	public static final Item SPORE_PURPLE = register("spore_purple",
			new SymbioteSporeItem(baseProps("spore_purple").stacksTo(16).rarity(Rarity.RARE), SymbioteSpecies.VAR_PURPLE));
	public static final Item SPORE_TOXIN = register("spore_toxin",
			new SymbioteSporeItem(baseProps("spore_toxin").stacksTo(16).rarity(Rarity.EPIC), SymbioteSpecies.VAR_TOXIN));
	public static final Item SPORE_SCREAM = register("spore_scream",
			new SymbioteSporeItem(baseProps("spore_scream").stacksTo(16).rarity(Rarity.RARE), SymbioteSpecies.VAR_SCREAM));
	public static final Item SPORE_RIOT = register("spore_riot",
			new SymbioteSporeItem(baseProps("spore_riot").stacksTo(16).rarity(Rarity.RARE), SymbioteSpecies.VAR_RIOT));
	public static final Item SPORE_PHAGE = register("spore_phage",
			new SymbioteSporeItem(baseProps("spore_phage").stacksTo(16).rarity(Rarity.RARE), SymbioteSpecies.VAR_PHAGE));
	public static final Item SPORE_SCORN = register("spore_scorn",
			new SymbioteSporeItem(baseProps("spore_scorn").stacksTo(16).rarity(Rarity.EPIC), SymbioteSpecies.VAR_SCORN));
	public static final Item SPORE_HYBRID = register("spore_hybrid",
			new SymbioteSporeItem(baseProps("spore_hybrid").stacksTo(16).rarity(Rarity.EPIC), SymbioteSpecies.VAR_HYBRID));

	public static final Item FEAST_SERUM = register("feast_serum",
			new Item(baseProps("feast_serum").stacksTo(8).rarity(Rarity.EPIC)));
	public static final Item BLOOD_SPORE = register("blood_spore",
			new SymbioteSporeItem(baseProps("blood_spore").stacksTo(16).rarity(Rarity.EPIC), SymbioteSpecies.VAR_RED));
	public static final Item CYBER_CORE = register("cyber_core",
			new Item(baseProps("cyber_core").stacksTo(16).rarity(Rarity.EPIC).fireResistant()));
	public static final Item ABYSS_SEAL = register("abyss_seal",
			new Item(baseProps("abyss_seal").stacksTo(4).rarity(Rarity.EPIC).fireResistant()));
	public static final Item HYBRID_HEART = register("hybrid_heart",
			new Item(baseProps("hybrid_heart").stacksTo(4).rarity(Rarity.EPIC).fireResistant()));
	public static final Item NECROSWORD = register("necrosword",
			new NecroswordItem(baseProps("necrosword").sword(OBSIDIAN_TOOL, 18.0f, -2.1f).rarity(Rarity.EPIC).fireResistant()));
	public static final Item ABYSS_CROWN = register("abyss_crown",
			new AbyssCrownItem(baseProps("abyss_crown").stacksTo(1).rarity(Rarity.EPIC).fireResistant()));

	private static Item.Properties baseProps(String name) {
		return new Item.Properties().setId(ResourceKey.create(Registries.ITEM, SmartHordeMod.id(name)));
	}

	private static Item register(String name, Item item) {
		Identifier id = SmartHordeMod.id(name);
		return Registry.register(BuiltInRegistries.ITEM, id, item);
	}

	public static void init() {
		Registry.register(
				BuiltInRegistries.CREATIVE_MODE_TAB,
				SmartHordeMod.id("main"),
				FabricCreativeModeTab.builder()
						.title(Component.translatable("itemGroup.smarthorde.main"))
						.icon(() -> new ItemStack(VOID_HARPOON))
						.displayItems((params, output) -> {
							// Weapons & Boss Drops
							output.accept(BUILDER_STAFF);
							output.accept(ABYSSAL_TENTACLE);
							output.accept(VOID_HARPOON);
							output.accept(SHADOW_BLADE);
							output.accept(POWDER_LAUNCHER);
							output.accept(GUNPOWDER_GRENADE);
							output.accept(BONE_SHOTGUN);
							output.accept(MINER_BOOMERANG);
							output.accept(INFECTION_SCYTHE);
							output.accept(SEISMIC_SHIELD);
							output.accept(OBSIDIAN_CLEAVER);
							output.accept(BONE_DAGGER);
							output.accept(SCULK_SPEAR);
							output.accept(CHAMPION_HAMMER);
							output.accept(HALF_INFECTED_FLESH);
							// Butcher & Mech
							output.accept(BUTCHER_KNIFE);
							output.accept(MOB_LIMB);
							output.accept(ModBlocks.LIMB_BENCH_ITEM);
							output.accept(ModBlocks.LIMB_BLOCK_ITEM);
							// Miner Gear & Ziplines
							output.accept(MINER_HELMET);
							output.accept(FLASHLIGHT);
							output.accept(CHAIN_LAUNCHER);
							output.accept(CHAIN_TROLLEY);
							// Magma Worm Scale & Armor
							output.accept(MAGMA_SCALE);
							output.accept(MAGMA_HELMET);
							output.accept(MAGMA_CHESTPLATE);
							output.accept(MAGMA_LEGGINGS);
							output.accept(MAGMA_BOOTS);
							// Stark Mark-85 Exo-Armor
							output.accept(STARK_HELMET);
							output.accept(STARK_CHESTPLATE);
							output.accept(STARK_LEGGINGS);
							output.accept(STARK_BOOTS);
							output.accept(TURRET_DRONE_ITEM);
							output.accept(LASER_DRONE_ITEM);
							output.accept(GRENADE_DRONE_ITEM);
							output.accept(SAW_DRONE_ITEM);
							output.accept(HEALER_DRONE_ITEM);
							output.accept(MINER_DRONE_ITEM);
							output.accept(ORBITAL_SATELLITE_ITEM);
							output.accept(ORBITAL_DESIGNATOR_ITEM);
							output.accept(LAVA_CRUISER_ITEM);
							output.accept(CYBORG_WOLF_ITEM);
							output.accept(BLACK_HOLE_GRENADE_ITEM);
							output.accept(AUTO_TURRET_ITEM);
							output.accept(ModBlocks.VEHICLE_SEAT_BLOCK_ITEM);
							output.accept(ModBlocks.TIRE_BLOCK_ITEM);
							output.accept(ModBlocks.DRILL_BLOCK_ITEM);
							output.accept(ModBlocks.PONTOON_BLOCK_ITEM);
							output.accept(ModBlocks.ENGINE_BLOCK_ITEM);
							output.accept(SILVER_BOARD_ITEM);
							output.accept(METEOR_SHARD);
							output.accept(METEOR_CORE);
							output.accept(METEOR_SWORD);
							output.accept(METEOR_HELMET);
							output.accept(METEOR_CHESTPLATE);
							output.accept(METEOR_LEGGINGS);
							output.accept(METEOR_BOOTS);
							output.accept(WEB_SHOOTER);
							output.accept(RADIOACTIVE_SILK);
							output.accept(SPIDER_GLAND);
							output.accept(ORGANIC_GLAND);
							output.accept(ANTI_VENOM_SERUM);
							// Symbiote Universe v2.0.0
							output.accept(ModBlocks.BIO_INCUBATOR_ITEM);
							output.accept(SPORE_BLACK);
							output.accept(SPORE_RED);
							output.accept(SPORE_GREEN);
							output.accept(SPORE_PURPLE);
							output.accept(SPORE_TOXIN);
							output.accept(SPORE_SCREAM);
							output.accept(SPORE_RIOT);
							output.accept(SPORE_PHAGE);
							output.accept(SPORE_SCORN);
							output.accept(SPORE_HYBRID);
							output.accept(FEAST_SERUM);
							output.accept(BLOOD_SPORE);
							output.accept(CYBER_CORE);
							output.accept(HYBRID_HEART);
							output.accept(ABYSS_SEAL);
							output.accept(NECROSWORD);
							output.accept(ABYSS_CROWN);
							// Obsidian Armor
							output.accept(OBSIDIAN_HELMET);
							output.accept(OBSIDIAN_CHESTPLATE);
							output.accept(OBSIDIAN_LEGGINGS);
							output.accept(OBSIDIAN_BOOTS);
							// Obsidian Tools
							output.accept(OBSIDIAN_SWORD);
							output.accept(OBSIDIAN_PICKAXE);
							output.accept(OBSIDIAN_AXE);
							output.accept(OBSIDIAN_SHOVEL);
							output.accept(OBSIDIAN_HOE);
						})
						.build()
		);
	}
}
