package dev.e3ddd.gustline.client;

import dev.e3ddd.gustline.block.SirenBlock;
import dev.e3ddd.gustline.block.SirenBlockEntity;
import dev.e3ddd.gustline.network.OpenSirenPayload;
import dev.e3ddd.gustline.network.SirenUpdatePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;

public class SirenScreen extends Screen {
	private static final int PANEL_W = 220;
	private static final int PANEL_H = 248;
	private static final int KNOB_R = 34;

	private final BlockPos pos;
	private float volume;
	private boolean enabled;
	private boolean alarming;
	private boolean powered;
	private int detectionRadius;
	private boolean draggingKnob;
	private boolean draggingSlider;
	private boolean closing;
	private long lastSentMs;
	private float lastSentVolume = -1.0f;
	private boolean lastSentEnabled;

	public SirenScreen(OpenSirenPayload payload) {
		super(Component.translatable("gui.gustline.siren_title"));
		this.pos = payload.pos();
		this.accept(payload);
		this.lastSentEnabled = this.enabled;
		this.lastSentVolume = this.volume;
	}

	public void accept(OpenSirenPayload payload) {
		if (this.closing || !payload.pos().equals(this.pos)) {
			return;
		}
		if (!this.draggingKnob && !this.draggingSlider) {
			this.volume = Mth.clamp(payload.volume(), 0.0f, 1.0f);
		}
		this.enabled = payload.enabled();
		this.alarming = payload.alarming();
		this.powered = payload.powered();
		this.detectionRadius = payload.detectionRadius();
	}

	private int panelLeft() {
		return (this.width - PANEL_W) / 2;
	}

	private int panelTop() {
		return (this.height - PANEL_H) / 2;
	}

	private int knobCx() {
		return this.panelLeft() + PANEL_W / 2;
	}

	private int knobCy() {
		return this.panelTop() + 86;
	}

	private int sliderLeft() {
		return this.panelLeft() + 28;
	}

	private int sliderTop() {
		return this.panelTop() + 148;
	}

	private int sliderWidth() {
		return PANEL_W - 56;
	}

	private int toggleLeft() {
		return this.panelLeft() + 20;
	}

	private int toggleTop() {
		return this.panelTop() + 168;
	}

	private int closeLeft() {
		return this.panelLeft() + PANEL_W - 22;
	}

	private int closeTop() {
		return this.panelTop() + 8;
	}

	@Override
	protected void init() {
	}

	@Override
	public void tick() {
		if (this.minecraft == null || this.minecraft.level == null) {
			return;
		}
		BlockEntity be = this.minecraft.level.getBlockEntity(this.pos);
		if (be instanceof SirenBlockEntity siren) {
			this.alarming = siren.isAlarming();
			this.powered = siren.getBlockState().getValue(SirenBlock.POWERED);
			if (!this.draggingKnob && !this.draggingSlider) {
				this.volume = siren.getVolume();
				this.enabled = siren.isEnabled();
			}
		}
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		this.renderBackground(graphics, mouseX, mouseY, partialTick);

		int l = this.panelLeft();
		int t = this.panelTop();

		graphics.fill(l - 1, t - 1, l + PANEL_W + 1, t + PANEL_H + 1, 0xFF080A0E);
		graphics.fill(l, t, l + PANEL_W, t + PANEL_H, 0xF014181E);
		graphics.fill(l + 1, t + 1, l + PANEL_W - 1, t + 32, 0xF01A2028);

		graphics.drawString(this.font, this.title, l + 12, t + 12, 0xFFE8ECF0, false);
		this.drawCloseButton(graphics, this.closeLeft(), this.closeTop(), mouseX, mouseY);
		graphics.fill(l + 12, t + 30, l + PANEL_W - 12, t + 31, 0xFF2A313A);

		this.drawCircularKnob(graphics, this.knobCx(), this.knobCy(), KNOB_R);

		int pct = Math.round(this.volume * 100.0f);
		String pctLine = pct + "%  " + Component.translatable("gui.gustline.siren_volume_caption").getString();
		graphics.drawCenteredString(this.font, pctLine, this.knobCx(), this.knobCy() + KNOB_R + 10, 0xFFFFFFFF);

		int sl = this.sliderLeft();
		int st = this.sliderTop();
		int sw = this.sliderWidth();
		graphics.fill(sl, st + 5, sl + sw, st + 11, 0xFF2A313A);
		int fill = Math.round(sw * this.volume);
		if (fill > 0) {
			graphics.fill(sl, st + 5, sl + fill, st + 11, 0xFFE07030);
		}
		fillCircle(graphics, sl + fill, st + 8, 5, 0xFFE8ECF0);

		int tl = this.toggleLeft();
		int tt = this.toggleTop();
		int tw = PANEL_W - 40;
		int th = 26;
		boolean hoverToggle = mouseX >= tl && mouseX <= tl + tw && mouseY >= tt && mouseY <= tt + th;
		int toggleBg = this.enabled ? (hoverToggle ? 0xFF349E62 : 0xFF2E8B57) : (hoverToggle ? 0xFF4A3434 : 0xFF3A2828);
		graphics.fill(tl, tt, tl + tw, tt + th, toggleBg);
		graphics.fill(tl, tt, tl + tw, tt + 1, 0x44000000);
		String toggle = Component.translatable(this.enabled ? "gui.gustline.siren_enabled" : "gui.gustline.siren_disabled").getString();
		graphics.drawCenteredString(this.font, toggle, tl + tw / 2, tt + 9, 0xFFFFFFFF);

		graphics.fill(l + 12, t + 204, l + PANEL_W - 12, t + 205, 0xFF2A313A);

		String detLabel = Component.translatable("gui.gustline.siren_detection").getString();
		String detValue = this.detectionRadius + " " + Component.translatable("gui.gustline.siren_blocks").getString();
		graphics.drawString(this.font, detLabel, l + 16, t + 214, 0xFF9AA3AD, false);
		graphics.drawString(this.font, detValue, l + PANEL_W - 16 - this.font.width(detValue), t + 214, 0xFFFFFFFF, false);

		String statusKey = !this.enabled ? "gui.gustline.siren_status_offline"
				: (this.alarming ? "gui.gustline.siren_status_active" : "gui.gustline.siren_status_standby");
		int statusColor = !this.enabled ? 0xFF9AA3AD : (this.alarming ? 0xFFFF6A3A : 0xFF3DDC84);
		String statusLabel = Component.translatable("gui.gustline.siren_status").getString();
		String status = Component.translatable(statusKey).getString();
		graphics.drawString(this.font, statusLabel, l + 16, t + 228, 0xFF9AA3AD, false);
		int statusX = l + PANEL_W - 16 - this.font.width(status) - 12;
		graphics.fill(statusX, t + 229, statusX + 7, t + 236, statusColor);
		graphics.drawString(this.font, status, statusX + 12, t + 228, statusColor, false);
	}

	private void drawCloseButton(GuiGraphics graphics, int x, int y, int mouseX, int mouseY) {
		boolean hover = mouseX >= x && mouseX <= x + 14 && mouseY >= y && mouseY <= y + 14;
		graphics.fill(x, y, x + 14, y + 14, hover ? 0xFF3A424C : 0xFF252B34);
		int c = 0xFFE8ECF0;
		graphics.fill(x + 3, y + 3, x + 5, y + 5, c);
		graphics.fill(x + 9, y + 3, x + 11, y + 5, c);
		graphics.fill(x + 4, y + 4, x + 6, y + 6, c);
		graphics.fill(x + 8, y + 4, x + 10, y + 6, c);
		graphics.fill(x + 5, y + 5, x + 9, y + 7, c);
		graphics.fill(x + 4, y + 8, x + 6, y + 10, c);
		graphics.fill(x + 8, y + 8, x + 10, y + 10, c);
		graphics.fill(x + 3, y + 9, x + 5, y + 11, c);
		graphics.fill(x + 9, y + 9, x + 11, y + 11, c);
	}

	private void drawCircularKnob(GuiGraphics graphics, int cx, int cy, int radius) {
		fillCircle(graphics, cx, cy, radius + 2, 0xFF0A0C10);
		fillCircle(graphics, cx, cy, radius, 0xFF1C222A);
		for (int i = 0; i <= 36; i++) {
			float t = i / 36.0f;
			float ang = (float) Math.toRadians(-135.0 + 270.0 * t);
			boolean active = t <= this.volume + 1.0e-3f;
			int color = active ? 0xFFE07030 : 0xFF3A414C;
			int x = cx + Math.round(Mth.cos(ang) * (radius - 2));
			int y = cy + Math.round(Mth.sin(ang) * (radius - 2));
			graphics.fill(x, y, x + 2, y + 2, color);
		}
		fillCircle(graphics, cx, cy, 16, 0xFF2A313A);
		fillCircle(graphics, cx, cy, 13, 0xFF161B22);
		float needle = (float) Math.toRadians(-135.0 + 270.0 * this.volume);
		for (int d = 2; d <= 15; d++) {
			int x = cx + Math.round(Mth.cos(needle) * d);
			int y = cy + Math.round(Mth.sin(needle) * d);
			graphics.fill(x, y, x + 2, y + 2, 0xFFE07030);
		}
		fillCircle(graphics, cx, cy, 3, 0xFFE8ECF0);
	}

	private static void fillCircle(GuiGraphics graphics, int cx, int cy, int radius, int color) {
		int r2 = radius * radius;
		for (int y = -radius; y <= radius; y++) {
			for (int x = -radius; x <= radius; x++) {
				if (x * x + y * y <= r2) {
					graphics.fill(cx + x, cy + y, cx + x + 1, cy + y + 1, color);
				}
			}
		}
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (button != 0) {
			return super.mouseClicked(mouseX, mouseY, button);
		}
		int cx = this.closeLeft();
		int cy = this.closeTop();
		if (mouseX >= cx && mouseX <= cx + 14 && mouseY >= cy && mouseY <= cy + 14) {
			this.onClose();
			return true;
		}
		double dx = mouseX - this.knobCx();
		double dy = mouseY - this.knobCy();
		if (dx * dx + dy * dy <= (KNOB_R + 4) * (KNOB_R + 4.0)) {
			this.draggingKnob = true;
			this.setVolumeFromKnob(mouseX, mouseY);
			this.sendUpdate(false);
			return true;
		}
		int sl = this.sliderLeft();
		int st = this.sliderTop();
		int sw = this.sliderWidth();
		if (mouseX >= sl - 4 && mouseX <= sl + sw + 4 && mouseY >= st && mouseY <= st + 16) {
			this.draggingSlider = true;
			this.setVolumeFromSlider(mouseX);
			this.sendUpdate(false);
			return true;
		}
		int tl = this.toggleLeft();
		int tt = this.toggleTop();
		int tw = PANEL_W - 40;
		if (mouseX >= tl && mouseX <= tl + tw && mouseY >= tt && mouseY <= tt + 26) {
			this.enabled = !this.enabled;
			this.sendUpdate(true);
			return true;
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
		if (this.draggingKnob) {
			this.setVolumeFromKnob(mouseX, mouseY);
			this.sendUpdate(false);
			return true;
		}
		if (this.draggingSlider) {
			this.setVolumeFromSlider(mouseX);
			this.sendUpdate(false);
			return true;
		}
		return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(double mouseX, double mouseY, int button) {
		if (this.draggingKnob || this.draggingSlider) {
			this.draggingKnob = false;
			this.draggingSlider = false;
			this.sendUpdate(true);
			return true;
		}
		return super.mouseReleased(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		double dx = mouseX - this.knobCx();
		double dy = mouseY - this.knobCy();
		int sl = this.sliderLeft();
		int st = this.sliderTop();
		int sw = this.sliderWidth();
		boolean overSlider = mouseX >= sl - 4 && mouseX <= sl + sw + 4 && mouseY >= st && mouseY <= st + 16;
		if (dx * dx + dy * dy <= (KNOB_R + 8.0) * (KNOB_R + 8.0) || overSlider) {
			this.volume = Mth.clamp(this.volume + (float) scrollY * 0.05f, 0.0f, 1.0f);
			this.sendUpdate(false);
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return true;
	}

	@Override
	public void onClose() {
		if (this.closing) {
			return;
		}
		this.closing = true;
		this.draggingKnob = false;
		this.draggingSlider = false;
		this.sendUpdate(true);
		if (this.minecraft != null) {
			this.minecraft.setScreen(null);
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private void setVolumeFromKnob(double mouseX, double mouseY) {
		double ang = Math.toDegrees(Math.atan2(mouseY - this.knobCy(), mouseX - this.knobCx()));
		double local = Mth.clamp(ang, -135.0, 135.0);
		this.volume = (float) ((local + 135.0) / 270.0);
	}

	private void setVolumeFromSlider(double mouseX) {
		float t = (float) ((mouseX - this.sliderLeft()) / (double) this.sliderWidth());
		this.volume = Mth.clamp(t, 0.0f, 1.0f);
	}

	private void sendUpdate(boolean force) {
		if (this.minecraft == null || this.minecraft.getConnection() == null) {
			return;
		}
		long now = System.currentTimeMillis();
		boolean volumeChanged = Math.abs(this.volume - this.lastSentVolume) > 0.01f;
		boolean enabledChanged = this.enabled != this.lastSentEnabled;
		if (!force && !enabledChanged && !volumeChanged) {
			return;
		}
		if (!force && now - this.lastSentMs < 100L) {
			return;
		}
		this.lastSentMs = now;
		this.lastSentVolume = this.volume;
		this.lastSentEnabled = this.enabled;
		ClientPlayNetworking.send(new SirenUpdatePayload(this.pos, this.volume, this.enabled));
	}
}
