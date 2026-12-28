package com.smarthorde.client;

import com.smarthorde.registry.ModBlocks;
import com.smarthorde.registry.ModItems;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;

import java.util.HashMap;
import java.util.Map;

/** Registers localized gameplay tooltips for Smart Horde mechanical items, gear, vehicles & symbiotes. */
public final class SmartHordeItemTooltips {
	private static final Map<Item, String[]> TOOLTIPS = new HashMap<>();

	private SmartHordeItemTooltips() {
	}

	public static void init() {
		// Symbiotes & Spores
		put(ModItems.SPORE_BLACK, "tooltip.smarthorde.spore_generic", "tooltip.smarthorde.spore_black");
		put(ModItems.SPORE_RED, "tooltip.smarthorde.spore_generic", "tooltip.smarthorde.spore_red");
		put(ModItems.SPORE_GREEN, "tooltip.smarthorde.spore_generic", "tooltip.smarthorde.spore_green");
		put(ModItems.SPORE_PURPLE, "tooltip.smarthorde.spore_generic", "tooltip.smarthorde.spore_purple");
		put(ModItems.SPORE_TOXIN, "tooltip.smarthorde.spore_generic", "tooltip.smarthorde.spore_toxin");
		put(ModItems.SPORE_SCREAM, "tooltip.smarthorde.spore_generic", "tooltip.smarthorde.spore_scream");
		put(ModItems.SPORE_RIOT, "tooltip.smarthorde.spore_generic", "tooltip.smarthorde.spore_riot");
		put(ModItems.SPORE_PHAGE, "tooltip.smarthorde.spore_generic", "tooltip.smarthorde.spore_phage");
		put(ModItems.SPORE_SCORN, "tooltip.smarthorde.spore_generic", "tooltip.smarthorde.spore_scorn");
		put(ModItems.SPORE_HYBRID, "tooltip.smarthorde.spore_generic", "tooltip.smarthorde.spore_hybrid");

		put(ModBlocks.BIO_INCUBATOR_ITEM, "tooltip.smarthorde.bio_incubator");
		put(ModItems.FEAST_SERUM, "tooltip.smarthorde.feast_serum");
		put(ModItems.BLOOD_SPORE, "tooltip.smarthorde.blood_spore");
		put(ModItems.CYBER_CORE, "tooltip.smarthorde.cyber_core");
		put(ModItems.HYBRID_HEART, "tooltip.smarthorde.hybrid_heart");
		put(ModItems.ANTI_VENOM_SERUM, "tooltip.smarthorde.anti_venom_serum");
		put(ModItems.SPIDER_GLAND, "tooltip.smarthorde.spider_gland");
		put(ModItems.ORGANIC_GLAND, "tooltip.smarthorde.organic_gland");
		put(ModItems.RADIOACTIVE_SILK, "tooltip.smarthorde.radioactive_silk");

		// Vehicles & Modular Parts
		put(ModBlocks.VEHICLE_SEAT_BLOCK_ITEM, "tooltip.smarthorde.vehicle_seat");
		put(ModBlocks.TIRE_BLOCK_ITEM, "tooltip.smarthorde.tire_block");
		put(ModBlocks.DRILL_BLOCK_ITEM, "tooltip.smarthorde.drill_block");
		put(ModBlocks.PONTOON_BLOCK_ITEM, "tooltip.smarthorde.pontoon_block");
		put(ModBlocks.ENGINE_BLOCK_ITEM, "tooltip.smarthorde.engine_block");
		put(ModItems.AUTO_TURRET_ITEM, "tooltip.smarthorde.auto_turret");
		put(ModItems.CYBORG_WOLF_ITEM, "tooltip.smarthorde.cyborg_wolf");
		put(ModItems.LAVA_CRUISER_ITEM, "tooltip.smarthorde.lava_cruiser");
		put(ModItems.SILVER_BOARD_ITEM, "tooltip.smarthorde.silver_board");

		// 6 Drones
		put(ModItems.TURRET_DRONE_ITEM, "tooltip.smarthorde.drone_turret");
		put(ModItems.LASER_DRONE_ITEM, "tooltip.smarthorde.drone_laser");
		put(ModItems.GRENADE_DRONE_ITEM, "tooltip.smarthorde.drone_grenade");
		put(ModItems.SAW_DRONE_ITEM, "tooltip.smarthorde.drone_saw");
		put(ModItems.HEALER_DRONE_ITEM, "tooltip.smarthorde.drone_healer");
		put(ModItems.MINER_DRONE_ITEM, "tooltip.smarthorde.drone_miner");

		// Stark Armor
		put(ModItems.STARK_HELMET, "tooltip.smarthorde.stark_set");
		put(ModItems.STARK_CHESTPLATE, "tooltip.smarthorde.stark_set");
		put(ModItems.STARK_LEGGINGS, "tooltip.smarthorde.stark_set");
		put(ModItems.STARK_BOOTS, "tooltip.smarthorde.stark_set");

		// Weapons, Abyss & Superweapons
		put(ModItems.BUILDER_STAFF,
				"item.smarthorde.builder_staff.tooltip1",
				"item.smarthorde.builder_staff.tooltip2",
				"item.smarthorde.builder_staff.tooltip3");
		put(ModItems.SHADOW_BLADE, "tooltip.smarthorde.shadow_blade");
		put(ModItems.VOID_HARPOON, "tooltip.smarthorde.void_harpoon");
		put(ModItems.SEISMIC_SHIELD, "tooltip.smarthorde.seismic_shield");
		put(ModItems.ABYSSAL_TENTACLE, "tooltip.smarthorde.abyssal_tentacle");
		put(ModItems.INFECTION_SCYTHE, "tooltip.smarthorde.infection_scythe");
		put(ModItems.METEOR_SWORD, "tooltip.smarthorde.meteor_sword");
		put(ModItems.ORBITAL_SATELLITE_ITEM, "tooltip.smarthorde.orbital_satellite");
		put(ModItems.ORBITAL_DESIGNATOR_ITEM, "tooltip.smarthorde.orbital_designator");
		put(ModItems.BLACK_HOLE_GRENADE_ITEM, "tooltip.smarthorde.black_hole");
		put(ModItems.NECROSWORD, "tooltip.smarthorde.necrosword");
		put(ModItems.ABYSS_CROWN, "tooltip.smarthorde.abyss_crown");
		put(ModItems.ABYSS_SEAL, "tooltip.smarthorde.abyss_seal");
		put(ModItems.BUTCHER_KNIFE, "tooltip.smarthorde.butcher_knife");
		put(ModItems.MOB_LIMB, "tooltip.smarthorde.mob_limb");
		put(ModBlocks.LIMB_BLOCK_ITEM, "tooltip.smarthorde.limb_block");
		put(ModItems.CHAIN_LAUNCHER, "tooltip.smarthorde.chain_launcher");
		put(ModItems.CHAIN_TROLLEY, "tooltip.smarthorde.chain_trolley");
		put(ModItems.FLASHLIGHT, "tooltip.smarthorde.flashlight");
		put(ModItems.MINER_HELMET, "tooltip.smarthorde.miner_helmet");

		ItemTooltipCallback.EVENT.register((stack, ctx, flag, lines) -> {
			String[] keys = TOOLTIPS.get(stack.getItem());
			if (keys == null) return;
			for (String key : keys) {
				lines.add(Component.translatable(key));
			}
		});
	}

	private static void put(Item item, String... keys) {
		TOOLTIPS.put(item, keys);
	}
}
