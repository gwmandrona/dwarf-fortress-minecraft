package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.guide.Guide;
import io.github.gwmandrona.dfworlds.guide.GuideBook;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;

/** The guide book: a tab for each chapter, its topics on the left, and the text of one on the right. */
final class GuideScreen extends StoneScreen {
	private static final int LINE = 9;
	private static final int ROW = 16;
	private static final int INDENT = 8;
	/** Between two paragraphs, and between two entries of a list. */
	private static final int GAP = 5, SMALL_GAP = 2;
	private static final int BUTTON = 16;

	/** @param y from the top of the text */
	private record Line(FormattedCharSequence words, int y, boolean indented, boolean point) {
	}

	/** Where the book was closed. */
	private static int chapter;
	private static int topic;
	private static int page;

	private final Guide guide = Guide.book();
	private final List<ItemStack> icons = guide.chapters().stream()
		.map(each -> new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(each.icon())))).toList();
	/** The chosen topic, broken into pages that fit. */
	private List<List<Line>> pages = List.of();

	private GuideScreen() {
		super(Component.literal("The Adventurer's Guide"));
	}

	static void register() {
		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (!level.isClientSide() || !GuideBook.isGuide(player.getItemInHand(hand))) {
				return InteractionResult.PASS;
			}
			Minecraft.getInstance().gui.setScreen(new GuideScreen());
			return InteractionResult.SUCCESS;
		});
	}

	@Override
	protected void init() {
		super.init();
		pages = lay(topics().get(topic));
		page = Math.min(page, pages.size() - 1);
	}

	private List<Guide.Topic> topics() {
		return guide.chapters().get(chapter).topics();
	}

	private void open(int newChapter, int newTopic, boolean atEnd) {
		chapter = newChapter;
		topic = newTopic;
		pages = lay(topics().get(topic));
		page = atEnd ? pages.size() - 1 : 0;
		rustle();
	}

	private void rustle() {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN));
	}

	/** The open topic and page, for tests. */
	String shown() {
		return topics().get(topic).title() + " " + (page + 1);
	}

	/** Goes one page on or back, also into the next topic or chapter. */
	private void turn(int way) {
		if (!canTurn(way)) {
			return;
		}
		if (page + way >= 0 && page + way < pages.size()) {
			page += way;
			rustle();
		} else if (topic + way >= 0 && topic + way < topics().size()) {
			open(chapter, topic + way, way < 0);
		} else {
			open(chapter + way, way > 0 ? 0 : guide.chapters().get(chapter - 1).topics().size() - 1, way < 0);
		}
	}

	private boolean canTurn(int way) {
		return way < 0 ? chapter > 0 || topic > 0 || page > 0
			: chapter < guide.chapters().size() - 1 || topic < topics().size() - 1 || page < pages.size() - 1;
	}

	private List<List<Line>> lay(Guide.Topic shown) {
		int height = Look.HEIGHT - 2 * MARGIN - 18 - BUTTON - 4;
		List<List<Line>> laid = new ArrayList<>();
		List<Line> current = new ArrayList<>();
		int y = 0;
		boolean afterPoint = false;
		for (Guide.Paragraph paragraph : shown.paragraphs()) {
			List<FormattedCharSequence> lines = font.split(Component.literal(paragraph.with(GuideScreen::key)), PAGE - (paragraph.point() ? INDENT : 0));
			if (!current.isEmpty()) {
				y += paragraph.point() && afterPoint ? SMALL_GAP : GAP;
				// A paragraph stays in one piece if it can.
				if (y + lines.size() * LINE > height) {
					laid.add(current);
					current = new ArrayList<>();
					y = 0;
				}
			}
			for (int i = 0; i < lines.size(); i++) {
				if (y + LINE > height) {
					laid.add(current);
					current = new ArrayList<>();
					y = 0;
				}
				current.add(new Line(lines.get(i), y, paragraph.point(), paragraph.point() && i == 0));
				y += LINE;
			}
			afterPoint = paragraph.point();
		}
		laid.add(current);
		return laid;
	}

	private static String key(String name) {
		KeyMapping key = switch (name) {
			case "journal" -> DfWorldsClient.journalKey();
			case "legends" -> DfWorldsClient.legendsKey();
			case "map" -> AdventurerHud.mapKey();
			case "compass" -> AdventurerHud.compassKey();
			case "hud" -> AdventurerHud.hudKey();
			default -> throw new IllegalArgumentException("No key is called " + name);
		};
		return key.getTranslatedKeyMessage().getString();
	}

	@Override
	protected void draw(GuiGraphicsExtractor graphics) {
		tabs(graphics, false);
		Look.panel(graphics, left, top, true);
		tabs(graphics, true);

		int x = left + MARGIN, right = left + Look.WIDTH / 2 + 8, y = top + MARGIN + 1;
		heading(graphics, guide.chapters().get(chapter).title(), x, y, PAGE);
		y += 18;
		for (int i = 0; i < topics().size(); i++) {
			int index = i;
			if (i == topic) {
				graphics.fill(x - 3, y - 4, x + PAGE + 3, y + ROW - 4, Look.HIGHLIGHT);
			}
			boolean pointed = hovered(graphics, x - 3, y - 4, PAGE + 6, ROW);
			text(graphics, topics().get(i).title(), x, y, i == topic || pointed ? Look.GOLD : Look.INK);
			clickable(x - 3, y - 4, PAGE + 6, ROW, () -> open(chapter, index, false));
			y += ROW;
		}

		y = top + MARGIN + 1;
		heading(graphics, topics().get(topic).title(), right, y, PAGE);
		y += 17;
		for (Line line : pages.get(page)) {
			if (line.point()) {
				graphics.fill(right + 1, y + line.y() + 3, right + 4, y + line.y() + 6, Look.GOLD);
			}
			graphics.text(font, line.words(), right + (line.indented() ? INDENT : 0), y + line.y(), Look.INK, true);
		}
		int bottom = top + Look.HEIGHT - MARGIN - BUTTON;
		if (canTurn(-1)) {
			button(graphics, "<", right, bottom, BUTTON, () -> turn(-1));
		}
		if (canTurn(1)) {
			button(graphics, ">", right + PAGE - BUTTON, bottom, BUTTON, () -> turn(1));
		}
		if (pages.size() > 1) {
			String count = page + 1 + " / " + pages.size();
			text(graphics, count, right + (PAGE - font.width(count)) / 2, bottom + 4, Look.FAINT);
		}
	}

	private void tabs(GuiGraphicsExtractor graphics, boolean selected) {
		for (int i = 0; i < icons.size(); i++) {
			if ((i == chapter) == selected) {
				int index = i;
				tab(graphics, i, icons.size(), guide.chapters().get(i).title(), icons.get(i), selected, () -> open(index, 0, false));
			}
		}
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		turn(-(int) Math.signum(scrollY));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isLeft() || event.isRight()) {
			turn(event.isLeft() ? -1 : 1);
			return true;
		}
		return super.keyPressed(event);
	}
}
