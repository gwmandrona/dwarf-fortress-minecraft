package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.doom.Doom;
import io.github.gwmandrona.dfworlds.doom.DoomData;
import io.github.gwmandrona.dfworlds.doom.DoomModule;
import io.github.gwmandrona.dfworlds.doom.Truth;
import io.github.gwmandrona.dfworlds.civic.Purse;
import io.github.gwmandrona.dfworlds.ui.RealmView;
import io.github.gwmandrona.dfworlds.ui.RealmView.Button;
import io.github.gwmandrona.dfworlds.ui.RealmView.Look;
import io.github.gwmandrona.dfworlds.ui.RealmView.Row;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;

/** The journal's page about the great threat: on the left what the player knows of it, on the right what stands for it and against it. */
final class ThreatPage {
	private static final String MARK = "mark:";

	private ThreatPage() {}

	static RealmView view(ServerPlayer player) {
		Threat threat = Threat.at(player).orElse(null);
		if (threat == null || threat.doom() == null) return new RealmView(List.of(Row.of(Look.HEADING, "No great threat"), Row.of(Look.PLAIN, "Nothing threatens the whole world right now.")), List.of());
		Doom doom = threat.doom();
		List<Row> left = new ArrayList<>(), right = new ArrayList<>();
		left.add(Row.of(Look.HEADING, Names.sentences(doom.title())));
		left.add(Row.of(Look.BAD, doom.fate() == Doom.Fate.TRIUMPHANT ? "Triumphant" : doom.stageTitle() + ", stage " + doom.stage() + " of " + Doom.LAST_STAGE));
		left.add(Row.of(Look.FAINT, Threat.outlook(doom)));
		left.add(Row.of(Look.HEADING, "What you found out"));
		for (Truth truth : Truth.values()) {
			boolean known = threat.knows(player, truth);
			left.add(Row.of(known ? Look.GOOD : Look.PLAIN, truth.title()));
			left.add(Row.of(Look.FAINT, known ? threat.tell(truth) : "Ask in towns, or take a page from one of its heralds."));
		}
		left.add(Row.of(Look.HEADING, "How it can end"));
		left.add(Row.of(Look.PLAIN, "Kill it at its seat. Each foothold that stands shields it, and a shard makes it reel."));
		left.add(Row.of(Look.PLAIN, "Bind it with shards from four hearts, one in each anchor at its seat. You have " + Purse.count(player, DoomModule.SHARD) + (threat.data().lit() == 0 ? "." : ", and " + threat.data().lit() + " burn there.")));
		left.add(Row.of(Look.PLAIN, threat.knows(player, Truth.NAME) && threat.knows(player, Truth.CAUSE) ? "Lay it to rest with the " + doom.origin().token() + ". Ask in " + threat.townName(doom.memory()) + "." : "Lay it to rest. Find out who it is and why it came."));
		int needed = Doom.alliesNeeded(ThreatTalk.peoples(threat));
		left.add(Row.of(Look.PLAIN, doom.march() >= 0 ? "Your allies march. It will be decided within a season." : "Have the peoples march. " + Math.min(doom.allies().size(), needed) + " of " + needed + " have sworn to" + (doom.allies().size() < needed ? "." : ", and it would go well " + ThreatTalk.chance(doom) + ". Ask one of their leaders.")));

		right.add(Row.of(Look.HEADING, "Its places"));
		if (threat.knows(player, Truth.SEAT)) right.add(place(threat, player, DoomData.SEAT, "Its seat"));
		if (doom.standing().isEmpty()) right.add(Row.of(Look.PLAIN, doom.stage() < 2 ? "It has no footholds yet." : "No foothold stands."));
		doom.standing().stream().sorted(Comparator.comparingInt(h -> h.at().distance(player.getBlockX(), player.getBlockZ()))).forEach(h -> right.add(place(threat, player, h.id(), "A foothold")));
		long gone = doom.holds().stream().filter(h -> !h.stands()).count();
		if (gone > 0) right.add(Row.of(Look.GOOD, gone == 1 ? "One foothold lies in ruins." : gone + " footholds lie in ruins."));
		right.add(Row.of(Look.HEADING, "Who stands against it"));
		if (doom.allies().isEmpty()) right.add(Row.of(Look.PLAIN, "No people has sworn to fight it. Ask whoever leads them."));
		doom.allies().stream().sorted().forEach(a -> right.add(Row.of(Look.GOOD, Names.title(threat.story().history().entityName(a)))));
		right.add(Row.of(Look.HEADING, "Towns that are ready"));
		if (doom.ready().isEmpty()) right.add(Row.of(Look.PLAIN, "None. Ask in a town what it needs to hold out."));
		doom.ready().stream().sorted().forEach(s -> right.add(Row.of(Look.GOOD, threat.townName(s))));
		return new RealmView(left, right);
	}

	private static Row place(Threat threat, ServerPlayer player, int hold, String what) {
		Doom.Spot at = threat.spot(hold);
		return new Row(hold == DoomData.SEAT ? Look.BAD : Look.PLAIN, what + ", " + Compass.describe(at.x() - player.getBlockX(), at.z() - player.getBlockZ()) + ".", List.of(new Button("Put on the map", MARK + hold, "You will find it on the world map and the compass.", true, false)));
	}

	/** The action comes from the client, so nothing about it is certain. */
	static void act(Threat threat, ServerPlayer player, String action) {
		if (threat.doom() == null || !action.startsWith(MARK)) return;
		if (threat.knows(player, Truth.SEAT) && action.equals(MARK + DoomData.SEAT)) threat.mark(player, DoomData.SEAT);
		threat.doom().standing().stream().filter(h -> action.equals(MARK + h.id())).forEach(h -> threat.mark(player, h.id()));
	}
}
