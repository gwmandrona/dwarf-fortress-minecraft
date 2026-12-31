package io.github.gwmandrona.dfworlds.job;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.civic.Answer;
import io.github.gwmandrona.dfworlds.civic.Purse;
import io.github.gwmandrona.dfworlds.civic.Town;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.faith.Faith;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.market.Ware;
import io.github.gwmandrona.dfworlds.hunt.HuntersTalk;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.smithing.Quality;
import io.github.gwmandrona.dfworlds.smithing.Workmanship;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.story.Compass;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.Smiths;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.story.TownPlan;
import io.github.gwmandrona.dfworlds.trade.Appraisal;
import io.github.gwmandrona.dfworlds.trade.NoticeBoard;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.RealmPayloads;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Jobs that players have in towns: who hires them, what there is to do each day, and what it brings. */
public final class Jobs {
	/** Leads every reply about it. Then come the job and what about it, such as "job:MINER:hire". */
	private static final String REPLY = "job";
	private static final int SECOND = 20;
	/** What an employer thinks of someone who leaves, and of someone who leaves in the middle of something. */
	private static final int LEFT = -5, LET_DOWN = -12, GAVE_UP = -4;
	private static final int THANKS = 3, STANDING = 1;
	/** What the traders of a town take off for an expert who works there. */
	private static final double DISCOUNT = 0.9;
	/** Something happened near a player's task if it is this close. */
	private static final double NEAR = 120;

	private static final Identifier FIRST = Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "prisoners");

	private Jobs() {
	}

	public static void init() {
		NoticeBoard.add("job", new JobNotices());
		Evenings.init();
		// Before others, because an empty hand would let a prisoner go.
		UseEntityCallback.EVENT.addPhaseOrdering(FIRST, Event.DEFAULT_PHASE);
		UseEntityCallback.EVENT.register(FIRST, (player, level, hand, entity, hit) -> {
			if (!(player instanceof ServerPlayer hunter) || !(entity instanceof LivingEntity someone) || player.isSpectator()) {
				return InteractionResult.PASS;
			}
			boolean[] bound = {false};
			forTasks(hunter, Kind.WANTED, shift -> bound[0] |= Manhunt.bind(shift, someone));
			return bound[0] ? InteractionResult.SUCCESS : InteractionResult.PASS;
		});
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.getGameTime() % SECOND == 0 && CreatureModule.isDfLevel(level)) {
				List.copyOf(level.players()).forEach(player -> forTasks(player, null, shift -> Work.of(shift.task()).tick(shift)));
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((victim, source) -> {
			if (victim.level() instanceof ServerLevel level && CreatureModule.isDfLevel(level)) {
				for (ServerPlayer player : List.copyOf(level.players())) {
					if (source.getEntity() == player || player.distanceTo(victim) < NEAR) {
						forTasks(player, null, shift -> Work.of(shift.task()).died(shift, victim, source.getEntity() == player));
					}
				}
			}
		});
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
			// Afterwards, nobody can tell any more whether the block was placed by someone.
			if (player instanceof ServerPlayer worker && EverydaySkills.learns(worker) && !EverydaySkills.isWorked(worker.level(), pos)) {
				forTasks(worker, Kind.PROSPECT, shift -> Work.of(shift.task()).broke(shift, pos, state));
			}
			return true;
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> Evenings.dismiss(handler.player.getUUID()));
		ServerPlayNetworking.registerGlobalReceiver(RealmPayloads.AskWork.TYPE, (ask, context) -> {
			ServerPlayer player = context.player();
			StoryModule.storyOf(player.level()).ifPresent(story -> {
				if (!ask.action().isEmpty()) {
					JobPage.act(player, story, ask.action());
				}
				ServerPlayNetworking.send(player, new RealmPayloads.ShowWork(JobPage.view(player, story)));
			});
		});
	}

	// --- What a player is doing -------------------------------------------------------------------------------------

	/** @param kind null for all kinds */
	private static void forTasks(ServerPlayer player, Kind kind, Consumer<Shift> action) {
		StoryLevel story = null;
		for (Post post : JobData.of(player.level()).worker(player.getUUID()).posts()) {
			if (post.task().isEmpty() || kind != null && post.task().get().kind() != kind) {
				continue;
			}
			story = story == null ? StoryModule.storyOf(player.level()).orElse(null) : story;
			if (story == null) {
				return;
			}
			// Something before this one may have changed it.
			Post now = JobData.of(player.level()).worker(player.getUUID()).post(post.job()).orElse(null);
			Town town = Town.of(player.level(), story, post.site()).orElse(null);
			if (now != null && now.task().isPresent() && town != null) {
				action.accept(new Shift(player, town, now, now.task().get()));
			}
		}
	}

	private static List<Shift> shifts(ServerPlayer player) {
		List<Shift> shifts = new ArrayList<>();
		forTasks(player, null, shifts::add);
		return shifts;
	}

	static Openings.Town describe(Town town) {
		ServerLevel level = town.level();
		int id = town.id();
		return new Openings.Town(id, town.race(), TownPlan.hasTradingHall(town.place().site()), Evenings.tavernOf(town).isPresent(), Smiths.smithOf(level, town.story(), id).isPresent(),
			!Errands.townsAround(town).isEmpty(), StoryModule.isShort(level, id, Ware.FOOD), StoryModule.isShort(level, id, Ware.METAL), StoryModule.isAtWar(level, town.civ()));
	}

	/** What a town looks for. Nobody works in a town without people. */
	static List<Job> openings(Town town) {
		return town.adults().isEmpty() ? List.of() : Openings.of(describe(town));
	}

	/** What there is to do today that this player has not taken yet. */
	static List<Assignment> offers(ServerPlayer player, Town town, Job job) {
		JobData.Worker worker = JobData.of(town.level()).worker(player.getUUID());
		HistoricalFigure boss = Bosses.of(town, job).orElse(null);
		if (boss == null) {
			return List.of();
		}
		long day = Faith.day(town.level());
		Rank rank = worker.rank(job);
		Openings.Town about = describe(town);
		Random random = new Random(town.id() * 1_000_003L + day * 7919 + job.ordinal() * 31L + rank.ordinal());
		List<Assignment> offers = new ArrayList<>();
		int number = 0;
		for (Draft draft : Offers.of(job, rank, about, random)) {
			String id = job.name() + ":" + town.id() + ":" + day + ":" + number++;
			double worth = switch (draft.kind()) {
				case BRING, CRAFT -> Appraisal.of(town.level(), new ItemStack(Purse.item(draft.what()))).worth();
				case HERD -> Appraisal.worth(town.level().getServer()).ofAnimal(draft.what());
				default -> 0;
			};
			Random own = new Random(random.nextLong());
			Assignment task = Assignment.of(id, draft, Pay.of(draft, worth, rank, Openings.need(job, about)));
			task = Work.of(task).plan(town, boss, task, own);
			if (task != null && !worker.took(id)) {
				offers.add(task);
			}
		}
		return offers;
	}

	// --- Begin, do and leave ------------------------------------------------------------------------------------------

	/** Gives what the player is told. */
	static String hire(ServerPlayer player, Town town, Job job) {
		JobData data = JobData.of(town.level());
		JobData.Worker worker = data.worker(player.getUUID());
		if (Standing.isEnemy(player, town.civ())) {
			return "Nobody here would work with an enemy of their people.";
		}
		Post known = worker.post(job).orElse(null);
		if (known != null) {
			return known.site() == town.id() ? "You have this job already." : "You are " + job.withArticle() + " in " + siteName(town.story(), known.site()) + ". Leave there first, and you can start here.";
		}
		if (!openings(town).contains(job)) {
			return "Nobody is looking for " + job.withArticle() + " here any more.";
		}
		if (worker.posts().size() >= worker.slots()) {
			return "You have " + worker.posts().size() + " jobs already, and only two hands. Leave one of them first.";
		}
		data.put(player.getUUID(), new Post(job, town.id(), Optional.empty()));
		Progress.did(player, Milestone.HAS_JOB);
		HistoricalFigure boss = Bosses.of(town, job).orElseThrow();
		Rank rank = worker.rank(job);
		return "You are " + (rank == Rank.APPRENTICE ? "the new " + job.title() : "a " + rank.title().toLowerCase(java.util.Locale.ROOT) + " " + job.title()) + " of " + town.name() + ". "
			+ Names.title(boss.name()) + " has your work, and so does the notice board. " + town.whereIs(player, boss);
	}

	/** Gives what the player is told, or null if there is no such offer. */
	static String take(ServerPlayer player, Town town, Job job, String id) {
		JobData data = JobData.of(town.level());
		Post post = data.worker(player.getUUID()).post(job, town.id()).orElse(null);
		if (post == null) {
			return null;
		}
		if (post.task().isPresent()) {
			return "One thing at a time. Finish what you began.";
		}
		Assignment offer = offers(player, town, job).stream().filter(o -> o.id().equals(id)).findFirst().orElse(null);
		Assignment task = offer == null ? null : Work.of(offer).begin(player, town, offer);
		if (task == null) {
			return null;
		}
		data.took(player.getUUID(), id, Faith.day(town.level()));
		Shift shift = new Shift(player, town, post, task).save(task);
		return "It is yours. " + Names.sentences(Work.of(task).progress(shift)) + ".";
	}

	/** Pays for a task that is done, and gives what is said about that. */
	static String finish(Shift shift, HistoricalFigure payer) {
		ServerPlayer player = shift.player();
		Job job = shift.post().job();
		Work work = Work.of(shift.task());
		int pay = Math.max(0, shift.task().pay() + work.extra(shift));
		String thanks = work.thanks(shift);
		work.end(shift);
		JobData data = JobData.of(shift.level());
		data.put(player.getUUID(), shift.post().with(null));
		if (pay > 0) {
			Money.give(player, pay);
		}
		Society.befriend(player, payer.id(), THANKS, "You did good work for me.");
		Standing.earn(player, shift.town().civ(), STANDING);
		Rank before = data.worker(player.getUUID()).rank(job);
		Rank after = Rank.of(data.earn(player.getUUID(), job, shift.task().special() ? 2 : 1));
		player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6F, 0.8F);
		if (after != before) {
			promote(player, shift.town(), job, after);
		}
		return thanks + (thanks.isEmpty() ? "" : " ") + (pay > 0 ? "(You get " + Coins.words(pay) + ")" : "(Nobody pays you for this)");
	}

	private static void promote(ServerPlayer player, Town town, Job job, Rank rank) {
		player.sendSystemMessage(Component.literal("You are " + (rank == Rank.EXPERT ? "an " : "a ") + rank.title().toLowerCase(java.util.Locale.ROOT) + " " + job.title() + " now. " + rank.gain()).withStyle(ChatFormatting.GREEN));
		if (rank == Rank.MASTER) {
			ItemStack gift = Workmanship.mark(new ItemStack(Purse.item(giftFor(job))), Quality.MASTERWORK, town.name());
			Purse.give(player, gift);
			player.sendSystemMessage(Component.literal("The people of " + town.name() + " had something made for you.").withStyle(ChatFormatting.GREEN));
		}
	}

	private static String giftFor(Job job) {
		return switch (job) {
			case MINER, SMITH -> "diamond_pickaxe";
			case FARMER, INNKEEPER -> "diamond_hoe";
			case HUNTER -> "diamond_axe";
			case GUARD, BOUNTY_HUNTER -> "diamond_sword";
			case COURIER -> "diamond_boots";
		};
	}

	/** Gives up a task. Nobody likes that, but it is not the end of the world. */
	static void drop(Shift shift) {
		Work.of(shift.task()).end(shift);
		JobData.of(shift.level()).put(shift.player().getUUID(), shift.post().with(null));
		Bosses.of(shift.town(), shift.post().job()).ifPresent(boss -> Society.befriend(shift.player(), boss.id(), GAVE_UP, "You gave up on something you promised me."));
	}

	/** Leaves a job, even if the town is not there any more. Gives what the employer says. */
	static String quit(ServerPlayer player, StoryLevel story, Job job) {
		JobData data = JobData.of(player.level());
		Post post = data.worker(player.getUUID()).post(job).orElse(null);
		if (post == null) {
			return "";
		}
		Town town = Town.of(player.level(), story, post.site()).orElse(null);
		boolean busy = post.task().isPresent();
		if (town != null) {
			post.task().ifPresent(task -> Work.of(task).end(new Shift(player, town, post, task)));
			Bosses.of(town, job).ifPresent(boss -> Society.befriend(player, boss.id(), busy ? LET_DOWN : LEFT, busy ? "You left me with the work half done." : "You left your job with me."));
			if (busy) {
				Standing.change(player, town.civ(), -STANDING);
			}
		} else {
			Evenings.dismiss(player.getUUID());
		}
		data.remove(player.getUUID(), job);
		return busy ? "In the middle of it? Well. I cannot hold you. But I will remember this." : "I am sorry to hear that. You know where to find me.";
	}

	static String siteName(StoryLevel story, int site) {
		return Names.title(story.history().siteName(site));
	}

	// --- In conversation ------------------------------------------------------------------------------------------------

	/** What someone says at once because of a task: a guest orders, or somebody sees the letter in your hand. */
	public static Answer greet(ServerPlayer player, HistoricalFigure speaker) {
		for (Shift shift : shifts(player)) {
			Answer answer = Work.of(shift.task()).greet(shift, speaker);
			if (answer != null) {
				return answer;
			}
		}
		return null;
	}

	/** Jobs that this person hands out and that matter to the player: those they have, or else those they could have. */
	private static List<Job> with(ServerPlayer player, Town town, HistoricalFigure speaker) {
		JobData.Worker worker = JobData.of(town.level()).worker(player.getUUID());
		Map<Job, HistoricalFigure> bosses = Bosses.all(town);
		List<Job> theirs = bosses.entrySet().stream().filter(e -> e.getValue().id() == speaker.id()).map(Map.Entry::getKey).toList();
		if (theirs.isEmpty()) {
			return theirs;
		}
		List<Job> open = openings(town);
		return theirs.stream().filter(j -> worker.post(j, town.id()).isPresent() || worker.post(j).isEmpty() && open.contains(j)).toList();
	}

	/** Puts work among the usual replies, before talk of gods and old stories. */
	public static List<TalkView.Reply> with(ServerPlayer player, StoryLevel story, HistoricalFigure speaker, int home, List<TalkView.Reply> replies) {
		if (replies.stream().noneMatch(r -> r.id().equals("rumor"))) {
			return replies;
		}
		Town town = Town.of(player.level(), story, home).orElse(null);
		List<Job> jobs = town == null ? List.of() : with(player, town, speaker);
		if (jobs.isEmpty()) {
			return replies;
		}
		boolean hired = jobs.stream().anyMatch(j -> JobData.of(town.level()).worker(player.getUUID()).post(j, home).isPresent());
		TalkView.Reply work = new TalkView.Reply(REPLY, hired ? "About my work." : "I hear you are looking for " + jobs.getFirst().withArticle() + ".");
		String instead = List.of("faith", "story", "rumor").stream().filter(id -> replies.stream().anyMatch(r -> r.id().equals(id))).findFirst().orElseThrow();
		List<TalkView.Reply> all = new ArrayList<>(replies);
		all.removeIf(r -> r.id().equals(instead));
		all.addFirst(work);
		return all;
	}

	/** Null if the reply is about something else. The id comes from the client, so nothing about it is certain. */
	public static Answer answer(ServerPlayer player, StoryLevel story, HistoricalFigure speaker, int home, String id) {
		if (id.startsWith(REPLY + ".")) {
			for (Shift shift : shifts(player)) {
				Answer answer = Work.of(shift.task()).answer(shift, speaker, id);
				if (answer != null) {
					return answer;
				}
			}
			return new Answer("What are you talking about?", null);
		}
		if (!id.equals(REPLY) && !id.startsWith(REPLY + ":")) {
			return null;
		}
		Town town = Town.of(player.level(), story, home).orElse(null);
		List<Job> jobs = town == null ? List.of() : with(player, town, speaker);
		String[] parts = id.split(":", 4);
		Job job = parts.length > 1 ? Job.of(parts[1]) : jobs.size() == 1 ? jobs.getFirst() : null;
		if (jobs.isEmpty() || job != null && !jobs.contains(job)) {
			return new Answer("I have no work for you.", null);
		}
		if (job == null) {
			return new Answer("I have more than one thing on my mind. Which work do you mean?", jobs.stream().map(j -> new TalkView.Reply(REPLY + ":" + j, "The " + j.title() + "'s work.")).toList());
		}
		Post post = JobData.of(town.level()).worker(player.getUUID()).post(job, home).orElse(null);
		String what = parts.length > 2 ? parts[2] : "";
		String lead = REPLY + ":" + job + ":";
		if (job == Job.HUNTER && HuntersTalk.isAbout(what)) return new Answer(HuntersTalk.answer(player, what), HuntersTalk.replies(player, lead, REPLY + ":" + job));
		if (post == null) {
			if (!what.equals("hire")) {
				String reason = Openings.reason(job, describe(town));
				return new Answer("I am. " + job.need() + (reason.isEmpty() ? "" : " " + reason) + " You do things your own way, and I pay for what gets done. Do you want it?",
					job == Job.HUNTER ? List.of(new TalkView.Reply(lead + "hire", "I will be your hunter."), HuntersTalk.begin(lead), new TalkView.Reply("back", "Let me think about it."))
						: List.of(new TalkView.Reply(lead + "hire", "I will be your " + job.title() + "."), new TalkView.Reply("back", "Let me think about it.")));
			}
			String told = hire(player, town, job);
			return JobData.of(town.level()).worker(player.getUUID()).post(job, home).isEmpty() ? new Answer(told, null) : choices(player, town, job, "Good. Then let us begin.");
		}
		if (post.task().isPresent()) {
			return about(new Shift(player, town, post, post.task().get()), speaker, lead, what);
		}
		return switch (what) {
			case "take" -> {
				String told = take(player, town, job, parts.length > 3 ? parts[3] : "");
				yield told == null ? choices(player, town, job, "Somebody else took care of that.") : new Answer(told, null);
			}
			case "ask" -> offers(player, town, job).stream().filter(o -> parts.length > 3 && o.id().equals(parts[3])).findFirst()
				.map(o -> new Answer(o.text() + " It pays " + Coins.words(o.pay()) + ".", List.of(new TalkView.Reply(lead + "take:" + o.id(), "I will do it."), new TalkView.Reply(REPLY + ":" + job, "What else is there?"))))
				.orElseGet(() -> choices(player, town, job, "Somebody else took care of that."));
			case "leave" -> new Answer("You want to leave? It would not make me happy, but nobody is chained up here.", List.of(new TalkView.Reply(lead + "quit", "Yes. I am done being " + job.withArticle() + " here."), new TalkView.Reply(REPLY + ":" + job, "No. I will stay.")));
			case "quit" -> new Answer(quit(player, story, job), null);
			default -> choices(player, town, job, "There you are.");
		};
	}

	private static Answer choices(ServerPlayer player, Town town, Job job, String before) {
		List<TalkView.Reply> replies = new ArrayList<>();
		for (Assignment offer : offers(player, town, job)) {
			replies.add(new TalkView.Reply(REPLY + ":" + job + ":ask:" + offer.id(), offer.heading() + ". (" + Coins.words(offer.pay()) + ")"));
		}
		boolean any = !replies.isEmpty();
		if (job == Job.HUNTER) replies.add(HuntersTalk.begin(REPLY + ":" + job + ":"));
		replies.add(new TalkView.Reply("back", "Let us talk of something else."));
		replies.add(new TalkView.Reply(REPLY + ":" + job + ":leave", "I want to leave this job."));
		return new Answer(before + (any ? " This is what I have today." : " There is nothing more to do today. Come back tomorrow."), replies);
	}

	/** While there is a task. */
	private static Answer about(Shift shift, HistoricalFigure speaker, String lead, String what) {
		Work work = Work.of(shift.task());
		switch (what) {
			case "done" -> {
				Shift now = work.handIn(shift);
				if (work.isReady(now.task())) {
					String said = finish(now, speaker);
					return choices(shift.player(), shift.town(), shift.post().job(), said);
				}
				return new Answer(now.task().done() > shift.task().done() ? "That is a beginning. " + Names.sentences(work.progress(now)) + "." : "Not yet. " + Names.sentences(work.progress(now)) + ".", null);
			}
			case "drop" -> {
				drop(shift);
				return choices(shift.player(), shift.town(), shift.post().job(), "A pity. I will find somebody else for it.");
			}
			case "leave" -> {
				return new Answer("Now? With the work half done? I would not forget that.", List.of(new TalkView.Reply(lead + "quit", "Yes, now."), new TalkView.Reply(REPLY + ":" + shift.post().job(), "No. I will finish it.")));
			}
			case "quit" -> {
				return new Answer(quit(shift.player(), shift.story(), shift.post().job()), null);
			}
			default -> {
				List<TalkView.Reply> replies = new ArrayList<>();
				if (work.canHandIn(shift)) {
					replies.add(new TalkView.Reply(lead + "done", work.isReady(shift.task()) ? "It is done." : "Here is what I have."));
				}
				replies.add(new TalkView.Reply("back", "I am still at it."));
				replies.add(new TalkView.Reply(lead + "drop", "I cannot do this one."));
				replies.add(new TalkView.Reply(lead + "leave", "I want to leave this job."));
				return new Answer(shift.task().title() + ". How is it going? " + Names.sentences(work.progress(shift)) + ".", replies);
			}
		}
	}

	// --- For others -----------------------------------------------------------------------------------------------------

	/** For the journal: what the player is doing for each employer. */
	public static List<AdventurerView.Promise> promises(ServerPlayer player, StoryLevel story) {
		return shifts(player).stream().map(shift -> {
			boolean ready = Work.of(shift.task()).isReady(shift.task());
			HistoricalFigure boss = Bosses.of(shift.town(), shift.post().job()).orElse(null);
			StoryLevel.PlacedSite place = shift.town().place();
			BlockPos next = goalsOf(shift).stream().findFirst().orElse(new BlockPos(place.centerX(), place.gateY(), place.centerZ()));
			return new AdventurerView.Promise(shift.task().heading(), boss == null ? "" : boss.name(), story.history().siteName(place.site().id()), Names.sentences(Work.of(shift.task()).progress(shift)) + ". It pays " + Coins.words(shift.task().pay()) + ".",
				ready ? AdventurerView.State.RETURN : AdventurerView.State.OPEN, place.site().id(), Compass.describe(next.getX() - player.getBlockX(), next.getZ() - player.getBlockZ()));
		}).toList();
	}

	/** Where the player's work leads them now, by what to call it. */
	public static Map<String, BlockPos> goals(ServerPlayer player) {
		Map<String, BlockPos> goals = new LinkedHashMap<>();
		for (Shift shift : shifts(player)) {
			List<BlockPos> spots = goalsOf(shift);
			for (int i = 0; i < spots.size(); i++) {
				goals.put(shift.task().title() + (i == 0 ? "" : " (" + (i + 1) + ")"), spots.get(i));
			}
		}
		return goals;
	}

	/** The first place to go to for the task with this heading, if there is one. */
	public static Optional<BlockPos> next(ServerPlayer player, String heading) {
		return shifts(player).stream().filter(shift -> shift.task().heading().equals(heading)).findFirst().flatMap(shift -> goalsOf(shift).stream().findFirst());
	}

	private static List<BlockPos> goalsOf(Shift shift) {
		Work work = Work.of(shift.task());
		if (!work.isReady(shift.task())) {
			return work.goals(shift);
		}
		return shift.town().adults().isEmpty() ? List.of() : List.of(bossOf(shift));
	}

	private static BlockPos bossOf(Shift shift) {
		int boss = Bosses.of(shift.town(), shift.post().job()).map(HistoricalFigure::id).orElse(-1);
		StoryLevel.PlacedSite place = shift.town().place();
		return shift.bodies().stream().filter(v -> io.github.gwmandrona.dfworlds.story.Inhabitants.figureId(v) == boss).findFirst().map(v -> v.blockPosition())
			.orElseGet(() -> new BlockPos(place.centerX(), place.gateY(), place.centerZ()));
	}

	/** For the journal: what a town that the player has been to looks for. */
	public static List<String> describe(ServerPlayer player, StoryLevel story, int site) {
		return Town.of(player.level(), story, site).map(Jobs::openings).filter(jobs -> !jobs.isEmpty())
			.map(jobs -> List.of("People look for work here as " + String.join(", ", jobs.stream().map(Job::title).toList()) + ".")).orElse(List.of());
	}

	/** What a trader takes off for this player, as a factor. */
	public static double discount(ServerPlayer player, int site) {
		JobData.Worker worker = JobData.of(player.level()).worker(player.getUUID());
		return worker.posts().stream().anyMatch(p -> p.site() == site && worker.rank(p.job()).compareTo(Rank.EXPERT) >= 0) ? DISCOUNT : 1;
	}

	/** Nothing should happen by chance to a town and its people while a player has something to do for them. */
	public static void shield(ServerLevel level, Set<Integer> sites, Set<Integer> figures) {
		JobData data = JobData.of(level);
		for (JobData.Worker worker : data.all().values()) {
			for (Post post : worker.posts()) {
				post.task().ifPresent(task -> {
					sites.add(post.site());
					figures.add(data.boss(post.site(), post.job()));
					if (task.who() >= 0) {
						figures.add(task.who());
					}
					if (task.where() >= 0) {
						sites.add(task.where());
					}
				});
			}
		}
		figures.remove(-1);
	}

	/** A new character of the same player never worked anywhere. */
	public static void forget(ServerPlayer player) {
		shifts(player).forEach(shift -> Work.of(shift.task()).end(shift));
		JobData.of(player.level()).forget(player.getUUID());
		Evenings.dismiss(player.getUUID());
	}

	/** For trying things out: makes a player as good at something as they like. */
	public static void practice(ServerPlayer player, Job job, int points) {
		JobData data = JobData.of(player.level());
		UUID id = player.getUUID();
		data.earn(id, job, points - data.worker(id).points(job));
		player.sendSystemMessage(Component.literal(Rank.of(points).title() + " " + job.title()));
	}
}
