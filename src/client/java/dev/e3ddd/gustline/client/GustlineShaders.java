package dev.e3ddd.gustline.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import dev.e3ddd.gustline.Gustline;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.client.renderer.ShaderInstance;

public final class GustlineShaders {
	private static ShaderInstance tornadoVolumetric;
	private static ShaderInstance stormAtmosphere;

	private GustlineShaders() {
	}

	public static void register() {
		CoreShaderRegistrationCallback.EVENT.register(context -> {
			context.register(Gustline.id("tornado_volumetric"), DefaultVertexFormat.POSITION, shader -> tornadoVolumetric = shader);
			context.register(Gustline.id("storm_atmosphere"), DefaultVertexFormat.POSITION, shader -> stormAtmosphere = shader);
		});
	}

	public static ShaderInstance tornadoVolumetric() {
		return tornadoVolumetric;
	}

	public static ShaderInstance stormAtmosphere() {
		return stormAtmosphere;
	}
}
