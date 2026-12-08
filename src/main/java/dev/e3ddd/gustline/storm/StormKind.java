package dev.e3ddd.gustline.storm;

public enum StormKind {
	RAIN,
	THUNDER;

	public static StormKind byOrdinal(int ordinal) {
		StormKind[] values = values();
		if (ordinal < 0 || ordinal >= values.length) {
			return RAIN;
		}
		return values[ordinal];
	}
}
