package io.github.gwmandrona.dfworlds.travel;

import java.util.List;

/** The way between two places on the world map, as a line of points. */
public record Route(List<Stop> stops) {
	/** Blocks a traveler on foot covers in one game tick. */
	private static final double WALKING = 4.3 / 20;

	/**
	 * @param x      block position
	 * @param length blocks from the stop before this one
	 * @param effort the same, but counting hard ground as longer and roads as shorter
	 * @param afloat true if the traveler reaches it by boat
	 */
	public record Stop(int x, int z, double length, double effort, boolean afloat) {
	}

	public Route {
		stops = List.copyOf(stops);
	}

	public double length() {
		return stops.stream().mapToDouble(Stop::length).sum();
	}

	/** @param speed 1 on foot */
	public int ticks(double speed) {
		return ticksTo(stops.size() - 1, speed);
	}

	/** How long it takes to reach this stop, counted from 0. */
	public int ticksTo(int stop, double speed) {
		return (int) Math.round(stops.subList(0, stop + 1).stream().mapToDouble(Stop::effort).sum() / WALKING / speed);
	}

	/** How much of the way lies behind a traveler at this stop, from 0 to 1. */
	public double shareAt(int stop) {
		double all = length();
		return all == 0 ? 1 : stops.subList(0, stop + 1).stream().mapToDouble(Stop::length).sum() / all;
	}
}
