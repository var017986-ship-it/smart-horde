package com.smarthorde.registry;

import com.smarthorde.SmartHordeMod;
import com.smarthorde.block.BioIncubatorBlock;
import com.smarthorde.block.LimbBenchBlock;
import com.smarthorde.block.LimbBlock;
import com.smarthorde.block.VehicleSeatBlock;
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

	public static final Block VEHICLE_SEAT_BLOCK = register(
			"vehicle_seat_block",
			new VehicleSeatBlock(BlockBehaviour.Properties.of()
					.setId(ResourceKey.create(Registries.BLOCK, SmartHordeMod.id("vehicle_seat_block")))
					.strength(2.5f, 6.0f)
					.sound(SoundType.METAL)
					.noOcclusion())
	);

	public static final Block TIRE_BLOCK = register(
			"tire_block",
			new Block(BlockBehaviour.Properties.of()
					.setId(ResourceKey.create(Registries.BLOCK, SmartHordeMod.id("tire_block")))
					.strength(2.5f, 6.0f)
					.sound(SoundType.METAL)
					.noOcclusion())
	);

	public static final Block DRILL_BLOCK = register(
			"drill_block",
			new Block(BlockBehaviour.Properties.of()
					.setId(ResourceKey.create(Registries.BLOCK, SmartHordeMod.id("drill_block")))
					.strength(3.5f, 8.0f)
					.sound(SoundType.METAL))
	);

	public static final Block PONTOON_BLOCK = register(
			"pontoon_block",
			new Block(BlockBehaviour.Properties.of()
					.setId(ResourceKey.create(Registries.BLOCK, SmartHordeMod.id("pontoon_block")))
					.strength(2.5f, 6.0f)
					.sound(SoundType.METAL))
	);

	public static final Block ENGINE_BLOCK = register(
			"engine_block",
			new Block(BlockBehaviour.Properties.of()
					.setId(ResourceKey.create(Registries.BLOCK, SmartHordeMod.id("engine_block")))
					.strength(3.0f, 8.0f)
					.sound(SoundType.METAL)
					.noOcclusion())
	);

	public static final Block BIO_INCUBATOR = register(
			"bio_incubator",
			new BioIncubatorBlock(BlockBehaviour.Properties.of()
					.setId(ResourceKey.create(Registries.BLOCK, SmartHordeMod.id("bio_incubator")))
					.strength(3.5f, 9.0f)
					.sound(SoundType.GLASS)
					.noOcclusion())
	);

	public static final Item LIMB_BLOCK_ITEM = registerBlockItem("limb_block", LIMB_BLOCK);
	public static final Item LIMB_BENCH_ITEM = registerBlockItem("limb_bench", LIMB_BENCH);
	public static final Item VEHICLE_SEAT_BLOCK_ITEM = registerBlockItem("vehicle_seat_block", VEHICLE_SEAT_BLOCK);
	public static final Item TIRE_BLOCK_ITEM = registerBlockItem("tire_block", TIRE_BLOCK);
	public static final Item DRILL_BLOCK_ITEM = registerBlockItem("drill_block", DRILL_BLOCK);
	public static final Item PONTOON_BLOCK_ITEM = registerBlockItem("pontoon_block", PONTOON_BLOCK);
	public static final Item ENGINE_BLOCK_ITEM = registerBlockItem("engine_block", ENGINE_BLOCK);
	public static final Item BIO_INCUBATOR_ITEM = registerBlockItem("bio_incubator", BIO_INCUBATOR);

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
