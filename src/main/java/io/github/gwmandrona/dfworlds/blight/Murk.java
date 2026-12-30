package io.github.gwmandrona.dfworlds.blight;

import net.minecraft.network.FriendlyByteBuf;

/**
 * A cloud that creeps over cursed land in a straight line. Everybody can work out where it is, so it is sent only once.
 *
 * @param x    where it started, and so is z
 * @param dx   blocks that it moves in a tick, and so is dz
 * @param born game time, as is {@code dies}
 */
public record Murk(int id, int color, float radius, double x, double z, double dx, double dz, long born, long dies) {
	/** How high above the ground it reaches. */
	public static final int HEIGHT = 9;
	/** Ticks that it takes to gather, and to disperse. */
	private static final int FADES = 80;

	public double x(double now) { return x + dx * (now - born); }
	public double z(double now) { return z + dz * (now - born); }

	/** From 0 to 1. */
	public float thickness(double now) { return (float) Math.clamp(Math.min(now - born, dies - now) / FADES, 0, 1); }

	/** True where it can be felt, which is not quite where it can be seen. */
	public boolean covers(double atX, double atZ, long now) { return thickness(now) > 0.5F && Math.hypot(atX - x(now), atZ - z(now)) < radius - 1; }

	Murk until(long end) { return new Murk(id, color, radius, x, z, dx, dz, born, Math.min(dies, end)); }

	void write(FriendlyByteBuf buffer) {
		buffer.writeVarInt(id);
		buffer.writeInt(color);
		buffer.writeFloat(radius);
		buffer.writeDouble(x);
		buffer.writeDouble(z);
		buffer.writeDouble(dx);
		buffer.writeDouble(dz);
		buffer.writeLong(born);
		buffer.writeLong(dies);
	}

	static Murk read(FriendlyByteBuf buffer) {
		return new Murk(buffer.readVarInt(), buffer.readInt(), buffer.readFloat(), buffer.readDouble(), buffer.readDouble(), buffer.readDouble(), buffer.readDouble(), buffer.readLong(), buffer.readLong());
	}
}
