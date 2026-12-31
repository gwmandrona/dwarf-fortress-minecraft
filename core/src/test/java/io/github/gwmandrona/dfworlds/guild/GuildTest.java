package io.github.gwmandrona.dfworlds.guild;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.alchemy.Virtue;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.living.*;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.story.*;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The guilds of the worlds that come with the mod, and what becomes of them. */
class GuildTest {
	private static History sample, large;

	@BeforeAll
	static void load(@TempDir Path empty) {
		ExportLibrary library = new ExportLibrary(empty);
		sample = new History(library.load(ExportLibrary.SAMPLE));
		large = new History(library.load(library.defaultName()));
	}

	@Test
	void everyWorldHasGuildsOfEveryCraft() {
		for (History history : List.of(sample, large)) {
			Guilds guilds = history.guilds();
			for (Craft craft : Craft.values()) assertFalse(guilds.of(craft).isEmpty(), craft + " in " + history.world().name());
			assertEquals(guilds.all().size(), guilds.all().stream().map(Guild::name).distinct().count());
			for (Guild guild : guilds.all()) {
				assertEquals(guild.seat(), guild.houses().getFirst());
				assertEquals(3, new HashSet<>(guild.secrets()).size());
				assertTrue(guild.secrets().stream().allMatch(s -> s.craft() == guild.craft()));
				assertTrue(guild.houses().stream().allMatch(s -> Guilds.suits(history, history.site(s).orElseThrow(), guild.craft())), guild.toString());
				Guild rival = guilds.of(guild.rival()).orElse(null);
				if (rival != null) assertEquals(guild.id(), rival.rival());
				if (rival != null && rival.craft() == guild.craft()) assertTrue(guild.secrets().stream().anyMatch(s -> !rival.secrets().contains(s)));
				assertTrue(guild.founded() > 0 && guild.founded() < history.world().currentYear() + 1, guild.toString());
			}
			assertTrue(guilds.all().stream().filter(g -> g.rival() == -1).count() <= 1);
			assertEquals(guilds.all(), Guilds.of(new History(history.world())).all());
		}
	}

	@Test
	void guildsOfDwarfFortressComeFirst() {
		List<Guild> real = large.guilds().all().stream().filter(g -> g.id() >= 0).toList();
		assertTrue(real.size() >= 5, "Only " + real.size());
		for (Guild guild : real) {
			assertEquals("guild", large.world().entity(guild.id()).type());
		}
	}

	/** If this fails, every world that somebody plays in gets other guilds. */
	@Test
	void theGuildsOfAWorldNeverChange() {
		String all = sample.guilds().all().stream().map(g -> g.name() + "/" + g.temper() + "/" + g.seat() + "/" + g.secrets().getFirst()).collect(Collectors.joining("\n"));
		assertEquals("""
			the Circle of the Amber Drop/GREEDY/5/KEEN_NOSE
			the Table of Bitter Roots/GREEDY/2/STEADY_FLAME
			the Company of the Long Tongs/PROUD/6/NOTHING_WASTED
			the Brotherhood of the Deep Forge/JEALOUS/2/TRUE_EYE
			the Lodge of the Grey Feather/DARING/5/FIRST_BLOW
			the Guild of the Last Wolf/DARING/1/STILL_WALK
			the Friends of the Lost Key/PROUD/1/SILVER_TONGUE
			the Company of the Ninth Hour/DARING/6/QUICK_FINGERS""", all);
	}

	@Test
	void guildsGrowQuarrelAndGoOn() {
		Map<String, Integer> count = new TreeMap<>();
		for (long seed = 1; seed <= 3; seed++) {
			Chronicler c = new Chronicler(large.world(), List.of(), seed);
			List<HistoricalEvent> log = new ArrayList<>();
			for (int season = 0; season < 60; season++) {
				List<HistoricalEvent> events = c.pass(Shield.NONE, List.of());
				log.addAll(events);
				Teller teller = new Teller(c.history());
				for (HistoricalEvent e : events) {
					if (!e.fields().has(Events.GUILD)) continue;
					count.merge(e.type(), 1, Integer::sum);
					if (Events.isHidden(e)) continue;
					String told = teller.tell(e).orElse("");
					assertTrue(told.contains(e.fields().get("name").substring(1)) && !told.contains("null") && !told.contains("%"), e + ": " + told);
				}
			}
			assertEquals(c.guilds(), new Chronicler(large.world(), log, seed).guilds());
			assertTrue(c.guilds().stream().filter(Chapter::stands).count() >= c.guilds().size() * 2 / 3);
			c.guilds().forEach(g -> assertTrue(g.houses().size() <= 8, g.toString()));
		}
		for (String type : List.of(Events.GUILD_HOUSE, Events.GUILD_FEUD, Events.GUILD_PEACE, Events.GUILD_BLOW, Events.GUILD_MASTER)) {
			int times = count.getOrDefault(type, 0);
			assertTrue(times >= 3 && times < 300, type + ": " + times + " of " + count);
		}
	}

	@Test
	void theCouncilListensToPlayers() {
		Chronicler c = new Chronicler(large.world(), List.of(), 7);
		int kept = 0, asked = 0;
		for (Chapter before : c.guilds()) {
			Motion motion = before.motions().stream().filter(m -> m.kind() == Motion.Kind.EXPAND).findFirst().orElse(null);
			if (motion == null) continue;
			asked++;
			c.guild("Urist", GuildOrder.vote(before.guild().id(), motion, GuildRank.MASTER.voice()), Shield.NONE, List.of());
			c.guild("Urist", GuildOrder.of(GuildOrder.Kind.COUNCIL, before.guild().id()), Shield.NONE, List.of());
			if (c.guilds().stream().anyMatch(g -> g.guild().id() == before.guild().id() && g.houses().contains(motion.target()))) kept++;
		}
		assertTrue(asked > 0);
		assertEquals(asked, kept, "Nobody can outvote a master");
	}

	@Test
	void aPlayerCanLeadAGuildAndBreakItsRival() {
		Chronicler c = new Chronicler(large.world(), List.of(), 3);
		Guild guild = c.guilds().stream().filter(g -> g.guild().rival() != -1 && c.guilds().stream().anyMatch(r -> r.guild().id() == g.guild().rival() && r.houses().size() > 1)).findFirst().orElseThrow().guild();
		c.guild("Urist", GuildOrder.of(GuildOrder.Kind.LEAD, guild.id()), Shield.NONE, List.of());
		assertEquals("Urist", of(c, guild.id()).hero());
		int houses = of(c, guild.rival()).houses().size();
		for (int i = 0; i < 3; i++) c.guild("Urist", GuildOrder.of(GuildOrder.Kind.BLOW, guild.id()), Shield.NONE, List.of());
		assertEquals(houses - 1, of(c, guild.rival()).houses().size());
		c.guild("Urist", GuildOrder.of(GuildOrder.Kind.RESIGN, guild.id()), Shield.NONE, List.of());
		assertEquals("", of(c, guild.id()).hero());
	}

	@Test
	void everyHouseHasWorkThatCanBeRead() {
		Chronicler c = new Chronicler(large.world(), List.of(), 3);
		c.guilds().stream().filter(g -> g.guild().rival() != -1).limit(4).forEach(g -> c.guild("Urist", GuildOrder.vote(g.guild().id(), new Motion(Motion.Kind.FEUD, g.guild().rival()), 9), Shield.NONE, List.of()));
		Set<GuildTask.Kind> kinds = EnumSet.noneOf(GuildTask.Kind.class);
		List<Virtue> virtues = List.of(Virtue.values());
		for (Chapter chapter : c.guilds()) {
			Chapter feuding = new Chapter(chapter.guild(), chapter.houses(), -1, "", true, 0, false, List.of()), rival = chapter.guild().rival() == -1 ? null : of(c, chapter.guild().rival());
			for (int period = 0; period < 30; period++) {
				for (GuildTask task : GuildBoard.tasks(feuding, rival, chapter.houses().getFirst(), period, GuildRank.FELLOW, virtues, s -> 5)) {
					kinds.add(task.kind());
					assertTrue(task.pay() >= 2 && task.pay() <= 14 && task.honor() > 0, task.toString());
					assertFalse(task.heading("Town").isEmpty() || task.words("Town", "them").contains("null"));
					assertTrue(task.heading("Town").length() < 48, task.heading("Town"));
				}
				assertEquals(GuildBoard.tasks(feuding, rival, chapter.houses().getFirst(), period, GuildRank.PRENTICE, virtues, s -> 5).getFirst(),
					GuildBoard.tasks(feuding, rival, chapter.houses().getFirst(), period, GuildRank.WARDEN, virtues, s -> 5).getFirst());
			}
			for (GuildRank rank : GuildRank.values()) assertTrue(GuildBoard.trial(chapter.guild(), chapter.houses().getFirst(), rank, virtues).isTrial());
		}
		assertEquals(EnumSet.allOf(GuildTask.Kind.class), kinds);
	}

	/** Whoever listens to the lock needs a few tries for each pin, and never gets stuck. */
	@Test
	void everyLockCanBeOpened() {
		for (int seed = 0; seed < 300; seed++) {
			Tumblers lock = new Tumblers(Tumblers.FEWEST + seed % 4, seed);
			Random dice = new Random(seed);
			int tries = 0, low = 0, high = lock.pins() - 1;
			// What is known of the order: the pin at each place, once it was found.
			List<Integer> found = new ArrayList<>();
			while (!lock.isOpen()) {
				int set = (int) lock.pinsSet().stream().filter(p -> p).count();
				int pin;
				if (set < found.size()) {
					pin = found.get(set);
				} else {
					List<Integer> open = java.util.stream.IntStream.rangeClosed(low, high).filter(p -> !found.contains(p)).boxed().toList();
					pin = open.get(dice.nextInt(open.size()));
				}
				Tumblers.Answer answer = lock.push(pin);
				assertNotEquals(Tumblers.Answer.ALREADY, answer);
				if ((answer == Tumblers.Answer.SET || answer == Tumblers.Answer.OPEN) && set == found.size()) {
					found.add(pin);
					low = 0;
					high = lock.pins() - 1;
				}
				if (answer == Tumblers.Answer.LEFT) high = pin - 1;
				if (answer == Tumblers.Answer.RIGHT) low = pin + 1;
				assertTrue(++tries < 45);
			}
			assertTrue(lock.pinsSet().stream().allMatch(p -> p));
		}
	}

	@Test
	void townsForgetAndDarknessHelps() {
		assertEquals(0, Heat.after(40, 4, false));
		assertEquals(20, Heat.after(40, 1, true));
		assertEquals(24, Heat.sight(24, 0, false, 0, true));
		assertTrue(Heat.sight(24, 0, true, 0, false) < 9);
		assertTrue(Heat.sight(24, 0, true, 0, true) < Heat.sight(24, 80, true, 0, true));
		Random dice = new Random(3);
		double all = 0;
		for (int i = 0; i < 4_000; i++) {
			Valuable found = Valuable.of(dice, i % 3);
			assertTrue(found.worth() >= 2 && found.worth() <= 26);
			all += found.worth();
		}
		assertEquals(6, all / 4_000, 1);
	}

	private static Chapter of(Chronicler c, int guild) { return c.guilds().stream().filter(g -> g.guild().id() == guild).findFirst().orElseThrow(); }
}
