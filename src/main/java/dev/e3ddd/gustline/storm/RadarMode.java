package dev.e3ddd.gustline.storm;

public enum RadarMode {
	STORM,
	TWISTER;

	public static RadarMode byOrdinal(int ordinal) {
		RadarMode[] values = values();
		if (ordinal < 0 || ordinal >= values.length) {
			return STORM;
		}
		return values[ordinal];
	}
}
