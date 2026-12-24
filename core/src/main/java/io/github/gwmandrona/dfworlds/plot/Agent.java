package io.github.gwmandrona.dfworlds.plot;

/** Someone who does a villain's work. */
public record Agent(int figure, Rank rank, Hold hold) {
	public enum Rank {
		/** Knows the villain, and pays the hands. */
		LIEUTENANT,
		/** Does the dirty work, and knows only who pays. */
		HAND
	}

	/** Why they do it. */
	public enum Hold { BRIBE, FEAR, GRUDGE, KIN }
}
