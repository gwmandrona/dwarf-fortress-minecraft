package io.github.gwmandrona.dfworlds.scar;

import io.github.gwmandrona.dfworlds.beast.Attack;
import io.github.gwmandrona.dfworlds.beast.Form;
import io.github.gwmandrona.dfworlds.beast.Forms;
import io.github.gwmandrona.dfworlds.building.Culture;
import io.github.gwmandrona.dfworlds.building.Drawing;
import io.github.gwmandrona.dfworlds.building.Kind;
import io.github.gwmandrona.dfworlds.building.Look;
import io.github.gwmandrona.dfworlds.building.Memorial;
import io.github.gwmandrona.dfworlds.building.Region;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.WorldTile;
import io.github.gwmandrona.dfworlds.monster.Breed;
import io.github.gwmandrona.dfworlds.story.History;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** What there is to see at a {@link Scar}, and whose it is. */
public final class ScarPlan {
	public enum Sort { GRAVE, REMAINS, IMPALED, HANGED, HEAP, MOUND, MONUMENT, DUEL, CAMP, LINE, TRACK, BEAST_BONES, WRECK }

	/**
	 * One thing that stands or lies there.
	 *
	 * @param x       steps from the middle for someone whom the enemy comes to from the south, as is z. Its y 0 is the ground there.
	 * @param figures whom it is about, if they have names
	 * @param battle  what it is left of, or null for the work of a beast
	 * @param unnamed how many without a name lie there too
	 */
	public record Piece(Sort sort, int x, int z, Drawing drawing, Look look, List<Integer> figures, Battle battle, int unnamed) {
		/** Whoever lies here alone, or -1. */
		public int who() { return figures.size() == 1 && (sort == Sort.GRAVE || sort == Sort.REMAINS || sort == Sort.IMPALED) ? figures.getFirst() : -1; }

		public boolean follows() { return DRAPED.contains(sort); }
	}

	/** True for what follows the ground, where everything else stands level. */
	private static final Set<Sort> DRAPED = Set.of(Sort.TRACK, Sort.LINE, Sort.DUEL, Sort.HEAP, Sort.MOUND);

	public static final int MOST_GRAVES = 30, MOST_REMAINS = 22;
	private static final int MOST_IMPALED = 12, MOST_TREES = 5, MOST_HEAPS = 4;
	/** After so many years, wood has rotted and stones have moss. */
	private static final int OLD = 30;
	/** More dead than this without a name get a mound. */
	private static final int MANY = 8;

	private final History history;
	private final Scar scar;
	private final Region region;
	private final int year;
	private final boolean old;
	private final Random dice;
	private final List<Piece> pieces = new ArrayList<>();
	private final Set<Integer> placed = new HashSet<>();
	private final Set<Long> taken = new HashSet<>();

	private ScarPlan(History history, Scar scar, int year) {
		this.history = history;
		this.scar = scar;
		this.year = year;
		Coord at = WorldScale.of(history.world()).tileAt(scar.x(), scar.z());
		WorldTile tile = history.world().tile(at.x(), at.y());
		region = tile == null ? Region.OAK : Region.of(tile.biome());
		old = year - scar.year() >= OLD;
		dice = new Random(scar.id() * 0x9E3779B97F4A7C15L);
	}

	/** @param year when it is drawn, which decides how overgrown it is. The same scar in the same year always looks the same. */
	public static List<Piece> of(History history, Scar scar, int year) {
		ScarPlan plan = new ScarPlan(history, scar, year);
		if (scar.isBattle()) plan.battlefield();
		else plan.lair();
		return List.copyOf(plan.pieces);
	}

	private Look look(Culture culture, int taste) { return new Look(culture, region, Kind.HOME, 1, scar.id() * 31 + taste); }

	/** How a people builds. */
	public static Culture cultureOf(String race) {
		return switch (race.toUpperCase(java.util.Locale.ROOT)) {
			case "DWARF" -> Culture.DWARF;
			case "ELF" -> Culture.ELF;
			case "GOBLIN", "TROLL", "OGRE" -> Culture.GOBLIN;
			default -> Culture.HUMAN;
		};
	}

	// --- Room --------------------------------------------------------------------------------------------------------

	private static long key(int x, int z) { return (long) x << 32 ^ z & 0xFFFFFFFFL; }

	private boolean isFree(int x, int z, int reachX, int reachZ) {
		if (Math.abs(x) + reachX > Scar.WIDTH || Math.abs(z) + reachZ > Scar.LENGTH) return false;
		for (int dx = -reachX; dx <= reachX; dx++) for (int dz = -reachZ; dz <= reachZ; dz++) if (taken.contains(key(x + dx, z + dz))) return false;
		return true;
	}

	/** Puts it there if there is room. */
	private boolean put(Sort sort, int x, int z, Drawing drawing, Look look, List<Integer> figures, Battle battle, int unnamed) {
		int[] reach = new int[2];
		drawing.each((dx, dy, dz, brick) -> {
			reach[0] = Math.max(reach[0], Math.abs(dx));
			reach[1] = Math.max(reach[1], Math.abs(dz));
		});
		if (!isFree(x, z, reach[0], reach[1])) return false;
		for (int dx = -reach[0]; dx <= reach[0]; dx++) for (int dz = -reach[1]; dz <= reach[1]; dz++) taken.add(key(x + dx, z + dz));
		pieces.add(new Piece(sort, x, z, drawing, look, List.copyOf(figures), battle, unnamed));
		placed.addAll(figures);
		return true;
	}

	private long count(Sort sort) { return pieces.stream().filter(p -> p.sort() == sort).count(); }

	/** Tries a few spots in this strip of land. */
	private boolean scatter(int nearest, int farthest, java.util.function.BiPredicate<Integer, Integer> put) {
		for (int i = 0; i < 24; i++) {
			int x = dice.nextInt(2 * Scar.WIDTH - 7) - Scar.WIDTH + 4, z = nearest + dice.nextInt(farthest - nearest + 1);
			if (put.test(x, z)) return true;
		}
		return false;
	}

	// --- Battles -----------------------------------------------------------------------------------------------------

	private void battlefield() {
		Battle greatest = scar.greatest();
		int dead = scar.dead();
		Culture victors = cultureOf(Scars.raceOf(history, greatest.victor()));
		put(Sort.MONUMENT, 0, 0, Memorial.monument(look(victors, 1), dead > 150 ? 2 : dead > 40 ? 1 : 0, old), look(victors, 1), List.of(), greatest, dead);
		// The greatest first, because it leaves the most to see. All others follow while there is room.
		List<Battle> battles = scar.battles().stream().sorted(Comparator.comparingInt((Battle b) -> b == greatest ? 0 : 1).thenComparing(Comparator.comparingInt(Battle::year).reversed())).toList();
		for (Battle battle : battles) outrages(battle);
		for (Battle battle : battles) mounds(battle);
		Culture defenders = cultureOf(Scars.raceOf(history, greatest.defender()));
		for (int x = -18; x <= 18; x += 9) {
			int way = dice.nextInt(100);
			if (scar.site() >= 0 && dice.nextInt(4) > 0) put(Sort.LINE, x, -5, Memorial.palisade(way, old || greatest.won()), look(defenders, way), List.of(), greatest, 0);
		}
		int graves = 0, unburied = 0;
		for (Battle battle : battles) {
			for (Battle.Duel duel : battle.duels().stream().limit(2).toList()) {
				Battle.Fallen lost = battle.fallen().stream().filter(f -> f.figure() == duel.one() || f.figure() == duel.other()).findFirst().orElse(null);
				if (lost == null || placed.contains(lost.figure())) continue;
				int winner = lost.figure() == duel.one() ? duel.other() : duel.one();
				scatter(-4, 12, (x, z) -> put(Sort.DUEL, x, z, Memorial.duel(), look(victors, 2), List.of(lost.figure(), winner), battle, 0));
			}
			for (Battle.Fallen fallen : byMourners(battle)) {
				if (placed.contains(fallen.figure())) continue;
				if (fallen.attacker() == battle.won()) {
					if (graves < MOST_GRAVES && bury(fallen, battle)) graves++;
				} else if (unburied < MOST_REMAINS && leave(fallen, battle)) unburied++;
			}
		}
		camp(greatest);
	}

	/** Those first whom someone still misses, so that they can be found. */
	private List<Battle.Fallen> byMourners(Battle battle) {
		return battle.fallen().stream().sorted(Comparator.comparingInt((Battle.Fallen f) -> Mourning.isMissed(history.world(), f.figure(), year) ? 0 : 1).thenComparingInt(Battle.Fallen::event)).toList();
	}

	private String raceOf(int figure) { return history.figure(figure).map(HistoricalFigure::race).orElse(""); }

	/** In rows behind the lines of those who won, the next free place first. */
	private boolean bury(Battle.Fallen fallen, Battle battle) {
		int way = fallen.attacker() ? 1 : -1;
		Look look = look(cultureOf(raceOf(fallen.figure())), fallen.figure());
		for (int z = 10; z <= 27; z += 5) {
			for (int column = 0; column <= 10; column++) {
				int x = (column % 2 == 0 ? 1 : -1) * (column + 1) / 2 * 4;
				if (put(Sort.GRAVE, x, way * z, Memorial.grave(look, dice.nextInt(60), old), look, List.of(fallen.figure()), battle, 0)) return true;
			}
		}
		return false;
	}

	private boolean leave(Battle.Fallen fallen, Battle battle) {
		Look look = look(cultureOf(raceOf(fallen.figure())), fallen.figure());
		int way = dice.nextInt(60);
		return scatter(fallen.attacker() ? 3 : -26, fallen.attacker() ? 26 : 4, (x, z) -> put(Sort.REMAINS, x, z, Memorial.remains(way), look, List.of(fallen.figure()), battle, 0));
	}

	private void outrages(Battle battle) {
		Culture victors = cultureOf(Scars.raceOf(history, battle.victor()));
		for (Battle.Outrage outrage : battle.outrages()) {
			List<Integer> bodies = outrage.bodies().stream().filter(b -> !placed.contains(b)).toList();
			if (bodies.isEmpty()) continue;
			Look look = look(victors, bodies.getFirst());
			switch (outrage.kind()) {
				case IMPALED -> {
					int next = 0;
					// A row across the way, so that nobody could come here without seeing it.
					for (int z = 6; z <= 9 && next < Math.min(bodies.size(), MOST_IMPALED); z += 3) {
						for (int x = -18; x <= 18 && next < Math.min(bodies.size(), MOST_IMPALED); x += 3) {
							if (put(Sort.IMPALED, x, z, Memorial.impaled(dice.nextInt(10)), look, List.of(bodies.get(next)), battle, 0)) next++;
						}
					}
				}
				case HUNG -> {
					for (int i = 0; i < bodies.size() && count(Sort.HANGED) < MOST_TREES; i += Memorial.HANGING.length) {
						List<Integer> here = bodies.subList(i, Math.min(bodies.size(), i + Memorial.HANGING.length));
						if (!scatter(-20, 20, (x, z) -> put(Sort.HANGED, x, z, Memorial.hangingTree(here.size()), look, here, battle, 0))) break;
					}
				}
				default -> { if (count(Sort.HEAP) < MOST_HEAPS) scatter(-16, 16, (x, z) -> put(Sort.HEAP, x, z, Memorial.heap(look, bodies.size()), look, bodies, battle, 0)); }
			}
		}
	}

	private void mounds(Battle battle) {
		for (boolean attacker : new boolean[] {true, false}) {
			int unnamed = (attacker ? battle.attackersLost() : battle.defendersLost()) - (int) battle.fallen().stream().filter(f -> f.attacker() == attacker).count();
			if (unnamed < MANY) continue;
			Culture people = cultureOf(Scars.raceOf(history, attacker ? battle.attacker() : battle.defender()));
			Look look = look(people, attacker ? 5 : 6);
			for (int x : new int[] {20, -20, 13, -13}) if (put(Sort.MOUND, x, attacker ? 15 : -16, Memorial.mound(look, unnamed), look, List.of(), battle, unnamed)) break;
		}
	}

	/** Behind the attackers, in what room is left. */
	private void camp(Battle battle) {
		Look look = look(cultureOf(Scars.raceOf(history, battle.attacker())), 9);
		if (scar.site() >= 0 && battle.dead() > 60) scatter(14, 24, (x, z) -> put(Sort.WRECK, x, z, Memorial.engine(), look, List.of(), battle, 0));
		scatter(16, 28, (x, z) -> put(Sort.CAMP, x, z, Memorial.cart(), look, List.of(), battle, 0));
		for (int i = 0; i < 3; i++) scatter(16, 28, (x, z) -> put(Sort.CAMP, x, z, Memorial.hearth(), look, List.of(), battle, 0));
		Look other = look(cultureOf(Scars.raceOf(history, battle.defender())), 10);
		for (int i = 0; i < 4; i++) {
			boolean ours = i % 2 == 0;
			scatter(ours ? 3 : -14, ours ? 14 : -3, (x, z) -> put(Sort.CAMP, x, z, Memorial.standard(old || ours != battle.won()), ours ? look : other, List.of(), battle, 0));
		}
	}

	// --- Beasts ------------------------------------------------------------------------------------------------------

	/** What walks like it. */
	private static Memorial.Gait gaitOf(Breed breed, Form form) {
		if (breed != null) return switch (breed) {
			case DRAGON, HYDRA -> Memorial.Gait.PAWS;
			case ROC -> Memorial.Gait.TALONS;
			case COLOSSUS -> Memorial.Gait.SOLES;
			default -> Memorial.Gait.FEET;
		};
		if (form == null) return Memorial.Gait.PAWS;
		return switch (form.shape()) {
			case HUMANOID -> Memorial.Gait.FEET;
			case BIRD, THEROPOD -> Memorial.Gait.TALONS;
			case SERPENT, WORM, SNAIL, BLOB, TENTACLED -> Memorial.Gait.COILS;
			default -> Memorial.Gait.PAWS;
		};
	}

	private void lair() {
		HistoricalFigure beast = history.world().figure(scar.beast());
		Breed breed = Breed.of(beast.race()).orElse(null);
		Form form = Forms.of(history.world(), beast).orElse(null);
		boolean burnt = breed == Breed.DRAGON || form != null && form.attack() == Attack.FIRE;
		Memorial.Gait gait = gaitOf(breed, form);
		Look look = look(Culture.HUMAN, 1);
		List<Integer> it = List.of(scar.beast());
		if (scar.slain()) {
			if (breed == Breed.COLOSSUS) {
				put(Sort.BEAST_BONES, 0, -8, Memorial.brokenColossus(), look, it, null, 0);
			} else {
				boolean winged = breed == Breed.DRAGON || breed == Breed.ROC || form != null && form.flies();
				int size = breed == Breed.DRAGON || breed == Breed.ROC || breed == Breed.HYDRA ? 3 : form == null ? 2 : Math.min(3, 1 + form.size().ordinal());
				put(Sort.BEAST_BONES, 0, -8, Memorial.skeleton(size, winged, breed == Breed.HYDRA ? 3 : breed == Breed.ETTIN ? 2 : 1), look, it, null, 0);
			}
		}
		// Its steps, from where it came to the town.
		boolean left = false;
		int middle = dice.nextInt(9) - 4;
		for (int z = 26; z >= -26; z -= gait == Memorial.Gait.COILS ? 7 : 8) {
			int sway = (int) Math.round(3 * Math.sin(z / 9.0 + middle)), aside = gait == Memorial.Gait.COILS ? 0 : left ? -3 : 3;
			put(Sort.TRACK, middle + sway + aside, z, Memorial.print(gait, left, burnt), look, it, null, 0);
			left = !left;
		}
		for (Battle.Fallen victim : scar.victims().stream().sorted(Comparator.comparingInt((Battle.Fallen f) -> Mourning.isMissed(history.world(), f.figure(), year) ? 0 : 1)).limit(MOST_REMAINS).toList()) {
			int way = dice.nextInt(60);
			Look own = look(cultureOf(raceOf(victim.figure())), victim.figure());
			scatter(-26, 14, (x, z) -> put(Sort.REMAINS, x, z, Memorial.remains(way), own, List.of(victim.figure()), null, 0));
		}
		for (int i = 0; i < 9; i++) {
			int way = dice.nextInt(60);
			boolean stone = !burnt && gait != Memorial.Gait.COILS && i % 3 == 0;
			scatter(-26, 26, (x, z) -> put(Sort.TRACK, x, z, stone ? Memorial.boulder(way) : Memorial.stump(way, burnt), look, it, null, 0));
		}
	}
}
