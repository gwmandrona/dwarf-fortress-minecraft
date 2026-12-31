package io.github.gwmandrona.dfworlds.guild;

import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.ui.RealmView;
import io.github.gwmandrona.dfworlds.ui.RealmView.Button;
import io.github.gwmandrona.dfworlds.ui.RealmView.Look;
import io.github.gwmandrona.dfworlds.ui.RealmView.Row;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** The journal's page about guilds: on the left what the player has to do with them, on the right those that they could join. */
final class GuildPage {
	private static final String DROP = "drop:", LEAVE = "leave:";
	/** As many of a craft as one reads about. */
	private static final int NEAREST = 3;

	private GuildPage() {}

	static RealmView view(ServerPlayer player) {
		ServerLevel level = player.level();
		GuildData.Member member = GuildData.of(player);
		List<Row> mine = new ArrayList<>(), others = new ArrayList<>();
		mine.add(Row.of(Look.HEADING, "Your guilds"));
		if (member.places().isEmpty()) {
			mine.add(Row.of(Look.PLAIN, "You belong to no guild."));
			mine.add(Row.of(Look.FAINT, "Go to one of their houses and ask whoever keeps it. You can be in one guild of each craft."));
		}
		for (GuildData.Place place : member.places()) {
			Chapter chapter = GuildModule.chapter(level, place.guild());
			if (chapter != null) place(player, member, chapter, place, mine);
		}
		if (!member.secrets().isEmpty()) {
			mine.add(Row.of(Look.HEADING, "Secrets you know"));
			member.secrets().forEach(secret -> {
				mine.add(Row.of(Look.GOOD, secret.title()));
				mine.add(Row.of(Look.FAINT, secret.effect()));
			});
		}
		long day = GuildData.today(level);
		if (!member.towns(day).isEmpty()) {
			mine.add(Row.of(Look.HEADING, "What towns say of you"));
			member.towns(day).forEach(site -> mine.add(Row.of(member.heat(site, day) >= Heat.SEARCH ? Look.BAD : Look.FAINT, GuildModule.townName(level, site) + ": " + Heat.words(member.heat(site, day)))));
		}
		int here = StoryModule.storyOf(level).flatMap(s -> s.places().stream().min(Comparator.comparingInt(p -> p.distance(player.getBlockX(), player.getBlockZ())))).map(p -> p.site().id()).orElse(-1);
		for (Craft craft : Craft.values()) {
			others.add(Row.of(Look.HEADING, "Guilds of " + craft.title()));
			List<Chapter> known = StoryModule.guilds(level).stream().filter(c -> c.guild().craft() == craft && c.stands() && GuildModule.knows(player, c))
				.sorted(Comparator.comparingInt((Chapter c) -> nearest(level, here, c))).limit(NEAREST).toList();
			if (known.isEmpty()) others.add(Row.of(Look.FAINT, craft.isSecret() ? "Nobody knows where they meet. But they know who is good at what they do." : "There are none in this world."));
			known.forEach(chapter -> guild(level, member, chapter, others));
		}
		return new RealmView(mine, others);
	}

	private static int nearest(ServerLevel level, int here, Chapter chapter) { return chapter.houses().stream().mapToInt(h -> GuildModule.distance(level, here, h)).min().orElse(Integer.MAX_VALUE); }

	private static void place(ServerPlayer player, GuildData.Member member, Chapter chapter, GuildData.Place place, List<Row> rows) {
		ServerLevel level = player.level();
		Guild guild = chapter.guild();
		rows.add(Row.of(Look.GOOD, guild.title()));
		if (!chapter.stands()) {
			rows.add(Row.of(Look.BAD, "This guild is no more. What you learned there stays with you."));
		} else if (!place.isMember()) {
			rows.add(Row.of(Look.PLAIN, "They want to see what you can do before they take you."));
		} else {
			GuildRank next = place.rank().next();
			int missing = next == null ? 0 : next.honor(guild.temper()) - place.honor();
			rows.add(Row.of(Look.PLAIN, "You are a " + place.rank().title() + " of these " + guild.craft().title() + "."));
			rows.add(Row.of(Look.FAINT, chapter.hero().equals(io.github.gwmandrona.dfworlds.story.Legends.nameOf(player)) ? "You lead it." : next == null ? "You could lead it." : missing > 0 ? missing + " more honor until you can become a " + next.title() + "."
				: "You have done enough to become a " + next.title() + ". Ask about it."));
			if (chapter.feud()) rows.add(Row.of(Look.BAD, "There is a feud with " + GuildModule.nameOf(level, guild.rival()) + "."));
		}
		for (GuildTask task : member.tasks()) {
			if (task.guild() != guild.id()) continue;
			boolean ready = GuildWork.isReady(player, task);
			rows.add(new Row(ready ? Look.GOOD : Look.PLAIN, GuildWork.heading(level, task) + (ready && task.kind() != GuildTask.Kind.LETTER ? ". You have it." : ""),
				task.isTrial() ? List.of() : List.of(new Button("Give up", DROP + task.id(), "You will not get this one again.", true, true))));
			rows.add(Row.of(Look.FAINT, GuildWork.words(level, task)));
		}
		rows.add(new Row(Look.PLAIN, "", List.of(new Button("Leave this guild", LEAVE + guild.id(), "You would keep what you learned, but start again as a stranger.", true, true))));
	}

	private static void guild(ServerLevel level, GuildData.Member member, Chapter chapter, List<Row> rows) {
		Guild guild = chapter.guild();
		boolean banned = member.isBanned(guild.id());
		rows.add(Row.of(banned ? Look.BAD : member.place(guild.id()).isPresent() ? Look.GOOD : Look.PLAIN, guild.title()));
		String master = !chapter.hero().isEmpty() ? chapter.hero() : chapter.master() < 0 ? "" : StoryModule.storyOf(level).map(s -> Names.title(s.history().figureName(chapter.master()))).orElse("");
		rows.add(Row.of(Look.FAINT, "In " + chapter.houses().stream().map(h -> GuildModule.townName(level, h)).collect(Collectors.joining(", ")) + ". " + Names.sentences(guild.temper().title()) + "."
			+ (master.isEmpty() ? "" : " Led by " + master + ".") + (guild.rival() == -1 ? "" : (chapter.feud() ? " Has a feud with " : " Cannot stand ") + GuildModule.nameOf(level, guild.rival()) + ".") + (banned ? " They do not let you in." : "")));
	}

	/** The action comes from the client, so nothing about it is certain. */
	static void act(ServerPlayer player, String action) {
		if (action.startsWith(DROP)) {
			GuildData.of(player).tasks().stream().filter(t -> !t.isTrial() && t.id().equals(action.substring(DROP.length()))).findFirst().ifPresent(task -> GuildData.change(player, m -> {
				m.finish(task);
				return null;
			}));
		} else if (action.startsWith(LEAVE)) {
			GuildData.of(player).places().stream().filter(p -> action.equals(LEAVE + p.guild())).findFirst().map(p -> GuildModule.chapter(player.level(), p.guild())).ifPresent(chapter -> GuildTalk.leave(player, chapter));
		}
	}
}
