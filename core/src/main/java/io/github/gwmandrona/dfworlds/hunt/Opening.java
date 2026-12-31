package io.github.gwmandrona.dfworlds.hunt;

/** When a beast is easy to hurt. Each kind has one of these, and which one differs from world to world. Saved by name, so never rename one. */
public enum Opening {
	BACK("It hardly ever looks behind itself.", "Strike it from behind."),
	RECOVERING("It puts all of its weight into every blow.", "Let it strike, and hit back within a second and a half."),
	UNAWARE("It startles easily, and listens all the time.", "Hit it before it has noticed you."),
	EATING("It forgets everything over food.", "Put bait down for it, and strike while it eats."),
	HEAD("It keeps shielding its head.", "Shoot or stab it in the head."),
	LIGHT("It blinks, and turns away from bright light.", "Fight it in bright light, by day or beside lamps and fires."),
	WET("It shakes off every drop of water.", "Strike it while it is wet, in water or in the rain."),
	ABOVE("It never looks up.", "Jump, or drop from somewhere, and strike as you come down.");

	private final String sign, words;

	Opening(String sign, String words) {
		this.sign = sign;
		this.words = words;
	}

	/** What somebody notices who watches it for a while. It does not say what to do about it. */
	public String sign() { return sign; }
	public String words() { return words; }
}
