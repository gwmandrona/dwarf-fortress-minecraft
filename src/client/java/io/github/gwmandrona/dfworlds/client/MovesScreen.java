package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.fighting.Fighting;
import io.github.gwmandrona.dfworlds.fighting.FightingPayloads;
import io.github.gwmandrona.dfworlds.fighting.FightingPayloads.Place;
import io.github.gwmandrona.dfworlds.fighting.ManualItem;
import io.github.gwmandrona.dfworlds.fighting.Move;
import io.github.gwmandrona.dfworlds.fighting.Stance;
import io.github.gwmandrona.dfworlds.fighting.Training;
import io.github.gwmandrona.dfworlds.fighting.Weapon;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Where a player picks two moves and a stance for each weapon, and reads about the styles they have heard of. */
final class MovesScreen extends StoneScreen {
	private static final int MARGIN = 14, PAGE = Look.WIDTH / 2 - MARGIN - 9, CELL = 26, ACROSS = 5, ROW = 17, STYLES = 9;

	private Weapon weapon;
	private boolean styles;
	private boolean stances;
	/** What is explained on the right. Each may be null. */
	private Move move;
	private Stance stance;
	private String style = "";
	private int first;

	MovesScreen() {
		super(Component.literal("Moves"));
		Weapon held = net.minecraft.client.Minecraft.getInstance().player == null ? null : Fighting.weaponOf(net.minecraft.client.Minecraft.getInstance().player);
		pick(held != null ? held : Stream.of(Weapon.values()).filter(this::knows).findFirst().orElse(Weapon.SWORD));
	}

	/** For tests, which cannot click. */
	void openForTest(boolean showStyles, Weapon chosen, boolean showStances) {
		styles = showStyles;
		pick(chosen);
		stances = showStances;
		stance = showStances ? sorted(Stance.of(chosen)).getFirst() : null;
	}

	private static Training training() {
		return MovesClient.known().training();
	}

	private boolean knows(Weapon each) {
		return training().moves().stream().anyMatch(m -> m.fits(each));
	}

	private void pick(Weapon next) {
		weapon = next;
		Training.Choice choice = training().choice(next);
		move = choice.first() != null ? choice.first() : moves().getFirst();
		stance = choice.stance() != null ? choice.stance() : sorted(Stance.of(next)).getFirst();
	}

	/** Those that the player knows come first. */
	private List<Move> moves() {
		return Move.of(weapon).stream().sorted(Comparator.comparing(m -> !training().moves().contains(m))).toList();
	}

	private static List<Stance> sorted(List<Stance> all) {
		return all.stream().sorted(Comparator.comparing(s -> !training().stances().contains(s))).toList();
	}

	@Override
	protected void draw(GuiGraphicsExtractor graphics) {
		tab(graphics, 0, 2, "Weapons and moves", new ItemStack(Items.IRON_SWORD), !styles, () -> styles = false);
		tab(graphics, 1, 2, "Styles and masters", new ItemStack(ManualItem.MANUAL), styles, () -> styles = true);
		Look.panel(graphics, left, top, true);
		int x = left + MARGIN, right = left + Look.WIDTH / 2 + 9;
		if (styles) {
			drawStyles(graphics, x, right);
		} else {
			drawWeapons(graphics, x);
			drawMoves(graphics, right);
		}
	}

	// --- Weapons -------------------------------------------------------------------------------------------------------------

	private void drawWeapons(GuiGraphicsExtractor graphics, int x) {
		heading(graphics, weapon == Weapon.FISTS ? "Bare hands" : weapon.title().substring(0, 1).toUpperCase(java.util.Locale.ROOT) + weapon.title().substring(1), x, top + 13, PAGE);
		int y = top + 29;
		for (Weapon each : Weapon.values()) {
			int cx = x + each.ordinal() % ACROSS * CELL, cy = y + each.ordinal() / ACROSS * 21;
			boolean on = each == weapon;
			graphics.fill(cx, cy, cx + 20, cy + 20, hovered(graphics, cx, cy, 20, 20) || on ? Look.HIGHLIGHT : 0x18000000);
			MovesClient.icon(graphics, each, cx + 2, cy + 2);
			if (!knows(each)) {
				graphics.nextStratum();
				graphics.fill(cx, cy, cx + 20, cy + 20, 0x8c303036);
			}
			if (on) {
				graphics.outline(cx, cy, 20, 20, Look.GOLD);
			}
			clickable(cx, cy, 20, 20, () -> pick(each));
		}
		y += 3 * 21 + 6;
		Training.Choice choice = training().choice(weapon);
		y = slot(graphics, x, y, MovesClient.press(false), choice.first() == null ? null : choice.first().title(), choice.first(), null, Place.FIRST);
		y = slot(graphics, x, y, MovesClient.press(true), choice.second() == null ? null : choice.second().title(), choice.second(), null, Place.SECOND);
		slot(graphics, x, y, "Stance", choice.stance() == null ? null : choice.stance().title(), null, choice.stance(), Place.STANCE);
	}

	private int slot(GuiGraphicsExtractor graphics, int x, int y, String label, String title, Move chosen, Stance held, Place place) {
		boolean over = hovered(graphics, x, y, PAGE, 24);
		graphics.fill(x, y, x + PAGE, y + 24, over ? Look.HIGHLIGHT : 0x28000000);
		graphics.outline(x, y, PAGE, 24, Look.BAR_BACK);
		if (chosen != null) {
			MovesClient.icon(graphics, chosen, x + 4, y + 4);
		} else if (held != null) {
			MovesClient.icon(graphics, held, x + 4, y + 4);
		}
		text(graphics, label, x + 25, y + 3, Look.FAINT);
		text(graphics, title == null ? "Nothing" : title, x + 25, y + 13, title == null ? Look.FAINT : Look.INK);
		clickable(x, y, PAGE, 24, () -> {
			stances = place == Place.STANCE;
			if (chosen != null) {
				move = chosen;
			}
			if (held != null) {
				stance = held;
			}
		}, () -> MovesClient.choose(weapon, place, -1));
		if (over && title != null) {
			graphics.setTooltipForNextFrame(Component.literal("Right-click to clear"), graphics.mouseX(), graphics.mouseY());
		}
		return y + 27;
	}

	// --- Moves ---------------------------------------------------------------------------------------------------------------

	private void drawMoves(GuiGraphicsExtractor graphics, int x) {
		int half = (PAGE - 4) / 2;
		button(graphics, "Moves", x, top + 10, half, () -> stances = false);
		button(graphics, "Stances", x + half + 4, top + 10, half, () -> stances = true);
		graphics.outline(stances ? x + half + 4 : x, top + 10, half, 16, Look.GOLD);
		int y = top + 31;
		if (stances) {
			List<Stance> all = sorted(Stance.of(weapon));
			for (int i = 0; i < all.size(); i++) {
				Stance each = all.get(i);
				int cx = x + i % 6 * 22, cy = y + i / 6 * 22;
				cell(graphics, cx, cy, training().stances().contains(each), each == stance, () -> stance = each, each.title());
				MovesClient.icon(graphics, each, cx + 2, cy + 2);
				dim(graphics, cx, cy, training().stances().contains(each));
			}
			explain(graphics, x, y + 22 * ((all.size() + 5) / 6) + 4);
			return;
		}
		List<Move> all = moves();
		for (int i = 0; i < all.size(); i++) {
			Move each = all.get(i);
			int cx = x + i % 6 * 22, cy = y + i / 6 * 22;
			cell(graphics, cx, cy, training().moves().contains(each), each == move, () -> move = each, each.title());
			MovesClient.icon(graphics, each, cx + 2, cy + 2);
			dim(graphics, cx, cy, training().moves().contains(each));
		}
		explain(graphics, x, y + 22 * ((all.size() + 5) / 6) + 4);
	}

	private void cell(GuiGraphicsExtractor graphics, int x, int y, boolean known, boolean on, Runnable action, String title) {
		graphics.fill(x, y, x + 20, y + 20, on || hovered(graphics, x, y, 20, 20) ? Look.HIGHLIGHT : 0x28000000);
		if (on) {
			graphics.outline(x, y, 20, 20, Look.GOLD);
		}
		clickable(x, y, 20, 20, action);
		if (hovered(graphics, x, y, 20, 20)) {
			graphics.setTooltipForNextFrame(Component.literal(known ? title : title + " (not learned)"), graphics.mouseX(), graphics.mouseY());
		}
	}

	private static void dim(GuiGraphicsExtractor graphics, int x, int y, boolean known) {
		if (!known) {
			graphics.fill(x + 1, y + 1, x + 19, y + 19, 0xa0303036);
		}
	}

	private void explain(GuiGraphicsExtractor graphics, int x, int y) {
		int bottom = top + Look.HEIGHT - 30;
		if (stances) {
			boolean known = training().stances().contains(stance);
			text(graphics, stance.title(), x, y, known ? Look.GOLD : Look.FAINT);
			y = lines(graphics, stance.about(), x, y + 12, PAGE, known ? Look.INK : Look.FAINT) + 4;
			if (!known) {
				lines(graphics, source(null, stance), x, y, PAGE, Look.FAINT);
			} else if (training().choice(weapon).stance() != stance) {
				button(graphics, "Fight like this", x, bottom, PAGE, () -> MovesClient.choose(weapon, Place.STANCE, stance.ordinal()));
			} else {
				button(graphics, "Give it up", x, bottom, PAGE, () -> MovesClient.choose(weapon, Place.STANCE, -1));
			}
			return;
		}
		boolean known = training().moves().contains(move);
		text(graphics, move.title(), x, y, known ? Look.GOLD : Look.FAINT);
		for (int i = 0; i < move.cost(); i++) {
			Look.diamond(graphics, x + PAGE - 8 - i * 10, y, Look.GOLD);
		}
		y = lines(graphics, move.about(), x, y + 12, PAGE, known ? Look.INK : Look.FAINT) + 4;
		if (!known) {
			lines(graphics, source(move, null), x, y, PAGE, Look.FAINT);
			return;
		}
		int uses = training().uses().getOrDefault(move, 0), rank = training().rank(move);
		text(graphics, Training.nameOf(rank) + (rank == 0 ? "" : ", +" + (rank * 10) + "%"), x, y, Look.FAINT);
		int next = rank == 0 ? Training.FAMILIAR : Training.MASTERED;
		if (rank < 2) {
			String count = uses + " / " + next;
			text(graphics, count, x + PAGE - font.width(count), y, Look.FAINT);
			graphics.fill(x, y + 11, x + PAGE, y + 13, Look.BAR_BACK);
			graphics.fill(x, y + 11, x + PAGE * Math.min(uses, next) / next, y + 13, Look.GOLD);
		}
		int half = (PAGE - 4) / 2;
		Training.Choice choice = training().choice(weapon);
		button(graphics, choice.first() == move ? "Is first" : "As first", x, bottom, half, () -> MovesClient.choose(weapon, Place.FIRST, move.ordinal()));
		button(graphics, choice.second() == move ? "Is second" : "As second", x + half + 4, bottom, half, () -> MovesClient.choose(weapon, Place.SECOND, move.ordinal()));
	}

	/** How to learn it, as far as the player knows. */
	private String source(Move wanted, Stance held) {
		FightingPayloads.Style from = MovesClient.known().styles().stream().filter(s -> wanted != null ? s.first() == wanted || s.second() == wanted : s.stance() == held).findFirst().orElse(null);
		String words = from != null ? "Part of " + from.title().replaceFirst("^The", "the") + "." : "You have not heard of anybody who teaches it.";
		int reads = wanted == null ? 0 : training().reads().getOrDefault(wanted, 0);
		return wanted != null && wanted.sign() != null && !wanted.weapons().contains(Weapon.SHIELD) ? words + " Or read it " + Training.SEEN_THROUGH + " times in fights" + (reads > 0 ? " (" + reads + " so far)." : ".") : words;
	}

	// --- Styles --------------------------------------------------------------------------------------------------------------

	private void drawStyles(GuiGraphicsExtractor graphics, int x, int right) {
		List<FightingPayloads.Style> all = MovesClient.known().styles();
		heading(graphics, "Styles", x, top + 13, PAGE);
		if (all.isEmpty()) {
			lines(graphics, "You have not heard of any style yet. Ask for rumors in towns.", x, top + 31, PAGE, Look.FAINT);
			return;
		}
		first = Math.clamp(first, 0, Math.max(0, all.size() - STYLES));
		FightingPayloads.Style chosen = all.stream().filter(s -> s.title().equals(style)).findFirst().orElse(all.getFirst());
		int y = top + 28;
		for (FightingPayloads.Style each : all.subList(first, Math.min(all.size(), first + STYLES))) {
			graphics.fill(x - 2, y, x + PAGE + 2, y + ROW, each == chosen ? Look.HIGHLIGHT : hovered(graphics, x, y, PAGE, ROW) ? 0x18ffffff : 0);
			MovesClient.icon(graphics, each.weapon(), x, y);
			text(graphics, Glass.clip(each.title().replaceFirst("^The ", ""), PAGE - 48), x + 20, y + 4, each.teacher().isEmpty() && each.lessons() == 0 ? Look.FAINT : Look.INK);
			for (int i = 0; i < 3; i++) {
				Look.diamond(graphics, x + PAGE - 26 + i * 9, y + 5, i < each.lessons() ? Look.GOLD : Look.BAR_BACK);
			}
			clickable(x, y, PAGE, ROW, () -> style = each.title());
			y += ROW;
		}
		if (all.size() > STYLES) {
			text(graphics, (first + 1) + " to " + Math.min(all.size(), first + STYLES) + " of " + all.size(), x, top + Look.HEIGHT - 19, Look.FAINT);
		}
		drawStyle(graphics, chosen, right);
	}

	private void drawStyle(GuiGraphicsExtractor graphics, FightingPayloads.Style s, int x) {
		heading(graphics, s.title(), x, top + 13, PAGE);
		int y = top + 28;
		boolean[] had = {s.lessons() > 0, s.lessons() > 1, s.lessons() > 2};
		MovesClient.icon(graphics, s.first(), x, y);
		text(graphics, s.first().title(), x + 20, y + 4, had[0] ? Look.GOLD : Look.INK);
		MovesClient.icon(graphics, s.stance(), x, y + 17);
		text(graphics, s.stance().title(), x + 20, y + 21, had[1] ? Look.GOLD : Look.INK);
		MovesClient.icon(graphics, s.second(), x, y + 34);
		text(graphics, s.second().title(), x + 20, y + 38, had[2] ? Look.GOLD : Look.INK);
		y += 55;
		y = lines(graphics, s.task(), x, y, PAGE, s.ready() ? Look.GOOD : Look.GOLD) + 3;
		y = lines(graphics, (s.teacher().isEmpty() ? "From " : s.teacher() + " teaches it in ") + s.where() + ".", x, y, PAGE, Look.INK) + 3;
		int room = (top + Look.HEIGHT - 12 - y) / 9;
		List<net.minecraft.util.FormattedCharSequence> tale = font.split(Component.literal(s.tale()), PAGE);
		for (int i = 0; i < Math.min(room, tale.size()); i++) {
			graphics.text(font, tale.get(i), x, y + i * 9, Look.FAINT, true);
		}
	}

	@Override
	public boolean mouseScrolled(double x, double y, double across, double up) {
		first -= (int) Math.signum(up);
		return true;
	}
}
