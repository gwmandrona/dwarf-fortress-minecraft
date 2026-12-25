package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.archive.Archive;
import io.github.gwmandrona.dfworlds.archive.Leaf;
import io.github.gwmandrona.dfworlds.archive.Listing;
import io.github.gwmandrona.dfworlds.archive.Ref;
import io.github.gwmandrona.dfworlds.archive.Shelf;
import io.github.gwmandrona.dfworlds.ui.ReadingPayloads;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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

/** The legends: the history of the world to look things up in. A tab for each shelf, what stands on it on the left, and the page of one on the right. */
final class LibraryScreen extends StoneScreen {
	private static final int LIST = 108;
	private static final int ROW = 20, LINE = 9;
	private static final int SEARCH = 14;
	/** Room for the year before each event. */
	private static final int YEAR = 26;
	private static final int BUTTONS = 20;
	/** Ticks without typing before the search begins. */
	private static final int PAUSE = 4;
	/** The next part is asked for this many lines before the end. */
	private static final int AHEAD = 30;

	/** A page that the reader has been on, so they can go back to where they were. */
	private static final class Visit {
		final Ref ref;
		boolean everything;
		int scroll;

		Visit(Ref ref) {
			this.ref = ref;
		}
	}

	/** @param year an empty string except in the first line of an event */
	private record Line(String year, FormattedCharSequence words, int indent, int gap) {
	}

	/** What was open when the legends were closed. */
	private static Shelf shelf = Shelf.PEOPLE;
	private static String query = "";
	private static final List<Visit> VISITS = new ArrayList<>();
	private static int at = -1;

	private final List<ItemStack> icons = new ArrayList<>();
	private EditBox search;
	/** Ticks until the search begins, or -1. */
	private int typing = -1;
	private final List<Listing.Entry> entries = new ArrayList<>();
	/** Of all that match, or -1 until the server has answered. */
	private int total = -1;
	private boolean awaitingEntries;
	private int listScroll;

	/** Null until the server has answered. */
	private Leaf leaf;
	private boolean onMap;
	private boolean awaitingMoments;
	private final List<Leaf.Moment> moments = new ArrayList<>();
	private List<Line> lines = List.of();

	private LibraryScreen() {
		super(Component.literal("Legends"));
		for (Shelf each : Shelf.values()) {
			icons.add(new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(each.icon()))));
		}
	}

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(ReadingPayloads.Found.TYPE, (found, context) -> {
			if (context.client().gui.screen() instanceof LibraryScreen open) {
				open.found(found.listing());
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(ReadingPayloads.Show.TYPE, (show, context) -> {
			if (context.client().gui.screen() instanceof LibraryScreen open) {
				open.show(show.leaf(), show.onMap());
			}
		});
	}

	/** Where the reader was last time. */
	static void open() {
		if (ClientPlayNetworking.canSend(ReadingPayloads.Search.TYPE)) {
			Minecraft.getInstance().gui.setScreen(new LibraryScreen());
		}
	}

	/** On the page of one person or place. */
	static void open(Shelf on, Ref ref) {
		if (shelf != on) {
			shelf = on;
			query = "";
		}
		visit(ref);
		open();
	}

	/** Another world has other legends. */
	static void forget() {
		shelf = Shelf.PEOPLE;
		query = "";
		VISITS.clear();
		at = -1;
	}

	/** What is on the screen, for tests. */
	Leaf shown() {
		return leaf;
	}

	List<Listing.Entry> entries() {
		return entries;
	}

	private static void visit(Ref ref) {
		if (at >= 0 && VISITS.get(at).ref.equals(ref)) {
			return;
		}
		VISITS.subList(at + 1, VISITS.size()).clear();
		VISITS.add(new Visit(ref));
		at++;
	}

	@Override
	protected void init() {
		super.init();
		search = new EditBox(font, left + MARGIN, top + MARGIN, LIST, SEARCH, Component.literal("Search"));
		search.setMaxLength(ReadingPayloads.LONGEST_QUERY);
		search.setHint(Component.literal("Search"));
		search.setValue(query);
		search.setResponder(words -> {
			if (!words.equals(query)) {
				query = words;
				typing = PAUSE;
			}
		});
		// Not a renderable widget, because those are drawn before the stone.
		addWidget(search);
		if (total < 0) {
			find();
			if (at >= 0) {
				look();
			}
		} else {
			lay();
		}
	}

	@Override
	public void tick() {
		super.tick();
		if (typing >= 0 && typing-- == 0) {
			find();
		}
	}

	private void find() {
		typing = -1;
		listScroll = 0;
		total = -1;
		ask(0);
	}

	private void ask(int offset) {
		awaitingEntries = true;
		ClientPlayNetworking.send(new ReadingPayloads.Search(shelf, query, offset));
	}

	private void found(Listing listing) {
		boolean first = listing.offset() == 0;
		// The player may have typed on, or looked at another shelf.
		if (listing.shelf() != shelf || !listing.query().equals(query) || !first && listing.offset() != entries.size()) {
			return;
		}
		awaitingEntries = false;
		if (first) {
			entries.clear();
		}
		entries.addAll(listing.entries());
		total = listing.total();
		if (at < 0 && !entries.isEmpty()) {
			visit(entries.getFirst().ref());
			look();
		}
	}

	/** Asks for the page that the reader is on now. */
	private void look() {
		leaf = null;
		lines = List.of();
		moments.clear();
		awaitingMoments = true;
		Visit now = VISITS.get(at);
		ClientPlayNetworking.send(new ReadingPayloads.Look(now.ref, 0, now.everything));
	}

	private void show(Leaf next, boolean known) {
		if (at < 0 || !VISITS.get(at).ref.equals(next.ref())) {
			return;
		}
		boolean first = next.offset() == 0;
		if (!first && (leaf == null || leaf.great() != next.great() || next.offset() != moments.size())) {
			return;
		}
		awaitingMoments = false;
		if (first) {
			moments.clear();
		}
		moments.addAll(next.moments());
		leaf = next;
		onMap = known;
		lay();
		readOn();
	}

	/** Asks for more events before the reader gets to the end of those that are here. */
	private void readOn() {
		Visit now = VISITS.get(at);
		if (leaf != null && !awaitingMoments && moments.size() < leaf.total() && now.scroll + AHEAD > lines.size()) {
			awaitingMoments = true;
			ClientPlayNetworking.send(new ReadingPayloads.Look(now.ref, moments.size(), now.everything));
		}
	}

	private void go(Ref ref) {
		if (at >= 0 && VISITS.get(at).ref.equals(ref)) {
			return;
		}
		visit(ref);
		look();
		rustle();
	}

	private void turn(int way) {
		if (at + way >= 0 && at + way < VISITS.size()) {
			at += way;
			look();
			rustle();
		}
	}

	private void rustle() {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN));
	}

	// --- The text ----------------------------------------------------------------------------------------------------

	private int pageWidth() {
		return Look.WIDTH - 2 * MARGIN - LIST - 12;
	}

	private void lay() {
		lines = new ArrayList<>();
		if (leaf == null) {
			return;
		}
		if (leaf.name().isEmpty()) {
			add("", Component.literal("You know nothing about this yet. People, books and engravings may tell you.").withColor(Look.FAINT), 0, 0);
			return;
		}
		add("", linked(leaf.about(), Look.FAINT), 0, 0);
		int gap = 4;
		for (Leaf.Fact fact : leaf.facts()) {
			add("", Component.literal(fact.label() + ": ").withColor(Look.FAINT).append(linked(fact.text(), Look.INK)), 0, gap);
			gap = 2;
		}
		gap = 7;
		for (Leaf.Moment moment : moments) {
			add(moment.year() < 0 ? "" : "" + moment.year(), linked(moment.text(), Look.INK), YEAR, gap);
			gap = 3;
		}
	}

	private void add(String year, Component words, int indent, int gap) {
		boolean first = true;
		for (FormattedCharSequence line : font.split(words, pageWidth() - indent)) {
			lines.add(new Line(first ? year : "", line, indent, first ? gap : 0));
			first = false;
		}
	}

	/** Names in gold, each with its ref where vanilla keeps what shift-clicking would insert. */
	private static MutableComponent linked(String marked, int color) {
		MutableComponent all = Component.empty();
		for (Ref.Span span : Ref.parse(marked)) {
			boolean link = span.to() != null && !(at >= 0 && VISITS.get(at).ref.equals(span.to()));
			Style style = Style.EMPTY.withColor(link ? Look.GOLD : color);
			all.append(Component.literal(span.words()).withStyle(link ? style.withInsertion(span.to().code()) : style));
		}
		return all;
	}

	// --- Drawing -----------------------------------------------------------------------------------------------------

	@Override
	protected void draw(GuiGraphicsExtractor graphics) {
		tabs(graphics, false);
		Look.panel(graphics, left, top, false);
		tabs(graphics, true);
		int x = left + MARGIN;
		int bottom = top + Look.HEIGHT - MARGIN;
		search.extractRenderState(graphics);
		list(graphics, x, top + MARGIN + SEARCH + 6, bottom);
		graphics.fill(x + LIST + 5, top + MARGIN, x + LIST + 6, bottom, Look.FAINT);
		if (leaf != null) {
			page(graphics, x + LIST + 12, top + MARGIN, bottom, pageWidth());
		}
	}

	private void tabs(GuiGraphicsExtractor graphics, boolean selected) {
		for (Shelf each : Shelf.values()) {
			if ((each == shelf) == selected) {
				tab(graphics, each.ordinal(), icons.size(), each.title(), icons.get(each.ordinal()), selected, () -> {
					if (shelf != each) {
						shelf = each;
						query = "";
						search.setValue("");
						entries.clear();
						find();
					}
				});
			}
		}
	}

	private int rowsFitting() {
		return (Look.HEIGHT - 2 * MARGIN - SEARCH - 6 - LINE) / ROW;
	}

	private void list(GuiGraphicsExtractor graphics, int x, int y, int bottom) {
		if (total == 0) {
			lines(graphics, query.isBlank() ? "You know of none." : "Nothing here goes by that.", x, y, LIST, Look.FAINT);
			return;
		}
		Ref chosen = at < 0 ? null : VISITS.get(at).ref;
		for (int i = listScroll; i < Math.min(entries.size(), listScroll + rowsFitting()); i++) {
			Listing.Entry each = entries.get(i);
			if (each.ref().equals(chosen)) {
				graphics.fill(x - 2, y - 2, x + LIST + 2, y + ROW - 2, Look.HIGHLIGHT);
			}
			String name = Glass.clip(each.name(), LIST), detail = Glass.clip(each.detail(), LIST);
			text(graphics, name, x, y, Look.INK);
			text(graphics, detail, x, y + LINE, Look.FAINT);
			if (hovered(graphics, x, y - 2, LIST, ROW) && !(name.equals(each.name()) && detail.equals(each.detail()))) {
				graphics.setTooltipForNextFrame(Component.literal(each.name() + " (" + each.detail() + ")"), graphics.mouseX(), graphics.mouseY());
			}
			clickable(x - 2, y - 2, LIST + 4, ROW, () -> go(each.ref()));
			y += ROW;
		}
		if (total > rowsFitting()) {
			String place = (listScroll + 1) + " to " + Math.min(total, listScroll + rowsFitting()) + " of " + total;
			text(graphics, place, x, bottom - LINE + 2, Look.FAINT);
		}
	}

	private void page(GuiGraphicsExtractor graphics, int x, int y, int bottom, int width) {
		arrow(graphics, x + width - 22, y + 4, -1);
		arrow(graphics, x + width - 8, y + 4, 1);
		String name = leaf.name().isEmpty() ? "Unknown" : leaf.name();
		List<FormattedCharSequence> title = font.split(Component.literal(name).withStyle(Style.EMPTY.withBold(true)), width - 28);
		for (FormattedCharSequence line : title.subList(0, Math.min(2, title.size()))) {
			graphics.text(font, line, x, y, Look.INK, true);
			y += 10;
		}
		graphics.fill(x, y, x + width, y + 1, Look.GOLD);
		y += 5;
		Visit now = VISITS.get(at);
		boolean many = leaf.great() || now.everything;
		if (many || onMap) {
			bottom -= BUTTONS;
			int half = width / 2 - 2;
			if (many) {
				button(graphics, now.everything ? "Great events" : "All " + leaf.all() + " events", x, bottom + 4, half, () -> {
					now.everything = !now.everything;
					now.scroll = 0;
					look();
				});
			}
			if (onMap) {
				button(graphics, "Show on map", x + width - half, bottom + 4, half, () -> DfWorldsClient.openMap(now.ref.id()));
			}
		}
		now.scroll = Math.clamp(now.scroll, 0, Math.max(0, lines.size() - 1));
		for (int i = now.scroll; i < lines.size(); i++) {
			Line line = lines.get(i);
			y += i == now.scroll ? 0 : line.gap();
			if (y + LINE > bottom) {
				text(graphics, "...", x + width - 6, bottom - LINE, Look.GOLD);
				break;
			}
			if (!line.year().isEmpty()) {
				text(graphics, line.year(), x, y, Look.FAINT);
			}
			graphics.text(font, line.words(), x + line.indent(), y, Look.INK, true);
			links(graphics, line.words(), x + line.indent(), y);
			y += LINE;
		}
	}

	private void arrow(GuiGraphicsExtractor graphics, int x, int y, int way) {
		boolean possible = at + way >= 0 && at + way < VISITS.size();
		boolean over = possible && hovered(graphics, x - 5, y - 6, 12, 12);
		Look.arrow(graphics, x, y, way, over ? Look.INK : possible ? Look.GOLD : Look.HIGHLIGHT);
		if (possible) {
			clickable(x - 5, y - 6, 12, 12, () -> turn(way));
		}
	}

	/** Makes each name in the line lead to its page. */
	private void links(GuiGraphicsExtractor graphics, FormattedCharSequence line, int x, int y) {
		StringBuilder before = new StringBuilder(), name = new StringBuilder();
		String[] current = {null};
		line.accept((index, style, letter) -> {
			String code = style.getInsertion();
			if (current[0] != null && !current[0].equals(code)) {
				link(graphics, current[0], before, name, x, y);
			}
			current[0] = code;
			(code == null ? before : name).appendCodePoint(letter);
			return true;
		});
		if (current[0] != null) {
			link(graphics, current[0], before, name, x, y);
		}
	}

	private void link(GuiGraphicsExtractor graphics, String code, StringBuilder before, StringBuilder name, int x, int y) {
		int start = x + font.width(before.toString()), width = font.width(name.toString());
		before.append(name);
		name.setLength(0);
		if (hovered(graphics, start, y - 1, width, LINE)) {
			graphics.fill(start, y + 8, start + width, y + 9, Look.GOLD);
		}
		Ref.of(code).ifPresent(ref -> clickable(start, y - 1, width, LINE, () -> go(ref)));
	}

	// --- Input -------------------------------------------------------------------------------------------------------

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		int step = -3 * (int) Math.signum(scrollY);
		if (x < left + MARGIN + LIST + 6) {
			listScroll = Math.clamp(listScroll + step, 0, Math.max(0, entries.size() - rowsFitting()));
			if (!awaitingEntries && entries.size() < total && listScroll + Archive.ENTRIES / 2 > entries.size()) {
				ask(entries.size());
			}
		} else if (at >= 0) {
			VISITS.get(at).scroll = Math.clamp(VISITS.get(at).scroll + step, 0, Math.max(0, lines.size() - 1));
			readOn();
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
			if (event.isConfirmation()) {
				find();
				return true;
			}
			// The keys below are also letters.
			return super.keyPressed(event);
		}
		KeyMapping own = DfWorldsClient.legendsKey();
		if (own.matches(event)) {
			onClose();
			return true;
		}
		if (event.key() == InputConstants.KEY_BACKSPACE) {
			turn(-1);
			return true;
		}
		return super.keyPressed(event);
	}
}
