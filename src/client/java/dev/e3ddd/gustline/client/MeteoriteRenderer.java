package dev.e3ddd.gustline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.e3ddd.gustline.Gustline;
import dev.e3ddd.gustline.entity.MeteoriteEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MeteoriteRenderer extends EntityRenderer<MeteoriteEntity> {
	private static final ResourceLocation TEXTURE = Gustline.id("textures/entity/meteorite.png");
	private static final MeshData MESH = buildIrregularSphere(2);
	private static final float[][] BASE_VERTS = MESH.verts;
	private static final int[][] FACES = MESH.faces;
	private static final Map<Integer, float[]> MESH_CACHE = new HashMap<>();
	private static boolean loggedRender;

	private record MeshData(float[][] verts, int[][] faces) {
	}

	public MeteoriteRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 0.8f;
		Gustline.LOGGER.info("[Gustline] MeteoriteRenderer registered (irregular mesh + trails)");
	}

	@Override
	public void render(MeteoriteEntity entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
		if (!loggedRender) {
			Gustline.LOGGER.info("[Gustline] MeteoriteRenderer.render executing (id={})", entity.getId());
			loggedRender = true;
		}

		float scale = entity.visualScale();
		float age = entity.tickCount + partialTick;
		float yaw = entityYaw + age * (2.4f + entity.getSize() * 0.18f);
		float pitch = age * (1.6f + entity.getSize() * 0.12f);
		float roll = age * (1.1f + entity.getSize() * 0.08f);

		poseStack.pushPose();
		poseStack.translate(0.0, scale * 0.2, 0.0);
		poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
		poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
		poseStack.mulPose(Axis.ZP.rotationDegrees(roll));
		poseStack.scale(scale * 0.55f, scale * 0.55f, scale * 0.55f);

		int seed = entity.getId() * 31 + entity.getSize() * 17;
		float[] mesh = MESH_CACHE.computeIfAbsent(seed, MeteoriteRenderer::bakeMesh);
		int light = Math.max(packedLight, 0x00F000F0);
		VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
		PoseStack.Pose pose = poseStack.last();
		Matrix4f matrix = pose.pose();

		for (int i = 0; i < mesh.length; i += 24) {
			vert(consumer, matrix, pose, mesh[i], mesh[i + 1], mesh[i + 2], mesh[i + 3], mesh[i + 4], mesh[i + 5], mesh[i + 6], mesh[i + 7], light);
			vert(consumer, matrix, pose, mesh[i + 8], mesh[i + 9], mesh[i + 10], mesh[i + 11], mesh[i + 12], mesh[i + 13], mesh[i + 14], mesh[i + 15], light);
			vert(consumer, matrix, pose, mesh[i + 16], mesh[i + 17], mesh[i + 18], mesh[i + 19], mesh[i + 20], mesh[i + 21], mesh[i + 22], mesh[i + 23], light);
		}

		poseStack.popPose();
		this.shadowRadius = 0.45f + entity.getSize() * 0.2f;
		emitFlightTrail(entity, partialTick);
		super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
	}

	private void emitFlightTrail(MeteoriteEntity entity, float partialTick) {
		if (entity.level() == null || !entity.level().isClientSide) {
			return;
		}
		Vec3 pos = entity.getPosition(partialTick);
		Vec3 vel = entity.getDeltaMovement();
		if (vel.lengthSqr() < 1.0e-6) {
			vel = new Vec3(entity.getX() - entity.xo, entity.getY() - entity.yo, entity.getZ() - entity.zo);
		}
		double speed = vel.length();
		if (speed < 1.0e-4) {
			vel = new Vec3(0.0, -1.0, 0.0);
			speed = 1.0;
		}
		Vec3 back = vel.scale(-1.0 / speed);
		Vec3 side = back.cross(new Vec3(0.0, 1.0, 0.0));
		if (side.lengthSqr() < 1.0e-6) {
			side = back.cross(new Vec3(1.0, 0.0, 0.0));
		}
		side = side.normalize();
		Vec3 up = side.cross(back).normalize();

		double distToCam = this.entityRenderDispatcher.camera.getPosition().distanceTo(pos);
		int lod = distToCam > 96.0 ? 0 : distToCam > 48.0 ? 1 : 2;
		float scale = entity.visualScale();
		float trailLen = (float) Mth.clamp(speed * (5.0 + entity.getSize() * 0.4), 4.0, 16.0);
		int steps = switch (lod) {
			case 0 -> 3;
			case 1 -> 6;
			default -> 10 + entity.getSize() / 2;
		};
		RandomSource random = entity.getRandom();

		// Fill gaps along this tick's motion path
		int pathSamples = Math.max(1, (int) Math.ceil(speed * 2.5));
		for (int p = 0; p < pathSamples && p < 8; p++) {
			double pt = (p + random.nextDouble()) / pathSamples;
			double px = Mth.lerp(pt, entity.xo, entity.getX());
			double py = Mth.lerp(pt, entity.yo, entity.getY()) + scale * 0.15;
			double pz = Mth.lerp(pt, entity.zo, entity.getZ());
			entity.level().addParticle(ParticleTypes.FLAME, px, py, pz, back.x * 0.02, back.y * 0.01, back.z * 0.02);
		}

		for (int i = 0; i < steps; i++) {
			float t = (i + random.nextFloat()) / steps;
			float along = t * trailLen;
			double jx = (random.nextDouble() - 0.5) * scale * (0.12 + t * 0.4);
			double jy = (random.nextDouble() - 0.5) * scale * (0.12 + t * 0.3);
			double ox = pos.x + back.x * along + side.x * jx + up.x * jy;
			double oy = pos.y + scale * 0.15 + back.y * along + side.y * jx + up.y * jy;
			double oz = pos.z + back.z * along + side.z * jx + up.z * jy;
			if (t < 0.35f) {
				entity.level().addParticle(ParticleTypes.FLAME, ox, oy, oz, back.x * 0.02, back.y * 0.01, back.z * 0.02);
			} else if (t < 0.6f) {
				entity.level().addParticle(ParticleTypes.LAVA, ox, oy, oz, 0.0, 0.0, 0.0);
			} else {
				entity.level().addParticle(
						lod >= 1 ? ParticleTypes.CAMPFIRE_SIGNAL_SMOKE : ParticleTypes.LARGE_SMOKE,
						ox, oy + t * 0.25, oz,
						(random.nextDouble() - 0.5) * 0.03,
						0.03 + random.nextDouble() * 0.04,
						(random.nextDouble() - 0.5) * 0.03
				);
			}
		}

		if (lod == 2) {
			for (int i = 0; i < 2 + entity.getSize() / 5; i++) {
				entity.level().addParticle(
						ParticleTypes.LAVA,
						pos.x + (random.nextDouble() - 0.5) * scale,
						pos.y + (random.nextDouble() - 0.5) * scale,
						pos.z + (random.nextDouble() - 0.5) * scale,
						back.x * 0.04, 0.02, back.z * 0.04
				);
			}
		}
	}

	private static float[] bakeMesh(int seed) {
		List<Float> data = new ArrayList<>(FACES.length * 24);
		for (int[] face : FACES) {
			float[] a = displaced(BASE_VERTS[face[0]], seed);
			float[] b = displaced(BASE_VERTS[face[1]], seed);
			float[] c = displaced(BASE_VERTS[face[2]], seed);
			float nx = (b[1] - a[1]) * (c[2] - a[2]) - (b[2] - a[2]) * (c[1] - a[1]);
			float ny = (b[2] - a[2]) * (c[0] - a[0]) - (b[0] - a[0]) * (c[2] - a[2]);
			float nz = (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]);
			float len = Mth.sqrt(nx * nx + ny * ny + nz * nz);
			if (len > 1.0e-5f) {
				nx /= len;
				ny /= len;
				nz /= len;
			}
			pushVert(data, a, nx, ny, nz);
			pushVert(data, b, nx, ny, nz);
			pushVert(data, c, nx, ny, nz);
		}
		float[] out = new float[data.size()];
		for (int i = 0; i < data.size(); i++) {
			out[i] = data.get(i);
		}
		return out;
	}

	private static void pushVert(List<Float> data, float[] p, float nx, float ny, float nz) {
		data.add(p[0]);
		data.add(p[1]);
		data.add(p[2]);
		data.add(0.5f + p[0] * 0.48f);
		data.add(0.5f - p[1] * 0.48f);
		data.add(nx);
		data.add(ny);
		data.add(nz);
	}

	private static void vert(VertexConsumer consumer, Matrix4f matrix, PoseStack.Pose pose,
							 float x, float y, float z, float u, float v, float nx, float ny, float nz, int light) {
		consumer.addVertex(matrix, x, y, z)
				.setColor(255, 255, 255, 255)
				.setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(light)
				.setNormal(pose, nx, ny, nz);
	}

	private static float[] displaced(float[] base, int seed) {
		float x = base[0];
		float y = base[1];
		float z = base[2];
		float n1 = hash(seed, x, y, z);
		float n2 = hash(seed + 19, y, z, x);
		float n3 = hash(seed + 47, z, x, y);
		float bump = 0.78f + n1 * 0.34f + n2 * 0.12f;
		float ridge = 1.0f + (n3 - 0.5f) * 0.18f;
		return new float[]{x * bump * ridge, y * bump * (0.92f + n2 * 0.16f), z * bump * ridge};
	}

	private static float hash(int seed, float x, float y, float z) {
		int n = seed;
		n ^= Float.floatToIntBits(x * 12.9898f);
		n *= 0x45D9F3B;
		n ^= Float.floatToIntBits(y * 78.233f);
		n *= 0x27D4EB2D;
		n ^= Float.floatToIntBits(z * 37.719f);
		n ^= n >>> 15;
		return ((n & 0xFFFF) / 65535.0f);
	}

	private static MeshData buildIrregularSphere(int subdivisions) {
		float t = (1.0f + Mth.sqrt(5.0f)) * 0.5f;
		float[][] ico = {
				{-1, t, 0}, {1, t, 0}, {-1, -t, 0}, {1, -t, 0},
				{0, -1, t}, {0, 1, t}, {0, -1, -t}, {0, 1, -t},
				{t, 0, -1}, {t, 0, 1}, {-t, 0, -1}, {-t, 0, 1}
		};
		int[][] faces = {
				{0, 11, 5}, {0, 5, 1}, {0, 1, 7}, {0, 7, 10}, {0, 10, 11},
				{1, 5, 9}, {5, 11, 4}, {11, 10, 2}, {10, 7, 6}, {7, 1, 8},
				{3, 9, 4}, {3, 4, 2}, {3, 2, 6}, {3, 6, 8}, {3, 8, 9},
				{4, 9, 5}, {2, 4, 11}, {6, 2, 10}, {8, 6, 7}, {9, 8, 1}
		};
		ArrayList<float[]> verts = new ArrayList<>();
		for (float[] v : ico) {
			verts.add(normalize(v[0], v[1], v[2]));
		}
		ArrayList<int[]> tris = new ArrayList<>();
		for (int[] f : faces) {
			tris.add(f.clone());
		}
		HashMap<Long, Integer> midCache = new HashMap<>();
		for (int s = 0; s < subdivisions; s++) {
			ArrayList<int[]> next = new ArrayList<>();
			midCache.clear();
			for (int[] tri : tris) {
				int a = mid(verts, midCache, tri[0], tri[1]);
				int b = mid(verts, midCache, tri[1], tri[2]);
				int c = mid(verts, midCache, tri[2], tri[0]);
				next.add(new int[]{tri[0], a, c});
				next.add(new int[]{tri[1], b, a});
				next.add(new int[]{tri[2], c, b});
				next.add(new int[]{a, b, c});
			}
			tris = next;
		}
		return new MeshData(verts.toArray(new float[0][]), tris.toArray(new int[0][]));
	}

	private static int mid(ArrayList<float[]> verts, HashMap<Long, Integer> cache, int a, int b) {
		long key = a < b ? (((long) a) << 32) | (b & 0xFFFFFFFFL) : (((long) b) << 32) | (a & 0xFFFFFFFFL);
		Integer existing = cache.get(key);
		if (existing != null) {
			return existing;
		}
		float[] va = verts.get(a);
		float[] vb = verts.get(b);
		int idx = verts.size();
		verts.add(normalize((va[0] + vb[0]) * 0.5f, (va[1] + vb[1]) * 0.5f, (va[2] + vb[2]) * 0.5f));
		cache.put(key, idx);
		return idx;
	}

	private static float[] normalize(float x, float y, float z) {
		float len = Mth.sqrt(x * x + y * y + z * z);
		return new float[]{x / len, y / len, z / len};
	}

	@Override
	public ResourceLocation getTextureLocation(MeteoriteEntity entity) {
		return TEXTURE;
	}
}
