package justfatlard.server_issues.gametest;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.server_issues.IssueLog;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;

/**
 * A report sent without typing it as a command: {@code /bug} on its own opens a box to write it in,
 * and Send files it. The box is where a pad's on-screen keyboard types, and what a menu button opens.
 */
public final class ReportBox implements FabricClientGameTest {
	private static final String SAID = "the furnace by the spawn eats coal and smelts nothing";

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			context.waitTicks(10);

			// Sent as the client sends a command, so the box comes back to it to be drawn.
			context.runOnClient(client -> client.player.connection.sendCommand("bug"));
			context.waitTicks(10);
			String shown = context.computeOnClient(client -> client.gui.screen() == null ? "nothing"
				: client.gui.screen().getClass().getSimpleName());
			check(shown.contains("Dialog"), "/bug on its own opened " + shown + " rather than a box to write in");

			int before = server.computeOnServer(s -> IssueLog.all().size());
			context.runOnClient(client -> {
				EditBox box = widgets(client.gui.screen()).stream().filter(EditBox.class::isInstance)
					.map(EditBox.class::cast).findFirst()
					.orElseThrow(() -> new AssertionError("the report box has nowhere to type"));
				client.gui.screen().setFocused(box);
			});
			context.getInput().typeChars(SAID);
			context.waitTicks(2);
			clickLabelled(context, "Send");
			context.waitTicks(10);

			IssueLog.Report filed = server.computeOnServer(s -> {
				List<IssueLog.Report> all = IssueLog.all();
				return all.size() == before + 1 ? all.get(all.size() - 1) : null;
			});
			check(filed != null, "Send filed nothing");
			check(filed.kind().equals("bug") && filed.message().equals(SAID),
				"Send filed " + filed.kind() + " \"" + filed.message() + "\"");
			check(context.computeOnClient(client -> client.gui.screen() == null), "the box stayed open after Send");
		}
		context.waitTicks(10);
		System.out.println("[server-issues test] PASSED ReportBox");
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

	/** A click in the middle of the widget labelled this, as the mouse would make it. */
	private static void clickLabelled(ClientGameTestContext context, String label) {
		double[] at = context.computeOnClient(client -> {
			AbstractWidget widget = widgets(client.gui.screen()).stream()
				.filter(one -> one.getMessage().getString().equals(label)).findFirst()
				.orElseThrow(() -> new AssertionError("no widget labelled " + label));
			double scale = client.getWindow().getGuiScale();
			return new double[] {(widget.getX() + widget.getWidth() / 2.0) * scale,
				(widget.getY() + widget.getHeight() / 2.0) * scale};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTick();
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
