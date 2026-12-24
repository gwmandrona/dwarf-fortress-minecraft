package io.github.gwmandrona.dfworlds.plot;

import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * One villain's scheme and the people in it. Nobody can have two at a time, so the villain's id stands for it. Immutable.
 *
 * @param target what the {@link Plan} is about
 * @param reason the figure behind it, such as a murdered father, or -1 if it is only greed
 * @param crimes how many were done for it so far
 */
public record Plot(int villain, Plan plan, int target, int reason, List<Agent> agents, int crimes) {
	public Plot {
		agents = List.copyOf(agents);
	}

	public Optional<Agent> lieutenant() { return agents.stream().filter(a -> a.rank() == Agent.Rank.LIEUTENANT).findFirst(); }
	public List<Agent> hands() { return agents.stream().filter(a -> a.rank() == Agent.Rank.HAND).toList(); }
	public boolean involves(int figure) { return villain == figure || agents.stream().anyMatch(a -> a.figure() == figure); }

	public Plot with(Agent agent) {
		List<Agent> all = new ArrayList<>(without(agent.figure()).agents);
		all.add(agent);
		return new Plot(villain, plan, target, reason, all, crimes);
	}

	public Plot without(int figure) {
		return new Plot(villain, plan, target, reason, agents.stream().filter(a -> a.figure() != figure).toList(), crimes);
	}

	public Plot afterCrime() { return new Plot(villain, plan, target, reason, agents, crimes + 1); }

	/** What the villain says once there is nothing left to hide. */
	public String confession(History history) {
		String why = reason < 0 ? "" : history.figureName(reason);
		return Names.sentences(switch (plan) {
			case USURP -> (why.isEmpty() ? "why should " + history.entityName(target) + " bow to a fool?" : reason == villain
				? "I bled for " + history.entityName(target) + ", and others sat down in the high seat."
				: why + ", my own blood, once ruled " + history.entityName(target) + ". That seat is mine by right.") + " I only took what was owed.";
			case REVENGE -> history.figureName(target) + (why.isEmpty() ? " has wronged me once too often." : " killed " + why + ", and nobody lifted a finger.")
				+ " I swore that they would die for it, whatever the price.";
			case TREASURE -> (why.isEmpty() ? "have you ever seen " + Plan.treasure(history, target) + "? Nobody who has could leave it alone."
				: Plan.treasure(history, target) + " was made by " + (reason == villain ? "my own hands" : why + ", my own blood") + ". It belongs with me.") + " I would do it all again.";
			case TREASON -> history.entityName(target) + (why.isEmpty() ? " pay better than anyone here ever did." : " are my people, whoever holds this town now.")
				+ " The gates were to stand open one night. Only one.";
		});
	}

	/** What the lieutenant knows about the reason, without a name. */
	public String motive(History history) {
		String why = reason < 0 ? "" : history.figureName(reason);
		return switch (plan) {
			case USURP -> "They want to rule " + history.entityName(target) + ".";
			case REVENGE -> "They want " + history.figureName(target) + " dead" + (why.isEmpty() ? "." : ", because of what happened to " + why + ".");
			case TREASURE -> "They want " + Plan.treasure(history, target) + (why.isEmpty() || reason == villain ? "." : ", which " + why + " made.");
			case TREASON -> "They mean to open the gates of their own town to " + history.entityName(target) + ".";
		};
	}
}
