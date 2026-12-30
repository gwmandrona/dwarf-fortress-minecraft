package io.github.gwmandrona.dfworlds.guide;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.job.Job;
import io.github.gwmandrona.dfworlds.settings.Setting;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Keeps the guide complete. Whoever adds something to the mod has to tell players about it: each test here names what no
 * page covers yet. {@code dfworlds/guide/contents.txt} explains how to write one.
 */
class GuideCoverageTest {
	private static final Path ROOT = Path.of("..");
	private static final Guide GUIDE = Guide.book();
	/** For those who work on the mod or have not installed it yet. */
	private static final Set<String> NOT_FOR_PLAYERS = Set.of("ideas.md", "publishing.md", "curseforge-page.md");
	/** Code that players only ever see through something else. */
	private static final Set<String> BEHIND_THE_SCENES = Set.of("export", "geo", "model", "ui", "society", "season");
	private static final Set<String> TARGETS = Set.of("journal", "legends", "screen", "sounds");

	/** Fails with everything that is missing at once. */
	private static void covers(String what, String fix, Collection<String> wanted, Collection<String> covered) {
		Set<String> missing = new TreeSet<>(wanted);
		missing.removeAll(covered);
		assertTrue(missing.isEmpty(), "No page of the guide covers the " + what + " " + missing + ". " + fix);
	}

	private static Set<String> all(Function<Guide.Page, List<String>> field) {
		return GUIDE.pages().flatMap(page -> field.apply(page).stream()).collect(Collectors.toSet());
	}

	private static String read(Path file) throws IOException {
		return Files.readString(file);
	}

	private static List<String> found(String pattern, String text) {
		Matcher matcher = Pattern.compile(pattern).matcher(text);
		List<String> found = new ArrayList<>();
		while (matcher.find()) {
			found.add(matcher.group(1));
		}
		return found;
	}

	private static List<String> names(Path folder) throws IOException {
		try (Stream<Path> files = Files.list(folder)) {
			return files.map(file -> file.getFileName().toString()).toList();
		}
	}

	private static String language() throws IOException {
		StringBuilder all = new StringBuilder();
		for (Path file : List.of(ROOT.resolve("src/main/resources/assets/dfworlds/lang/en_us.json"), ROOT.resolve("src/client/resources/assets/dfworlds/lang/en_us.json"))) {
			all.append(Files.exists(file) ? read(file) : "");
		}
		return all.toString();
	}

	private static Set<String> recipesShown() {
		return GUIDE.pages().flatMap(page -> page.sections().stream()).flatMap(section -> section.blocks().stream())
			.filter(Guide.Recipe.class::isInstance).map(block -> ((Guide.Recipe) block).id()).collect(Collectors.toSet());
	}

	@Test
	void everythingInTheDocs() throws IOException {
		List<String> docs = names(ROOT.resolve("docs")).stream().filter(name -> name.endsWith(".md") && !NOT_FOR_PLAYERS.contains(name)).toList();
		covers("documents", "Write a page, or name the file after \"docs:\" on the page that covers it.", docs, all(Guide.Page::docs));
		covers("documents that pages name, but that do not exist:", "Correct them.", all(Guide.Page::docs), docs);
	}

	@Test
	void everyPackage() throws IOException {
		Set<String> packages = new HashSet<>();
		for (String source : List.of("core/src/main/java", "src/main/java")) {
			names(ROOT.resolve(source).resolve("io/github/gwmandrona/dfworlds")).stream().filter(name -> !name.contains(".")).forEach(packages::add);
		}
		Set<String> covered = all(Guide.Page::code);
		covered.addAll(BEHIND_THE_SCENES);
		covers("packages", "Write a page about what they do for players, with \"code:\" and the name of the package.", packages, covered);
	}

	@Test
	void everyBlockItemAndCreature() throws IOException {
		List<String> things = found("\"(?:block|item|entity)\\.dfworlds\\.([a-z0-9_]+)\"", language()).stream().map(name -> "dfworlds:" + name).toList();
		assertTrue(things.size() > 50, "the names of the mod's things were not found");
		covers("things", "Name them after \"about:\" on the page that explains them.", things, all(Guide.Page::about));
		Set<String> about = all(Guide.Page::about);
		covers("roles", "Name them after \"about:\" on the page that explains them.", Stream.of(Role.values()).map(Role::name).toList(), about);
		about.removeIf(id -> id.startsWith("minecraft:") || Stream.of(Role.values()).anyMatch(role -> role.name().equals(id)));
		covers("things that pages name, but that do not exist:", "Correct them.", about, things);
	}

	@Test
	void everyRecipe() throws IOException {
		Path folder = ROOT.resolve("src/main/resources/data/dfworlds/recipe");
		Set<String> shown = recipesShown(), missing = new TreeSet<>();
		for (String file : names(folder)) {
			String id = "dfworlds:" + file.replace(".json", "");
			String result = found("\"result\"\\s*:\\s*(?:\\{[^}]*?\"id\"\\s*:\\s*)?\"([^\"]+)\"", read(folder.resolve(file))).stream().findFirst().orElse("");
			boolean onItsPage = GUIDE.about(result).stream().flatMap(page -> page.sections().stream()).flatMap(section -> section.blocks().stream())
				.anyMatch(Guide.Recipe.class::isInstance);
			if (!shown.contains(id) && !onItsPage) {
				missing.add(id);
			}
		}
		covers("recipes", "Show them with {recipe ...}.", missing, Set.of());
		covers("recipes that pages show, but that do not exist:", "Correct them.", shown,
			names(folder).stream().map(file -> "dfworlds:" + file.replace(".json", "")).toList());
	}

	@Test
	void everySettingJobTabAndKey() throws IOException {
		String text = GUIDE.pages().map(page -> page.plain(null)).collect(Collectors.joining("\n")).toLowerCase();
		covers("settings", "Name them on \"Danger levels\" or \"What changes by itself\", with a link to the page about them.",
			Stream.of(Setting.values()).map(Setting::title).toList(),
			GUIDE.pages().filter(page -> page.docs().contains("settings.md")).flatMap(page -> page.sections().stream()).flatMap(section -> section.blocks().stream())
				.filter(Guide.Row.class::isInstance).map(block -> ((Guide.Row) block).name()).toList());
		covers("jobs", "Add a row to \"The eight jobs\".", Stream.of(Job.values()).map(Job::heading).toList(),
			GUIDE.page("eight-jobs").orElseThrow().sections().getFirst().blocks().stream().filter(Guide.Row.class::isInstance).map(block -> ((Guide.Row) block).name()).toList());
		String screen = read(ROOT.resolve("src/client/java/io/github/gwmandrona/dfworlds/client/JournalScreen.java"));
		List<String> tabs = found("\\t\\t[A-Z_]+\\(\"([^\"]+)\", new ItemStack", screen);
		assertTrue(tabs.size() > 10, "the tabs of the journal were not found");
		covers("pages of the journal", "Say what they are for.", tabs, tabs.stream().filter(tab -> text.contains(tab.toLowerCase())).toList());
		List<String> keys = found("\"key\\.dfworlds\\.([a-z_]+)\"", language());
		assertTrue(keys.size() > 4, "the keys were not found");
		covers("keys", "Add them to Guide.KEYS and to the page \"Keys\".", keys, Guide.KEYS);
		covers("keys", "Add them to the page \"Keys\".", keys, found("\\{(\\w+)}", GUIDE.page("keys").orElseThrow().plain(null)));
	}

	@Test
	void everyPageHoldsTogether() throws IOException {
		Set<String> ids = new HashSet<>(), titles = new HashSet<>(), pictures = new HashSet<>();
		List<String> wrong = new ArrayList<>();
		GUIDE.pages().forEach(page -> {
			if (!ids.add(page.id()) | !titles.add(page.title())) {
				wrong.add(page.title() + " is there twice");
			}
			if (!page.picture().isEmpty()) {
				if (!pictures.add(page.picture()) || page.caption().isEmpty()) {
					wrong.add(page.title() + " needs a picture of its own, with a caption");
				}
			}
			if (!page.added().isEmpty() && !page.added().matches("20\\d\\d-[01]\\d-[0-3]\\d")) {
				wrong.add(page.title() + ": write the day like 2026-12-30");
			}
			if (page.lead().words().length() > 420) {
				wrong.add(page.title() + ": the first paragraph has " + page.lead().words().length() + " letters. Minecraft's own book wants 420 at most.");
			}
		});
		GUIDE.pages().forEach(page -> page.sections().forEach(section -> section.blocks().forEach(block -> {
			String words = switch (block) {
				case Guide.Text text -> text.words();
				case Guide.Row row -> row.words();
				default -> "";
			};
			Guide.spans(words).stream().map(Guide.Span::to).filter(to -> to != null && !ids.contains(to)).forEach(to -> wrong.add(page.title() + " leads to no page: " + to));
			found("\\{([^}]*)}", words + (block instanceof Guide.Row row ? row.name() : "")).stream().filter(key -> !Guide.KEYS.contains(key))
				.forEach(key -> wrong.add(page.title() + " names a key that does not exist: " + key));
			if (block instanceof Guide.Open open && !TARGETS.contains(open.what().split(" ")[0])) {
				wrong.add(page.title() + " has a button for " + open.what());
			}
		})));
		Role[] roles = Role.values();
		GUIDE.marks().stream().filter(mark -> mark.kind() == Mark.Kind.ROLE && Stream.of(roles).noneMatch(role -> role.name().equals(mark.what())))
			.forEach(mark -> wrong.add("There is no role " + mark.what()));
		Path folder = ROOT.resolve("src/client/resources/assets/dfworlds/textures/guide");
		Set<String> files = names(folder).stream().filter(file -> file.endsWith(".png")).map(file -> file.replace(".png", "")).collect(Collectors.toSet());
		assertAll(() -> assertTrue(wrong.isEmpty(), String.join("\n", wrong)),
			() -> covers("pictures that pages name, but that do not exist:", "Make them with tools/make_guide_pictures.py.", pictures, files),
			() -> covers("pictures", "Delete them, or show them.", files, pictures));
	}
}
