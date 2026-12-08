package dev.e3ddd.gustline.client;

import dev.e3ddd.gustline.network.OpenRadarPayload;
import dev.e3ddd.gustline.storm.RadarMode;
import dev.e3ddd.gustline.storm.StormCell;
import dev.e3ddd.gustline.storm.StormKind;
import dev.e3ddd.gustline.storm.TwisterBlip;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * Pixel radar scope for the monitor DynamicTexture (graphics only — text is drawn via Font in BER).
 */
public final class RadarDisplayPainter {
	public static final int SIZE = 256;
	private static final float RANGE = (float) OpenRadarPayload.RADAR_RANGE;

	public record TextLabel(float u, float v, Component text, int color, boolean centered) {
	}

	public record Overlay(List<TextLabel> labels, boolean warning) {
		public static Overlay empty() {
			return new Overlay(List.of(), false);
		}
	}

	private RadarDisplayPainter() {
	}

	public static Overlay paintNoSignal(int[] argb, long gameTime) {
		fill(argb, 0xFF050808);
		int pulse = 0xFF204020 + ((int) ((Math.sin(gameTime * 0.12) * 0.5 + 0.5) * 40) << 8);
		List<TextLabel> labels = new ArrayList<>();
		labels.add(new TextLabel(0.5f, 0.05f, Component.literal("GUSTLINE // RADAR"), 0xFF3DDC84, true));
		labels.add(new TextLabel(0.5f, 0.48f, Component.literal("NO SIGNAL"), pulse | 0xFF000000, true));
		return new Overlay(labels, false);
	}

	public static void paintInactive(int[] argb) {
		fill(argb, 0xFF000000);
	}

	/** Portable detector scope: player-centered, yaw-relative, tornado-only. */
	public static Overlay paintPortable(
			int[] argb,
			double playerX,
			double playerZ,
			float yawDeg,
			List<TwisterBlip> twisters,
			long gameTime,
			float range
	) {
		fill(argb, 0xFF0A2218);
		int cx = SIZE / 2;
		int cy = SIZE / 2;
		int radius = SIZE / 2 - 14;
		drawCircle(argb, cx, cy, radius, 0xFF3AD07A);
		drawCircle(argb, cx, cy, radius * 2 / 3, 0xFF48E090);
		drawCircle(argb, cx, cy, radius / 3, 0xFF56F0A0);
		hline(argb, cx - radius, cx + radius, cy, 0xAA55FFAA);
		vline(argb, cx, cy - radius, cy + radius, 0xAA55FFAA);

		float sweep = (gameTime % 60) / 60.0f * ((float) Math.PI * 2.0f);
		for (int i = 0; i < 26; i++) {
			float a = sweep - i * 0.035f;
			float fade = 1.0f - i / 26.0f;
			int alpha = Math.round(220 * fade);
			int color = (alpha << 24) | 0x66FF99;
			int x1 = cx + Math.round(Mth.cos(a) * radius);
			int y1 = cy + Math.round(Mth.sin(a) * radius);
			drawLine(argb, cx, cy, x1, y1, color);
		}

		float yaw = yawDeg * ((float) Math.PI / 180.0f);
		float cos = Mth.cos(-yaw);
		float sin = Mth.sin(-yaw);
		float scale = radius / Math.max(8.0f, range);

		TwisterBlip nearest = null;
		double nearestDist = Double.MAX_VALUE;
		for (TwisterBlip blip : twisters) {
			double dx = blip.x() - playerX;
			double dz = blip.z() - playerZ;
			double dist = Math.sqrt(dx * dx + dz * dz);
			if (dist < nearestDist) {
				nearestDist = dist;
				nearest = blip;
			}
			float rx = (float) (dx * cos - dz * sin);
			float rz = (float) (dx * sin + dz * cos);
			int marker = Math.max(4, 3 + blip.size() / 2);
			float maxR = Math.max(1f, radius - marker - 4);
			float pxF = rx * scale;
			float pzF = rz * scale;
			float len = Mth.sqrt(pxF * pxF + pzF * pzF);
			if (len > maxR && len > 1.0e-3f) {
				float f = maxR / len;
				pxF *= f;
				pzF *= f;
			}
			int px = cx + Math.round(pxF);
			int pz = cy + Math.round(pzF);
			int fill = intensityColor(blip.size(), blip.predicted());
			fillDisk(argb, px, pz, marker, fill);
			if (nearest == blip) {
				drawCircle(argb, px, pz, Math.min(marker + 3, radius - 2), 0xAAFF3333);
			}
		}

		// Player marker (always up).
		fillRect(argb, cx - 2, cy - 6, cx + 2, cy + 3, 0xFFAAFFCC);
		fillRect(argb, cx - 4, cy - 2, cx + 4, cy + 2, 0xFF66FF99);
		drawLine(argb, cx, cy - 7, cx - 4, cy - 1, 0xFFE0FFE8);
		drawLine(argb, cx, cy - 7, cx + 4, cy - 1, 0xFFE0FFE8);

		// Compass + range baked into pixels so they stay inside the screen.
		int label = 0xFFE8FFE8;
		drawGlyphScaled(argb, cx - 3, cy - radius + 4, 'N', label, 2);
		drawGlyphScaled(argb, cx + radius - 14, cy - 5, 'E', label, 2);
		drawGlyphScaled(argb, cx - 3, cy + radius - 16, 'S', label, 2);
		drawGlyphScaled(argb, cx - radius + 4, cy - 5, 'W', label, 2);
		String rangeText = "RANGE:" + (int) range + "m";
		drawTinyStringScaled(argb, cx - rangeText.length() * 4, cy + radius - 8, rangeText, 0xFFB8FFD0, 2);

		return new Overlay(List.of(), nearest != null);
	}

	private static int intensityColor(int size, boolean predicted) {
		if (predicted) {
			return 0xAA99CCFF;
		}
		if (size >= 8) {
			return 0xFFFF3030;
		}
		if (size >= 5) {
			return 0xFFFF7722;
		}
		if (size >= 3) {
			return 0xFFFFCC33;
		}
		return 0xFFFFFF66;
	}

	public static Overlay paint(
			int[] argb,
			RadarMode mode,
			int originX,
			int originZ,
			float windX,
			float windZ,
			List<StormCell> cells,
			List<TwisterBlip> twisters,
			long gameTime
	) {
		fill(argb, 0xFF0A1A14);
		int cx = SIZE / 2;
		int cy = SIZE / 2;
		int radius = SIZE / 2 - 18;

		drawCircle(argb, cx, cy, radius, 0xFF1F3D32);
		drawCircle(argb, cx, cy, radius * 2 / 3, 0xFF254A3C);
		drawCircle(argb, cx, cy, radius / 3, 0xFF2C5A48);
		hline(argb, cx - radius, cx + radius, cy, 0x5522FFAA);
		vline(argb, cx, cy - radius, cy + radius, 0x5522FFAA);

		float sweep = (gameTime % 80) / 80.0f * ((float) Math.PI * 2.0f);
		for (int i = 0; i < 28; i++) {
			float a = sweep - i * 0.035f;
			float fade = 1.0f - i / 28.0f;
			int alpha = Math.round(180 * fade);
			int color = (alpha << 24) | 0x33FF88;
			int x1 = cx + Math.round(Mth.cos(a) * radius);
			int y1 = cy + Math.round(Mth.sin(a) * radius);
			drawLine(argb, cx, cy, x1, y1, color);
		}

		float scale = radius / RANGE;
		drawWind(argb, cx, cy, radius, windX, windZ);

		boolean warning = false;
		List<TextLabel> labels = new ArrayList<>();
		labels.add(new TextLabel(0.03f, 0.03f, Component.literal("GUSTLINE // RADAR"), 0xFF3DDC84, false));
		labels.add(new TextLabel(0.5f, (cy - radius + 6f) / SIZE, Component.literal("N"), 0xFF88FFCC, true));
		labels.add(new TextLabel((cx + radius - 8f) / SIZE, 0.5f, Component.literal("E"), 0xFF88FFCC, true));

		if (mode == RadarMode.STORM) {
			for (StormCell cell : cells) {
				drawStorm(argb, cx, cy, scale, originX, originZ, windX, windZ, cell);
				if (cell.kind == StormKind.THUNDER) {
					double dx = cell.x - originX;
					double dz = cell.z - originZ;
					if (dx * dx + dz * dz < 120 * 120) {
						warning = true;
					}
				}
			}
		} else {
			for (TwisterBlip blip : twisters) {
				int px = cx + Math.round((float) (blip.x() - originX) * scale);
				int pz = cy + Math.round((float) (blip.z() - originZ) * scale);
				int r = Math.max(3, 2 + blip.size() / 2);
				drawTwister(argb, cx, cy, scale, originX, originZ, windX, windZ, blip);
				labels.add(new TextLabel(
						(px + r + 2f) / SIZE,
						(pz - 4f) / SIZE,
						Component.literal(String.valueOf(blip.size())),
						0xFFE8C060,
						false
				));
				double dx = blip.x() - originX;
				double dz = blip.z() - originZ;
				if (dx * dx + dz * dz < 160 * 160) {
					warning = true;
				}
			}
		}

		fillRect(argb, cx - 2, cy - 2, cx + 2, cy + 2, 0xFFFFFFFF);

		Component status = mode == RadarMode.STORM
				? Component.translatable("gui.gustline.radar_storms", cells.size())
				: Component.translatable("gui.gustline.radar_twisters", twisters.size());
		StormKind dominant = StormKind.RAIN;
		int best = -1;
		for (StormCell cell : cells) {
			int score = cell.kind.isSevere() ? 3 : cell.kind == StormKind.THUNDER ? 2 : 1;
			if (score > best) {
				best = score;
				dominant = cell.kind;
			}
		}
		int strength = ClientStormView.windStrength();
		float gust = ClientStormView.gust();
		float est = ClientStormView.estimatedWindSpeed();
		labels.add(new TextLabel(0.03f, 0.84f, status, 0xFFB8F0D0, false));
		labels.add(new TextLabel(0.03f, 0.88f, Component.translatable("gui.gustline.radar_type_" + dominant.name().toLowerCase()), 0xFFE0C060, false));
		labels.add(new TextLabel(0.03f, 0.92f, Component.translatable("gui.gustline.radar_wind_detail", strength, String.format("%.1f", est), String.format("%.2f", gust)), 0xFF9AD7B8, false));
		labels.add(new TextLabel(0.82f, 0.93f, Component.literal((int) RANGE + "m"), 0xFF9AD7B8, false));
		if (warning || strength >= 7 || dominant.isSevere()) {
			Component warn = mode == RadarMode.TWISTER
					? Component.translatable("gui.gustline.radar_tornado_warning")
					: Component.translatable("gui.gustline.radar_severe");
			labels.add(new TextLabel(0.03f, 0.78f, warn, 0xFFFF5555, false));
		}
		return new Overlay(labels, warning);
	}

	private static void drawWind(int[] argb, int cx, int cy, int radius, float windX, float windZ) {
		float len = Mth.sqrt(windX * windX + windZ * windZ);
		if (len < 1.0e-4f) {
			return;
		}
		float nx = windX / len;
		float nz = windZ / len;
		int tipX = cx + Math.round(nx * (radius - 18));
		int tipZ = cy + Math.round(nz * (radius - 18));
		drawLine(argb, cx, cy, tipX, tipZ, 0xAA66FFDD);
		drawArrowHead(argb, tipX, tipZ, nx, nz, 0xFF66FFDD);
	}

	private static void drawStorm(int[] argb, int cx, int cy, float scale, int originX, int originZ,
								  float windX, float windZ, StormCell cell) {
		int px = cx + Math.round((float) (cell.x - originX) * scale);
		int pz = cy + Math.round((float) (cell.z - originZ) * scale);
		int r = Math.max(3, Math.round(cell.radius * scale));
		int color = cell.kind == StormKind.THUNDER ? 0x8866A0FF : 0x6644CCFF;
		fillDisk(argb, px, pz, r, color);
		fillRect(argb, px - 1, pz - 1, px + 1, pz + 1, cell.kind == StormKind.THUNDER ? 0xFFE8F0FF : 0xFFB8E8FF);
		float len = Mth.sqrt(windX * windX + windZ * windZ);
		if (len > 1.0e-4f) {
			float nx = windX / len;
			float nz = windZ / len;
			int tipX = px + Math.round(nx * (10 + r * 0.35f));
			int tipZ = pz + Math.round(nz * (10 + r * 0.35f));
			drawLine(argb, px, pz, tipX, tipZ, 0xCCFFFFFF);
			drawArrowHead(argb, tipX, tipZ, nx, nz, 0xFFFFFFFF);
		}
	}

	private static void drawTwister(int[] argb, int cx, int cy, float scale, int originX, int originZ,
									float windX, float windZ, TwisterBlip blip) {
		int px = cx + Math.round((float) (blip.x() - originX) * scale);
		int pz = cy + Math.round((float) (blip.z() - originZ) * scale);
		int r = Math.max(3, 2 + blip.size() / 2);
		int fill = blip.predicted() ? 0x6688AADD : 0x88FFCC66;
		int core = blip.predicted() ? 0xFFAACCFF : 0xFFFFEE88;
		fillDisk(argb, px, pz, r, fill);
		fillRect(argb, px - 1, pz - 1, px + 2, pz + 2, core);
		if (blip.predicted()) {
			drawCircle(argb, px, pz, r + 4, 0xAAFF4444);
		} else {
			drawCircle(argb, px, pz, r + 5, 0xAAFF3333);
		}
		float vx = (float) blip.vx();
		float vz = (float) blip.vz();
		float len = Mth.sqrt(vx * vx + vz * vz);
		if (len < 1.0e-4f) {
			vx = windX;
			vz = windZ;
			len = Mth.sqrt(vx * vx + vz * vz);
		}
		if (len > 1.0e-4f) {
			float nx = vx / len;
			float nz = vz / len;
			int tipX = px + Math.round(nx * (14 + blip.size()));
			int tipZ = pz + Math.round(nz * (14 + blip.size()));
			drawLine(argb, px, pz, tipX, tipZ, 0xCCFFE08A);
			drawArrowHead(argb, tipX, tipZ, nx, nz, 0xFFFFD060);
		}
	}

	private static void fill(int[] argb, int color) {
		for (int i = 0; i < argb.length; i++) {
			argb[i] = color;
		}
	}

	private static void fillRect(int[] argb, int x0, int y0, int x1, int y1, int color) {
		for (int y = Math.max(0, y0); y <= Math.min(SIZE - 1, y1); y++) {
			for (int x = Math.max(0, x0); x <= Math.min(SIZE - 1, x1); x++) {
				argb[y * SIZE + x] = color;
			}
		}
	}

	private static void fillDisk(int[] argb, int cx, int cy, int radius, int color) {
		int r2 = radius * radius;
		for (int dy = -radius; dy <= radius; dy++) {
			for (int dx = -radius; dx <= radius; dx++) {
				if (dx * dx + dy * dy <= r2) {
					int x = cx + dx;
					int y = cy + dy;
					if ((x | y) >= 0 && x < SIZE && y < SIZE) {
						argb[y * SIZE + x] = color;
					}
				}
			}
		}
	}

	private static void drawCircle(int[] argb, int cx, int cy, int radius, int color) {
		for (int a = 0; a < 360; a += 2) {
			double rad = Math.toRadians(a);
			int x = cx + (int) Math.round(Math.cos(rad) * radius);
			int y = cy + (int) Math.round(Math.sin(rad) * radius);
			if ((x | y) >= 0 && x < SIZE && y < SIZE) {
				argb[y * SIZE + x] = color;
			}
		}
	}

	private static void hline(int[] argb, int x0, int x1, int y, int color) {
		if (y < 0 || y >= SIZE) {
			return;
		}
		for (int x = Math.max(0, x0); x <= Math.min(SIZE - 1, x1); x++) {
			argb[y * SIZE + x] = color;
		}
	}

	private static void vline(int[] argb, int x, int y0, int y1, int color) {
		if (x < 0 || x >= SIZE) {
			return;
		}
		for (int y = Math.max(0, y0); y <= Math.min(SIZE - 1, y1); y++) {
			argb[y * SIZE + x] = color;
		}
	}

	private static void drawLine(int[] argb, int x0, int y0, int x1, int y1, int color) {
		int dx = Math.abs(x1 - x0);
		int dy = Math.abs(y1 - y0);
		int sx = x0 < x1 ? 1 : -1;
		int sy = y0 < y1 ? 1 : -1;
		int err = dx - dy;
		int x = x0;
		int y = y0;
		while (true) {
			if ((x | y) >= 0 && x < SIZE && y < SIZE) {
				argb[y * SIZE + x] = color;
			}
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

	private static void drawArrowHead(int[] argb, int tipX, int tipZ, float nx, float nz, int color) {
		float px = -nz;
		float pz = nx;
		int leftX = tipX - Math.round(nx * 5 + px * 3);
		int leftZ = tipZ - Math.round(nz * 5 + pz * 3);
		int rightX = tipX - Math.round(nx * 5 - px * 3);
		int rightZ = tipZ - Math.round(nz * 5 - pz * 3);
		drawLine(argb, tipX, tipZ, leftX, leftZ, color);
		drawLine(argb, tipX, tipZ, rightX, rightZ, color);
	}

	private static void drawTinyString(int[] argb, int x, int y, String text, int color) {
		drawTinyStringScaled(argb, x, y, text, color, 1);
	}

	private static void drawTinyStringScaled(int[] argb, int x, int y, String text, int color, int scale) {
		int cursor = x;
		int step = 4 * scale;
		for (int i = 0; i < text.length(); i++) {
			drawGlyphScaled(argb, cursor, y, text.charAt(i), color, scale);
			cursor += step;
		}
	}

	private static void drawGlyph(int[] argb, int x, int y, char ch, int color) {
		drawGlyphScaled(argb, x, y, ch, color, 1);
	}

	private static void drawGlyphScaled(int[] argb, int x, int y, char ch, int color, int scale) {
		int bits = switch (Character.toUpperCase(ch)) {
			case 'N' -> 0b101_101_111_101_101;
			case 'E' -> 0b111_100_111_100_111;
			case 'S' -> 0b111_100_111_001_111;
			case 'W' -> 0b101_101_101_111_010;
			case 'R' -> 0b110_101_110_101_101;
			case 'A' -> 0b010_101_111_101_101;
			case 'G' -> 0b011_100_101_101_011;
			case 'M' -> 0b101_111_101_101_101;
			case ':' -> 0b000_010_000_010_000;
			case '0' -> 0b111_101_101_101_111;
			case '1' -> 0b010_110_010_010_111;
			case '2' -> 0b111_001_111_100_111;
			case '3' -> 0b111_001_111_001_111;
			case '4' -> 0b101_101_111_001_001;
			case '5' -> 0b111_100_111_001_111;
			case '6' -> 0b111_100_111_101_111;
			case '7' -> 0b111_001_001_001_001;
			case '8' -> 0b111_101_111_101_111;
			case '9' -> 0b111_101_111_001_111;
			default -> 0;
		};
		int s = Math.max(1, scale);
		for (int row = 0; row < 5; row++) {
			for (int col = 0; col < 3; col++) {
				if ((bits & (1 << (14 - (row * 3 + col)))) != 0) {
					for (int dy = 0; dy < s; dy++) {
						for (int dx = 0; dx < s; dx++) {
							int px = x + col * s + dx;
							int py = y + row * s + dy;
							if ((px | py) >= 0 && px < SIZE && py < SIZE) {
								argb[py * SIZE + px] = color;
							}
						}
					}
				}
			}
		}
	}
}
