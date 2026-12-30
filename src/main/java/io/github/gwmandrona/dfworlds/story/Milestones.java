package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.blight.CursedLands;
import io.github.gwmandrona.dfworlds.civic.CivicModule;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Necromancers;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillSheet;
import io.github.gwmandrona.dfworlds.curse.Affliction;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.injury.Injuries;
import io.github.gwmandrona.dfworlds.legend.Feat;
import io.github.gwmandrona.dfworlds.legend.Legend;
import io.github.gwmandrona.dfworlds.market.Ware;
import io.github.gwmandrona.dfworlds.season.Seasons;
import io.github.gwmandrona.dfworlds.terrain.Underworld;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Tells the guide what a player has been through, as far as it can be seen from how things stand. What happens in a moment
 * calls {@link io.github.gwmandrona.dfworlds.guide.Progress#did} where it happens.
 */
public final class Milestones {
	private static final int PLACES = 3, LEVEL = 5, SILVER = 20;

	private Milestones() {
	}

	/** Which of them are true right now. */
	public static Set<Milestone> of(ServerPlayer player) {
		Set<Milestone> all = EnumSet.noneOf(Milestone.class);
		add(all, Milestone.HAS_COMPANY, !Companions.partyOf(player).isEmpty());
		SkillSheet skills = PlayerSkills.of(player);
		add(all, Milestone.SKILLED, Stream.of(Skill.values()).anyMatch(skill -> skills.level(skill) >= LEVEL));
		add(all, Milestone.EARNED_SILVER, Money.of(player) >= Coins.silver(SILVER));
		add(all, Milestone.IN_UNDERWORLD, Underworld.is(player.level()));
		add(all, Milestone.IS_CURSED, !Affliction.title(player).isEmpty());
		add(all, Milestone.IS_NECROMANCER, Necromancers.isNecromancer(player));
		add(all, Milestone.IS_WOUNDED, !Injuries.of(player).untreated().isEmpty());
		StoryModule.livingOf(player.level()).ifPresent(living -> see(player, living, all));
		return all;
	}

	private static void add(Set<Milestone> all, Milestone milestone, boolean reached) {
		if (reached) all.add(milestone);
	}

	private static void see(ServerPlayer player, LivingWorld living, Set<Milestone> all) {
		ServerLevel level = player.level();
		StoryLevel story = living.story();
		StoryData.Journal journal = StoryData.of(level).journal(player.getUUID());
		add(all, Milestone.GAVE_WORD, !journal.accepted().isEmpty() || !journal.finished().isEmpty());
		add(all, Milestone.KEPT_WORD, !journal.finished().isEmpty());
		add(all, Milestone.HEARD_RUMOR, !journal.rumors().isEmpty());
		add(all, Milestone.SAW_PLACES, journal.visitedSites().size() >= PLACES);
		add(all, Milestone.IN_DUNGEON, StoryModule.dungeonAt(player, story).isPresent());
		add(all, Milestone.IN_HARD_WINTER, Seasons.isHardWinter(level, player.getBlockX(), player.getBlockZ()));
		add(all, Milestone.ON_CURSED_LAND, !CursedLands.brief(player).isEmpty());
		add(all, Milestone.ON_HUNTING_GROUND, living.wilds().troubleAt(player).startsWith(Wilds.HUNTING_GROUND));
		add(all, Milestone.GUARDS_CARAVAN, !living.caravans().promises(player).isEmpty());
		add(all, Milestone.FIGHTS_FOR_ARMY, !living.armies().promises(player).isEmpty());
		add(all, Milestone.ON_TRAIL, living.intrigues().inquiry(player) != null);
		add(all, Milestone.FOLLOWS_FAITH, living.creeds().hasFaith(player));
		add(all, Milestone.UNDER_ATTACK, living.raids().isUnderAttack(player.blockPosition()));
		living.reigns().of(player).ifPresent(estate -> {
			all.add(Milestone.SERVES_RULER);
			add(all, Milestone.HOLDS_LAND, !estate.reign().fiefs().isEmpty());
			add(all, Milestone.WEARS_CROWN, estate.reign().crowned());
		});
		story.placeAt(player.getBlockX(), player.getBlockZ()).ifPresent(here -> {
			int site = here.site().id();
			SiteFate.Kind fate = here.plan().fate().kind();
			add(all, Milestone.IN_RUIN, fate.ruined());
			if (fate != SiteFate.Kind.STANDING || story.residents().of(site).isEmpty()) return;
			all.add(Milestone.IN_TOWN);
			add(all, Milestone.AT_FESTIVAL, living.festivities().at(site).isPresent());
			add(all, Milestone.DEATHS_NEAR, !living.vampires().notes(player, site).isEmpty());
			add(all, Milestone.SHORTAGE_NEAR, Stream.of(Ware.values()).anyMatch(ware -> living.scarcity().isShort(site, ware)));
			int civ = here.site().ownerId() >= 0 ? here.site().ownerId() : here.site().civId();
			add(all, Milestone.IS_ACCUSED, civ >= 0 && !CivicModule.wantedFor(player, civ).isEmpty());
		});
	}

	/** The same for what history remembers of them, which takes longer to look up. */
	public static Set<Milestone> remembered(ServerPlayer player) {
		Set<Milestone> all = EnumSet.noneOf(Milestone.class);
		StoryModule.livingOf(player.level()).ifPresent(living -> {
			Legend legend = Legend.of(living.story().history(), living.since(), Legends.nameOf(player));
			for (Feat feat : legend.feats()) {
				switch (feat.kind()) {
					case DRAGON, DEMON, BEAST -> all.add(Milestone.SLEW_BEAST);
					case VAMPIRE -> all.add(Milestone.UNMASKED_VAMPIRE);
					case VILLAIN -> all.add(Milestone.CAUGHT_VILLAIN);
					case SEAL -> all.add(Milestone.SEALED_UNDERWORLD);
					case CLEANSING -> all.add(Milestone.HEALED_LAND);
					case FOUNDING -> all.add(Milestone.FOUNDED_PLACE);
					default -> {
					}
				}
			}
			add(all, Milestone.HAS_BYNAME, !legend.byname().isEmpty());
		});
		return all;
	}
}
