package io.github.gwmandrona.dfworlds.terrain;

import io.github.gwmandrona.dfworlds.model.RockLayers;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The rock of one exported profile, stretched to fill the ground from the surface to the magma sea. Stones and ores that
 * Minecraft lacks become the nearest thing it has.
 */
final class RealRock {
	private static final Map<String, Block> STONES = Map.ofEntries(
		Map.entry("ANDESITE", Block.ANDESITE), Map.entry("BASALT", Block.BASALT), Map.entry("CHALK", Block.CHALK),
		Map.entry("CHERT", Block.STONE), Map.entry("CLAYSTONE", Block.TERRACOTTA), Map.entry("CONGLOMERATE", Block.TUFF),
		Map.entry("DACITE", Block.TUFF), Map.entry("DIORITE", Block.DIORITE), Map.entry("DOLOMITE", Block.LIMESTONE),
		Map.entry("GABBRO", Block.GABBRO), Map.entry("GNEISS", Block.STONE), Map.entry("GRANITE", Block.GRANITE),
		Map.entry("LIMESTONE", Block.LIMESTONE), Map.entry("MARBLE", Block.CHALK), Map.entry("MUDSTONE", Block.PACKED_MUD),
		// A whole layer of real obsidian could not be mined without diamonds.
		Map.entry("OBSIDIAN", Block.GABBRO), Map.entry("PHYLLITE", Block.SLATE), Map.entry("QUARTZITE", Block.DIORITE),
		Map.entry("RHYOLITE", Block.ANDESITE), Map.entry("ROCK_SALT", Block.CHALK), Map.entry("SANDSTONE", Block.SANDSTONE),
		Map.entry("SCHIST", Block.TUFF), Map.entry("SHALE", Block.STONE), Map.entry("SILTSTONE", Block.STONE),
		Map.entry("SLATE", Block.SLATE));

	/** One vein or cluster and how much of the layer's veins it and those before it make up. */
	private record Share(double upTo, Block ore, Block before) {
	}

	/** Shares are of the depth between the surface and the magma sea. */
	private record Stratum(double upTo, Block rock, List<Share> veins) {
	}

	private final Stratum[] strata;

	private RealRock(Stratum[] strata) {
		this.strata = strata;
	}

	/** Null if the profile has no rock, only soil or nothing. */
	static RealRock of(List<RockLayers.Layer> profile) {
		List<RockLayers.Layer> rock = profile.stream().filter(layer -> !layer.isSoil()).toList();
		if (rock.isEmpty()) {
			return null;
		}
		double total = rock.stream().mapToInt(RockLayers.Layer::thickness).sum();
		Stratum[] strata = new Stratum[rock.size()];
		int depth = 0;
		for (int i = 0; i < strata.length; i++) {
			RockLayers.Layer layer = rock.get(i);
			depth += layer.thickness();
			Block block = stone(layer);
			strata[i] = new Stratum(depth / total, block, veins(layer, block));
		}
		return new RealRock(strata);
	}

	private Stratum at(double depth) {
		for (Stratum stratum : strata) {
			if (depth < stratum.upTo) {
				return stratum;
			}
		}
		return strata[strata.length - 1];
	}

	/** @param depth 0 at the surface, 1 at the magma sea */
	Block rock(double depth) {
		return at(depth).rock;
	}

	/**
	 * What a vein in this layer holds, for a roll from 0 to 1. The plain rock if Minecraft has nothing like it.
	 *
	 * @param old as it was when tin was the only ore of the mod's own up here
	 */
	Block vein(double depth, double roll, boolean old) {
		Stratum stratum = at(depth);
		for (Share share : stratum.veins) {
			if (roll < share.upTo) {
				return old ? share.before : share.ore;
			}
		}
		return stratum.rock;
	}

	private static Block stone(RockLayers.Layer layer) {
		Block known = STONES.get(id(layer.stone()));
		if (known != null) {
			return known;
		}
		return switch (layer.type()) {
			case "IGNEOUS_EXTRUSIVE" -> Block.ANDESITE;
			case "IGNEOUS_INTRUSIVE" -> Block.GRANITE;
			case "METAMORPHIC" -> Block.SLATE;
			default -> Block.STONE;
		};
	}

	private static List<Share> veins(RockLayers.Layer layer, Block rock) {
		Map<String, Integer> frequencies = new HashMap<>();
		double total = 0;
		for (RockLayers.Vein vein : layer.veins()) {
			frequencies.merge(vein.shape(), Math.max(1, vein.frequency()), Integer::sum);
		}
		double[] sizes = new double[layer.veins().size()];
		for (int i = 0; i < sizes.length; i++) {
			RockLayers.Vein vein = layer.veins().get(i);
			double all = switch (vein.shape()) {
				case "VEIN", "CLUSTER" -> 4;
				case "CLUSTER_SMALL" -> 2;
				default -> 0.5;
			};
			sizes[i] = all * Math.max(1, vein.frequency()) / frequencies.get(vein.shape());
			total += sizes[i];
		}
		List<Share> shares = new ArrayList<>();
		double upTo = 0;
		for (int i = 0; i < sizes.length; i++) {
			upTo += sizes[i] / total;
			Block before = ore(id(layer.veins().get(i).stone()), rock), late = lateOre(id(layer.veins().get(i).stone()), rock);
			shares.add(new Share(upTo, late == null ? before : late, before));
		}
		return shares;
	}

	/** Ores of the metals that the mod got later. Null for the others. */
	private static Block lateOre(String id, Block rock) {
		boolean deep = Geology.isDeep(rock);
		return switch (id) {
			case "SPHALERITE" -> deep ? Block.DEEP_ZINC_ORE : Block.ZINC_ORE;
			case "GARNIERITE" -> deep ? Block.DEEP_NICKEL_ORE : Block.NICKEL_ORE;
			case "BISMUTHINITE" -> deep ? Block.DEEP_BISMUTH_ORE : Block.BISMUTH_ORE;
			case "NATIVE_SILVER", "HORN_SILVER" -> deep ? Block.DEEP_SILVER_ORE : Block.SILVER_ORE;
			case "GALENA" -> deep ? Block.DEEP_LEAD_ORE : Block.LEAD_ORE;
			case "NATIVE_PLATINUM" -> deep ? Block.DEEP_PLATINUM_ORE : Block.PLATINUM_ORE;
			default -> null;
		};
	}

	/** What the vein was in land from before those came. */
	private static Block ore(String id, Block rock) {
		boolean deep = Geology.isDeep(rock);
		return switch (id) {
			case "HEMATITE", "LIMONITE", "MAGNETITE" -> deep ? Block.DEEP_IRON_ORE : Block.IRON_ORE;
			case "CASSITERITE" -> deep ? Block.DEEP_TIN_ORE : Block.TIN_ORE;
			case "NATIVE_COPPER", "MALACHITE", "TETRAHEDRITE" -> deep ? Block.DEEP_COPPER_ORE : Block.COPPER_ORE;
			// The precious metals were all gold then, and aluminum still is.
			case "NATIVE_GOLD", "NATIVE_SILVER", "HORN_SILVER", "NATIVE_PLATINUM", "NATIVE_ALUMINUM" ->
				deep ? Block.DEEP_GOLD_ORE : Block.GOLD_ORE;
			case "CINNABAR" -> deep ? Block.DEEP_REDSTONE_ORE : Block.REDSTONE_ORE;
			case "LIGNITE" -> deep ? Block.DEEP_COAL_ORE : Block.COAL_ORE;
			// The rock that diamonds are found in.
			case "KIMBERLITE" -> deep ? Block.DEEP_DIAMOND_ORE : Block.DIAMOND_ORE;
			default -> {
				if (id.contains("COAL")) {
					yield deep ? Block.DEEP_COAL_ORE : Block.COAL_ORE;
				}
				if (id.contains("DIAMOND")) {
					yield deep ? Block.DEEP_DIAMOND_ORE : Block.DIAMOND_ORE;
				}
				if (id.contains("LAPIS")) {
					yield deep ? Block.DEEP_LAPIS_ORE : Block.LAPIS_ORE;
				}
				// Emerald is a kind of beryl.
				if (id.contains("EMERALD") || id.contains("BERYL")) {
					yield deep ? Block.DEEP_EMERALD_ORE : Block.EMERALD_ORE;
				}
				yield rock;
			}
		};
	}

	/** The game's own ids are not consistent about spaces. */
	private static String id(String raw) {
		return raw.toUpperCase(Locale.ROOT).replace(' ', '_');
	}
}
