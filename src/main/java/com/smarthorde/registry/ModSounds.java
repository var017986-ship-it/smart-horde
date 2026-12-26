package com.smarthorde.registry;

import com.smarthorde.SmartHordeMod;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public final class ModSounds {
	public static final SoundEvent JOHN_CENA_BLAST = register("entity.john_cena_creeper.blast");
	public static final SoundEvent STEALTH_FUSE = register("entity.creeper.stealth_fuse");
	public static final SoundEvent GIGACHAD_THEME = register("entity.gigachad_zombie.theme");
	public static final SoundEvent BONK = register("entity.bonk_doge.bonk");

	private static SoundEvent register(String path) {
		Identifier id = SmartHordeMod.id(path);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	public static void init() {
		// Triggers static field registration
	}
}
