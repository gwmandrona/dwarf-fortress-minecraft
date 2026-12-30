package io.github.gwmandrona.dfworlds.dungeon;

import io.github.gwmandrona.dfworlds.beast.Forms;
import io.github.gwmandrona.dfworlds.creature.BeastKind;
import io.github.gwmandrona.dfworlds.dungeon.Floorplan.Wanted;
import io.github.gwmandrona.dfworlds.dungeon.Room.Form;
import io.github.gwmandrona.dfworlds.dungeon.Room.Role;
import io.github.gwmandrona.dfworlds.geo.SurfaceHeight;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.monster.Breed;
import io.github.gwmandrona.dfworlds.story.Beasts;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;

/**
 * What lies below a tomb, a vault, a labyrinth, a lair or a place older than history. All of it follows from the exported
 * history and the land above, so it is the same whenever it is worked out.
 *
 * @param danger from 1 to 5
 * @param lord   the figure whom the last room belongs to, or -1
 * @param rooms  from the middle and the floor of the building above. The first is where the stair ends.
 * @param walls  what can be read in the rooms of the dead, in order
 * @param graves what can be read on the grave of each room that has one, by number of the room, or an empty string
 * @param riddle what the levers ask, or null
 */
public record Dungeon(int site, Make make, int danger, int lord, int seed, Shaft shaft, List<Room> rooms, List<Way> ways, List<String> walls, List<String> graves, List<String> victims, Riddle riddle, String warning) {
	private static final int LAYOUTS = 400;
	/** Rock that has to be left above every ceiling, and above those right under the building. */
	private static final int COVER = 3, FOUNDATION = 7;
	private static final int MOST_CRYPTS = 4;
	private static final String[] WORDS = {"", "A few dangers", "Dangerous", "Very dangerous", "Deadly", "Few ever came back"};

	/** Whether nothing else is within these bounds, from the middle of the site. */
	@FunctionalInterface
	public interface Clearing {
		boolean isFree(int minX, int minZ, int maxX, int maxZ);
	}

	/**
	 * @param ground how high the land is, from the floor of the building and its middle
	 * @param half   half the size of the building above
	 * @param lowest how deep it may go, as a height from that floor
	 */
	public static Optional<Dungeon> of(Lore lore, Site site, SurfaceHeight ground, int half, int lowest, Clearing clearing) {
		History history = lore.history();
		Make make = makeOf(site);
		if (make == null || SiteFate.of(history, site).kind() != SiteFate.Kind.WILD) return Optional.empty();
		HistoricalFigure lord = lore.lordOf(site, make).orElse(null);
		// Birds of that size do not live below ground, and in some caves there is a whole people.
		if (make == Make.DEN && (lord == null || Names.race(lord).equals("roc"))) return Optional.empty();
		int seed = site.id() * 0x9E3779B1 ^ history.world().name().hashCode();
		List<Lore.Burial> buried = make == Make.TOMB ? lore.buriedAt(site.id()) : List.of();
		Random dice = new Random(seed);
		Riddle riddle = make.isBuilt() ? lore.riddle(site, make, lord, dice) : null;
		int danger = dangerOf(history, make, lord, buried.size());
		List<Wanted> wanted = wanted(make, danger, buried.stream().map(b -> b.figure().id()).filter(id -> lord == null || id != lord.id()).limit(MOST_CRYPTS).toList(), lord, riddle != null);
		for (int i = 0; i < LAYOUTS; i++) {
			Floorplan plan = Floorplan.of(wanted, new Random(seed + 31L * i), make == Make.DEN);
			if (plan == null) continue;
			int minX = 0, minZ = 0, maxX = 0, maxZ = 0, deep = 0, need = Shaft.FLIGHT;
			for (Room room : plan.rooms) {
				minX = Math.min(minX, room.x() - room.reachX() - 1);
				maxX = Math.max(maxX, room.x() + room.reachX() + 1);
				minZ = Math.min(minZ, room.z() - room.reachZ() - 1);
				maxZ = Math.max(maxZ, room.z() + room.reachZ() + 1);
				deep = Math.min(deep, room.y());
				int above = Integer.MAX_VALUE;
				for (int x = -room.reachX() - 1; x <= room.reachX() + 1; x += 2) {
					for (int z = -room.reachZ() - 1; z <= room.reachZ() + 1; z += 2) {
						int land = ground.at(room.x() + x, room.z() + z) - COVER;
						if (Math.max(Math.abs(room.x() + x), Math.abs(room.z() + z)) <= half + 1) land = Math.min(land, -FOUNDATION);
						above = Math.min(above, land);
					}
				}
				need = Math.max(need, room.y() + room.height() + 1 - above);
			}
			for (Way way : plan.ways) for (int step = 0; step < way.length(); step++) need = Math.max(need, way.floor(step) + Way.HEIGHT + 2 - (ground.at(way.atX(step, 0), way.atZ(step, 0)) - COVER));
			Shaft shaft = Shaft.to(need);
			if (shaft == null || deep - shaft.depth() - 2 < lowest || !clearing.isFree(minX, minZ, maxX, maxZ)) continue;
			int down = shaft.depth();
			List<Room> rooms = plan.rooms.stream().map(r -> new Room(r.role(), r.form(), r.x(), r.y() - down, r.z(), r.across(), r.along(), r.height(), r.way(), r.figure())).toList();
			List<Way> ways = plan.ways.stream().map(w -> new Way(w.from(), w.to(), w.side(), w.x(), w.y() - down, w.z(), w.length(), w.drop(), w.door())).toList();
			List<String> graves = rooms.stream().map(r -> r.figure() < 0 ? "" : lore.epitaph(history.figure(r.figure()).orElseThrow(),
				buried.stream().filter(b -> b.figure().id() == r.figure()).mapToInt(Lore.Burial::year).findFirst().orElse(-1))).toList();
			return Optional.of(new Dungeon(site.id(), make, danger, lord == null ? -1 : lord.id(), seed, shaft, rooms, ways, List.copyOf(lore.walls(site, make, lord)), graves,
				lore.victims(lord, 12), riddle, warning(history, site, make, danger, lord, buried.size())));
		}
		return Optional.empty();
	}

	/** Null for a place that has nothing below it. */
	public static Make makeOf(Site site) {
		return switch (site.type().toLowerCase(Locale.ROOT)) {
			case "tomb" -> Make.TOMB;
			case "vault" -> Make.VAULT;
			case "labyrinth" -> Make.MAZE;
			case "lair", "cave" -> Make.DEN;
			default -> SiteFate.isMysterious(site) ? Make.LOST : null;
		};
	}

	/** The same for a place whose rooms nobody needs to know. */
	public static int dangerOf(History history, Site site) {
		Make make = makeOf(site);
		if (make == null) return 1;
		return dangerOf(history, make, switch (make) {
			case TOMB -> null;
			case VAULT -> Lore.keeperOf(history, site).orElse(null);
			default -> Lore.occupant(history, site).orElse(null);
		}, make == Make.TOMB ? Lore.burials(history, site.id()).size() : 0);
	}

	private static int dangerOf(History history, Make make, HistoricalFigure lord, int buried) {
		int kills = lord == null ? 0 : history.killsBy(lord.id()).size();
		return Math.clamp(switch (make) {
			case TOMB -> 2 + (buried > 1 ? 1 : 0) + (buried > 3 ? 1 : 0);
			case VAULT -> lord != null && lord.isAlive() ? 5 : 4;
			case MAZE -> kills >= 10 ? 4 : 3;
			case LOST -> lord == null ? 2 : 2 + Beasts.guardianRank(lord);
			case DEN -> {
				String race = lord.race().toUpperCase(Locale.ROOT);
				yield 1 + (kills >= 3 ? 1 : 0) + (kills >= 12 ? 1 : 0) + (BeastKind.of(race).health() >= 180 ? 1 : 0) + (Breed.of(race).isPresent() || Forms.isUnique(race) ? 1 : 0);
			}
		}, 1, 5);
	}

	/** The rooms, from the stair to the treasure. */
	private static List<Wanted> wanted(Make make, int danger, List<Integer> crypts, HistoricalFigure lord, boolean riddle) {
		List<Wanted> all = new ArrayList<>();
		int last = 0;
		if (make == Make.DEN) {
			all.add(new Wanted(Role.FOYER, Form.ROUGH, 5, 5, 5, -1));
			all.add(new Wanted(Role.LARDER, Form.ROUGH, 5, 6, 5, 0));
			if (danger >= 2) all.add(new Wanted(Role.STORE, Form.ROUGH, 4, 4, 4, 1));
			if (danger >= 3) all.add(new Wanted(Role.LARDER, Form.ROUGH, 6, 6, 6, 1));
			all.add(new Wanted(Role.MASTER, Form.ROUGH, 9 + danger / 2, 9 + danger / 2, 9, all.size() - 1));
			all.add(new Wanted(Role.HOARD, Form.ROUGH, 4, 4, 4, all.size() - 1));
			return all;
		}
		all.add(new Wanted(Role.FOYER, Form.PILLARS, 4, 4, 5, -1));
		all.add(new Wanted(Role.GALLERY, Form.SQUARE, 3, 7, 5, 0));
		last = 1;
		if (make == Make.TOMB && !crypts.isEmpty()) {
			int along = crypts.size() > 2 ? 9 : 6;
			all.add(new Wanted(Role.NAVE, Form.PILLARS, 4, along, 7, last));
			last = 2;
			for (int i = 0; i < crypts.size(); i++) {
				all.add(new Wanted(Role.CRYPT, Form.SQUARE, 3, 3, 4, last).beside(i % 2 == 0 ? 1 : -1, crypts.size() <= 2 ? 0 : i < 2 ? -5 : 5, crypts.get(i)));
			}
		}
		if (make == Make.MAZE) {
			all.add(new Wanted(Role.LABYRINTH, Form.SQUARE, 13, 13, 4, last));
			last = all.size() - 1;
		}
		if (make == Make.LOST) {
			all.add(new Wanted(Role.STEPS, Form.SQUARE, 4, 7, 6, last));
			last = all.size() - 1;
		} else if (make != Make.MAZE) {
			all.add(new Wanted(Role.TRAPS, Form.SQUARE, 2, 8, 4, last));
			last = all.size() - 1;
		}
		all.add(new Wanted(Role.SECRET, Form.SQUARE, 2, 2, 3, last).behind(Way.Door.HIDDEN));
		if (make == Make.VAULT || make == Make.LOST) {
			all.add(new Wanted(Role.SHRINE, Form.ROUND, 6, 6, 7, last));
			last = all.size() - 1;
		}
		if (riddle) {
			all.add(new Wanted(Role.RIDDLE, Form.SQUARE, 5, 5, 6, last));
			last = all.size() - 1;
		}
		Wanted guards = new Wanted(Role.GUARDS, danger >= 4 ? Form.PILLARS : Form.SQUARE, 6, 5, 6, last);
		all.add(riddle ? guards.behind(Way.Door.RIDDLE) : guards);
		last = all.size() - 1;
		all.add(new Wanted(Role.STORE, Form.SQUARE, 3, 3, 4, last));
		if (danger >= 5) {
			all.add(new Wanted(Role.TRAPS, Form.SQUARE, 2, 7, 4, last));
			last = all.size() - 1;
		}
		all.add(new Wanted(Role.MASTER, Form.PILLARS, 9, 10, 9, last).beside(0, 0, make == Make.TOMB && lord != null ? lord.id() : -1));
		all.add(new Wanted(Role.HOARD, Form.SQUARE, 4, 4, 5, all.size() - 1).behind(Way.Door.MASTER));
		return all;
	}

	/** What a stone beside the stair says to whoever wants to go down. */
	private static String warning(History history, Site site, Make make, int danger, HistoricalFigure lord, int buried) {
		String who = lord == null ? "" : history.figureName(lord.id());
		int kills = lord == null ? 0 : history.killsBy(lord.id()).size();
		String words = switch (make) {
			case TOMB -> lord == null ? "The dead lie below, and nobody knows their names." : who + (buried > 1 ? " and " + (buried == 2 ? "one other" : buried - 1 + " others") + " lie" : " lies") + " below. Take nothing from the dead.";
			case VAULT -> "This was sealed. Whoever opens it answers for what comes out.";
			case MAZE -> lord == null ? "Many went in." : who + " was shut in below. " + (kills > 0 ? kills + (kills == 1 ? " has" : " have") + " died there." : "");
			case LOST -> lord == null ? "Nobody knows who built this." : who + " keeps watch below.";
			case DEN -> "Something large goes in and out here." + (kills > 0 ? " It has killed " + (kills == 1 ? "one person." : kills + " people.") : "");
		};
		return Names.sentences(words.strip() + " " + WORDS[danger] + ".");
	}

	/** How dangerous it is, in words. */
	public static String word(int danger) { return WORDS[Math.clamp(danger, 1, 5)]; }

	/** The number of the first room that is meant for this, or -1. */
	public int find(Role role) {
		for (int i = 0; i < rooms.size(); i++) if (rooms.get(i).role() == role) return i;
		return -1;
	}

	public Room master() { return rooms.get(find(Role.MASTER)); }

	/** The number of the room at this place, passages not counted, or -1. */
	public int roomAt(double x, double y, double z, double margin) {
		for (int i = 0; i < rooms.size(); i++) if (rooms.get(i).contains(x, y, z, margin)) return i;
		return -1;
	}

	/** True in a room, a passage or the stair, or so close to one. */
	public boolean contains(double x, double y, double z, double margin) {
		if (y > -2) return false;
		if (roomAt(x, y, z, margin) >= 0) return true;
		if (Math.abs(x) <= Shaft.HALF + 1 + margin && z <= Shaft.FIRST + margin && z >= -Shaft.END - margin && y >= -shaft.depth() - 1 - margin) return true;
		for (Way way : ways) {
			double along = (x - way.x()) * way.side().dx() + (z - way.z()) * way.side().dz(), across = Math.abs((x - way.x()) * way.side().dz()) + Math.abs((z - way.z()) * way.side().dx());
			if (along >= -margin && along < way.length() + margin && across <= 2 + margin && y >= way.y() - way.drop() - 1 - margin && y <= way.y() + Way.HEIGHT + 1 + margin) return true;
		}
		return false;
	}

	/** The farthest it reaches from its middle, east or south. */
	public int reach() {
		int reach = Shaft.END;
		for (Room room : rooms) reach = Math.max(reach, Math.max(Math.abs(room.x()) + room.reachX(), Math.abs(room.z()) + room.reachZ()) + 1);
		return reach;
	}
}
