package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.guide.Guide;
import io.github.gwmandrona.dfworlds.guide.Search;
import io.github.gwmandrona.dfworlds.guide.Walkthrough;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The guide: what to do next, all pages with a search, and those that have become interesting. */
final class GuideScreen extends StoneScreen {
	enum Tab {
		WALKTHROUGH("Walkthrough", Items.FILLED_MAP), PAGES("All pages", Items.KNOWLEDGE_BOOK), NEW("New", Items.BELL);

		private final String title;
		private final net.minecraft.world.item.Item icon;

		Tab(String title, net.minecraft.world.item.Item icon) {
			this.title = title;
			this.icon = icon;
		}
	}

	private static final int LINE = 9, ROW = 13;
	private static final int SEARCH = 14, HEADER = 21, BUTTON = 16;
	/** The slab grows with the window, between the size of all others and this. */
	private static final int WIDEST = 428, TALLEST = 300;
	private static final int PICTURE = 256;
	private static final int INDENT = 8;
	private static final int PARAGRAPH = 6, POINT = 3;
	private static final int NEWEST = 12;
	private static final Pattern KEY = Pattern.compile("\\{(\\w+)}");

	/** A page that the reader has been on, so they can go back to where they were. */
	private static final class Visit {
		private final Guide.Page page;
		private int scroll;

		private Visit(Guide.Page page) {
			this.page = page;
		}
	}

	private interface Drawing {
		void draw(GuiGraphicsExtractor graphics, int x, int y);
	}

	/** Something on the right side. @param y from the top of the page */
	private record Piece(int y, int height, Drawing drawing) {
	}

	/** A row on the left. @param action null for a title */
	private record Entry(Component words, int indent, int color, boolean chosen, boolean marked, ItemStack icon, String end, Runnable action) {
	}

	/** Where the guide was closed. */
	private static Tab tab = Tab.WALKTHROUGH;
	private static final List<Visit> VISITS = new ArrayList<>();
	private static int at = -1;
	/** The chapter whose pages are listed, or null. */
	private static Guide.Chapter chapter;
	private static String query = "";
	/** The stage of the walkthrough, or -1 for the one that the player is at. */
	private static int stage = -1;

	private final Guide guide = Guide.book();
	private final Walkthrough way = Walkthrough.way();
	private final Guide.Page inFront = GuideKeys.inFront().orElse(null);
	/** Those that were unread when the guide was opened. They stay in the list. */
	private final List<Guide.Page> fresh = guide.pages().filter(GuideKeys::isNew).toList();
	private EditBox search;
	private int slabWidth;
	private int slabHeight;
	private int listWidth;
	private int listScroll;
	private int stageScroll;
	private List<Entry> entries = List.of();
	private List<Piece> pieces = List.of();
	/** What the pieces are made of. They are laid anew when more of it has been opened. */
	private Set<String> laidFor;

	private GuideScreen() {
		super(Component.literal("The Adventurer's Guide"));
	}

	/** @param page null for where the reader was last time */
	static void open(Guide.Page page) {
		if (page != null) {
			tab = Tab.PAGES;
			query = "";
			visit(page);
		}
		Minecraft.getInstance().gui.setScreen(new GuideScreen());
	}

	private static void visit(Guide.Page page) {
		chapter = Guide.book().chapterOf(page);
		if (at >= 0 && VISITS.get(at).page.equals(page)) {
			return;
		}
		VISITS.subList(at + 1, VISITS.size()).clear();
		VISITS.add(new Visit(page));
		at++;
	}

	// --- For tests ---------------------------------------------------------------------------------------------------

	Tab tab() {
		return tab;
	}

	/** The title of the open page. */
	String shown() {
		return page().title();
	}

	List<String> listed() {
		return entries.stream().filter(entry -> entry.action() != null).map(entry -> entry.words().getString()).toList();
	}

	void choose(Tab next) {
		tab = next;
		listScroll = 0;
		refresh();
	}

	/** How far the page can be scrolled. */
	int length() {
		return mostScroll();
	}

	void type(String words) {
		search.setValue(words);
	}

	// --- Going around ------------------------------------------------------------------------------------------------

	@Override
	protected void init() {
		super.init();
		// The border is a pattern of 8 pixels.
		slabWidth = Math.clamp((width - 16) / 8 * 8 + 4, Look.WIDTH, WIDEST);
		slabHeight = Math.clamp((height - Look.TAB - 12) / 8 * 8 + 4, Look.HEIGHT, TALLEST);
		listWidth = slabWidth > 380 ? 128 : 104;
		left = (width - slabWidth) / 2;
		top = (height - slabHeight - Look.TAB + 4) / 2 + Look.TAB - 4;
		search = new EditBox(font, left + MARGIN, top + MARGIN, listWidth, SEARCH, Component.literal("Search"));
		search.setMaxLength(60);
		search.setHint(Component.literal("Search"));
		search.setValue(query);
		search.setResponder(words -> {
			if (!words.equals(query)) {
				query = words;
				listScroll = 0;
				if (tab != Tab.PAGES) {
					tab = Tab.PAGES;
				}
				refresh();
			}
		});
		// Not a renderable widget, because those are drawn before the stone.
		addWidget(search);
		if (at < 0) {
			visit(guide.pages().findFirst().orElseThrow());
		}
		refresh();
		showChosen();
	}

	private Guide.Page page() {
		return VISITS.get(at).page;
	}

	private int stage() {
		return stage >= 0 ? stage : way.current(GuideKeys.done());
	}

	private void refresh() {
		entries = switch (tab) {
			case WALKTHROUGH -> stages();
			case PAGES -> query.isBlank() ? chapters() : found();
			case NEW -> news();
		};
		laidFor = GuideKeys.known();
		if (tab == Tab.WALKTHROUGH) {
			pieces = lay(way.stages().get(stage()));
		} else {
			GuideKeys.read(page());
			pieces = lay(page());
		}
		listScroll = Math.clamp(listScroll, 0, mostListed());
		scrollBy(0);
	}

	/** Moves the list so that the open page is in it. */
	private void showChosen() {
		for (int i = 0; i < entries.size(); i++) {
			if (entries.get(i).chosen() && entries.get(i).action() != null) {
				listScroll = Math.clamp(Math.clamp(listScroll, i - rowsFitting() + 2, Math.max(i - rowsFitting() + 2, i - 1)), 0, mostListed());
			}
		}
	}

	private void go(Guide.Page page) {
		visit(page);
		if (tab == Tab.WALKTHROUGH) {
			choose(Tab.PAGES);
		} else {
			refresh();
		}
		showChosen();
		rustle();
	}

	private void back(int by) {
		if (at + by >= 0 && at + by < VISITS.size()) {
			at += by;
			chapter = guide.chapterOf(page());
			refresh();
			showChosen();
			rustle();
		}
	}

	/** Goes to the next page or the one before, also into another chapter. */
	private void turn(int way) {
		List<Guide.Page> all = guide.pages().toList();
		int next = all.indexOf(page()) + way;
		if (next >= 0 && next < all.size()) {
			go(all.get(next));
		}
	}

	private void rustle() {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN));
	}

	private void follow(String what) {
		String[] parts = what.split(" ");
		switch (parts[0]) {
			case "journal" -> {
				onClose();
				DfWorldsClient.openJournal(JournalScreen.Tab.valueOf(parts[1]));
			}
			case "legends" -> LibraryScreen.open();
			case "screen" -> minecraft.gui.setScreen(new HudScreen());
			case "sounds" -> minecraft.gui.setScreen(new SoundScreen());
			default -> throw new IllegalArgumentException("Nothing is called " + what);
		}
	}

	// --- The left side -----------------------------------------------------------------------------------------------

	private static ItemStack stack(String id) {
		return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)));
	}

	private static Entry title(String words) {
		return new Entry(Component.literal(words), 0, Look.FAINT, false, false, ItemStack.EMPTY, "", null);
	}

	private Entry entry(Guide.Page page, int indent) {
		boolean chosen = page.equals(page());
		return new Entry(Component.literal(page.title()), indent, chosen ? Look.GOLD : Look.INK, chosen, GuideKeys.isNew(page), ItemStack.EMPTY, "", () -> go(page));
	}

	private List<Entry> stages() {
		List<Entry> all = new ArrayList<>();
		Set<String> done = GuideKeys.done();
		for (int i = 0; i < way.stages().size(); i++) {
			Walkthrough.Stage each = way.stages().get(i);
			int index = i;
			long ready = each.steps().stream().filter(step -> step.isDone(done)).count();
			boolean chosen = i == stage(), finished = ready == each.steps().size();
			all.add(new Entry(Component.literal(each.title()), 0, chosen ? Look.GOLD : finished ? Look.FAINT : Look.INK, chosen, false, stack(each.icon()),
				ready + "/" + each.steps().size(), () -> {
					stage = index;
					stageScroll = 0;
					refresh();
					rustle();
				}));
		}
		return all;
	}

	private List<Entry> chapters() {
		List<Entry> all = new ArrayList<>();
		if (inFront != null) {
			all.add(title("In front of you"));
			all.add(entry(inFront, 0));
			all.add(title("Chapters"));
		}
		for (Guide.Chapter each : guide.chapters()) {
			boolean open = each.equals(chapter);
			boolean unread = !open && each.pages().stream().anyMatch(GuideKeys::isNew);
			all.add(new Entry(Component.literal(each.title()), 0, open ? Look.GOLD : Look.INK, false, unread, stack(each.icon()), "", () -> {
				chapter = open ? null : each;
				refresh();
				rustle();
			}));
			if (open) {
				each.pages().forEach(page -> all.add(entry(page, 14)));
			}
		}
		return all;
	}

	private List<Entry> found() {
		List<Guide.Page> found = Search.find(guide, query, GuideKeys.known(), GuideKeys::nameOfThing);
		return found.isEmpty() ? List.of(title("Nothing goes by that.")) : found.stream().map(page -> entry(page, 0)).toList();
	}

	private List<Entry> news() {
		List<Entry> all = new ArrayList<>();
		all.add(title("Met but not read"));
		if (fresh.isEmpty()) {
			all.add(title("Nothing at the moment."));
		}
		fresh.forEach(page -> all.add(entry(page, 0)));
		List<Guide.Page> latest = guide.latest(NEWEST);
		if (!latest.isEmpty()) {
			all.add(title("New in this version"));
			latest.forEach(page -> all.add(entry(page, 0)));
		}
		return all;
	}

	// --- The right side ----------------------------------------------------------------------------------------------

	private int pageWidth() {
		return slabWidth - 2 * MARGIN - listWidth - 18;
	}

	private int pageTop() {
		return top + MARGIN + HEADER;
	}

	private int pageBottom() {
		return top + slabHeight - MARGIN;
	}

	private int fullLength() {
		return pieces.isEmpty() ? 0 : pieces.getLast().y() + pieces.getLast().height();
	}

	private int mostScroll() {
		return Math.max(0, fullLength() - (pageBottom() - pageTop()));
	}

	private int scroll() {
		return tab == Tab.WALKTHROUGH ? stageScroll : VISITS.get(at).scroll;
	}

	private void scrollBy(int pixels) {
		int next = Math.clamp(scroll() + pixels, 0, mostScroll());
		if (tab == Tab.WALKTHROUGH) {
			stageScroll = next;
		} else {
			VISITS.get(at).scroll = next;
		}
	}

	/** Puts one thing below the other. */
	private final class Layout {
		private final List<Piece> laid = new ArrayList<>();
		private int y;

		void add(int gap, int height, Drawing drawing) {
			y += laid.isEmpty() ? 0 : gap;
			laid.add(new Piece(y, height, drawing));
			y += height;
		}

		/** Adds text line by line, so that long paragraphs are only drawn where they can be seen. */
		void text(int gap, Component words, int indent, boolean point) {
			boolean first = true;
			for (FormattedCharSequence line : font.split(words, pageWidth() - indent)) {
				boolean dot = first && point;
				add(first ? gap : 0, LINE, (graphics, x, y) -> {
					if (dot) {
						graphics.fill(x + 1, y + 3, x + 4, y + 6, Look.GOLD);
					}
					graphics.text(font, line, x + indent, y, Look.INK, true);
					links(graphics, line, x + indent, y);
				});
				first = false;
			}
		}
	}

	private List<Piece> lay(Guide.Page page) {
		Layout layout = new Layout();
		boolean lead = true;
		for (Guide.Section section : page.sections()) {
			if (!section.isOpen(GuideKeys.known())) {
				sealed(layout, section.hint());
				continue;
			}
			if (!section.seals().isEmpty()) {
				layout.add(PARAGRAPH + 2, 1, (graphics, x, y) -> graphics.fill(x, y, x + pageWidth(), y + 1, Look.GOLD));
			}
			List<Guide.Block> blocks = section.blocks();
			for (int i = 0; i < blocks.size(); i++) {
				Guide.Block before = i == 0 ? null : blocks.get(i - 1);
				switch (blocks.get(i)) {
					case Guide.Text text -> {
						layout.text(text.point() && before instanceof Guide.Text other && other.point() ? POINT : PARAGRAPH, words(text.words()), text.point() ? INDENT : 0, text.point());
						if (lead) {
							lead = false;
							picture(layout, page);
						}
					}
					case Guide.Row row -> {
						if (!(before instanceof Guide.Row)) {
							int end = i;
							while (end < blocks.size() && blocks.get(end) instanceof Guide.Row) {
								end++;
							}
							rows(layout, blocks.subList(i, end).stream().map(Guide.Row.class::cast).toList());
						}
					}
					case Guide.Recipe recipe -> {
						if (!(before instanceof Guide.Recipe)) {
							int end = i;
							while (end < blocks.size() && blocks.get(end) instanceof Guide.Recipe) {
								end++;
							}
							recipes(layout, blocks.subList(i, end).stream().map(each -> RecipePicture.of(((Guide.Recipe) each).id())).toList());
						}
					}
					case Guide.Open open -> layout.add(PARAGRAPH + 1, BUTTON, (graphics, x, y) -> {
						int wide = Math.min(pageWidth(), font.width(open.label()) + 20);
						boolean over = pointed(graphics, x, y, wide, BUTTON);
						graphics.fill(x, y, x + wide, y + BUTTON, over ? Look.FAINT : Look.HIGHLIGHT);
						graphics.outline(x, y, wide, BUTTON, Look.FAINT);
						text(graphics, open.label(), x + 10, y + 4, Look.INK);
						clickableWithin(pageTop(), pageBottom(), x, y, wide, BUTTON, () -> follow(open.what()));
					});
				}
			}
		}
		// Some room below the last line shows that there is no more.
		layout.add(0, 4, (graphics, x, y) -> {
		});
		return layout.laid;
	}

	private void picture(Layout layout, Guide.Page page) {
		if (page.picture().isEmpty()) {
			return;
		}
		int wide = Math.min(PICTURE, pageWidth() - 2), tall = wide * 9 / 16;
		Identifier texture = Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "textures/guide/" + page.picture() + ".png");
		layout.add(PARAGRAPH + 1, tall + 2, (graphics, x, y) -> {
			int from = x + (pageWidth() - wide) / 2;
			graphics.outline(from - 1, y, wide + 2, tall + 2, Look.GOLD);
			graphics.blit(GuiPipeline.TEXTURED, texture, from, y + 1, 0, 0, wide, tall, wide, tall);
		});
		layout.add(3, LINE, (graphics, x, y) -> text(graphics, page.caption(), x + (pageWidth() - font.width(page.caption())) / 2, y, Look.FAINT));
	}

	private void rows(Layout layout, List<Guide.Row> rows) {
		int widest = rows.stream().mapToInt(row -> font.width(words(row.name()))).max().orElse(0);
		int column = Math.min(widest, pageWidth() * 2 / 5) + 8;
		boolean first = true;
		for (Guide.Row row : rows) {
			List<FormattedCharSequence> name = font.split(words(row.name()).withColor(Look.GOLD), column - 6), words = font.split(words(row.words()), pageWidth() - column);
			int tall = Math.max(name.size(), words.size()) * LINE;
			boolean line = !first;
			layout.add(first ? PARAGRAPH + 1 : POINT + 3, tall, (graphics, x, y) -> {
				if (line) {
					graphics.fill(x, y - 4, x + pageWidth(), y - 3, 0x20ffffff);
				}
				for (int i = 0; i < name.size(); i++) {
					graphics.text(font, name.get(i), x, y + i * LINE, Look.GOLD, true);
				}
				for (int i = 0; i < words.size(); i++) {
					graphics.text(font, words.get(i), x + column, y + i * LINE, Look.INK, true);
					links(graphics, words.get(i), x + column, y + i * LINE);
				}
			});
			first = false;
		}
	}

	/** As many side by side as there is room for. */
	private void recipes(Layout layout, List<RecipePicture> recipes) {
		int next = 0;
		while (next < recipes.size()) {
			int used = 0, tall = 0, from = next;
			while (next < recipes.size() && (next == from || used + recipes.get(next).width() <= pageWidth())) {
				used += cell(recipes.get(next)) + 16;
				tall = Math.max(tall, recipes.get(next).height());
				next++;
			}
			List<RecipePicture> row = recipes.subList(from, next);
			layout.add(PARAGRAPH + 2, tall, (graphics, x, y) -> {
				for (RecipePicture each : row) {
					text(graphics, each.result().getHoverName().getString(), x, y, Look.GOLD);
					each.draw(graphics, x, y, this::item);
					x += cell(each) + 16;
				}
			});
		}
	}

	/** The name above may be wider than the recipe. */
	private int cell(RecipePicture recipe) {
		return Math.max(recipe.width(), font.width(recipe.result().getHoverName()));
	}

	/** Leads to the page about it, if there is another one. */
	private void item(GuiGraphicsExtractor graphics, ItemStack stack, int x, int y) {
		graphics.item(stack, x, y);
		graphics.itemDecorations(font, stack, x, y);
		if (pointed(graphics, x, y, 16, 16)) {
			graphics.setTooltipForNextFrame(font, stack, graphics.mouseX(), graphics.mouseY());
		}
		GuideKeys.pageOf(stack).filter(page -> tab == Tab.WALKTHROUGH || !page.equals(page()))
			.ifPresent(page -> clickableWithin(pageTop(), pageBottom(), x, y, 16, 16, () -> go(page)));
	}

	private void sealed(Layout layout, String hint) {
		List<FormattedCharSequence> lines = font.split(Component.literal(hint), pageWidth() - 30);
		int tall = lines.size() * LINE + 9;
		layout.add(PARAGRAPH + 2, tall, (graphics, x, y) -> {
			graphics.fill(x, y, x + pageWidth(), y + tall, 0x30000000);
			graphics.outline(x, y, pageWidth(), tall, 0x40ffffff);
			// A small padlock.
			int lock = y + tall / 2 - 5;
			graphics.outline(x + 9, lock, 6, 6, Look.FAINT);
			graphics.fill(x + 7, lock + 4, x + 17, lock + 10, Look.GOLD);
			graphics.fill(x + 11, lock + 6, x + 13, lock + 8, Look.BAR_BACK);
			for (int i = 0; i < lines.size(); i++) {
				graphics.text(font, lines.get(i), x + 24, y + 5 + i * LINE, Look.FAINT, true);
			}
		});
	}

	private List<Piece> lay(Walkthrough.Stage shown) {
		Layout layout = new Layout();
		Set<String> done = GuideKeys.done();
		for (Walkthrough.Step step : shown.steps()) {
			boolean ready = step.isDone(done);
			layout.add(9, LINE, (graphics, x, y) -> {
				box(graphics, x, y, ready);
				text(graphics, step.title(), x + 14, y, ready ? Look.FAINT : Look.GOLD);
			});
			for (FormattedCharSequence line : font.split(Component.literal(step.how()), pageWidth() - 14)) {
				layout.add(layout.laid.getLast().height() == LINE + 1 ? 0 : 1, LINE, (graphics, x, y) -> graphics.text(font, line, x + 14, y, ready ? Look.FAINT : Look.INK, true));
			}
			guide.page(step.page()).ifPresent(page -> layout.add(1, LINE, (graphics, x, y) -> {
				FormattedCharSequence line = Component.literal("Read: ").withColor(Look.FAINT).append(link(page.title(), page.id())).getVisualOrderText();
				graphics.text(font, line, x + 14, y, Look.INK, true);
				links(graphics, line, x + 14, y);
			}));
		}
		layout.add(0, 4, (graphics, x, y) -> {
		});
		return layout.laid;
	}

	static void box(GuiGraphicsExtractor graphics, int x, int y, boolean ready) {
		graphics.fill(x, y, x + 8, y + 8, Look.FAINT);
		graphics.fill(x + 1, y + 1, x + 7, y + 7, Look.BAR_BACK);
		if (ready) {
			graphics.fill(x + 2, y + 2, x + 6, y + 6, Look.GOOD);
		}
	}

	private static MutableComponent link(String words, String to) {
		return Component.literal(words).withStyle(Style.EMPTY.withColor(Look.GOLD).withInsertion(to));
	}

	/** Links in gold, each with its page where vanilla keeps what shift-clicking would insert, and keys in bold. */
	private static MutableComponent words(String marked) {
		MutableComponent all = Component.empty();
		for (Guide.Span span : Guide.spans(marked)) {
			if (span.to() != null) {
				all.append(link(span.words(), span.to()));
				continue;
			}
			Matcher key = KEY.matcher(span.words());
			int end = 0;
			while (key.find()) {
				all.append(span.words().substring(end, key.start()));
				all.append(Component.literal(GuideKeys.nameOf(key.group(1))).withStyle(Style.EMPTY.withBold(true)));
				end = key.end();
			}
			all.append(span.words().substring(end));
		}
		return all;
	}

	/** Makes each link in a line lead to its page. */
	private void links(GuiGraphicsExtractor graphics, FormattedCharSequence line, int x, int y) {
		// Bold letters are wider, so each run of letters is measured in its own style.
		int[] reached = {x, x};
		String[] current = {null};
		line.accept((index, style, letter) -> {
			String to = style.getInsertion();
			if (current[0] != null && !current[0].equals(to)) {
				link(graphics, current[0], reached[0], reached[1], y);
			}
			if (to != null && !to.equals(current[0])) {
				reached[0] = reached[1];
			}
			current[0] = to;
			reached[1] += font.width(FormattedCharSequence.codepoint(letter, style));
			return true;
		});
		if (current[0] != null) {
			link(graphics, current[0], reached[0], reached[1], y);
		}
	}

	private void link(GuiGraphicsExtractor graphics, String to, int from, int end, int y) {
		if (pointed(graphics, from, y - 1, end - from, LINE + 1)) {
			graphics.fill(from, y + 8, end, y + 9, Look.GOLD);
		}
		guide.page(to).ifPresent(page -> clickableWithin(pageTop(), pageBottom(), from, y - 1, end - from, LINE + 1, () -> go(page)));
	}

	/** True if the mouse is on it where it can be seen. */
	private boolean pointed(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
		return hovered(graphics, x, y, width, height) && graphics.mouseY() >= pageTop() && graphics.mouseY() < pageBottom();
	}

	// --- Drawing -----------------------------------------------------------------------------------------------------

	@Override
	protected void draw(GuiGraphicsExtractor graphics) {
		if (laidFor != GuideKeys.known()) {
			// Something was opened, or ticked off, while the guide is open.
			refresh();
		}
		tabs(graphics, false);
		Look.frame(graphics, left, top, slabWidth, slabHeight);
		tabs(graphics, true);
		int x = left + MARGIN;
		search.extractRenderState(graphics);
		list(graphics, x, listTop());
		if (tab == Tab.NEW) {
			String label = HudOptions.unsealed() ? "Seal them again" : "Show sealed parts";
			button(graphics, label, x, pageBottom() - BUTTON, listWidth, () -> {
				HudOptions.toggleSeals();
				refresh();
			});
		}
		graphics.fill(x + listWidth + 6, top + MARGIN, x + listWidth + 7, pageBottom(), Look.FAINT);
		int right = x + listWidth + 14;
		header(graphics, right, top + MARGIN);
		graphics.enableScissor(right - 1, pageTop() - 1, right + pageWidth() + 1, pageBottom());
		int upper = pageTop() - scroll();
		for (Piece piece : pieces) {
			int y = upper + piece.y();
			if (y + piece.height() > pageTop() - 2 && y < pageBottom()) {
				piece.drawing().draw(graphics, right, y);
			}
		}
		graphics.disableScissor();
		bar(graphics, right + pageWidth() + 3, pageTop(), pageBottom() - pageTop(), fullLength(), scroll());
	}

	/** Shows how much of something can be seen, if that is not all of it. */
	private static void bar(GuiGraphicsExtractor graphics, int x, int y, int height, int all, int scroll) {
		if (all > height) {
			int tall = Math.max(8, height * height / all), from = (height - tall) * scroll / (all - height);
			graphics.fill(x, y, x + 2, y + height, Look.HIGHLIGHT);
			graphics.fill(x, y + from, x + 2, y + from + tall, Look.GOLD);
		}
	}

	private void tabs(GuiGraphicsExtractor graphics, boolean selected) {
		for (Tab each : Tab.values()) {
			if ((each == tab) == selected) {
				tab(graphics, each.ordinal(), Tab.values().length, each.title, new ItemStack(each.icon), selected, () -> choose(each));
			}
		}
	}

	private void header(GuiGraphicsExtractor graphics, int x, int y) {
		int wide = pageWidth();
		boolean walking = tab == Tab.WALKTHROUGH;
		graphics.item(stack(walking ? way.stages().get(stage()).icon() : page().icon()), x, y - 3);
		Component title = Component.literal(walking ? way.stages().get(stage()).title() : page().title()).withStyle(Style.EMPTY.withBold(true));
		graphics.text(font, font.split(title, wide - 50).getFirst(), x + 20, y + 2, Look.INK, true);
		graphics.fill(x, y + 15, x + wide, y + 16, Look.GOLD);
		if (!walking) {
			arrow(graphics, x + wide - 20, y + 6, -1);
			arrow(graphics, x + wide - 6, y + 6, 1);
		}
	}

	/** Leads back to where the reader was, and on again. */
	private void arrow(GuiGraphicsExtractor graphics, int x, int y, int way) {
		boolean possible = at + way >= 0 && at + way < VISITS.size(), over = possible && hovered(graphics, x - 6, y - 7, 13, 13);
		Look.arrow(graphics, x, y, way, over ? Look.INK : possible ? Look.GOLD : Look.HIGHLIGHT);
		if (possible) {
			clickable(x - 6, y - 7, 13, 13, () -> back(way));
		}
		if (over) {
			graphics.setTooltipForNextFrame(Component.literal(way < 0 ? "Back" : "Forward"), graphics.mouseX(), graphics.mouseY());
		}
	}

	private int listTop() {
		return top + MARGIN + SEARCH + 7;
	}

	private int rowsFitting() {
		return (pageBottom() - listTop() - (tab == Tab.NEW ? BUTTON + 4 : 0)) / ROW;
	}

	private int mostListed() {
		return Math.max(0, entries.size() - rowsFitting());
	}

	private void list(GuiGraphicsExtractor graphics, int x, int y) {
		int first = y;
		for (int i = listScroll; i < Math.min(entries.size(), listScroll + rowsFitting()); i++) {
			Entry entry = entries.get(i);
			if (entry.chosen()) {
				graphics.fill(x - 2, y - 2, x + listWidth + 1, y + ROW - 2, Look.HIGHLIGHT);
			}
			int from = x + entry.indent();
			if (!entry.icon().isEmpty()) {
				graphics.pose().pushMatrix();
				graphics.pose().translate(from, y - 1);
				graphics.pose().scale(0.625F);
				graphics.item(entry.icon(), 0, 0);
				graphics.pose().popMatrix();
				from += 14;
			}
			int room = x + listWidth - from - (entry.marked() ? 8 : 0) - (entry.end().isEmpty() ? 0 : font.width(entry.end()) + 4);
			String all = entry.words().getString(), words = Glass.clip(all, room);
			boolean over = entry.action() != null && hovered(graphics, x - 2, y - 2, listWidth + 3, ROW);
			text(graphics, words, from, y, over ? Look.GOLD : entry.color());
			text(graphics, entry.end(), x + listWidth - font.width(entry.end()), y, Look.FAINT);
			if (entry.marked()) {
				graphics.fill(x + listWidth - 5, y + 2, x + listWidth - 1, y + 6, Look.GOLD);
			}
			if (over && !words.equals(all)) {
				graphics.setTooltipForNextFrame(Component.literal(all), graphics.mouseX(), graphics.mouseY());
			}
			if (entry.action() != null) {
				clickable(x - 2, y - 2, listWidth + 3, ROW, entry.action());
			}
			y += ROW;
		}
		bar(graphics, x + listWidth + 2, first - 1, rowsFitting() * ROW, entries.size() * ROW, listScroll * ROW);
	}

	// --- Input -------------------------------------------------------------------------------------------------------

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		int way = -(int) Math.signum(scrollY);
		if (x < left + MARGIN + listWidth + 6) {
			listScroll = Math.clamp(listScroll + 3 * way, 0, mostListed());
		} else {
			scrollBy(3 * LINE * way);
		}
		return true;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (!search.isMouseOver(event.x(), event.y())) {
			setFocused(null);
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (search.isFocused()) {
			// The keys below are also letters. Enter opens the best that was found.
			if (event.isConfirmation() && !query.isBlank() && entries.getFirst().action() != null) {
				setFocused(null);
				entries.getFirst().action().run();
				return true;
			}
			return super.keyPressed(event);
		}
		if (GuideKeys.key().matches(event)) {
			onClose();
			return true;
		}
		if (event.isUp() || event.isDown()) {
			scrollBy(event.isUp() ? -2 * LINE : 2 * LINE);
			return true;
		}
		if (event.isLeft() || event.isRight()) {
			if (tab == Tab.WALKTHROUGH) {
				stage = Math.clamp(stage() + (event.isLeft() ? -1 : 1), 0, way.stages().size() - 1);
				stageScroll = 0;
				refresh();
				rustle();
			} else {
				turn(event.isLeft() ? -1 : 1);
			}
			return true;
		}
		if (event.key() == InputConstants.KEY_BACKSPACE && tab != Tab.WALKTHROUGH) {
			back(-1);
			return true;
		}
		return super.keyPressed(event);
	}
}
