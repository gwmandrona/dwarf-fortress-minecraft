package io.github.gwmandrona.dfworlds.plot;

import io.github.gwmandrona.dfworlds.model.Artifact;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;

/** What a villain is after. */
public enum Plan {
	/** To take an office. Target is the entity whose first office it is, such as a civilization or a town's government. */
	USURP,
	/** To have someone killed. Target is a figure. */
	REVENGE,
	/** To get hold of an artifact. */
	TREASURE,
	/** To open the gates of their own town to an enemy. Target is the enemy's civilization. */
	TREASON;

	/** Such as "to have Urist killed". */
	public String goal(History history, int target) {
		return switch (this) {
			case USURP -> "to seize the rule of " + history.entityName(target);
			case REVENGE -> "to have " + history.figureName(target) + " killed";
			case TREASURE -> "to steal " + treasure(history, target);
			case TREASON -> "to open the gates to " + history.entityName(target);
		};
	}

	static String treasure(History history, int artifact) {
		return history.artifact(artifact).map(Artifact::name).map(Names::within).filter(n -> !n.isEmpty()).orElse("a great treasure");
	}
}
