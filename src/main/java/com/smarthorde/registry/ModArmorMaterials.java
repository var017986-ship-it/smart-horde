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
