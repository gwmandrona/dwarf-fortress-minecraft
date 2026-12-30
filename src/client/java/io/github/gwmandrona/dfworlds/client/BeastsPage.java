package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.archive.Ref;
import io.github.gwmandrona.dfworlds.archive.Shelf;
import io.github.gwmandrona.dfworlds.beast.Form;
import io.github.gwmandrona.dfworlds.creature.Behemoth;
import io.github.gwmandrona.dfworlds.creature.LegendaryBeast;
import io.github.gwmandrona.dfworlds.hunt.Entry;
import io.github.gwmandrona.dfworlds.hunt.HuntPayloads;
import io.github.gwmandrona.dfworlds.hunt.Pages;
import io.github.gwmandrona.dfworlds.monster.Breed;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.social.EntityPortraitWidget;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;

/** The journal's page about beasts: what the player has met on the left, and what they know about one of them on the right. */
final class BeastsPage {
	private static final int ROW = 13, TALL = 48, WIDE = 54;

	/** A clan's name, or one of its beasts. */
	private record Row(String clan, Entry beast) {}

	private final JournalScreen journal;
	/** Null until the server has answered. */
	private List<Entry> beasts;
	private String chosen = "";
	private final Map<String, LivingEntity> bodies = new HashMap<>();

	BeastsPage(JournalScreen journal) { this.journal = journal; }

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(HuntPayloads.Show.TYPE, (show, context) -> {
			if (context.client().gui.screen() instanceof JournalScreen open) open.beasts().beasts = show.beasts();
		});
	}

	void refresh() { ask(""); }

	private void ask(String follow) {
		if (ClientPlayNetworking.canSend(HuntPayloads.Ask.TYPE)) ClientPlayNetworking.send(new HuntPayloads.Ask(follow));
	}

	private List<Row> list() {
		List<Row> rows = new ArrayList<>();
		String clan = "";
		for (Entry each : beasts) {
			if (!each.clan().equals(clan)) rows.add(new Row(clan = each.clan(), null));
			rows.add(new Row(clan, each));
		}
		return rows;
	}

	List<String> idsForTest() { return beasts.stream().map(Entry::id).toList(); }

	void chooseForTest(String id) { chosen = id; }

	int rows() { return beasts == null ? 1 : list().size(); }

	private Entry shown() { return beasts.stream().filter(b -> b.id().equals(chosen)).findFirst().orElseGet(() -> beasts.stream().filter(Entry::tracked).findFirst().orElse(beasts.getFirst())); }

	/** How many lines there are about the chosen one. */
	int lines(int width) { return beasts == null || beasts.isEmpty() ? 1 : words(shown(), width).size() - 3; }

	/** @param scroll how many rows are scrolled away on the left, and lines on the right */
	void draw(GuiGraphicsExtractor graphics, int scroll, int textScroll, int x, int right, int y, int bottom, int width) {
		journal.heading(graphics, "Beasts", x, y + 1, width);
		if (beasts == null) return;
		if (beasts.isEmpty()) {
			journal.lines(graphics, "You have not looked closely at any beast yet. Watch one from a distance. A spyglass helps, and so does crouching.", x, y + 18, width, Look.FAINT);
			return;
		}
		Entry shown = shown();
		int row = y + 17;
		List<Row> rows = list();
		for (Row each : rows.subList(Math.min(scroll, rows.size() - 1), rows.size())) {
			if (row + ROW - 3 > bottom) {
				journal.text(graphics, "...", x + width - 8, bottom - 8, Look.GOLD);
				break;
			}
			if (each.beast == null) {
				journal.text(graphics, each.clan, x, row, Look.GOLD);
			} else {
				Entry beast = each.beast;
				if (beast == shown) graphics.fill(x + 3, row - 2, x + width + 3, row + ROW - 3, Look.HIGHLIGHT);
				journal.clickable(x + 3, row - 2, width, ROW - 1, () -> {
					chosen = beast.id();
					journal.scrollTextToTop();
				});
				journal.text(graphics, journal.fit(beast.title(), width - 50), x + 6, row, beast.tracked() ? Look.GOLD : Look.INK);
				for (int i = 0; i < beast.all(); i++) graphics.fill(x + width - 5 * (beast.all() - i), row + 2, x + width - 5 * (beast.all() - i) + 4, row + 6, i < beast.known() ? Look.GOOD : Look.BAR_BACK);
			}
			row += ROW;
		}
		page(graphics, shown, textScroll, right, y, bottom, width);
	}

	private void page(GuiGraphicsExtractor graphics, Entry beast, int scroll, int x, int y, int bottom, int width) {
		journal.heading(graphics, journal.fit(beast.title(), width - 4), x, y + 1, width);
		y += 16;
		LivingEntity body = body(beast);
		if (body != null) {
			graphics.fill(x, y, x + WIDE, y + TALL, Look.HIGHLIGHT);
			graphics.outline(x, y, WIDE, TALL, Look.FAINT);
			int scale = Math.clamp((int) (Math.min((TALL - 12) / body.getBbHeight(), (WIDE - 16) / body.getBbWidth()) * (body instanceof LegendaryBeast ? 0.6F : 1)), 1, 40);
			EntityPortraitWidget.extractEntityInInventoryFollowsMouse(graphics, x + 1, y + 1, x + WIDE - 1, y + TALL - 1, scale, 0.0625F, body);
		}
		int fx = body == null ? x : x + WIDE + 5, fw = width - (fx - x);
		int fy = journal.lines(graphics, beast.known() == beast.all() ? "You know everything about it" : beast.known() + " of " + beast.all() + " things known", fx, y, fw, beast.known() == beast.all() ? Look.GOOD : Look.FAINT) + 3;
		if (beast.kills() > 0) fy = journal.lines(graphics, beast.kills() + " slain by you", fx, fy, fw, Look.FAINT) + 3;
		if (beast.canTrack()) {
			journal.button(graphics, beast.tracked() ? "Stop" : "Track", fx, fy, Math.min(fw, 50), () -> ask(beast.tracked() ? "-" : beast.id()));
			fy += 18;
		}
		if (beast.figure() >= 0) {
			journal.button(graphics, "Legends", fx, fy, Math.min(fw, 50), () -> LibraryScreen.open(Shelf.PEOPLE, new Ref(Ref.Kind.FIGURE, beast.figure())));
			fy += 18;
		}
		if (beast.tracked()) {
			fy = Math.max(fy, body == null ? fy : y + TALL + 3);
			fy = journal.lines(graphics, "Crouch to see its tracks.", x, fy, width, Look.GOLD);
		}
		y = Math.max(fy + 3, body == null ? fy + 3 : y + TALL + 4);
		List<Text> all = words(beast, width);
		for (Text line : all.subList(Math.clamp(scroll, 0, all.size() - 1), all.size())) {
			if (y + (line.title ? 18 : 9) > bottom) {
				journal.text(graphics, "...", x + width - 8, bottom - 8, Look.GOLD);
				break;
			}
			graphics.text(journal.getFont(), line.words, x, y, line.color, true);
			y += line.last ? 12 : line.title ? 10 : 9;
		}
	}

	/** One line as it stands on the page. */
	private record Text(FormattedCharSequence words, int color, boolean title, boolean last) {}

	private List<Text> words(Entry beast, int width) {
		List<Pages.Line> all = new ArrayList<>(beast.lines());
		for (String note : beast.notes()) all.add(new Pages.Line("", note, true));
		List<Text> lines = new ArrayList<>();
		for (Pages.Line line : all) {
			if (!line.title().isEmpty()) lines.add(new Text(Component.literal(line.title()).getVisualOrderText(), line.known() ? Look.GOLD : Look.FAINT, true, false));
			List<FormattedCharSequence> split = journal.getFont().split(Component.literal(line.text()), width);
			for (int i = 0; i < split.size(); i++) lines.add(new Text(split.get(i), line.known() ? Look.INK : Look.FAINT, false, i == split.size() - 1));
		}
		return lines;
	}

	/** One of these to look at, or null. It is not in the world. */
	private LivingEntity body(Entry beast) {
		return bodies.computeIfAbsent(beast.id(), id -> {
			LivingEntity made = make(beast.body());
			// Whatever is drawn needs a number, and those in the world count up from 1.
			if (made != null) made.setId(-1000 - bodies.size());
			return made;
		});
	}

	private static LivingEntity make(String body) {
		var level = Minecraft.getInstance().level;
		if (body.isEmpty() || level == null) return null;
		if (body.startsWith("form ")) {
			Behemoth made = Behemoth.TYPE.create(level, EntitySpawnReason.LOAD);
			if (made != null) made.setForm(Form.read(body.substring(5)));
			return made;
		}
		if (body.startsWith("breed ")) {
			LegendaryBeast made = LegendaryBeast.TYPE.create(level, EntitySpawnReason.LOAD);
			if (made != null) made.setBreed(Breed.valueOf(body.substring(6)), 0);
			return made;
		}
		if (body.startsWith("cavern ")) return null;
		Entity made = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(body)).create(level, EntitySpawnReason.LOAD);
		return made instanceof LivingEntity living ? living : null;
	}
}
