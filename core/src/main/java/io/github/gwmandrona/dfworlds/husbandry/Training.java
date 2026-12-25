package io.github.gwmandrona.dfworlds.husbandry;

import java.util.Optional;
import java.util.UUID;

/**
 * What one animal has learned, and from whom.
 *
 * @param owner   null while nobody has claimed it
 * @param idle    ticks since its last good lesson. Time stands still for it in a cage, and while its owner is away.
 * @param rest    ticks until it is ready for another lesson
 * @param war     whether it is trained for war
 * @param drilled true while its lessons are about fighting
 */
public record Training(UUID owner, Stage stage, int idle, int rest, boolean war, boolean drilled, Order order) {
	/** Between two lessons: two and a half minutes. */
	public static final int REST = 3000;
	private static final double BEST = 0.98;
	/** Each stage is a little harder than the one before. */
	private static final double HARDER = 0.05;
	private static final double WAR_HARDER = 0.1;
	/** Share of the time until it forgets, after which its owner is told. */
	private static final double WARNING = 0.75;

	public enum Order {
		FOLLOW("Follow me"),
		STAY("Stay here"),
		ROAM("Roam around here");

		private final String words;

		Order(String words) {
			this.words = words;
		}

		public String words() {
			return words;
		}
	}

	/** Its first lesson went well. The young learn it for life. */
	public static Training begin(UUID owner, boolean young) {
		return new Training(owner, young ? Stage.TAME : Stage.SEMI_WILD, 0, REST, false, false, young ? Order.FOLLOW : Order.ROAM);
	}

	/** An animal that someone else trained, such as one for sale. */
	public static Training of(UUID owner, Stage stage, boolean war) {
		return new Training(owner, stage, 0, 0, war, false, Order.STAY);
	}

	/**
	 * How likely a lesson is to go well.
	 *
	 * @param training null for a wild one
	 * @param skill    the trainer's bonus, from 0 to 0.5
	 */
	public static double chance(Species.Temper temper, Training training, double skill) {
		double harder = training == null ? 0 : (training.stage.ordinal() + 1) * HARDER + (training.drilled ? WAR_HARDER : 0);
		return Math.clamp(temper.willing() - Math.min(harder, temper.willing() / 2) + skill, 0, BEST);
	}

	public boolean isReady() {
		return rest <= 0;
	}

	/** True if there is anything left to teach it, or it would forget what it knows. */
	public boolean needsLessons() {
		return stage != Stage.TAME || drilled;
	}

	public Training learned(boolean young) {
		if (drilled) {
			return new Training(owner, stage, 0, REST, true, false, order);
		}
		Stage next = young ? Stage.TAME : stage.better();
		// From now on it obeys, and the first thing it wants is to come along.
		return new Training(owner, next, 0, REST, war, false, !stage.obeys() && next.obeys() ? Order.FOLLOW : order);
	}

	/** The lesson came to nothing. It still remembers who feeds it for a while. */
	public Training refused() {
		return new Training(owner, stage, idle, REST, war, drilled, order);
	}

	public Training told(Order order) {
		return new Training(owner, stage, idle, rest, war, drilled, order);
	}

	public Training drill(boolean drilled) {
		return new Training(owner, stage, idle, rest, war, drilled && !war, order);
	}

	public Training ownedBy(UUID owner) {
		return new Training(owner, stage, idle, rest, war, drilled, order);
	}

	/**
	 * Time passes. Empty once it is wild again.
	 *
	 * @param forgets false if training lasts forever in this world
	 */
	public Optional<Training> pass(int ticks, boolean forgets) {
		int left = Math.max(0, rest - ticks);
		if (!forgets || stage == Stage.TAME) {
			return Optional.of(new Training(owner, stage, 0, left, war, drilled, order));
		}
		if (idle + ticks < stage.ticks()) {
			return Optional.of(new Training(owner, stage, idle + ticks, left, war, drilled, order));
		}
		if (stage == Stage.SEMI_WILD) {
			return Optional.empty();
		}
		Stage worse = Stage.values()[stage.ordinal() - 1];
		return Optional.of(new Training(owner, worse, 0, left, war && worse.obeys(), drilled && worse.obeys(), worse.obeys() ? order : Order.ROAM));
	}

	/** True for the moment in which its owner should hear that it is about to forget. */
	public boolean warns(int ticks) {
		double when = stage.ticks() * WARNING;
		return stage != Stage.TAME && idle < when && idle + ticks >= when;
	}

	/** Minutes of play until it forgets a stage. */
	public int minutesLeft() {
		return Math.max(0, stage.ticks() - idle) / 1200;
	}
}
