package io.github.gwmandrona.dfworlds.hunt;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.alchemy.Substance;
import io.github.gwmandrona.dfworlds.alchemy.Virtue;
import io.github.gwmandrona.dfworlds.beast.Forms;
import java.util.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Beasts and their weaknesses over many worlds: they differ, they make sense, and somebody who pays attention finds them out. */
class HuntTest {
	private static final List<Weaknesses> WORLDS = IntStream.range(0, 60).mapToObj(i -> new Weaknesses("The World of Number " + i)).toList();

	@Test
	void worldsDiffer() {
		for (Species species : Species.ALL) {
			Set<Virtue> brews = EnumSet.noneOf(Virtue.class);
			Set<Metal> metals = EnumSet.noneOf(Metal.class);
			Set<Opening> openings = EnumSet.noneOf(Opening.class);
			for (Weaknesses world : WORLDS) {
				brews.add(world.frailty(species));
				openings.add(world.opening(species));
				if (species.dreadsMetal()) metals.add(world.bane(species));
				else assertNull(world.bane(species));
				assertFalse(species.clan().shrugsOff().contains(world.frailty(species)));
			}
			assertEquals(EnumSet.copyOf(species.openings()), openings, species.id());
			assertTrue(brews.size() > 5, species.id());
			if (species.dreadsMetal()) assertEquals(Metal.values().length, metals.size(), species.id());
		}
	}

	/** Saves count on this. If it fails, players' knowledge about beasts has become wrong. */
	@Test
	void aWorldNeverChanges() {
		Weaknesses world = new Weaknesses("The Realms of Soul");
		assertEquals("wolf/ABOVE/FROST/null zombie/BACK/MENDING/BRONZE dragon/HEAD/BLOOD/SILVER spider/BACK/LIFTING/null", String.join(" ", List.of("wolf", "zombie", "dragon", "spider").stream().map(Species::of)
			.map(s -> s.id() + "/" + world.opening(s) + "/" + world.frailty(s) + "/" + world.bane(s)).toList()));
	}

	@Test
	void aClanSharesItsMetalAndLoneBeastsDoNot() {
		Set<Metal> lone = EnumSet.noneOf(Metal.class);
		for (int i = 0; i < 80; i++) if (lone(i).dreadsMetal()) lone.add(WORLDS.getFirst().bane(lone(i)));
		assertEquals(Metal.values().length, lone.size());
		for (Weaknesses world : WORLDS) assertEquals(world.bane(Species.of("zombie")), world.bane(Species.of("skeleton")));
	}

	private static Species lone(int figure) { return Species.lone("" + figure, "Ubbul", Forms.any(figure * 7919L)); }

	@Test
	void everythingAboutABeastFits() {
		Set<Part> found = EnumSet.noneOf(Part.class);
		List<Species> all = new ArrayList<>(Species.ALL);
		for (int i = 0; i < 300; i++) all.add(lone(i));
		for (Species species : all) {
			assertFalse(species.parts().isEmpty(), species.id());
			assertFalse(species.openings().isEmpty(), species.id());
			assertTrue(!species.openings().contains(Opening.EATING) || species.diet() != Species.Diet.NOTHING, species.id() + " eats nothing");
			found.addAll(species.parts());
		}
		assertEquals(EnumSet.allOf(Part.class), found);
	}

	/** Nobody carries home something without a use. */
	@Test
	void everyPartIsGoodForSomething() {
		for (Part part : Part.values()) {
			assertTrue(part.gear() != Part.Gear.NONE || Substance.of("dfworlds:" + part.id()) != null, part.id());
			assertEquals(part.gear() == Part.Gear.NONE, part.effect().isEmpty(), part.id());
		}
	}

	@Test
	void watchingTeachesOneThingAfterTheOther() {
		Bestiary book = new Bestiary();
		Species wolf = Species.of("wolf");
		assertEquals(List.of(Fact.LOOKS), book.study(wolf, 1));
		assertEquals(List.of(Fact.HABITS), book.study(wolf, Bestiary.HABITS));
		assertEquals(List.of(Fact.HIDE, Fact.OPENING), book.study(wolf, Bestiary.OPENING));
		assertEquals(-1, book.progress(wolf));
		assertFalse(book.isComplete(wolf));
	}

	@Test
	void whatIsLeftMustBeIt() {
		for (Weaknesses world : WORLDS) {
			Bestiary book = new Bestiary();
			Species zombie = Species.of("zombie"), skeleton = Species.of("skeleton");
			Metal bane = world.bane(zombie);
			List<Metal> wrong = Arrays.stream(Metal.values()).filter(m -> m != bane).toList();
			for (Metal metal : wrong) {
				assertFalse(book.knows(zombie, Fact.BANE));
				book.struck(world, zombie, List.of(metal));
			}
			assertTrue(book.knows(skeleton, Fact.BANE), "What holds for one of the dead holds for all");
			assertEquals(List.of(bane), book.metals(zombie));
			book.learn(zombie, Fact.HABITS);
			List<Virtue> suspects = world.suspects(zombie);
			assertEquals(Weaknesses.SUSPECTS, suspects.size());
			assertTrue(suspects.contains(world.frailty(zombie)));
			for (Virtue each : suspects) if (each != world.frailty(zombie)) book.dosed(world, zombie, each);
			assertTrue(book.knows(zombie, Fact.FRAILTY));
		}
	}

	@Test
	void twoMetalsInOneBladeLeaveADoubt() {
		Weaknesses world = WORLDS.getFirst();
		Species zombie = Species.of("zombie");
		Metal bane = world.bane(zombie), other = Arrays.stream(Metal.values()).filter(m -> m != bane).findFirst().orElseThrow();
		Bestiary book = new Bestiary();
		assertFalse(book.struck(world, zombie, List.of(bane, other)));
		book.struck(world, zombie, List.of(other));
		assertTrue(book.struck(world, zombie, List.of(bane, other)));
	}

	@Test
	void aBestiaryCanBeSaved() {
		Weaknesses world = WORLDS.getFirst();
		Bestiary book = new Bestiary();
		Species troll = Species.of("troll"), were = Species.were("werewolf");
		book.study(troll, 50);
		book.killed(troll);
		book.took(troll, Part.THICK_HIDE);
		book.dosed(world, troll, world.suspects(troll).stream().filter(v -> v != world.frailty(troll)).findFirst().orElseThrow());
		book.struck(world, were, List.of(Metal.COPPER));
		book.struck(world, were, List.of(Metal.GOLD));
		assertTrue(book.knows(were, Fact.BANE), "Everyone knows that werewolves cannot bear gold");
		Bestiary again = Bestiary.read(book.write());
		assertEquals(book.write(), again.write());
		assertEquals(book.count(troll), again.count(troll));
		Species beast = lone(5), night = Species.ofNight("HFEXP12 E_FL1", "Ona's shame", "Ona's shames", Forms.any(3), false);
		for (Species made : List.of(beast, night, were)) {
			book.study(made, 1);
			assertEquals(made, Bestiary.read(book.write()).species(made.id()));
		}
		assertEquals(List.of(troll, were, beast, night), Bestiary.read(book.write()).all());
		assertEquals(1, Bestiary.read(List.of("kind;wolf;x;0;;;", "nonsense", "kind;wolf;3;0;LOOKS,LATER;;")).count(Species.of("wolf")));
	}

	@Test
	void aCleanKillLeavesMore() {
		assertEquals(Condition.FLAWLESS, Condition.of(20, 1, false, false, false, false));
		assertEquals(Condition.GOOD, Condition.of(20, 2, false, false, false, false));
		assertEquals(Condition.FLAWLESS, Condition.of(20, 2, false, false, false, true));
		assertEquals(Condition.RUINED, Condition.of(20, 6, false, false, false, false));
		assertEquals(Condition.TORN, Condition.of(20, 2, true, false, false, false));
		assertEquals(Condition.RUINED, Condition.of(20, 2, false, true, false, false));
		assertEquals(Condition.GOOD, Condition.of(300, 40, false, false, false, false));
	}

	/** Pages are read on a slab with room for only so much. */
	@Test
	void pagesSayWhatIsMissing() {
		for (Weaknesses world : WORLDS.subList(0, 5)) for (Species species : Species.ALL) {
			Bestiary book = new Bestiary();
			for (Pages.Line line : Pages.of(book, world, species)) assertTrue(!line.known() && !line.text().isBlank());
			species.facts().forEach(f -> book.learn(species, f));
			assertTrue(book.isComplete(species));
			for (Pages.Line line : Pages.of(book, world, species)) assertTrue(line.known() && !line.text().isBlank());
			int letters = Pages.of(book, world, species).stream().mapToInt(l -> l.text().length()).sum();
			assertTrue(letters < 620, species.id() + " takes " + letters);
		}
	}
}
