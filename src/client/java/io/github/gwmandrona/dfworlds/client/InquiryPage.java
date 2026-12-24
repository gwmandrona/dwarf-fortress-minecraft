package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The journal's page about a villain's trail: who was found out on the left, and what is known about the next one on the right. */
final class InquiryPage {
	private InquiryPage() {
	}

	/** @param scroll how many clues are scrolled away */
	static void draw(JournalScreen journal, GuiGraphicsExtractor graphics, AdventurerView.Inquiry inquiry, int scroll, int x, int right, int y, int bottom, int width) {
		if (inquiry == null) {
			return;
		}
		journal.heading(graphics, "The trail", x, y + 1, width);
		int row = journal.lines(graphics, JournalScreen.capital(inquiry.title()), x, y + 18, width, Look.INK) + 6;
		for (String link : inquiry.links()) {
			row = journal.lines(graphics, link, x, row, width, Look.GOOD) + 4;
		}
		if (!inquiry.motive().isEmpty()) {
			journal.text(graphics, "What it is about", x, row + 2, Look.GOLD);
			row = journal.lines(graphics, inquiry.motive(), x, row + 13, width, Look.INK) + 4;
		}
		journal.text(graphics, inquiry.town(), x, row + 2, Look.GOLD);
		if (!inquiry.direction().isEmpty()) {
			row = journal.lines(graphics, JournalScreen.capital(inquiry.direction()), x, row + 13, width, Look.FAINT) - 11;
		}
		journal.lines(graphics, inquiry.wanted(), x, row + 14, width, Look.INK);

		journal.heading(graphics, "What you know", right, y + 1, width);
		row = y + 18;
		List<String> clues = inquiry.clues();
		if (clues.isEmpty()) {
			row = journal.lines(graphics, "Nothing yet. Ask the people there.", right, row, width, Look.FAINT) + 4;
		}
		int foot = bottom - 58;
		for (String clue : clues.subList(Math.min(scroll, Math.max(0, clues.size() - 1)), clues.size())) {
			if (row + journal.height(clue, width) > foot) {
				journal.text(graphics, "...", right + width - 8, foot - 8, Look.GOLD);
				break;
			}
			row = journal.lines(graphics, clue, right, row, width, Look.INK) + 4;
		}
		journal.text(graphics, "Asked " + inquiry.asked() + " of " + inquiry.people() + " people", right, foot + 2, Look.FAINT);
		journal.lines(graphics, "Talk to people about their work, their gods, what they like and who is close to them. Everything has to fit.", right, foot + 14, width, Look.FAINT);
	}
}
