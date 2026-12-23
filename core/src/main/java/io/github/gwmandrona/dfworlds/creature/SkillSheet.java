package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import java.util.EnumMap;
import java.util.Map;

/** One character's skill experience. Immutable, so it can be saved and synced safely. */
public final class SkillSheet {
	public static final SkillSheet EMPTY = new SkillSheet(Map.of());

	private final Map<Skill, Integer> experience;

	public SkillSheet(Map<Skill, Integer> experience) {
		EnumMap<Skill, Integer> copy = new EnumMap<>(Skill.class);
		experience.forEach((skill, amount) -> {
			if (amount > 0) {
				copy.put(skill, amount);
			}
		});
		this.experience = copy;
	}

	/** What a person from the exported history has learned. Both games count experience the same way. */
	public static SkillSheet of(HistoricalFigure figure) {
		Map<Skill, Integer> learned = new EnumMap<>(Skill.class);
		for (HistoricalFigure.Skill skill : figure.skills()) {
			Skill known = Skill.fromDwarfFortress(skill.name());
			if (known != null) {
				learned.merge(known, skill.totalXp(), Math::max);
			}
		}
		return new SkillSheet(learned);
	}

	public int experience(Skill skill) {
		return experience.getOrDefault(skill, 0);
	}

	public int level(Skill skill) {
		return SkillLevels.levelAt(experience(skill));
	}

	public double bonus(Skill skill) {
		return skill.bonus(level(skill));
	}

	public SkillSheet practice(Skill skill, int amount) {
		if (amount <= 0) {
			return this;
		}
		EnumMap<Skill, Integer> next = new EnumMap<>(Skill.class);
		next.putAll(experience);
		next.put(skill, (int) Math.min(Integer.MAX_VALUE, (long) experience(skill) + amount));
		return new SkillSheet(next);
	}

	/** A copy of the stored values, for saving. */
	public Map<Skill, Integer> asMap() {
		return Map.copyOf(experience);
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof SkillSheet sheet && experience.equals(sheet.experience);
	}

	@Override
	public int hashCode() {
		return experience.hashCode();
	}
}
