package justfatlard.server_issues.gametest;

import java.util.Map;

import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.client.actions.ActionMenus;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/**
 * With Pandorical on the server, the action menus carry a Report menu, and each of its buttons opens
 * the box for its own kind of report: nobody has to type a command to say something is wrong.
 * What Send does with the box is {@link ReportBox}'s.
 */
public final class ReportFromMenu implements FabricClientGameTest {
	private static final Map<String, String> TITLES = Map.of(
		"Bug", "Report a bug",
		"Idea", "Suggest an idea",
		"Mess", "Report a mess");

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			world.getServer().waitFor(s -> PandoricalApi.isAvailable(connection.getServerPlayer()));
			context.waitTicks(10);

			for (Map.Entry<String, String> button : TITLES.entrySet()) {
				context.runOnClient(client -> {
					ActionMenus.Menu menu = ActionMenus.menuById("server-issues:report");
					if (menu == null) throw new AssertionError("the Report menu did not arrive");
					ActionMenus.Entry entry = menu.buttons.stream().filter(one -> button.getKey().equals(one.label)).findFirst()
						.orElseThrow(() -> new AssertionError("the Report menu has no " + button.getKey() + " button: "
							+ menu.buttons.stream().map(one -> one.label).toList()));
					ActionMenus.run(entry);
				});
				context.waitTicks(10);
				String shown = context.computeOnClient(client -> client.gui.screen() == null ? "nothing"
					: client.gui.screen().getClass().getSimpleName() + " \"" + client.gui.screen().getTitle().getString() + "\"");
				check(shown.contains("Dialog") && shown.contains(button.getValue()),
					"the " + button.getKey() + " button opened " + shown + " rather than the box to write one in");
				context.runOnClient(client -> client.gui.setScreen(null));
				context.waitTicks(5);
			}
		}
		context.waitTicks(10);
		System.out.println("[server-issues test] PASSED ReportFromMenu");
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
