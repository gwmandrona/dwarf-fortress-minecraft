package io.github.gwmandrona.dfworlds.blight;

import java.util.ArrayList;
import java.util.List;

/**
 * What is wrong with one evil land. In Dwarf Fortress each has effects of its own, and so has each here.
 *
 * @param region   id of the region in the export
 * @param rain     null if it only knows ordinary rain
 * @param cloud    null if nothing creeps over it
 * @param restless true if the dead get up there
 * @param word     what people call a creature that a cloud has turned: "husk" or "thrall"
 */
public record Blight(int region, Fall rain, Fall cloud, boolean restless, String word) {
	/** What the land can do to those who are in it. */
	public enum Kind { RAIN, CLOUD, RISING }

	public List<Kind> kinds() {
		List<Kind> kinds = new ArrayList<>();
		if (rain != null) kinds.add(Kind.RAIN);
		if (cloud != null) kinds.add(Kind.CLOUD);
		if (restless) kinds.add(Kind.RISING);
		return List.copyOf(kinds);
	}

	/** The rain or the cloud, or null for the dead. */
	public Fall fall(Kind kind) { return kind == Kind.RAIN ? rain : kind == Kind.CLOUD ? cloud : null; }

	/** The land around a necromancer's tower, where the dead never rest. */
	public Blight withRestlessDead() { return restless ? this : new Blight(region, rain, cloud, true, word); }

	/** The land around an open way to the underworld, where hot ash drifts about. */
	public Blight withCinders() { return new Blight(region, rain, new Fall("choking cinders", 0x6E3B2A, Harm.BLISTERS), restless, word); }

	/** All of it in a few words, for a small line on the screen. */
	public String brief() {
		List<String> parts = new ArrayList<>();
		if (rain != null) parts.add("rain of " + rain.name());
		if (cloud != null) parts.add(cloud.name());
		if (restless) parts.add("restless dead");
		String all = String.join(", ", parts);
		return Character.toUpperCase(all.charAt(0)) + all.substring(1);
	}

	/** A sentence for each thing that is wrong, for someone who has seen it. */
	public List<String> describe() {
		List<String> lines = new ArrayList<>();
		if (rain != null) lines.add("It rains " + rain.name() + ", which " + rain.harm().words() + ".");
		if (cloud != null) lines.add("The " + cloud.name() + " " + cloud.harm().words() + ".");
		if (restless) lines.add("The dead do not stay down.");
		return lines;
	}

	/** What helps against it. */
	public String advice() {
		List<String> lines = new ArrayList<>();
		if (rain != null && cloud != null) lines.add("Get under a roof before it comes.");
		else if (rain != null) lines.add("Any roof or tree keeps the rain off.");
		else if (cloud != null) lines.add("Clouds are slow. Walk around them, or get under a roof.");
		if (rain != null || cloud != null) lines.add("A waxed hood and armor keep most of it off your skin, and water washes it away.");
		if (restless) lines.add("Burn what you kill there, or put it under the ground with a shovel.");
		return String.join(" ", lines);
	}
}
