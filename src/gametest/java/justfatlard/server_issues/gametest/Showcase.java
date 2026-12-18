package justfatlard.server_issues.gametest;

import java.util.ArrayList;
import java.util.List;

import justfatlard.pandorical.gametest.Pictures;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * The picture for the readme and the mod page: the box {@code /bug} opens, a report half written
 * in it, over the world it is being sent from.
 */
public final class Showcase implements FabricClientGameTest {
	private static final long SEED = 20261218L;
	private static final String SAID = "the furnace by the spawn eats coal and smelts nothing";

	@Override
	public void runTest(ClientGameTestContext context) {
		// Only a picture comes of this, so without -Ppictures its world is not built at all.
		if (!Pictures.wanted()) return;
		try (TestSingleplayerContext world = Pictures.world(context, SEED)) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			Pictures.stage(context, server, Pictures.MORNING);
			Vec3 eye = server.computeOnServer(s -> {
				BlockPos spawn = connection.getServerPlayer().blockPosition();
				BlockPos at = Pictures.dryGround(s.overworld(), spawn.getX(), spawn.getZ(), 24);
				if (at == null) throw new AssertionError("no dry ground near spawn");
				return Vec3.atBottomCenterOf(at).add(0, 1, 0);
			});
			server.runCommand("tp @a %.2f %.2f %.2f 30 10".formatted(eye.x, eye.y, eye.z));
			Pictures.settle(context, connection);

			context.runOnClient(client -> client.player.connection.sendCommand("bug"));
			context.waitFor(client -> client.gui.screen() != null);
			context.waitTicks(10);
			context.runOnClient(client -> {
				EditBox box = widgets(client.gui.screen()).stream().filter(EditBox.class::isInstance)
					.map(EditBox.class::cast).findFirst()
					.orElseThrow(() -> new AssertionError("the report box has nowhere to type"));
				client.gui.screen().setFocused(box);
			});
			context.getInput().typeChars(SAID);
			context.waitTicks(10);
			Pictures.shootScreen(context, connection, "report");
		}
	}

	/** Every widget on the screen, however deep its layout holds it. */
	private static List<AbstractWidget> widgets(GuiEventListener parent) {
		List<AbstractWidget> out = new ArrayList<>();
		if (parent instanceof AbstractWidget widget) out.add(widget);
		if (parent instanceof ContainerEventHandler container) {
			for (GuiEventListener child : container.children()) out.addAll(widgets(child));
		}
		return out;
	}
}
