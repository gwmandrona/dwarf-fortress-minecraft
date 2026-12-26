package io.github.gwmandrona.dfworlds.building;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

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
