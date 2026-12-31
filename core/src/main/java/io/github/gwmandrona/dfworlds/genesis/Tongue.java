package io.github.gwmandrona.dfworlds.genesis;

import java.util.*;

/**
 * Every name in a new world. Each people gets sounds of its own, drawn from what suits its kind, so names from one town sound
 * alike and those of the next world do not. Bynames and places are English words, all from the lists here.
 */
final class Tongue {
	/** The sounds that a kind of people chooses from: how words begin, their vowels, and how syllables end. */
	private record Mouth(String[] starts, String[] vowels, String[] ends) {
	}

	/** What one people made of them. */
	private record Speech(List<String> starts, List<String> vowels, List<String> ends, double closed) {
	}

	private static final Map<String, Mouth> MOUTHS = Map.of(
		"DWARF", mouth("b br d dr dw f g gr h k kr m n r st t th tr v z", "a e i o u o u", "d g k l ld lm m n nd r rd rk rn st th"),
		"HUMAN", mouth("b c ch d f g h j l m n p r s sh t v w y", "a a e e i o u ai ea", "l m n nd r s sh t x"),
		"ELF", mouth("c f fl h l l m n s sh th v w y ", "a e e i i ie ea ae o", "l ll n r s th"),
		"GOBLIN", mouth("b dr g gl gr j k n r s sk sn sm str t tz v z", "a a o o u u e", "b g k kk ng r rg sk t x zg"),
		"KOBOLD", mouth("b bl d f fl g j k kl l m p t w", "a e i i o u u", "b g k p r t"));

	private static final String[] FIRST = words("""
		amber ash autumn barley birch bitter black blue bold bright bronze broad brown calm clear cloud cold copper dark dawn deep
		dew drift dusk dust east ember even fair fallow fern fire flint fog frost gale glass gold golden granite green grey hazel
		heath high holly hollow honey iron ivy keen lark last lone long low maple marble mild misty moon moss night north oak old
		pale pine plain proud quick quiet rain raven red reed river rowan rust sable salt sand shade sharp silver slate small smoke
		snow soft south spring star steel still stone storm summer sun swift tall thorn thunder timber true twin umber vale warm
		west white wide wild willow winter wind wise wolf""");
	private static final String[] SECOND = words("""
		anvil arch arrow axe bank banner barrow basin beacon bell blade boot bough bow bramble branch bridge brook candle cap
		cloak coin cradle crest crown dale door drum fall feather fence field finger flame ford forge gate glove grain grove
		hammer hand harp haven hearth hill hold hollow hook horn key kettle ladder lantern leaf loom march mark mask mast meadow
		mill mirror moor needle path petal pillar plough pool quill reach rest ridge ring rock roof root sail seal shade shield
		shore song spark spear spire spoon staff stair step stitch strand tower track vault veil wall ward watch water well wheel
		whistle wing wood wreath""");
	private static final String[] THINGS = words("""
		anvils arrows ashes banners bells boughs bridges candles chains circles coins crowns doors echoes embers feathers fields
		flames gates hammers harvests hearths hills keys ladders lanterns leaves mirrors mountains oaths paths pillars promises
		rings rivers roots seasons shields songs spears stars stones storms towers voices walls wheels words""");
	private static final String[] QUALITIES = words("""
		ancient bold boundless bright broken burning clever crimson distant endless faithful fearless first forgotten free gentle
		gilded golden hidden honest humble iron lasting lost merry noble patient proud quiet restless rising seventh shining silent
		silver sleepless solemn stern stubborn sworn tireless tranquil unbroken unseen veiled wandering watchful weathered woven""");
	private static final String[] DREAD = words("""
		ash blight carrion cinder dread fang gloom gore grave hunger malice marrow murk plague rot ruin scourge shriek sorrow
		spite tomb venom wound wrath""");
	private static final String[] GRIM = words("ash bitter black blight bone cinder crimson dark dread dusk fang flint gloom grave grim hunger iron malice marrow murk plague raven rust scourge shadow shriek smoke sorrow spite thorn venom wrath");
	private static final String[] HARD = words("anvil barrow blade chain claw crown fall fang forge gate hammer hold hook horn maw mark march mask pit reach rock shield spear spike spire stake tower tusk vault wall watch");
	private static final String[] GREEN = words("alder amber ash aspen autumn birch bright cedar clover dawn dew elder fern flower gentle green hazel ivy leaf lily linden maple mist moon moss petal rain rowan silver song spring star summer sun swift thistle true wild willow");
	private static final String[] SOFT = words("arch bough bower branch brook canopy cradle dale fall fern glade glen grove haven hollow leaf meadow mere path pool rest root shade song spring stream vale veil well whisper wood wreath");
	private static final String[] PEOPLE = {"brotherhood", "company", "council", "covenant", "fellowship", "gathering", "hall", "house", "league", "nation", "order", "realm", "union"};
	private static final String[] GANGS = {"band", "blades", "claws", "crows", "daggers", "dogs", "foxes", "knives", "rats", "shadows", "teeth", "wolves"};

	private static final int LONGEST_WORLD = 22;

	private final Random dice;
	private final Map<Integer, Speech> speeches = new HashMap<>();
	private final Set<String> used = new HashSet<>();

	Tongue(long seed) { dice = new Random(seed); }

	private static Mouth mouth(String starts, String vowels, String ends) { return new Mouth(starts.split(" ", -1), vowels.split(" "), ends.split(" ")); }

	private static String[] words(String text) { return text.strip().split("\\s+"); }

	private String pick(String[] from) { return from[dice.nextInt(from.length)]; }

	private String pick(List<String> from) { return from.get(dice.nextInt(from.size())); }

	/** Gives a people its own way to speak. @param people any number that stands for it from now on */
	void learn(int people, String race) {
		Mouth mouth = MOUTHS.getOrDefault(race, MOUTHS.get("HUMAN"));
		speeches.put(people, new Speech(some(mouth.starts, 9), some(mouth.vowels, 4), some(mouth.ends, 6), 0.35 + 0.4 * dice.nextDouble()));
	}

	private List<String> some(String[] from, int count) {
		List<String> all = new ArrayList<>(new LinkedHashSet<>(List.of(from)));
		Collections.shuffle(all, dice);
		return List.copyOf(all.subList(0, Math.min(count, all.size())));
	}

	/** A word that means nothing to anybody else. */
	String word(int people, int syllables) {
		Speech speech = speeches.get(people);
		StringBuilder word = new StringBuilder();
		for (int i = 0; i < syllables; i++) {
			word.append(pick(speech.starts)).append(pick(speech.vowels));
			// Two hard endings in a row are more than anybody can say.
			if (i == syllables - 1 ? dice.nextDouble() < 0.3 + speech.closed : dice.nextDouble() < speech.closed * 0.35) word.append(pick(speech.ends));
		}
		return word.toString();
	}

	private String unique(java.util.function.Supplier<String> maker) {
		String name = maker.get();
		for (int i = 0; i < 60 && !used.add(name); i++) name = maker.get();
		used.add(name);
		return name;
	}

	/** What a people calls a place: two words in one, such as "stonebridge". Goblins and elves have a taste of their own. */
	String place(String race) {
		String[] firsts = race.equals("GOBLIN") ? GRIM : race.equals("ELF") ? GREEN : FIRST, seconds = race.equals("GOBLIN") ? HARD : race.equals("ELF") ? SOFT : SECOND;
		return unique(() -> {
			String first = pick(firsts), second = pick(seconds);
			while (first.equals(second) || first.charAt(first.length() - 1) == second.charAt(0)) second = pick(seconds);
			return first + second;
		});
	}

	String person(int people) { return unique(() -> word(people, dice.nextDouble() < 0.25 ? 1 : 2) + " " + pick(FIRST) + pick(SECOND)); }

	String god(int people) { return unique(() -> word(people, 2 + dice.nextInt(2))); }

	/** For what has no people: a name in nobody's language, and what it is called. */
	String beast() {
		Mouth mouth = MOUTHS.get("GOBLIN");
		return unique(() -> pick(mouth.starts) + pick(mouth.vowels) + pick(mouth.starts) + pick(mouth.vowels) + pick(mouth.ends)
			+ (dice.nextBoolean() ? " " + pick(DREAD) + pick(SECOND) : " the " + pick(DREAD) + " of " + pick(THINGS)));
	}

	String nation() { return unique(() -> dice.nextBoolean() ? "the " + pick(PEOPLE) + " of " + pick(THINGS) : "the " + pick(QUALITIES) + " " + pick(PEOPLE)); }

	/** Those who run one town. */
	String council() { return unique(() -> "the " + pick(QUALITIES) + " " + pick(THINGS)); }

	String gang() { return unique(() -> "the " + (dice.nextBoolean() ? pick(DREAD) : pick(QUALITIES)) + " " + pick(GANGS)); }

	String faith() { return unique(() -> "the " + (dice.nextBoolean() ? "order" : "temple") + " of " + pick(THINGS)); }

	String house() { return unique(() -> "the " + pick(QUALITIES) + " " + pick(SECOND)); }

	String war() { return unique(() -> "the " + (dice.nextBoolean() ? "war" : "conflict") + " of " + pick(THINGS)); }

	String battle() { return unique(() -> "the " + (dice.nextBoolean() ? "battle" : "assault") + " of " + pick(THINGS)); }

	String treasure() { return unique(() -> "the " + (dice.nextBoolean() ? pick(QUALITIES) + " " + pick(SECOND) : pick(SECOND) + " of " + pick(THINGS))); }

	String road() { return unique(() -> "The " + title(pick(QUALITIES)) + " " + (dice.nextBoolean() ? "Road" : "Way")); }

	String bridge() { return unique(() -> "The " + title(pick(FIRST)) + " Bridge"); }

	String holiday() { return unique(() -> "The " + title(pick(FIRST)) + " " + title(pick(new String[] {"Fair", "Feast", "Festival", "Celebration", "Gathering"}))); }

	/** In nobody's language, because nobody is left who spoke it. */
	String oldWorld() {
		Mouth mouth = MOUTHS.get("DWARF");
		StringBuilder name = new StringBuilder();
		int first = 1 + dice.nextInt(2);
		for (int i = 0; i < 4; i++) name.append(i == first ? " " : "").append(pick(mouth.starts)).append(pick(mouth.vowels)).append(i == 3 || i == first - 1 && dice.nextBoolean() ? pick(new String[] {"d", "k", "l", "m", "n", "r", "th"}) : "");
		return name.toString();
	}

	String river() { return unique(() -> "The " + title(pick(FIRST)) + " " + title(pick(new String[] {"Brook", "Current", "River", "Run", "Stream", "Water"}))); }

	String peak() { return unique(() -> "The " + title(pick(FIRST)) + " " + title(pick(new String[] {"Crag", "Crown", "Horn", "Mountain", "Peak", "Pillar", "Spire", "Tooth"}))); }

	String land(boolean large) { return unique(() -> (large ? "The Continent of " : "The Isle of ") + title(pick(THINGS))); }

	/** Short enough for one line above its map. */
	String world() {
		String name;
		do {
			String place = title(pick(new String[] {"Land", "Realm", "World", "Lands", "Realms", "Shores", "Domain"}));
			name = "The " + switch (dice.nextInt(4)) {
				case 0 -> title(pick(QUALITIES)) + " " + place;
				case 1 -> place + " of " + title(pick(THINGS));
				default -> place + " of " + title(pick(FIRST) + pick(SECOND));
			};
		} while (name.length() > LONGEST_WORLD);
		return name;
	}

	String age(String about) { return "Age of " + about; }

	String region(String kind, String side) {
		return unique(() -> "the " + (side.equals("evil") ? pick(DREAD) : side.equals("good") ? pick(new String[] {"blessed", "gentle", "joyful", "kind", "shining", "merry"}) : pick(FIRST)) + " " + pick(switch (kind) {
			case "Ocean" -> new String[] {"ocean", "sea", "waters", "deeps"};
			case "Lake" -> new String[] {"lake", "mere"};
			case "Mountains" -> new String[] {"mountains", "peaks", "teeth", "heights"};
			case "Glacier" -> new String[] {"glacier", "ice"};
			case "Tundra" -> new String[] {"tundra", "waste", "barrens"};
			case "Forest" -> new String[] {"forest", "wood", "wilds", "woodland"};
			case "Desert" -> new String[] {"desert", "sands", "dunes", "waste"};
			case "Wetland" -> new String[] {"marsh", "fen", "swamp", "mire"};
			case "Hills" -> new String[] {"hills", "downs", "scrub"};
			default -> new String[] {"plains", "fields", "prairie", "steppe"};
		}) + " of " + pick(THINGS));
	}

	/** A title in which a name that begins with "the" reads well: "The Fall of the Quiet Hall", and "The Quiet Hall in the Rain". */
	static String headline(String text) {
		String[] words = text.split(" ");
		for (int i = 0; i < words.length; i++) if (i == 0 || !Set.of("the", "of", "and", "a", "in", "to", "on", "for", "at").contains(words[i])) words[i] = title(words[i]);
		return String.join(" ", words);
	}

	static String title(String word) { return Character.toUpperCase(word.charAt(0)) + word.substring(1); }
}
