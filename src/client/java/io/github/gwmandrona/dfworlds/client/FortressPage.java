package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.fortress.Job;
import io.github.gwmandrona.dfworlds.ui.FortressPayloads;
import io.github.gwmandrona.dfworlds.ui.FortressView;
import io.github.gwmandrona.dfworlds.ui.MarkingPayloads;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** The journal's page about the player's own fortress: what it has, what it needs, and who does what. */
final class FortressPage {
	private static final int ROW = 36;
	/** Ticks between two looks at how things are. */
	private static final int REFRESH = 60;
	private static final int JOB = 76;

	private final JournalScreen journal;
	/** Null until the server has answered. */
	private FortressView view;
	private int age;
	/** What the right page can show: who does what, what there is to dig and build, and what is agreed with traders. */
	private enum Side { SETTLERS, ORDERS, TRADE }

	private Side side = Side.SETTLERS;

	FortressPage(JournalScreen journal) {
		this.journal = journal;
	}

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(FortressPayloads.Show.TYPE, (show, context) -> {
			if (context.client().gui.screen() instanceof JournalScreen open) {
				open.fortress().view = show.view();
			}
		});
	}

	void refresh() {
		age = 0;
		if (ClientPlayNetworking.canSend(FortressPayloads.Ask.TYPE)) {
			ClientPlayNetworking.send(new FortressPayloads.Ask());
		}
	}

	void tick() {
		if (++age >= REFRESH) {
			refresh();
		}
	}

	int rows() {
		return view == null ? 1 : switch (side) {
			case SETTLERS -> view.settlers().size();
			case ORDERS -> view.orders().size();
			case TRADE -> view.deals().size();
		};
	}

	/** @param scroll how many settlers are scrolled away */
	void draw(GuiGraphicsExtractor graphics, int scroll, int x, int right, int y, int bottom, int width) {
		if (view == null) {
			journal.heading(graphics, "Your fortress", x, y + 1, width);
			return;
		}
		if (!view.exists()) {
			howTo(graphics, x, right, y, width);
			return;
		}
		place(graphics, x, y, bottom, width);
		if (!view.near()) side = Side.SETTLERS;
		switch (side) {
			case SETTLERS -> settlers(graphics, scroll, right, y, bottom, width);
			case ORDERS -> orders(graphics, scroll, right, y, bottom, width);
			case TRADE -> deals(graphics, scroll, right, y, bottom, width);
		}
		if (!view.near()) return;
		// The other two, beside the heading.
		int end = right + width;
		for (Side other : List.of(Side.TRADE, Side.ORDERS, Side.SETTLERS)) {
			if (other == side) continue;
			String word = JournalScreen.capital(other.name().toLowerCase(Locale.ROOT));
			end -= journal.widthOf(word);
			word(graphics, word, end, y + 1, () -> turnTo(other));
			end -= 8;
		}
	}

	private void turnTo(Side which) {
		side = which;
		journal.scrollToTop();
	}

	void showOrders() { turnTo(Side.ORDERS); }
	void showTrade() { turnTo(Side.TRADE); }

	private void deals(GuiGraphicsExtractor graphics, int scroll, int x, int y, int bottom, int width) {
		journal.heading(graphics, "Trade", x, y + 1, width);
		int row = y + 17;
		if (view.deals().isEmpty()) {
			row = journal.lines(graphics, "You can agree with traders on what to exchange each time they come.", x, row, width, Look.INK) + 5;
			row = journal.lines(graphics, "Talk to the leader of a caravan while it rests by your bell.", x, row, width, Look.INK) + 5;
			journal.lines(graphics, "Your settlers hand over the goods from the stores. If they are missing two times in a row, the deal is off.", x, row, width, Look.FAINT);
			return;
		}
		for (FortressView.Order each : view.deals().subList(Math.min(scroll, view.deals().size() - 1), view.deals().size())) {
			int height = journal.height(each.title(), width) + 14;
			if (row + height > bottom - 14) {
				journal.text(graphics, "...", x + width - 8, bottom - 21, Look.GOLD);
				break;
			}
			row = journal.lines(graphics, each.title(), x, row, width, Look.INK);
			int buttons = view.commands() ? 24 : 0;
			journal.text(graphics, journal.fit(each.note(), width - buttons), x, row, each.stuck() ? Look.BAD : Look.FAINT);
			if (!journal.fit(each.note(), width - buttons).equals(each.note()) && StoneScreen.hovered(graphics, x, row - 1, width - buttons, 10)) {
				graphics.setTooltipForNextFrame(Component.literal(each.note()), graphics.mouseX(), graphics.mouseY());
			}
			if (view.commands()) word(graphics, "End", x + width - journal.widthOf("End"), row, () -> ClientPlayNetworking.send(new FortressPayloads.EndDeal(each.id())));
			row += 15;
		}
		journal.text(graphics, view.deals().size() + " of at most " + view.mostDeals() + " deals", x, bottom - 9, Look.FAINT);
	}

	private void orders(GuiGraphicsExtractor graphics, int scroll, int x, int y, int bottom, int width) {
		journal.heading(graphics, "Orders", x, y + 1, width);
		int row = y + 17, end = view.commands() ? bottom - 20 : bottom;
		if (view.orders().isEmpty()) {
			row = journal.lines(graphics, "Your settlers can dig, build and fell trees for you.", x, row, width, Look.INK) + 5;
			row = journal.lines(graphics, "Hold a marking rod and click two corners. Then say what to do there, and with what.", x, row, width, Look.INK) + 5;
			journal.lines(graphics, "Miners dig, masons build with stone, carpenters with wood. They take it from the stores, and never touch what you built.", x, row, width, Look.FAINT);
		}
		for (FortressView.Order each : view.orders().subList(Math.min(scroll, Math.max(0, view.orders().size() - 1)), view.orders().size())) {
			if (row + 24 > end) {
				journal.text(graphics, "...", x + width - 8, end - 7, Look.GOLD);
				break;
			}
			journal.text(graphics, journal.fit(each.title(), width), x, row, Look.INK);
			int buttons = !view.commands() ? 0 : each == view.orders().getFirst() ? 36 : 66;
			journal.text(graphics, journal.fit(each.note(), width - buttons), x, row + 11, each.stuck() ? Look.BAD : Look.FAINT);
			if (each.stuck() && StoneScreen.hovered(graphics, x, row + 10, width - buttons, 10)) {
				graphics.setTooltipForNextFrame(Component.literal(each.note()), graphics.mouseX(), graphics.mouseY());
			}
			if (view.commands()) {
				if (each != view.orders().getFirst()) word(graphics, "First", x + width - 62, row + 11, () -> change(each, false));
				word(graphics, "Cancel", x + width - 32, row + 11, () -> change(each, true));
			}
			row += 27;
		}
		if (view.commands()) journal.button(graphics, "Take a marking rod", x, bottom - 16, width, () -> ClientPlayNetworking.send(new MarkingPayloads.TakeRod()));
	}

	private void word(GuiGraphicsExtractor graphics, String word, int x, int y, Runnable action) {
		journal.text(graphics, word, x, y, StoneScreen.hovered(graphics, x, y - 1, journal.widthOf(word), 10) ? Look.INK : Look.GOLD);
		journal.clickable(x, y - 1, journal.widthOf(word), 10, action);
	}

	private static void change(FortressView.Order order, boolean cancel) {
		ClientPlayNetworking.send(new MarkingPayloads.Change(order.id(), cancel));
	}

	private void howTo(GuiGraphicsExtractor graphics, int x, int right, int y, int width) {
		journal.heading(graphics, "Your fortress", x, y + 1, width);
		int line = journal.lines(graphics, "You can found a place of your own, and people of this world will come to live there.", x, y + 18, width, Look.INK) + 6;
		line = journal.lines(graphics, "1. Find a spot in the wild, away from other places.", x, line, width, Look.INK) + 3;
		line = journal.lines(graphics, "2. Put down a bell and at least 3 beds.", x, line, width, Look.INK) + 3;
		line = journal.lines(graphics, "3. Ring the bell, and give the place a name.", x, line, width, Look.INK) + 6;
		journal.lines(graphics, "A ruin can be brought back too. That takes 6 beds and a bell in it.", x, line, width, Look.FAINT);
		journal.heading(graphics, "What comes then", right, y + 1, width);
		line = journal.lines(graphics, "Up to 7 settlers come first, one for each bed. More follow when there are free beds and enough food.", right, y + 18, width, Look.INK) + 6;
		line = journal.lines(graphics, "Build it as you like. A closed room is known by what stands in it: a smoker makes a kitchen, a chest makes a storeroom.", right, line, width, Look.INK) + 6;
		journal.lines(graphics, "Here you give each settler their work. Keep some as guards, because others will want what you have.", right, line, width, Look.INK);
	}

	private void place(GuiGraphicsExtractor graphics, int x, int y, int bottom, int width) {
		journal.heading(graphics, view.name(), x, y + 1, width);
		y = journal.lines(graphics, view.standing(), x, y + 16, width, Look.FAINT) + 4;
		if (!view.near()) {
			journal.lines(graphics, view.people() + (view.people() == 1 ? " person lives" : " people live") + " there. Go there to see how it fares, and to give out work. While you are away, time stands still for it.",
				x, y, width, Look.INK);
			return;
		}
		y = fact(graphics, "People", view.people() + ", " + view.guards() + (view.guards() == 1 ? " guard" : " guards"), x, y, width, Look.INK);
		y = fact(graphics, "Beds", Integer.toString(view.beds()), x, y, width, view.beds() < view.people() ? Look.BAD : Look.INK);
		int days = view.foodDays();
		y = fact(graphics, "Food for", days < 0 ? "nobody to feed" : days == 0 ? "less than a day" : days == 1 ? "1 day" : days > 99 ? "99+ days" : days + " days", x, y, width,
			days >= 0 && days < 2 ? Look.BAD : Look.INK) + 3;
		int adviceTop = bottom - journal.height(view.advice(), width) - 1;
		y = section(graphics, "Rooms", view.rooms(), "None yet", x, y, adviceTop - 4, width);
		section(graphics, "Stores", view.stores(), "Empty", x, y, adviceTop - 4, width);
		graphics.fill(x, adviceTop - 4, x + width, adviceTop - 3, Look.GOLD);
		journal.lines(graphics, view.advice(), x, adviceTop, width, Look.INK);
	}

	private int fact(GuiGraphicsExtractor graphics, String what, String value, int x, int y, int width, int color) {
		journal.text(graphics, what, x, y, Look.FAINT);
		journal.text(graphics, value, x + width - journal.widthOf(value), y, color);
		return y + 10;
	}

	/** As many as fit, in one flowing line. */
	private int section(GuiGraphicsExtractor graphics, String title, List<String> items, String none, int x, int y, int bottom, int width) {
		if (y + 19 > bottom) {
			return y;
		}
		journal.text(graphics, title, x, y, Look.GOLD);
		String words = items.isEmpty() ? none : String.join(", ", items);
		int shown = items.size();
		while (shown > 1 && y + 10 + journal.height(words, width) > bottom) {
			words = String.join(", ", items.subList(0, --shown)) + "...";
		}
		return journal.lines(graphics, words, x, y + 10, width, items.isEmpty() ? Look.FAINT : Look.INK) + 3;
	}

	private void settlers(GuiGraphicsExtractor graphics, int scroll, int x, int y, int bottom, int width) {
		journal.heading(graphics, "Settlers", x, y + 1, width);
		int row = y + 17;
		if (view.settlers().isEmpty()) {
			journal.lines(graphics, "Nobody lives here yet.", x, row, width, Look.FAINT);
			return;
		}
		int first = Math.min(scroll, view.settlers().size() - 1);
		for (FortressView.Settler each : view.settlers().subList(first, view.settlers().size())) {
			if (row + ROW - 2 > bottom) {
				journal.text(graphics, "...", x + width - 8, bottom - 7, Look.GOLD);
				break;
			}
			String mood = JournalScreen.capital(each.mood());
			journal.text(graphics, journal.fit(each.name(), width), x, row, Look.INK);
			journal.text(graphics, mood, x + width - journal.widthOf(mood), row + 12, moodColor(each.mood()));
			job(graphics, each, x, row + 10, width);
			row += ROW;
		}
	}

	private void job(GuiGraphicsExtractor graphics, FortressView.Settler settler, int x, int y, int width) {
		if (settler.job() < 0) {
			journal.text(graphics, "Child", x, y + 1, Look.FAINT);
			return;
		}
		Job job = Job.values()[settler.job()];
		if (!settler.office().isEmpty()) {
			journal.text(graphics, settler.office(), x, y + 2, Look.GOLD);
		} else if (view.commands()) {
			boolean over = StoneScreen.hovered(graphics, x, y, JOB, 12);
			graphics.fill(x, y, x + JOB, y + 12, over ? Look.FAINT : Look.HIGHLIGHT);
			Look.arrow(graphics, x + 5, y + 6, -1, Look.GOLD);
			Look.arrow(graphics, x + JOB - 5, y + 6, 1, Look.GOLD);
			journal.text(graphics, job.title(), x + (JOB - journal.widthOf(job.title())) / 2, y + 2, Look.INK);
			// The left half goes back, and the right half goes on.
			journal.clickable(x, y, JOB / 2, 12, () -> assign(settler, job.turn(-1)));
			journal.clickable(x + JOB / 2, y, JOB / 2, 12, () -> assign(settler, job.turn(1)));
			if (over) {
				graphics.setTooltipForNextFrame(Component.literal(job.task() + (settler.skill().isEmpty() ? "" : " Skill: " + settler.skill() + ".")), graphics.mouseX(), graphics.mouseY());
			}
		} else {
			journal.text(graphics, job.title(), x, y + 2, Look.FAINT);
		}
		String note = journal.fit(settler.note(), width);
		journal.text(graphics, note, x, y + 14, settler.stuck() ? Look.BAD : Look.FAINT);
		if (!note.equals(settler.note()) && StoneScreen.hovered(graphics, x, y + 13, width, 10)) {
			graphics.setTooltipForNextFrame(Component.literal(settler.note()), graphics.mouseX(), graphics.mouseY());
		}
	}

	private static void assign(FortressView.Settler settler, Job job) {
		ClientPlayNetworking.send(new FortressPayloads.Assign(settler.figureId(), job.ordinal()));
	}

	private static int moodColor(String mood) {
		return switch (mood) {
			case "miserable", "unhappy" -> Look.BAD;
			case "happy", "elated" -> Look.GOOD;
			default -> Look.FAINT;
		};
	}
}
