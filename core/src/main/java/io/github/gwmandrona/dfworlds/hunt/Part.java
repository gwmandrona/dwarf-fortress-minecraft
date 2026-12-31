package io.github.gwmandrona.dfworlds.hunt;

import java.util.Locale;

/**
 * What a hunter cuts out of a beast. Each is an item of its own, {@code dfworlds:} and the name in small letters, and all of
 * them have the item tag {@code dfworlds:beast_parts}. Saved by name, so never rename one.
 */
public enum Part {
	SINEW("Sinew", Gear.BOW, 0.10, "Arrows hurt %d%% more."),
	FANG("Great Fang", Gear.WEAPON, 0.20, "%d%% more damage to whatever has lost half of its health."),
	CLAW("Hooked Claw", Gear.WEAPON, 0.20, "Blows at an opening do %d%% more damage."),
	HORN("Beast Horn", Gear.WEAPON, 0.20, "%d%% more damage while you run."),
	VENOM_SAC("Venom Sac", Gear.WEAPON, 0.25, "One blow in four poisons."),
	GREAT_BONE("Great Bone", Gear.WEAPON, 0.15, "%d%% more damage to beasts larger than you."),
	THICK_HIDE("Thick Hide", Gear.ARMOR, 0.05, "Blows and bites hurt %d%% less."),
	CHITIN("Chitin Plate", Gear.ARMOR, 0.08, "Arrows and other missiles hurt %d%% less."),
	WYRM_SCALE("Wyrm Scale", Gear.ARMOR, 0.10, "Fire and explosions hurt %d%% less."),
	GRAVE_WAX("Grave Wax", Gear.ARMOR, 0.08, "The dead hurt you %d%% less."),
	GREAT_FEATHER("Great Feather", Gear.ARMOR, 0.15, "Falls hurt %d%% less."),
	SHADOW_WISP("Shadow Wisp", Gear.ARMOR, 0.08, "Enemies notice you from %d%% less far."),
	PALE_EYE("Pale Eye", Gear.ARMOR, 0.08, "In the dark, everything hurts you %d%% less."),
	GREAT_HEART("Great Heart", Gear.ARMOR, 4, "Two more hearts."),
	/** The rest is for bait and for the alembic. */
	MUSK("Musk Gland", Gear.NONE, 0, ""),
	MARROW("Black Marrow", Gear.NONE, 0, ""),
	EMBER_GLAND("Ember Gland", Gear.NONE, 0, ""),
	SLIME_CORE("Slime Core", Gear.NONE, 0, "");

	/** What it can be fastened to. */
	public enum Gear { WEAPON, BOW, ARMOR, NONE }

	private final String title;
	private final Gear gear;
	private final double power;
	private final String effect;

	Part(String title, Gear gear, double power, String effect) {
		this.title = title;
		this.gear = gear;
		this.power = power;
		this.effect = effect;
	}

	public String id() { return name().toLowerCase(Locale.ROOT); }
	public String title() { return title; }
	public Gear gear() { return gear; }
	/** How much it does on one piece of gear, usually a share. */
	public double power() { return power; }
	/** What it does on a piece of gear, in a sentence. Empty for those that go on none. */
	public String effect() { return effect.contains("%") ? effect.formatted(Math.round(power * 100)) : effect; }

	/** Null if there is none of that name. */
	public static Part of(String id) {
		for (Part each : values()) if (each.id().equals(id)) return each;
		return null;
	}
}
