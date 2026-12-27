package com.smarthorde.registry;

import com.smarthorde.SmartHordeMod;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;

import java.util.Map;

public final class ModArmorMaterials {
	public static final ResourceKey<EquipmentAsset> OBSIDIAN_ASSET =
			ResourceKey.create(EquipmentAssets.ROOT_ID, SmartHordeMod.id("obsidian"));
	public static final ResourceKey<EquipmentAsset> MINER_ASSET =
			ResourceKey.create(EquipmentAssets.ROOT_ID, SmartHordeMod.id("miner"));
	public static final ResourceKey<EquipmentAsset> MAGMA_ASSET =
			ResourceKey.create(EquipmentAssets.ROOT_ID, SmartHordeMod.id("magma"));
	public static final ResourceKey<EquipmentAsset> STARK_ASSET =
			ResourceKey.create(EquipmentAssets.ROOT_ID, SmartHordeMod.id("stark"));
	public static final ResourceKey<EquipmentAsset> METEOR_ASSET =
			ResourceKey.create(EquipmentAssets.ROOT_ID, SmartHordeMod.id("meteor"));

	// Meteorite Armor: forged from fallen 3D Meteors! 30 armor, 4.2 toughness, fire-immune & Resistance I at full set!
	public static final ArmorMaterial METEOR = new ArmorMaterial(
			48,
			Map.of(
					ArmorType.HELMET, 5,
					ArmorType.CHESTPLATE, 11,
					ArmorType.LEGGINGS, 8,
					ArmorType.BOOTS, 6,
					ArmorType.BODY, 14
			),
			18,
			SoundEvents.ARMOR_EQUIP_NETHERITE,
			4.2f,
			0.20f,
			ItemTags.REPAIRS_NETHERITE_ARMOR,
			METEOR_ASSET
	);

	// Stark Mark-85 Exo-Armor: 28 total armor, toughness 4.0, no slowness, full set grants 100 HP + flight + missiles + Nuke!
	public static final ArmorMaterial STARK = new ArmorMaterial(
			45,
			Map.of(
					ArmorType.HELMET, 4,
					ArmorType.CHESTPLATE, 10,
					ArmorType.LEGGINGS, 8,
					ArmorType.BOOTS, 6,
					ArmorType.BODY, 13
			),
			18,
			SoundEvents.ARMOR_EQUIP_NETHERITE,
			4.0f,
			0.20f,
			ItemTags.REPAIRS_NETHERITE_ARMOR,
			STARK_ASSET
	);

	// Magma Worm Scale Armor: stronger than Diamond, no slowness, full fire resistance at 3+ pcs!
	public static final ArmorMaterial MAGMA = new ArmorMaterial(
			42,
			Map.of(
					ArmorType.HELMET, 4,
					ArmorType.CHESTPLATE, 9,
					ArmorType.LEGGINGS, 7,
					ArmorType.BOOTS, 4,
					ArmorType.BODY, 11
			),
			15,
			SoundEvents.ARMOR_EQUIP_NETHERITE,
			3.0f,
			0.10f,
			ItemTags.REPAIRS_NETHERITE_ARMOR,
			MAGMA_ASSET
	);

	// Miner's Helmet with built-in dynamic headlamp!
	public static final ArmorMaterial MINER = new ArmorMaterial(
			24,
			Map.of(
					ArmorType.HELMET, 3,
					ArmorType.CHESTPLATE, 6,
					ArmorType.LEGGINGS, 5,
					ArmorType.BOOTS, 2,
					ArmorType.BODY, 6
			),
			10,
			SoundEvents.ARMOR_EQUIP_IRON,
			0.5f,
			0.0f,
			ItemTags.REPAIRS_IRON_ARMOR,
			MINER_ASSET
	);

	// MASSIVE Juggernaut protection (29 total armor vs Netherite 20, toughness 4.5, 1.0 full knockback resist!)
	public static final ArmorMaterial OBSIDIAN = new ArmorMaterial(
			52, // huge durability multiplier (heavier & tougher than Netherite 37!)
			Map.of(
					ArmorType.HELMET, 5,
					ArmorType.CHESTPLATE, 11,
					ArmorType.LEGGINGS, 8,
					ArmorType.BOOTS, 5,
					ArmorType.BODY, 14
			),
			12,
			SoundEvents.ARMOR_EQUIP_NETHERITE,
			4.5f,
			0.25f, // 25% knockback resist per piece -> 100% immune to knockback in full set!
			ItemTags.REPAIRS_NETHERITE_ARMOR,
			OBSIDIAN_ASSET
	);

	private ModArmorMaterials() {
	}
}
