package io.github.gwmandrona.dfworlds.trade;

/**
 * Something on a notice board.
 *
 * @param id     means something to the {@link NoticeBoard.Source} that put it up
 * @param title  a few words, which also have to fit on a sign
 * @param text   who asks for what, and where to go
 * @param pay    such as "12 silver", or an empty string
 * @param state  what the player can do about it
 */
public record Notice(String id, String title, String text, String pay, State state) {
	public enum State {
		/** Anyone may promise to do it. */
		OPEN,
		/** The player has promised it. */
		TAKEN,
		/** Only tells something, so there is nothing to promise. */
		NEWS
	}
}
