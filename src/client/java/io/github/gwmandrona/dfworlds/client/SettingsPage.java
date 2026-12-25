package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.settings.Setting;
import io.github.gwmandrona.dfworlds.settings.SettingsPayloads;
import io.github.gwmandrona.dfworlds.settings.SettingsView;
import java.util.List;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.Difficulty;

/** The journal's page that sets how harsh the world is. Everything on it comes from {@link Setting}. */
final class SettingsPage {
	static final int ROW = 13;
	/** Rows that leave room for the words below. The mouse wheel shows the others. */
	private static final int FITTING = 9;
	private static final int VALUE = 52;
	private static final List<Setting> STRONG = Setting.withStrength();
	private static final int REFRESH = 60;

	private final JournalScreen journal;
	/** Null until the server has answered. */
	private SettingsView view;
	/** The setting that is explained, {@link SettingsPayloads#ALL_DANGERS}, or null while the player has not pointed at any. */
	private Integer shown;
	private int age;
	/** How many rows are scrolled away in each column. */
	private final int[] scrolled = {0, 0};

	SettingsPage(JournalScreen journal) {
		this.journal = journal;
	}

	/** Settings, and the row for all dangers together. */
	private static int rows(Setting.Group group) {
		return (group == Setting.Group.DANGERS ? 1 : 0) + (int) Stream.of(Setting.values()).filter(setting -> setting.group() == group).count();
	}

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(SettingsPayloads.Show.TYPE, (show, context) -> {
			if (context.client().gui.screen() instanceof JournalScreen open) {
				open.settings().view = show.view();
			}
		});
	}

	void refresh() {
		age = 0;
		if (ClientPlayNetworking.canSend(SettingsPayloads.Ask.TYPE)) {
			ClientPlayNetworking.send(new SettingsPayloads.Ask());
		}
	}

	void scroll(boolean dangers, int step) {
		Setting.Group group = dangers ? Setting.Group.DANGERS : Setting.Group.WORLD;
		scrolled[group.ordinal()] = Math.clamp(scrolled[group.ordinal()] + step, 0, Math.max(0, rows(group) - FITTING));
	}

	private void hint(GuiGraphicsExtractor graphics, Setting.Group group, int x, int y, int width) {
		int rows = rows(group), first = scrolled[group.ordinal()];
		if (rows <= FITTING) {
			return;
		}
		String shown = first + 1 + "-" + (first + FITTING) + " of " + rows;
		journal.text(graphics, shown, x + width - journal.widthOf(shown), y, Look.FAINT);
	}

	/** Someone else may change them too. */
	void tick() {
		if (++age >= REFRESH) {
			refresh();
		}
	}

	void draw(GuiGraphicsExtractor graphics, int left, int right, int top, int bottom, int width) {
		journal.heading(graphics, "Dangers", left, top + 1, width);
		journal.heading(graphics, "The world", right, top + 1, width);
		if (view == null) {
			return;
		}
		hint(graphics, Setting.Group.DANGERS, left, top + 1, width);
		hint(graphics, Setting.Group.WORLD, right, top + 1, width);
		int first = top + 17;
		int all = view.allDangers();
		if (scrolled[0] == 0) {
			row(graphics, SettingsPayloads.ALL_DANGERS, "All dangers", all == Setting.MIXED ? "Mixed" : STRONG.getFirst().choices().get(all).label(),
				all, STRONG.getFirst(), left, first, width);
		}
		int[] rows = {1 - scrolled[0], -scrolled[1]};
		for (Setting setting : Setting.values()) {
			int column = setting.group().ordinal(), row = rows[column]++;
			if (row >= 0 && row < FITTING) {
				row(graphics, setting.ordinal(), setting.title(), view.label(setting), view.chosen(setting), setting, column == 0 ? left : right, first + row * ROW, width);
			}
		}
		int below = first + FITTING * ROW + 1;
		graphics.fill(left, below, right + width, below + 1, Look.GOLD);
		explain(graphics, left, below + 6, right + width - left);
	}

	/** @param like has the same choices, of which {@code chosen} is one, or {@link Setting#MIXED} */
	private void row(GuiGraphicsExtractor graphics, int id, String title, String value, int chosen, Setting like, int x, int y, int width) {
		boolean over = StoneScreen.hovered(graphics, x - 2, y, width + 4, ROW);
		if (over) {
			shown = id;
		}
		if (shown != null && shown == id) {
			graphics.fill(x - 2, y, x + width + 2, y + ROW, Look.HIGHLIGHT);
		}
		int words = y + (ROW - 7) / 2;
		journal.text(graphics, title, x, words, Look.INK);
		int at = x + width - VALUE;
		int color = chosen == like.usual() ? Look.INK : Look.GOLD;
		journal.text(graphics, value, at + (VALUE - journal.widthOf(value)) / 2, words, color);
		if (!view.mayChange()) {
			return;
		}
		int last = like.choices().size() - 1;
		// From a mix, the arrows lead to the usual.
		int less = chosen == Setting.MIXED ? like.usual() : chosen - 1, more = chosen == Setting.MIXED ? like.usual() : chosen + 1;
		if (less >= 0) {
			Look.arrow(graphics, at + 2, y + ROW / 2, -1, Look.GOLD);
			journal.clickable(at - 4, y, VALUE / 2 + 4, ROW, () -> pick(id, less));
		}
		if (more <= last) {
			Look.arrow(graphics, at + VALUE - 3, y + ROW / 2, 1, Look.GOLD);
			journal.clickable(at + VALUE / 2, y, VALUE / 2 + 2, ROW, () -> pick(id, more));
		}
	}

	private static void pick(int id, int choice) {
		ClientPlayNetworking.send(new SettingsPayloads.Change(id, choice));
	}

	private void explain(GuiGraphicsExtractor graphics, int x, int y, int width) {
		if (shown == null) {
			y = journal.lines(graphics, "Set how harsh this world is. Point at a setting to read what it does, and turn the mouse wheel to see more of them. Changes count at once, for everyone in this world. "
				+ AdventurerHud.hudKey().getTranslatedKeyMessage().getString() + " picks what your own screen shows during play.",
				x, y, width, Look.INK) + 3;
		} else if (shown == SettingsPayloads.ALL_DANGERS) {
			y = journal.lines(graphics, "Everything in this list at once, except lasting injuries.", x, y, width, Look.INK) + 3;
		} else {
			Setting setting = Setting.values()[shown];
			y = journal.lines(graphics, setting.about(), x, y, width, Look.INK) + 3;
			String usual = setting.hasStrength() || view.chosen(setting) == setting.usual() ? "" : " (Usually: " + setting.choices().get(setting.usual()).label() + ")";
			// A length that only the command can set has no words of its own.
			String effect = setting == Setting.SEASON && Setting.seasonMinutes(view.chosen(setting)) != view.season() ? "Set with the command." : view.choice(setting).effect();
			y = journal.lines(graphics, view.label(setting) + ": " + effect + usual, x, y, width, Look.GOLD) + 3;
		}
		if (!view.mayChange()) {
			journal.lines(graphics, "Only whoever runs this world can change its settings.", x, y, width, Look.FAINT);
		} else if (Minecraft.getInstance().level != null && Minecraft.getInstance().level.getDifficulty() == Difficulty.PEACEFUL
				&& (shown == null || shown == SettingsPayloads.ALL_DANGERS || Setting.values()[shown].hasStrength())) {
			journal.lines(graphics, "On Peaceful difficulty, most enemies stay away whatever you pick here.", x, y, width, Look.FAINT);
		}
	}
}
