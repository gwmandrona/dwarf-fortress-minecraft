package io.github.gwmandrona.dfworlds.creature;

import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.keepRunning;
import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.prepare;
import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.reload;
import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.save;
import static io.github.gwmandrona.dfworlds.test.CreatureGameTest.survivor;

import io.github.gwmandrona.dfworlds.beast.Attack;
import io.github.gwmandrona.dfworlds.beast.Form;
import io.github.gwmandrona.dfworlds.beast.Forms;
import io.github.gwmandrona.dfworlds.beast.Stuff;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Checks the beasts that there is only one of each on a real server. */
public class BehemothGameTest {
	private static void platform(GameTestHelper helper, int y) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 8; z++) helper.setBlock(x, y, z, Blocks.STONE);
		}
	}

	private static Behemoth beast(GameTestHelper helper, int y, Predicate<Form> wanted, boolean still) {
		platform(helper, y);
		return BeastScenes.place(helper.getLevel(), helper.absolutePos(new BlockPos(3, y + 1, 4)), BeastScenes.some(1, wanted).getFirst(), still);
	}

	private static Villager victim(GameTestHelper helper, int x, int y) {
		Villager victim = helper.spawnWithNoFreeWill(EntityTypes.VILLAGER, x, y + 1, 4);
		victim.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
		victim.setHealth(1000);
		// Without a will of its own it would hang in the air after the first blow, above the poison on the ground.
		victim.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
		return victim;
	}

	/** What went on, for when it fails among all the other tests. */
	private static String scene(Behemoth beast, Villager victim) {
		return " Beast at " + beast.position() + " after " + beast.getTarget() + ", victim at " + victim.position() + " with " + victim.getHealth() + " health, rain "
			+ victim.level().getRainLevel(1) + ", running " + ((ServerLevel) victim.level()).isPositionEntityTicking(victim.blockPosition());
	}

	/** Whoever is left over from other tests. Beasts would go for the players among them instead of their victims. */
	private static void sendAway(GameTestHelper helper) {
		for (ServerPlayer player : List.copyOf(helper.getLevel().players())) {
			player.discard();
			helper.getLevel().getServer().getPlayerList().remove(player);
		}
		helper.getLevel().getEntitiesOfClass(Mob.class, new AABB(helper.absolutePos(new BlockPos(0, 0, 0))).inflate(128, 300, 128), mob -> true).forEach(Mob::discard);
	}

	/** Runs apart from the other tests, because these beasts go for everyone. */
	@GameTest(environment = "dfworlds-test:beast_tricks", maxTicks = 900)
	public void eachBeastDoesWhatPeopleSayOfIt(GameTestHelper helper) {
		sendAway(helper);
		prepare(helper);
		keepRunning(helper, 16);
		Map<Attack, Behemoth> beasts = new EnumMap<>(Attack.class);
		Map<Attack, Villager> victims = new EnumMap<>(Attack.class);
		int y = 40;
		for (Attack attack : Attack.values()) {
			boolean near = attack == Attack.NONE || attack == Attack.BITE || attack == Attack.STING || attack == Attack.BLOOD || attack == Attack.SECRETIONS;
			Behemoth beast = beast(helper, y, form -> form.attack() == attack && form.stuff() == Stuff.FLESH && !form.flies(), false);
			beast.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(near ? 0.1 : 0);
			beast.setHealth(beast.getMaxHealth() / 2);
			Villager victim = victim(helper, near ? 6 : 10, y);
			beast.setTarget(victim);
			beasts.put(attack, beast);
			victims.put(attack, victim);
			y += 14;
		}
		Set<Attack> seen = EnumSet.noneOf(Attack.class);
		helper.onEachTick(() -> beasts.forEach((attack, beast) -> {
			Villager victim = victims.get(attack);
			boolean hurt = victim.getHealth() < 1000;
			if (switch (attack) {
				case NONE -> hurt;
				case FIRE -> hurt && victim.isOnFire();
				case WEBS -> helper.getLevel().getBlockState(victim.blockPosition()).is(Blocks.COBWEB);
				case BLOOD -> hurt && beast.getHealth() > beast.getMaxHealth() / 2;
				case GAS, SECRETIONS -> !victim.getActiveEffects().isEmpty();
				default -> hurt && !victim.getActiveEffects().isEmpty();
			}) seen.add(attack);
		}));
		helper.succeedWhen(() -> {
			Set<Attack> missing = EnumSet.allOf(Attack.class);
			missing.removeAll(seen);
			helper.assertTrue(missing.isEmpty(), "Never seen: " + missing + missing.stream().map(a -> scene(beasts.get(a), victims.get(a))).toList());
			beasts.values().forEach(beast -> helper.assertTrue(beast.getActiveEffects().isEmpty(), "It poisoned itself: " + beast.form()));
		});
	}

	@GameTest(environment = "dfworlds-test:beast_wings", maxTicks = 600)
	public void wingsCarryABeastToThoseWhoClimb(GameTestHelper helper) {
		sendAway(helper);
		prepare(helper);
		keepRunning(helper, 16);
		Behemoth beast = beast(helper, 60, form -> form.flies() && form.attack() == Attack.BITE, false);
		for (int up = 1; up <= 7; up++) helper.setBlock(12, 60 + up, 4, Blocks.STONE);
		Villager climber = victim(helper, 12, 67);
		beast.setTarget(climber);
		double[] highest = {0};
		helper.onEachTick(() -> highest[0] = Math.max(highest[0], beast.getY() - helper.absolutePos(new BlockPos(0, 61, 0)).getY()));
		helper.succeedWhen(() -> helper.assertTrue(climber.getHealth() < 1000 && highest[0] > 3, "It never got there. It rose " + highest[0] + scene(beast, climber)));
	}

	private static float blow(GameTestHelper helper, Behemoth beast, ServerPlayer player, Item weapon) {
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(weapon));
		beast.setHealth(beast.getMaxHealth());
		// Otherwise a second blow in the same moment would not count.
		beast.damageCooldownTime = 0;
		beast.hurtServer(helper.getLevel(), player.damageSources().playerAttack(player), 10);
		return beast.getMaxHealth() - beast.getHealth();
	}

	@GameTest
	public void theRightWeaponMattersForEachMaterial(GameTestHelper helper) {
		prepare(helper);
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		Behemoth stone = beast(helper, 170, form -> form.stuff() == Stuff.STONE, true);
		helper.assertTrue(blow(helper, stone, player, Items.IRON_PICKAXE) > 3 * blow(helper, stone, player, Items.IRON_SWORD), "A sword is as good as a pickaxe against stone");
		helper.assertFalse(stone.hurtServer(helper.getLevel(), stone.damageSources().lava(), 10), "Lava hurt a stone");
		stone.discard();
		Behemoth metal = beast(helper, 170, form -> form.stuff() == Stuff.METAL, true);
		helper.assertTrue(blow(helper, metal, player, Items.MACE) > 2 * blow(helper, metal, player, Items.IRON_SWORD), "A sword is as good as a mace against metal");
		metal.discard();
		Behemoth steam = beast(helper, 170, form -> form.stuff() == Stuff.STEAM, true);
		helper.assertFalse(steam.canBeHitByProjectile(), "An arrow stuck in steam");
		steam.discard();
		Behemoth flame = beast(helper, 170, form -> form.stuff() == Stuff.FLAME, true);
		helper.assertTrue(flame.isSensitiveToWater() && flame.fireImmune(), "Fire that burns, or does not mind water");
		helper.assertFalse(flame.hurtServer(helper.getLevel(), flame.damageSources().drown(), 1), "Rain killed it");
		flame.discard();
		Behemoth ice = beast(helper, 170, form -> form.stuff() == Stuff.ICE, true);
		ice.hurtServer(helper.getLevel(), ice.damageSources().onFire(), 2);
		helper.assertTrue(ice.getMaxHealth() - ice.getHealth() > 4, "Fire does not melt ice");
		ice.discard();
		helper.succeed();
	}

	private static HistoricalFigure unique(ServerLevel level) {
		return ExportedWorld.of(level).world().figures().stream().filter(figure -> Forms.isUnique(figure.race())).findFirst().orElseThrow();
	}

	@GameTest
	public void aBeastIsTheSameAfterEveryLoad(GameTestHelper helper) {
		prepare(helper);
		platform(helper, 190);
		ServerLevel level = helper.getLevel();
		HistoricalFigure figure = unique(level);
		Form form = Forms.of(ExportedWorld.of(level).world(), figure).orElseThrow();
		Behemoth beast = (Behemoth) NamedCreatures.spawn(level, helper.absolutePos(new BlockPos(3, 191, 4)), figure);
		helper.assertTrue(form.equals(beast.form()) && beast.getMaxHealth() == (float) form.health(), "Another body than history says: " + beast.form());
		helper.assertTrue(Math.abs(beast.getBbHeight() - form.height() * form.size().scale()) < 0.01, "Its size is " + beast.getBbHeight());
		beast.setNoAi(true);
		beast.setHealth(50);
		ServerPlayer player = survivor(helper, 2.5, 2.5);
		beast.showTo(player);
		Behemoth again = (Behemoth) reload(level, beast, save(beast));
		helper.assertTrue(form.equals(again.form()) && again.getHealth() == 50, "It changed: " + again.form() + ", health " + again.getHealth());
		helper.assertTrue(save(again).toString().contains("Witnesses"), "It forgot who has seen it");
		again.discard();
		helper.succeed();
	}

	/** Until now they all had the body of a ravager. */
	@GameTest(maxTicks = 100)
	public void oldBeastsGetTheirOwnBody(GameTestHelper helper) {
		prepare(helper);
		platform(helper, 210);
		ServerLevel level = helper.getLevel();
		HistoricalFigure figure = unique(level);
		BlockPos pos = helper.absolutePos(new BlockPos(3, 211, 4));
		Mob old = EntityTypes.RAVAGER.create(level, null, pos, EntitySpawnReason.EVENT, false, false);
		old.setAttached(CreatureData.ROLE, Role.BEAST);
		Megabeasts.setRace(old, figure.race());
		old.addTag(NamedCreatures.FIGURE_TAG + figure.id());
		old.addTag("dfworlds.test");
		old.setNoAi(true);
		old.setPersistenceRequired();
		old.setHealth(old.getMaxHealth() / 2);
		level.addFreshEntity(old);
		helper.succeedWhen(() -> {
			List<Behemoth> now = level.getEntitiesOfClass(Behemoth.class, new AABB(pos).inflate(6), beast -> beast.entityTags().contains("dfworlds.test"));
			helper.assertTrue(now.size() == 1 && old.isRemoved(), "Still a ravager, or gone: " + now);
			Behemoth beast = now.getFirst();
			helper.assertTrue(NamedCreatures.figureId(beast) == figure.id() && beast.getHealth() <= beast.getMaxHealth() * 0.51, "It lost its name or its wounds: " + beast.getHealth());
			beast.discard();
		});
	}

	@GameTest(maxTicks = 100)
	public void aBeastLeavesSomethingToShowAround(GameTestHelper helper) {
		prepare(helper);
		Behemoth beast = beast(helper, 230, form -> form.stuff() == Stuff.COAL, true);
		BlockPos pos = beast.blockPosition();
		beast.kill(helper.getLevel());
		helper.succeedWhen(() -> {
			List<ItemStack> left = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(6)).stream().map(ItemEntity::getItem).toList();
			helper.assertTrue(left.stream().anyMatch(item -> item.is(Items.COAL) && item.getCount() > 1), "No coal: " + left);
			helper.assertTrue(left.stream().anyMatch(item -> item.has(DataComponents.CUSTOM_NAME) && item.has(DataComponents.LORE)), "No trophy: " + left);
		});
	}
}
