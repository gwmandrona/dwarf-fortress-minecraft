package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.rune.Carving;
import io.github.gwmandrona.dfworlds.rune.Clue;
import io.github.gwmandrona.dfworlds.rune.Great;
import io.github.gwmandrona.dfworlds.rune.Inlay;
import io.github.gwmandrona.dfworlds.rune.Reading;
import io.github.gwmandrona.dfworlds.rune.RunePayloads;
import io.github.gwmandrona.dfworlds.rune.RunePayloads.Deed;
import io.github.gwmandrona.dfworlds.rune.RunePayloads.Page;
import io.github.gwmandrona.dfworlds.rune.Runes;
import io.github.gwmandrona.dfworlds.rune.Script;
import io.github.gwmandrona.dfworlds.rune.Sense;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** What a player knows about runes, and the bench where they carve them. */
final class RuneScreen extends StoneScreen {
	private static final int TOP = 28, CELL = 22, MARKS = Script.SIGNS / Script.STAVES, WIDE = Look.WIDTH - 2 * MARGIN;
	private static final int LIST = 112, ROW = 15, ROWS = 10, LINE = 9;
	/** Certain, guessed, and neither. */
	private static final int CERTAIN = 0xff7fd8e8, GUESSED = 0xffe8c878;
	private static final Clue NOTHING = new Clue("", List.of(), List.of(), "");

	private static RunePayloads.Known known;

	private RunePayloads.Show bench;
	private Page page;
	private final List<Integer> signs = new ArrayList<>();
	private Inlay inlay = Inlay.LAPIS;
	private int chosen = -1, scroll;
	private Clue reading = NOTHING;
	/** What came of the last reading aloud. */
	private String said = "";

	private RuneScreen(RunePayloads.Show bench) {
		super(Component.literal("Runes"));
		this.bench = bench;
		page = bench.page();
	}

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(RunePayloads.Known.TYPE, (sent, context) -> known = sent);
		ClientPlayNetworking.registerGlobalReceiver(RunePayloads.Show.TYPE, (sent, context) -> {
			Minecraft client = context.client();
			if (client.gui.screen() instanceof RuneScreen open) {
				if (sent.page() == Page.STONES) open.said = sent.word();
				if (sent.page() == Page.CARVE && open.isBench()) {
					if (!sent.signs().isEmpty()) open.signs.clear();
					open.bench = sent;
				}
			} else if (known != null && (client.gui.screen() == null || client.gui.screen() instanceof JournalScreen)) {
				client.gui.setScreen(new RuneScreen(sent));
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> known = null));
		Carving.readWith(RuneScreen::tooltip);
	}

	static void openNotes() { send(Deed.NOTES, Optional.empty(), List.of()); }

	private static void send(Deed deed, Optional<BlockPos> stone, List<Integer> numbers) {
		if (ClientPlayNetworking.canSend(RunePayloads.Act.TYPE)) ClientPlayNetworking.send(new RunePayloads.Act(deed, stone, numbers));
	}

	private boolean isBench() { return bench.page() == Page.CARVE; }

	@Override
	public void tick() {
		if (minecraft.player == null || !minecraft.player.isAlive() || bench.stone().isPresent() && !minecraft.player.position().closerThan(Vec3.atCenterOf(bench.stone().get()), 8)) onClose();
	}

	private void open(Page next) {
		page = next;
		scroll = 0;
	}

	// --- For tests, which cannot click ----------------------------------------------------------------------------------

	void openForTest(Page next, int sign, int clue) {
		open(next);
		chosen = sign;
		if (clue >= 0) reading = known.clues().get(known.clues().size() - 1 - clue);
	}

	void putForTest(List<Integer> all) {
		signs.clear();
		signs.addAll(all);
	}

	void carveForTest() { carve(); }

	static RunePayloads.Known knownForTest() { return known; }

	RunePayloads.Show benchForTest() { return bench; }

	// --- What the player can tell ------------------------------------------------------------------------------------------

	/** What is certain, or else what they pencilled in. */
	private static Sense meaning(int sign) { return known.known(sign) != null ? known.known(sign) : known.guess(sign); }

	private static int color(int sign) { return known.known(sign) != null ? CERTAIN : known.guess(sign) != null ? GUESSED : Look.INK; }

	private static String word(int sign) {
		Sense sense = meaning(sign);
		return sense == null ? "?" : known.known(sign) != null ? sense.word() : sense.word() + "?";
	}

	/** Below the runes of a thing. */
	private static List<Component> tooltip(List<Integer> signs) {
		if (known == null || signs.stream().anyMatch(s -> s < 0 || s >= Script.SIGNS)) return List.of();
		if (!known.knowsAll(signs)) return List.of(Component.literal(String.join(" ", signs.stream().map(RuneScreen::word).toList())).withStyle(ChatFormatting.DARK_AQUA));
		List<Component> lines = new ArrayList<>();
		for (String line : foresee(signs)) for (String part : wrap(line)) lines.add(Component.literal(part).withStyle(ChatFormatting.DARK_AQUA));
		return lines;
	}

	private static List<String> wrap(String line) {
		List<String> parts = new ArrayList<>();
		StringBuilder now = new StringBuilder();
		for (String word : line.split(" ")) {
			if (now.length() + word.length() > 33) {
				parts.add(now.toString());
				now.setLength(0);
			}
			now.append(now.isEmpty() ? "" : " ").append(word);
		}
		parts.add(now.toString());
		return parts;
	}

	/** What the player can expect of these runes, by what they know and guess. */
	private static List<String> foresee(List<Integer> signs) {
		List<Sense> senses = signs.stream().map(RuneScreen::meaning).toList();
		if (senses.contains(null)) return List.of("You cannot tell what this does until you know every rune.");
		Reading reading = Reading.of(senses, known.direction().orElse(true), power -> known.feuds().get(power.ordinal()) < 0 ? null : Sense.values()[known.feuds().get(power.ordinal())], power -> Sense.BLOOD);
		if (reading.isSilent() || reading.bursts()) return reading.describe();
		List<String> lines = new ArrayList<>(reading.describe());
		if (!reading.offered()) lines.set(lines.size() - 1, "You name no price, so the runes choose one, and give nothing for it.");
		if (known.direction().isEmpty() && reading.phrases().stream().anyMatch(phrase -> !phrase.in().isEmpty() || !phrase.out().isEmpty())) {
			lines = new ArrayList<>(List.of("Something happens: " + String.join(", ", reading.phrases().stream().map(p -> Reading.when(p.moment()).toLowerCase(java.util.Locale.ROOT)).toList()) + ". But you do not know whom it reaches, others or yourself."));
		}
		List<Sense> spoken = senses.stream().filter(s -> s.kind() != Sense.Kind.PRICE).toList();
		for (int i = 1; i < spoken.size(); i++) {
			Sense a = spoken.get(i - 1), b = spoken.get(i);
			if (a != b && a.kind() == Sense.Kind.POWER && b.kind() == Sense.Kind.POWER && Great.of(a, b) == null && known.feuds().get(a.ordinal()) < 0 && known.feuds().get(b.ordinal()) < 0) lines.add("You do not know whether " + a.word() + " and " + b.word() + " can stand side by side.");
		}
		return lines;
	}

	// --- Drawing -----------------------------------------------------------------------------------------------------------

	@Override
	protected void draw(GuiGraphicsExtractor graphics) {
		List<Page> pages = new ArrayList<>(List.of(Page.values()));
		if (!isBench()) pages.remove(Page.CARVE);
		for (int i = 0; i < pages.size(); i++) {
			Page each = pages.get(i);
			ItemStack icon = switch (each) {
				case CARVE -> new ItemStack(Runes.CHISEL);
				case RUNES -> new ItemStack(Items.WRITABLE_BOOK);
				case STONES -> new ItemStack(Runes.RUBBING);
				case RULES -> new ItemStack(Runes.STONE_ITEM);
			};
			tab(graphics, i, pages.size(), titleOf(each), icon, each == page, () -> open(each));
		}
		Look.panel(graphics, left, top, false);
		heading(graphics, titleOf(page), left + MARGIN, top + 12, WIDE);
		if (known == null) return;
		switch (page) {
			case CARVE -> drawBench(graphics);
			case RUNES -> drawRunes(graphics);
			case STONES -> drawStones(graphics);
			case RULES -> drawRules(graphics);
		}
	}

	private static String titleOf(Page page) {
		return switch (page) {
			case CARVE -> "Carve runes";
			case RUNES -> "The runes of this world";
			case STONES -> "What you have read";
			case RULES -> "How to write";
		};
	}

	/** A rune at twice its size. */
	private void rune(GuiGraphicsExtractor graphics, int sign, int x, int y, int color) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(2, 2);
		graphics.text(font, Carving.letters(List.of(sign)).getVisualOrderText(), 0, 0, color, false);
		graphics.pose().popMatrix();
	}

	/** In the middle of a box. */
	private void inBox(GuiGraphicsExtractor graphics, int sign, int x, int y, int color) { rune(graphics, sign, x + (CELL - 2) / 2 - font.width(Carving.letters(List.of(sign))) + 1, y + 2, color); }

	/** All runes, one row for each kind of stave. Those the player has never seen are only a dot. */
	private void table(GuiGraphicsExtractor graphics, int x, int y, boolean carves) {
		for (int sign = 0; sign < Script.SIGNS; sign++) {
			int cx = x + sign % MARKS * CELL, cy = y + sign / MARKS * CELL, number = sign;
			graphics.outline(cx, cy, CELL - 2, CELL - 2, !carves && sign == chosen ? Look.GOLD : Look.HIGHLIGHT);
			if (!known.isSeen(sign)) {
				graphics.fill(cx + 9, cy + 9, cx + 11, cy + 11, Look.FAINT);
				continue;
			}
			boolean over = hovered(graphics, cx, cy, CELL - 2, CELL - 2);
			if (over) graphics.fill(cx + 1, cy + 1, cx + CELL - 3, cy + CELL - 3, Look.HIGHLIGHT);
			inBox(graphics, sign, cx, cy, color(sign));
			clickable(cx, cy, CELL - 2, CELL - 2, () -> {
				if (!carves) chosen = number;
				else if (bench.signs().isEmpty() && signs.size() < known.room()) signs.add(number);
			});
			if (over) graphics.setTooltipForNextFrame(Component.literal(known.names().get(sign) + ": " + word(sign)), graphics.mouseX(), graphics.mouseY());
		}
	}

	private static ItemStack stack(Inlay inlay) { return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(inlay.item()))); }

	private void carve() {
		List<Integer> numbers = new ArrayList<>(List.of(inlay.ordinal()));
		numbers.addAll(signs);
		send(Deed.CARVE, bench.stone(), numbers);
	}

	private void drawBench(GuiGraphicsExtractor graphics) {
		int x = left + MARGIN, y = top + TOP, side = x + MARKS * CELL + 10, width = WIDE - MARKS * CELL - 10;
		boolean isCarved = !bench.signs().isEmpty();
		List<Integer> shown = isCarved ? bench.signs() : signs;
		graphics.outline(x, y, CELL - 2, CELL - 2, Look.GOLD);
		if (bench.thing().isEmpty()) {
			lines(graphics, "Hold a weapon or a piece of armor in your other hand to carve it, or use the chisel on a runestone.", x + CELL + 4, y - 1, WIDE - CELL - 4, Look.INK);
			table(graphics, x, y + 34, true);
			return;
		}
		graphics.item(bench.thing(), x + 2, y + 2);
		if (hovered(graphics, x, y, CELL, CELL)) graphics.setTooltipForNextFrame(font, bench.thing(), graphics.mouseX(), graphics.mouseY());
		for (int place = 0; place < Math.max(known.room(), shown.size()); place++) {
			int cx = x + 32 + place * (CELL + 4), number = place;
			graphics.fill(cx, y, cx + CELL - 2, y + CELL - 2, 0x60000000);
			graphics.outline(cx, y, CELL - 2, CELL - 2, Look.FAINT);
			if (place >= shown.size()) continue;
			inBox(graphics, shown.get(place), cx, y, isCarved ? CERTAIN : color(shown.get(place)));
			if (!isCarved) clickable(cx, y, CELL - 2, CELL - 2, () -> signs.remove(number));
			if (hovered(graphics, cx, y, CELL - 2, CELL - 2)) graphics.setTooltipForNextFrame(Component.literal(known.names().get(shown.get(place)) + ": " + word(shown.get(place))), graphics.mouseX(), graphics.mouseY());
		}
		table(graphics, x, y + 28, true);
		if (isCarved) {
			lines(graphics, "There are runes on it. Scrape them off to carve others.", side, y + 28, width, Look.FAINT);
			button(graphics, "Scrape off", side, y + 76, width, () -> send(Deed.SCRAPE, bench.stone(), List.of()));
		} else {
			text(graphics, "Fill them with", side, y, Look.FAINT);
			for (Inlay each : Inlay.values()) {
				int cx = side + each.ordinal() * (CELL + 2), cy = y + 12;
				graphics.outline(cx, cy, CELL - 2, CELL - 2, each == inlay ? Look.GOLD : Look.HIGHLIGHT);
				graphics.item(stack(each), cx + 2, cy + 2);
				clickable(cx, cy, CELL - 2, CELL - 2, () -> inlay = each);
				if (hovered(graphics, cx, cy, CELL - 2, CELL - 2)) graphics.setTooltipForNextFrame(Component.literal(each.title() + ": " + each.words()), graphics.mouseX(), graphics.mouseY());
			}
			int has = minecraft.player.getInventory().countItem(stack(inlay).getItem());
			boolean enough = has >= signs.size() || minecraft.player.isCreative();
			lines(graphics, signs.isEmpty() ? inlay.words() : "Takes " + signs.size() + ", you have " + has + ".", side, y + 36, width, enough ? Look.INK : Look.BAD);
			if (signs.size() >= Reading.LEAST && enough) button(graphics, "Carve", side, y + 76, width, this::carve);
		}
		int row = y + 28 + Script.STAVES * CELL + 4;
		if (!bench.word().isEmpty() && (isCarved || signs.isEmpty())) row = lines(graphics, bench.word(), x, row, WIDE, Look.GOLD) + 2;
		if (shown.size() < Reading.LEAST) {
			if (bench.word().isEmpty()) lines(graphics, "Choose " + Reading.LEAST + " to " + known.room() + " runes. Click one above to take it out again.", x, row, WIDE, Look.FAINT);
			return;
		}
		for (String line : foresee(shown)) {
			if (row > top + Look.HEIGHT - 18) break;
			row = lines(graphics, line, x, row, WIDE, shown.stream().allMatch(s -> known.known(s) != null) ? Look.INK : GUESSED);
		}
	}

	private void drawRunes(GuiGraphicsExtractor graphics) {
		int x = left + MARGIN, y = top + TOP, side = x + MARKS * CELL + 10, width = WIDE - MARKS * CELL - 10;
		table(graphics, x, y, false);
		int under = y + Script.STAVES * CELL + 6;
		if (chosen < 0 || !known.isSeen(chosen)) {
			long certain = java.util.stream.IntStream.range(0, Script.SIGNS).filter(s -> known.known(s) != null).count();
			lines(graphics, certain + " of " + Sense.values().length + " are certain.", side, y, width, Look.GOLD);
			lines(graphics, "Look for old stones beside towns, ruins and lairs. Plain words tell what each one speaks of, and your notes strike out what a rune cannot mean. The three kinds of stave stand for what comes, when it comes, and what it costs. Choose a rune to see what is left, and pencil in what you think.", x, under, WIDE, Look.FAINT);
			return;
		}
		Sense sure = known.known(chosen), guess = known.guess(chosen);
		rune(graphics, chosen, side, y, color(chosen));
		text(graphics, known.names().get(chosen), side + 18, y + 1, Look.INK);
		text(graphics, sure != null ? sure.word() : guess != null ? guess.word() + "?" : "unknown", side + 18, y + 11, color(chosen));
		if (sure != null) {
			lines(graphics, sure.kind().title() + ".", side, y + 26, width, Look.FAINT);
			lines(graphics, sure.about(), x, under, WIDE, Look.INK);
			return;
		}
		List<Sense> left = known.candidatesOf(chosen);
		lines(graphics, "It can still mean " + left.size() + " things.", side, y + 26, width, Look.FAINT);
		if (guess != null) button(graphics, "Rub it out", side, y + 46, width, () -> send(Deed.PENCIL, Optional.empty(), List.of(chosen, -1)));
		text(graphics, "Pencil in what you think:", x, under, Look.FAINT);
		for (int i = 0; i < left.size(); i++) {
			Sense each = left.get(i);
			int cx = x + i % 4 * (WIDE / 4), cy = under + 12 + i / 4 * 13;
			if (hovered(graphics, cx, cy - 2, WIDE / 4 - 4, 12)) graphics.fill(cx - 2, cy - 2, cx + WIDE / 4 - 6, cy + 10, Look.HIGHLIGHT);
			text(graphics, each.word(), cx, cy, each == guess ? GUESSED : Look.INK);
			clickable(cx, cy - 2, WIDE / 4 - 4, 12, () -> send(Deed.PENCIL, Optional.empty(), List.of(chosen, each.ordinal())));
		}
	}

	private void drawStones(GuiGraphicsExtractor graphics) {
		List<Clue> clues = known.clues().reversed();
		int x = left + MARGIN, y = top + TOP, side = x + LIST + 10, width = WIDE - LIST - 10;
		if (clues.isEmpty()) {
			lines(graphics, "Nothing yet. Runestones stand near towns, ruins and lairs, and a few in the wild. Gods have runes in their altars, and carvers sell rubbings of stones far away.", x, y, WIDE, Look.FAINT);
			return;
		}
		if (!clues.contains(reading)) reading = clues.getFirst();
		for (int i = 0; i < ROWS && scroll + i < clues.size(); i++) {
			Clue clue = clues.get(scroll + i);
			int cy = y + i * ROW;
			if (clue == reading || clue.equals(reading) || hovered(graphics, x, cy, LIST, ROW - 1)) graphics.fill(x, cy, x + LIST, cy + ROW - 1, Look.HIGHLIGHT);
			graphics.text(font, Carving.letters(clue.signs()).getVisualOrderText(), x + 3, cy + 3, known.knowsAll(clue.signs()) ? CERTAIN : Look.INK, true);
			String title = font.plainSubstrByWidth(clue.title(), LIST - 42);
			text(graphics, title, x + 40, cy + 3, Look.FAINT);
			clickable(x, cy, LIST, ROW - 1, () -> {
				reading = clue;
				said = "";
			});
		}
		if (clues.size() > ROWS) text(graphics, "Scroll for more", x, y + ROWS * ROW + 3, Look.FAINT);
		y = lines(graphics, reading.title(), side, y, width, Look.GOLD) + 4;
		for (int i = 0; i < reading.signs().size(); i++) {
			int sign = reading.signs().get(i), cx = side + i * (width / 4), cy = y;
			rune(graphics, sign, cx, cy, color(sign));
			text(graphics, font.plainSubstrByWidth(word(sign), width / 4 - 2), cx, cy + 20, color(sign));
			clickable(cx, cy, width / 4 - 2, 30, () -> {
				open(Page.RUNES);
				chosen = sign;
			});
			if (hovered(graphics, cx, cy, width / 4 - 2, 30)) graphics.setTooltipForNextFrame(Component.literal(known.names().get(sign) + ": " + word(sign)), graphics.mouseX(), graphics.mouseY());
		}
		y = lines(graphics, reading.plain(), side, y + 34, width, Look.INK) + 3;
		if (!said.isEmpty()) y = lines(graphics, said, side, y, width, Look.GOLD) + 3;
		if (known.knowsAll(reading.signs())) {
			for (String line : foresee(reading.signs())) y = lines(graphics, line, side, y, width, Look.FAINT);
			return;
		}
		if (reading.signs().stream().allMatch(s -> meaning(s) != null)) {
			button(graphics, "Read it aloud", side, y, width, () -> send(Deed.ALOUD, Optional.empty(), reading.signs()));
			lines(graphics, "If every rune is right, all of them are certain. A wrong word stings.", side, y + 20, width, Look.FAINT);
		} else {
			y = lines(graphics, "Click a rune to pencil in what you think it means.", side, y, width, Look.FAINT) + 3;
			for (var line : font.split(Component.literal(reading.words()), width)) {
				if (y > top + Look.HEIGHT - 20) break;
				graphics.text(font, line, side, y, Look.FAINT, true);
				y += LINE;
			}
		}
	}

	private static List<String> rules() {
		List<String> all = new ArrayList<>(List.of("A power beside a moment does something. Prices can stand anywhere, and whoever names one gets more for it.",
			"Two powers side by side share the work, burst, or become a great word.", "You can put " + known.room() + " runes on one thing."));
		all.addAll(known.rules());
		return all;
	}

	private void drawRules(GuiGraphicsExtractor graphics) {
		int x = left + MARGIN, y = top + TOP, i = 0;
		if (known.direction().isEmpty() && scroll == 0) y = lines(graphics, "On which side of a moment a power has to stand to reach others, and on which to reach yourself, is not the same in every world. Watch runes at work to find out.", x, y, WIDE, Look.GOLD) + 4;
		for (String rule : rules()) {
			if (i++ < scroll) continue;
			if (y > top + Look.HEIGHT - 32) {
				text(graphics, "Scroll for more", x, top + Look.HEIGHT - 20, Look.FAINT);
				return;
			}
			Look.diamond(graphics, x + 5, y + 4, Look.GOLD);
			y = lines(graphics, rule, x + 14, y, WIDE - 14, Look.INK) + 4;
		}
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		int most = known == null ? 0 : page == Page.STONES ? known.clues().size() - ROWS : page == Page.RULES ? rules().size() - 4 : 0;
		scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, Math.max(0, most));
		return true;
	}
}
