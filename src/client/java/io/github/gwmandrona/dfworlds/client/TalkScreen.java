package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.social.EntityPortraitWidget;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;

/** Talking to someone. The world stays in view, and the number keys pick a reply. */
public class TalkScreen extends Screen {
	private static final int ABOVE_HOTBAR = 46;
	protected static final int PORTRAIT = 52;

	private final TalkView talk;
	static final double TALKING_DISTANCE = 8;
	private final Consumer<TalkView.Reply> onReply;
	protected int left;
	protected int top;
	protected int panelHeight;

	TalkScreen(TalkView talk, Consumer<TalkView.Reply> onReply) {
		super(Component.literal(talk.speaker()));
		this.talk = talk;
		this.onReply = onReply;
	}

	List<TalkView.Reply> replies() { return talk.replies(); }

	@Override
	protected void init() {
		left = (width - Look.WIDTH) / 2;
		int lines = font.split(Component.literal(talk.words()), textWidth()).size();
		panelHeight = Math.clamp(11 + 23 + lines * 9 + 5 + talk.replies().size() * 11 + 11, Look.TALK_HEIGHT, 2 * Look.TALK_HEIGHT - 30);
		top = Math.max(0, height - panelHeight - ABOVE_HOTBAR);
	}

	private static int textWidth() {
		return Look.WIDTH - PORTRAIT - 30;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** No blur and no dimming, so the speaker stays visible. */
	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
	}

	/** Ends the talk if the speaker dies or is left behind. */
	@Override
	public void tick() {
		if (minecraft.level == null || minecraft.player == null || !isWithinReach()) {
			onClose();
		}
	}

	/** False once the speaker is gone or too far away. */
	protected boolean isWithinReach() {
		Entity speaker = minecraft.level.getEntity(talk.entityId());
		return speaker != null && speaker.isAlive() && minecraft.player.distanceTo(speaker) <= TALKING_DISTANCE;
	}

	private int replyTop() {
		return top + panelHeight - 11 - talk.replies().size() * 11;
	}

	private int replyAt(double x, double y) {
		int index = (int) Math.floor((y - replyTop()) / 11);
		boolean inside = x >= left + 16 + PORTRAIT && x < left + Look.WIDTH - 10 && index >= 0 && index < talk.replies().size();
		return inside ? index : -1;
	}

	/** Picks the reply with this id, as a click would. For tests. Returns false if it is not offered. */
	boolean choose(String id) {
		return talk.replies().stream().filter(r -> r.id().equals(id)).findFirst().map(r -> {
			onReply.accept(r);
			return true;
		}).orElse(false);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		int index = replyAt(event.x(), event.y());
		if (index < 0) {
			return super.mouseClicked(event, doubleClick);
		}
		onReply.accept(talk.replies().get(index));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int index = event.input() - InputConstants.KEY_1;
		if (index >= 0 && index < talk.replies().size()) {
			onReply.accept(talk.replies().get(index));
			return true;
		}
		return super.keyPressed(event);
	}

	/** @param y the top of its frame */
	protected void portrait(GuiGraphicsExtractor graphics, int y) {
		Entity speaker = minecraft.level == null ? null : minecraft.level.getEntity(talk.entityId());
		if (speaker != null) {
			graphics.enableScissor(left + 12, y + 1, left + 10 + PORTRAIT, top + panelHeight - 12);
			EntityPortraitWidget.extractEntityInInventoryFollowsMouse(graphics, left + 12, y + 14, left + 10 + PORTRAIT, y + 114, 46, 0.0625F, speaker);
			graphics.disableScissor();
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		Look.talk(graphics, left, top, panelHeight);
		int y = top + 11;
		graphics.fill(left + 11, y, left + 11 + PORTRAIT, top + panelHeight - 11, Look.HIGHLIGHT);
		graphics.outline(left + 11, y, PORTRAIT, panelHeight - 22, Look.FAINT);
		portrait(graphics, y);
		int x = left + 18 + PORTRAIT;
		int width = textWidth();
		Component name = Component.literal(talk.speaker()).withStyle(Style.EMPTY.withBold(true));
		graphics.text(font, name, x, y, Look.INK, true);
		graphics.text(font, talk.role(), x, y + 10, Look.FAINT, true);
		y += 23;
		for (FormattedCharSequence line : font.split(Component.literal(talk.words()), width)) {
			graphics.text(font, line, x, y, Look.INK, true);
			y += 9;
		}
		int hovered = replyAt(graphics.mouseX(), graphics.mouseY());
		for (int i = 0; i < talk.replies().size(); i++) {
			int rowY = replyTop() + i * 11;
			if (i == hovered) {
				graphics.fill(x - 3, rowY - 2, x + width, rowY + 9, Look.HIGHLIGHT);
			}
			graphics.text(font, i + 1 + ".", x, rowY, Look.GOLD, true);
			graphics.text(font, talk.replies().get(i).text(), x + 12, rowY, i == hovered ? Look.GOOD : Look.INK, true);
		}
	}
}
