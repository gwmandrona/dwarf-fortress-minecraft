package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.fighting.Fighting;
import io.github.gwmandrona.dfworlds.fighting.FightingPayloads;
import io.github.gwmandrona.dfworlds.fighting.Move;
import io.github.gwmandrona.dfworlds.fighting.Stance;
import io.github.gwmandrona.dfworlds.fighting.Training;
import io.github.gwmandrona.dfworlds.fighting.Weapon;
import java.util.Locale;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** The keys for special moves, and what the screen shows about them during a fight. */
final class MovesClient {
	/** Ticks for which the names of the moves stay after something about them has changed. */
	private static final int NAMES = 80, CALL = 26;
	private static final int UNLIT = 0x60ffffff;

	private static KeyMapping moveKey;
	private static KeyMapping pageKey;

	private static FightingPayloads.Known known = new FightingPayloads.Known(new Training(), java.util.List.of(), false);
	private static float focus = 1;
	private static float shown = 1;
	private static String call = "";
	private static int callColor, callLeft, namesLeft;
	private static FightingPayloads.Cue cue;
	private static int cueLeft;
	private static Weapon held;

	private MovesClient() {
	}

	static KeyMapping moveKey() {
		return moveKey;
	}

	static KeyMapping pageKey() {
		return pageKey;
	}

	static FightingPayloads.Known known() {
		return known;
	}

	static void register() {
		moveKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.dfworlds.move", InputConstants.KEY_V, KeyMapping.Category.GAMEPLAY));
		pageKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.dfworlds.moves", InputConstants.UNKNOWN.getValue(), KeyMapping.Category.GAMEPLAY));
		ClientPlayNetworking.registerGlobalReceiver(FightingPayloads.Known.TYPE, (now, context) -> {
			known = now;
			namesLeft = NAMES;
			Minecraft client = context.client();
			if (now.opens() && !(client.gui.screen() instanceof MovesScreen)) {
				client.gui.setScreen(new MovesScreen());
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(FightingPayloads.Focus.TYPE, (now, context) -> {
			if (Math.floor(now.focus()) != Math.floor(focus)) {
				namesLeft = NAMES;
			}
			focus = now.focus();
		});
		ClientPlayNetworking.registerGlobalReceiver(FightingPayloads.Call.TYPE, (now, context) -> {
			call = now.words();
			callColor = now.color();
			callLeft = CALL;
		});
		ClientPlayNetworking.registerGlobalReceiver(FightingPayloads.Cue.TYPE, (now, context) -> {
			cue = now;
			cueLeft = now.ticks();
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			known = new FightingPayloads.Known(new Training(), java.util.List.of(), false);
			focus = 1;
			cueLeft = 0;
			callLeft = 0;
		}));
		ClientTickEvents.END_CLIENT_TICK.register(MovesClient::tick);
	}

	private static void tick(Minecraft client) {
		while (moveKey.consumeClick()) {
			if (client.player != null && ClientPlayNetworking.canSend(FightingPayloads.Use.TYPE)) {
				ClientPlayNetworking.send(new FightingPayloads.Use(client.options.keyShift.isDown()));
			}
		}
		while (pageKey.consumeClick()) {
			openPage();
		}
		callLeft = Math.max(0, callLeft - 1);
		cueLeft = Math.max(0, cueLeft - 1);
		namesLeft = Math.max(0, namesLeft - 1);
		shown += (focus - shown) * 0.5F;
		Weapon now = client.player == null ? null : Fighting.weaponOf(client.player);
		if (now != held) {
			held = now;
			namesLeft = NAMES;
		}
	}

	static void openPage() {
		if (Minecraft.getInstance().player != null && ClientPlayNetworking.canSend(FightingPayloads.Ask.TYPE)) {
			ClientPlayNetworking.send(new FightingPayloads.Ask());
		}
	}

	static void choose(Weapon weapon, FightingPayloads.Place place, int what) {
		ClientPlayNetworking.send(new FightingPayloads.Choose(weapon, place, what));
	}

	// --- Pictures ------------------------------------------------------------------------------------------------------------

	static void icon(GuiGraphicsExtractor graphics, Move move, int x, int y) {
		icon(graphics, move.name(), x, y);
	}

	static void icon(GuiGraphicsExtractor graphics, Stance stance, int x, int y) {
		icon(graphics, "stance_" + stance.name(), x, y);
	}

	/** The weapon itself, or a hand. */
	static void icon(GuiGraphicsExtractor graphics, Weapon weapon, int x, int y) {
		if (weapon == Weapon.FISTS) {
			icon(graphics, Move.PALM, x, y);
		} else {
			graphics.item(Fighting.sample(weapon), x, y);
		}
	}

	private static void icon(GuiGraphicsExtractor graphics, String name, int x, int y) {
		graphics.blit(GuiPipeline.TEXTURED, Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "textures/gui/moves/" + name.toLowerCase(Locale.ROOT) + ".png"), x, y, 0, 0, 16, 16, 16, 16);
	}

	/** What to press for the first or the second move. */
	static String press(boolean other) {
		String key = moveKey.isUnbound() ? "(not set)" : moveKey.getTranslatedKeyMessage().getString();
		return other ? Minecraft.getInstance().options.keyShift.getTranslatedKeyMessage().getString() + " + " + key : key;
	}

	// --- During a fight --------------------------------------------------------------------------------------------------------

	static void draw(GuiGraphicsExtractor graphics) {
		Minecraft client = Minecraft.getInstance();
		int middle = graphics.guiWidth() / 2, y = graphics.guiHeight() / 2;
		if (cueLeft > 0 && cue != null) {
			drawCue(client, graphics, middle, y);
		}
		if (callLeft > 0) {
			int width = Glass.widthOf(call);
			Glass.small(graphics, call, middle - width / 2, y + 24, Glass.faded(0xff000000 | callColor, Math.min(1, callLeft / 8F)));
		}
		Training.Choice choice = held == null ? Training.Choice.NONE : known.training().choice(held);
		if (choice.first() == null && choice.second() == null) {
			return;
		}
		for (int i = 0; i < Move.FOCUS; i++) {
			pip(graphics, middle - 12 + i * 9, y + 13, Math.clamp(shown - i, 0, 1));
		}
		if (namesLeft > 0 && callLeft == 0) {
			float alpha = Math.min(1, namesLeft / 15F);
			names(graphics, choice, middle, y + 24, alpha);
		}
	}

	private static void names(GuiGraphicsExtractor graphics, Training.Choice choice, int middle, int y, float alpha) {
		for (boolean other : new boolean[] {false, true}) {
			Move move = choice.move(other);
			if (move != null) {
				String words = press(other) + "  " + move.title();
				Glass.small(graphics, words, middle - Glass.widthOf(words) / 2, y, Glass.faded(focus >= move.cost() ? Look.INK : 0xff8a8a92, alpha));
				y += Glass.lineHeight();
			}
		}
	}

	/** A small diamond that fills up from below. */
	private static void pip(GuiGraphicsExtractor graphics, int x, int y, float full) {
		for (int row = 0; row < 7; row++) {
			int half = 3 - Math.abs(row - 3);
			boolean lit = (6 - row) / 7F < full;
			graphics.fill(x + 3 - half, y + row, x + 4 + half, y + row + 1, lit ? full >= 1 ? 0xfff0c050 : 0xffa88a44 : 0x70000000);
			if (!lit) {
				graphics.fill(x + 3 - half, y + row, x + 4 - half, y + row + 1, UNLIT);
				graphics.fill(x + 3 + half, y + row, x + 4 + half, y + row + 1, UNLIT);
			}
		}
	}

	private static void drawCue(Minecraft client, GuiGraphicsExtractor graphics, int middle, int y) {
		Entity foe = client.level.getEntity(cue.entity());
		if (foe == null || !foe.isAlive()) {
			return;
		}
		int color = 0xff000000 | cue.sign().color();
		int top = y - 46;
		String title = cue.sign().title() + where(client, foe);
		int width = Math.max(Glass.widthOf(title), 60);
		graphics.fill(middle - width / 2 - 5, top - 3, middle + width / 2 + 5, top + Glass.lineHeight() + 4, 0x90101014);
		Glass.small(graphics, title, middle - Glass.widthOf(title) / 2, top, color);
		int left = Math.round((width + 2) * (cueLeft / (float) cue.ticks()));
		graphics.fill(middle - left / 2, top + Glass.lineHeight() + 1, middle + (left + 1) / 2, top + Glass.lineHeight() + 3, color);
		if (cue.advice()) {
			String advice = cue.sign().advice();
			Glass.small(graphics, advice, middle - Glass.widthOf(advice) / 2, top + Glass.lineHeight() + 7, Look.INK);
		}
	}

	/** For those whom the player does not look at. */
	private static String where(Minecraft client, Entity foe) {
		Vec3 there = foe.position().subtract(client.player.position()).multiply(1, 0, 1).normalize(), look = Vec3.directionFromRotation(0, client.player.getYRot());
		double ahead = look.dot(there);
		if (ahead > 0.6) {
			return "";
		}
		return ahead < -0.6 ? ", behind you" : look.x * there.z - look.z * there.x > 0 ? ", to your right" : ", to your left";
	}
}
