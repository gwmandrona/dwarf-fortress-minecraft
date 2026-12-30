package io.github.gwmandrona.dfworlds.blight;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.beast.Form;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Region;
import io.github.gwmandrona.dfworlds.settings.Strength;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The curses of both worlds that come with the mod, and when they strike. */
class BlightTest {
	@TempDir Path empty;

	private DfWorld load(String name) { return new ExportLibrary(empty).load(name); }

	private static List<Region> evil(DfWorld world) {
		return world.regions().stream().filter(r -> r.tiles().stream().anyMatch(t -> world.tile(t.x(), t.y()).isEvil())).toList();
	}

	@Test
	void eachLandHasACurseOfItsOwn() {
		for (String name : List.of(ExportLibrary.SAMPLE, "built-in/realms_of_soul")) {
			DfWorld world = load(name);
			Blights blights = new Blights(world), again = new Blights(world);
			Map<Blight, String> seen = new HashMap<>();
			Set<Blight.Kind> kinds = EnumSet.noneOf(Blight.Kind.class);
			for (Region region : evil(world)) {
				Blight blight = blights.of(region.id());
				assertEquals(blight, again.of(region.id()), "It changes from save to save");
				assertFalse(blight.kinds().isEmpty());
				kinds.addAll(blight.kinds());
				String told = blight.brief() + String.join(" ", blight.describe());
				assertFalse(seen.containsValue(told), "Two lands are the same: " + told);
				seen.put(blight, told);
				System.out.println(name + " " + region.name() + " (" + region.tiles().size() + "): " + blight.brief() + ". " + String.join(" ", blight.describe()));
			}
			assertEquals(EnumSet.allOf(Blight.Kind.class), kinds, name);
		}
	}

	@Test
	void evilThatSpreadsBringsItsOwn() {
		Blights blights = new Blights(load(ExportLibrary.SAMPLE));
		Blight land = blights.of(0);
		assertTrue(land.withRestlessDead().restless());
		assertEquals(Harm.BLISTERS, land.withCinders().cloud().harm());
	}

	@Test
	void spellsComeWithFairWarning() {
		Blight blight = new Blights(load(ExportLibrary.SAMPLE)).of(37);
		Map<Strength, Integer> count = new EnumMap<>(Strength.class);
		for (Strength strength : Strength.values()) {
			for (int stretch = 0; stretch < 1000; stretch++) {
				long now = (long) stretch * Forecast.STRETCH;
				Forecast.Spell spell = Forecast.of(blight, now, strength).orElse(null);
				assertEquals(Optional.ofNullable(spell), Forecast.of(blight, now + Forecast.STRETCH - 1, strength), "It changes on the way");
				if (spell == null) continue;
				count.merge(strength, 1, Integer::sum);
				assertTrue(spell.start() - Forecast.WARNING >= now && spell.end() <= now + Forecast.STRETCH, "It runs over");
				assertTrue(spell.isNear(spell.start() - 1) && !spell.isOn(spell.start() - 1) && spell.isOn(spell.start()));
				assertEquals(spell, Forecast.next(blight, spell.end() - 1, strength).orElseThrow());
				assertNotEquals(Optional.of(spell), Forecast.next(blight, spell.end(), strength));
			}
		}
		assertTrue(count.get(Strength.LOW) < 400 && count.get(Strength.USUAL) > 500 && count.get(Strength.USUAL) < 700 && count.get(Strength.HIGH) == 1000, count.toString());
	}

	@Test
	void whoeverIsCarefulComesThroughAlive() {
		double bare = 0, dressed = 0;
		int untilBare = 0, untilDressed = 0;
		while (bare < Exposure.WORST) {
			bare = Exposure.more(bare, Harm.HUSKS, Exposure.cover(0, false));
			untilBare++;
		}
		while (dressed < Exposure.WORST) {
			dressed = Exposure.more(dressed, Harm.HUSKS, Exposure.cover(3, true));
			untilDressed++;
		}
		assertTrue(untilBare >= 15, "A cloud kills after " + untilBare + " seconds");
		// Longer than any cloud takes to pass.
		assertTrue(untilDressed > 120, "Well dressed, it takes " + untilDressed + " seconds");
		int wash = 0;
		while (bare > 0) {
			bare = Exposure.less(bare, true);
			wash++;
		}
		assertTrue(wash <= 4);
	}

	@Test
	void anyAnimalHasABody() {
		for (String species : List.of("cow", "sheep", "polar_bear", "chicken", "something_new")) {
			Form form = Husks.of(species, new Random(3));
			assertEquals(form, Form.read(form.write()));
			assertTrue(form.health() < 100);
		}
	}
}
