package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.Blaze3D;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.embark.Setting;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.ui.WorldCard;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

/** The worlds that a new game can be made from: one that the mod makes up, those that come with it, and the player's own. */
final class WorldPickScreen extends StoneScreen {
	private static final int ROW = 21;
	private static final int ROWS = 7;
	private static final int MAP = 80;
	/** How often to look for worlds that were added while this page is open, in ticks. */
	private static final int LOOK_AGAIN = 40;
	/** In place of a world's name, for the row that explains how to add one. */
	private static final String HELP = "/help";
	/** How long to wait after the last key before a new world is made from a number, in ticks. */
	private static final int TYPED = 15;
	private static final int LONGEST_NUMBER = 18;
	/** Large worlds take a lot of memory to read, so they are read one after another. */
	private static final Object ONE_AT_A_TIME = new Object();

	/** @param problem why the world cannot be played, or null */
	private record Preview(WorldCard card, String problem) {
	}

	private final CreateWorldScreen parent;
	private final Map<String, Preview> looks = new HashMap<>();
	/** The new world that is on offer now. */
	private String fresh;
	private List<ExportLibrary.Listing> worlds;
	private EditBox number;
	private int typed = -1;
	/** Read from another thread, which skips worlds that the player has already moved on from. */
	private volatile String chosen;
	private String reading;
	private int scroll;
	private int age;
	private SketchTexture texture;

	WorldPickScreen(CreateWorldScreen parent, String current) {
		super(Component.translatable("selectWorld.dfworlds.pick"));
		this.parent = parent;
		fresh = ExportLibrary.isNew(current) ? current : another();
		worlds = listings();
		chosen = worlds.stream().anyMatch(world -> world.name().equals(current)) ? current : worlds.get(1).name();
		scroll = Math.clamp(worlds.stream().map(ExportLibrary.Listing::name).toList().indexOf(chosen) - ROWS + 1, 0, mostScroll());
	}

	/** The new one first, because it is the only one that nobody has seen before. */
	private List<ExportLibrary.Listing> listings() {
		List<ExportLibrary.Listing> all = new ArrayList<>(List.of(new ExportLibrary.Listing(fresh, "A new world", "")));
		all.addAll(DfWorldsMod.library().listings());
		return all;
	}

	private static String another() { return ExportLibrary.newName(ThreadLocalRandom.current().nextInt(1, 1_000_000_000)); }

	@Override
	protected void init() {
		super.init();
		number = new EditBox(font, 0, 0, PAGE / 2 - 2, 16, Component.literal("Number"));
		number.setMaxLength(LONGEST_NUMBER);
		number.setHint(Component.literal("Number"));
		number.setValue(String.valueOf(ExportLibrary.numberOf(fresh)));
		number.setResponder(text -> typed = age + TYPED);
		typed = -1;
		// Not a renderable widget, because those are drawn before the stone.
		addWidget(number);
	}

	/** Words work too, as they do for Minecraft's own seeds. */
	private void offer(String name) {
		if (name.equals(fresh)) return;
		boolean here = chosen.equals(fresh);
		looks.remove(fresh);
		fresh = name;
		worlds = listings();
		if (here) choose(fresh);
	}

	private static String named(String text) {
		try {
			return ExportLibrary.newName(Long.parseLong(text.strip()));
		} catch (NumberFormatException e) {
			return ExportLibrary.newName(text.strip().hashCode());
		}
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public void removed() {
		closeMap();
	}

	private void closeMap() {
		if (texture != null) {
			texture.close();
			texture = null;
		}
	}

	private int mostScroll() {
		return Math.max(0, worlds.size() + 1 - ROWS);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, mostScroll());
		return true;
	}

	@Override
	public void tick() {
		if (++age % LOOK_AGAIN == 0) {
			worlds = listings();
			scroll = Math.min(scroll, mostScroll());
			if (!chosen.equals(HELP) && worlds.stream().noneMatch(world -> world.name().equals(chosen))) {
				choose(worlds.get(1).name());
			}
			// A player who is told that a file is missing adds it and looks here again.
			looks.values().removeIf(look -> look.problem() != null);
		}
		if (typed >= 0 && age >= typed) {
			typed = -1;
			if (!number.getValue().isBlank()) offer(named(number.getValue()));
		}
		read(chosen);
	}

	private void choose(String name) {
		if (!name.equals(chosen)) {
			chosen = name;
			closeMap();
		}
	}

	private void read(String name) {
		if (reading != null || name.equals(HELP) || looks.containsKey(name)) {
			return;
		}
		reading = name;
		Util.backgroundExecutor().execute(() -> {
			Preview look = null;
			synchronized (ONE_AT_A_TIME) {
				if (name.equals(chosen)) {
					look = look(name);
				}
			}
			Preview seen = look;
			minecraft.execute(() -> {
				reading = null;
				if (seen != null) {
					looks.put(name, seen);
				}
			});
		});
	}

	private static Preview look(String name) {
		try {
			// A new world takes a moment to make, and is most likely played next.
			return new Preview(WorldCard.of(ExportLibrary.isNew(name) ? DfWorldsMod.library().load(name) : DfWorldsMod.library().peek(name)), null);
		} catch (RuntimeException e) {
			DfWorldsMod.LOGGER.warn("Could not read the Dwarf Fortress world {}", name, e);
			Throwable cause = e.getCause() == null ? e : e.getCause();
			return new Preview(null, cause.getMessage() == null ? cause.toString() : cause.getMessage());
		}
	}

	/** True once the world on the right can be played. */
	boolean isReady() {
		return typed < 0 && looks.containsKey(chosen) && looks.get(chosen).card() != null;
	}

	@Override
	protected void draw(GuiGraphicsExtractor graphics) {
		Look.panel(graphics, left, top, true);
		int x = left + MARGIN, y = top + MARGIN, right = left + Look.WIDTH - MARGIN - PAGE;
		heading(graphics, "Choose a world", x, y + 1, PAGE);
		int rowY = y + 18;
		for (int i = scroll; i < Math.min(scroll + ROWS, worlds.size() + 1); i++) {
			if (i == worlds.size()) {
				row(graphics, x, rowY, HELP, "Add your own", "From Dwarf Fortress");
			} else {
				ExportLibrary.Listing world = worlds.get(i);
				row(graphics, x, rowY, world.name(), world.title(), ExportLibrary.isNew(world.name()) ? "Different every time" : world.isBuiltIn() ? "Comes with the mod" : "Your own");
			}
			rowY += ROW;
		}
		int bottom = top + Look.HEIGHT - MARGIN - 16;
		if (worlds.size() + 1 > ROWS) {
			String shown = scroll + 1 + "-" + Math.min(worlds.size() + 1, scroll + ROWS) + " of " + (worlds.size() + 1);
			text(graphics, shown, x + PAGE - font.width(shown), y + 1, Look.FAINT);
		}
		if (chosen.equals(HELP)) {
			help(graphics, right, y, bottom);
			return;
		}
		ExportLibrary.Listing world = worlds.stream().filter(each -> each.name().equals(chosen)).findFirst().orElse(worlds.getFirst());
		world(graphics, world, looks.get(chosen), right, y);
		if (chosen.equals(fresh)) {
			number.setPosition(right, bottom - 19);
			number.extractRenderState(graphics);
			button(graphics, "Another one", right + PAGE / 2 + 2, bottom - 19, PAGE - PAGE / 2 - 2, () -> {
				String name = another();
				number.setValue(String.valueOf(ExportLibrary.numberOf(name)));
				typed = -1;
				offer(name);
			});
		} else {
			// Out of the way of clicks.
			number.setPosition(-1000, -1000);
			number.setFocused(false);
		}
		if (isReady()) {
			button(graphics, "Choose this world", right, bottom, PAGE, () -> {
				WorldPicker.choose(parent, chosen);
				onClose();
			});
		} else {
			button(graphics, "Back", right, bottom, PAGE, this::onClose);
		}
	}

	private void row(GuiGraphicsExtractor graphics, int x, int y, String name, String title, String detail) {
		boolean here = name.equals(chosen);
		if (here || hovered(graphics, x - 3, y - 3, PAGE + 6, ROW)) {
			graphics.fill(x - 3, y - 3, x + PAGE + 3, y + ROW - 3, Look.HIGHLIGHT);
		}
		text(graphics, font.plainSubstrByWidth(title, PAGE), x, y, here ? Look.GOLD : Look.INK);
		text(graphics, detail, x, y + 9, Look.FAINT);
		clickable(x - 3, y - 3, PAGE + 6, ROW, () -> choose(name));
	}

	private void world(GuiGraphicsExtractor graphics, ExportLibrary.Listing world, Preview look, int x, int y) {
		WorldCard card = look == null ? null : look.card();
		title(graphics, card == null || card.setting().world().isEmpty() ? world.title() : card.setting().world(), x, y + 1);
		if (look == null) {
			lines(graphics, ExportLibrary.isNew(world.name()) ? "Raising mountains, and letting the first hundred years go by..." : "Reading its history...", x, y + 18, PAGE, Look.FAINT);
			return;
		}
		if (card == null) {
			int below = lines(graphics, "This world cannot be played yet.", x, y + 18, PAGE, Look.INK) + 5;
			lines(graphics, look.problem(), x, below, PAGE, Look.BAD);
			return;
		}
		if (texture == null) {
			texture = new SketchTexture(card.sketch());
		}
		int mapX = x + (PAGE - MAP) / 2, mapY = y + 16;
		graphics.fill(mapX - 1, mapY - 1, mapX + MAP + 1, mapY + MAP + 1, Look.BAR_BACK);
		int width = card.sketch().width(), height = card.sketch().height();
		graphics.blit(GuiPipeline.TEXTURED, texture.location(), mapX, mapY, 0, 0, MAP, MAP, width, height, width, height);
		Setting setting = card.setting();
		int below = lines(graphics, "%d years of history, %d towns, %d ruins, %d beasts".formatted(setting.year(), setting.towns(), setting.ruins(), setting.beasts()),
			x, mapY + MAP + 5, PAGE, Look.GOLD) + 3;
		String more = world.about().isEmpty() ? "Home to " + String.join(", ", card.peoples()) + "." : world.about();
		below = lines(graphics, more, x, below, PAGE, Look.INK) + 3;
		if (!ExportLibrary.isNew(world.name()) && below + 9 <= top + Look.HEIGHT - MARGIN - 18) {
			text(graphics, "%,d blocks across".formatted(card.blocks()), x, below, Look.FAINT);
		}
	}

	/** Like a heading, but a long name loses its bold letters before it loses words. */
	private void title(GuiGraphicsExtractor graphics, String name, int x, int y) {
		if (font.width(Component.literal(name).withStyle(style -> style.withBold(true))) <= PAGE) {
			heading(graphics, name, x, y, PAGE);
		} else {
			heading(graphics, "", x, y, PAGE);
			text(graphics, font.plainSubstrByWidth(name, PAGE), x, y, Look.INK);
		}
	}

	private void help(GuiGraphicsExtractor graphics, int x, int y, int bottom) {
		heading(graphics, "Add your own", x, y + 1, PAGE);
		int below = lines(graphics, "If you have Dwarf Fortress and DFHack, you can play in any world you make there.", x, y + 18, PAGE, Look.INK) + 5;
		below = lines(graphics, "Open Legends, press Export XML, and put the new files in the mod's folder, in a folder of their own or as a zip.", x, below, PAGE, Look.INK) + 5;
		lines(graphics, "A zip from a friend works too. It shows up here right away.", x, below, PAGE, Look.INK);
		button(graphics, "Open the folder", x, bottom, PAGE, () -> {
			DfWorldsMod.library().createFolder();
			Blaze3D.openPath(DfWorldsMod.library().folder());
		});
	}
}
