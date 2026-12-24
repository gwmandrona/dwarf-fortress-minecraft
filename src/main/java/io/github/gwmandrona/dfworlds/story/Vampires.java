package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.civic.CivicModule;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.curse.Affliction;
import io.github.gwmandrona.dfworlds.curse.Casebook;
import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.curse.Moon;
import io.github.gwmandrona.dfworlds.living.Ages;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.society.Routines;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.society.Tie;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.Vec3;

/**
 * A vampire in a town that a player is in. They live there under a false name, kill at night, and it is up to the player
 * to work out who they are. There is only ever one at a time. What people can tell is in {@link Casebook}.
 */
final class Vampires {
	/** Starts the id of every reply about the deaths. */
	static final String REPLY = "vampire:";
	static final String DEATHS = REPLY + "deaths";
	private static final String ACCUSE = REPLY + "accuse", ACCUSE_SURELY = REPLY + "surely";
	/** The vampire, the first victim, and enough others to tell what happened. */
	static final int FEWEST_PEOPLE = Casebook.FEWEST + 2;
	private static final int SECOND = 20, MINUTE = 60 * SECOND;
	/** Time spent in towns before the first one, and between two. */
	private static final int FIRST_WAIT = 30 * MINUTE;
	private static final int SHORTEST_WAIT = 60 * MINUTE, LONGEST_WAIT = 120 * MINUTE;
	/** They set out once everyone sleeps, and are home before anyone wakes. */
	private static final int OUT_AT = 14_000, HOME_BY = 21_000;
	private static final int MOST_VICTIMS = 4, MOST_MISTAKES = 3;
	/** They move on when nobody has been around for this long. */
	private static final int FORGOTTEN_AFTER = 12;
	private static final float SPEED = 0.6F;
	private static final double BITE_RANGE = 1.8;
	private static final int BITE_TICKS = 3 * SECOND;
	private static final double SIGHT = 24;
	/** Wider than what a player sees at the edges of the screen would be unfair to the vampire. */
	private static final double IN_VIEW = 0.5;
	/** From this friendship on, a player would miss them. */
	private static final int FRIEND = 40;
	private static final int INSULTED = -25, SLANDER = -5;
	private static final int THANKS = 12, THANKS_OF_FAMILY = 35, EXPERIENCE = 150, REWARD = 12;
	private static final float LIFE_STOLEN = 0.5F;

	private final LivingWorld living;
	private final ServerLevel level;
	private final CurseData data;
	/** Where history was asked to send a vampire, or -1. */
	private int asked = -1;
	/** Whom they are after tonight, or -1, and how long they have been drinking. Not saved: they choose again. */
	private int prey = -1;
	private int bite;

	Vampires(LivingWorld living, ServerLevel level, CurseData data) {
		this.living = living;
		this.level = level;
		this.data = data;
	}

	/** Those who strike a vampire, or see one die, find out what they are. */
	static void init() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> {
			if (taken > 0 && victim.isAlive() && source.getEntity() instanceof ServerPlayer player) expose(victim, player);
			if (taken > 0 && source.getEntity() instanceof LivingEntity vampire && vampire.entityTags().contains(Curses.VAMPIRE_TAG)) {
				vampire.heal(taken * LIFE_STOLEN);
			}
		});
		ServerLivingEntityEvents.ALLOW_DEATH.register((victim, source, amount) -> {
			if (!victim.entityTags().contains(Curses.MASK_TAG)) return true;
			victim.setHealth(1);
			return !expose(victim, source.getEntity() instanceof ServerPlayer player ? player : null);
		});
	}

	private static boolean expose(LivingEntity victim, ServerPlayer player) {
		if (!victim.entityTags().contains(Curses.MASK_TAG) || !(victim instanceof Mob mask) || !(mask.level() instanceof ServerLevel level)) return false;
		return StoryModule.livingOf(level).filter(l -> l.vampires().unmask(mask, player)).isPresent();
	}

	/** Call only when history can be written. */
	void tick(int ticks) {
		VampireCase now = data.hunt().orElse(null);
		if (now == null || now.loose()) {
			await(ticks);
			return;
		}
		HistoricalFigure mask = living.story().world().figure(now.mask());
		if (mask == null || !mask.isAlive() || StoryData.of(level).isGone(mask.id()) || !isAllowed()) {
			data.setHunt(null);
			return;
		}
		live(now, today());
	}

	private boolean isAllowed() { return level.getGameRules().get(HistoryRules.VAMPIRES); }

	private Strength strength() { return level.getGameRules().get(WorldSettings.VAMPIRE_STRENGTH); }

	private int nightsBetween() {
		return switch (strength()) {
			case LOW -> 3;
			case USUAL -> 2;
			case HIGH -> 1;
		};
	}

	private long today() { return Moon.day(level.getDefaultClockTime()); }

	private int time() { return (int) Math.floorMod(level.getDefaultClockTime(), (long) Moon.DAY); }

	// --- How one begins ----------------------------------------------------------------------------------------------

	private void await(int ticks) {
		if (!isAllowed() || living.raids().isUnderWay()) return;
		StoryLevel.PlacedSite town = level.players().stream().flatMap(p -> living.story().placeAt(p.getBlockX(), p.getBlockZ()).stream())
			.filter(Vampires::isTown).findFirst().orElse(null);
		if (town == null) return;
		int wait = (data.vampireWait() < 0 ? FIRST_WAIT : data.vampireWait()) - (int) (ticks * strength().rate());
		data.setVampireWait(Math.max(0, wait));
		// Someone who has just moved here takes a moment to arrive.
		if (wait <= 0 && !hunt(town)) data.setVampireWait(asked >= 0 ? 5 * SECOND : 2 * MINUTE);
	}

	private static boolean isTown(StoryLevel.PlacedSite place) {
		return place.plan().fate().kind() == SiteFate.Kind.STANDING && !Outlaws.isCamp(place.site());
	}

	/** Has a vampire hunt in this town from the next night on. If none lives here, one comes first. False if there is nobody to hunt. */
	boolean hunt(StoryLevel.PlacedSite town) {
		if (data.hunt().filter(h -> !h.loose()).isPresent() || !isTown(town)) return false;
		int site = town.site().id();
		List<HistoricalFigure> people = grownPeople(site);
		if (people.stream().filter(f -> !Curses.isMask(f)).count() < FEWEST_PEOPLE - 1) {
			asked = -1;
			return false;
		}
		HistoricalFigure mask = people.stream().filter(Curses::isMask).findFirst().orElse(null);
		if (mask == null) {
			boolean again = asked == site;
			asked = again ? -1 : site;
			if (!again) living.disguise(site);
			return !again;
		}
		asked = -1;
		data.setVampireWait(level.getRandom().nextIntBetweenInclusive(SHORTEST_WAIT, LONGEST_WAIT));
		data.setHunt(VampireCase.begin(site, mask.id(), level.getRandom().nextLong(), time() < OUT_AT ? today() : today() + 1, today()));
		return true;
	}

	/** Called once history has written something that took no time. */
	void arrived(List<HistoricalEvent> events) {
		for (HistoricalEvent event : events) {
			if (!event.fields().has(Curses.MASK_OF)) continue;
			int site = History.id(event, History.SITE);
			living.upkeep().refresh(site);
			if (asked == site) living.story().place(site).ifPresent(this::hunt);
		}
	}

	/** Those who can be met here, without the ones who travel with a player. */
	private List<HistoricalFigure> grownPeople(int site) {
		StoryData told = StoryData.of(level);
		int adult = living.story().year() - Ages.ADULT;
		return Inhabitants.peopleOf(living.story(), told, site).stream().filter(f -> f.isAlive() && f.birthYear() <= adult && !told.isGone(f.id())
			&& !Companions.isCompanion(level, f.id()) && living.story().history().homeOf(f).filter(h -> h.id() == site).isPresent() && !Beasts.isBeast(f)
			// They have no trouble with a killer among them.
			&& !f.race().equalsIgnoreCase("GOBLIN")).toList();
	}

	// --- Hunting -----------------------------------------------------------------------------------------------------

	private void live(VampireCase now, long today) {
		StoryLevel.PlacedSite place = living.story().place(now.site()).orElse(null);
		if (place == null) return;
		if (level.players().stream().noneMatch(p -> LivingWorld.isIn(p, place))) {
			// With nobody to see it, they lie low.
			prey = -1;
			if (now.nextNight() <= today) data.setHunt(now.waitingUntil(today + 1));
			if (today - now.lastSeen() > FORGOTTEN_AFTER) flee(now);
			return;
		}
		if (now.lastSeen() != today) now = keep(now.seenOn(today));
		boolean day = time() < Moon.DUSK - 500;
		if (day && today <= now.nextNight() && (now.victims().size() >= MOST_VICTIMS || now.wrong() >= MOST_MISTAKES)) {
			flee(now);
			return;
		}
		if (today < now.nextNight() || today == now.nextNight() && time() < OUT_AT) return;
		if (living.raids().isUnderWay()) {
			data.setHunt(now.waitingUntil(today + 1));
			return;
		}
		if (prey < 0 || StoryData.of(level).isGone(prey)) {
			prey = choose(now);
			bite = 0;
			if (prey < 0) {
				data.setHunt(now.waitingUntil(today + 1));
				return;
			}
		}
		Mob vampire = bodyOf(now.mask()), victim = bodyOf(prey);
		boolean late = today > now.nextNight() || time() >= HOME_BY;
		if (late) {
			// They did not need to be seen. The night is over, or the player slept through it.
			kill(now, victim, today);
			return;
		}
		if (vampire == null || victim == null) return;
		if (!vampire.entityTags().contains(Routines.BUSY_TAG)) vampire.addTag(Routines.BUSY_TAG);
		if (vampire.isSleeping()) vampire.stopSleeping();
		if (vampire.distanceTo(victim) > BITE_RANGE || !vampire.hasLineOfSight(victim)) {
			bite = 0;
			return;
		}
		ServerPlayer witness = level.players().stream().filter(p -> sees(p, vampire)).findFirst().orElse(null);
		if (witness != null) {
			prey = -1;
			witness.sendSystemMessage(Component.literal("You catch " + nameOf(now.mask()) + " bent over " + nameOf(Inhabitants.figureId(victim)) + "!").withStyle(ChatFormatting.RED));
			unmask(vampire, witness);
			return;
		}
		drink(level, victim);
		bite += SECOND;
		if (bite >= BITE_TICKS) kill(now, victim, today);
	}

	private VampireCase keep(VampireCase now) {
		data.setHunt(now);
		return now;
	}

	static void drink(ServerLevel level, LivingEntity victim) {
		level.sendParticles(new DustParticleOptions(Affliction.BLOOD_RED, 1), victim.getX(), victim.getY() + 0.5, victim.getZ(), 12, 0.3, 0.2, 0.3, 0);
		level.playSound(null, victim.blockPosition(), SoundEvents.GENERIC_DRINK.value(), SoundSource.NEUTRAL, 0.5F, 0.7F);
	}

	private static boolean sees(ServerPlayer player, Mob vampire) {
		if (player.isSpectator() || player.isSleeping() || player.distanceTo(vampire) > SIGHT || !player.hasLineOfSight(vampire)) return false;
		return player.getLookAngle().dot(vampire.getEyePosition().subtract(player.getEyePosition()).normalize()) > IN_VIEW;
	}

	/**
	 * Whom to kill next, or -1. Nobody whom a player still needs, and friends of a player only when nobody else is left.
	 * Those who know something true are spared too, or the mystery could no longer be solved.
	 */
	private int choose(VampireCase now) {
		StoryLevel story = living.story();
		Set<Integer> needed = new HashSet<>();
		StoryData told = StoryData.of(level);
		told.promised().forEach(key -> story.quest(key).ifPresent(q -> needed.add(q.giverId())));
		living.moods().maker().ifPresent(needed::add);
		needed.addAll(living.intrigues().needed());
		CivicModule.eachCreditor(level, story, ruler -> needed.add(ruler.id()));
		Casebook book = now.book();
		List<HistoricalFigure> lots = new ArrayList<>(grownPeople(now.site()).stream().filter(f -> !Curses.isMask(f) && !needed.contains(f.id())
			&& !story.residents().isLeader(f) && bodyOf(f.id()) != null)
			.filter(f -> book == null || book.of(f.id()).kind() == Casebook.Kind.NOTHING || book.of(f.id()).kind() == Casebook.Kind.BLAMES).toList());
		// The town has to keep enough people to tell what happened.
		if (lots.isEmpty() || book == null && grownPeople(now.site()).size() < FEWEST_PEOPLE) return -1;
		Collections.shuffle(lots, new Random(now.seed() + now.victims().size()));
		return lots.stream().min(Comparator.comparingInt(f -> level.players().stream().anyMatch(p -> Society.friendship(p, f.id()) >= FRIEND) ? 1 : 0))
			.map(HistoricalFigure::id).orElse(-1);
	}

	private void kill(VampireCase now, Mob victim, long today) {
		int dead = prey;
		prey = -1;
		bite = 0;
		rest(now.mask());
		// The deed comes first, so that the death below is not counted as another one.
		StoryData.of(level).add(new Deed(Deed.Kind.DRAINED, dead, now.site(), living.story().year(), ""));
		if (victim != null) victim.kill(level);
		List<Casebook.Witness> town = grownPeople(now.site()).stream().map(f -> new Casebook.Witness(f.id(), rivalOf(f.id()))).toList();
		// Whoever sleeps until morning wakes a day later than the hunt began.
		long night = time() < Moon.DUSK ? today - 1 : today;
		boolean first = now.victims().isEmpty();
		data.setHunt(now.killed(dead, town, night + nightsBetween()));
		tell(now.site(), nameOf(dead) + " was found dead, without a drop of blood left.", ChatFormatting.RED);
		tell(now.site(), first ? "One of the people here is a vampire under a false name. Ask them what they know about the deaths, and accuse the one whose story does not hold."
			: "The vampire is still here. Ask what people know about the deaths.", ChatFormatting.GRAY);
	}

	private int rivalOf(int figure) {
		return Society.tiesOf(level, figure).stream().filter(t -> t.kind() == Tie.Kind.GRUDGE).map(Tie::other).findFirst().orElse(-1);
	}

	/** Lets them go home as if nothing had happened. */
	private void rest(int mask) {
		Mob body = bodyOf(mask);
		if (body != null) body.removeTag(Routines.BUSY_TAG);
	}

	/** Leaves for another town. History may bring them back under another name. */
	private void flee(VampireCase now) {
		String name = nameOf(now.mask());
		leave(now);
		tell(now.site(), name + " is gone, and the bed was never slept in. It was " + name + " all along. The vampire will live on somewhere else, under another name.", ChatFormatting.RED);
	}

	private void leave(VampireCase now) {
		StoryData.of(level).add(new Deed(Deed.Kind.FLED, now.mask(), now.site(), living.story().year(), ""));
		vanish(bodyOf(now.mask()));
		data.setHunt(null);
		prey = -1;
	}

	private void vanish(Mob body) {
		if (body == null) return;
		level.sendParticles(ParticleTypes.LARGE_SMOKE, body.getX(), body.getY() + 1, body.getZ(), 30, 0.3, 0.6, 0.3, 0.02);
		body.discard();
	}

	/** Called every tick after someone who is a mask has decided where to go. */
	void guide(Mob mob) {
		VampireCase now = data.hunt().orElse(null);
		if (now == null || !(mob instanceof Villager vampire) || Inhabitants.figureId(mob) != now.mask()) return;
		boolean out = prey >= 0 && !now.loose() && time() >= OUT_AT && time() < HOME_BY;
		if (!out) {
			// Also after the game was closed in the middle of a hunt.
			if (level.getGameTime() % 20 == 0 && prey < 0) vampire.removeTag(Routines.BUSY_TAG);
			return;
		}
		Mob victim = bodyOf(prey);
		if (victim == null) return;
		if (vampire.distanceTo(victim) <= BITE_RANGE && vampire.hasLineOfSight(victim)) {
			vampire.getNavigation().stop();
			vampire.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
			vampire.getMoveControl().setWantedPosition(vampire.getX(), vampire.getY(), vampire.getZ(), 0);
			vampire.getLookControl().setLookAt(victim, 30, 30);
			return;
		}
		BlockPos next = victim.blockPosition();
		WalkTarget way = vampire.getBrain().getMemory(MemoryModuleType.WALK_TARGET).orElse(null);
		if (way == null || !way.getTarget().currentBlockPosition().equals(next)) {
			vampire.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(next, SPEED, 0));
		}
	}

	// --- Finding them out --------------------------------------------------------------------------------------------

	/** The mask falls, and the vampire fights. False if this was no mask. */
	boolean unmask(Mob mask, ServerPlayer player) {
		StoryLevel story = living.story();
		HistoricalFigure figure = story.world().figure(Inhabitants.figureId(mask));
		HistoricalFigure vampire = figure == null || !Curses.isMask(figure) ? null : story.world().figure(Curses.vampireBehind(figure));
		if (vampire == null || StoryData.of(level).isGone(figure.id())) return false;
		int site = story.history().homeOf(figure).map(s -> s.id()).orElse(-1);
		VampireCase now = data.hunt().filter(h -> h.mask() == figure.id()).orElse(null);
		StoryData.of(level).add(new Deed(player == null ? Deed.Kind.FLED : Deed.Kind.UNMASKED, figure.id(), site, story.year(), player == null ? "" : player.getGameProfile().name()));
		prey = -1;
		// A vampire whom nobody was after yet can be avenged on no one, but their death still counts.
		data.setHunt((now == null ? VampireCase.begin(site, figure.id(), 0, 0, today()) : now).onTheLoose());
		Vec3 at = mask.position();
		vanish(mask);
		Mob body = NamedCreatures.spawnVampire(level, BlockPos.containing(at), vampire);
		if (body == null) return true;
		body.snapTo(at.x, at.y, at.z, mask.getYRot(), 0);
		if (player != null) {
			Listening.end(player);
			body.setTarget(player);
		}
		level.playSound(null, body.blockPosition(), SoundEvents.VEX_CHARGE, SoundSource.HOSTILE, 1.5F, 0.6F);
		String line = Names.title(figure.name()) + " bares long teeth. It is " + Names.title(vampire.name()) + ", the vampire!";
		level.players().stream().filter(p -> p.distanceTo(body) < 64).forEach(p -> p.sendSystemMessage(Component.literal(line).withStyle(ChatFormatting.RED)));
		return true;
	}

	/** Thanks whoever killed a vampire. */
	void died(LivingEntity entity, ServerPlayer killer) {
		if (!entity.entityTags().contains(Curses.VAMPIRE_TAG)) return;
		int dead = Inhabitants.figureId(entity);
		VampireCase now = data.hunt().filter(h -> h.loose() && behind(h.mask()) == dead).orElse(null);
		if (now != null) data.setHunt(null);
		entity.spawnAtLocation(level, Affliction.blood());
		if (killer == null) return;
		killer.giveExperiencePoints(EXPERIENCE);
		if (now == null) return;
		StoryLevel story = living.story();
		story.history().site(now.site()).ifPresent(town -> Standing.earn(killer, town.ownerId() >= 0 ? town.ownerId() : town.civId(), THANKS));
		Set<Integer> mourners = new HashSet<>();
		for (int victim : now.victims()) {
			Society.tiesOf(level, victim).stream().filter(t -> t.kind() != Tie.Kind.GRUDGE && mourners.add(t.other())).forEach(t ->
				Society.befriend(killer, t.other(), THANKS_OF_FAMILY, "You killed the vampire that took " + nameOf(victim) + " from me."));
		}
		if (now.victims().isEmpty()) return;
		ItemStack reward = new ItemStack(Items.EMERALD, REWARD);
		if (!killer.addItem(reward)) killer.spawnAtLocation(level, reward);
		killer.sendSystemMessage(Component.literal("The nights in " + Names.within(story.history().siteName(now.site())) + " are quiet again. Its people press " + REWARD
			+ " emeralds into your hands.").withStyle(ChatFormatting.GREEN));
	}

	private int behind(int mask) {
		HistoricalFigure figure = living.story().world().figure(mask);
		return figure == null ? -1 : Curses.vampireBehind(figure);
	}

	// --- Talking about it --------------------------------------------------------------------------------------------

	/** The town where a vampire is hunting. */
	Optional<Integer> scene() {
		return data.hunt().filter(h -> !h.loose()).map(VampireCase::site);
	}

	private Optional<VampireCase> openCase(int home) {
		return data.hunt().filter(h -> !h.loose() && h.site() == home && !h.victims().isEmpty());
	}

	boolean isTheTalkOf(int home) {
		return openCase(home).isPresent();
	}

	/** What the neighbours say without being asked. */
	Optional<String> gossip(int home) {
		return openCase(home).map(now -> nameOf(now.victims().getLast()) + " was found without a drop of blood. It was one of us. Who else could walk in at night?");
	}

	/** Answers one of the replies about the deaths. Empty if the talk is over, because the vampire has other plans. */
	Optional<Moods.Answer> answer(ServerPlayer player, HistoricalFigure speaker, String id) {
		int home = living.story().history().homeOf(speaker).map(s -> s.id()).orElse(-1);
		VampireCase now = openCase(home).orElse(null);
		if (now == null) return Optional.of(new Moods.Answer("There is nothing more to say about that.", List.of()));
		return switch (id) {
			case ACCUSE -> Optional.of(new Moods.Answer("Me? Think well before you say that aloud.", List.of(new TalkView.Reply(ACCUSE_SURELY, "I do. You killed them, vampire."))));
			case ACCUSE_SURELY -> accuse(now, player, speaker);
			default -> {
				data.setHunt(now.telling(player.getUUID(), speaker.id()));
				yield Optional.of(new Moods.Answer(now.book().words(speaker.id(), this::nameOf), List.of(new TalkView.Reply(ACCUSE, "I think you are the vampire."))));
			}
		};
	}

	private Optional<Moods.Answer> accuse(VampireCase now, ServerPlayer player, HistoricalFigure speaker) {
		if (now.hasAccusedOn(player.getUUID(), today())) {
			return Optional.of(new Moods.Answer("You have wronged one of us today already. Nobody will listen to you before tomorrow.", List.of()));
		}
		if (speaker.id() == now.mask()) {
			Mob body = bodyOf(speaker.id());
			if (body != null) unmask(body, player);
			return Optional.empty();
		}
		VampireCase after = now.misled(player.getUUID(), today());
		data.setHunt(after);
		Society.befriend(player, speaker.id(), INSULTED, "You called me a vampire.");
		living.story().history().site(now.site()).ifPresent(town -> Standing.change(player, town.ownerId() >= 0 ? town.ownerId() : town.civId(), SLANDER));
		String warning = after.wrong() >= MOST_MISTAKES ? " While you chase the innocent, the real one is packing." : "";
		return Optional.of(new Moods.Answer("How dare you! I have eaten and slept beside these people all my life. Look elsewhere." + warning, List.of()));
	}

	/** What this player has been told, for the journal. */
	List<String> notes(ServerPlayer player, int site) {
		VampireCase now = openCase(site).orElse(null);
		if (now == null) return List.of();
		List<String> lines = new ArrayList<>();
		lines.add("A vampire lives here under a false name. Killed so far: " + String.join(", ", now.victims().stream().map(this::nameOf).toList()) + ".");
		Casebook book = now.book();
		now.heardBy(player.getUUID()).forEach(witness -> lines.add(book.note(witness, this::nameOf)));
		return lines;
	}

	private Mob bodyOf(int figure) {
		return level.getEntities(EntityTypeTest.forClass(Villager.class), v -> v.isAlive() && Inhabitants.figureId(v) == figure).stream().findFirst().orElse(null);
	}

	private String nameOf(int figure) { return Names.title(living.story().history().figureName(figure)); }

	private void tell(int site, String line, ChatFormatting color) {
		living.story().place(site).ifPresent(place -> level.players().stream().filter(p -> LivingWorld.isIn(p, place))
			.forEach(p -> p.sendSystemMessage(Component.literal(line).withStyle(color))));
	}
}
