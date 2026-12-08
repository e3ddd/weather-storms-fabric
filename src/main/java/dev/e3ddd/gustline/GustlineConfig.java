package dev.e3ddd.gustline;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Mth;

public final class GustlineConfig {
	public static double sirenDetectionRadius = 256.0;
	public static double sirenSoundRadius = 256.0;
	public static float sirenVolume = 4.0f;
	/** Client master slider 0–1; 1 = current maximum (sirenVolume). */
	public static float sirenVolumePercent = 1.0f;
	public static int sirenCheckIntervalTicks = 20;
	public static int sirenDeactivationDelaySeconds = 10;

	private GustlineConfig() {
	}

	public static float effectiveSirenVolume() {
		return sirenVolume * Mth.clamp(sirenVolumePercent, 0.0f, 1.0f);
	}

	public static void load() {
		Path path = configPath();
		Properties props = new Properties();
		if (Files.isRegularFile(path)) {
			try (Reader reader = Files.newBufferedReader(path)) {
				props.load(reader);
			} catch (IOException e) {
				Gustline.LOGGER.warn("Failed to read {}", path, e);
			}
		}
		sirenDetectionRadius = readDouble(props, "sirenDetectionRadius", 256.0);
		sirenSoundRadius = migrateDouble(props, "sirenSoundRadius", 256.0, 128.0);
		sirenVolume = (float) migrateDouble(props, "sirenVolume", 4.0, 1.0);
		sirenVolumePercent = (float) Mth.clamp(readDouble(props, "sirenVolumePercent", 100.0) / 100.0, 0.0, 1.0);
		sirenCheckIntervalTicks = Math.max(1, (int) readDouble(props, "sirenCheckIntervalTicks", 20));
		sirenDeactivationDelaySeconds = Math.max(0, (int) readDouble(props, "sirenDeactivationDelaySeconds", 10));
		save();
		Gustline.LOGGER.info("[Gustline] Siren audio: volume={}, percent={}, radius={}",
				sirenVolume, Math.round(sirenVolumePercent * 100.0f), sirenSoundRadius);
	}

	public static void save() {
		Path path = configPath();
		Properties props = new Properties();
		props.setProperty("sirenDetectionRadius", Double.toString(sirenDetectionRadius));
		props.setProperty("sirenSoundRadius", Double.toString(sirenSoundRadius));
		props.setProperty("sirenVolume", Float.toString(sirenVolume));
		props.setProperty("sirenVolumePercent", Integer.toString(Math.round(Mth.clamp(sirenVolumePercent, 0.0f, 1.0f) * 100.0f)));
		props.setProperty("sirenCheckIntervalTicks", Integer.toString(sirenCheckIntervalTicks));
		props.setProperty("sirenDeactivationDelaySeconds", Integer.toString(sirenDeactivationDelaySeconds));
		try {
			Files.createDirectories(path.getParent());
			try (Writer writer = Files.newBufferedWriter(path)) {
				props.store(writer, "Gustline configuration");
			}
		} catch (IOException e) {
			Gustline.LOGGER.warn("Failed to write {}", path, e);
		}
	}

	public static void setSirenVolumePercent(float percent01) {
		sirenVolumePercent = Mth.clamp(percent01, 0.0f, 1.0f);
		save();
	}

	private static Path configPath() {
		return FabricLoader.getInstance().getConfigDir().resolve("gustline.properties");
	}

	private static double migrateDouble(Properties props, String key, double newDefault, double oldDefault) {
		String raw = props.getProperty(key);
		if (raw == null || raw.isBlank()) {
			return newDefault;
		}
		try {
			double value = Double.parseDouble(raw.trim());
			if (Math.abs(value - oldDefault) < 1.0e-6) {
				return newDefault;
			}
			return value;
		} catch (NumberFormatException e) {
			return newDefault;
		}
	}

	private static double readDouble(Properties props, String key, double fallback) {
		String raw = props.getProperty(key);
		if (raw == null || raw.isBlank()) {
			return fallback;
		}
		try {
			return Double.parseDouble(raw.trim());
		} catch (NumberFormatException e) {
			return fallback;
		}
	}
}
