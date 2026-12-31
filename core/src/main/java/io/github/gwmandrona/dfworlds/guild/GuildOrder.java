package io.github.gwmandrona.dfworlds.guild;

/**
 * What a player brings about in a guild.
 *
 * @param motion what they vote for, or null
 * @param voices for how many members they count
 */
public record GuildOrder(Kind kind, int guild, Motion motion, int voices) {
	public enum Kind {
		VOTE,
		/** They lead the guild from now on. */
		LEAD,
		/** They leave the guild that they led. */
		RESIGN,
		/** They did the rival of this guild harm. */
		BLOW,
		/** The council decides now. For trying it out. */
		COUNCIL
	}

	public static GuildOrder of(Kind kind, int guild) { return new GuildOrder(kind, guild, null, 0); }
	public static GuildOrder vote(int guild, Motion motion, int voices) { return new GuildOrder(Kind.VOTE, guild, motion, voices); }
}
