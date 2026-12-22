package io.github.gwmandrona.dfworlds.story;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Runs the story code on the built-in sample, which goes through the real file reader. */
class SampleStoryTest {
	@Test
	void sampleWorldHasPeopleRuinsAndQuests(@TempDir Path empty) {
		History history = new History(new ExportLibrary(empty).load(ExportLibrary.SAMPLE));
		Residents residents = new Residents(history);
		List<Quest> quests = new QuestMaker(history, residents).open(List.of());
		for (Site site : history.world().sites()) {
			List<Goods.Stack> hoard = Goods.hoard(history, site);
			boolean lived = SiteFate.of(history, site).kind() == SiteFate.Kind.STANDING && !Outlaws.isCamp(site);
			assertTrue(lived == hoard.isEmpty(), "Hoard in " + site.name() + ": " + hoard);
			assertTrue(hoard.stream().allMatch(s -> s.count() > 0 && s.count() <= 64), hoard.toString());
			if (!hoard.isEmpty()) System.out.println("Hoard " + site.name() + " " + hoard);
		}
		assertTrue(quests.stream().noneMatch(q -> Outlaws.isCamp(history.site(q.giverSiteId()).orElseThrow())), "A bandit gives a quest");
		// The dragon keeps something of someone it killed.
		assertTrue(history.world().sites().stream().filter(s -> s.type().equals("lair"))
			.anyMatch(s -> Goods.hoard(history, s).stream().anyMatch(i -> i.lore().contains("killed"))));
		// Only children, nobles and others without a job have nothing to sell.
		for (HistoricalFigure figure : history.world().figures()) {
			boolean jobless = figure.associatedType().isBlank() || figure.associatedType().equalsIgnoreCase("standard");
			assertTrue(jobless == Goods.tradeOf(figure.associatedType()).isEmpty(), "No trade for a " + figure.associatedType());
		}
		for (Quest.Kind kind : List.of(Quest.Kind.SLAY_BEAST, Quest.Kind.RECOVER_ARTIFACT)) {
			assertTrue(quests.stream().anyMatch(q -> q.kind() == kind), "No " + kind);
		}
		assertFalse(quests.stream().anyMatch(q -> q.plea().contains("unknown") || q.plea().contains("nameless")));
		quests.forEach(q -> System.out.println("Quest " + q));
		assertTrue(quests.stream().allMatch(q -> history.figure(q.giverId()).orElseThrow().isAlive()));
		assertTrue(history.world().sites().stream().anyMatch(s -> SiteFate.of(history, s).kind().ruined()));
		assertTrue(history.world().sites().stream().anyMatch(s -> !residents.of(s.id()).isEmpty()));
	}
}
