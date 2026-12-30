package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.embark.EmbarkPayloads;
import io.github.gwmandrona.dfworlds.embark.Introduction;
import io.github.gwmandrona.dfworlds.guide.Guide;
import io.github.gwmandrona.dfworlds.guide.Walkthrough;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * The journal's page for newcomers: who they are on the left, and what to try first on the right. Once they have done all
 * that, the right side shows where they are on the guide's walkthrough.
 */
final class FirstStepsPage {
	private final JournalScreen journal;
	private boolean asked;
	/** Null until the server has answered. */
	private Introduction introduction;
	/** The step that is explained, or -1 for the first one still to do. */
	private int chosen = -1;
	/** The stage of the walkthrough that is shown, or -1 for the first steps. */
	private int stage = -1;

	FirstStepsPage(JournalScreen journal) {
		this.journal = journal;
	}

	void setIntroduction(Introduction introduction) {
		this.introduction = introduction;
	}

	/** Asks the server again when the page is next shown, because steps may be done by then. */
	void refresh() {
		asked = false;
	}

	void draw(GuiGraphicsExtractor graphics, int left, int right, int top, int bottom, int width) {
		if (!asked) {
			asked = true;
			if (ClientPlayNetworking.canSend(EmbarkPayloads.AskIntroduction.TYPE)) {
				ClientPlayNetworking.send(new EmbarkPayloads.AskIntroduction());
			}
		}
		journal.heading(graphics, "Who you are", left, top + 1, width);
		if (introduction == null) {
			journal.heading(graphics, "First steps", right, top + 1, width);
			return;
		}
		int y = top + 18;
		for (String paragraph : introduction.past()) {
			// Long names can leave no room for the last ones, which matter least.
			if (y + height(paragraph, width) <= bottom) {
				y = journal.lines(graphics, paragraph, left, y, width, y == top + 18 ? Look.INK : Look.FAINT) + 5;
			}
		}

		List<Introduction.Step> steps = introduction.steps();
		Walkthrough.Stage reached = null;
		if (steps.stream().allMatch(Introduction.Step::done)) {
			Walkthrough way = Walkthrough.way();
			int current = way.current(GuideKeys.done());
			if (current != stage) {
				stage = current;
				chosen = -1;
			}
			reached = way.stages().get(current);
			steps = reached.steps().stream().map(step -> new Introduction.Step(step.title(), step.how(), step.isDone(GuideKeys.done()))).toList();
		}
		journal.heading(graphics, reached == null ? "First steps" : "Next: " + reached.title(), right, top + 1, width);
		int next = 0;
		while (next < steps.size() && steps.get(next).done()) {
			next++;
		}
		int shown = chosen >= 0 && chosen < steps.size() ? chosen : next;
		y = top + 18;
		for (int i = 0; i < steps.size(); i++) {
			Introduction.Step step = steps.get(i);
			int index = i;
			int tall = 14 + (i == shown ? height(step.how(), width - 12) + 4 : 0);
			if (i == shown) {
				graphics.fill(right - 3, y - 3, right + width + 3, y + tall - 4, Look.HIGHLIGHT);
			}
			graphics.fill(right, y + 1, right + 6, y + 7, Look.INK);
			graphics.fill(right + 1, y + 2, right + 5, y + 6, step.done() ? Look.GOOD : Look.BAR_BACK);
			journal.text(graphics, step.title(), right + 12, y, i == shown ? Look.GOLD : step.done() ? Look.FAINT : Look.INK);
			if (i == shown) {
				journal.lines(graphics, step.how(), right + 12, y + 11, width - 12, Look.INK);
			}
			journal.clickable(right - 3, y - 3, width + 6, tall, () -> chosen = index);
			y += tall + 1;
		}
		Guide.Page page = reached == null || shown >= steps.size() ? null : Guide.book().page(reached.steps().get(shown).page()).orElse(null);
		journal.button(graphics, page == null ? "Open the guide" : "Read more in the guide", right, bottom - 16, width, () -> GuideScreen.open(page));
		String end = "The guide explains the rest. " + GuideKeys.nameOf("guide") + " opens it at any time.";
		int endY = bottom - 20 - height(end, width);
		if (reached == null && y <= endY) {
			journal.lines(graphics, end, right, endY, width, Look.FAINT);
		}
	}

	private int height(String words, int width) {
		return journal.getFont().split(Component.literal(words), width).size() * 9;
	}
}
