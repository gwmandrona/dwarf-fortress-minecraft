package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.creature.SkillSheet;
import io.github.gwmandrona.dfworlds.injury.Injuries;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Player;

/** The journal's page about skills: all of one group on the left, and one of them explained on the right. */
final class SkillsPage {
	private static final int TALLEST_ROW = 18;

	private final JournalScreen journal;
	private final List<Skill> known;
	private Skill chosen;

	SkillsPage(JournalScreen journal, SkillSheet skills, Player player) {
		this.journal = journal;
		known = known(player);
		chosen = known.stream().max(Comparator.comparingInt(skills::experience)).orElseThrow();
	}

	void draw(GuiGraphicsExtractor graphics, SkillSheet skills, int left, int right, int top, int bottom, int width) {
		int half = (width - 4) / 2;
		for (Skill.Group group : Skill.Group.values()) {
			int x = left + group.ordinal() * (half + 4);
			journal.button(graphics, group.title(), x, top - 2, half, () -> chosen = of(group).getFirst());
			if (group == chosen.group()) {
				graphics.outline(x, top - 2, half, 16, Look.GOLD);
			}
		}
		List<Skill> shown = of(chosen.group());
		int y = top + 21;
		int row = Math.min(TALLEST_ROW, (bottom - y) / shown.size());
		for (Skill skill : shown) {
			if (skill == chosen) {
				graphics.fill(left - 3, y - 2, left + width + 3, y + row - 2, Look.HIGHLIGHT);
			}
			line(journal, graphics, skill, skills, left, y, width);
			journal.clickable(left - 3, y - 2, width + 6, row, () -> chosen = skill);
			y += row;
		}
		explain(graphics, skills, right, top + 1, width);
	}

	/** One skill with its rank and how far the next one is. Takes 13 pixels of height. */
	static void line(JournalScreen journal, GuiGraphicsExtractor graphics, Skill skill, SkillSheet skills, int x, int y, int width) {
		journal.skill(graphics, skill, skills, x, y);
		bar(graphics, skill, skills, x, y + 10, width, 2);
	}

	private void explain(GuiGraphicsExtractor graphics, SkillSheet skills, int x, int y, int width) {
		int experience = skills.experience(chosen);
		int level = skills.level(chosen);
		journal.heading(graphics, chosen.title(), x, y, width);
		y += 16;
		journal.text(graphics, experience == 0 ? "Not practiced yet" : SkillLevels.nameOf(level), x, y, experience == 0 ? Look.FAINT : Look.GOLD);
		y += 12;
		bar(graphics, chosen, skills, x, y, width, 4);
		y += 8;
		y = journal.lines(graphics, level >= SkillLevels.MAX ? "Nothing is left to learn."
			: number(experience - SkillLevels.experienceFor(level)) + " / "
				+ number(SkillLevels.experienceFor(level + 1) - SkillLevels.experienceFor(level)) + " to " + SkillLevels.nameOf(level + 1),
			x, y, width, Look.FAINT) + 7;
		if (level > 0) {
			y = part(graphics, "Now", chosen.effect(level), x, y, width);
		}
		if (level < SkillLevels.LEGENDARY) {
			y = part(graphics, "At Legendary", chosen.effect(SkillLevels.LEGENDARY), x, y, width);
		}
		y = part(graphics, "How to practice", chosen.practice(), x, y, width);
		if (chosen.group() == Skill.Group.COMBAT && y + 16 < journal.top + Look.HEIGHT - 8) journal.button(graphics, "Moves and styles", x, y, width, MovesClient::openPage);
		if (chosen == Skill.ALCHEMIST) journal.button(graphics, "Open your notes", x, y, width, AlchemyScreen::openNotes);
		if (chosen == Skill.ENGRAVER) journal.button(graphics, "Open your notes", x, y, width, RuneScreen::openNotes);
		if (chosen == Skill.COOK) journal.button(graphics, "Open your cookbook", x, y, width, KitchenScreen::openBook);
	}

	private int part(GuiGraphicsExtractor graphics, String title, String words, int x, int y, int width) {
		journal.text(graphics, title, x, y, Look.GOLD);
		return journal.lines(graphics, words, x, y + 10, width, Look.INK) + 6;
	}

	private static void bar(GuiGraphicsExtractor graphics, Skill skill, SkillSheet skills, int x, int y, int width, int height) {
		int experience = skills.experience(skill);
		int level = skills.level(skill);
		int from = SkillLevels.experienceFor(level);
		int next = level >= SkillLevels.MAX ? from + 1 : SkillLevels.experienceFor(level + 1);
		graphics.fill(x, y, x + width, y + height, Look.BAR_BACK);
		graphics.fill(x, y, x + (int) ((long) width * Math.min(experience - from, next - from) / (next - from)), y + height, Look.GOLD);
	}

	/** The skills that are of use in this world. */
	static List<Skill> known(Player player) {
		return Arrays.stream(Skill.values()).filter(skill -> skill != Skill.WOUND_DRESSER || player != null && Injuries.isOn(player)).toList();
	}

	private List<Skill> of(Skill.Group group) {
		return known.stream().filter(skill -> skill.group() == group).toList();
	}

	private static String number(int amount) {
		return String.format(Locale.ROOT, "%,d", amount);
	}
}
