package justfatlard.server_issues.gametest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import justfatlard.pandorical.gametest.ServerSmoke;
import justfatlard.server_issues.IssueLog;
import justfatlard.server_issues.mess.Cleanup;
import justfatlard.server_issues.mess.Scan;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** A mess reported where some of the land is still on its way does not make the server stop and make it, nor does cleaning beside such land or undoing a cleaning nobody is near. */
public final class ReportWaitsForNoLand implements FabricClientGameTest {
	private static final int UNMADE = 100_000;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!ServerSmoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			List<String> waited = world.getServer().computeOnServer(server -> {
				ServerLevel level = server.overworld();
				List<String> made = new ArrayList<>();

				BlockPos at = new BlockPos(UNMADE + 8, 80, 8);
				ask(level, at);
				Scan.around(level, at, "wood pillars", "");
				if (ready(level, at)) made.add("the land the player stands on");

				// A pillar on the edge of made land, beside land that is not, and out of the scan's box.
				// Its shape is given as known: placed plainly, it looks at the block beside it and makes that land.
				BlockPos edge = new BlockPos(2 * UNMADE + 15, 200, 8);
				BlockPos beyond = edge.east();
				ask(level, edge);
				level.getChunk(edge);
				for (int up = 0; up < 12; up++) level.setBlock(edge.above(up), Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				ask(level, beyond);
				if (!ready(level, edge)) throw new AssertionError("the pillar's own land is not made, so this shows nothing");
				Scan.around(level, edge.offset(-40, 0, 0), "wood pillars", "");
				if (ready(level, beyond)) made.add("the land beside a pillar further off");
				return made;
			});
			if (!waited.isEmpty()) throw new AssertionError("a mess report stopped the server to make " + waited);
			cleaningWaitsForNone(context, world);
		}
		context.waitTicks(10);
		System.out.println("[server-issues test] PASSED ReportWaitsForNoLand");
	}

	private static void cleaningWaitsForNone(ClientGameTestContext context, TestSingleplayerContext world) {
		BlockPos edge = new BlockPos(3 * UNMADE + 15, 200, 8), nobodyNear = new BlockPos(4 * UNMADE + 8, 200, 8), asked = new BlockPos(5 * UNMADE + 8, 200, 8);
		int number = world.getServer().computeOnServer(server -> {
			ServerPlayer player = world.getConnection().getServerPlayer();
			server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "mess crumbs everywhere");
			return IssueLog.all().getLast().number();
		});
		CompletableFuture<Cleanup.Undone> undoing = world.getServer().computeOnServer(server -> {
			ServerLevel level = server.overworld();
			level.getChunk(edge);
			level.setBlock(edge, Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			ask(level, edge.east());
			Cleanup.clear(level, List.of(edge), number, "the test", "at the edge");
			if (ready(level, edge.east())) throw new AssertionError("cleaning a block stopped the server to make the land beside it");

			ask(level, asked);
			String box = asked.getX() + " " + asked.getY() + " " + asked.getZ();
			server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "issues clean " + number + " " + box + " " + box + " minecraft:cobblestone");
			if (ready(level, asked)) throw new AssertionError("/issues clean stopped the server to make the land it was given");

			try {
				Files.createDirectories(Cleanup.FOLDER);
				Files.writeString(Cleanup.file(number), "{\"time\":\"then\",\"by\":\"the test\",\"why\":\"far off\",\"blocks\":[{\"x\":" + nobodyNear.getX()
					+ ",\"y\":200,\"z\":8,\"was\":\"minecraft:netherrack\"}]}\n");
			} catch (IOException unwritten) {
				throw new UncheckedIOException(unwritten);
			}
			CompletableFuture<Cleanup.Undone> undone = Cleanup.undo(level, number, "the test");
			if (ready(level, nobodyNear)) throw new AssertionError("undoing stopped the server to make land nobody is near");
			return undone;
		});
		world.getServer().waitFor(server -> undoing.isDone(), 1200);
		world.getServer().runOnServer(server -> {
			if (undoing.join().restored() != 1 || !server.overworld().getBlockState(nobodyNear).is(Blocks.NETHERRACK)) {
				throw new AssertionError("undoing where nobody is put back " + undoing.join());
			}
		});
	}

	private static void ask(ServerLevel level, BlockPos pos) {
		level.getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(pos), 0);
		level.getChunkSource().tick(() -> false, false);
		if (!level.isLoaded(pos)) throw new AssertionError("the land at " + pos + " was not asked for, so this shows nothing");
		if (ready(level, pos)) throw new AssertionError("the land at " + pos + " is made already, so this shows nothing");
	}

	private static boolean ready(ServerLevel level, BlockPos pos) {
		return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
	}
}
