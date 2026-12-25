package io.github.gwmandrona.dfworlds.beast;

import java.util.*;

/**
 * What a beast looks most like.
 *
 * @param name   such as "salamander"
 * @param flies  true if one like it has wings by nature
 * @param extra  what else it has by nature, or an empty text: "shell", "spines", "trunk", "horn", "neck" or "legs"
 */
public record Animal(String name, Shape shape, Cover cover, boolean flies, String extra) {
	private static final Map<String, Animal> ALL = new LinkedHashMap<>();

	static {
		add(Shape.HUMANOID, Cover.SKIN, false, "", "humanoid");
		add(Shape.HUMANOID, Cover.HAIR, false, "", "ape", "gorilla", "monkey", "gibbon");
		add(Shape.QUADRUPED, Cover.SKIN, false, "", "quadruped", "hippopotamus");
		add(Shape.QUADRUPED, Cover.HAIR, false, "", "rat", "shrew", "mole", "hare", "warthog", "boar", "hyena", "wolf", "dog", "bear", "badger", "weasel", "cat", "lion",
			"jackal", "sloth", "aardvark", "tapir", "horse", "ox", "bison", "mouse", "fox", "opossum");
		add(Shape.QUADRUPED, Cover.HAIR, false, "horn", "ram", "goat", "elk", "moose", "antelope");
		add(Shape.QUADRUPED, Cover.SKIN, false, "horn", "rhinoceros");
		add(Shape.QUADRUPED, Cover.HAIR, false, "neck", "giraffe", "camel", "llama");
		add(Shape.QUADRUPED, Cover.SKIN, false, "trunk", "elephant");
		add(Shape.QUADRUPED, Cover.HAIR, false, "trunk", "mammoth");
		add(Shape.QUADRUPED, Cover.HAIR, false, "spines", "porcupine", "hedgehog");
		add(Shape.QUADRUPED, Cover.SKIN, false, "shell", "armadillo", "ankylosaurid");
		add(Shape.QUADRUPED, Cover.SCALES, false, "spines", "stegosaurid");
		add(Shape.QUADRUPED, Cover.SCALES, false, "horn", "ceratopsid");
		add(Shape.LIZARD, Cover.SKIN, false, "", "salamander", "newt", "olm", "axolotl");
		add(Shape.LIZARD, Cover.SCALES, false, "", "lizard", "gila monster", "iguana", "chameleon", "skink", "gecko", "crocodile", "alligator");
		add(Shape.LIZARD, Cover.SCALES, false, "spines", "dimetrodon");
		add(Shape.LIZARD, Cover.SCALES, false, "shell", "turtle", "tortoise");
		add(Shape.THEROPOD, Cover.SCALES, false, "", "theropod", "hadrosaurid", "iguanodontid");
		add(Shape.BIRD, Cover.FEATHERS, true, "", "raven", "crow", "vulture", "owl", "heron", "toucan", "grouse", "eagle", "stork", "parrot", "goose", "duck", "swan", "pigeon", "bird");
		add(Shape.BIRD, Cover.FEATHERS, false, "neck", "ostrich", "emu");
		add(Shape.BIRD, Cover.FEATHERS, false, "", "kiwi", "penguin");
		add(Shape.BIRD, Cover.HAIR, true, "", "bat");
		add(Shape.BIRD, Cover.SKIN, true, "", "pterosaur");
		add(Shape.SERPENT, Cover.SCALES, false, "", "serpent", "snake", "python", "cobra", "viper", "adder");
		add(Shape.SERPENT, Cover.SKIN, false, "", "eel", "caecilian");
		add(Shape.WORM, Cover.SKIN, false, "", "worm", "leech", "maggot", "caterpillar", "grub");
		add(Shape.WORM, Cover.CHITIN, false, "legs", "centipede", "millipede");
		add(Shape.SNAIL, Cover.SKIN, false, "shell", "snail");
		add(Shape.SNAIL, Cover.SKIN, false, "", "slug");
		add(Shape.FROG, Cover.SKIN, false, "", "toad", "frog");
		add(Shape.SPIDER, Cover.HAIR, false, "", "spider", "tarantula");
		add(Shape.SPIDER, Cover.CHITIN, false, "", "tick", "mite", "harvestman");
		add(Shape.INSECT, Cover.CHITIN, false, "", "beetle", "ant", "cricket", "grasshopper", "cockroach", "louse", "earwig", "weevil", "silverfish", "termite", "flea", "insect");
		add(Shape.INSECT, Cover.CHITIN, true, "", "fly", "dragonfly", "stonefly", "damselfly", "mayfly", "wasp", "hornet", "bee", "mosquito");
		add(Shape.INSECT, Cover.HAIR, true, "", "moth", "butterfly");
		add(Shape.SCORPION, Cover.CHITIN, false, "", "scorpion");
		add(Shape.CRAB, Cover.CHITIN, false, "", "crab", "lobster", "crayfish", "shrimp", "mantis");
		add(Shape.TENTACLED, Cover.SKIN, false, "", "octopus", "squid", "cuttlefish", "jellyfish", "anemone");
		add(Shape.TENTACLED, Cover.SKIN, false, "shell", "nautilus");
		add(Shape.BLOB, Cover.SKIN, false, "", "blob", "slime");
	}

	private static void add(Shape shape, Cover cover, boolean flies, String extra, String... names) {
		for (String name : names) ALL.put(name, new Animal(name, shape, cover, flies, extra));
	}

	/** In a fixed order, which decides on every beast: add new ones only at the end. */
	static List<Animal> all() { return List.copyOf(ALL.values()); }

	/** An animal nobody has told the mod about walks on four legs. */
	public static Animal of(String name) {
		Animal known = ALL.get(name);
		return known != null ? known : new Animal(name, Shape.QUADRUPED, Cover.HAIR, false, "");
	}

	/** The animal that a text speaks of, or null. The longest name wins, so that a dragonfly is no fly. */
	static Animal in(String text) {
		return ALL.values().stream().filter(a -> Reading.has(text, a.name)).max(Comparator.comparingInt(a -> a.name.length())).orElse(null);
	}
}
