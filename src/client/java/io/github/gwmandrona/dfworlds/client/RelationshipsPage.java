package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.archive.Ref;
import io.github.gwmandrona.dfworlds.archive.Shelf;
import io.github.gwmandrona.dfworlds.society.Lineage;
import io.github.gwmandrona.dfworlds.society.Regard;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.LivingEntity;

/** The journal's page about the people the player has met, and what each of them thinks of the player. */
final class RelationshipsPage {
	private static final int ROW = 27;
	private static final int PORTRAIT = 40;
	private static final int CELL = 20, COLUMNS = 3;

	private final JournalScreen journal;
	private int chosen = -1;
	/** True while a family tree is open. */
	private boolean family;

	RelationshipsPage(JournalScreen journal) {
		this.journal = journal;
	}

	/** @param scroll how many people are scrolled away */
	void draw(GuiGraphicsExtractor graphics, List<AdventurerView.Person> people, int scroll, int x, int right, int y, int bottom, int width) {
		if (isSpread(people)) {
			tree(graphics, shown(people), x, y, bottom, right + width - x);
			return;
		}
		journal.heading(graphics, "Relationships", x, y + 1, width);
		int row = y + 18;
		if (people.isEmpty()) {
			journal.lines(graphics, "You know nobody yet. Talk to people in the towns, and come back to them. Gifts and kept promises make friends.",
				x, row, width, Look.FAINT);
			return;
		}
		AdventurerView.Person shown = shown(people);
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
		details(graphics, shown, right, y, bottom, width);
	}

	/** True while a family tree takes up both pages. */
	boolean isSpread(List<AdventurerView.Person> people) {
		return family && !people.isEmpty() && !shown(people).family().isEmpty();
	}

	private AdventurerView.Person shown(List<AdventurerView.Person> people) {
		return people.stream().filter(p -> p.figureId() == chosen).findFirst().orElse(people.getFirst());
	}

	/** The oldest generation on top, and the person themselves on a lighter field among their brothers and sisters. */
	private void tree(GuiGraphicsExtractor graphics, AdventurerView.Person person, int x, int y, int bottom, int width) {
		journal.heading(graphics, "The family of " + person.name(), x, y + 1, width);
		y += 17;
		int cell = width / COLUMNS;
		Lineage.Relative self = new Lineage.Relative(0, person.name(), "", person.age(), person.alive());
		boolean above = false;
		for (int generation = 2; generation >= -1; generation--) {
			int level = generation;
			List<Lineage.Relative> all = Stream.concat(level == 0 ? Stream.of(self) : Stream.empty(), person.family().stream().filter(r -> r.generation() == level)).limit(2 * COLUMNS).toList();
			if (all.isEmpty()) continue;
			if (above) {
				graphics.fill(x + width / 2, y - 1, x + width / 2 + 1, y + 4, Look.GOLD);
				y += 5;
			}
			above = true;
			for (int i = 0; i < all.size(); i++) {
				int row = i / COLUMNS, inRow = Math.min(COLUMNS, all.size() - row * COLUMNS);
				int cx = x + (width - inRow * cell) / 2 + i % COLUMNS * cell, cy = y + row * CELL;
				if (all.get(i) == self) graphics.fill(cx, cy - 1, cx + cell - 2, cy + CELL - 2, Look.HIGHLIGHT);
				cell(graphics, all.get(i), cx + 2, cy, cell - 5);
			}
			y += (all.size() + COLUMNS - 1) / COLUMNS * CELL;
		}
		journal.button(graphics, "Back", x + width - 50, bottom - 16, 50, () -> family = false);
	}

	private void cell(GuiGraphicsExtractor graphics, Lineage.Relative who, int x, int y, int width) {
		String between = who.relation().isEmpty() || who.detail().isEmpty() ? "" : ", ", detail = who.relation() + between + who.detail();
		// Without room for their work, their age has to do.
		if (!journal.fit(detail, width).equals(detail)) detail = who.relation() + between + who.detail().substring(who.detail().lastIndexOf(' ') + 1);
		journal.text(graphics, journal.fit(who.name(), width), x, y, who.alive() ? Look.INK : Look.FAINT);
		journal.text(graphics, journal.fit(detail, width), x, y + 9, Look.FAINT);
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
		bottom -= 18;
		journal.button(graphics, "Legends", x, bottom + 4, 60, () -> LibraryScreen.open(Shelf.PEOPLE, new Ref(Ref.Kind.FIGURE, person.figureId())));
		if (!person.family().isEmpty()) {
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
