package io.github.gwmandrona.dfworlds.sound;

import java.util.List;

/**
 * Something written down, which {@link Studio} can play.
 *
 * @param seconds how long it lasts, with the time in which the last note fades
 * @param loops   true if its end leads back to its beginning, so whatever still rings at the end sounds over the beginning
 */
public record Piece(List<Note> notes, double seconds, Room room, boolean loops) {
	/** Where it is played. */
	public enum Room {
		/** Hardly any echo. */
		OPEN(0.62, 0.45, 0.07),
		TAVERN(0.7, 0.4, 0.14),
		HALL(0.86, 0.3, 0.26),
		CAVERN(0.93, 0.25, 0.42),
		/** No walls at all, only a long soft tail. */
		SKY(0.94, 0.5, 0.5);

		/** How much comes back each time, how fast high sounds are lost, and how loud the echo is. */
		final double feedback, damping, wet;

		Room(double feedback, double damping, double wet) {
			this.feedback = feedback;
			this.damping = damping;
			this.wet = wet;
		}
	}

	public Piece {
		notes = List.copyOf(notes);
	}

	/** Only what is played in the first few seconds. */
	public Piece beginning(double seconds) {
		return new Piece(notes.stream().filter(note -> note.start() < seconds).toList(), Math.min(this.seconds, seconds + 2), room, false);
	}
}
