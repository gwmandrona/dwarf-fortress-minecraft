package io.github.gwmandrona.dfworlds.hunt;

import io.github.gwmandrona.dfworlds.beast.Attack;
import io.github.gwmandrona.dfworlds.beast.Form;
import io.github.gwmandrona.dfworlds.beast.Stuff;
import io.github.gwmandrona.dfworlds.beast.Telling;
import io.github.gwmandrona.dfworlds.trade.Worth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.random.RandomGenerator;

/**
 * One kind of beast, as hunters tell them apart. {@code dfworlds/beasts.txt} lists those that every world has. The others
 * are made up for each world, and so is what helps against them.
 *
 * @param openings what could be its weak moment, see {@link Weaknesses}
 * @param diet     which bait it comes to
 * @param common   what every body of it holds, with how likely each is
 * @param finest   what takes luck or skill to get out in one piece, or null
 * @param sketch   for those that not every world has, all that it takes to make this again. See {@link #fromSketch}.
 */
public record Species(String id, String title, String many, Clan clan, List<String> bodies, Hide hide, List<Opening> openings, Diet diet, Map<Part, Integer> common, Part finest, String home, String habits, String sketch) {
	public enum Diet { MEAT, GREEN, NOTHING }

	private static final Map<String, Species> BY_ID = new LinkedHashMap<>(), BY_BODY = new HashMap<>();
	/** In the order of the file. */
	public static final List<Species> ALL = read();

	private static List<Species> read() {
		for (String line : Worth.lines("beasts.txt")) {
			String[] p = Arrays.stream(line.split("\\|")).map(String::strip).toArray(String[]::new);
			if (p.length != 11) throw new IllegalStateException("Not a beast: " + line);
			Map<Part, Integer> common = new LinkedHashMap<>();
			Part finest = null;
			for (String part : p[8].split(", *")) {
				String[] both = part.split("\\*");
				Part found = Part.valueOf(both[0].replace("!", "").toUpperCase(Locale.ROOT));
				if (part.startsWith("!")) finest = found;
				else common.put(found, both.length > 1 ? Integer.parseInt(both[1]) : 1);
			}
			Species made = new Species(p[0], p[1], p[2], Clan.valueOf(p[3]), List.of(p[4].split(", *")), Hide.valueOf(p[5]), Arrays.stream(p[6].split(", *")).map(Opening::valueOf).toList(),
				Diet.valueOf(p[7].toUpperCase(Locale.ROOT)), common, finest, p[9], p[10], "");
			if (BY_ID.put(made.id, made) != null) throw new IllegalStateException(made.id + " is there twice");
			for (String body : made.bodies) if (BY_BODY.put(body, made) != null) throw new IllegalStateException(body + " is there twice");
		}
		return List.copyOf(BY_ID.values());
	}

	/** One that every world has, or null. */
	public static Species of(String id) { return BY_ID.get(id); }

	/** @param body the id of one of Minecraft's creatures, "cavern" and the name of a cavern beast, or "breed" and that of a legendary monster. Null for all others. */
	public static Species ofBody(String body) { return BY_BODY.get(body); }

	/** A beast of which there is only one. @param figure who it is in history, or what else tells it apart */
	public static Species lone(String figure, String name, Form form) {
		return new Species("lone:" + figure, name, name, Clan.LONE, List.of(), form.stuff() == Stuff.FLESH ? hideOf(form) : Hide.HARD, openings(form), Diet.NOTHING, parts(form), Part.GREAT_HEART,
			"a lair, the caverns or worse places", Telling.describe(form), sketch("LONE", figure, name, name, form));
	}

	/** Something that comes out at night, of which there are several in one world. @param race its id in the export */
	public static Species ofNight(String race, String name, String many, Form form, boolean troll) {
		Map<Part, Integer> parts = parts(form);
		if (troll) parts.put(Part.SHADOW_WISP, 2);
		return new Species("race:" + race.toLowerCase(Locale.ROOT), name, many, Clan.NIGHT, List.of(), hideOf(form), openings(form), Diet.NOTHING, parts, troll ? Part.PALE_EYE : Part.MUSK,
			troll ? "a lair, alone or with somebody it carried off" : "around the tower of whoever made it", Telling.describe(form), sketch(troll ? "TROLL" : "MADE", race, name, many, form));
	}

	/** Somebody who turns into a beast. */
	public static Species were(String kind) {
		return new Species("were:" + kind, kind, kind.endsWith("wolf") ? "werewolves" : kind + "s", Clan.NIGHT, List.of(), Hide.FUR, List.of(Opening.RECOVERING, Opening.BACK, Opening.HEAD), Diet.MEAT,
			new LinkedHashMap<>(Map.of(Part.FANG, 1, Part.SINEW, 1)), Part.PALE_EYE, "among people, until the moon is full", "By day it is somebody like you. Whoever survives its bite turns into the same.", "WERE|" + kind);
	}

	private static String sketch(String sort, String key, String name, String many, Form form) {
		return String.join("|", sort, clean(key), clean(name), clean(many), form.write());
	}

	private static String clean(String words) { return words.replace('|', ' '); }

	/** The one that has this {@link #sketch}, or null if this version cannot read it. */
	public static Species fromSketch(String sketch) {
		String[] p = sketch.split("\\|", -1);
		if (p[0].equals("WERE") && p.length == 2) return were(p[1]);
		Form form = p.length == 5 ? Form.read(p[4]) : null;
		return form == null ? null : p[0].equals("LONE") ? lone(p[1], p[2], form) : ofNight(p[1], p[2], p[3], form, p[0].equals("TROLL"));
	}

	private static Hide hideOf(Form form) {
		return switch (form.stuff()) {
			case FLESH -> form.back() == Form.Back.SHELL ? Hide.SHELL : switch (form.cover()) {
				case SCALES -> Hide.SCALE;
				case HAIR, FEATHERS -> Hide.FUR;
				case CHITIN -> Hide.SHELL;
				default -> Hide.SOFT;
			};
			case STEAM -> Hide.SHADE;
			default -> Hide.HARD;
		};
	}

	private static List<Opening> openings(Form form) {
		List<Opening> all = new ArrayList<>(List.of(Opening.BACK, Opening.RECOVERING, Opening.ABOVE));
		if (form.eyes() > 0) all.addAll(List.of(Opening.HEAD, Opening.LIGHT));
		if (form.flies()) all.remove(Opening.ABOVE);
		Stuff stuff = form.stuff();
		if (stuff != Stuff.WATER && stuff != Stuff.ICE && stuff != Stuff.FLAME && stuff != Stuff.CORAL) all.add(Opening.WET);
		return all;
	}

	private static Map<Part, Integer> parts(Form form) {
		Map<Part, Integer> parts = new LinkedHashMap<>();
		if (form.stuff() == Stuff.FLESH) {
			switch (form.cover()) {
				case SCALES -> parts.put(Part.WYRM_SCALE, 2);
				case FEATHERS -> parts.put(Part.GREAT_FEATHER, 2);
				case CHITIN -> parts.put(Part.CHITIN, 2);
				default -> parts.put(Part.THICK_HIDE, 2);
			}
			parts.put(Part.SINEW, 1);
		} else {
			parts.put(form.stuff().isLoose() ? form.stuff() == Stuff.STEAM ? Part.SHADOW_WISP : Part.SLIME_CORE : Part.GREAT_BONE, 2);
		}
		if (form.back() == Form.Back.SHELL) parts.put(Part.CHITIN, 2);
		if (form.horns() > 0) parts.put(Part.HORN, 1);
		if (form.wings() == Form.Wings.FEATHERED) parts.put(Part.GREAT_FEATHER, 2);
		if (form.attack() == Attack.FIRE || form.stuff() == Stuff.FLAME) parts.put(Part.EMBER_GLAND, 2);
		if (form.attack().isPoisonous()) parts.put(Part.VENOM_SAC, 2);
		if (form.attack() == Attack.BLOOD || form.mouth() == Form.Mouth.TUSKS) parts.put(Part.FANG, 1);
		return parts;
	}

	/** Every part that it has, the finest last. */
	public List<Part> parts() {
		List<Part> all = new ArrayList<>(common.keySet());
		if (finest != null && !all.contains(finest)) all.add(finest);
		return all;
	}

	/** One of its usual parts. Null for one that has only its finest. */
	public Part pick(RandomGenerator random) {
		if (common.isEmpty()) return null;
		int roll = random.nextInt(common.values().stream().mapToInt(Integer::intValue).sum());
		for (Map.Entry<Part, Integer> each : common.entrySet()) if ((roll -= each.getValue()) < 0) return each.getKey();
		throw new IllegalStateException();
	}

	/** What is made of stone or bronze breaks in its own way, and what is natural fears no metal. */
	public boolean dreadsMetal() { return clan.dreadsMetal() && hide != Hide.HARD; }

	/** What decides on the metal: its clan, or only itself for those that share nothing with others. */
	public String kin() { return clan == Clan.LONE || id.startsWith("were:") ? id : clan.name(); }

	/** Everything there is to know about it. */
	public List<Fact> facts() {
		return Arrays.stream(Fact.values()).filter(f -> f != Fact.BANE || dreadsMetal()).toList();
	}
}
