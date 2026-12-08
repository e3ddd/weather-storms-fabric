package dev.e3ddd.gustline.client;

import dev.e3ddd.gustline.network.OpenRadarPayload;
import dev.e3ddd.gustline.network.RadarRequestPayload;
import dev.e3ddd.gustline.storm.RadarMode;
import dev.e3ddd.gustline.storm.StormCell;
import dev.e3ddd.gustline.storm.StormKind;
import dev.e3ddd.gustline.storm.TwisterBlip;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

public class RadarScreen extends Screen {
	private static final int PANEL = 220;
	private static final float RANGE = (float) OpenRadarPayload.RADAR_RANGE;

	private final RadarMode mode;
	private final int originX;
	private final int originZ;
	private float windX;
	private float windZ;
	private int windStrength = 1;
	private float gust;
	private List<StormCell> cells;
	private List<TwisterBlip> twisters;
	private int refreshTicks;

	public RadarScreen(OpenRadarPayload payload) {
		super(Component.translatable(payload.radarMode() == RadarMode.TWISTER
				? "gui.gustline.twister_radar"
				: "gui.gustline.storm_radar"));
		this.mode = payload.radarMode();
		this.originX = payload.originX();
		this.originZ = payload.originZ();
		this.accept(payload);
	}

	public void accept(OpenRadarPayload payload) {
		if (payload.originX() != this.originX || payload.originZ() != this.originZ || payload.radarMode() != this.mode) {
			return;
		}
		this.windX = payload.windX();
		this.windZ = payload.windZ();
		this.windStrength = payload.windStrength();
		this.gust = payload.gust();
		this.cells = new ArrayList<>(payload.cells());
		this.twisters = new ArrayList<>(payload.twisters());
	}

	@Override
	public void tick() {
		super.tick();
		if (++this.refreshTicks >= 20) {
			this.refreshTicks = 0;
			ClientPlayNetworking.send(new RadarRequestPayload(this.mode.ordinal(), this.originX, this.originZ));
		}
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		this.renderBackground(graphics, mouseX, mouseY, partialTick);
		super.render(graphics, mouseX, mouseY, partialTick);

		int cx = this.width / 2;
		int cy = this.height / 2;
		int radius = PANEL / 2;

		graphics.fill(cx - radius - 8, cy - radius - 36, cx + radius + 8, cy + radius + 48, 0xEE101418);
		graphics.drawCenteredString(this.font, this.title, cx, cy - radius - 28, 0xA8D8FF);

		graphics.fill(cx - radius, cy - radius, cx + radius, cy + radius, 0xFF0A1A14);
		drawCircle(graphics, cx, cy, radius, 0xFF1F3D32);
		drawCircle(graphics, cx, cy, radius * 2 / 3, 0xFF254A3C);
		drawCircle(graphics, cx, cy, radius / 3, 0xFF2C5A48);
		graphics.fill(cx - radius, cy - 1, cx + radius, cy + 1, 0x5522FFAA);
		graphics.fill(cx - 1, cy - radius, cx + 1, cy + radius, 0x5522FFAA);
		graphics.drawString(this.font, "N", cx - 3, cy - radius + 4, 0x88FFCC, false);

		float scale = radius / RANGE;
		this.drawWind(graphics, cx, cy, radius);

		if (this.mode == RadarMode.STORM) {
			for (StormCell cell : this.cells) {
				this.drawStorm(graphics, cx, cy, scale, cell);
			}
		} else {
			for (TwisterBlip blip : this.twisters) {
				this.drawTwister(graphics, cx, cy, scale, blip);
			}
		}

		graphics.fill(cx - 2, cy - 2, cx + 2, cy + 2, 0xFFFFFFFF);
		String status = this.mode == RadarMode.STORM
				? Component.translatable("gui.gustline.radar_storms", this.cells.size()).getString()
				: Component.translatable("gui.gustline.radar_twisters", this.twisters.size()).getString();
		graphics.drawCenteredString(this.font, status, cx, cy + radius + 6, 0x9AD7B8);
		StormKind dominant = StormKind.RAIN;
		int best = -1;
		for (StormCell cell : this.cells) {
			int score = cell.kind.isSevere() ? 3 : cell.kind == StormKind.THUNDER ? 2 : 1;
			if (score > best) {
				best = score;
				dominant = cell.kind;
			}
		}
		String type = Component.translatable("gui.gustline.radar_type_" + dominant.name().toLowerCase()).getString();
		graphics.drawCenteredString(this.font, type, cx, cy + radius + 16, 0xE0C060);
		float est = this.windStrength * 3.4f + this.gust * 8.0f;
		graphics.drawCenteredString(
				this.font,
				Component.translatable("gui.gustline.radar_wind_detail", this.windStrength, String.format("%.1f", est), String.format("%.2f", this.gust)).getString(),
				cx,
				cy + radius + 26,
				0x7AB89A
		);
		if (this.windStrength >= 7 || dominant.isSevere()) {
			graphics.drawCenteredString(this.font, Component.translatable("gui.gustline.radar_severe").getString(), cx, cy + radius + 36, 0xFF5555);
		}
	}

	private void drawWind(GuiGraphics graphics, int cx, int cy, int radius) {
		float len = Mth.sqrt(this.windX * this.windX + this.windZ * this.windZ);
		if (len < 1.0e-4f) {
			return;
		}
		float nx = this.windX / len;
		float nz = this.windZ / len;
		int tipX = cx + Math.round(nx * (radius - 18));
		int tipZ = cy + Math.round(nz * (radius - 18));
		drawLine(graphics, cx, cy, tipX, tipZ, 0xAA66FFDD);
		drawArrowHead(graphics, tipX, tipZ, nx, nz, 0xFF66FFDD);
	}

	private void drawStorm(GuiGraphics graphics, int cx, int cy, float scale, StormCell cell) {
		int px = cx + Math.round((float) (cell.x - this.originX) * scale);
		int pz = cy + Math.round((float) (cell.z - this.originZ) * scale);
		int r = Math.max(3, Math.round(cell.radius * scale));
		int color = cell.kind == StormKind.THUNDER ? 0x8866A0FF : 0x6644CCFF;
		fillDisk(graphics, px, pz, r, color);
		graphics.fill(px - 1, pz - 1, px + 1, pz + 1, cell.kind == StormKind.THUNDER ? 0xFFE8F0FF : 0xFFB8E8FF);

		float len = Mth.sqrt(this.windX * this.windX + this.windZ * this.windZ);
		if (len > 1.0e-4f) {
			float nx = this.windX / len;
			float nz = this.windZ / len;
			int tipX = px + Math.round(nx * (10 + r * 0.35f));
			int tipZ = pz + Math.round(nz * (10 + r * 0.35f));
			drawLine(graphics, px, pz, tipX, tipZ, 0xCCFFFFFF);
			drawArrowHead(graphics, tipX, tipZ, nx, nz, 0xFFFFFFFF);
		}
	}

	private void drawTwister(GuiGraphics graphics, int cx, int cy, float scale, TwisterBlip blip) {
		int px = cx + Math.round((float) (blip.x() - this.originX) * scale);
		int pz = cy + Math.round((float) (blip.z() - this.originZ) * scale);
		int r = Math.max(3, 2 + blip.size() / 2);
		int fill = blip.predicted() ? 0x6688AADD : 0x88FFCC66;
		int core = blip.predicted() ? 0xFFAACCFF : 0xFFFFEE88;
		fillDisk(graphics, px, pz, r, fill);
		graphics.fill(px - 1, pz - 1, px + 2, pz + 2, core);

		float vx = (float) blip.vx();
		float vz = (float) blip.vz();
		float len = Mth.sqrt(vx * vx + vz * vz);
		if (len < 1.0e-4f) {
			vx = this.windX;
			vz = this.windZ;
			len = Mth.sqrt(vx * vx + vz * vz);
		}
		if (len > 1.0e-4f) {
			float nx = vx / len;
			float nz = vz / len;
			int tipX = px + Math.round(nx * (14 + blip.size()));
			int tipZ = pz + Math.round(nz * (14 + blip.size()));
			drawLine(graphics, px, pz, tipX, tipZ, 0xCCFFE08A);
			drawArrowHead(graphics, tipX, tipZ, nx, nz, 0xFFFFD060);
		}
		graphics.drawString(this.font, String.valueOf(blip.size()), px + r + 2, pz - 4, 0xFFE8C060, false);
	}

	private static void fillDisk(GuiGraphics graphics, int cx, int cy, int radius, int color) {
		for (int dy = -radius; dy <= radius; dy++) {
			for (int dx = -radius; dx <= radius; dx++) {
				if (dx * dx + dy * dy <= radius * radius) {
					graphics.fill(cx + dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
				}
			}
		}
	}

	private static void drawCircle(GuiGraphics graphics, int cx, int cy, int radius, int color) {
		for (int a = 0; a < 360; a += 2) {
			double rad = Math.toRadians(a);
			int x = cx + (int) Math.round(Math.cos(rad) * radius);
			int y = cy + (int) Math.round(Math.sin(rad) * radius);
			graphics.fill(x, y, x + 1, y + 1, color);
		}
	}

	private static void drawLine(GuiGraphics graphics, int x0, int y0, int x1, int y1, int color) {
		int dx = Math.abs(x1 - x0);
		int dy = Math.abs(y1 - y0);
		int sx = x0 < x1 ? 1 : -1;
		int sy = y0 < y1 ? 1 : -1;
		int err = dx - dy;
		int x = x0;
		int y = y0;
		while (true) {
			graphics.fill(x, y, x + 1, y + 1, color);
			if (x == x1 && y == y1) {
				break;
			}
			int e2 = err * 2;
			if (e2 > -dy) {
				err -= dy;
				x += sx;
			}
			if (e2 < dx) {
				err += dx;
				y += sy;
			}
		}
	}

	private static void drawArrowHead(GuiGraphics graphics, int tipX, int tipZ, float nx, float nz, int color) {
		float px = -nz;
		float pz = nx;
		int leftX = tipX - Math.round(nx * 5 + px * 3);
		int leftZ = tipZ - Math.round(nz * 5 + pz * 3);
		int rightX = tipX - Math.round(nx * 5 - px * 3);
		int rightZ = tipZ - Math.round(nz * 5 - pz * 3);
		drawLine(graphics, tipX, tipZ, leftX, leftZ, color);
		drawLine(graphics, tipX, tipZ, rightX, rightZ, color);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
