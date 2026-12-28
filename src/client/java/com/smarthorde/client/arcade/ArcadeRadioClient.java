package com.smarthorde.client.arcade;

import com.smarthorde.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

import java.util.List;

/**
 * Client-side looping Arcade Music Radio controller:
 *  - Plays 4 original synthesized arcade tracks seamlessly in a loop (Attenuation.NONE)
 *  - Automatically adapts to the active arcade mode (Plaza / Pig Race / Duel & Siege / TNT Run)
 *  - Lets the player switch track, pause, adjust volume, or pin any favorite track anytime via [N] or /radio!
 */
public final class ArcadeRadioClient {
	public record Track(String id, String titleRu, String styleRu, SoundEvent sound) {}

	public static final List<Track> TRACKS = List.of(
			new Track("plaza", "Неоновая Площадь", "Synthwave • 112 BPM", ModSounds.MUSIC_ARCADE_PLAZA),
			new Track("race", "Турбо-Гонка", "Eurobeat • 152 BPM", ModSounds.MUSIC_ARCADE_RACE),
			new Track("battle", "Арена Гладиаторов", "Боевой Synth-Rock • 134 BPM", ModSounds.MUSIC_ARCADE_BATTLE),
			new Track("tnt", "Тротиловый Драйв", "Chiptune Rush • 160 BPM", ModSounds.MUSIC_ARCADE_TNT)
	);

	private static final float[] VOLUME_STEPS = {0.25f, 0.50f, 0.75f, 1.00f};

	private static LoopingRadioSound activeSound;
	private static String currentTrackId = "";
	private static boolean muted = false;
	private static boolean autoSwitch = true;
	private static boolean manualPinned = false;
	private static int volumeIdx = 1; // 50% default (pleasant background level)

	private ArcadeRadioClient() {}

	public static String getCurrentTrackId() { return currentTrackId; }
	public static boolean isMuted() { return muted; }
	public static boolean isAutoSwitch() { return autoSwitch; }
	public static float getVolume() { return VOLUME_STEPS[volumeIdx]; }
	public static int getVolumePercent() { return Math.round(VOLUME_STEPS[volumeIdx] * 100.0f); }

	public static Track getCurrentTrack() {
		for (Track t : TRACKS) {
			if (t.id().equals(currentTrackId)) return t;
		}
		return null;
	}

	/** Called when the server signals a context change (entering Plaza, Race, Duel/Siege, TNT Run, or leaving). */
	public static void onContextTrack(String trackId) {
		Minecraft mc = Minecraft.getInstance();
		if ("open_radio".equals(trackId)) {
			mc.gui.setScreen(new ArcadeRadioScreen());
			return;
		}
		if ("stop".equals(trackId)) {
			if (!manualPinned) {
				stopCurrent(false);
			}
			return;
		}
		if (!autoSwitch) return;
		if (muted) {
			currentTrackId = trackId;
			return;
		}
		playTrack(trackId, false);
	}

	public static void selectTrack(String trackId) {
		muted = false;
		manualPinned = true;
		playTrack(trackId, true);
	}

	public static void nextTrack() {
		int idx = indexOf(currentTrackId);
		Track next = TRACKS.get((idx + 1) % TRACKS.size());
		selectTrack(next.id());
	}

	public static void prevTrack() {
		int idx = indexOf(currentTrackId);
		Track prev = TRACKS.get((idx - 1 + TRACKS.size()) % TRACKS.size());
		selectTrack(prev.id());
	}

	public static void toggleMute() {
		muted = !muted;
		if (muted) {
			stopCurrent(false);
			notifyPlayer("§7♪ Радио Аркады: §cВЫКЛ");
		} else {
			String id = currentTrackId.isEmpty() ? TRACKS.get(0).id() : currentTrackId;
			playTrack(id, true);
		}
	}

	public static void cycleVolume() {
		volumeIdx = (volumeIdx + 1) % VOLUME_STEPS.length;
		if (activeSound != null) {
			activeSound.setTargetVolume(getVolume());
		}
		notifyPlayer("§b♪ Громкость радио: §e" + getVolumePercent() + "%");
	}

	public static void toggleAutoSwitch() {
		autoSwitch = !autoSwitch;
		if (autoSwitch) manualPinned = false;
	}

	public static void stopAll() {
		manualPinned = false;
		stopCurrent(true);
	}

	private static void playTrack(String trackId, boolean announce) {
		Track found = null;
		for (Track t : TRACKS) {
			if (t.id().equals(trackId)) {
				found = t;
				break;
			}
		}
		if (found == null) return;
		Minecraft mc = Minecraft.getInstance();
		if (trackId.equals(currentTrackId) && activeSound != null && !activeSound.isStopped() && mc.getSoundManager().isActive(activeSound)) {
			if (announce) notifyPlayer("§b♪ Радио: §f" + found.titleRu() + " §7(" + found.styleRu() + ")");
			return;
		}
		stopCurrent(false);
		currentTrackId = trackId;
		activeSound = new LoopingRadioSound(found.sound(), getVolume());
		mc.getSoundManager().play(activeSound);
		if (announce) {
			notifyPlayer("§b♪ Радио: §f" + found.titleRu() + " §7(" + found.styleRu() + ") §8[N — сменить]");
		}
	}

	private static void stopCurrent(boolean clearId) {
		Minecraft mc = Minecraft.getInstance();
		if (activeSound != null) {
			activeSound.kill();
			mc.getSoundManager().stop(activeSound);
			activeSound = null;
		}
		if (clearId) currentTrackId = "";
	}

	private static int indexOf(String id) {
		for (int i = 0; i < TRACKS.size(); i++) {
			if (TRACKS.get(i).id().equals(id)) return i;
		}
		return -1;
	}

	private static void notifyPlayer(String msg) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			mc.player.sendOverlayMessage(Component.literal(msg));
		}
	}

	private static final class LoopingRadioSound extends AbstractTickableSoundInstance {
		private boolean killed = false;

		LoopingRadioSound(SoundEvent sound, float vol) {
			super(sound, SoundSource.RECORDS, RandomSource.create());
			this.looping = true;
			this.delay = 0;
			this.volume = vol;
			this.attenuation = SoundInstance.Attenuation.NONE;
			this.relative = true;
			this.x = 0.0;
			this.y = 0.0;
			this.z = 0.0;
		}

		void setTargetVolume(float vol) {
			this.volume = vol;
		}

		void kill() {
			this.killed = true;
			this.stop();
		}

		@Override
		public void tick() {
			Minecraft mc = Minecraft.getInstance();
			if (killed || mc.level == null || mc.player == null) {
				this.stop();
			}
		}
	}
}
