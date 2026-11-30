package justfatlard.server_issues.gametest;

import java.util.List;

import justfatlard.server_issues.IssueLog;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerPlayer;

/**
 * A report sent with the wrong command is filed as the kind it reads as, says where it came from,
 * and one sent with the right command stays put. Sent as the player, since a mess needs someone
 * standing at it.
 */
public final class ReportRouting implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();

			IssueLog.Report lostDogs = send(world, connection, "mess i lost 5 of my 6 dogs when i teleported..");
			check(lostDogs.kind().equals("bug"), "lost dogs sent as a mess were filed as " + lostDogs.kind());
			check("mess".equals(lostDogs.sentAs()), "the rerouted report does not say it was sent as a mess");

			// Past the five-second cooldown between reports.
			context.waitTicks(110);
			IssueLog.Report grief = send(world, connection, "bug someone griefed my house with tnt");
			check(grief.kind().equals("mess"), "grief sent as a bug was filed as " + grief.kind());

			context.waitTicks(110);
			IssueLog.Report bug = send(world, connection, "bug the furnace doesnt work");
			check(bug.kind().equals("bug") && bug.sentAs() == null, "a plain bug did not stay a bug");
		}
		context.waitTicks(10);
	}

	private static IssueLog.Report send(TestSingleplayerContext world, TestServerConnection connection, String command) {
		return world.getServer().computeOnServer(server -> {
			int before = IssueLog.all().size();
			ServerPlayer player = connection.getServerPlayer();
			server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), command);
			List<IssueLog.Report> after = IssueLog.all();
			check(after.size() == before + 1, "/" + command + " filed nothing");
			return after.get(after.size() - 1);
		});
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
