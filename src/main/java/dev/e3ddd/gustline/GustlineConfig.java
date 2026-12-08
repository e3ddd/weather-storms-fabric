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
	public static float sirenVolumePercent = 1.0f;
	public static int sirenCheckIntervalTicks = 20;
	public static int sirenDeactivationDelaySeconds = 3;
	public static double sirenDangerRadius = 100.0;
	public static double portableDetectorRadius = 128.0;
	public static boolean portableDetectorAudio = true;
	public static int portableDetectorSyncTicks = 10;

	public static boolean windPhysicsEnabled = true;
	public static boolean treeDamageEnabled = true;
	public static boolean structuralDamageEnabled = true;
	public static boolean structuralDebugLog = true;
	public static int windMaxBlocksPerTick = 64;
	public static int treeMinStrength = 4;
	public static float treeBaseChance = 0.028f;
	public static int treeCooldownTicks = 40;
	public static int structuralMinStrengthLoose = 8;
	public static int structuralMinStrengthWeak = 9;
	public static int structuralMinStrengthPlanks = 10;
	public static int structuralDamageIntervalTicks = 10;
	public static int structuralSampleAttempts = 36;
	public static int structuralMaxDebris = 32;
	public static int structuralEvalCooldownTicks = 12;
	public static float structuralLooseChance = 0.62f;
	public static float structuralWeakChance = 0.55f;
	public static float structuralPlankChance = 0.22f;
	public static int stormParticleLimit = 96;
	public static int stormVisualQuality = 2;
	public static int stormRainStreakLimit = 120;

	public static float tornadoBaseChance = 0.012f;
	public static int tornadoCheckIntervalTicks = 40;
	public static int tornadoSpawnCooldownTicks = 20 * 45;
	public static int tornadoMaxPerCell = 2;
	public static double tornadoMinSeparation = 48.0;
	public static float tornadoMultClear = 0.1f;
	public static float tornadoMultRain = 1.0f;
	public static float tornadoMultThunder = 2.0f;
	public static float tornadoMultStrengthLow = 3.0f;
	public static float tornadoMultStrengthMid = 5.0f;
	public static float tornadoMultStrengthHigh = 10.0f;
	public static float tornadoMultStrength9 = 15.0f;
	public static float tornadoMultStrength10 = 25.0f;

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
		sirenDeactivationDelaySeconds = Math.max(0, (int) migrateDouble(props, "sirenDeactivationDelaySeconds", 3, 10));
		sirenDangerRadius = Math.max(8.0, readDouble(props, "sirenDangerRadius", 100.0));
		portableDetectorRadius = Math.max(16.0, readDouble(props, "portableDetectorRadius", 128.0));
		portableDetectorAudio = readBool(props, "portableDetectorAudio", true);
		portableDetectorSyncTicks = Math.max(5, (int) readDouble(props, "portableDetectorSyncTicks", 10));
		if (sirenDangerRadius > sirenDetectionRadius) {
			sirenDangerRadius = sirenDetectionRadius;
		}
		windPhysicsEnabled = readBool(props, "windPhysicsEnabled", true);
		treeDamageEnabled = readBool(props, "treeDamageEnabled", true);
		structuralDamageEnabled = readBool(props, "structuralDamageEnabled", true);
		structuralDebugLog = readBool(props, "structuralDebugLog", true);
		windMaxBlocksPerTick = Math.max(1, (int) migrateDouble(props, "windMaxBlocksPerTick", 64, 24));
		treeMinStrength = Mth.clamp((int) readDouble(props, "treeMinStrength", 4), 1, 10);
		treeBaseChance = (float) Mth.clamp(readDouble(props, "treeBaseChance", 0.028), 0.0, 1.0);
		treeCooldownTicks = Math.max(1, (int) readDouble(props, "treeCooldownTicks", 40));
		structuralMinStrengthLoose = Mth.clamp((int) readDouble(props, "structuralMinStrengthLoose", 8), 1, 10);
		structuralMinStrengthWeak = Mth.clamp((int) readDouble(props, "structuralMinStrengthWeak", 9), 1, 10);
		structuralMinStrengthPlanks = Mth.clamp((int) readDouble(props, "structuralMinStrengthPlanks", 10), 1, 10);
		structuralDamageIntervalTicks = Math.max(5, (int) migrateDouble(props, "structuralDamageIntervalTicks", 10, 20));
		structuralSampleAttempts = Math.max(1, (int) migrateDouble(props, "structuralSampleAttempts", 36, 8));
		structuralMaxDebris = Math.max(1, (int) migrateDouble(props, "structuralMaxDebris", 32, 12));
		structuralEvalCooldownTicks = Math.max(5, (int) migrateDouble(props, "structuralEvalCooldownTicks", 12, 40));
		structuralLooseChance = (float) Mth.clamp(migrateDouble(props, "structuralLooseChance", 0.62, 0.22), 0.0, 1.0);
		structuralWeakChance = (float) Mth.clamp(migrateDouble(props, "structuralWeakChance", 0.55, 0.14), 0.0, 1.0);
		structuralPlankChance = (float) Mth.clamp(migrateDouble(props, "structuralPlankChance", 0.22, 0.05), 0.0, 1.0);
		stormParticleLimit = Math.max(8, (int) migrateDouble(props, "stormParticleLimit", 96, 48));
		stormVisualQuality = Mth.clamp((int) readDouble(props, "stormVisualQuality", 2), 0, 2);
		stormRainStreakLimit = Math.max(16, (int) readDouble(props, "stormRainStreakLimit", 120));
		tornadoBaseChance = (float) Mth.clamp(readDouble(props, "tornadoBaseChance", 0.012), 0.0, 1.0);
		tornadoCheckIntervalTicks = Math.max(10, (int) readDouble(props, "tornadoCheckIntervalTicks", 40));
		tornadoSpawnCooldownTicks = Math.max(20, (int) readDouble(props, "tornadoSpawnCooldownTicks", 20 * 45));
		tornadoMaxPerCell = Math.max(1, (int) readDouble(props, "tornadoMaxPerCell", 2));
		tornadoMinSeparation = Math.max(8.0, readDouble(props, "tornadoMinSeparation", 48.0));
		tornadoMultClear = (float) readDouble(props, "tornadoMultClear", 0.1);
		tornadoMultRain = (float) readDouble(props, "tornadoMultRain", 1.0);
		tornadoMultThunder = (float) readDouble(props, "tornadoMultThunder", 2.0);
		tornadoMultStrengthLow = (float) readDouble(props, "tornadoMultStrengthLow", 3.0);
		tornadoMultStrengthMid = (float) readDouble(props, "tornadoMultStrengthMid", 5.0);
		tornadoMultStrengthHigh = (float) readDouble(props, "tornadoMultStrengthHigh", 10.0);
		tornadoMultStrength9 = (float) readDouble(props, "tornadoMultStrength9", 15.0);
		tornadoMultStrength10 = (float) readDouble(props, "tornadoMultStrength10", 25.0);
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
		props.setProperty("sirenDangerRadius", Double.toString(sirenDangerRadius));
		props.setProperty("portableDetectorRadius", Double.toString(portableDetectorRadius));
		props.setProperty("portableDetectorAudio", Boolean.toString(portableDetectorAudio));
		props.setProperty("portableDetectorSyncTicks", Integer.toString(portableDetectorSyncTicks));
		props.setProperty("windPhysicsEnabled", Boolean.toString(windPhysicsEnabled));
		props.setProperty("treeDamageEnabled", Boolean.toString(treeDamageEnabled));
		props.setProperty("structuralDamageEnabled", Boolean.toString(structuralDamageEnabled));
		props.setProperty("structuralDebugLog", Boolean.toString(structuralDebugLog));
		props.setProperty("windMaxBlocksPerTick", Integer.toString(windMaxBlocksPerTick));
		props.setProperty("treeMinStrength", Integer.toString(treeMinStrength));
		props.setProperty("treeBaseChance", Float.toString(treeBaseChance));
		props.setProperty("treeCooldownTicks", Integer.toString(treeCooldownTicks));
		props.setProperty("structuralMinStrengthLoose", Integer.toString(structuralMinStrengthLoose));
		props.setProperty("structuralMinStrengthWeak", Integer.toString(structuralMinStrengthWeak));
		props.setProperty("structuralMinStrengthPlanks", Integer.toString(structuralMinStrengthPlanks));
		props.setProperty("structuralDamageIntervalTicks", Integer.toString(structuralDamageIntervalTicks));
		props.setProperty("structuralSampleAttempts", Integer.toString(structuralSampleAttempts));
		props.setProperty("structuralMaxDebris", Integer.toString(structuralMaxDebris));
		props.setProperty("structuralEvalCooldownTicks", Integer.toString(structuralEvalCooldownTicks));
		props.setProperty("structuralLooseChance", Float.toString(structuralLooseChance));
		props.setProperty("structuralWeakChance", Float.toString(structuralWeakChance));
		props.setProperty("structuralPlankChance", Float.toString(structuralPlankChance));
		props.setProperty("stormParticleLimit", Integer.toString(stormParticleLimit));
		props.setProperty("stormVisualQuality", Integer.toString(stormVisualQuality));
		props.setProperty("stormRainStreakLimit", Integer.toString(stormRainStreakLimit));
		props.setProperty("tornadoBaseChance", Float.toString(tornadoBaseChance));
		props.setProperty("tornadoCheckIntervalTicks", Integer.toString(tornadoCheckIntervalTicks));
		props.setProperty("tornadoSpawnCooldownTicks", Integer.toString(tornadoSpawnCooldownTicks));
		props.setProperty("tornadoMaxPerCell", Integer.toString(tornadoMaxPerCell));
		props.setProperty("tornadoMinSeparation", Double.toString(tornadoMinSeparation));
		props.setProperty("tornadoMultClear", Float.toString(tornadoMultClear));
		props.setProperty("tornadoMultRain", Float.toString(tornadoMultRain));
		props.setProperty("tornadoMultThunder", Float.toString(tornadoMultThunder));
		props.setProperty("tornadoMultStrengthLow", Float.toString(tornadoMultStrengthLow));
		props.setProperty("tornadoMultStrengthMid", Float.toString(tornadoMultStrengthMid));
		props.setProperty("tornadoMultStrengthHigh", Float.toString(tornadoMultStrengthHigh));
		props.setProperty("tornadoMultStrength9", Float.toString(tornadoMultStrength9));
		props.setProperty("tornadoMultStrength10", Float.toString(tornadoMultStrength10));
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

	private static boolean readBool(Properties props, String key, boolean fallback) {
		String raw = props.getProperty(key);
		if (raw == null || raw.isBlank()) {
			return fallback;
		}
		return Boolean.parseBoolean(raw.trim());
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
