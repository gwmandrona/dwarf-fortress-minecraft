package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.creature.Allegiance;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.living.Ambitions;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.living.Ingredient;
import io.github.gwmandrona.dfworlds.living.Madness;
import io.github.gwmandrona.dfworlds.living.StrangeMood;
import io.github.gwmandrona.dfworlds.model.Artifact;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.ui.MapMarker;
import io.github.gwmandrona.dfworlds.ui.MapMarkers;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.entity.EntityTypeTest;

/**
 * Strange moods in a town that a player is in. Someone there has to make one great thing, and the player can bring what
 * it takes. There is only ever one at a time. Elsewhere, {@link io.github.gwmandrona.dfworlds.living.Chronicler} decides
 * by chance.
 */
final class Moods {
	/** Starts the id of a reply that hands something over, followed by the number of the want and the item. */
	static final String GIVE = "mood:";
	private static final int SECOND = 20, MINUTE = 60 * SECOND;
	/** Time spent in towns before the first mood, and between two. It passes twice as fast among dwarves. */
	private static final int FIRST_WAIT = 20 * MINUTE;
	private static final int SHORTEST_WAIT = 40 * MINUTE, LONGEST_WAIT = 90 * MINUTE;
	/** Starts again with each thing the maker gets, as in Dwarf Fortress. */
	private static final int PATIENCE = 60 * MINUTE;
	private static final int WORK = 40 * SECOND;
	/** The town finds what is missing this often if no player does. */
	private static final double TOWN_HELPS = 0.4;
	/** Makers by trade are struck more often. The weights are Dwarf Fortress's own. */
	private static final int MAKER_WEIGHT = 21, OTHER_WEIGHT = 6;
	private static final int THANKS_FOR_PART = 2, THANKS_FOR_ALL = 8, EXPERIENCE = 100;
	private static final int MOST_GIFTS = 7;
	/** Whoever keeps someone from madness is a friend, even if they had never met. */
	private static final int FRIENDSHIP_FOR_PART = 5, FRIENDSHIP_FOR_ALL = 40;
	private static final int PRIDE = 40, PROUD_DAYS = 8;

	private final LivingWorld living;
	private final ServerLevel level;
	private final LivingData data;

	Moods(LivingWorld living, ServerLevel level, LivingData data) {
		this.living = living;
		this.level = level;
		this.data = data;
	}

	/** Call only when history can be written. */
	void tick(int ticks) {
		if (level.getGameTime() % 100 == 0) release();
		Struggle now = data.struggle().orElse(null);
		if (now == null) {
			await(ticks);
			return;
		}
		HistoricalFigure maker = living.story().world().figure(now.mood().figureId());
		if (maker == null || !maker.isAlive() || StoryData.of(level).isGone(maker.id()) || !isAllowed()) {
			forget(now);
			release();
			return;
		}
		Mob body = bodyOf(maker.id());
		if (body != null) {
			body.addTag(Listening.ABSORBED_TAG);
			show(now, body);
		}
		int left = now.left() - ticks;
		data.setStruggle(now.waiting(left));
		if (left <= 0) end(now, now.isWorking());
	}

	private boolean isAllowed() { return level.getGameRules().get(HistoryRules.STRANGE_MOODS); }

	/** Whoever is in a mood now. */
	Optional<Integer> maker() { return data.struggle().map(s -> s.mood().figureId()); }

	private static void show(Struggle now, Mob body) {
		ServerLevel level = (ServerLevel) body.level();
		level.sendParticles(now.isWorking() ? ParticleTypes.ENCHANT : ParticleTypes.WITCH, body.getX(), body.getY() + 2.1, body.getZ(), 6, 0.3, 0.2, 0.3, 0.1);
		if (now.isWorking() && level.getGameTime() % 40 == 0) {
			level.playSound(null, body.blockPosition(), SoundEvents.SMITHING_TABLE_USE, SoundSource.NEUTRAL, 1, 0.8F + level.getRandom().nextFloat() * 0.4F);
		}
	}

	// --- How one begins ----------------------------------------------------------------------------------------------

	private void await(int ticks) {
		if (!isAllowed()) return;
		StoryLevel.PlacedSite town = level.players().stream().flatMap(p -> living.story().placeAt(p.getBlockX(), p.getBlockZ()).stream())
			.filter(p -> p.plan().fate().kind() == SiteFate.Kind.STANDING && !Outlaws.isCamp(p.site())).findFirst().orElse(null);
		if (town == null || living.raids().isUnderWay()) return;
		boolean dwarves = Goods.peopleOf(living.story().history(), town.site()).equals("DWARF");
		int wait = (data.moodWait() < 0 ? FIRST_WAIT : data.moodWait()) - ticks * (dwarves ? 2 : 1);
		if (wait > 0) {
			data.setMoodWait(wait);
		} else if (!strike(town)) {
			data.setMoodWait(MINUTE);
		}
	}

	/** Puts someone in this town into a strange mood now. Gives false if there is nobody to strike, or somebody already is. */
	boolean strike(StoryLevel.PlacedSite town) {
		if (data.struggle().isPresent()) return false;
		List<HistoricalFigure> lots = new ArrayList<>();
		for (Villager villager : level.getEntities(EntityTypeTest.forClass(Villager.class), v -> v.isAlive() && !v.isBaby() && Inhabitants.homeId(v) == town.site().id())) {
			HistoricalFigure figure = living.story().world().figure(Inhabitants.figureId(villager));
			if (figure == null || !figure.isAlive() || Curses.isMask(figure) || Companions.isTravelling(villager) || living.madnessOf(figure.id()).isPresent()
				|| living.story().residents().isLeader(figure)) continue;
			int weight = Ambitions.isMaker(figure) ? MAKER_WEIGHT : OTHER_WEIGHT;
			for (int i = 0; i < weight; i++) lots.add(figure);
		}
		if (lots.isEmpty()) return false;
		HistoricalFigure maker = lots.get(level.getRandom().nextInt(lots.size()));
		return living.inspire(maker.id(), new Random(level.getRandom().nextLong())).filter(mood -> mood.siteId() == town.site().id()).map(mood -> {
			begin(mood);
			return true;
		}).orElse(false);
	}

	void begin(StrangeMood mood) {
		data.setStruggle(new Struggle(mood, PATIENCE));
		data.setMoodWait(level.getRandom().nextIntBetweenInclusive(SHORTEST_WAIT, LONGEST_WAIT));
		String who = nameOf(mood.figureId());
		tell(mood, mood.announce(who), ChatFormatting.LIGHT_PURPLE);
		tell(mood, "Find " + who + where(mood.figureId()).map(w -> ", " + w).orElse("") + ", and see what is needed.", ChatFormatting.GRAY);
	}

	// --- How one ends ------------------------------------------------------------------------------------------------

	/** For when time jumps ahead and nobody can bring anything any more. */
	void settle() {
		data.struggle().ifPresent(now -> end(now, now.isWorking()));
	}

	/** They stay at their work until {@link #concluded}, because it takes a moment to write history. */
	private void end(Struggle now, boolean complete) {
		forget(now);
		if (complete) {
			living.conclude(now.mood(), now.items(), now.helper(), null);
		} else if (level.getRandom().nextDouble() < TOWN_HELPS) {
			living.conclude(now.mood(), List.of(), "", null);
		} else {
			boolean here = bodyOf(now.mood().figureId()) != null;
			Madness[] kinds = Madness.values();
			// Someone who is not there cannot attack anyone.
			living.conclude(now.mood(), List.of(), "", kinds[level.getRandom().nextInt(here ? kinds.length : kinds.length - 1)]);
		}
	}

	private void forget(Struggle now) {
		data.setStruggle(null);
		now.markers().forEach((player, marker) -> MapMarkers.of(level).remove(UUID.fromString(player), marker));
	}

	/** Lets people move again whose mood is over, also those who were not loaded when it ended. */
	private void release() {
		int current = data.struggle().map(s -> s.mood().figureId()).orElse(-1);
		level.getEntities(EntityTypeTest.forClass(Villager.class), v -> v.entityTags().contains(Listening.ABSORBED_TAG) && Inhabitants.figureId(v) != current)
			.forEach(v -> v.removeTag(Listening.ABSORBED_TAG));
	}

	/** Called once history tells how a mood ended. */
	void concluded(List<HistoricalEvent> events) {
		release();
		for (HistoricalEvent event : events) {
			String helper = History.text(event, "helper");
			if (event.isType("artifact created") && !helper.isEmpty()) {
				data.keepGift(History.id(event, History.ARTIFACT), helper);
				Artifact artifact = living.story().world().artifact(History.id(event, History.ARTIFACT));
				int makerId = History.id(event, "hist_figure_id");
				String maker = nameOf(makerId);
				Society.feel(level, makerId, "mood:made", "I made " + Names.within(artifact.name()) + ". Nothing I ever do will equal it.", PRIDE, PROUD_DAYS);
				ServerPlayer player = level.getServer().getPlayerList().getPlayerByName(helper);
				if (player != null) {
					player.sendSystemMessage(Component.literal(maker + " has created " + Names.within(artifact.name()) + ", and wants you to have it. Go and talk to " + maker + ".")
						.withStyle(ChatFormatting.GREEN));
				}
			}
			if (event.isType(Events.WENT_MAD) && Madness.valueOf(History.text(event, "madness")) == Madness.BERSERK) rage(History.id(event, "hfid"));
		}
	}

	/** Villagers cannot fight, so someone who goes berserk gets another body. */
	private void rage(int figureId) {
		Mob body = bodyOf(figureId);
		HistoricalFigure figure = living.story().world().figure(figureId);
		if (body == null || figure == null) return;
		BlockPos pos = body.blockPosition();
		int home = Inhabitants.homeId(body);
		Mob raging = NamedCreatures.spawnBandit(level, pos, figure, Allegiance.NO_CIV, figure.race());
		if (raging == null) return;
		if (home >= 0) raging.addTag(Inhabitants.HOME_TAG + home);
		body.discard();
		level.playSound(null, pos, SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.5F, 1.2F);
	}

	// --- Talking about it --------------------------------------------------------------------------------------------

	private record Offer(int want, String item, ItemStack example, int count) {}

	/** What someone in a mood says, and what the player can hand them. Empty for anyone else. */
	Optional<Answer> talk(ServerPlayer player, HistoricalFigure speaker) {
		Madness madness = living.madnessOf(speaker.id()).orElse(null);
		if (madness != null) return Optional.of(new Answer(madness.words(), List.of()));
		return data.struggle().filter(now -> now.mood().figureId() == speaker.id()).map(now -> {
			if (now.isWorking()) return new Answer("(" + now.mood().atWork(nameOf(speaker.id())) + ")", List.of());
			mark(player, speaker);
			List<Ingredient> missing = now.open().stream().map(i -> now.mood().wants().get(i).what()).toList();
			String needs = now.open().stream().map(i -> now.missing(i) + "x " + plain(now.mood().wants().get(i).what())).collect(Collectors.joining("; "));
			String hurry = now.left() < PATIENCE / 3 ? " There is little time left." : "";
			return new Answer(now.mood().plea(missing) + " Needed: " + needs + "." + hurry, offers(player, now).stream()
				.map(o -> new TalkView.Reply(GIVE + o.want() + ":" + o.item(), "Give " + o.count() + " " + o.example().getHoverName().getString() + ".")).toList());
		});
	}

	/** @param replies what can be answered, besides taking leave */
	record Answer(String words, List<TalkView.Reply> replies) {}

	/** Names something to look for, because "things" alone would leave a player guessing. */
	private static String plain(Ingredient what) {
		String examples = what.items().stream().limit(3).map(id -> BuiltInRegistries.ITEM.getValue(Identifier.parse(id)))
			.map(item -> new ItemStack(item).getHoverName().getString().toLowerCase(Locale.ROOT)).collect(Collectors.joining(", "));
		if (what.items().size() == 1) return examples;
		return (what == Ingredient.REMAINS ? "remains" : what.words()) + (what.items().size() > 3 ? " (such as " : " (") + examples.replaceAll(", ([^,]*)$", " or $1") + ")";
	}

	private static List<Offer> offers(ServerPlayer player, Struggle now) {
		List<Offer> offers = new ArrayList<>();
		for (int want : now.open()) {
			for (String item : now.mood().wants().get(want).what().items()) {
				int has = 0;
				ItemStack example = ItemStack.EMPTY;
				for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
					ItemStack stack = player.getInventory().getItem(slot);
					if (!isPlain(stack, item)) continue;
					has += stack.getCount();
					example = stack;
				}
				if (has > 0) offers.add(new Offer(want, item, example, Math.min(has, now.missing(want))));
			}
		}
		return offers.subList(0, Math.min(MOST_GIFTS, offers.size()));
	}

	/** Nobody wants to lose something with a name by accident. */
	private static boolean isPlain(ItemStack stack, String item) {
		return !stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(Identifier.parse(item))
			&& !stack.has(DataComponents.CUSTOM_NAME) && Relics.idOf(stack) < 0;
	}

	/** The player picked one of the replies from {@link #talk}. Anything that no longer fits is ignored. */
	void give(ServerPlayer player, HistoricalFigure speaker, String reply) {
		Struggle now = data.struggle().filter(s -> s.mood().figureId() == speaker.id()).orElse(null);
		if (now == null || !reply.startsWith(GIVE)) return;
		Offer offer = offers(player, now).stream().filter(o -> reply.equals(GIVE + o.want() + ":" + o.item())).findFirst().orElse(null);
		if (offer == null) return;
		player.getInventory().clearOrCountMatchingItems(s -> isPlain(s, offer.item()), false, offer.count(), player.inventoryMenu.getCraftSlots());
		Struggle after = now.receiving(offer.want(), offer.item(), offer.count(), Legends.nameOf(player)).waiting(PATIENCE);
		if (after.missing(offer.want()) == 0) {
			Standing.earn(player, civilization(now.mood().siteId()), THANKS_FOR_PART);
			Society.befriend(player, speaker.id(), FRIENDSHIP_FOR_PART, "");
		}
		if (after.isWorking()) {
			after = after.waiting(WORK);
			Standing.earn(player, civilization(now.mood().siteId()), THANKS_FOR_ALL);
			Society.befriend(player, speaker.id(), FRIENDSHIP_FOR_ALL, "You brought what I needed when the mood took me.");
			player.giveExperiencePoints(EXPERIENCE);
			tell(now.mood(), nameOf(speaker.id()) + " has begun a mysterious construction!", ChatFormatting.LIGHT_PURPLE);
		}
		data.setStruggle(after);
	}

	/** Hands over what was made for this player, if anything was made here. Gives what to say with it. */
	Optional<String> claim(ServerPlayer player, HistoricalFigure speaker, int home) {
		for (Map.Entry<Integer, String> gift : data.gifts().entrySet()) {
			Artifact artifact = living.story().world().artifact(gift.getKey());
			if (!gift.getValue().equals(Legends.nameOf(player)) || artifact == null || artifact.siteId() != home) continue;
			ItemStack relic = Relics.create(level, artifact, living.story().history());
			if (!player.addItem(relic)) player.spawnAtLocation(level, relic);
			data.giveAway(artifact.id());
			StoryData.of(level).add(new Deed(Deed.Kind.GIFTED, artifact.id(), home, living.story().year(), Legends.nameOf(player)));
			boolean made = living.story().history().eventsAbout(artifact).stream().anyMatch(e -> e.isType("artifact created") && History.id(e, "hist_figure_id") == speaker.id());
			String name = Names.within(artifact.name());
			return Optional.of(made ? "It is done. I do not know where it came from, and I will never make its equal. Take " + name + ". Without you I would have lost my mind."
				: "You are the one who helped us. " + Names.sentences(name) + " was left here for you.");
		}
		return Optional.empty();
	}

	/** What the neighbours say while someone in this town is in a mood. */
	Optional<String> gossip(int home) {
		return data.struggle().filter(now -> now.mood().siteId() == home).map(now -> {
			int maker = now.mood().figureId();
			String place = where(maker).map(w -> " Go and look, " + w + ".").orElse("");
			return now.isWorking() ? "Can you hear it? " + nameOf(maker) + " is making something. Nobody dares to go near."
				: "Something has got hold of " + nameOf(maker) + ". If nobody brings what is needed, it will end badly." + place;
		});
	}

	private Optional<String> where(int figure) {
		Mob body = bodyOf(figure);
		if (body == null) return Optional.empty();
		// Whoever asks is in the same town, so the way from the nearest player is the way from them.
		ServerPlayer player = level.players().stream().min(Comparator.comparingDouble(p -> p.distanceToSqr(body))).orElse(null);
		return player == null ? Optional.empty() : Optional.of(Compass.nearby(body.getBlockX() - player.getBlockX(), body.getBlockZ() - player.getBlockZ()));
	}

	/** So that the player finds the way back with what they went to get. */
	private void mark(ServerPlayer player, HistoricalFigure speaker) {
		Progress.did(player, Milestone.MOOD_NEAR);
		Struggle now = data.struggle().orElseThrow();
		String id = player.getUUID().toString();
		Mob body = bodyOf(speaker.id());
		if (now.markers().containsKey(id) || body == null) return;
		MapMarkers markers = MapMarkers.of(level);
		boolean saved = markers.save(player.getUUID(), new MapMarker(MapMarker.NEW, "Strange mood: " + nameOf(speaker.id()).split(" ")[0],
			body.getBlockX(), body.getBlockY(), body.getBlockZ(), MapMarker.Color.LIGHT_BLUE, true));
		if (saved) data.setStruggle(now.markedFor(id, markers.of(player.getUUID()).getLast().id()));
	}

	private Mob bodyOf(int figure) {
		return level.getEntities(EntityTypeTest.forClass(Villager.class), v -> v.isAlive() && Inhabitants.figureId(v) == figure).stream().findFirst().orElse(null);
	}

	private int civilization(int site) {
		return living.story().history().site(site).map(s -> s.ownerId() >= 0 ? s.ownerId() : s.civId()).orElse(-1);
	}

	private String nameOf(int figure) { return Names.title(living.story().history().figureName(figure)); }

	private void tell(StrangeMood mood, String line, ChatFormatting color) {
		living.story().place(mood.siteId()).ifPresent(place -> level.players().stream().filter(p -> LivingWorld.isIn(p, place))
			.forEach(p -> p.sendSystemMessage(Component.literal(line).withStyle(color))));
	}
}
