package dev.e3ddd.gustline.client;

import dev.e3ddd.gustline.GustlineConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

public class GustlineOptionsScreen extends Screen {
	private final Screen parent;

	public GustlineOptionsScreen(Screen parent) {
		super(Component.translatable("gui.gustline.settings"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		int cx = this.width / 2;
		int y = this.height / 6;
		this.addRenderableWidget(new AbstractSliderButton(
				cx - 150,
				y,
				300,
				20,
				Component.empty(),
				Mth.clamp(GustlineConfig.sirenVolumePercent, 0.0f, 1.0f)
		) {
			{
				this.updateMessage();
			}

			@Override
			protected void updateMessage() {
				int pct = Math.round((float) this.value * 100.0f);
				this.setMessage(Component.translatable("gui.gustline.siren_volume", pct));
			}

			@Override
			protected void applyValue() {
				GustlineConfig.setSirenVolumePercent((float) this.value);
			}
		});
		this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
				.bounds(cx - 100, this.height - 40, 200, 20)
				.build());
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		this.renderBackground(graphics, mouseX, mouseY, partialTick);
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawCenteredString(this.font, this.title, this.width / 2, 20, 0xFFFFFF);
	}

	@Override
	public void onClose() {
		GustlineConfig.save();
		if (this.minecraft != null) {
			this.minecraft.setScreen(this.parent);
		}
	}
}
