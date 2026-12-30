package io.github.gwmandrona.dfworlds.blight;

import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Region;
import io.github.gwmandrona.dfworlds.model.WorldTile;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;

/**
 * Deals each evil region of a world its curse. The export does not say what they are, so they follow from the world's name and
 * the region's number, and are the same in every save. Nothing about that is saved: never change the order in which the dice
 * fall here.
 */
public final class Blights {
	private static final List<String> FOUL = List.of("vile", "foul", "horrid", "putrid", "loathsome", "repugnant", "festering");
	private static final List<String> BLOOD = List.of("dwarf blood", "elf blood", "human blood", "goblin blood", "troll blood", "giant blood");
	private static final List<Object[]> FILTH = List.of(new Object[] {"slime", 0x6B8F2A}, new Object[] {"ichor", 0xB08A2E}, new Object[] {"goo", 0x7A3F8C}, new Object[] {"filth", 0x5E4A2B},
		new Object[] {"ooze", 0x2F6B5B}, new Object[] {"mucus", 0xA7B36A});
	private static final List<String> UNHOLY = List.of("creeping", "haunting", "wicked", "accursed", "unholy", "malignant", "abhorrent");
	private static final List<Object[]> VAPORS = List.of(new Object[] {"murk", 0x3A3F46}, new Object[] {"fog", 0x8A9A8C}, new Object[] {"dust", 0xA08A5A}, new Object[] {"ash", 0x55504E},
		new Object[] {"miasma", 0x74507E}, new Object[] {"gloom", 0x2E2A44});
	private static final List<Harm> AILMENTS = List.of(Harm.SICKENS, Harm.BLISTERS, Harm.NUMBS, Harm.WEAKENS, Harm.BLINDS);

	private final Map<Integer, Blight> known = new HashMap<>();
	private final Map<Coord, Region> regions = new HashMap<>();
	private final long seed;

	/** @param world as it was exported, without what happened since */
	public Blights(DfWorld world) {
		seed = world.name().hashCode() * 31L + world.width();
		Map<Integer, Integer> evil = new HashMap<>();
		world.regions().forEach(region -> region.tiles().forEach(tile -> {
			regions.put(tile, region);
			WorldTile land = world.tile(tile.x(), tile.y());
			if (land != null && land.isEvil()) evil.merge(region.id(), land.biome().isOcean() ? 1 : 1000, Integer::sum);
		}));
		// The largest lands first. Neighbors in this order never have the same curse.
		List<Integer> order = evil.keySet().stream().sorted(Comparator.comparing((Integer id) -> -evil.get(id)).thenComparing(id -> id)).toList();
		for (int i = 0; i < order.size(); i++) known.put(order.get(i), deal(order.get(i), i));
	}

	/** The curse that lies on this tile while it is evil. Tiles off the map have none. */
	public Optional<Blight> of(Coord tile) {
		Region region = regions.get(tile);
		return region == null ? Optional.empty() : Optional.of(of(region.id()));
	}

	public Optional<Region> regionOf(Coord tile) { return Optional.ofNullable(regions.get(tile)); }

	/** A region that was not evil when the world was exported has one too, for when evil spreads there. */
	public synchronized Blight of(int region) { return known.computeIfAbsent(region, id -> deal(id, Math.floorMod(id * 7 + 3, 6))); }

	private Blight deal(int region, int place) {
		long spread = (seed + region * 1009L) * 0x9E3779B97F4A7C15L;
		Random dice = new Random(spread ^ spread >>> 32);
		// All dice fall for each land, so that a change to one curse leaves the rest alone.
		Object[] filth = pick(dice, FILTH), vapor = pick(dice, VAPORS);
		String foul = pick(dice, FOUL), unholy = pick(dice, UNHOLY), blood = pick(dice, BLOOD);
		Harm first = pick(dice, AILMENTS), second = pick(dice, AILMENTS);
		String word = dice.nextBoolean() ? "husk" : "thrall";
		Fall rain = new Fall(foul + " " + filth[0], (int) filth[1], first), bloodRain = new Fall(blood, 0x8E1414, Harm.NONE);
		Fall husks = new Fall(unholy + " " + vapor[0], (int) vapor[1], Harm.HUSKS), cloud = new Fall(husks.name(), husks.color(), second);
		return switch (Math.floorMod(place, 6)) {
			case 0 -> new Blight(region, bloodRain, husks, false, word);
			case 1 -> new Blight(region, rain, null, true, word);
			case 2 -> new Blight(region, null, husks, false, word);
			case 3 -> new Blight(region, bloodRain, null, true, word);
			case 4 -> new Blight(region, rain, cloud, false, word);
			default -> new Blight(region, null, cloud, true, word);
		};
	}

	private static <T> T pick(Random dice, List<T> from) { return from.get(dice.nextInt(from.size())); }
}
