package io.github.gwmandrona.dfworlds.job;

import io.github.gwmandrona.dfworlds.civic.Town;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.ui.RealmView;
import io.github.gwmandrona.dfworlds.ui.RealmView.Button;
import io.github.gwmandrona.dfworlds.ui.RealmView.Look;
import io.github.gwmandrona.dfworlds.ui.RealmView.Row;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** The journal's page about work: what the player does and for whom on the left, how good they are and what else there is on the right. */
final class JobPage {
	private static final String QUIT = "quit ", DROP = "drop ";

	private JobPage() {
	}

	static RealmView view(ServerPlayer player, StoryLevel story) {
		JobData.Worker worker = JobData.of(player.level()).worker(player.getUUID());
		List<Row> work = new ArrayList<>(), known = new ArrayList<>();
		work.add(Row.of(Look.HEADING, "Your work"));
		if (worker.posts().isEmpty()) {
			work.add(Row.of(Look.PLAIN, "You work for nobody but yourself."));
			work.add(Row.of(Look.FAINT, "Towns put up what they look for on their notice board. You can have two jobs at once, and leave them when you like."));
		}
		for (Post post : worker.posts()) {
			job(player, story, worker, post, work);
		}
		known.add(Row.of(Look.HEADING, "What you can do"));
		for (Job job : Job.values()) {
			int points = worker.points(job);
			if (points == 0 && worker.post(job).isEmpty()) {
				continue;
			}
			Rank rank = Rank.of(points), next = rank.next();
			known.add(Row.of(Look.GOOD, rank.title() + " " + job.title()));
			known.add(Row.of(Look.FAINT, next == null ? "There is nothing more to learn." : (next.from() - points) + " more tasks done well until " + next.title().toLowerCase(java.util.Locale.ROOT) + ". " + next.gain()));
		}
		if (known.size() == 1) {
			known.add(Row.of(Look.FAINT, "Whatever you learn in a job stays with you, also when you leave it."));
		}
		Town here = Town.at(player, story).orElse(null);
		if (here != null) {
			known.add(Row.of(Look.HEADING, "Wanted in " + here.name()));
			List<Job> openings = Jobs.openings(here);
			for (Job job : openings) {
				String boss = Bosses.of(here, job).map(HistoricalFigure::name).map(Names::title).orElse("");
				known.add(Row.of(Openings.need(job, Jobs.describe(here)) > 1 ? Look.GOOD : Look.PLAIN, job.heading() + ". See " + boss + "."));
			}
			if (openings.isEmpty()) {
				known.add(Row.of(Look.FAINT, "Nobody."));
			}
		}
		return new RealmView(work, known);
	}

	private static void job(ServerPlayer player, StoryLevel story, JobData.Worker worker, Post post, List<Row> rows) {
		Town town = Town.of(player.level(), story, post.site()).orElse(null);
		rows.add(new Row(Look.GOOD, worker.rank(post.job()).title() + " " + post.job().title() + " in " + Jobs.siteName(story, post.site()), List.of()));
		if (town == null) {
			rows.add(Row.of(Look.BAD, "There is nobody left there to work for."));
		} else {
			Bosses.of(town, post.job()).ifPresent(boss -> rows.add(Row.of(Look.FAINT, "For " + Names.title(boss.name()) + ". " + town.whereIs(player, boss))));
			post.task().ifPresentOrElse(task -> {
				Work workNow = Work.of(task);
				rows.add(Row.of(Look.PLAIN, task.heading() + " (" + Coins.words(task.pay()) + ")"));
				rows.add(Row.of(Look.FAINT, task.text()));
				boolean ready = workNow.isReady(task);
				rows.add(new Row(ready ? Look.GOOD : Look.PLAIN, ready ? "It is done. Go and get your pay." : Names.sentences(workNow.progress(new Shift(player, town, post, task))) + ".",
					ready ? List.of() : List.of(new Button("Give up", DROP + post.job(), "Your employer will not like it.", true, true))));
			}, () -> {
				int offers = Jobs.offers(player, town, post.job()).size();
				rows.add(Row.of(Look.PLAIN, offers == 0 ? "Nothing more to do today." : offers == 1 ? "There is a task for you." : "There are " + offers + " tasks to choose from."));
			});
		}
		rows.add(new Row(Look.PLAIN, "", List.of(new Button("Leave this job", QUIT + post.job(), post.task().isPresent() ? "You would leave your employer with the work half done, and they would remember that." : "Your employer will be a little sad. You keep your rank.", true, true))));
	}

	/** The action comes from the client, so nothing about it is certain. */
	static void act(ServerPlayer player, StoryLevel story, String action) {
		JobData.Worker worker = JobData.of(player.level()).worker(player.getUUID());
		if (action.startsWith(QUIT)) {
			Job job = Job.of(action.substring(QUIT.length()));
			String said = job == null ? "" : Jobs.quit(player, story, job);
			if (!said.isEmpty()) {
				player.sendSystemMessage(Component.literal("You are not " + job.withArticle() + " any more."));
			}
		} else if (action.startsWith(DROP)) {
			Job job = Job.of(action.substring(DROP.length()));
			Post post = job == null ? null : worker.post(job).orElse(null);
			if (post != null && post.task().isPresent()) {
				Town.of(player.level(), story, post.site()).ifPresent(town -> Jobs.drop(new Shift(player, town, post, post.task().get())));
			}
		}
	}
}
