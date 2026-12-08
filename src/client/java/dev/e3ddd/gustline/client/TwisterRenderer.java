package dev.e3ddd.gustline.client;

import dev.e3ddd.gustline.Gustline;
import dev.e3ddd.gustline.entity.TwisterEntity;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

public class TwisterRenderer extends EntityRenderer<TwisterEntity> {
	public TwisterRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public ResourceLocation getTextureLocation(TwisterEntity entity) {
		return Gustline.id("textures/item/storm_whistle.png");
	}
}
