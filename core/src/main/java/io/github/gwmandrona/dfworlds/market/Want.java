package io.github.gwmandrona.dfworlds.market;

import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;

/** How people speak of what their town lacks, or has too much of. */
public final class Want {
	private Want() {
	}

	public static String question(Shortage shortage) { return "Why is " + shortage.ware().word() + " so dear here?"; }

	/** Why, and what would help. The first sentence names the cause. */
	public static String why(History history, Shortage s) {
		String culprit = s.cause() == Cause.WAR ? history.entityName(s.culprit()) : history.siteName(s.culprit());
		String ware = s.ware().word();
		return Names.sentences(switch (s.cause()) {
			case HARVEST -> "the harvest failed. The grain rotted before we could cut it, and the barns are nearly empty.";
			case ROAD -> !s.hasCamp() ? "we were waiting for a caravan with " + ware + ", and it never came. Now the traders are afraid of the road."
				: "bandits from " + culprit + " watch the road, and no trader gets through with " + ware + ". They follow "
					+ history.figure(s.chief()).map(f -> Names.within(f.name())).orElse("someone nobody names") + ". Without their leader, that gang would scatter.";
			case MINE -> s.isOwnMine() ? "our mine fell in. Nobody died, but there is no way down to the ore until somebody props it up."
				: "our metal comes from " + culprit + ", and the mine there fell in. Until they dig it out, we make do with what we have.";
			case FIRE -> "somebody set fire to our stores. What we had put by for the winter is ash.";
			case WAR -> culprit + " plundered us, and they emptied the barns before they left.";
			case WINTER -> "this winter will not end. The snow lies high, nothing comes through, and what we put by in autumn is nearly gone.";
		});
	}

	/** In a few words, for a list. */
	public static String inShort(Shortage s) { return "Short of " + s.ware().word() + ": " + reason(s); }

	private static String reason(Shortage s) {
		return switch (s.cause()) {
			case HARVEST -> "the harvest failed";
			case ROAD -> s.hasCamp() ? "bandits on the road" : "no caravan came";
			case MINE -> s.isOwnMine() ? "the mine fell in" : "a mine elsewhere fell in";
			case FIRE -> "the stores burned";
			case WAR -> "an army took it";
			case WINTER -> "a hard winter";
		};
	}

	/** What someone says in passing, in the town itself. */
	public static String grumble(Shortage s) {
		return s.ware() == Ware.FOOD ? switch (s.siteId() % 3) {
			case 0 -> "We had soup again. It was mostly water.";
			case 1 -> "I would pay three times the price for a loaf of bread, if there were one.";
			default -> "The children go to bed hungry. I tell them stories instead.";
		} : switch (s.siteId() % 3) {
			case 0 -> "The smith melts down old nails now. That is how bad it is.";
			case 1 -> "My knife broke, and nobody has iron for a new one.";
			default -> "You could sell a rusty hinge here and dine on it.";
		};
	}

	public static String boast(Plenty p) {
		return p.ware() == Ware.FOOD ? "Eat as much as you like. We have not had a harvest like this in years." : "They hit a rich vein below. Metal has never been this cheap.";
	}

	/** What people elsewhere have heard. */
	public static String hearsay(History history, Shortage s) {
		return Names.sentences(history.siteName(s.siteId()) + " is short of " + s.ware().word() + ", people say: " + reason(s) + ". Whoever brings some gets a good price there.");
	}
}
