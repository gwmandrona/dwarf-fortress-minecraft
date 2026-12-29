package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.property.Holding;
import io.github.gwmandrona.dfworlds.ui.RealmView;
import io.github.gwmandrona.dfworlds.ui.RealmView.Button;
import io.github.gwmandrona.dfworlds.ui.RealmView.Look;
import io.github.gwmandrona.dfworlds.ui.RealmView.Row;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;

/** The journal's page about land and houses: what the player owns on the left, and what that is good for on the right. */
final class HomePage {
	private static final String SHOW = "show ", SHARE = "share ";

	private HomePage() {}

	static RealmView view(ServerPlayer player, StoryLevel story) {
		PropertyData data = PropertyData.of(player.level());
		List<Row> own = new ArrayList<>(), about = new ArrayList<>();
		List<Holding> all = data.holdings(player.getUUID());
		own.add(Row.of(Look.HEADING, "Your homes"));
		if (all.isEmpty()) {
			own.add(Row.of(Look.PLAIN, "You own no land and no house."));
			own.add(Row.of(Look.FAINT, "Whoever speaks for a town sells both. The notice board in a trading hall says who that is."));
		}
		LivingWorld living = StoryModule.livingOf(player.level()).orElse(null);
		for (Holding holding : all) {
			StoryLevel.PlacedSite place = story.place(holding.site()).orElse(null);
			if (place == null) continue;
			own.add(Row.of(holding.state() == Holding.State.HELD ? Look.GOOD : Look.BAD, (holding.kind().isLand() && holding.house() >= 0 ? "Land with a house" : holding.kind().title()) + " in " + Names.title(place.site().name())));
			own.add(Row.of(Look.FAINT, Property.about(story, place, holding)));
			own.add(Row.of(Look.PLAIN, "It is " + Compass.describe(holding.x() - player.getBlockX(), holding.z() - player.getBlockZ()) + ". You paid " + Coins.words(holding.paid()) + " in all, in the year " + holding.year() + "."));
			switch (holding.state()) {
				case TAKEN -> own.add(Row.of(Look.BAD, "The new rulers do not accept that it is yours. Pay them, or win their respect."));
				case ALONE -> own.add(Row.of(Look.BAD, "Nobody else lives in that town any more, and nobody buys it."));
				case HELD -> {
					if (living != null && Property.isBeingBuilt(player.level(), living, holding)) own.add(Row.of(Look.PLAIN, "Townspeople are building a house there."));
				}
			}
			boolean shared = data.owner(player.getUUID()).shared.contains(holding.id());
			own.add(new Row(Look.PLAIN, "", List.of(new Button("Show edges", SHOW + holding.id(), "Outlines it in the world for two minutes.", true, false),
				new Button(shared ? "Lock" : "Share", SHARE + holding.id(), shared ? "Other players may take things from your chests there. After this, it counts as theft again." : "Lets other players take things from your chests there. Now it counts as theft.", true, false))));
		}
		about.add(Row.of(Look.HEADING, "At home"));
		if (Property.isRested(player)) about.add(Row.of(Look.GOOD, "You are well rested, and learn faster until tomorrow."));
		about.add(Row.of(Look.PLAIN, "What you own, you build on as you like. No neighbor moves in, and the town's builders stay away from it."));
		about.add(Row.of(Look.PLAIN, "A night in your own bed heals you, and you learn a quarter faster for a day."));
		about.add(Row.of(Look.PLAIN, "Monsters do not appear there in the dark, and the townspeople see it as theft if somebody else takes your things."));
		about.add(Row.of(Look.PLAIN, "Neighbors pay 5% less in the town's trading hall."));
		about.add(Row.of(Look.FAINT, "You can own " + Property.MOST + " places in each town. Whoever you play next inherits them."));
		return new RealmView(own, about);
	}

	/** The action comes from the client, so nothing about it is certain. */
	static void act(ServerPlayer player, String action) {
		PropertyData data = PropertyData.of(player.level());
		Holding holding = data.holdings(player.getUUID()).stream().filter(h -> action.endsWith(" " + h.id())).findFirst().orElse(null);
		if (holding == null) return;
		if (action.startsWith(SHOW)) Property.outline(player, holding, true);
		if (action.startsWith(SHARE)) {
			List<Integer> shared = data.owner(player.getUUID()).shared;
			if (!shared.remove((Integer) holding.id())) shared.add(holding.id());
			data.setDirty();
		}
	}
}
