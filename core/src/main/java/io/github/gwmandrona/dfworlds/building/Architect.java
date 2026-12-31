package io.github.gwmandrona.dfworlds.building;

import io.github.gwmandrona.dfworlds.fortress.Side;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Draws every building of a town. The same look and size always give the same drawing. */
public final class Architect {
	private Architect() {}

	/** A building as it stands in good times, with its furniture. */
	public static Drawing draw(Look look, int width, int depth, int storeys) {
		Drawing d = new Drawing();
		if (look.kind().isHome()) home(d, look, width, depth, storeys);
		else landmark(d, look, width, depth, storeys);
		if (look.kind().hasWalls()) d.set(width / 2, 2, 0, Brick.of(Stuff.CARVED));
		return d.finish();
	}

	/** The same after this happened to it. */
	public static Drawing draw(Look look, int width, int depth, int storeys, Decay decay) {
		Drawing whole = draw(look, width, depth, storeys);
		return look.kind().hasWalls() ? decay.wear(whole, look, width / 2, depth / 2) : whole;
	}

	/** Where something stands in it, from the north to the south. */
	public static List<int[]> find(Drawing drawing, Stuff stuff) {
		List<int[]> places = new ArrayList<>();
		drawing.each((x, y, z, brick) -> {
			if (brick.stuff() == stuff) places.add(new int[] {x, y, z});
		});
		places.sort(Comparator.<int[]>comparingInt(at -> at[1]).thenComparingInt(at -> at[2]).thenComparingInt(at -> at[0]));
		return places;
	}

	/** Where people can stand in the room in the middle of the ground floor, as x and z. Other rooms are behind doors, and need not have a use for guests. */
	public static List<int[]> room(Drawing drawing) {
		List<int[]> room = new ArrayList<>();
		Set<Long> seen = new HashSet<>();
		room.add(new int[] {0, 0});
		seen.add(0L);
		for (int next = 0; next < room.size(); next++) {
			int[] at = room.get(next);
			for (Side side : new Side[] {Side.NORTH, Side.SOUTH, Side.WEST, Side.EAST}) {
				int x = at[0] + side.dx(), z = at[1] + side.dz();
				if (isClear(drawing.get(x, 1, z)) && isClear(drawing.get(x, 2, z)) && drawing.isSolid(x, 0, z) && seen.add((long) x << 32 | z & 0xFFFFFFFFL)) room.add(new int[] {x, z});
			}
		}
		return room;
	}

	/** Not true for spots that are not drawn, because those are outside. */
	private static boolean isClear(Brick brick) { return brick != null && (brick.isAir() || brick.shape() == Shape.CARPET); }

	/** What the people of this house work at, if it has such a thing. */
	public static Optional<int[]> workplace(Drawing drawing, Kind kind) {
		if (!kind.isHome()) return Optional.empty();
		Stuff tool = switch (kind) {
			case SMITHY -> Stuff.ANVIL;
			case WEAVERY -> Stuff.LOOM;
			case MASONRY -> Stuff.SAW;
			case KITCHEN -> Stuff.SMOKER;
			case FARM -> Stuff.COMPOST;
			case TANNERY -> Stuff.CAULDRON;
			case MAP_ROOM -> Stuff.MAPS;
			case HEALER -> Stuff.STILL;
			default -> Stuff.TABLE;
		};
		return find(drawing, tool).stream().filter(at -> at[1] == 1).findFirst();
	}

	private static void landmark(Drawing d, Look look, int width, int depth, int storeys) {
		Hall hall = new Hall(d, look, width, depth, storeys);
		Sanctum sanctum = new Sanctum(d, look, width, depth, storeys);
		switch (look.kind()) {
			case TAVERN -> hall.tavern();
			case LIBRARY -> hall.library();
			case MARKET -> hall.market();
			case TRADING_HALL -> new Exchange(d, look).build();
			case ALCHEMISTS_HALL -> new GuildHouse(d, look, width, depth, storeys).alchemists();
			case SMITHS_HALL -> new GuildHouse(d, look, width, depth, storeys).smiths();
			case HUNTERS_LODGE -> new GuildHouse(d, look, width, depth, storeys).hunters();
			case THIEVES_DEN -> new GuildHouse(d, look, width, depth, storeys).thieves();
			case KEEP -> hall.keep();
			case MEAD_HALL -> hall.meadHall();
			case TEMPLE -> sanctum.temple();
			case SHRINE -> sanctum.shrine();
			case TOWER -> sanctum.tower();
			case TOMB -> sanctum.tomb();
			case GATE -> sanctum.gate();
			case LAIR -> Wild.lair(d, look, width / 2);
			case TENT -> Wild.tent(d, look, width / 2, depth / 2);
			case FIRE -> Wild.fire(d, look);
			case LOST_HALL -> new Relic(d, look, width / 2).lostHall();
			case BARROW -> new Relic(d, look, width / 2).barrow();
			case MAZE -> new Relic(d, look, width / 2).maze();
			default -> hall.guildhall();
		}
	}

	private static void home(Drawing d, Look look, int width, int depth, int storeys) {
		switch (look.culture()) {
			case HUMAN -> HumanHouse.draw(d, look, width, depth, storeys);
			case DWARF -> DwarfHouse.draw(d, look, width, depth, storeys > 1);
			case ELF -> ElfHouse.draw(d, look, width, depth, storeys);
			case GOBLIN -> GoblinHouse.draw(d, look, width, depth, storeys);
		}
	}
}
