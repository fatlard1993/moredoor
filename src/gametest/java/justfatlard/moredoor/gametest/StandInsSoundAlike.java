package justfatlard.moredoor.gametest;

import java.util.ArrayList;
import java.util.List;

import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;

/**
 * Each block sounds the same to the player stepping on it as to everyone else.
 *
 * <p>The server plays the steps of other players and the placer's sound from the real block, while a
 * Pandorical client plays its own player's steps, hits and breaks from its stand-in, which copies
 * the base block named at registration. A base with another sound set splits the block in two:
 * every door stood in as an oak door, so a cherry or crimson door sounded like oak to the one using it and like its own wood to everyone else.
 */
public final class StandInsSoundAlike implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;

		List<String> wrong = new ArrayList<>();
		int checked = 0;
		for (var entry : PandoricalApi.contentRegistry().getBlocks().entrySet()) {
			if (!entry.getKey().startsWith("moredoor-justfatlard:")) continue;
			Block real = BuiltInRegistries.BLOCK.getValue(Identifier.parse(entry.getKey()));
			Block base = BuiltInRegistries.BLOCK.getValue(Identifier.parse(entry.getValue().registration().getBaseBlockId()));
			checked++;
			var heard = real.defaultBlockState().getSounds();
			var played = base.defaultBlockState().getSounds();
			if (!heard.equals(played)) wrong.add(entry.getKey() + " sounds " + heard + " but stands in as " + base + ", " + played);
		}
		if (checked == 0) throw new AssertionError("no moredoor-justfatlard block is registered with Pandorical, so nothing was checked");
		if (!wrong.isEmpty()) throw new AssertionError(wrong.size() + " stand-in(s) sound unlike their block: " + wrong);
	}
}
