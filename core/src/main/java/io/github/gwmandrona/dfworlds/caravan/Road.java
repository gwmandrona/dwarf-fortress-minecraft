package io.github.gwmandrona.dfworlds.caravan;

import io.github.gwmandrona.dfworlds.travel.Route;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The way a caravan takes, close enough to walk it: along the road where there is one, and around ponds and rivers. */
public final class Road {
	/** Blocks between two points of the way. */
	private static final int STRIDE = 96;
	/** How far aside the way may go for a road or dry land. */
	private static final int ASIDE = 56;
	private static final int STEP = 8;

	public enum Land { ROAD, DRY, WET }

	@FunctionalInterface
	public interface Survey {
		Land at(int x, int z);
	}

	/** Block positions. */
	public record Point(int x, int z) {
		public double distance(double toX, double toZ) { return Math.hypot(toX - x, toZ - z); }
	}

	private final List<Point> points;
	/** Blocks from the start to each point. */
	private final double[] reached;

	public Road(List<Point> points) {
		if (points.isEmpty()) throw new IllegalArgumentException("A way needs a start");
		this.points = List.copyOf(points);
		reached = new double[points.size()];
		for (int i = 1; i < reached.length; i++) {
			reached[i] = reached[i - 1] + points.get(i - 1).distance(points.get(i).x(), points.get(i).z());
		}
	}

	/** Follows a route across the world map, whose stops are the middles of tiles, and looks for better ground near it. */
	public static Road along(Route route, Survey land) {
		List<Point> rough = new ArrayList<>();
		for (Route.Stop stop : route.stops()) rough.add(new Point(stop.x(), stop.z()));
		Road straight = new Road(rough);
		List<Point> points = new ArrayList<>(List.of(rough.getFirst()));
		int strides = (int) (straight.length() / STRIDE);
		for (int i = 1; i < strides; i++) {
			Point better = nearby(straight.at(i * straight.length() / strides), land);
			if (!better.equals(points.getLast())) points.add(better);
		}
		if (!rough.getLast().equals(points.getLast())) points.add(rough.getLast());
		return new Road(points);
	}

	/** The nearest road, or else the nearest dry land, or else the same point. */
	private static Point nearby(Point from, Survey land) {
		Point dry = null;
		for (int ring = 0; ring <= ASIDE; ring += STEP) {
			for (int dz = -ring; dz <= ring; dz += STEP) {
				for (int dx = -ring; dx <= ring; dx += STEP) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
					Land here = land.at(from.x() + dx, from.z() + dz);
					if (here == Land.ROAD) return new Point(from.x() + dx, from.z() + dz);
					if (here == Land.DRY && dry == null) dry = new Point(from.x() + dx, from.z() + dz);
				}
			}
		}
		return dry == null ? from : dry;
	}

	public List<Point> points() { return points; }
	public double length() { return reached[reached.length - 1]; }

	/** Where someone is who has come this many blocks. */
	public Point at(double travelled) {
		if (travelled <= 0) return points.getFirst();
		for (int i = 1; i < reached.length; i++) {
			if (travelled > reached[i]) continue;
			double share = (travelled - reached[i - 1]) / (reached[i] - reached[i - 1]);
			Point a = points.get(i - 1), b = points.get(i);
			return new Point((int) Math.round(a.x() + (b.x() - a.x()) * share), (int) Math.round(a.z() + (b.z() - a.z()) * share));
		}
		return points.getLast();
	}

	/** How far someone at this position has come, if they were at {@code travelled} before. Never less than that. */
	public double progress(double travelled, double x, double z) {
		double best = travelled, nearest = at(travelled).distance(x, z);
		for (double t = travelled + 1; t <= Math.min(length(), travelled + 32); t++) {
			double distance = at(t).distance(x, z);
			if (distance < nearest) {
				nearest = distance;
				best = t;
			}
		}
		return best;
	}

	/** What a map needs to judge its dangers. */
	public Route toRoute() {
		List<Route.Stop> stops = new ArrayList<>();
		for (int i = 0; i < points.size(); i++) {
			double length = i == 0 ? 0 : reached[i] - reached[i - 1];
			stops.add(new Route.Stop(points.get(i).x(), points.get(i).z(), length, length, false));
		}
		return new Route(stops);
	}

	public Road reversed() {
		List<Point> back = new ArrayList<>(points);
		Collections.reverse(back);
		return new Road(back);
	}
}
