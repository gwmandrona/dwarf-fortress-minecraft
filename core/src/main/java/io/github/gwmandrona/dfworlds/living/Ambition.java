package io.github.gwmandrona.dfworlds.living;

import io.github.gwmandrona.dfworlds.model.Artifact;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;

/**
 * What someone wants most, and why.
 *
 * @param targetId a figure, civilization, site or artifact, depending on the kind, or -1
 * @param lost     the family member behind a wish for revenge, or -1
 */
public record Ambition(Kind kind, int targetId, String relation, int lost) {
	public enum Kind {
		/** Target is the figure who killed someone close. */
		AVENGE,
		/** Target is the civilization that destroyed one of the ruler's towns. */
		PUNISH,
		/** Target is a ruin that the ruler's people founded. */
		RECLAIM,
		/** Target is an artifact that the ruler's people made and somebody else has. */
		RECOVER,
		/** Target is somebody else's town. */
		CONQUER,
		/** To make something that outlives its maker. */
		CREATE,
		/** To gather treasure. */
		HOARD,
		/** To hunt people. */
		FEED,
		LIVE_WELL
	}

	static Ambition of(Kind kind, int target) {
		return new Ambition(kind, target, "", -1);
	}

	private String whereabouts(History history) {
		Artifact artifact = history.world().artifact(targetId);
		if (artifact == null) return "";
		return history.figure(artifact.holderId()).map(f -> history.figureName(f.id()) + " has it now. ")
			.or(() -> history.site(artifact.siteId()).map(s -> "it lies in " + history.siteName(s.id()) + " now. ")).orElse("");
	}

	/** In the words of the one who has it. */
	public String say(History history) {
		return Names.sentences(switch (kind) {
			case AVENGE -> history.figureName(targetId) + " killed my " + relation + ", " + history.figureName(lost) + ". I will not rest until that is answered.";
			case PUNISH -> history.entityName(targetId) + " burned one of our towns. I want to see them pay for it.";
			case RECLAIM -> history.siteName(targetId) + " was ours once. I mean to see its hearths lit again.";
			case RECOVER -> "our people made " + history.artifact(targetId).map(a -> Names.within(a.name())).orElse("a great treasure") + ". " + whereabouts(history) + "I want it back in our own halls.";
			case CONQUER -> history.siteName(targetId) + " should be ours. One day it will be.";
			case CREATE -> "I want to make one thing so fine that they still speak of it when I am dust.";
			case HOARD, FEED -> "...";
			case LIVE_WELL -> "a full cellar, a warm bed, and no dragons. That is enough for me.";
		});
	}
}
