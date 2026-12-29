package io.github.gwmandrona.dfworlds.job;

import io.github.gwmandrona.dfworlds.civic.Town;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.trade.Notice;
import io.github.gwmandrona.dfworlds.trade.NoticeBoard;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Work on the notice board: today's tasks for those who have a job in the town, and the jobs that are still open. */
final class JobNotices implements NoticeBoard.Source {
	private static final String HIRE = "hire ";

	@Override
	public List<Notice> notices(ServerLevel level, StoryLevel story, int site, ServerPlayer reader) {
		Town town = Town.of(level, story, site).orElse(null);
		if (town == null || town.adults().isEmpty()) {
			return List.of();
		}
		List<Notice> notices = new ArrayList<>();
		JobData.Worker worker = reader == null ? null : JobData.of(level).worker(reader.getUUID());
		if (worker != null) {
			for (Post post : worker.posts()) {
				if (post.site() != site) {
					continue;
				}
				post.task().ifPresentOrElse(task -> notices.add(new Notice("task " + task.id(), task.heading(), task.text(), Coins.words(task.pay()), Notice.State.TAKEN)),
					() -> Jobs.offers(reader, town, post.job()).forEach(o -> notices.add(new Notice("task " + o.id(), o.heading(), post.job().heading() + "'s work. " + o.text(), Coins.words(o.pay()), Notice.State.OPEN))));
			}
		}
		Map<Job, HistoricalFigure> bosses = Bosses.all(town);
		for (Job job : Jobs.openings(town)) {
			if (worker != null && worker.post(job, site).isPresent()) {
				continue;
			}
			String reason = Openings.reason(job, Jobs.describe(town));
			notices.add(new Notice(HIRE + job, job.heading() + " wanted", job.need() + " " + job.work() + (reason.isEmpty() ? "" : " " + reason) + " " + Names.title(bosses.get(job).name())
				+ " hands out the work. Come and go as you like, and do it your own way.", "for each task", Notice.State.OPEN));
		}
		return notices;
	}

	@Override
	public String accept(ServerPlayer player, StoryLevel story, int site, String id) {
		Town town = Town.of(player.level(), story, site).orElse(null);
		if (town == null) {
			return null;
		}
		if (id.startsWith(HIRE)) {
			Job job = Job.of(id.substring(HIRE.length()));
			return job == null ? null : Jobs.hire(player, town, job);
		}
		String task = id.startsWith("task ") ? id.substring(5) : "";
		Job job = Job.of(task.split(":")[0]);
		return job == null ? null : Jobs.take(player, town, job, task);
	}
}
