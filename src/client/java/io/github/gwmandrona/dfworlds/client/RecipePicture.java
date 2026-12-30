package io.github.gwmandrona.dfworlds.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.gwmandrona.dfworlds.guide.GuideBook;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * A recipe of the mod, drawn for the guide. Servers do not tell clients their recipes, so it is read from the mod itself.
 *
 * @param slots  what may lie in each slot, row by row. Several take turns.
 * @param heated true for a furnace instead of a grid
 */
record RecipePicture(List<List<ItemStack>> slots, int columns, ItemStack result, boolean heated) {
	static final int SLOT = 18;
	private static final int ARROW = 22, TITLE = 11;
	/** How long each of several items is shown. */
	private static final int TURN = 1200;
	private static final Map<String, RecipePicture> READ = new HashMap<>();

	static RecipePicture of(String id) {
		return READ.computeIfAbsent(id, RecipePicture::read);
	}

	/** What tags mean depends on the server. */
	static void forget() {
		READ.clear();
	}

	private static RecipePicture read(String id) {
		Identifier name = Identifier.parse(id);
		String file = "/data/" + name.getNamespace() + "/recipe/" + name.getPath() + ".json";
		try (InputStream stream = RecipePicture.class.getResourceAsStream(file)) {
			if (stream == null) {
				throw new IllegalArgumentException("There is no recipe " + id);
			}
			Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8);
			return read(id, JsonParser.parseReader(reader).getAsJsonObject());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static RecipePicture read(String id, JsonObject recipe) {
		JsonObject made = recipe.getAsJsonObject("result");
		ItemStack result = id.equals("dfworlds:guide") ? GuideBook.create()
			: new ItemStack(item(made.get("id").getAsString()), made.has("count") ? made.get("count").getAsInt() : 1);
		List<List<ItemStack>> slots = new ArrayList<>();
		if (recipe.has("pattern")) {
			JsonArray rows = recipe.getAsJsonArray("pattern");
			JsonObject key = recipe.getAsJsonObject("key");
			for (JsonElement row : rows) {
				row.getAsString().chars().forEach(letter -> slots.add(letter == ' ' ? List.of() : stacks(key.get(String.valueOf((char) letter)))));
			}
			return new RecipePicture(slots, rows.get(0).getAsString().length(), result, false);
		}
		if (recipe.has("ingredients")) {
			recipe.getAsJsonArray("ingredients").forEach(each -> slots.add(stacks(each)));
			return new RecipePicture(slots, slots.size() == 4 ? 2 : Math.min(3, slots.size()), result, false);
		}
		slots.add(stacks(recipe.get("ingredient")));
		return new RecipePicture(slots, 1, result, true);
	}

	private static Item item(String id) {
		return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
	}

	private static List<ItemStack> stacks(JsonElement ingredient) {
		if (ingredient.isJsonArray()) {
			return ingredient.getAsJsonArray().asList().stream().flatMap(each -> stacks(each).stream()).toList();
		}
		String id = ingredient.getAsString();
		if (!id.startsWith("#")) {
			return List.of(new ItemStack(item(id)));
		}
		TagKey<Item> tag = TagKey.create(Registries.ITEM, Identifier.parse(id.substring(1)));
		return StreamSupport.stream(BuiltInRegistries.ITEM.getTagOrEmpty(tag).spliterator(), false).map(Holder::value).map(ItemStack::new).toList();
	}

	private int rows() {
		return (slots.size() + columns - 1) / columns;
	}

	private int gridWidth() {
		return columns * SLOT + (heated ? SLOT + 2 : 0);
	}

	int width() {
		return gridWidth() + ARROW + SLOT;
	}

	int height() {
		return TITLE + rows() * SLOT;
	}

	/** Draws one stack, and does whatever follows from pointing at it. */
	interface Pen {
		void draw(GuiGraphicsExtractor graphics, ItemStack stack, int x, int y);
	}

	void draw(GuiGraphicsExtractor graphics, int x, int y, Pen pen) {
		y += TITLE;
		long turn = System.currentTimeMillis() / TURN;
		for (int i = 0; i < slots.size(); i++) {
			List<ItemStack> choice = slots.get(i);
			slot(graphics, choice.isEmpty() ? ItemStack.EMPTY : choice.get((int) (turn % choice.size())), x + i % columns * SLOT, y + i / columns * SLOT, pen);
		}
		int middle = y + rows() * SLOT / 2;
		if (heated) {
			// Without a frame, because it is where this happens and not what goes in.
			pen.draw(graphics, new ItemStack(Items.FURNACE), x + SLOT + 2, middle - 8);
		}
		int arrow = x + gridWidth() + 5;
		graphics.fill(arrow, middle - 1, arrow + 9, middle + 1, Look.FAINT);
		for (int column = 0; column < 4; column++) {
			graphics.fill(arrow + 8 + column, middle - 4 + column, arrow + 9 + column, middle + 4 - column, Look.FAINT);
		}
		slot(graphics, result, x + gridWidth() + ARROW, middle - SLOT / 2, pen);
	}

	private static void slot(GuiGraphicsExtractor graphics, ItemStack stack, int x, int y, Pen pen) {
		graphics.fill(x, y, x + SLOT - 1, y + SLOT - 1, Look.BAR_BACK);
		graphics.outline(x, y, SLOT - 1, SLOT - 1, 0x40ffffff);
		if (!stack.isEmpty()) {
			pen.draw(graphics, stack, x + 1, y + 1);
		}
	}
}
