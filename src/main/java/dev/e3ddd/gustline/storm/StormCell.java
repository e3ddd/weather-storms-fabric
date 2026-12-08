package dev.e3ddd.gustline.storm;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public final class StormCell {
	public static final Codec<StormCell> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.DOUBLE.fieldOf("x").forGetter(cell -> cell.x),
			Codec.DOUBLE.fieldOf("z").forGetter(cell -> cell.z),
			Codec.FLOAT.fieldOf("radius").forGetter(cell -> cell.radius),
			Codec.INT.fieldOf("kind").forGetter(cell -> cell.kind.ordinal()),
			Codec.INT.fieldOf("life").forGetter(cell -> cell.life)
	).apply(instance, StormCell::new));

	public double x;
	public double z;
	public float radius;
	public final StormKind kind;
	public int life;

	public StormCell(double x, double z, float radius, int kind, int life) {
		this(x, z, radius, StormKind.byOrdinal(kind), life);
	}

	public StormCell(double x, double z, float radius, StormKind kind, int life) {
		this.x = x;
		this.z = z;
		this.radius = radius;
		this.kind = kind;
		this.life = life;
	}

	public boolean contains(double worldX, double worldZ) {
		double dx = worldX - this.x;
		double dz = worldZ - this.z;
		return dx * dx + dz * dz <= (double) this.radius * this.radius;
	}
}
