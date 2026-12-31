package io.github.gwmandrona.dfworlds.rune;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * What an inscription says.
 *
 * <p>Prices can stand anywhere. Powers belong to the moments beside them: those on one side go out to others, those on the
 * other side come to the bearer. Two powers side by side either become a {@link Great great word}, or hate each other so
 * much that everything bursts, or share the work.
 *
 * @param phrases one for each moment that has any power beside it
 * @param prices  what the bearer pays. If the inscription names none, what its first power takes.
 * @param offered false if it names no price
 * @param quarrel two powers that cannot stand side by side, or empty
 */
public record Reading(List<Phrase> phrases, List<Sense> prices, boolean offered, List<Sense> quarrel) {
	public static final int LEAST = 2, MOST = 4;
	/** How much of itself a power has left when it shares the work with others: alone, with one, and with two. */
	private static final double[] SHARES = {1, 0.65, 0.5};
	private static final double SAME = 0.5, TWO_MOMENTS = 0.75, STRONGEST = 2.25;

	/** @param force 1 is the usual strength */
	public record Voice(Sense power, double force) {}

	/**
	 * What happens at one moment.
	 *
	 * @param out  to others
	 * @param in   to the bearer
	 * @param word instead of the two powers that make it
	 */
	public record Phrase(Sense moment, List<Voice> out, List<Voice> in, Optional<Great> word, double force) {}

	public Reading {
		phrases = List.copyOf(phrases);
		prices = List.copyOf(prices);
		quarrel = List.copyOf(quarrel);
	}

	/** True if the runes stay dark, because no power stands beside a moment. */
	public boolean isSilent() { return phrases.isEmpty() && quarrel.isEmpty(); }

	public boolean bursts() { return !quarrel.isEmpty(); }

	public static Reading of(Script script, List<Integer> signs) { return of(script, signs.stream().map(script::sense).toList(), script.outwardFirst()); }

	/** @param senses what each rune means. A null stands for one that means nothing. */
	static Reading of(Script script, List<Sense> senses, boolean outwardFirst) { return of(senses, outwardFirst, script::foe, script::toll); }

	/**
	 * For somebody who does not know the whole script.
	 *
	 * @param foe  what a power hates, or null if they do not know it
	 * @param toll what a power takes if no price is named
	 */
	public static Reading of(List<Sense> senses, boolean outwardFirst, UnaryOperator<Sense> foe, UnaryOperator<Sense> toll) {
		List<Sense> spoken = new ArrayList<>(), prices = new ArrayList<>();
		for (Sense sense : senses) {
			if (sense == null) continue;
			if (sense.kind() != Sense.Kind.PRICE) spoken.add(sense);
			else if (!prices.contains(sense)) prices.add(sense);
		}
		for (int i = 1; i < spoken.size(); i++) {
			Sense a = spoken.get(i - 1), b = spoken.get(i);
			if (a.kind() == Sense.Kind.POWER && foe.apply(a) == b) return new Reading(List.of(), prices, !prices.isEmpty(), List.of(a, b));
		}
		double force = Math.min(STRONGEST, prices.stream().mapToDouble(Sense::weight).reduce(1, (a, b) -> a * b));
		long moments = spoken.stream().filter(s -> s.kind() == Sense.Kind.MOMENT).count();
		if (moments > 1) force *= TWO_MOMENTS;
		List<Phrase> phrases = new ArrayList<>();
		for (int i = 0; i < spoken.size(); i++) {
			if (spoken.get(i).kind() != Sense.Kind.MOMENT) continue;
			List<Sense> before = new ArrayList<>(), after = new ArrayList<>();
			for (int k = i - 1; k >= 0 && spoken.get(k).kind() == Sense.Kind.POWER; k--) before.addFirst(spoken.get(k));
			for (int k = i + 1; k < spoken.size() && spoken.get(k).kind() == Sense.Kind.POWER; k++) after.add(spoken.get(k));
			if (before.isEmpty() && after.isEmpty()) continue;
			phrases.add(phrase(spoken.get(i), outwardFirst ? before : after, outwardFirst ? after : before, force * spoken.get(i).weight()));
		}
		if (prices.isEmpty() && !phrases.isEmpty()) prices.add(toll.apply(spoken.stream().filter(s -> s.kind() == Sense.Kind.POWER).findFirst().orElseThrow()));
		return new Reading(phrases, prices, !senses.stream().filter(s -> s != null && s.kind() == Sense.Kind.PRICE).toList().isEmpty(), List.of());
	}

	private static Phrase phrase(Sense moment, List<Sense> out, List<Sense> in, double force) {
		List<Sense> restOut = new ArrayList<>(out), restIn = new ArrayList<>(in);
		Great word = join(restOut);
		if (word == null) word = join(restIn);
		int voices = (int) (restOut.stream().distinct().count() + restIn.stream().distinct().count()) + (word == null ? 0 : 1);
		double share = force * SHARES[Math.clamp(voices - 1, 0, SHARES.length - 1)];
		return new Phrase(moment, voices(restOut, share), voices(restIn, share), Optional.ofNullable(word), share);
	}

	/** Takes out the first two that make a great word. */
	private static Great join(List<Sense> powers) {
		for (int i = 1; i < powers.size(); i++) {
			Great word = Great.of(powers.get(i - 1), powers.get(i));
			if (word == null) continue;
			powers.remove(i);
			powers.remove(i - 1);
			return word;
		}
		return null;
	}

	/** The same power twice is stronger, but not twice as strong. */
	private static List<Voice> voices(List<Sense> powers, double share) {
		return powers.stream().distinct().map(p -> new Voice(p, share * (1 + SAME * (powers.stream().filter(o -> o == p).count() - 1)))).toList();
	}

	/** Seconds until this moment is heard again. */
	public int rest(Phrase phrase) { return phrase.moment().rest() * (prices.contains(Sense.PATIENCE) ? 3 : 1); }

	/** All that somebody can tell who sees it work. */
	public List<String> describe() {
		if (bursts()) return List.of(quarrel.getFirst().title() + " and " + quarrel.getLast().word() + " hate each other. They will burst.");
		if (isSilent()) return List.of("These runes stay dark. They need a power beside a moment.");
		List<String> lines = new ArrayList<>();
		for (Phrase phrase : phrases) {
			List<String> parts = new ArrayList<>();
			phrase.word().ifPresent(word -> parts.add(word.words()));
			phrase.out().forEach(voice -> parts.add(outward(voice.power())));
			phrase.in().forEach(voice -> parts.add(inward(voice.power())));
			lines.add(when(phrase.moment()) + ", " + join(parts, " and ") + ".");
		}
		lines.add((offered ? "Price: " : "No price is named, so it takes ") + join(prices.stream().map(Sense::word).toList(), " and ") + ".");
		return lines;
	}

	private static String join(List<String> parts, String with) { return String.join(with, parts); }

	/** Such as "When you hit somebody". */
	public static String when(Sense moment) {
		return switch (moment) {
			case STRIKE -> "When you hit somebody";
			case WOUND -> "When you are hurt";
			case SLAYING -> "When you kill";
			case PERIL -> "When you are close to death";
			case STILLNESS -> "When you crouch and keep still";
			default -> "When you land from a fall";
		};
	}

	private static String outward(Sense power) {
		return switch (power) {
			case FIRE -> "foes burn";
			case FROST -> "foes freeze";
			case STORM -> "lightning leaps among your foes";
			case STONE -> "foes stagger";
			case WIND -> "foes are hurled away";
			case LIFE -> "you drain your foes";
			case SHADOW -> "foes go blind";
			default -> "foes are dragged to you";
		};
	}

	private static String inward(Sense power) {
		return switch (power) {
			case FIRE -> "fire clothes you";
			case FROST -> "ice shields you";
			case STORM -> "you are quick";
			case STONE -> "you are hard as stone";
			case WIND -> "the wind lifts you";
			case LIFE -> "you heal";
			case SHADOW -> "you vanish";
			default -> "you are taken a few steps away";
		};
	}
}
