package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.society.Lineage;
import io.github.gwmandrona.dfworlds.society.Regard;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.LivingEntity;

/** The journal's page about the people the player has met, and what each of them thinks of the player. */
final class RelationshipsPage {
	private static final int ROW = 27;
	private static final int PORTRAIT = 40;
	private static final int CELL = 20;

	private final JournalScreen journal;
	private int chosen = -1;
	/** True while the page on the right shows a family tree. */
	private boolean family;

	RelationshipsPage(JournalScreen journal) {
		this.journal = journal;
	}

	/** @param scroll how many people are scrolled away */
	void draw(GuiGraphicsExtractor graphics, List<AdventurerView.Person> people, int scroll, int x, int right, int y, int bottom, int width) {
		journal.heading(graphics, "Relationships", x, y + 1, width);
		int row = y + 18;
		if (people.isEmpty()) {
			journal.lines(graphics, "You know nobody yet. Talk to people in the towns, and come back to them. Gifts and kept promises make friends.",
				x, row, width, Look.FAINT);
			return;
		}
		AdventurerView.Person shown = people.stream().filter(p -> p.figureId() == chosen).findFirst().orElse(people.getFirst());
		for (AdventurerView.Person each : people.subList(Math.min(scroll, people.size() - 1), people.size())) {
			if (row + ROW - 6 > bottom) {
				journal.text(graphics, "...", x + width - 8, bottom - 8, Look.GOLD);
				break;
			}
			if (each == shown) {
				graphics.fill(x - 3, row - 3, x + width + 3, row + ROW - 5, Look.HIGHLIGHT);
			}
			journal.clickable(x - 3, row - 3, width + 6, ROW - 1, () -> {
				chosen = each.figureId();
				family = false;
			});
			journal.text(graphics, journal.fit(each.name(), width), x, row, each.alive() ? Look.INK : Look.FAINT);
			journal.text(graphics, each.alive() ? each.rank().title() : "Dead", x, row + 10, each.alive() ? color(each) : Look.FAINT);
			if (each.alive()) {
				bar(graphics, each.friendship(), x + width - 50, row + 12, 50);
			}
			row += ROW;
		}
		if (family && !shown.family().isEmpty()) tree(graphics, shown, right, y, bottom, width);
		else details(graphics, shown, right, y, bottom, width);
	}

	/** One line of cells for every two people of a generation, the oldest generation on top. */
	private void tree(GuiGraphicsExtractor graphics, AdventurerView.Person person, int x, int y, int bottom, int width) {
		journal.heading(graphics, "Family", x, y + 1, width);
		y += 15;
		int cell = (width - 4) / 2;
		boolean above = false;
		for (int generation = 2; generation >= -1; generation--) {
			int level = generation;
			List<Lineage.Relative> row = person.family().stream().filter(r -> r.generation() == level).limit(4).toList();
			if (row.isEmpty() && generation != 0) continue;
			if (above) {
				graphics.fill(x + width / 2, y, x + width / 2 + 1, y + 4, Look.GOLD);
				y += 4;
			}
			above = true;
			int at = 0;
			if (generation == 0) {
				graphics.fill(x - 2, y, x + cell, y + CELL - 1, Look.HIGHLIGHT);
				cell(graphics, person.name(), person.age(), person.alive(), x, y, cell);
				at = 1;
			}
			for (Lineage.Relative relative : row) {
				int cy = y + at / 2 * CELL;
				if (cy + CELL > bottom - 16) break;
				cell(graphics, relative.name(), relative.relation() + (relative.detail().isEmpty() ? "" : ", " + relative.detail()), relative.alive(), x + at % 2 * (cell + 4), cy, cell);
				at++;
			}
			y += (at + 1) / 2 * CELL;
		}
		journal.button(graphics, "Back", x + width - 50, bottom - 14, 50, () -> family = false);
	}

	private void cell(GuiGraphicsExtractor graphics, String name, String detail, boolean alive, int x, int y, int width) {
		journal.text(graphics, journal.fit(name, width), x, y + 1, alive ? Look.INK : Look.FAINT);
		journal.text(graphics, journal.fit(detail, width), x, y + 10, Look.FAINT);
	}

	private void details(GuiGraphicsExtractor graphics, AdventurerView.Person person, int x, int y, int bottom, int width) {
		journal.heading(graphics, person.name(), x, y + 1, width);
		y += 16;
		LivingEntity body = Minecraft.getInstance().level != null
			&& Minecraft.getInstance().level.getEntity(person.entityId()) instanceof LivingEntity living ? living : null;
		int fx = body == null ? x : x + PORTRAIT + 6;
		if (body != null) {
			graphics.fill(x, y, x + PORTRAIT, y + 54, Look.HIGHLIGHT);
			graphics.outline(x, y, PORTRAIT, 54, Look.FAINT);
			JournalScreen.portrait(graphics, x, y, body);
		}
		int fw = width - (fx - x);
		int fy = journal.lines(graphics, JournalScreen.capital(person.people()) + (person.age().isEmpty() ? "" : ", " + person.age()), fx, y, fw, Look.FAINT) + 3;
		if (!person.alive()) {
			fy = journal.lines(graphics, "Dead", fx, fy, fw, Look.BAD) + 1;
		} else if (!person.mood().isEmpty()) {
			fy = journal.lines(graphics, "Seems " + person.mood(), fx, fy, fw, Look.INK) + 1;
		} else if (!person.direction().isEmpty()) {
			fy = journal.lines(graphics, "Home is " + person.direction(), fx, fy, fw, Look.INK) + 1;
		}
		fy = journal.lines(graphics, person.met(), fx, fy, fw, Look.FAINT);
		y = body == null ? fy + 6 : Math.max(fy + 4, y + 59);
		journal.text(graphics, person.rank().title(), x, y, color(person));
		bar(graphics, person.friendship(), x + width - 60, y + 2, 60);
		y += 14;
		if (!person.family().isEmpty()) {
			bottom -= 18;
			journal.button(graphics, "Family", x + width - 60, bottom + 4, 60, () -> family = true);
		}
		if (!person.likes().isEmpty()) {
			y = section(graphics, "Likes", List.of(JournalScreen.capital(person.likes())), x, y, bottom, width);
		}
		y = section(graphics, "Remembers", person.memories(), x, y, bottom, width);
		y = section(graphics, "Close to them", person.ties(), x, y, bottom, width);
		if (person.alive() && (person.likes().isEmpty() || person.ties().isEmpty()) && y + 18 <= bottom) {
			journal.lines(graphics, "Ask them about themselves to learn more.", x, y, width, Look.FAINT);
		}
	}

	/** Leaves out what does not fit. */
	private int section(GuiGraphicsExtractor graphics, String title, List<String> lines, int x, int y, int bottom, int width) {
		if (lines.isEmpty() || y + 20 > bottom) {
			return y;
		}
		journal.text(graphics, title, x, y, Look.GOLD);
		y += 10;
		for (String line : lines) {
			if (y + journal.height(line, width) > bottom) {
				break;
			}
			y = journal.lines(graphics, line, x, y, width, Look.INK) + 1;
		}
		return y + 3;
	}

	/** Grows to the right for friends and to the left for enemies. */
	private static void bar(GuiGraphicsExtractor graphics, int friendship, int x, int y, int width) {
		int middle = x + width / 2;
		int reach = Math.round(friendship / (float) Regard.LIMIT * width / 2);
		graphics.fill(x, y, x + width, y + 4, Look.BAR_BACK);
		graphics.fill(Math.min(middle, middle + reach), y, Math.max(middle, middle + reach), y + 4, reach < 0 ? Look.BAD : Look.GOOD);
		graphics.fill(middle, y - 1, middle + 1, y + 5, Look.FAINT);
	}

	private static int color(AdventurerView.Person person) {
		return switch (person.rank()) {
			case HATED, DISLIKED -> Look.BAD;
			case ACQUAINTANCE -> Look.FAINT;
			default -> Look.GOOD;
		};
	}
}
