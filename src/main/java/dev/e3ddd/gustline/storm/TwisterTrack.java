package dev.e3ddd.gustline.storm;

import java.util.UUID;

public final class TwisterTrack {
	public final UUID id;
	public double x;
	public double z;
	public int size;
	public int life;
	public int formIn;
	public boolean active;

	public TwisterTrack(UUID id, double x, double z, int size, int life, int formIn, boolean active) {
		this.id = id;
		this.x = x;
		this.z = z;
		this.size = size;
		this.life = life;
		this.formIn = formIn;
		this.active = active;
	}

	public boolean isPredicted() {
		return !this.active || this.formIn > 0;
	}
}
