package dev.e3ddd.gustline.client;

import dev.e3ddd.gustline.Gustline;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Optional Iris detection via reflection — no hard dependency.
 */
public final class IrisCompat {
	private static final boolean IRIS_LOADED = FabricLoader.getInstance().isModLoaded("iris");
	private static Boolean lastPackActive;
	private static boolean loggedFallback;

	private IrisCompat() {
	}

	public static boolean isIrisLoaded() {
		return IRIS_LOADED;
	}

	/** True when an Iris shader pack is currently in use. */
	public static boolean isShaderPackActive() {
		if (!IRIS_LOADED) {
			return false;
		}
		try {
			Class<?> apiClass = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			Object api = apiClass.getMethod("getInstance").invoke(null);
			boolean active = Boolean.TRUE.equals(apiClass.getMethod("isShaderPackInUse").invoke(api));
			if (lastPackActive == null || lastPackActive != active) {
				Gustline.LOGGER.info("[Gustline] Iris shader pack active={}", active);
				lastPackActive = active;
				if (!active) {
					loggedFallback = false;
				}
			}
			return active;
		} catch (Throwable t) {
			return false;
		}
	}

	public static boolean shouldUseVolumetricTornado() {
		return !isShaderPackActive();
	}

	public static void logFallbackOnce() {
		if (!loggedFallback) {
			Gustline.LOGGER.info("[Gustline] Iris shader pack active — using particle tornado fallback");
			loggedFallback = true;
		}
	}
}
