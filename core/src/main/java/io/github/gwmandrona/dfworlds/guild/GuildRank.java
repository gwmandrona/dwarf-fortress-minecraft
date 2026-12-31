package io.github.gwmandrona.dfworlds.guild;

/** How far somebody has come in a guild. */
public enum GuildRank {
	PRENTICE("prentice", 0, 1), FELLOW("fellow", 30, 1), WARDEN("warden", 90, 3), MASTER("master", 200, 6);

	private final String title;
	private final int honor, voice;

	GuildRank(String title, int honor, int voice) {
		this.title = title;
		this.honor = honor;
		this.voice = voice;
	}

	public String title() { return title; }
	/** How many members they count for in the council. Prentices have no vote. */
	public int voice() { return this == PRENTICE ? 0 : voice; }
	/** Honor that a guild asks for before the trial for this rank. */
	public int honor(Temper temper) { return honor * temper.demands() / 100; }
	public GuildRank next() { return this == MASTER ? null : values()[ordinal() + 1]; }
	/** How many of the guild's secrets they know. */
	public int secrets() { return ordinal(); }
	public boolean atLeast(GuildRank other) { return compareTo(other) >= 0; }
}
