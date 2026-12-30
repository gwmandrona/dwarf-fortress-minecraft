package io.github.gwmandrona.dfworlds.smithing;

import java.util.Locale;

/**
 * Something that a weapon or a piece of armor does besides cutting and covering. Metals give traits, and so do makers and
 * deeds. Saved by name, so never rename one. New ones go to the end, or the metals of every world change.
 */
public enum Trait {
	KEEN("Keen", "Cuts through %s%% of armor", "Whoever strikes you is cut for %s", 25, 40, 55, 0.5, 1, 1.5),
	NIMBLE("Nimble", "Strikes %s%% faster", "You walk %s%% faster", 10, 18, 25, 2, 3.5, 5),
	HEAVY("Heavy", "%s more damage and a hard push, but slower", "%s%% less knocked about", 1, 2, 3, 8, 15, 20),
	THIRSTY("Thirsty", "Heals you by %s%% of the damage", "Every kill heals you by %s", 6, 11, 15, 0.5, 1, 1.5),
	SEARING("Searing", "Sets fire for %s seconds", "%s%% less harm from fire and blasts", 2, 4, 6, 7, 13, 18),
	WINTRY("Wintry", "Slows for %s seconds", "Slows whoever strikes you for %s seconds", 2, 3, 4, 1, 1.5, 2),
	HALLOWED("Hallowed", "%s more damage to the dead and to things of the night", "%s%% less harm from the dead and from things of the night", 2, 4, 5.5, 4, 7, 9),
	BEASTBANE("Beastbane", "%s more damage to beasts and monsters", "%s%% less harm from beasts and monsters", 2, 4, 5.5, 4, 7, 9),
	WARLIKE("Warlike", "%s more damage to those who bear arms", "%s%% less harm from those who bear arms", 1.5, 3, 4, 3, 5, 7),
	STORMY("Stormy", "A spark leaps to another enemy at %s%% of hits", "Strikes back with a spark at %s%% of blows", 20, 35, 50, 5, 9, 12),
	LIVING("Living", "Mends itself every %s seconds", "Mends itself every %s seconds", 20, 10, 6, 20, 10, 6),
	WISE("Wise", "Kills teach you %s%% more", "Kills teach you %s%% more", 30, 60, 90, 8, 15, 20),
	QUIET("Quiet", "%s more damage to whoever has not noticed you", "Enemies notice you from %s%% less far", 3, 5, 7, 4, 7, 9);

	/** The highest level there is, whatever it comes from. */
	public static final int MOST = 3;

	private final String title;
	private final String weapon;
	private final String armor;
	private final double[] numbers;

	/** @param numbers three levels for a weapon, then three for each piece of armor */
	Trait(String title, String weapon, String armor, double... numbers) {
		this.title = title;
		this.weapon = weapon;
		this.armor = armor;
		this.numbers = numbers;
	}

	public String title() {
		return title;
	}

	/** How much of it a weapon has at this level, in the unit that its description names. 0 at level 0. */
	public double onWeapon(int level) {
		return level <= 0 ? 0 : numbers[Math.min(level, MOST) - 1];
	}

	/** The same for one piece of armor. */
	public double onArmor(int level) {
		return level <= 0 ? 0 : numbers[MOST + Math.min(level, MOST) - 1];
	}

	/** Such as "Keen II". */
	public String title(int level) {
		return title + switch (Math.min(level, MOST)) {
			case 2 -> " II";
			case 3 -> " III";
			default -> "";
		};
	}

	/** Such as "Cuts through 40% of armor". */
	public String words(boolean isArmor, int level) {
		double number = isArmor ? onArmor(level) : onWeapon(level);
		return (isArmor ? armor : weapon).formatted(number == Math.rint(number) ? Long.toString((long) number) : String.format(Locale.ROOT, "%.1f", number));
	}

	/** Null for a name that this version does not know. */
	public static Trait of(String name) {
		for (Trait trait : values()) {
			if (trait.name().equals(name)) {
				return trait;
			}
		}
		return null;
	}
}
