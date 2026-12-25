package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.legend.LegendView;
import io.github.gwmandrona.dfworlds.ui.LegendPayloads;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** The journal's page about what people tell of the player, on the left, and what is left of those they were before, on the right. */
final class LegendPage {
	private static final int MOST_STATUES = 3;
	private static final int MOST_BEFORE = 3;
	/** The button and the words above it. */
	private static final int RETIRING = 60;

	private final JournalScreen journal;
	/** Null until the server has answered. */
	private LegendView view;
	/** True once the player clicked to retire. It takes a second click. */
	private boolean sure;

	LegendPage(JournalScreen journal) {
		this.journal = journal;
	}

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(LegendPayloads.Show.TYPE, (show, context) -> {
			if (context.client().gui.screen() instanceof JournalScreen open) {
				open.legend().view = show.legend();
			}
		});
	}

	void refresh() {
		sure = false;
		if (ClientPlayNetworking.canSend(LegendPayloads.Ask.TYPE)) {
			ClientPlayNetworking.send(new LegendPayloads.Ask());
		}
	}

	/** How many deeds there are to scroll through. */
	int rows() {
		return view == null ? 0 : view.deeds().size();
	}

	void draw(GuiGraphicsExtractor graphics, int scroll, int left, int right, int top, int bottom, int width) {
		if (view == null) {
			journal.heading(graphics, "Your legend", left, top + 1, width);
			return;
		}
		journal.heading(graphics, view.name(), left, top + 1, width);
		int y = top + 17;
		if (!view.byname().isEmpty()) {
			y = journal.lines(graphics, view.byname(), left, y, width, Look.GOLD) + 2;
		}
		y = journal.lines(graphics, view.standing(), left, y, width, Look.FAINT) + 5;
		if (view.deeds().isEmpty()) {
			journal.lines(graphics, "Nobody tells of you yet. Slay a beast, defend a town or bring back what was lost, and they will.", left, y, width, Look.INK);
		}
		List<String> deeds = view.deeds().subList(Math.min(scroll, view.deeds().size()), view.deeds().size());
		for (String deed : deeds) {
			if (y + height(deed, width) > bottom) {
				journal.text(graphics, "...", left + width - 8, bottom - 8, Look.GOLD);
				break;
			}
			y = journal.lines(graphics, deed, left, y, width, Look.INK) + 4;
		}

		y = top + 1;
		journal.heading(graphics, "Statues", right, y, width);
		y += 16;
		if (view.statues().isEmpty()) {
			y = journal.lines(graphics, "None yet. Towns put one up for those who did a lot for them.", right, y, width, Look.FAINT);
		}
		for (String town : view.statues().subList(0, Math.min(MOST_STATUES, view.statues().size()))) {
			journal.text(graphics, journal.getFont().plainSubstrByWidth("In " + town, width), right, y, Look.INK);
			y += 10;
		}
		if (view.statues().size() > MOST_STATUES) {
			journal.text(graphics, "and " + (view.statues().size() - MOST_STATUES) + " more", right, y, Look.FAINT);
			y += 10;
		}
		if (!view.before().isEmpty()) {
			y += 6;
			journal.heading(graphics, "Before you", right, y, width);
			y += 15;
			for (LegendView.Past past : view.before().subList(0, Math.min(MOST_BEFORE, view.before().size()))) {
				if (y + 9 + height(past.fate(), width) > bottom - RETIRING) {
					break;
				}
				journal.text(graphics, journal.getFont().plainSubstrByWidth(past.name(), width), right, y, Look.INK);
				y = journal.lines(graphics, past.fate(), right, y + 9, width, Look.FAINT) + 3;
			}
		}
		retiring(graphics, right, bottom, width);
	}

	private void retiring(GuiGraphicsExtractor graphics, int x, int bottom, int width) {
		boolean possible = view.problem().isEmpty();
		String words = !possible ? "You cannot retire now. " + view.problem()
			: sure ? "This cannot be undone. Click again if you are sure." : "Retire, and you live on in a town. Then you play on as someone new.";
		journal.lines(graphics, words, x, bottom - 18 - height(words, width) - 3, width, sure ? Look.BAD : Look.FAINT);
		if (!possible) {
			return;
		}
		journal.button(graphics, sure ? "Yes, retire" : "Retire", x, bottom - 18, width, () -> {
			if (!sure) {
				sure = true;
				return;
			}
			ClientPlayNetworking.send(new LegendPayloads.Retire());
			// Whoever comes next is chosen on a screen of its own.
			Minecraft.getInstance().gui.setScreen(null);
		});
	}

	private int height(String words, int width) {
		return journal.getFont().split(Component.literal(words), width).size() * 9;
	}
}
