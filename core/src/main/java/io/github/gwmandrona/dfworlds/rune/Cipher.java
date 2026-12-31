package io.github.gwmandrona.dfworlds.rune;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * What a player has found out about the runes of their world, and what follows from it.
 *
 * <p>Knowledge comes from places where runes stand beside plain words. Those say what an inscription speaks of, but not which
 * rune is which, so it takes several of them. A player can also pencil in what they suspect and read an inscription aloud:
 * if every rune of it is right, all of them are certain.
 */
public final class Cipher {
	public enum Answer { RIGHT, WRONG, UNFINISHED }

	private static final int SENSES = Sense.values().length, NOTHING = 1 << SENSES, ALL = NOTHING - 1;
	private static final int[][] ORDERS = {{0, 1, 2}, {0, 2, 1}, {1, 0, 2}, {1, 2, 0}, {2, 0, 1}, {2, 1, 0}};
	private static final String PART = "\u001f";

	private final Script script;
	private final Set<Integer> seen = new TreeSet<>();
	private final Set<Sense> taught = EnumSet.noneOf(Sense.class), feuds = EnumSet.noneOf(Sense.class), tolls = EnumSet.noneOf(Sense.class);
	private final Set<Great> words = EnumSet.noneOf(Great.class);
	/** Signs that burst, so they are powers. */
	private final Set<Integer> powers = new TreeSet<>();
	private final Map<Integer, Sense> pencil = new TreeMap<>();
	private final List<Clue> clues = new ArrayList<>();
	private boolean direction;
	private int[] masks;

	public Cipher(Script script) { this.script = script; }

	// --- What can be known ---------------------------------------------------------------------------------------------

	private int[] masks() {
		if (masks == null) masks = deduce();
		return masks;
	}

	private static int bits(Sense.Kind kind) { return bits(Sense.of(kind)); }

	private static int bits(Iterable<Sense> senses) {
		int bits = 0;
		for (Sense sense : senses) bits |= 1 << sense.ordinal();
		return bits;
	}

	private int[] deduce() {
		int[] all = new int[Script.SIGNS];
		// Whatever somebody has written means something.
		for (int sign = 0; sign < all.length; sign++) all[sign] = seen.contains(sign) ? ALL : ALL | NOTHING;
		for (Sense sense : taught) all[script.sign(sense)] = 1 << sense.ordinal();
		for (int sign : powers) all[sign] &= bits(Sense.Kind.POWER);
		for (Clue clue : clues) {
			int named = bits(clue.named());
			for (int sign = 0; sign < all.length; sign++) {
				if (!clue.signs().contains(sign)) all[sign] &= ~named;
				else if (clue.isWhole()) all[sign] &= named;
			}
		}
		for (int[] before = null; !Arrays.equals(before, all); ) {
			before = all.clone();
			sortStaves(all);
			for (int sign = 0; sign < all.length; sign++) {
				if (Integer.bitCount(all[sign]) != 1 || all[sign] == NOTHING) continue;
				for (int other = 0; other < all.length; other++) if (other != sign) all[other] &= ~all[sign];
			}
			for (int s = 0; s < SENSES; s++) {
				int only = -1, count = 0;
				for (int sign = 0; sign < all.length; sign++) {
					if ((all[sign] & 1 << s) == 0) continue;
					only = sign;
					count++;
				}
				if (count == 1) all[only] = 1 << s;
			}
		}
		return all;
	}

	/** Every stave carries runes of one kind only, and no two carry the same. */
	private static void sortStaves(int[] all) {
		int[] allowed = new int[Script.STAVES];
		for (int[] order : ORDERS) {
			boolean fits = true;
			for (int sign = 0; sign < all.length && fits; sign++) fits = (all[sign] & (bits(Sense.Kind.values()[order[Script.staveOf(sign)]]) | NOTHING)) != 0;
			if (fits) for (int stave = 0; stave < allowed.length; stave++) allowed[stave] |= bits(Sense.Kind.values()[order[stave]]);
		}
		for (int sign = 0; sign < all.length; sign++) all[sign] &= allowed[Script.staveOf(sign)] | NOTHING;
	}

	/** What a rune can still mean, as far as anybody can tell from the notes. */
	public List<Sense> candidates(int sign) {
		int mask = masks()[sign];
		return Arrays.stream(Sense.values()).filter(s -> (mask & 1 << s.ordinal()) != 0).toList();
	}

	/** Null if it is not certain. */
	public Sense known(int sign) {
		List<Sense> left = candidates(sign);
		return left.size() == 1 && seen.contains(sign) ? left.getFirst() : null;
	}

	public boolean knows(Sense sense) { return known(script.sign(sense)) != null; }

	public boolean knowsAll(List<Integer> signs) { return signs.stream().allMatch(s -> known(s) != null); }

	public int count() { return (int) seen.stream().filter(s -> known(s) != null).count(); }

	public Set<Integer> seen() { return Set.copyOf(seen); }

	public List<Clue> clues() { return List.copyOf(clues); }

	public boolean knowsDirection() { return direction; }

	/** Powers of which the player knows what they hate. */
	public boolean knowsFeud(Sense power) { return feuds.contains(power); }

	public boolean knowsToll(Sense power) { return tolls.contains(power); }

	public Set<Great> words() { return words.isEmpty() ? Set.of() : EnumSet.copyOf(words); }

	public Sense pencilled(int sign) { return pencil.get(sign); }

	// --- What changes it -------------------------------------------------------------------------------------------------

	private void changed() { masks = null; }

	/** @return whether any of them is new */
	public boolean see(List<Integer> signs) {
		boolean any = seen.addAll(signs.stream().filter(s -> script.sense(s) != null).toList());
		if (any) changed();
		return any;
	}

	/** @return false if there is nothing new in it */
	public boolean add(Clue clue) {
		boolean any = see(clue.signs());
		for (Clue old : clues) {
			if (old.signs().equals(clue.signs()) && old.named().containsAll(clue.named())) return any;
		}
		clues.removeIf(old -> old.signs().equals(clue.signs()) && clue.named().containsAll(old.named()));
		clues.add(clue);
		changed();
		return true;
	}

	/** @return false if they know it */
	public boolean teach(Sense sense) {
		boolean any = see(List.of(script.sign(sense)));
		if (known(script.sign(sense)) != null) return any;
		taught.add(sense);
		changed();
		return true;
	}

	public boolean teachDirection() {
		boolean isNew = !direction;
		direction = true;
		return isNew;
	}

	/** Two hate each other, so whoever knows it of one knows it of the other. */
	public boolean teachFeud(Sense power) {
		boolean isNew = feuds.add(power);
		return feuds.add(script.foe(power)) || isNew;
	}

	/** Null rubs it out. */
	public void pencil(int sign, Sense sense) {
		if (!seen.contains(sign)) return;
		if (sense == null) pencil.remove(sign);
		else pencil.put(sign, sense);
	}

	/** The player has watched an inscription at work: what comes, when, and what it costs. That tells what all of it means together. @return whether they learned anything */
	public boolean watch(String title, List<Integer> signs) {
		Reading reading = Reading.of(script, signs);
		if (reading.isSilent()) return false;
		if (reading.bursts()) {
			boolean any = teachFeud(reading.quarrel().getFirst());
			for (Sense power : reading.quarrel()) any |= powers.add(script.sign(power));
			changed();
			return any;
		}
		List<Sense> senses = signs.stream().map(script::sense).toList();
		// A moment with no power beside it does nothing, so nobody can tell that it is one.
		boolean any = see(signs);
		if (!knowsAll(signs)) any |= add(new Clue(title, signs, senses.stream().filter(s -> s.kind() != Sense.Kind.MOMENT || reading.phrases().stream().anyMatch(p -> p.moment() == s)).distinct().sorted().toList(), ""));
		for (Reading.Phrase phrase : reading.phrases()) {
			if (phrase.word().isPresent()) any |= words.add(phrase.word().get());
			if (!phrase.out().isEmpty() || !phrase.in().isEmpty()) any |= teachDirection();
		}
		if (!reading.offered()) any |= tolls.add(senses.stream().filter(s -> s.kind() == Sense.Kind.POWER).findFirst().orElseThrow());
		return any;
	}

	/** Reads an inscription with what is known and pencilled in. */
	public Answer readAloud(List<Integer> signs) {
		boolean right = true;
		for (int sign : signs) {
			Sense guess = known(sign) != null ? known(sign) : pencil.get(sign);
			if (guess == null) return Answer.UNFINISHED;
			right &= guess == script.sense(sign);
		}
		if (right) signs.forEach(sign -> teach(script.sense(sign)));
		return right ? Answer.RIGHT : Answer.WRONG;
	}

	// --- Saved -----------------------------------------------------------------------------------------------------------

	public List<String> write() {
		List<String> lines = new ArrayList<>();
		seen.forEach(s -> lines.add("seen" + PART + s));
		taught.forEach(s -> lines.add("taught" + PART + s));
		powers.forEach(s -> lines.add("power" + PART + s));
		feuds.forEach(s -> lines.add("feud" + PART + s));
		tolls.forEach(s -> lines.add("toll" + PART + s));
		words.forEach(s -> lines.add("word" + PART + s));
		pencil.forEach((sign, sense) -> lines.add("pencil" + PART + sign + PART + sense));
		if (direction) lines.add("direction");
		for (Clue clue : clues) {
			lines.add(String.join(PART, "clue", clue.title(), String.join(",", clue.signs().stream().map(String::valueOf).toList()), String.join(",", clue.named().stream().map(Sense::name).toList()), clue.words()));
		}
		return lines;
	}

	public static Cipher read(Script script, List<String> lines) {
		Cipher cipher = new Cipher(script);
		for (String line : lines) {
			String[] parts = line.split(PART, -1);
			switch (parts[0]) {
				case "seen" -> cipher.seen.add(Integer.parseInt(parts[1]));
				case "taught" -> cipher.taught.add(Sense.valueOf(parts[1]));
				case "power" -> cipher.powers.add(Integer.parseInt(parts[1]));
				case "feud" -> cipher.feuds.add(Sense.valueOf(parts[1]));
				case "toll" -> cipher.tolls.add(Sense.valueOf(parts[1]));
				case "word" -> cipher.words.add(Great.valueOf(parts[1]));
				case "pencil" -> cipher.pencil.put(Integer.parseInt(parts[1]), Sense.valueOf(parts[2]));
				case "direction" -> cipher.direction = true;
				case "clue" -> cipher.clues.add(new Clue(parts[1], numbers(parts[2]), parts[3].isEmpty() ? List.of() : Arrays.stream(parts[3].split(",")).map(Sense::valueOf).toList(), parts[4]));
				default -> { }
			}
		}
		return cipher;
	}

	private static List<Integer> numbers(String text) { return text.isEmpty() ? List.of() : Arrays.stream(text.split(",")).map(Integer::valueOf).toList(); }

	/** Runes that are certain now but were not then. */
	public Set<Integer> newSince(Cipher before) {
		Set<Integer> all = new LinkedHashSet<>();
		for (int sign : seen) if (known(sign) != null && before.known(sign) == null) all.add(sign);
		return all;
	}
}
