package io.github.gwmandrona.dfworlds.ship;

import io.github.gwmandrona.dfworlds.caravan.Road;
import java.util.List;

/** Where a trading ship is after so many blocks of her way, and which way she points. She takes corners wide, and turns side on at both piers. */
public final class Course {
	/** Blocks before and after a corner that she needs to turn. */
	private static final double WIDE = 12;
	/** This far from the pier she lies beside it, and beyond the second she has her usual course. */
	private static final double BESIDE = 12, OFF = 30;

	private final List<Road.Point> points;
	private final double[] reached;
	private final float from, to;

	/**
	 * @param from which way she lies where she sets out, in Minecraft's degrees
	 * @param to   the same where she goes
	 */
	public Course(Road way, float from, float to) {
		points = way.points();
		reached = new double[points.size()];
		for (int i = 1; i < reached.length; i++) reached[i] = reached[i - 1] + points.get(i - 1).distance(points.get(i).x(), points.get(i).z());
		this.from = from;
		this.to = to;
	}

	public double length() { return reached[reached.length - 1]; }

	private double[] on(double travelled) {
		double at = Math.clamp(travelled, 0, length());
		int i = 1;
		while (i < reached.length - 1 && at > reached[i]) i++;
		double stretch = reached[i] - reached[i - 1], share = stretch == 0 ? 0 : (at - reached[i - 1]) / stretch;
		Road.Point a = points.get(i - 1), b = points.get(i);
		return new double[] {a.x() + (b.x() - a.x()) * share, a.z() + (b.z() - a.z()) * share};
	}

	/** x and z of her middle. */
	public double[] at(double travelled) {
		double wide = Math.min(WIDE, Math.min(Math.max(0, travelled), Math.max(0, length() - travelled)));
		double x = 0, z = 0;
		int parts = 0;
		for (int i = -4; i <= 4; i++) {
			double[] on = on(travelled + wide * i / 4);
			x += on[0];
			z += on[1];
			parts++;
		}
		return new double[] {x / parts, z / parts};
	}

	public float yaw(double travelled) {
		double[] before = at(travelled - 3), after = at(travelled + 3);
		float ahead = (float) Math.toDegrees(Math.atan2(before[0] - after[0], after[1] - before[1]));
		double left = length() - travelled;
		if (travelled < OFF && travelled <= left) return blend(from, ahead, (travelled - BESIDE) / (OFF - BESIDE));
		if (left < OFF) return blend(to, ahead, (left - BESIDE) / (OFF - BESIDE));
		return ahead;
	}

	private static float blend(float a, float b, double share) {
		double part = Math.clamp(share, 0, 1), soft = part * part * (3 - 2 * part), turn = (b - a) % 360;
		if (turn > 180) turn -= 360;
		if (turn < -180) turn += 360;
		return (float) (a + turn * soft);
	}
}
