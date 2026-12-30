package io.github.gwmandrona.dfworlds.alchemy;

/** How a brew does what it does. It comes from the second strongest essence. Saved by name, so never rename one. */
public enum Temper {
	LASTING("Lasting", "Lasts twice as long.", "Lasts twice as long."),
	FIERCE("Fierce", "Much stronger, for half the time.", "Much stronger, for half the time."),
	SPREADING("Spreading", "Everyone on your side close by gets it, too.", "Reaches further."),
	GENEROUS("Generous", "The still gives twice as much.", "The still gives twice as much."),
	MERCIFUL("Merciful", "Also heals two hearts at once.", "Spares you, your friends and townspeople."),
	PATIENT("Patient", "Waits in you until you have lost half your health.", "A flask lies in wait until an enemy comes. An oil stays for twice as many hits."),
	VENOMOUS("Venomous", "Stronger, but it costs you two hearts.", "Poisons them as well."),
	TWOFOLD("Twofold", "Carries a second power.", "Carries a second power.");

	private final String title, kindly, harmful;

	Temper(String title, String kindly, String harmful) {
		this.title = title;
		this.kindly = kindly;
		this.harmful = harmful;
	}

	public String title() { return title; }

	public String effect(boolean kind) { return kind ? kindly : harmful; }
}
