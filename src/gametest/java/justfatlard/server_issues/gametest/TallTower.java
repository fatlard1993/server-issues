package justfatlard.server_issues.gametest;

import java.util.ArrayList;
import java.util.List;

import justfatlard.pandorical.gametest.ServerSmoke;
import justfatlard.server_issues.mess.Cleanup;
import justfatlard.server_issues.mess.Findings;
import justfatlard.server_issues.mess.Scan;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * A tower far taller than the scan, reported from halfway up it, goes from its foot to its top and comes
 * back whole when undone; one with a torch on its top, out of the scan's sight, is left standing.
 */
public final class TallTower implements FabricClientGameTest {
	private static final int TALL = 90;
	private static final int REPORT = 990001;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!ServerSmoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			context.waitTicks(20);
			String wrong = world.getServer().computeOnServer(server -> {
				ServerLevel level = server.overworld();
				BlockPos spawn = level.getRespawnData().pos();
				// Clear of the ground and anything growing on it, whatever world this is
				BlockPos foot = new BlockPos(spawn.getX() + 4, 170, spawn.getZ());
				BlockPos meant = foot.offset(-8, 0, 0);
				for (int up = 0; up < TALL; up++) {
					level.setBlock(foot.above(up), Blocks.NETHERRACK.defaultBlockState(), Block.UPDATE_ALL);
					level.setBlock(meant.above(up), Blocks.NETHERRACK.defaultBlockState(), Block.UPDATE_ALL);
				}
				level.setBlock(meant.above(TALL), Blocks.TORCH.defaultBlockState(), Block.UPDATE_ALL);

				Scan.Result scan = Scan.around(level, foot.above(TALL / 2).west(2), "netherrack tower", "");
				List<BlockPos> cleaning = new ArrayList<>();
				for (Findings.Group group : scan.findings().cleaned()) for (int cell : group.cells()) cleaning.add(scan.at(cell));
				int cleaned = Cleanup.clear(level, cleaning, REPORT, "the test", "a tall tower");
				if (cleaned != TALL) return "cleaned " + cleaned + " of a tower of " + TALL;
				if (standing(level, foot) != 0) return standing(level, foot) + " blocks of the tower were left standing";
				if (standing(level, meant) != TALL) return "a tower with a torch on top lost " + (TALL - standing(level, meant)) + " blocks";
				Cleanup.Undone undone = Cleanup.undo(level, REPORT, "the test").getNow(new Cleanup.Undone(0, 0));
				if (undone == null || undone.restored() != TALL || standing(level, foot) != TALL) return "undo put back " + undone;
				return "";
			});
			if (!wrong.isEmpty()) throw new AssertionError(wrong);
		}
		context.waitTicks(10);
		System.out.println("[server-issues test] PASSED TallTower");
	}

	private static int standing(ServerLevel level, BlockPos foot) {
		int count = 0;
		for (int up = 0; up < TALL; up++) if (level.getBlockState(foot.above(up)).is(Blocks.NETHERRACK)) count++;
		return count;
	}
}
