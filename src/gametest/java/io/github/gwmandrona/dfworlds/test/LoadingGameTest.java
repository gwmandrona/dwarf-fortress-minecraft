package io.github.gwmandrona.dfworlds.test;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/** Runs inside a real Minecraft server, so it also proves that the mod loads. */
public class LoadingGameTest {
	@GameTest
	public void worldIsLoaded(GameTestHelper helper) {
		DfWorld world = DfWorldsMod.world();
		helper.assertTrue(world.width() > 0 && !world.sites().isEmpty(), "The Dwarf Fortress world did not load");
		helper.succeed();
	}

	@GameTest
	public void commandRuns(GameTestHelper helper) {
		var server = helper.getLevel().getServer();
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "dfworld");
		helper.succeed();
	}
}
