package io.github.gwmandrona.dfworlds.plot;

import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.story.History;
import java.util.Optional;

/** What the hands do. Each is an event that everyone hears of, with fields that say who was behind it and that nobody is told. */
public enum Crime {
	KIDNAPPING("hf abducted", "the kidnapping"),
	MURDER("hf died", "the murder"),
	ROBBERY("treasury robbed", "the empty coffers"),
	ARSON("stores burned", "the fire");

	/** The villain a crime was done for. Only on crimes of a plot. */
	public static final String VILLAIN = "plot_hfid";
	/** The one who did it. */
	public static final String HAND = "hand_hfid";

	private final String event;
	private final String title;

	Crime(String event, String title) {
		this.event = event;
		this.title = title;
	}

	public String event() { return event; }
	/** For the middle of a sentence. */
	public String title() { return title; }

	/** The crime of a plot that this event is, if it is one. */
	public static Optional<Crime> of(HistoricalEvent event) {
		if (!event.fields().has(VILLAIN) || History.id(event, HAND) < 0) return Optional.empty();
		for (Crime crime : values()) if (event.isType(crime.event)) return Optional.of(crime);
		return Optional.empty();
	}
}
