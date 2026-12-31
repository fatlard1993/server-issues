package justfatlard.server_issues.mess;

import java.util.Set;
import java.util.HashSet;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Many short posts past the box, each looked round for a builder: what a kind of block is gets worked out
 * once for the whole search. Counted and not timed, since a clock says as much about the machine.
 */
public final class ManyPosts implements FabricClientGameTest {
	private static final int POSTS = 40;
	private static final int TALL = 6;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			String wrong = world.getServer().computeOnServer(server -> {
				ServerLevel level = server.overworld();
				BlockPos spawn = level.getRespawnData().pos();
				BlockPos at = new BlockPos(spawn.getX(), 200, spawn.getZ());
				for (int post = 0; post < POSTS; post++) stand(level, at.offset(20 + post % 8 * 3, 0, post / 8 * 3), 3);
				BlockPos tower = at.offset(-24, 0, 0);
				stand(level, tower, TALL);

				Set<BlockState> kinds = new HashSet<>();
				int[] workedOut = new int[1];
				Scan.Further found = FarPillars.around(level, at, block -> new Scan.Count(Scan.id(block), 0, 0, false, false),
					(there, state, count) -> {
						workedOut[0]++;
						kinds.add(state);
						return Scan.trait(level, there, state, count);
					}, at, new Grid(1, 1, 1, new int[] {Grid.UNKNOWN}, new Trait[0], (x, y, z) -> null));
				if (found.mess().stream().noneMatch(pillar -> pillar.at().contains(tower) && pillar.at().size() == TALL))
					return "the tower among the posts was not found: " + found;
				if (!kinds.contains(Blocks.COBBLESTONE.defaultBlockState())) return "the search never looked at a post";
				if (workedOut[0] != kinds.size()) return "worked out " + workedOut[0] + " times what " + kinds.size() + " kinds of block are";
				return "";
			});
			if (!wrong.isEmpty()) throw new AssertionError(wrong);
		}
		System.out.println("[server-issues test] PASSED ManyPosts");
	}

	private static void stand(ServerLevel level, BlockPos foot, int tall) {
		for (int up = 0; up < tall; up++) level.setBlock(foot.above(up), Blocks.COBBLESTONE.defaultBlockState(), Block.UPDATE_ALL);
	}
}
