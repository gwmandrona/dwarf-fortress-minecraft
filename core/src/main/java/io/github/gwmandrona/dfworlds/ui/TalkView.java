package io.github.gwmandrona.dfworlds.ui;

import java.util.List;

/**
 * One moment of a conversation.
 *
 * @param entityId the speaker's body in the world, for the portrait
 * @param role     such as "priest of Ashenlantern"
 */
public record TalkView(int entityId, String speaker, String role, String words, List<Reply> replies) {
	/** The reply that only closes the conversation. */
	public static final String FAREWELL = "farewell";

	/** @param id what the client sends back when the player picks it */
	public record Reply(String id, String text) {
	}
}
