package io.github.gwmandrona.dfworlds.fighting;

import static io.github.gwmandrona.dfworlds.fighting.Weapon.AXE;
import static io.github.gwmandrona.dfworlds.fighting.Weapon.BOW;
import static io.github.gwmandrona.dfworlds.fighting.Weapon.CROSSBOW;
import static io.github.gwmandrona.dfworlds.fighting.Weapon.DAGGER;
import static io.github.gwmandrona.dfworlds.fighting.Weapon.FISTS;
import static io.github.gwmandrona.dfworlds.fighting.Weapon.FLAIL;
import static io.github.gwmandrona.dfworlds.fighting.Weapon.GREATSWORD;
import static io.github.gwmandrona.dfworlds.fighting.Weapon.HALBERD;
import static io.github.gwmandrona.dfworlds.fighting.Weapon.HAMMER;
import static io.github.gwmandrona.dfworlds.fighting.Weapon.MACE;
import static io.github.gwmandrona.dfworlds.fighting.Weapon.SHIELD;
import static io.github.gwmandrona.dfworlds.fighting.Weapon.SPEAR;
import static io.github.gwmandrona.dfworlds.fighting.Weapon.SWORD;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Something special that a trained fighter can do. Saved by name, so never rename one. The order decides which moves the
 * styles of a world get, so new ones belong at the end. What each one does is in {@code Techniques}, and its picture in
 * tools/make_moves.py.
 */
public enum Move {
	LUNGE("Lunge", 1, 1.4, Sign.RUSH, "Dash 4 blocks ahead and run the first enemy through.", SWORD, DAGGER, SPEAR, GREATSWORD),
	RIPOSTE("Riposte", 1, 1.6, Sign.GUARD, "Wait for a moment. If somebody strikes you, the blow does nothing and yours lands.", SWORD, DAGGER, GREATSWORD),
	HAMSTRING("Hamstring", 1, 0.8, null, "A low cut. For 5 seconds they can hardly walk.", SWORD, DAGGER, AXE, HALBERD),
	WHIRL("Whirl", 1, 1, Sign.WIDE, "Turn once around yourself and strike everyone in reach.", AXE, GREATSWORD, HALBERD, FLAIL, SWORD),
	CLEAVE("Cleave", 2, 2.2, Sign.HEAVY, "Raise it over your head for half a second. No shield holds what comes down.", AXE, GREATSWORD, HALBERD),
	DISARM("Disarm", 1, 0.6, null, "Twist their weapon aside. For 6 seconds they strike with half their strength, and use no moves.", SWORD, FLAIL, FISTS, SPEAR),
	STEP("Side step", 1, 0, null, "A quick step the way you walk, or back if you stand. Nothing hits you on the way.", SWORD, DAGGER, SPEAR, FISTS, BOW),
	VANISH("Vanish", 2, 0, null, "Jump back in a cloud of dust. Enemies lose you for 3 seconds, so the next stab comes from nowhere.", DAGGER, FISTS),
	FLURRY("Flurry", 1, 0.45, Sign.RUSH, "Four quick blows at one enemy.", FISTS, DAGGER),
	BRACE("Brace", 1, 2, Sign.GUARD, "Hold your ground for 2 seconds. The first to come close runs into the point and stops.", SPEAR, HALBERD),
	VAULT("Vault", 1, 1.3, null, "Leap up and ahead on the shaft, and come down hard on whoever is there.", SPEAR, HALBERD),
	SWEEP("Sweep away", 1, 0.6, Sign.WIDE, "Push back everyone before you, about 5 blocks.", SPEAR, HALBERD, GREATSWORD, MACE),
	HOOK("Hook", 1, 0.7, Sign.RUSH, "Catch somebody up to 6 blocks away and pull them to you. Their shield goes down.", HALBERD, AXE, FLAIL),
	ROAR("War cry", 1, 0, null, "Enemies within 8 blocks lose heart, and strike with less strength for 6 seconds.", AXE, MACE, GREATSWORD),
	QUAKE("Earth shaker", 2, 1.1, Sign.WIDE, "Strike the ground. Everyone within 4 blocks is hurt and staggers.", HAMMER, MACE),
	SUNDER("Sunder", 1, 1.2, Sign.HEAVY, "Break their armor. For 8 seconds it does half as much.", HAMMER, MACE, AXE),
	TOSS("Anvil toss", 1, 1, null, "Knock them into the air. They cannot strike before they land, and the fall hurts too.", HAMMER, MACE, GREATSWORD),
	CHAINS("Ring of chains", 2, 0.45, Sign.WIDE, "Swing it around you for 2 seconds while you walk. Whoever comes near is struck again and again.", FLAIL),
	TANGLE("Tangle", 1, 0.5, Sign.RUSH, "Wrap the chain around their legs. They stand where they are for 3 seconds.", FLAIL),
	THROW("Hip throw", 1, 1.6, null, "Throw somebody no larger than you over your hip. They fly 5 blocks and land hard.", FISTS),
	PALM("Open palm", 1, 0.8, Sign.RUSH, "One push against the chest. They stagger, and cannot strike for 2 seconds.", FISTS),
	SPREAD("Spread shot", 1, 0.8, Sign.AIM, "Three arrows at once, side by side. It takes only one.", BOW, CROSSBOW),
	PIN("Pinning shot", 1, 0.8, Sign.AIM, "The arrow nails them to the ground for 3 seconds.", BOW, CROSSBOW),
	LONG_SHOT("Held breath", 2, 1.9, Sign.AIM, "A shot that flies fast and flat, and goes through up to three enemies.", BOW, CROSSBOW),
	PARTING("Parting shot", 1, 1, null, "Leap back and shoot in the same moment.", BOW, CROSSBOW),
	RAIN("Rain of arrows", 2, 0.6, null, "Shoot into the sky. After a second, twenty arrows fall where you look.", BOW),
	BASH("Shield bash", 1, 4, Sign.RUSH, "Step forward and strike with the shield. They stagger and cannot strike for 2 seconds.", SHIELD),
	PARRY("Parry", 1, 0, null, "If a blow meets your shield in the next half second, whoever struck is wide open.", SHIELD),
	CHARGE("Shield charge", 2, 5, null, "Run 7 blocks ahead behind your shield, and push everyone out of the way.", SHIELD),
	WALL("Shield wall", 2, 0, null, "For 4 seconds, neither blows nor arrows hurt you from any side. You and friends beside you.", SHIELD);

	/** What the most focus is that somebody can have. */
	public static final int FOCUS = 3;

	private final String title;
	private final int cost;
	private final double power;
	private final Sign sign;
	private final String about;
	private final List<Weapon> weapons;

	Move(String title, int cost, double power, Sign sign, String about, Weapon... weapons) {
		this.title = title;
		this.cost = cost;
		this.power = power;
		this.sign = sign;
		this.about = about;
		this.weapons = List.of(weapons);
	}

	public String title() {
		return title;
	}

	/** Points of focus. */
	public int cost() {
		return cost;
	}

	/** Damage of each hit, compared with a full blow. For shields it is the damage itself. */
	public double power() {
		return power;
	}

	/** Null if only players do it. */
	public Sign sign() {
		return sign;
	}

	public String about() {
		return about;
	}

	public List<Weapon> weapons() {
		return weapons;
	}

	public boolean fits(Weapon weapon) {
		return weapons.contains(weapon);
	}

	/** Moves that hurt nobody themselves teach whenever they work out. */
	public boolean strikes() {
		return power > 0;
	}

	public static List<Move> of(Weapon weapon) {
		return Arrays.stream(values()).filter(move -> move.fits(weapon)).toList();
	}

	/** What an enemy with this weapon could use. */
	public static List<Move> ofFoes(Weapon weapon) {
		return of(weapon).stream().filter(move -> move.sign != null && !NOT_FOR_FOES.contains(move)).toList();
	}

	/** Enemies stand still for a riposte, but nobody would see a brace for what it is. */
	private static final Set<Move> NOT_FOR_FOES = Set.of(BRACE, BASH);
}
