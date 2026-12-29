package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.market.Want;
import io.github.gwmandrona.dfworlds.trade.Notice;
import io.github.gwmandrona.dfworlds.trade.NoticeBoard;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** What history puts on the notice boards: what a town runs short of, and the quests of its people and of those nearby. */
final class TownNotices {
	/** How far the word of a quest travels, in blocks. */
	private static final int FAR = 4000;

	private TownNotices() {}

	static void init() {
		NoticeBoard.add("want", new Wants());
		NoticeBoard.add("quest", new Quests());
	}

	private static final class Wants implements NoticeBoard.Source {
		@Override
		public List<Notice> notices(ServerLevel level, StoryLevel story, int site, ServerPlayer reader) {
			return StoryModule.livingOf(level).flatMap(living -> living.shortageAt(site)).map(s -> List.of(new Notice("short", Names.sentences(s.ware().word() + " wanted"),
				Want.why(story.history(), s) + " " + Scarcity.plea(s) + " Anyone in town can take it, and will tell you what else would help.", "", Notice.State.NEWS))).orElse(List.of());
		}

		@Override
		public String accept(ServerPlayer player, StoryLevel story, int site, String id) { return null; }
	}

	private static final class Quests implements NoticeBoard.Source {
		@Override
		public List<Notice> notices(ServerLevel level, StoryLevel story, int site, ServerPlayer reader) {
			Set<String> taken = reader == null ? Set.of() : StoryData.of(level).journal(reader.getUUID()).accepted();
			return open(level, story, site).stream().map(q -> new Notice(q.key(), q.title(), text(story, site, q),
				Coins.silverWords(Prices.quest(q.renown())) + (q.renown() >= Prices.CHOICE_RENOWN ? ", and your pick of three things" : ""),
				taken.contains(q.key()) ? Notice.State.TAKEN : Notice.State.OPEN)).toList();
		}

		@Override
		public String accept(ServerPlayer player, StoryLevel story, int site, String id) {
			Quest quest = open(player.level(), story, site).stream().filter(q -> q.key().equals(id)).findFirst().orElse(null);
			if (quest == null) return null;
			StoryData data = StoryData.of(player.level());
			if (data.journal(player.getUUID()).accepted().add(id)) data.setDirty();
			return "You took the notice. It is in your journal now.";
		}
	}

	/** Quests of this town first, then the nearest others. */
	private static List<Quest> open(ServerLevel level, StoryLevel story, int site) {
		return story.questMaker().open(StoryData.of(level).deeds()).stream().filter(q -> q.targetSiteId() >= 0 && far(story, site, q.giverSiteId()) <= FAR)
			.sorted(Comparator.comparingInt((Quest q) -> far(story, site, q.giverSiteId())).thenComparing(Comparator.comparingInt(Quest::renown).reversed()).thenComparing(Quest::key))
			.limit(NoticeBoard.MOST).toList();
	}

	private static int far(StoryLevel story, int site, int other) {
		if (site == other) return 0;
		StoryLevel.PlacedSite from = story.place(site).orElse(null), to = story.place(other).orElse(null);
		return from == null || to == null ? Integer.MAX_VALUE : to.distance(from.centerX(), from.centerZ());
	}

	private static String text(StoryLevel story, int site, Quest quest) {
		String giver = Names.title(story.history().figureName(quest.giverId()));
		String where = quest.giverSiteId() == site ? "here in town" : "in " + Names.title(story.history().siteName(quest.giverSiteId())) + ", " + way(story, site, quest.giverSiteId());
		return "\"" + quest.plea() + "\" " + Names.sentences(Names.title(story.history().siteName(quest.targetSiteId()))) + " is " + way(story, site, quest.targetSiteId())
			+ ". Afterwards go to " + giver + " " + where + ", who pays you.";
	}

	private static String way(StoryLevel story, int site, int goal) {
		if (site == goal) return "right here";
		StoryLevel.PlacedSite from = story.place(site).orElse(null), to = story.place(goal).orElse(null);
		return from == null || to == null ? "far away" : Compass.describe(to.centerX() - from.centerX(), to.centerZ() - from.centerZ());
	}
}
