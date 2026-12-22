package io.github.gwmandrona.dfworlds.model;

import java.util.List;

/**
 * A civilization, site government, religion, guild, bandit gang or other group.
 *
 * @param race       creature id in upper case, or an empty string
 * @param type       such as "civilization", "sitegovernment", "religion" or "outcast"
 * @param memberIds  historical figures in the group
 */
public record Entity(int id, String name, String race, String type, List<Link> links, List<Position> positions,
		List<Assignment> assignments, List<Integer> childIds, List<Integer> memberIds, List<Integer> worshipIds,
		Fields fields) {
	/** A tie to another entity, such as PARENT or CHILD. */
	public record Link(String type, int targetId, int strength) {
	}

	/** An office such as king or mayor. The gendered titles can be empty. */
	public record Position(int id, String name, String nameMale, String nameFemale) {
		/** The title for a holder of the given sex, as in {@link HistoricalFigure#sex()}. */
		public String titleFor(int sex) {
			String gendered = sex == HistoricalFigure.MALE ? nameMale : sex == HistoricalFigure.FEMALE ? nameFemale : "";
			if (!gendered.isEmpty()) {
				return gendered;
			}
			return !name.isEmpty() ? name : !nameMale.isEmpty() ? nameMale : nameFemale;
		}
	}

	/** Who holds an office. {@code figureId} is -1 while it is vacant. */
	public record Assignment(int id, int positionId, int figureId, int squadId) {
	}
}
