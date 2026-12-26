package com.smarthorde.registry;

import com.smarthorde.SmartHordeMod;
import com.smarthorde.block.LimbBenchBlock;
import com.smarthorde.block.LimbBlock;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

public final class ModBlocks {
	public static final Block LIMB_BLOCK = register(
			"limb_block",
			new LimbBlock(BlockBehaviour.Properties.of()
					.setId(ResourceKey.create(Registries.BLOCK, SmartHordeMod.id("limb_block")))
					.strength(2.2f, 4.0f)
					.sound(SoundType.SLIME_BLOCK))
	);

	public static final Block LIMB_BENCH = register(
			"limb_bench",
			new LimbBenchBlock(BlockBehaviour.Properties.of()
					.setId(ResourceKey.create(Registries.BLOCK, SmartHordeMod.id("limb_bench")))
					.strength(3.0f, 6.0f)
					.sound(SoundType.STONE))
	);

	public static final Item LIMB_BLOCK_ITEM = registerBlockItem("limb_block", LIMB_BLOCK);
	public static final Item LIMB_BENCH_ITEM = registerBlockItem("limb_bench", LIMB_BENCH);

	private static Block register(String name, Block block) {
		Identifier id = SmartHordeMod.id(name);
		return Registry.register(BuiltInRegistries.BLOCK, id, block);
	}

	private static Item registerBlockItem(String name, Block block) {
		Identifier id = SmartHordeMod.id(name);
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
		return Registry.register(BuiltInRegistries.ITEM, id, new BlockItem(block, new Item.Properties().setId(key).useBlockDescriptionPrefix()));
	}

	public static void init() {
		// Triggers static registration
	}
}
