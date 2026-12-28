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
	public static final SoundEvent MIMIC_EMERGE = register("entity.mimic.emerge");
	public static final SoundEvent MIMIC_CHASE = register("entity.mimic.chase");
	public static final SoundEvent MIMIC_LUNGE = register("entity.mimic.lunge");
	public static final SoundEvent BLIZZARD_WIND = register("weather.blizzard_wind");
	public static final SoundEvent TORNADO_WIND = register("weather.tornado_wind");
	public static final SoundEvent METEOR_WHISTLE = register("weather.meteor_whistle");
	public static final SoundEvent WAR_HORN = register("event.war_horn");
	public static final SoundEvent SYMBIOTE_BOSS_ROAR = register("entity.symbiote.boss_roar");
	public static final SoundEvent SCORN_RAILGUN = register("ability.scorn.railgun");
	public static final SoundEvent KNULL_AWAKENING = register("event.knull.awakening");
	public static final SoundEvent MUSIC_ARCADE_PLAZA = register("music.arcade.plaza");
	public static final SoundEvent MUSIC_ARCADE_RACE = register("music.arcade.race");
	public static final SoundEvent MUSIC_ARCADE_BATTLE = register("music.arcade.battle");
	public static final SoundEvent MUSIC_ARCADE_TNT = register("music.arcade.tnt");

	private static SoundEvent register(String path) {
		Identifier id = SmartHordeMod.id(path);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	public static void init() {
		// Triggers static field registration
	}
}
