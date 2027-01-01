package io.github.gwmandrona.dfworlds.civic;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.Challenge;
import io.github.gwmandrona.dfworlds.creature.Crime;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Reputation;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.embark.Arrival;
import io.github.gwmandrona.dfworlds.faith.Faith;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.travel.Journeys;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;

/** Charges against a player, their trial, and what comes of it. */
final class Justice {
	private static final String TRIAL = "civic.trial";
	private static final String ADMIT = "civic.admit";
	private static final String DENY = "civic.deny";
	private static final String FINE = "civic.fine";
	private static final String CELLS = "civic.cells";
	private static final String HAMMER = "civic.hammer";

	private static final int DAY = 24_000;
	/** People are let out a little after sunrise. */
	private static final int MORNING = 1000;
	private static final double GUARDS_NEARBY = 48;
	/** What the guards leave someone they arrest. */
	private static final float ALIVE = 6;

	/** Beaten by guards during this tick, by the id of the civilization that wants them. */
	private static final Map<ServerPlayer, Integer> ARRESTED = new HashMap<>();

	private Justice() {
	}

	static void init() {
		Crime.WITNESSED.register(Justice::charge);
		Challenge.setWanted((player, civ) -> StoryModule.storyOf(player.level()).isEmpty() || !docket(player, civ).isClean());
		ServerLivingEntityEvents.ALLOW_DEATH.register((victim, source, amount) -> {
			if (!(victim instanceof ServerPlayer player) || !(source.getEntity() instanceof LivingEntity guard) || MobRoles.of(guard) != Role.GUARD) {
				return true;
			}
			int civ = Standing.peopleOf(player.level(), MobRoles.civilizationOf(guard));
			if (docket(player, civ).isClean()) {
				return true;
			}
			player.setHealth(ALIVE);
			ARRESTED.put(player, civ);
			return false;
		});
		// Nobody can be moved while they are being hit.
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (!ARRESTED.isEmpty()) {
				Map<ServerPlayer, Integer> now = Map.copyOf(ARRESTED);
				ARRESTED.clear();
				now.forEach(Justice::arrest);
			}
		});
	}

	static Docket docket(ServerPlayer player, int civ) {
		return CivicData.of(player).docket(civ);
	}

	private static void set(ServerPlayer player, int civ, Docket docket) {
		CivicData.Affairs affairs = CivicData.of(player);
		if (docket.isClean()) {
			affairs.dockets().remove(civ);
		} else {
			affairs.dockets().put(civ, docket);
		}
		CivicData.of(player.level()).setDirty();
	}

	private static void charge(ServerPlayer player, int group, Reputation.Deed deed) {
		if (!Docket.isCrime(deed) || StoryModule.storyOf(player.level()).isEmpty()) {
			return;
		}
		int civ = Standing.peopleOf(player.level(), group);
		int site = StoryModule.storyOf(player.level()).flatMap(story -> story.placeAt(player.getBlockX(), player.getBlockZ()))
			.map(place -> place.site().id()).orElse(-1);
		Docket before = docket(player, civ);
		Docket after = before.add(new Docket.Charge(deed, site, Faith.day(player.level())));
		set(player, civ, after);
		player.sendSystemMessage(Component.literal("You were seen. You are charged with " + new Docket(List.of(after.charges().getLast()), Docket.Plea.NONE).describe()
			+ "." + (before.isClean() ? " A ruler of these people can hear your case." : "")).withStyle(ChatFormatting.RED));
	}

	/** What can be said to this person about the player's crimes. */
	static List<TalkView.Reply> replies(ServerPlayer player, Town town, HistoricalFigure speaker) {
		if (docket(player, town.civ()).isClean()) {
			return List.of();
		}
		return List.of(new TalkView.Reply(TRIAL, hears(player, town, speaker) ? "I will answer for my crimes." : "Who judges crimes here?"));
	}

	/** Enemies can turn themselves in to anyone, because they would not get as far as the ruler. */
	private static boolean hears(ServerPlayer player, Town town, HistoricalFigure speaker) {
		return Standing.isEnemy(player, town.civ()) || town.judge().filter(speaker::equals).isPresent() || town.rulers().contains(speaker);
	}

	/** Null if this is not about crimes. */
	static Answer answer(ServerPlayer player, Town town, HistoricalFigure speaker, String id) {
		if (!Set.of(TRIAL, ADMIT, DENY, FINE, CELLS, HAMMER).contains(id)) {
			return null;
		}
		Docket docket = docket(player, town.civ());
		if (docket.isClean()) {
			return Answer.of("Nobody here accuses you of anything.");
		}
		if (!hears(player, town, speaker)) {
			return Answer.of(town.judge().map(judge -> town.nameOf(judge) + " does. " + town.whereIs(player, judge)).orElse("Nobody, these days."));
		}
		if (docket.plea() == Docket.Plea.NONE) {
			return switch (id) {
				case ADMIT -> {
					set(player, town.civ(), docket.plead(Docket.Plea.ADMITTED));
					yield sentence(player, town, "Then I will be fair. ");
				}
				case DENY -> deny(player, town, docket, player.getRandom().nextDouble());
				default -> new Answer("You are accused of " + docket.describe() + ". There are witnesses. What do you say to it?",
					List.of(new TalkView.Reply(ADMIT, "I did it."), new TalkView.Reply(DENY, "It was not me.")));
			};
		}
		Sentence sentence = Sentence.of(docket);
		return switch (id) {
			case FINE -> {
				if (sentence.fine() == 0 || !Purse.pay(player, sentence.fine())) {
					yield sentence(player, town, "You do not have that much. ");
				}
				serve(player, town.civ());
				yield Answer.of("That settles it. Do not let me see you here for this again.");
			}
			case HAMMER -> {
				hammer(player, sentence.blows());
				serve(player, town.civ());
				yield Answer.of("It is done. Someone help them up.");
			}
			case CELLS -> {
				if (!canWait(player)) {
					yield sentence(player, town, "The cells are full. ");
				}
				serve(player, town.civ());
				release(player, town.place(), sentence.days());
				yield new Answer("You have served your time. Go, and stay out of trouble.", List.of());
			}
			default -> sentence(player, town, "We have been through this. ");
		};
	}

	/** @param luck from 0 to 1, where lower is better */
	static Answer deny(ServerPlayer player, Town town, Docket docket, double luck) {
		if (luck < Sentence.doubt(docket, PlayerSkills.of(player).bonus(Skill.PERSUADER), Standing.of(player, town.civ()))) {
			set(player, town.civ(), Docket.CLEAN);
			Standing.change(player, town.civ(), docket.cost());
			calmGuards(player, town.civ());
			return Answer.of("The witnesses are not so sure any more. You are free to go, and I am sorry for the trouble.");
		}
		set(player, town.civ(), docket.plead(Docket.Plea.DENIED_AND_CONVICTED));
		return sentence(player, town, "I do not believe you, and lying makes it worse. ");
	}

	private static Answer sentence(ServerPlayer player, Town town, String before) {
		Docket docket = docket(player, town.civ());
		Sentence sentence = Sentence.of(docket);
		List<TalkView.Reply> replies = new ArrayList<>();
		if (sentence.fine() > 0) {
			replies.add(new TalkView.Reply(FINE, "I will pay " + Coins.silverWords(sentence.fine()) + "."));
		}
		if (canWait(player)) {
			replies.add(new TalkView.Reply(CELLS, "Lock me up for " + days(sentence.days()) + "."));
		}
		replies.add(new TalkView.Reply(HAMMER, "I will take " + (sentence.blows() == 1 ? "one blow" : sentence.blows() + " blows") + " of the hammer."));
		return new Answer(before + "For " + docket.describe() + (docket.hasMurder() ? " no money is enough." : " you owe us.") + " Choose how you pay for it.", replies);
	}

	/** Days in the cells go by at once. The clock is everyone's, so that only works for a player who is alone in the game. */
	private static boolean canWait(ServerPlayer player) {
		return player.level().getServer().getPlayerCount() == 1;
	}

	private static String days(int days) {
		return days == 1 ? "a day" : days + " days";
	}

	/** It is over: nothing is held against the player any more, though not all is forgotten. */
	private static void serve(ServerPlayer player, int civ) {
		Docket docket = docket(player, civ);
		int before = Standing.of(player, civ);
		set(player, civ, Docket.CLEAN);
		Standing.change(player, civ, Sentence.standingAfter(before, docket) - before);
		calmGuards(player, civ);
	}

	/** Hurts badly, but never kills. */
	private static void hammer(ServerPlayer player, int blows) {
		player.setHealth(Math.max(Math.min(player.getHealth(), 2), player.getHealth() - 2 * blows));
		player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 200 * blows, 0));
		player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200 * blows, 0));
		player.level().playSound(null, player.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.6F, 0.7F);
	}

	/** Lets the days go by and puts the player back on the square. */
	private static void release(ServerPlayer player, StoryLevel.PlacedSite place, int days) {
		ServerLevel level = player.level();
		if (canWait(player)) {
			int today = (int) Math.floorMod(level.getDefaultClockTime(), (long) DAY);
			Journeys.passTime(level, days * DAY - today + MORNING);
			player.connection.send(new ClientboundSetTitleTextPacket(Component.literal(days == 1 ? "A day later" : days + " days later")));
		}
		level.playSound(null, player.blockPosition(), SoundEvents.IRON_DOOR_CLOSE, SoundSource.PLAYERS, 1, 0.8F);
		player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, false, false));
		StoryLevel story = StoryModule.storyOf(level).orElse(null);
		if (place != null && story != null) {
			BlockPos spot = Arrival.spotIn(level, story, place);
			player.teleportTo(level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, Set.of(), 180, 0, true);
		}
	}

	/** Beaten by the guards: tried without a word, robbed of the fine, and locked up instead of killed. */
	private static void arrest(ServerPlayer player, int civ) {
		Docket docket = docket(player, civ);
		if (docket.isClean() || !player.isAlive()) {
			return;
		}
		Sentence sentence = Sentence.of(docket.plead(Docket.Plea.DENIED_AND_CONVICTED));
		int taken = Math.min(Coins.silver(sentence.fine()), Money.of(player));
		Money.take(player, taken);
		StoryLevel.PlacedSite place = StoryModule.storyOf(player.level()).flatMap(story -> story.placeAt(player.getBlockX(), player.getBlockZ())).orElse(null);
		serve(player, civ);
		player.clearFire();
		release(player, place, sentence.days());
		player.sendSystemMessage(Component.literal("The guards dragged you to the cells for " + docket.describe() + "."
			+ (taken > 0 ? " They kept " + Coins.words(taken) + "." : "") + " You have paid for it now" + (place == null ? "."
			: ", and " + Names.within(place.site().name()) + " lets you go.")).withStyle(ChatFormatting.GOLD));
	}

	private static void calmGuards(ServerPlayer player, int civ) {
		Challenge.forgive(player);
		for (Mob mob : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(GUARDS_NEARBY),
				m -> m.getTarget() == player && Standing.peopleOf(player.level(), MobRoles.civilizationOf(m)) == civ)) {
			mob.setTarget(null);
			if (mob instanceof NeutralMob guard) {
				guard.stopBeingAngry();
			}
		}
	}

	/** For the journal. */
	static List<String> describe(ServerPlayer player, int civ) {
		Docket docket = docket(player, civ);
		return docket.isClean() ? List.of() : List.of("You are wanted here for " + docket.describe() + ". Speak to the ruler to settle it.");
	}
}
