package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.building.Look;
import io.github.gwmandrona.dfworlds.caravan.Commerce;
import io.github.gwmandrona.dfworlds.caravan.Wares;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.ship.Harbor;
import io.github.gwmandrona.dfworlds.ship.Harbors;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/** What ships need to know about the towns on the shore, as history has it now. */
public final class Ports {
	/** Those who rob ships: the people of a camp, or goblins from a pit. */
	public record Gang(int site, int entity, String race, String name, int x, int z) {}

	private final ServerLevel level;
	private final LivingWorld living;
	private final DfTerrain terrain;
	private final Harbors harbors;

	private Ports(ServerLevel level, LivingWorld living, DfTerrain terrain, Harbors harbors) {
		this.level = level;
		this.living = living;
		this.terrain = terrain;
		this.harbors = harbors;
	}

	/** Empty where there is no exported world. */
	public static Optional<Ports> of(ServerLevel level) {
		Harbors harbors = Harborside.harbors(level);
		return harbors == null ? Optional.empty() : StoryModule.livingOf(level).flatMap(living -> ExportTerrain.of(level).map(export -> new Ports(level, living, export.terrain(), harbors)));
	}

	public Harbors harbors() { return harbors; }

	public DfTerrain terrain() { return terrain; }

	/** Lowest and highest x and z of the world. */
	public int[] bounds() {
		WorldScale scale = terrain.scale();
		int x = scale.blockX(0), z = scale.blockZ(0), tile = scale.blocksPerTile();
		return new int[] {x, z, x + living.story().world().width() * tile, z + living.story().world().height() * tile};
	}

	private Commerce commerce() { return living.caravans().commerce(); }

	/** True if people live there who trade by sea. */
	public boolean isOpen(int site) { return commerce().holderOf(site).isPresent(); }

	public boolean mayTrade(int from, int to) { return commerce().mayTrade(from, to); }

	/** The civilization that holds this place, or -1. */
	public int civOf(int site) { return commerce().holderOf(site).map(Entity::id).orElse(-1); }

	public String peopleOf(int site) { return living.caravans().peopleOf(site); }

	public String nameOf(int site) { return living.caravans().nameOf(site); }

	public String civName(int civ) { return Names.title(living.story().history().entityName(civ)); }

	public Look lookOf(int site) { return TownPlan.lookOf(living.story().history(), living.story().history().site(site).orElseThrow()); }

	/** What people there have to tell. */
	public String news(net.minecraft.server.level.ServerPlayer player, int site) { return new Conversation(level, living.story(), player).news(site); }

	/** Whoever could sail out from a shore near here, the nearest first. */
	public List<Gang> gangs(int x, int z, int reach) {
		List<Gang> gangs = new ArrayList<>();
		for (StoryLevel.PlacedSite place : living.story().places()) {
			Site site = place.site();
			if (place.distance(x, z) > reach || SiteFate.of(living.story().history(), site).kind() != SiteFate.Kind.STANDING) continue;
			boolean camp = Outlaws.isCamp(site);
			String race = Goods.peopleOf(living.story().history(), site).toUpperCase(java.util.Locale.ROOT);
			if (!camp && !(race.equals("GOBLIN") && Harbors.mayHave(site) && harbors.of(site.id()).isPresent()) || camp && !isByTheSea(place)) continue;
			int who = site.ownerId() >= 0 ? site.ownerId() : site.civId();
			gangs.add(new Gang(site.id(), who, race, Names.title(living.story().history().entityName(who)), place.centerX(), place.centerZ()));
		}
		gangs.sort(java.util.Comparator.comparingDouble(g -> Math.hypot(g.x() - x, g.z() - z)));
		return gangs;
	}

	private boolean isByTheSea(StoryLevel.PlacedSite place) {
		for (int turn = 0; turn < 16; turn++) {
			for (int away = 60; away <= 300; away += 60) {
				if (terrain.column(place.centerX() + (int) (away * Math.cos(turn * Math.PI / 8)), place.centerZ() + (int) (away * Math.sin(turn * Math.PI / 8))).feature()
					== io.github.gwmandrona.dfworlds.terrain.Column.Feature.OCEAN) return true;
			}
		}
		return false;
	}

	/** Blocks to the nearest place that somebody built. */
	public double farFromPeople(int x, int z) { return living.story().places().stream().mapToDouble(p -> p.distance(x, z)).min().orElse(Double.MAX_VALUE); }

	/** A ship that did not arrive. @param gang the site of whoever took her, or -1. @param robber a player, or "" */
	public void lost(int from, int to, Gang gang, String robber) {
		living.caravans().tellLater(() -> living.loseCaravan(from, to, gang == null ? "" : "bandits", gang == null ? -1 : gang.entity(), gang == null ? -1 : gang.site(), robber));
	}

	/** A player brought goods to a town, or somebody who did. */
	public void brought(int from, int to, boolean fought, String player) { living.caravans().tellLater(() -> living.guardCaravan(from, to, fought, player)); }

	public void arrived(int goal) { living.caravans().tellLater(() -> living.unload(goal)); }

	public static ItemStack stack(ServerLevel level, Wares.Lot lot) { return Train.stack(level, lot); }

	/** Sets prices by what is dear here. */
	public void price(net.minecraft.world.item.trading.MerchantOffers offers, int here, int home) { living.scarcity().price(offers, here, home); }
}
