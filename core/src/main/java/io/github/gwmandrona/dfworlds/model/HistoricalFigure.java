package io.github.gwmandrona.dfworlds.model;

import java.util.List;

/**
 * A person, beast or god that history remembers.
 *
 * @param race            creature id in upper case, such as DWARF
 * @param sex             {@link #FEMALE}, {@link #MALE} or -1
 * @param deathYear       -1 while alive
 * @param associatedType  profession, such as "hammerman"
 * @param heldArtifactIds artifacts the figure carries
 */
public record HistoricalFigure(int id, String name, String race, String caste, int sex, int birthYear, int deathYear,
		String associatedType, boolean deity, boolean force, List<String> spheres, List<EntityLink> entityLinks,
		List<SiteLink> siteLinks, List<FigureLink> figureLinks, List<Skill> skills, List<Relationship> relationships,
		List<Integer> heldArtifactIds, Fields fields) {
	public static final int FEMALE = 0;
	public static final int MALE = 1;

	public record EntityLink(String type, int entityId, int strength) {
	}

	public record SiteLink(String type, int siteId, int structureId, int entityId) {
	}

	public record FigureLink(String type, int figureId, int strength) {
	}

	/** {@code totalXp} is Dwarf Fortress's total experience in the skill. */
	public record Skill(String name, int totalXp) {
	}

	/** A looser tie, such as "childhood_friend" or "jealous_relationship_grudge". */
	public record Relationship(String type, int figureId) {
	}

	public boolean isAlive() {
		return deathYear == -1;
	}

	/** The same figure with another profession and other skills. */
	public HistoricalFigure with(String job, List<Skill> learned) {
		return new HistoricalFigure(id, name, race, caste, sex, birthYear, deathYear, job, deity, force, spheres, entityLinks,
			siteLinks, figureLinks, learned, relationships, heldArtifactIds, fields);
	}

	/** The same figure with one more loose tie. */
	public HistoricalFigure with(Relationship tie) {
		List<Relationship> all = new java.util.ArrayList<>(relationships);
		all.add(tie);
		return new HistoricalFigure(id, name, race, caste, sex, birthYear, deathYear, associatedType, deity, force, spheres, entityLinks,
			siteLinks, figureLinks, skills, List.copyOf(all), heldArtifactIds, fields);
	}

	/** The same figure with other fields. */
	public HistoricalFigure with(Fields other) {
		return new HistoricalFigure(id, name, race, caste, sex, birthYear, deathYear, associatedType, deity, force, spheres, entityLinks,
			siteLinks, figureLinks, skills, relationships, heldArtifactIds, other);
	}
}
