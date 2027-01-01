package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.ui.RealmPayloads;
import io.github.gwmandrona.dfworlds.ui.RealmView;
import java.util.List;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * A page of the journal that the server writes. One is about the player's land and throne: who they are and how the realm fares on the
 * left, each town on the right. Others are about their faith, with what they know of
 * others on the right, and about their jobs.
 */
final class RealmPage {
	private static final int GAP = 8;

	private final JournalScreen journal;
	private final String title;
	private final Function<String, CustomPacketPayload> ask;
	/** Null until the server has answered. */
	private RealmView view;
	/** What was clicked and needs a second click, or an empty string. */
	private String sure = "";

	/** @param ask what to send for the page, or for something that was clicked on it */
	RealmPage(JournalScreen journal, String title, Function<String, CustomPacketPayload> ask) {
		this.journal = journal;
		this.title = title;
		this.ask = ask;
	}

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(RealmPayloads.Show.TYPE, (show, context) -> {
			if (context.client().gui.screen() instanceof JournalScreen open) {
				open.realm().view = show.view();
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(RealmPayloads.ShowFaith.TYPE, (show, context) -> {
			if (context.client().gui.screen() instanceof JournalScreen open) {
				open.faith().view = show.view();
				open.setTemples(show.temples());
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(RealmPayloads.ShowWork.TYPE, (show, context) -> {
			if (context.client().gui.screen() instanceof JournalScreen open) {
				open.work().view = show.view();
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(RealmPayloads.ShowGuilds.TYPE, (show, context) -> {
			if (context.client().gui.screen() instanceof JournalScreen open) {
				open.guilds().view = show.view();
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(RealmPayloads.ShowDoom.TYPE, (show, context) -> {
			if (context.client().gui.screen() instanceof JournalScreen open) {
				open.threat().view = show.view();
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(RealmPayloads.ShowHomes.TYPE, (show, context) -> {
			if (context.client().gui.screen() instanceof JournalScreen open) {
				open.homes().view = show.view();
			}
		});
	}

	void refresh() {
		sure = "";
		send("");
	}

	private void send(String action) {
		CustomPacketPayload message = ask.apply(action);
		if (ClientPlayNetworking.canSend(message.type())) {
			ClientPlayNetworking.send(message);
		}
	}

	/** How many lines there are to scroll through on the left. */
	int rows() {
		return view == null ? 1 : view.rows().size();
	}

	int towns() {
		return view == null ? 1 : view.towns().size();
	}

	void draw(GuiGraphicsExtractor graphics, int scroll, int townScroll, int left, int right, int top, int bottom, int width) {
		if (view == null) {
			journal.heading(graphics, title, left, top + 1, width);
			return;
		}
		column(graphics, view.rows(), scroll, left, top, bottom, width);
		column(graphics, view.towns(), townScroll, right, top, bottom, width);
	}

	private void column(GuiGraphicsExtractor graphics, List<RealmView.Row> rows, int scroll, int x, int top, int bottom, int width) {
		int y = top + 1;
		for (RealmView.Row row : rows.subList(Math.min(scroll, rows.size()), rows.size())) {
			boolean heading = row.look() == RealmView.Look.HEADING;
			if (heading && y > top + 1) {
				y += 4;
			}
			int words = heading ? 15 : row.text().isEmpty() ? 0 : journal.height(row.text(), width) + 2;
			// Next to the words where there is room, which keeps the page short.
			int start = heading || row.text().isEmpty() ? width : journal.widthOf(row.text()) + GAP;
			boolean beside = !row.buttons().isEmpty() && start + breadth(row) <= width;
			if (y + words + (beside ? 0 : buttons(null, row, x, 0, width)) > bottom) {
				journal.text(graphics, "...", x + width - 8, bottom - 8, Look.GOLD);
				return;
			}
			if (heading) {
				journal.heading(graphics, row.text(), x, y, width);
			} else if (!row.text().isEmpty()) {
				journal.lines(graphics, row.text(), x, y, width, switch (row.look()) {
					case HEADING, PLAIN -> Look.INK;
					case FAINT -> Look.FAINT;
					case GOOD -> Look.GOOD;
					case BAD -> Look.BAD;
				});
			}
			if (beside) {
				buttons(graphics, row, x + start, y, width - start);
				y += words + 2;
			} else {
				y += words;
				y += buttons(graphics, row, x, y, width);
			}
		}
	}

	private String label(RealmView.Button button) {
		return button.grave() && sure.equals(button.action()) ? "Are you sure?" : button.label();
	}

	/** How wide the buttons of a row are side by side. */
	private int breadth(RealmView.Row row) {
		return row.buttons().stream().mapToInt(button -> journal.widthOf(label(button)) + GAP).sum() - GAP;
	}

	/** Draws them as words side by side, in as many lines as it takes. Gives the height. @param graphics null to only measure */
	private int buttons(GuiGraphicsExtractor graphics, RealmView.Row row, int x, int y, int width) {
		if (row.buttons().isEmpty()) {
			return 0;
		}
		int at = 0, down = 0;
		for (RealmView.Button button : row.buttons()) {
			boolean asked = button.grave() && sure.equals(button.action());
			String label = label(button);
			int size = journal.widthOf(label);
			if (at > 0 && at + size > width) {
				at = 0;
				down += 11;
			}
			if (graphics != null) {
				draw(graphics, button, label, asked, x + at, y + down, size);
			}
			at += size + GAP;
		}
		return down + 13;
	}

	private void draw(GuiGraphicsExtractor graphics, RealmView.Button button, String label, boolean asked, int x, int y, int size) {
		boolean hovered = StoneScreen.hovered(graphics, x - 2, y - 1, size + 4, 11);
		journal.text(graphics, label, x, y, !button.enabled() ? Look.FAINT : asked ? Look.BAD : hovered ? Look.INK : Look.GOLD);
		if (!button.enabled()) {
			// Struck through, because faint words are only words elsewhere on this page.
			graphics.fill(x, y + 4, x + size, y + 5, Look.FAINT);
		}
		if (hovered && !button.hint().isEmpty()) {
			graphics.setTooltipForNextFrame(journal.getFont().split(Component.literal(button.hint()), 180), graphics.mouseX(), graphics.mouseY());
		}
		if (!button.enabled()) {
			return;
		}
		journal.clickable(x - 2, y - 1, size + 4, 11, () -> {
			if (button.grave() && !asked) {
				sure = button.action();
				return;
			}
			sure = "";
			send(button.action());
		});
	}
}
