package io.github.gwmandrona.dfworlds.beast;

/** The one thing about a beast that people warn each other of. */
public enum Attack {
	NONE("", "It needs no tricks. It is strong enough without them."),
	FIRE("fire", "It breathes fire, so keep a shield or a wall between you."),
	GAS("poisonous gas", "It breathes out poison that hangs in the air, so do not fight it where it has stood."),
	VAPOR("poisonous vapor", "It blows a stream of poison. When it draws breath, run sideways."),
	DUST("deadly dust", "It throws up a cloud of dust that knocks you off your feet. Step back when it rears up."),
	SPITTLE("deadly spittle", "It spits from far away, and it aims well."),
	WEBS("webs", "It shoots webs and comes for whoever is stuck. Bring shears or a sword."),
	SECRETIONS("noxious secretions", "Whatever drips off it makes you ill. Better not to strike it with a short blade, and to keep out of its trail."),
	BITE("poisonous bite", "Its bite is poisonous."),
	STING("poisonous sting", "It has a sting, and it is quick with it."),
	BLOOD("hunger for warm blood", "It drinks blood, and heals from it. Do not let it feed on anyone.");

	private final String warning;
	private final String advice;

	Attack(String warning, String advice) {
		this.warning = warning;
		this.advice = advice;
	}

	/** What comes after "Beware its", in Dwarf Fortress's words. */
	public String warning() { return warning; }
	/** What someone says who knows. */
	public String advice() { return advice; }

	/** True if it makes whoever it hits ill with the beast's {@link Ailment}. */
	public boolean isPoisonous() { return this != NONE && this != FIRE && this != WEBS && this != BLOOD; }
}
