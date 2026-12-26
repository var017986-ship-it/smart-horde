package com.smarthorde.client.update;

import com.google.gson.Gson;
import com.smarthorde.SmartHordeMod;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

public final class SmartHordeUpdater {
	public static final String VERSION_URL =
			"https://raw.githubusercontent.com/var017986-ship-it/smart-horde/main/version.json";

	private static final Gson GSON = new Gson();
	private static final AtomicBoolean CHECK_STARTED = new AtomicBoolean(false);
	private static final AtomicBoolean PROMPT_SHOWN = new AtomicBoolean(false);
	private static final AtomicBoolean HOOK_REGISTERED = new AtomicBoolean(false);

	private static volatile UpdateInfo pendingUpdate = null;

	public record UpdateInfo(String version, String downloadUrl, String sha256, String changelog) {}

	private SmartHordeUpdater() {
	}

	public static String getCurrentVersion() {
		return FabricLoader.getInstance()
				.getModContainer(SmartHordeMod.MOD_ID)
				.map(c -> c.getMetadata().getVersion().getFriendlyString())
				.orElse("0.0.0");
	}

	public static void init() {
		startBackgroundCheck();
		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			if (screen instanceof TitleScreen && pendingUpdate != null && PROMPT_SHOWN.compareAndSet(false, true)) {
				UpdateInfo info = pendingUpdate;
				client.execute(() -> client.gui.setScreen(new UpdateAvailableScreen(screen, info)));
			}
		});
	}

	private static void startBackgroundCheck() {
		if (!CHECK_STARTED.compareAndSet(false, true)) {
			return;
		}
		Thread t = new Thread(() -> {
			try {
				HttpClient http = HttpClient.newBuilder()
						.followRedirects(HttpClient.Redirect.NORMAL)
						.connectTimeout(Duration.ofSeconds(6))
						.build();
				HttpRequest req = HttpRequest.newBuilder(URI.create(VERSION_URL))
						.timeout(Duration.ofSeconds(8))
						.header("User-Agent", "SmartHorde-Updater")
						.GET()
						.build();
				HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
				if (resp.statusCode() != 200 || resp.body() == null || resp.body().isBlank()) {
					return;
				}
				UpdateInfo info = GSON.fromJson(resp.body(), UpdateInfo.class);
				if (info == null || info.version == null || info.downloadUrl == null || info.downloadUrl.isBlank()) {
					return;
				}
				String current = getCurrentVersion();
				if (isNewerVersion(info.version, current)) {
					pendingUpdate = info;
					Minecraft mc = Minecraft.getInstance();
					mc.execute(() -> {
						if (mc.gui.screen() instanceof TitleScreen && PROMPT_SHOWN.compareAndSet(false, true)) {
							mc.gui.setScreen(new UpdateAvailableScreen(mc.gui.screen(), info));
						}
					});
				}
			} catch (Exception e) {
				SmartHordeMod.LOGGER.debug("Smart Horde update check skipped: {}", e.getMessage());
			}
		}, "SmartHorde-UpdateCheck");
		t.setDaemon(true);
		t.start();
	}

	public static void dismiss() {
		pendingUpdate = null;
	}

	public static void downloadAndInstall(UpdateInfo info,
	                                      Consumer<String> onStatus,
	                                      Runnable onReady,
	                                      Consumer<String> onError) {
		Thread t = new Thread(() -> {
			try {
				onStatus.accept("§eПодключение к GitHub...");
				Path modsDir = FabricLoader.getInstance().getGameDir().resolve("mods");
				Files.createDirectories(modsDir);
				String targetName = "smarthorde-" + info.version + ".jar";
				Path targetJar = modsDir.resolve(targetName);
				Path tempFile = modsDir.resolve(targetName + ".update");

				HttpClient http = HttpClient.newBuilder()
						.followRedirects(HttpClient.Redirect.NORMAL)
						.connectTimeout(Duration.ofSeconds(10))
						.build();
				HttpRequest req = HttpRequest.newBuilder(URI.create(info.downloadUrl))
						.timeout(Duration.ofSeconds(60))
						.header("User-Agent", "SmartHorde-Updater")
						.GET()
						.build();
				HttpResponse<InputStream> resp = http.send(req, HttpResponse.BodyHandlers.ofInputStream());
				if (resp.statusCode() != 200) {
					onError.accept("§cОшибка загрузки: HTTP " + resp.statusCode());
					return;
				}

				onStatus.accept("§eСкачивание " + targetName + "...");
				MessageDigest digest = MessageDigest.getInstance("SHA-256");
				long total = 0;
				try (InputStream in = resp.body(); OutputStream out = Files.newOutputStream(tempFile)) {
					byte[] buf = new byte[16384];
					int n;
					while ((n = in.read(buf)) > 0) {
						out.write(buf, 0, n);
						digest.update(buf, 0, n);
						total += n;
					}
				}
				if (total < 10_000) {
					Files.deleteIfExists(tempFile);
					onError.accept("§cСкачанный файл слишком маленький — отмена.");
					return;
				}

				if (info.sha256 != null && !info.sha256.isBlank()) {
					onStatus.accept("§eПроверка контрольной суммы SHA-256...");
					String actual = toHex(digest.digest());
					if (!actual.equalsIgnoreCase(info.sha256.trim())) {
						Files.deleteIfExists(tempFile);
						onError.accept("§cОшибка SHA-256 — файл повреждён.");
						return;
					}
				}

				Path oldJar = findCurrentModJar().orElse(null);
				scheduleReplaceOnExit(tempFile, targetJar, oldJar);
				pendingUpdate = null;
				onReady.run();
			} catch (Exception e) {
				onError.accept("§cНе удалось скачать: " + e.getMessage());
			}
		}, "SmartHorde-UpdateDownload");
		t.setDaemon(true);
		t.start();
	}

	private static Optional<Path> findCurrentModJar() {
		Optional<ModContainer> mod = FabricLoader.getInstance().getModContainer(SmartHordeMod.MOD_ID);
		if (mod.isEmpty()) {
			return Optional.empty();
		}
		List<Path> paths = mod.get().getOrigin().getPaths();
		for (Path p : paths) {
			if (p != null && p.toString().toLowerCase().endsWith(".jar") && Files.isRegularFile(p)) {
				return Optional.of(p.toAbsolutePath());
			}
		}
		return Optional.empty();
	}

	private static void scheduleReplaceOnExit(Path tempFile, Path targetJar, Path oldJar) {
		Path absTemp = tempFile.toAbsolutePath();
		Path absTarget = targetJar.toAbsolutePath();
		Path absOld = oldJar != null ? oldJar.toAbsolutePath() : null;
		boolean removeOld = absOld != null && !absOld.equals(absTarget);

		String os = System.getProperty("os.name", "").toLowerCase();
		if (os.contains("win")) {
			if (HOOK_REGISTERED.compareAndSet(false, true)) {
				Runtime.getRuntime().addShutdownHook(new Thread(() -> {
					try {
						StringBuilder cmd = new StringBuilder();
						cmd.append("ping 127.0.0.1 -n 3 >nul & ");
						if (removeOld) {
							cmd.append("del /F /Q \"").append(absOld).append("\" >nul 2>&1 & ");
						}
						cmd.append("move /Y \"").append(absTemp).append("\" \"").append(absTarget).append("\" >nul 2>&1");
						new ProcessBuilder("cmd.exe", "/c", cmd.toString()).start();
					} catch (Exception ignored) {
					}
				}, "SmartHorde-ApplyUpdate"));
			}
		} else {
			try {
				if (removeOld) {
					Files.deleteIfExists(absOld);
				}
				Files.move(absTemp, absTarget, StandardCopyOption.REPLACE_EXISTING);
			} catch (Exception ignored) {
			}
		}
	}

	static boolean isNewerVersion(String remote, String local) {
		int[] r = parseNums(remote);
		int[] l = parseNums(local);
		int len = Math.max(r.length, l.length);
		for (int i = 0; i < len; i++) {
			int rv = i < r.length ? r[i] : 0;
			int lv = i < l.length ? l[i] : 0;
			if (rv != lv) {
				return rv > lv;
			}
		}
		return false;
	}

	private static int[] parseNums(String v) {
		String clean = v.replaceFirst("^[^0-9]*", "");
		String[] parts = clean.split("[^0-9]+");
		int[] out = new int[parts.length];
		for (int i = 0; i < parts.length; i++) {
			if (!parts[i].isEmpty()) {
				try {
					out[i] = Integer.parseInt(parts[i]);
				} catch (NumberFormatException ignored) {
				}
			}
		}
		return out;
	}

	private static String toHex(byte[] bytes) {
		char[] hex = "0123456789abcdef".toCharArray();
		char[] out = new char[bytes.length * 2];
		for (int i = 0; i < bytes.length; i++) {
			int v = bytes[i] & 0xFF;
			out[i * 2] = hex[v >>> 4];
			out[i * 2 + 1] = hex[v & 0x0F];
		}
		return new String(out);
	}
}
