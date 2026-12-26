package io.github.gwmandrona.dfworlds.beast;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class FormsTest {
	private static final int MANY = 3000;

	private static List<Form> many() { return LongStream.range(0, MANY).mapToObj(Forms::any).toList(); }

	/** If this fails, every beast in every world that anyone plays would turn into another. */
	@Test
	void aBeastKeepsItsBodyFromOneVersionToTheNext() {
		assertEquals("SPIDER;tarantula;FLESH;flesh;SCALES;crimson;blocky;ENORMOUS;0;SKIN;0;SPIRAL;TUSKS;0;SHELL;USUAL;SLAVERS;WEBS;FEVER;346725455", Forms.any(12345).write());
	}

	@Test
	void noTwoAreAlike() {
		assertEquals(MANY, many().stream().distinct().count());
		assertTrue(many().stream().map(Telling::describe).distinct().count() > MANY * 0.98);
		assertEquals(Shape.values().length, many().stream().map(Form::shape).distinct().count());
		assertEquals(Attack.values().length, many().stream().map(Form::attack).distinct().count());
		assertEquals(Stuff.values().length, many().stream().map(Form::stuff).distinct().count());
	}

	@Test
	void whatIsWrittenDownCanBeReadAgain() {
		for (Form form : many()) assertEquals(form, Form.read(form.write()));
		assertNull(Form.read(""));
		assertNull(Form.read("a;b"));
		assertNull(Form.read(Forms.any(1).write().replace(";", "x;")));
	}

	/** Descriptions from the game look like ours, so reading ours has to give back what they say. */
	@Test
	void aDescriptionGivesTheBeastItDescribes() {
		for (Form form : many()) {
			String words = Telling.describe(form);
			assertEquals(words, Telling.describe(Reading.description(words, Forms.any(form.twist() + 1L))));
		}
	}

	@Test
	void theGamesOwnWordsAreUnderstood() {
		Form tick = Reading.description("A great one-eyed tick. It has two long, spiral horns and it moves deliberately. Its rose taupe exoskeleton is leathery. Beware its fire!", Forms.any(7));
		assertEquals("tick", tick.animal());
		assertEquals(1, tick.eyes());
		assertEquals(2, tick.horns());
		assertEquals(Form.HornStyle.SPIRAL, tick.hornStyle());
		assertEquals(Form.Habit.DELIBERATE, tick.habit());
		assertEquals(Stuff.FLESH, tick.stuff());
		assertEquals(Attack.FIRE, tick.attack());
		assertTrue(tick.isFireproof());
		Form blob = Reading.description("A huge blob composed of salt. It undulates rhythmically. Beware its deadly dust!", Forms.any(7));
		assertEquals(Shape.BLOB, blob.shape());
		assertEquals(Stuff.SALT, blob.stuff());
		assertEquals(Attack.DUST, blob.attack());
		// An animal that the mod has never heard of keeps its name.
		assertEquals("snark", Reading.description("A great snark composed of jade. It squirms and fidgets.", Forms.any(7)).animal());
	}

	@Test
	void whatTheExportSaysCounts() {
		for (long seed = 0; seed < 500; seed++) {
			Form flier = Forms.invent(seed, Set.of("has_any_flier", "has_any_not_fireimmune"), false, List.of());
			assertTrue(flier.flies());
			assertEquals(Stuff.FLESH, flier.stuff());
			assertNotEquals(Attack.FIRE, flier.attack());
			Form golem = Forms.invent(seed, Set.of("has_any_not_living", "has_any_grasp", "has_any_not_fireimmune"), false, List.of());
			assertFalse(golem.flies());
			assertNotEquals(Stuff.FLESH, golem.stuff());
			assertTrue(golem.shape().grasps());
		}
	}

	@Test
	void peopleSayWhatItIsAndWhatHelps() {
		for (Form form : many()) {
			String rumor = Telling.rumor(form);
			assertTrue(rumor.contains(form.animal()) && rumor.endsWith(".") && !rumor.contains("  "), rumor);
			assertTrue(form.stuff().weakness() == Stuff.Weakness.NONE || !Telling.counsel(form).isEmpty(), rumor);
			assertTrue(form.health() >= 100 && form.health() <= 500 && form.damage() >= 10 && form.damage() <= 25, form.toString());
		}
	}

	@Test
	void everyBodyHoldsTogether() {
		for (Form form : many().subList(0, 600)) {
			List<Bones.Part> bones = Bones.of(form);
			assertEquals(bones, Bones.of(form));
			for (int i = 0; i < bones.size(); i++) assertTrue(bones.get(i).parent() < i, form.toString());
			long boxes = bones.stream().mapToLong(b -> b.boxes().size()).sum();
			assertTrue(boxes >= 6 && boxes < 400, boxes + " boxes: " + form);
			long eyes = bones.stream().flatMap(b -> b.boxes().stream()).filter(b -> b.skin() == Bones.Skin.EYE).count();
			assertEquals(form.eyes() == 0, eyes == 0, form.toString());
			Hide hide = Hide.of(form, bones);
			assertEquals(boxes, hide.places().size());
			assertEquals(hide.width() * hide.height(), hide.pixels().length);
			int number = 0;
			for (Bones.Box box : bones.stream().flatMap(b -> b.boxes().stream()).toList()) {
				int[] place = hide.places().get(number++);
				// Wings are flat.
				assertTrue(Stream.of(box.w(), box.h(), box.d()).filter(size -> size <= 0).count() <= 1 && place[0] + 2 * (box.w() + box.d()) <= hide.width() && place[1] + box.d() + box.h() <= hide.height(), form + " " + box);
			}
		}
	}

	@Test
	void eachMaterialHasAWeaponOrNone() {
		Map<Stuff, Stuff.Weakness> weak = Arrays.stream(Stuff.values()).collect(Collectors.toMap(s -> s, Stuff::weakness));
		assertEquals(Stuff.Weakness.PICK, weak.get(Stuff.STONE));
		assertEquals(Stuff.Weakness.MACE, weak.get(Stuff.METAL));
		// Whoever says to shoot fire at it must not let the arrows through.
		assertFalse(Stuff.SNOW.letsArrowsThrough());
		assertTrue(Stuff.STEAM.letsArrowsThrough());
	}
}
