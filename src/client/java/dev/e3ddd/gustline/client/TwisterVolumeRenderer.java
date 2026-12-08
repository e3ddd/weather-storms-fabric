package dev.e3ddd.gustline.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.e3ddd.gustline.Gustline;
import dev.e3ddd.gustline.entity.TwisterEntity;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

public final class TwisterVolumeRenderer {
	private static final double MAX_DIST = 192.0;
	private static boolean loggedReady;

	private TwisterVolumeRenderer() {
	}

	public static void register() {
		WorldRenderEvents.AFTER_TRANSLUCENT.register(TwisterVolumeRenderer::render);
		Gustline.LOGGER.info("[Gustline] TwisterVolumeRenderer registered (AFTER_TRANSLUCENT)");
	}

	private static void render(WorldRenderContext context) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null || client.player == null) {
			return;
		}

		if (!IrisCompat.shouldUseVolumetricTornado()) {
			IrisCompat.logFallbackOnce();
			renderParticleFallback(client, context);
			return;
		}

		ShaderInstance shader = GustlineShaders.tornadoVolumetric();
		if (shader == null) {
			renderParticleFallback(client, context);
			return;
		}
		if (!loggedReady) {
			Gustline.LOGGER.info("[Gustline] Tornado volumetric shader active");
			loggedReady = true;
		}

		Frustum frustum = context.frustum();
		Vec3 cam = context.camera().getPosition();
		float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
		float timeSec = (client.level.getGameTime() + partial) * 0.05f;
		Matrix4f viewMat = new Matrix4f(context.positionMatrix());
		Matrix4f projection = new Matrix4f(context.projectionMatrix());
		Matrix4f invProj = new Matrix4f(projection).invert();

		var mainTarget = client.getMainRenderTarget();
		int depthTex = mainTarget.getDepthTextureId();
		int width = mainTarget.width;
		int height = mainTarget.height;

		int prevActiveTex = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
		int prevTex0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
		boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);

		boolean rendered = false;
		AABB search = client.player.getBoundingBox().inflate(MAX_DIST);
		try {
			for (TwisterEntity twister : client.level.getEntitiesOfClass(TwisterEntity.class, search)) {
				double x = Mth.lerp(partial, twister.xo, twister.getX());
				double y = Mth.lerp(partial, twister.yo, twister.getY());
				double z = Mth.lerp(partial, twister.zo, twister.getZ());
				float heightF = (float) twister.funnelHeight();
				float topR = (float) twister.topRadius();
				float baseR = (float) twister.baseRadius();
				float boundR = topR + 1.5f;
				AABB box = new AABB(x - boundR, y, z - boundR, x + boundR, y + heightF + 1.5, z + boundR);
				if (frustum != null && !frustum.isVisible(box)) {
					continue;
				}
				double distSq = cam.distanceToSqr(x, y + heightF * 0.35, z);
				if (distSq > MAX_DIST * MAX_DIST) {
					continue;
				}
				int quality = lodQuality(Math.sqrt(distSq));
				float maxLife = 20.0f * (28.0f + twister.getSize() * 5.0f);
				float age01 = Mth.clamp(twister.tickCount / Math.max(1.0f, maxLife), 0.0f, 1.0f);
				float life01 = twister.clientLife01(maxLife);
				float intensity = Mth.clamp(twister.getSize() / 10.0f, 0.2f, 1.2f);
				float density = (0.42f + intensity * 0.28f) * 1.4f;
				float debris = 0.45f + intensity * 0.55f;
				float darkening = 0.45f + age01 * 0.4f;

				if (!rendered) {
					RenderSystem.enableBlend();
					RenderSystem.blendFuncSeparate(
							com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ONE,
							com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
							com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ONE,
							com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA
					);
					RenderSystem.enableDepthTest();
					RenderSystem.depthFunc(GL11.GL_LEQUAL);
					RenderSystem.depthMask(false);
					RenderSystem.disableCull();
					rendered = true;
				}

				shader = GustlineShaders.tornadoVolumetric();
				if (shader == null) {
					continue;
				}

				Matrix4f modelView = new Matrix4f(viewMat);
				modelView.translate((float) (x - cam.x), (float) (y - cam.y), (float) (z - cam.z));

				RenderSystem.setShader(() -> GustlineShaders.tornadoVolumetric());
				shader.setDefaultUniforms(VertexFormat.Mode.QUADS, modelView, projection, client.getWindow());
				if (shader.MODEL_VIEW_MATRIX != null) {
					shader.MODEL_VIEW_MATRIX.set(modelView);
				}
				if (shader.PROJECTION_MATRIX != null) {
					shader.PROJECTION_MATRIX.set(projection);
				}
				setMatrix(shader, "InvProjMat", invProj);
				setFloat3(shader, "CameraPos", (float) cam.x, (float) cam.y, (float) cam.z);
				setFloat3(shader, "TornadoPos", (float) x, (float) y, (float) z);
				setFloat2(shader, "ScreenSize", (float) width, (float) height);
				setFloat(shader, "TimeSec", timeSec);
				setFloat(shader, "Life01", life01);
				setFloat(shader, "Age01", age01);
				setFloat(shader, "Height", heightF);
				setFloat(shader, "BaseRadius", baseR);
				setFloat(shader, "TopRadius", topR);
				setFloat(shader, "Density", density);
				setFloat(shader, "Opacity", 0.72f);
				setFloat(shader, "Intensity", intensity);
				setFloat(shader, "DebrisLoad", debris);
				setFloat(shader, "Darkening", darkening);
				setInt(shader, "Quality", quality);

				shader.apply();
				bindDepthSampler(shader, depthTex);
				drawBoundBox(boundR, heightF);
				shader.clear();
			}
		} finally {
			if (rendered) {
				RenderSystem.enableCull();
				RenderSystem.defaultBlendFunc();
				RenderSystem.disableBlend();
				RenderSystem.depthMask(depthMask);
				RenderSystem.enableDepthTest();
				RenderSystem.depthFunc(GL11.GL_LEQUAL);
				GL13.glActiveTexture(GL13.GL_TEXTURE0);
				GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex0);
				GL13.glActiveTexture(prevActiveTex);
			}
		}
	}

	private static void renderParticleFallback(Minecraft client, WorldRenderContext context) {
		if (client.level == null || client.player == null) {
			return;
		}
		float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
		RandomSource random = client.level.random;
		AABB search = client.player.getBoundingBox().inflate(128.0);
		for (TwisterEntity twister : client.level.getEntitiesOfClass(TwisterEntity.class, search)) {
			if (twister.tickCount % 2 != 0) {
				continue;
			}
			double cx = Mth.lerp(partial, twister.xo, twister.getX());
			double cy = Mth.lerp(partial, twister.yo, twister.getY());
			double cz = Mth.lerp(partial, twister.zo, twister.getZ());
			float height = (float) twister.funnelHeight();
			float base = (float) twister.baseRadius();
			float top = (float) twister.topRadius();
			int count = 4 + twister.getSize();
			for (int i = 0; i < count; i++) {
				float h01 = random.nextFloat();
				float radius = Mth.lerp(h01 * h01, base, top) * (0.55f + random.nextFloat() * 0.55f);
				float ang = (twister.tickCount * 0.18f + i * 1.7f + random.nextFloat()) % ((float) (Math.PI * 2.0));
				double px = cx + Mth.cos(ang) * radius;
				double py = cy + h01 * height * (0.15f + random.nextFloat() * 0.85f);
				double pz = cz + Mth.sin(ang) * radius;
				double vx = -Mth.sin(ang) * 0.12;
				double vz = Mth.cos(ang) * 0.12;
				client.level.addParticle(
						h01 < 0.35f ? ParticleTypes.CLOUD : ParticleTypes.CAMPFIRE_COSY_SMOKE,
						px, py, pz, vx, 0.08 + random.nextFloat() * 0.12, vz
				);
			}
		}
	}

	private static void bindDepthSampler(ShaderInstance shader, int depthTex) {
		int program = shader.getId();
		int loc = GL20.glGetUniformLocation(program, "DiffuseDepthSampler");
		if (loc >= 0) {
			GL13.glActiveTexture(GL13.GL_TEXTURE0);
			GL11.glBindTexture(GL11.GL_TEXTURE_2D, depthTex);
			GL20.glUniform1i(loc, 0);
		}
	}

	private static int lodQuality(double dist) {
		if (dist > 120.0) {
			return 0;
		}
		if (dist > 64.0) {
			return 1;
		}
		return 2;
	}

	private static void drawBoundBox(float radius, float height) {
		float y0 = 0.0f;
		float y1 = height + 1.5f;
		float r = radius;
		BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
		quad(buffer, -r, y1, r, r, y1, r, r, y1, -r, -r, y1, -r);
		quad(buffer, -r, y0, -r, -r, y1, -r, r, y1, -r, r, y0, -r);
		quad(buffer, r, y0, r, r, y1, r, -r, y1, r, -r, y0, r);
		quad(buffer, -r, y0, r, -r, y1, r, -r, y1, -r, -r, y0, -r);
		quad(buffer, r, y0, -r, r, y1, -r, r, y1, r, r, y0, r);
		BufferUploader.draw(buffer.buildOrThrow());
	}

	private static void quad(BufferBuilder buffer,
							 float x0, float y0, float z0,
							 float x1, float y1, float z1,
							 float x2, float y2, float z2,
							 float x3, float y3, float z3) {
		buffer.addVertex(x0, y0, z0);
		buffer.addVertex(x1, y1, z1);
		buffer.addVertex(x2, y2, z2);
		buffer.addVertex(x3, y3, z3);
	}

	private static void setFloat(ShaderInstance shader, String name, float value) {
		var u = shader.getUniform(name);
		if (u != null) {
			u.set(value);
		}
	}

	private static void setFloat2(ShaderInstance shader, String name, float x, float y) {
		var u = shader.getUniform(name);
		if (u != null) {
			u.set(x, y);
		}
	}

	private static void setFloat3(ShaderInstance shader, String name, float x, float y, float z) {
		var u = shader.getUniform(name);
		if (u != null) {
			u.set(x, y, z);
		}
	}

	private static void setInt(ShaderInstance shader, String name, int value) {
		var u = shader.getUniform(name);
		if (u != null) {
			u.set(value);
		}
	}

	private static void setMatrix(ShaderInstance shader, String name, Matrix4f matrix) {
		var u = shader.getUniform(name);
		if (u != null) {
			u.set(matrix);
		}
	}
}
