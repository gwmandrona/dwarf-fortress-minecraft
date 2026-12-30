package io.github.gwmandrona.dfworlds.story;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RumorsTest {
	private static Rumors of(History history, List<Deed> deeds) {
		return new Rumors(history, new QuestMaker(history, new Residents(history)), deeds);
	}

	/** Everything one town has to tell. */
	private static List<Rumors.Rumor> ask(Rumors rumors, Site town) {
		List<Rumors.Rumor> told = new ArrayList<>();
		Set<Integer> heard = new HashSet<>();
		for (Optional<Rumors.Rumor> next; (next = rumors.next(town, heard, Set.of())).isPresent(); heard.add(next.get().siteId())) told.add(next.get());
		return told;
	}

	@Test
	void sampleTownsPointToThingsThatAreThere(@TempDir Path empty) {
		History history = new History(new ExportLibrary(empty).load(ExportLibrary.SAMPLE));
		Residents residents = new Residents(history);
		Rumors rumors = of(history, List.of());
		Set<Rumors.Kind> kinds = EnumSet.noneOf(Rumors.Kind.class);
		for (Site town : history.world().sites()) {
			if (residents.of(town.id()).isEmpty() || Outlaws.isCamp(town)) continue;
			List<Rumors.Rumor> told = ask(rumors, town);
			assertFalse(told.isEmpty(), "Nothing to tell in " + town.name());
			assertEquals(told.size(), told.stream().map(Rumors.Rumor::siteId).distinct().count());
			// With different things around, nobody goes on about only one of them.
			if (told.stream().map(Rumors.Rumor::kind).distinct().count() > 2) {
				assertTrue(told.stream().limit(3).map(Rumors.Rumor::kind).distinct().count() > 1, town.name());
			}
			System.out.println("In " + town.name() + ":");
			for (Rumors.Rumor rumor : told) {
				System.out.println("  [" + rumor.label() + "] " + rumor.words());
				kinds.add(rumor.kind());
				Site there = history.site(rumor.siteId()).orElseThrow();
				boolean standing = SiteFate.of(history, there).kind() == SiteFate.Kind.STANDING;
				assertTrue(!standing || Outlaws.isCamp(there) || rumor.kind() == Rumors.Kind.BEAST || rumor.kind() == Rumors.Kind.NECROMANCER, rumor + " points to a living town");
				assertFalse(rumor.words().contains("forgotten") && !rumor.words().contains("forgotten beast"), rumor.words());
			}
		}
		// Nobody of rank lies in a tomb in this small world. DungeonTest asks where somebody does.
		assertEquals(EnumSet.complementOf(EnumSet.of(Rumors.Kind.DUNGEON)), kinds);
	}

	@Test
	void nobodyTalksAboutTheDead(@TempDir Path empty) {
		History history = new History(new ExportLibrary(empty).load(ExportLibrary.SAMPLE));
		Quest hunt = new QuestMaker(history, new Residents(history)).open(List.of()).stream()
			.filter(q -> q.kind() == Quest.Kind.SLAY_BEAST && q.targetSiteId() >= 0).findFirst().orElseThrow();
		assertEquals(Rumors.Kind.BEAST, of(history, List.of()).about(hunt.targetSiteId()).orElseThrow().kind());
		String name = history.figureName(hunt.targetId());
		assertFalse(of(history, List.of(hunt.deed(125, "Tester"))).about(hunt.targetSiteId()).map(r -> r.words().contains(name + " lives")).orElse(false));
	}

	/**
	 * A file as the game writes it: hundreds of places, ids such as COLOSSUS_BRONZE, beasts and lairs without a name,
	 * fields that hold -1, and events that leave people out.
	 */
	@Test
	void copesWithALargeUntidyExport(@TempDir Path folder) throws Exception {
		Path export = Files.createDirectories(folder.resolve("big"));
		int size = 65, towns = 700;
		StringBuilder map;
		try (var in = getClass().getResourceAsStream("/dfworlds/sample/sample-00125-01-01-world_map.csv")) {
			List<String> lines = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).lines().toList();
			map = new StringBuilder(lines.getFirst().replace("33,33", size + "," + size)).append('\n').append(lines.get(1)).append('\n');
			String land = lines.get(2).split(",", 3)[2];
			for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) map.append(x).append(',').append(y).append(',').append(land).append('\n');
		}
		Random random = new Random(5);
		StringBuilder sites = new StringBuilder(), owners = new StringBuilder(), people = new StringBuilder(), events = new StringBuilder();
		String[] races = {"COLOSSUS_BRONZE", "BIRD_ROC", "DRAGON", "FORGOTTEN_BEAST_12", "TITAN_3", "NIGHT_CREATURE_41"};
		int event = 0;
		for (int i = 1; i <= towns; i++) {
			int x = random.nextInt(size), y = random.nextInt(size), kind = i % 5;
			String type = kind == 0 ? "lair" : kind == 1 ? "camp" : kind == 2 ? "dark fortress" : "hamlet";
			sites.append("<site><id>%d</id><type>%s</type><name>%s</name><coords>%d,%d</coords><rectangle>%d,%d:%d,%d</rectangle></site>\n"
				.formatted(i, type, i % 35 == 0 ? "" : "place" + i, x, y, x * 16, y * 16, x * 16 + 2, y * 16 + 2));
			owners.append("<site><id>%d</id><civ_id>1</civ_id><cur_owner_id>%d</cur_owner_id></site>\n".formatted(i, kind == 0 || kind == 4 ? -1 : 1));
			String race = kind == 0 ? races[i / 5 % races.length] : "HUMAN";
			people.append(("<historical_figure><id>%d</id>%s<race>%s</race><caste>MALE</caste><birth_year>1</birth_year><death_year>-1</death_year>"
				+ "<associated_type>STANDARD</associated_type><site_link><link_type>%s</link_type><site_id>%d</site_id></site_link></historical_figure>\n")
				.formatted(i, i % 10 == 0 ? "" : "<name>person" + i + "</name>", race, kind == 0 ? "lair" : "home structure", i));
			if (kind == 0) events.append(("<historical_event><id>%d</id><year>50</year><seconds72>-1</seconds72><type>hf died</type><hfid>%d</hfid>"
				+ "<slayer_hfid>%d</slayer_hfid><slayer_race>%s</slayer_race><cause>struck</cause><site_id>-1</site_id></historical_event>\n")
				.formatted(event++, 90000 + i, i, race));
		}
		String head = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<df_world>\n";
		Files.writeString(export.resolve("region1-00250-01-01-world_map.csv"), map);
		Files.writeString(export.resolve("region1-00250-01-01-legends.xml"), head + "<sites>\n" + sites + "</sites>\n<entities><entity><id>1</id><name>the realm</name></entity></entities>\n"
			+ "<historical_figures>\n" + people + "</historical_figures>\n<historical_events>\n" + events + "</historical_events>\n</df_world>\n");
		Files.writeString(export.resolve("region1-00250-01-01-legends_plus.xml"), head + "<name>x</name><sites>\n" + owners
			+ "</sites>\n<entities><entity><id>1</id><race>human</race><type>civilization</type></entity></entities>\n</df_world>\n");
		ExportLibrary library = new ExportLibrary(folder);
		History history = new History(library.load(library.names().stream().filter(n -> !n.equals(ExportLibrary.SAMPLE)).findFirst().orElseThrow()));
		Residents residents = new Residents(history);
		assertEquals(towns, history.world().sites().size());

		Rumors rumors = assertTimeout(Duration.ofSeconds(2), () -> of(history, List.of()));
		Set<Rumors.Kind> kinds = EnumSet.noneOf(Rumors.Kind.class);
		Set<String> words = new HashSet<>();
		int asked = 0;
		for (Site town : history.world().sites()) {
			if (Outlaws.isCamp(town) || residents.of(town.id()).isEmpty()) continue;
			asked++;
			List<Rumors.Rumor> told = ask(rumors, town);
			assertEquals(8, told.size(), "In " + town.name());
			told.forEach(r -> {
				kinds.add(r.kind());
				words.add(r.words());
			});
		}
		assertTrue(asked > 200, "Only " + asked + " towns");
		assertEquals(EnumSet.of(Rumors.Kind.BEAST, Rumors.Kind.BANDITS, Rumors.Kind.RUIN), kinds);
		words.stream().limit(12).forEach(System.out::println);
		assertTrue(words.stream().anyMatch(w -> w.startsWith("A bronze colossus")) && words.stream().anyMatch(w -> w.startsWith("A roc")));
		assertTrue(words.stream().noneMatch(w -> w.contains("_") || w.contains("  ") || w.contains("null") || w.contains("-1")), words.toString());
	}
}
