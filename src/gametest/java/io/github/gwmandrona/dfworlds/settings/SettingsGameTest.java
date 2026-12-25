package io.github.gwmandrona.dfworlds.settings;

import io.github.gwmandrona.dfworlds.story.HistoryRules;
import io.netty.buffer.Unpooled;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.level.gamerules.GameRules;

/** Changes settings the way the page does. The rules belong to the whole server, so no other test runs beside these. */
public class SettingsGameTest {
	@GameTest
	public void settingsSurviveSending(GameTestHelper helper) {
		FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
		SettingsPayloads.Change change = new SettingsPayloads.Change(SettingsPayloads.ALL_DANGERS, 3);
		SettingsPayloads.Change.CODEC.encode(buffer, change);
		helper.assertValueEqual(change, SettingsPayloads.Change.CODEC.decode(buffer), "change");
		SettingsPayloads.Show show = new SettingsPayloads.Show(new SettingsView(true, List.of(2, 0, 1), 45));
		SettingsPayloads.Show.CODEC.encode(buffer, show);
		helper.assertValueEqual(show, SettingsPayloads.Show.CODEC.decode(buffer), "page");
		helper.assertValueEqual(0, buffer.readableBytes(), "bytes left over");
		helper.succeed();
	}

	@GameTest
	public void aNewWorldIsAsUsual(GameTestHelper helper) {
		GameRules fresh = new GameRules(helper.getLevel().enabledFeatures());
		for (Setting setting : Setting.values()) {
			helper.assertValueEqual(setting.usual(), WorldSettings.get(fresh, setting), setting.name());
		}
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:settings")
	public void everyChoiceIsKeptButOnlyFromThoseWhoMayChoose(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		GameRules rules = helper.getLevel().getGameRules();
		Map<Setting, Integer> before = new EnumMap<>(Setting.class);
		for (Setting setting : Setting.values()) before.put(setting, WorldSettings.get(rules, setting));
		ServerPlayer player = helper.makeMockServerPlayerInLevel();
		try {
			server.getPlayerList().deop(player.nameAndId());
			int raids = Setting.RAIDS.ordinal();
			WorldSettings.change(player, raids, 0);
			helper.assertFalse(WorldSettings.view(player).mayChange(), "A guest may change the world");
			helper.assertValueEqual(2, WorldSettings.view(player).chosen(Setting.RAIDS), "raids after a guest tried");

			// On a test server, operators have no rights of their own.
			server.getPlayerList().op(player.nameAndId(), Optional.of(LevelBasedPermissionSet.GAMEMASTER), Optional.empty());
			helper.assertTrue(WorldSettings.view(player).mayChange(), "An operator may not change the world");
			for (Setting setting : Setting.values()) {
				for (int choice = 0; choice < setting.choices().size(); choice++) {
					WorldSettings.change(player, setting.ordinal(), choice);
					helper.assertValueEqual(choice, WorldSettings.view(player).chosen(setting), setting.name());
				}
			}
			WorldSettings.change(player, SettingsPayloads.ALL_DANGERS, 1);
			helper.assertValueEqual(1, WorldSettings.view(player).allDangers(), "all dangers");
			WorldSettings.change(player, raids, 0);
			helper.assertValueEqual(Setting.MIXED, WorldSettings.view(player).allDangers(), "all dangers but one");
			for (int[] wrong : new int[][] {{raids, 4}, {raids, -1}, {99, 0}, {-2, 0}, {Setting.CARAVANS.ordinal(), 2}}) {
				WorldSettings.change(player, wrong[0], wrong[1]);
			}
			helper.assertValueEqual(0, WorldSettings.view(player).chosen(Setting.RAIDS), "raids after nonsense");

			// The command and the page change the same thing.
			server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "gamerule dfworlds:raids true");
			server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "gamerule dfworlds:raid_strength high");
			server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "gamerule dfworlds:season_minutes 45");
			SettingsView view = WorldSettings.view(player);
			helper.assertValueEqual("High", view.label(Setting.RAIDS), "raids after the command");
			helper.assertValueEqual("45 min", view.label(Setting.SEASON), "season after the command");
			helper.assertValueEqual(45, rules.get(HistoryRules.SEASON_MINUTES), "season rule");
		} finally {
			before.forEach((setting, choice) -> {
				// Turning a danger off keeps its strength, which would then be wrong for later tests.
				if (setting.hasStrength()) WorldSettings.set(rules, setting, setting.usual(), server);
				WorldSettings.set(rules, setting, choice, server);
			});
			server.getPlayerList().deop(player.nameAndId());
			server.getPlayerList().remove(player);
		}
		helper.assertValueEqual(Strength.USUAL, rules.get(WorldSettings.VILLAIN_STRENGTH), "villains after this test");
		helper.succeed();
	}
}
