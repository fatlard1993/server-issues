package justfatlard.server_issues.gametest;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javax.imageio.ImageIO;

import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.server_issues.IssueLog;
import justfatlard.server_issues.mess.Cleanup;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * "multiple wood pillars", typed in chat: the plank pillar close by and the one far past the scan's box both
 * go, a far post under a roof stays, and the picture kept with the report still has the near pillar in it.
 */
public final class PillarsPictured implements FabricClientGameTest {
	private static final int TALL = 9;
	private static final int HEIGHT = 170;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			world.getServer().waitFor(s -> PandoricalApi.isAvailable(connection.getServerPlayer()));
			BlockPos feet = world.getServer().computeOnServer(server -> {
				ServerLevel level = server.overworld();
				BlockPos spawn = level.getRespawnData().pos();
				BlockPos at = new BlockPos(spawn.getX(), HEIGHT, spawn.getZ());
				for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) set(level, at.offset(x, -1, z), Blocks.STONE.defaultBlockState());
				for (BlockPos foot : List.of(near(at), far(at), post(at)))
					for (int up = 0; up < TALL; up++) set(level, foot.above(up), Blocks.OAK_PLANKS.defaultBlockState());
				for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
					set(level, post(at).offset(x, TALL, z), Blocks.STONE.defaultBlockState());
				ServerPlayer player = connection.getServerPlayer();
				// A test before this one may have sent a mess within the minute, and ops need not wait
				server.getPlayerList().op(new NameAndId(player.getGameProfile()));
				// Looking south, at the near pillar
				player.connection.teleport(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0F, 0F);
				return at;
			});
			context.waitTicks(40);
			context.runOnClient(client -> client.player.connection.sendCommand("mess multiple wood pillars"));
			world.getServer().waitFor(server -> standing(server.overworld(), near(feet)) == 0);
			context.waitTicks(5);

			String wrong = world.getServer().computeOnServer(server -> {
				ServerLevel level = server.overworld();
				if (standing(level, far(feet)) != 0) return standing(level, far(feet)) + " blocks of the far pillar were left";
				if (standing(level, post(feet)) != TALL) return "the post under a roof lost " + (TALL - standing(level, post(feet)));
				int number = IssueLog.all().getLast().number();
				Path picture = Cleanup.FOLDER.resolve(number + ".png");
				if (!Files.exists(picture)) return "no picture was kept";
				try {
					BufferedImage image = ImageIO.read(picture.toFile());
					int middle = image.getRGB(image.getWidth() / 2, image.getHeight() / 2);
					int red = middle >> 16 & 255, blue = middle & 255;
					if (red <= blue + 20) return "the middle of the picture is #" + Integer.toHexString(middle) + ", not planks";
					String account = Files.readString(Cleanup.FOLDER.resolve(number + ".md"));
					if (!account.contains(picture.getFileName().toString())) return "the account does not name the picture";
					if (!account.contains("holding something up, left where it is")) return "the account does not tell of the far post";
				} catch (IOException e) {
					return "the picture or the account does not read: " + e;
				}
				return "";
			});
			if (!wrong.isEmpty()) throw new AssertionError(wrong);
		}
		context.waitTicks(10);
		System.out.println("[server-issues test] PASSED PillarsPictured");
	}

	private static BlockPos near(BlockPos at) {
		return at.offset(0, -2, 5);
	}

	private static BlockPos far(BlockPos at) {
		return at.offset(38, 0, 4);
	}

	private static BlockPos post(BlockPos at) {
		return at.offset(-38, 0, 4);
	}

	private static void set(ServerLevel level, BlockPos at, BlockState state) {
		level.setBlock(at, state, Block.UPDATE_ALL);
	}

	private static int standing(ServerLevel level, BlockPos foot) {
		int count = 0;
		for (int up = 0; up < TALL; up++) if (level.getBlockState(foot.above(up)).is(Blocks.OAK_PLANKS)) count++;
		return count;
	}
}
