package dev.e3ddd.gustline.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.e3ddd.gustline.Gustline;
import dev.e3ddd.gustline.GustlineConfig;
import dev.e3ddd.gustline.storm.StormCell;
import dev.e3ddd.gustline.storm.StormKind;
import dev.e3ddd.gustline.storm.WindExposure;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

/**
 * Depth fog + batched precip streaks + wind particles. Native fog when Iris packs are active.
 */
public final class StormAtmosphere {
	private static float blendBlizzard;
	private static float blendSand;
	private static float blendWind;
	private static float blendThunder;
	private static float intensity;
	private static float smoothExposure = 1.0f;
	private static float smoothFogEnd = 256.0f;
	private static float smoothDensity;
	private static float colorR = 0.72f;
	private static float colorG = 0.72f;
	private static float colorB = 0.74f;
	private static float lightningFlash;
	private static boolean loggedFog;
	private static boolean depthFogFailed;
	private static boolean loggedDepthFogFailure;

	private StormAtmosphere() {
	}

	public static void register() {
		WorldRenderEvents.AFTER_SETUP.register(StormAtmosphere::applyNativeFog);
		WorldRenderEvents.AFTER_TRANSLUCENT.register(context -> {
			renderDepthFog(context);
			renderPrecipStreaks(context);
		});
		Gustline.LOGGER.info("[Gustline] StormAtmosphere fog registered");
	}

	public static float intensity() {
		return intensity;
	}

	public static float exposure() {
		return smoothExposure;
	}

	public static void tick(Minecraft client) {
		if (client.level == null || client.player == null || client.isPaused()) {
			return;
		}
		Vec3 pos = client.player.position();
		float targetBlizzard = 0;
		float targetSand = 0;
		float targetWind = 0;
		float targetThunder = 0;
		float targetIntensity = 0;
		StormKind dominant = StormKind.WINDSTORM;
		float dominantWeight = 0;
		for (StormCell cell : ClientStormView.cells()) {
			double dx = pos.x - cell.x;
			double dz = pos.z - cell.z;
			double dist = Math.sqrt(dx * dx + dz * dz);
			float edge = cell.radius + 24.0f;
			if (dist > edge) {
				continue;
			}
			float local = 1.0f - (float) (dist / edge);
			local *= local;
			targetIntensity = Math.max(targetIntensity, local);
			switch (cell.kind) {
				case BLIZZARD -> {
					targetBlizzard = Math.max(targetBlizzard, local);
					if (local >= dominantWeight) {
						dominant = StormKind.BLIZZARD;
						dominantWeight = local;
					}
				}
				case SANDSTORM -> {
					targetSand = Math.max(targetSand, local);
					if (local >= dominantWeight) {
						dominant = StormKind.SANDSTORM;
						dominantWeight = local;
					}
				}
				case WINDSTORM -> {
					targetWind = Math.max(targetWind, local);
					if (local >= dominantWeight) {
						dominant = StormKind.WINDSTORM;
						dominantWeight = local;
					}
				}
				case THUNDER -> {
					targetThunder = Math.max(targetThunder, local);
					targetWind = Math.max(targetWind, local * 0.85f);
					if (local >= dominantWeight) {
						dominant = StormKind.THUNDER;
						dominantWeight = local;
					}
				}
				case RAIN -> targetWind = Math.max(targetWind, local * 0.55f);
			}
		}
		float strengthFactor = ClientStormView.windStrength() / 10.0f;
		targetIntensity = Math.max(targetIntensity, strengthFactor * 0.2f);
		blendBlizzard = Mth.lerp(0.08f, blendBlizzard, targetBlizzard);
		blendSand = Mth.lerp(0.08f, blendSand, targetSand);
		blendWind = Mth.lerp(0.08f, blendWind, targetWind);
		blendThunder = Mth.lerp(0.08f, blendThunder, targetThunder);
		intensity = Mth.lerp(0.08f, intensity, targetIntensity);

		float rawExposure = WindExposure.exposure(client.level, client.player, ClientStormView.windX(), ClientStormView.windZ());
		smoothExposure = Mth.lerp(0.12f, smoothExposure, rawExposure);

		float targetEnd = visibilityForStrength(ClientStormView.windStrength());
		if (intensity < 0.05f || ClientStormView.windStrength() <= 2) {
			targetEnd = Math.max(targetEnd, client.options.getEffectiveRenderDistance() * 16.0f);
		}
		float exposedEnd = targetEnd;
		float shelteredEnd = Math.max(exposedEnd, 120.0f) * (1.0f + (1.0f - smoothExposure) * 3.0f);
		float fogEnd = Mth.lerp(smoothExposure, shelteredEnd, exposedEnd);
		smoothFogEnd = Mth.lerp(0.1f, smoothFogEnd, fogEnd);

		float targetDensity = intensity * Mth.clamp((ClientStormView.windStrength() - 1) / 9.0f, 0.0f, 1.0f) * smoothExposure;
		if (ClientStormView.windStrength() <= 1) {
			targetDensity *= 0.15f;
		}
		smoothDensity = Mth.lerp(0.1f, smoothDensity, targetDensity);

		float[] targetColor = colorFor(dominant, blendBlizzard, blendSand, blendWind);
		colorR = Mth.lerp(0.08f, colorR, targetColor[0]);
		colorG = Mth.lerp(0.08f, colorG, targetColor[1]);
		colorB = Mth.lerp(0.08f, colorB, targetColor[2]);

		lightningFlash *= 0.82f;
		AABB boltBox = client.player.getBoundingBox().inflate(160.0);
		for (LightningBolt bolt : client.level.getEntities(EntityType.LIGHTNING_BOLT, boltBox, e -> true)) {
			lightningFlash = Math.max(lightningFlash, 0.85f);
		}

		if (smoothExposure > 0.05f) {
			spawnParticles(client, smoothExposure * (IrisCompat.isShaderPackActive() ? 0.9f : 1.0f));
		}
	}

	static float visibilityForStrength(int strength) {
		return switch (Mth.clamp(strength, 1, 10)) {
			case 1, 2 -> 220.0f;
			case 3, 4 -> 130.0f;
			case 5, 6 -> 70.0f;
			case 7, 8 -> 34.0f;
			case 9 -> 16.0f;
			default -> 9.0f;
		};
	}

	private static float[] colorFor(StormKind dominant, float blizzard, float sand, float wind) {
		if (blizzard >= sand && blizzard >= wind && blizzard > 0.15f) {
			return new float[]{0.93f, 0.95f, 0.98f};
		}
		if (sand >= blizzard && sand >= wind && sand > 0.15f) {
			return new float[]{0.80f, 0.64f, 0.40f};
		}
		if (dominant == StormKind.THUNDER) {
			return new float[]{0.42f, 0.44f, 0.50f};
		}
		return new float[]{0.58f, 0.60f, 0.64f};
	}

	private static void applyNativeFog(WorldRenderContext context) {
		if (smoothDensity < 0.02f || Minecraft.getInstance().level == null) {
			return;
		}
		float end = smoothFogEnd;
		float start = Math.max(0.5f, end * 0.12f);
		float density = smoothDensity;
		float flash = lightningFlash;
		RenderSystem.setShaderFogStart(start);
		RenderSystem.setShaderFogEnd(Mth.lerp(density, RenderSystem.getShaderFogEnd(), end));
		float[] prev = RenderSystem.getShaderFogColor();
		float r = Mth.lerp(density * 0.9f, prev[0], colorR);
		float g = Mth.lerp(density * 0.9f, prev[1], colorG);
		float b = Mth.lerp(density * 0.9f, prev[2], colorB);
		if (flash > 0.05f) {
			r = Mth.lerp(flash, r, 0.92f);
			g = Mth.lerp(flash, g, 0.94f);
			b = Mth.lerp(flash, b, 1.0f);
		}
		// Progressive sky darkening with intensity (outdoor only via density/exposure).
		float darken = 1.0f - density * 0.35f;
		RenderSystem.setShaderFogColor(r * darken, g * darken, b * darken, prev.length > 3 ? prev[3] : 1.0f);
		RenderSystem.setShaderFogShape(FogShape.SPHERE);
	}

	private static void renderDepthFog(WorldRenderContext context) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null || client.player == null || smoothDensity < 0.02f) {
			return;
		}
		if (depthFogFailed || IrisCompat.isShaderPackActive()) {
			return;
		}
		ShaderInstance shader = GustlineShaders.stormAtmosphere();
		if (shader == null) {
			return;
		}

		float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
		float timeSec = (client.level.getGameTime() + partial) * 0.05f;
		Matrix4f projection = new Matrix4f(context.projectionMatrix());
		Matrix4f invProj = new Matrix4f(projection).invert();
		var mainTarget = client.getMainRenderTarget();
		int depthTex = mainTarget.getDepthTextureId();

		int prevActiveTex = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
		int prevTex0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
		boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
		boolean blend = GL11.glGetBoolean(GL11.GL_BLEND);
		boolean cull = GL11.glGetBoolean(GL11.GL_CULL_FACE);
		boolean depthTest = GL11.glGetBoolean(GL11.GL_DEPTH_TEST);

		float fogEnd = smoothFogEnd;
		float fogStart = Math.max(0.5f, fogEnd * 0.12f);
		float wx = ClientStormView.windX();
		float wz = ClientStormView.windZ();
		float wlen = Mth.sqrt(wx * wx + wz * wz);
		if (wlen < 1.0e-4f) {
			wx = 1.0f;
			wz = 0.0f;
			wlen = 1.0f;
		}

		float density = smoothDensity * 0.95f;
		if (lightningFlash > 0.05f) {
			density = Math.min(1.0f, density + lightningFlash * 0.15f);
		}

		try {
			RenderSystem.enableBlend();
			RenderSystem.blendFuncSeparate(
					GlStateManager.SourceFactor.SRC_ALPHA,
					GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
					GlStateManager.SourceFactor.ONE,
					GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA
			);
			RenderSystem.disableDepthTest();
			RenderSystem.depthMask(false);
			RenderSystem.disableCull();

			RenderSystem.setShader(GustlineShaders::stormAtmosphere);
			setMatrix(shader, "InvProjMat", invProj);
			setFloat2(shader, "StormScreenSize", (float) mainTarget.width, (float) mainTarget.height);
			setFloat(shader, "TimeSec", timeSec);
			setFloat(shader, "StormFogStart", fogStart);
			setFloat(shader, "StormFogEnd", fogEnd);
			setFloat(shader, "Density", density);
			float fr = Mth.lerp(lightningFlash, colorR, 0.9f);
			float fg = Mth.lerp(lightningFlash, colorG, 0.92f);
			float fb = Mth.lerp(lightningFlash, colorB, 1.0f);
			setFloat3(shader, "StormFogColor", fr, fg, fb);
			setFloat2(shader, "WindDir", wx / wlen, wz / wlen);

			shader.apply();
			bindDepth(shader, depthTex);
			drawFullscreen();
			shader.clear();

			if (!loggedFog) {
				Gustline.LOGGER.info("[Gustline] Storm atmosphere depth fog active");
				loggedFog = true;
			}
		} catch (RuntimeException ex) {
			depthFogFailed = true;
			if (!loggedDepthFogFailure) {
				Gustline.LOGGER.warn("[Gustline] Storm atmosphere depth fog failed — using native fog fallback", ex);
				loggedDepthFogFailure = true;
			}
		} finally {
			if (cull) {
				RenderSystem.enableCull();
			} else {
				RenderSystem.disableCull();
			}
			RenderSystem.defaultBlendFunc();
			if (blend) {
				RenderSystem.enableBlend();
			} else {
				RenderSystem.disableBlend();
			}
			RenderSystem.depthMask(depthMask);
			if (depthTest) {
				RenderSystem.enableDepthTest();
			} else {
				RenderSystem.disableDepthTest();
			}
			GL13.glActiveTexture(GL13.GL_TEXTURE0);
			GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex0);
			GL13.glActiveTexture(prevActiveTex);
		}
	}

	/** Batched precip/dust streak quads — no custom shader uniforms. */
	private static void renderPrecipStreaks(WorldRenderContext context) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null || client.player == null) {
			return;
		}
		float exposure = smoothExposure;
		if (exposure < 0.08f || intensity < 0.05f) {
			return;
		}
		float blizzardW = blendBlizzard;
		float sandW = blendSand;
		float rainW = Math.max(blendWind, blendThunder);
		// Keep outdoor precip active during strength-driven storms / transitions.
		if (blizzardW < 0.05f && sandW < 0.05f && rainW < 0.05f) {
			rainW = Math.max(0.2f, intensity * 0.65f);
		}
		float modeWeight = Math.max(blizzardW, Math.max(sandW, rainW));
		if (modeWeight < 0.05f) {
			return;
		}

		float strength = ClientStormView.windStrength() / 10.0f;
		int quality = GustlineConfig.stormVisualQuality;
		int limit = Math.min(GustlineConfig.stormRainStreakLimit, 40 + quality * 40);
		int count = Math.round(limit * intensity * exposure * (0.35f + strength) * Math.max(0.35f, modeWeight));
		if (count <= 0) {
			return;
		}

		float wx = ClientStormView.windX();
		float wz = ClientStormView.windZ();
		float wlen = Mth.sqrt(wx * wx + wz * wz);
		float nx = wlen > 1.0e-4f ? wx / wlen : 1.0f;
		float nz = wlen > 1.0e-4f ? wz / wlen : 0.0f;
		Vec3 cam = context.camera().getPosition();
		float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
		long seed = client.level.getGameTime();

		boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
		boolean blend = GL11.glGetBoolean(GL11.GL_BLEND);
		boolean cull = GL11.glGetBoolean(GL11.GL_CULL_FACE);
		PoseStack pose = context.matrixStack();
		boolean pushed = false;
		try {
			RenderSystem.enableBlend();
			RenderSystem.defaultBlendFunc();
			RenderSystem.disableCull();
			RenderSystem.depthMask(false);
			RenderSystem.setShader(GameRenderer::getPositionColorShader);
			pose.pushPose();
			pushed = true;
			pose.translate(-cam.x, -cam.y, -cam.z);
			Matrix4f mat = pose.last().pose();
			BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
			int written = 0;

			for (int layer = 0; layer < 3; layer++) {
				int layerCount = count / 3 + (layer == 0 ? count % 3 : 0);
				float layerDist = 6.0f + layer * 9.0f;
				float alphaScale = (0.55f - layer * 0.12f) * exposure;
				for (int i = 0; i < layerCount; i++) {
					int h = Long.hashCode(seed * 31L + i * 17L + layer * 97L);
					java.util.Random local = new java.util.Random(h);
					double px = cam.x + (local.nextDouble() - 0.5) * layerDist * 2.4;
					double py = cam.y + local.nextDouble() * 14.0 + 1.0;
					double pz = cam.z + (local.nextDouble() - 0.5) * layerDist * 2.4;
					float fall = (float) ((seed * 0.35 + i * 1.7 + partial) % 12.0);
					py -= fall * (0.35f + strength * 0.45f);

					if (blizzardW >= sandW && blizzardW >= rainW && blizzardW > 0.05f) {
						float len = 0.9f + strength * 1.4f;
						float thick = 0.04f + strength * 0.03f;
						int a = Math.max(8, Math.round(180 * alphaScale * Math.max(0.25f, blizzardW)));
						written += streak(buffer, mat, px, py, pz, nx * len, 0.05, nz * len, thick, 235, 240, 255, a);
					} else if (sandW >= blizzardW && sandW >= rainW && sandW > 0.05f) {
						float len = 1.2f + strength * 1.8f;
						float thick = 0.08f + strength * 0.06f;
						int a = Math.max(8, Math.round(150 * alphaScale * Math.max(0.25f, sandW)));
						written += streak(buffer, mat, px, py, pz, nx * len, 0.02, nz * len, thick, 196, 150, 90, a);
					} else {
						float len = 1.4f + strength * 2.2f;
						float thick = 0.025f + strength * 0.02f;
						float tiltY = -len * (0.55f + strength * 0.25f);
						int a = Math.max(8, Math.round(160 * alphaScale * Math.max(0.25f, rainW)));
						written += streak(buffer, mat, px, py, pz, nx * len * 0.55f, tiltY, nz * len * 0.55f, thick, 170, 185, 210, a);
					}
				}
			}

			// Mojmap MeshData build() returns null when empty (Yarn endNullable equivalent).
			var mesh = buffer.build();
			if (mesh != null && written > 0) {
				BufferUploader.drawWithShader(mesh);
			}
		} finally {
			if (pushed) {
				pose.popPose();
			}
			RenderSystem.depthMask(depthMask);
			if (cull) {
				RenderSystem.enableCull();
			} else {
				RenderSystem.disableCull();
			}
			if (blend) {
				RenderSystem.enableBlend();
			} else {
				RenderSystem.disableBlend();
			}
		}
	}

	/** @return 1 if a quad was written, otherwise 0 */
	private static int streak(BufferBuilder buffer, Matrix4f mat,
							  double x, double y, double z,
							  double dx, double dy, double dz,
							  float thick, int r, int g, int b, int a) {
		if (a <= 4) {
			return 0;
		}
		double lx = -dz;
		double lz = dx;
		double llen = Math.sqrt(lx * lx + lz * lz);
		if (llen < 1.0e-4) {
			lx = thick;
			lz = 0.0;
		} else {
			lx = lx / llen * thick;
			lz = lz / llen * thick;
		}
		float rf = r / 255.0f;
		float gf = g / 255.0f;
		float bf = b / 255.0f;
		float af = a / 255.0f;
		buffer.addVertex(mat, (float) (x - lx), (float) y, (float) (z - lz)).setColor(rf, gf, bf, af);
		buffer.addVertex(mat, (float) (x + lx), (float) y, (float) (z + lz)).setColor(rf, gf, bf, af);
		buffer.addVertex(mat, (float) (x + dx + lx), (float) (y + dy), (float) (z + dz + lz)).setColor(rf, gf, bf, af * 0.35f);
		buffer.addVertex(mat, (float) (x + dx - lx), (float) (y + dy), (float) (z + dz - lz)).setColor(rf, gf, bf, af * 0.35f);
		return 1;
	}

	private static void drawFullscreen() {
		BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
		buffer.addVertex(-1.0f, -1.0f, 0.0f);
		buffer.addVertex(1.0f, -1.0f, 0.0f);
		buffer.addVertex(1.0f, 1.0f, 0.0f);
		buffer.addVertex(-1.0f, 1.0f, 0.0f);
		BufferUploader.draw(buffer.buildOrThrow());
	}

	private static void bindDepth(ShaderInstance shader, int depthTex) {
		int program = shader.getId();
		int loc = GL20.glGetUniformLocation(program, "DiffuseDepthSampler");
		if (loc >= 0) {
			GL13.glActiveTexture(GL13.GL_TEXTURE0);
			GL11.glBindTexture(GL11.GL_TEXTURE_2D, depthTex);
			GL20.glUniform1i(loc, 0);
		}
	}

	private static void setMatrix(ShaderInstance shader, String name, Matrix4f matrix) {
		var uniform = shader.getUniform(name);
		if (uniform != null) {
			uniform.set(matrix);
		}
	}

	private static void setFloat(ShaderInstance shader, String name, float value) {
		var uniform = shader.getUniform(name);
		if (uniform != null) {
			uniform.set(value);
		}
	}

	private static void setFloat2(ShaderInstance shader, String name, float x, float y) {
		var uniform = shader.getUniform(name);
		if (uniform != null) {
			uniform.set(x, y);
		}
	}

	private static void setFloat3(ShaderInstance shader, String name, float x, float y, float z) {
		var uniform = shader.getUniform(name);
		if (uniform != null) {
			uniform.set(x, y, z);
		}
	}

	private static void spawnParticles(Minecraft client, float exposure) {
		if (intensity < 0.05f || exposure < 0.05f) {
			return;
		}
		RandomSource random = client.level.getRandom();
		int quality = GustlineConfig.stormVisualQuality;
		int limit = Math.min(GustlineConfig.stormParticleLimit, 16 + quality * 28);
		float strength = ClientStormView.windStrength() / 10.0f;
		int count = Math.round(limit * intensity * exposure * (0.5f + strength));
		Vec3 player = client.player.position();
		float wx = ClientStormView.windX();
		float wz = ClientStormView.windZ();
		for (int i = 0; i < count; i++) {
			double x = player.x + (random.nextDouble() - 0.5) * 32.0;
			double y = player.y + random.nextDouble() * 12.0 + 0.5;
			double z = player.z + (random.nextDouble() - 0.5) * 32.0;
			if (blendBlizzard > 0.15f && random.nextFloat() < blendBlizzard) {
				client.level.addParticle(ParticleTypes.SNOWFLAKE, x, y, z, wx * (3.5 + strength * 4.0), -0.02, wz * (3.5 + strength * 4.0));
			} else if (blendSand > 0.15f && random.nextFloat() < blendSand) {
				client.level.addParticle(
						new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.SAND.defaultBlockState()),
						x, y, z, wx * (3.2 + strength * 3.5), 0.03, wz * (3.2 + strength * 3.5)
				);
				if (random.nextFloat() < 0.35f) {
					client.level.addParticle(ParticleTypes.CLOUD, x, y + 1.0, z, wx * 2.0, 0.02, wz * 2.0);
				}
			} else if (blendWind > 0.12f || blendThunder > 0.12f) {
				if (random.nextFloat() < 0.4f) {
					client.level.addParticle(ParticleTypes.CLOUD, x, y + 2.0, z, wx * 1.8, 0.015, wz * 1.8);
				}
				if (random.nextFloat() < 0.35f) {
					client.level.addParticle(ParticleTypes.CHERRY_LEAVES, x, y, z, wx * (2.2 + strength * 2.0), -0.03, wz * (2.2 + strength * 2.0));
				}
				if (random.nextFloat() < 0.55f) {
					client.level.addParticle(ParticleTypes.RAIN, x, y + 5.0, z, wx * 1.4, -0.7 - strength * 0.4, wz * 1.4);
				}
			}
		}
	}
}
