package io.github.gwmandrona.dfworlds.story;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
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
