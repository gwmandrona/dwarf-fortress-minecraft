package io.github.gwmandrona.dfworlds.creature;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.gwmandrona.dfworlds.creature.Allegiance.Relation;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.geo.WorldLookup;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Entity;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class CivRelationsTest {
	private final DfWorld world = new ExportLibrary(Path.of("missing")).load(ExportLibrary.SAMPLE);
	private final WorldLookup lookup = new WorldLookup(world);
	private final CivRelations relations = new CivRelations(world, lookup);

	private int civ(String race) {
		return world.entities().stream().filter(e -> e.type().equals("civilization") && e.race().equals(race))
			.findFirst().orElseThrow().id();
	}

	@Test
	void readsWarsFromTheExport() {
		assertEquals(Relation.WAR, relations.between(civ("GOBLIN"), civ("DWARF")));
		assertEquals(Relation.WAR, relations.between(civ("DWARF"), civ("GOBLIN")));
		assertEquals(Relation.PEACE, relations.between(civ("GOBLIN"), civ("HUMAN")));
		assertEquals(Relation.UNKNOWN, relations.between(civ("GOBLIN"), civ("ELF")));
		assertEquals(Relation.UNKNOWN, relations.between(civ("GOBLIN"), 987_654));
	}

	@Test
	void groupsShareTheirCivilizationsWars() {
		Entity government = world.entities().stream().filter(e -> !e.type().equals("civilization")
			&& lookup.civilizationOf(e) != null && lookup.civilizationOf(e).id() == civ("DWARF")).findFirst().orElseThrow();
		assertEquals(Relation.WAR, relations.between(government.id(), civ("GOBLIN")));
		assertEquals(Relation.PEACE, relations.between(government.id(), civ("DWARF")));
	}
}
