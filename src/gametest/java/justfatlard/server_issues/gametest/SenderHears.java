package justfatlard.server_issues.gametest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

import com.mojang.blaze3d.platform.InputConstants;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.NavigableScreen;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.server_issues.IssueLog;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.server.level.ServerPlayer;

/**
 * Whoever sent a report hears that it was closed: at once if they are on, at their next join if
 * not, and again after that until they have answered. Still wrong opens it again. Nobody hears of
 * a report they closed themselves, of somebody else's, or of one closed before anybody was told.
 * Somebody held at a gate hears nothing until they are let in, whether it was closed before they
 * joined or while they stood there: they may not be who sent it.
 */
public final class SenderHears implements FabricClientGameTest {
	private static final int SETTLED = 160;
	/** A gate of the test's own, shut on everybody while this is set. */
	private static final AtomicBoolean gate = new AtomicBoolean();

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		PandoricalApi.heldWhile(player -> gate.get());
		int away;
		List<String> chat = new CopyOnWriteArrayList<>();
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> chat.add(message.getString()));
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			arrive(context, world);
			int before = waiting(world);

			int bug = report(world, "bug", "the furnace eats my iron");
			console(world, "issues close " + bug + " Furnaces give back what you put in them.");
			context.waitTicks(5);
			check(waiting(world) == before + 1, "closing a report put no notice in its sender's tray");
			check(untold(world).contains(bug), "a notice nobody has answered counts as heard");

			// A closing written before anybody was told says nothing of telling, and still reads as closed.
			int old = report(world, "bug", "the boat sank in september");
			world.getServer().runOnServer(server -> {
				try {
					Files.writeString(IssueLog.FILE, "{\"closes\":" + old + ",\"time\":\"2026-09-16T13:05:54-07:00\",\"by\":\"Rcon\",\"why\":\"Fixed.\"}\n",
						StandardOpenOption.APPEND);
				} catch (IOException e) {
					throw new AssertionError(e);
				}
			});
			check(!open(world, old), "a report closed before this version reads as open");
			check(!untold(world).contains(old), "a report closed before anybody was told is news now");

			// Nobody is told what they did themselves, nor what somebody else reported.
			int own = report(world, "bug", "the anvil is too loud");
			world.getServer().runOnServer(server -> {
				ServerPlayer player = world.getConnection().getServerPlayer();
				IssueLog.close(own, "me", player.getUUID().toString(), "done");
				int other = IssueLog.add("bug", "Somebody", new UUID(3, 4).toString(), "minecraft:overworld", 0, 0, 0, "", "not yours", null);
				server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "issues close " + other + " fixed");
				server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "myreport " + other + " wrong");
				check(IssueLog.read().closed().containsKey(other), "a player opened somebody else's report again");
			});
			check(waiting(world) == before + 1, "a notice came for a report they closed themselves, or somebody else's");
			check(!untold(world).contains(own), "a report its sender closed is waiting to be told to them");

			// Still wrong, pressed in the tray: open again, and closed again is news again.
			world.getServer().runOnServer(server -> PandoricalApi.notices().open(world.getConnection().getServerPlayer()));
			context.waitTicks(10);
			context.takeScreenshot("report-sorted");
			press(context, world, 1);
			context.waitTicks(10);
			check(open(world, bug), "Still wrong did not open the report again");
			console(world, "issues close " + bug + " Really fixed this time.");
			context.waitTicks(5);
			check(untold(world).contains(bug), "a report closed a second time is not news");
			world.getServer().runOnServer(server -> PandoricalApi.notices().open(world.getConnection().getServerPlayer()));
			context.waitTicks(10);
			press(context, world, 0);
			context.waitTicks(10);
			check(!untold(world).contains(bug) && !open(world, bug), "Thanks did not settle it");

			inChat(context, world, chat);

			gate.set(true);
			int atTheGate = report(world, "bug", "my chest is at the old house");
			int beforeGate = waiting(world);
			console(world, "issues close " + atTheGate + " It is where you left it.");
			context.waitTicks(10);
			check(waiting(world) == beforeGate, "somebody held at a gate was told about a report");
			gate.set(false);
			context.waitTicks(10);
			check(waiting(world) == beforeGate + 1, "let in, they were not told what was closed while they were held");
			world.getServer().runOnServer(server -> server.getCommands().performPrefixedCommand(
				world.getConnection().getServerPlayer().createCommandSourceStack(), "myreport " + atTheGate + " thanks"));

			away = report(world, "idea", "it would be cool to have otters");
		}
		context.waitTicks(20);
		// Closed while they are away.
		IssueLog.close(away, "console", "", "They swim in the rivers now.");

		for (String join : List.of("the next join", "the join after, unanswered")) {
			gate.set(true);
			try (TestSingleplayerContext world = context.worldBuilder().create()) {
				arrive(context, world);
				check(waiting(world) == 0, "at " + join + " somebody held at a gate was told about a report");
				gate.set(false);
				context.waitTicks(30);
				clearGreetings(world);
				check(untold(world).contains(away), "at " + join + " it already counted as heard");
				check(waiting(world) == 1, "at " + join + " the tray held " + waiting(world) + " notices, not the one saying it was closed");
			}
			context.waitTicks(20);
		}
		System.out.println("[server-issues test] PASSED SenderHears");
	}

	/** The answer by its place, on the last card in the tray, with a real click. */
	private static void press(ClientGameTestContext context, TestSingleplayerContext world, int answer) {
		String id = "b" + (waiting(world) - 1) + "_" + answer;
		double[] at = context.computeOnClient(client -> {
			if (!(client.gui.screen() instanceof NavigableScreen tray)) return null;
			for (NavigableScreen.NavRegion region : tray.navRegions()) {
				if (!region.id().equals(id)) continue;
				double scale = client.getWindow().getGuiScale();
				return new double[] {region.centerX() * scale, region.centerY() * scale};
			}
			return null;
		});
		check(at != null, "the tray has no button " + id);
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTick();
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(5);
		context.runOnClient(client -> client.gui.setScreen(null));
	}

	/** For a player without Pandorical: said once in chat, with the answers as commands. */
	private static void inChat(ClientGameTestContext context, TestSingleplayerContext world, List<String> chat) {
		int number = report(world, "mess", "a tower of dirt by my door");
		int before = waiting(world);
		world.getServer().runOnServer(server -> {
			UUID me = world.getConnection().getServerPlayer().getUUID();
			Object had = capabilities().remove(me);
			check(had != null, "this player never had Pandorical, so nothing here is tested");
			server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "issues close " + number + " Dug up and put away.");
			capabilities().put(me, had);
		});
		context.waitTicks(10);
		check(waiting(world) == before, "a player without Pandorical was sent a notice they can't see");
		check(chat.stream().anyMatch(line -> line.contains("a tower of dirt by my door") && line.contains("Dug up and put away.")
			&& line.contains("[Thanks]") && line.contains("[Still wrong]")), "chat did not say it was closed: " + chat);
		check(!untold(world).contains(number), "said in chat, and still waiting to be said");
		world.getServer().runOnServer(server -> server.getCommands().performPrefixedCommand(
			world.getConnection().getServerPlayer().createCommandSourceStack(), "myreport " + number + " wrong"));
		check(open(world, number), "the chat line's Still wrong did not open it again");
	}

	@SuppressWarnings("unchecked")
	private static Map<UUID, Object> capabilities() {
		try {
			var field = PandoricalApi.class.getDeclaredField("playerCapabilities");
			field.setAccessible(true);
			return (Map<UUID, Object>) field.get(null);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static void arrive(ClientGameTestContext context, TestSingleplayerContext world) {
		TestServerConnection connection = world.getConnection();
		connection.waitForChunksRender();
		world.getServer().waitFor(server -> PandoricalApi.isAvailable(connection.getServerPlayer()));
		context.waitTicks(SETTLED);
		clearGreetings(world);
	}

	/** Pandorical's own word on joining shares the tray, and waits at a gate too. */
	private static void clearGreetings(TestSingleplayerContext world) {
		world.getServer().runOnServer(server -> {
			ServerPlayer player = world.getConnection().getServerPlayer();
			PandoricalApi.notices().withdrawAll(player, justfatlard.pandorical.brief.Brief.KIND);
			PandoricalApi.notices().withdrawAll(player, justfatlard.pandorical.changelog.Changelog.KIND);
		});
	}

	private static int waiting(TestSingleplayerContext world) {
		return world.getServer().computeOnServer(server -> PandoricalApi.notices().waiting(world.getConnection().getServerPlayer()));
	}

	private static List<Integer> untold(TestSingleplayerContext world) {
		return world.getServer().computeOnServer(server -> IssueLog.read()
			.untold(world.getConnection().getServerPlayer().getUUID().toString()).stream().map(IssueLog.Report::number).toList());
	}

	private static boolean open(TestSingleplayerContext world, int number) {
		return world.getServer().computeOnServer(server -> IssueLog.read().open().stream().anyMatch(report -> report.number() == number));
	}

	/** Written down as the command does, without its wait between two from one player. */
	private static int report(TestSingleplayerContext world, String kind, String message) {
		return world.getServer().computeOnServer(server -> {
			ServerPlayer player = world.getConnection().getServerPlayer();
			return IssueLog.add(kind, player.getGameProfile().name(), player.getUUID().toString(), "minecraft:overworld", 0, 64, 0, "", message, null);
		});
	}

	private static void console(TestSingleplayerContext world, String command) {
		world.getServer().runOnServer(server ->
			server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command));
	}

	private static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
