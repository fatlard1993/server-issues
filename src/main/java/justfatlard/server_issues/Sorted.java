package justfatlard.server_issues;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Tells whoever sent a report that it was closed, and why: now if they are on, or when they next
 * join. They can answer that it is still wrong, which opens it again.
 *
 * <p>A notice counts as heard when it is answered, so one nobody looked at comes back at the next
 * login. A chat line has no such moment, and counts once it is sent.
 */
public final class Sorted {
	private Sorted() {}

	private static final String COMMAND = "myreport";
	/** Long enough after a join for the world to be drawn, and for the client to say it has Pandorical. */
	private static final int SETTLE_TICKS = 100;
	private static final int QUOTED = 60;

	/** Who has something to hear, and the first server tick to tell them at. Server thread only. */
	private static final Map<UUID, Integer> joined = new HashMap<>();

	public static void init() {
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
			joined.put(handler.player.getUUID(), server.getTickCount() + SETTLE_TICKS));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> joined.remove(handler.player.getUUID()));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (joined.isEmpty()) return;
			joined.entrySet().removeIf(one -> {
				if (server.getTickCount() < one.getValue()) return false;
				ServerPlayer player = server.getPlayerList().getPlayer(one.getKey());
				// Somebody who has not said the password may not be who sent the report.
				if (player != null && held(player)) return false;
				if (player != null) tell(player);
				return true;
			});
		});
	}

	/** The same two answers the notice has, for a line in chat; each only for a player's own report. */
	static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal(COMMAND)
			.then(Commands.argument("number", IntegerArgument.integer(1))
				.then(Commands.literal("thanks").executes(context -> answer(context, false)))
				.then(Commands.literal("wrong").executes(context -> answer(context, true)))));
	}

	static void closed(MinecraftServer server, int number) {
		IssueLog.Snapshot snapshot = IssueLog.read();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			// One still arriving hears of it with the rest, in a moment.
			if (joined.containsKey(player.getUUID())) continue;
			if (held(player)) {
				joined.put(player.getUUID(), server.getTickCount());
				continue;
			}
			snapshot.untold(player.getUUID().toString()).stream().filter(report -> report.number() == number)
				.forEach(report -> tell(player, report, snapshot.closed().get(number)));
		}
	}

	static void reopened(MinecraftServer server, int number) {
		if (!FabricLoader.getInstance().isModLoaded("pandorical")) return;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			justfatlard.server_issues.integration.SortedNotices.withdraw(player, number);
		}
	}

	/** Behind a gate another mod keeps, such as a password at the spawn. */
	private static boolean held(ServerPlayer player) {
		return FabricLoader.getInstance().isModLoaded("pandorical")
			&& justfatlard.server_issues.integration.SortedNotices.held(player);
	}

	private static void tell(ServerPlayer player) {
		IssueLog.Snapshot snapshot = IssueLog.read();
		List<IssueLog.Report> untold = snapshot.untold(player.getUUID().toString());
		for (IssueLog.Report report : untold) tell(player, report, snapshot.closed().get(report.number()));
	}

	private static void tell(ServerPlayer player, IssueLog.Report report, IssueLog.Closing closing) {
		String said = said(report, closing.why());
		if (FabricLoader.getInstance().isModLoaded("pandorical")
			&& justfatlard.server_issues.integration.SortedNotices.offer(player, report.number(), said, wrong(report.kind()))) return;

		player.sendSystemMessage(Component.literal(said + " ").withStyle(ChatFormatting.GREEN)
			.append(button("Thanks", report.number(), "thanks", ChatFormatting.WHITE))
			.append(" ")
			.append(button(wrong(report.kind()), report.number(), "wrong", ChatFormatting.YELLOW)));
		IssueLog.told(report.number());
	}

	private static MutableComponent button(String label, int number, String answer, ChatFormatting color) {
		String command = "/" + COMMAND + " " + number + " " + answer;
		return Component.literal("[" + label + "]").withStyle(style -> style.withColor(color)
			.withClickEvent(new ClickEvent.RunCommand(command))
			.withHoverEvent(new HoverEvent.ShowText(Component.literal(command))));
	}

	/** An idea is answered rather than fixed, and the answer may be no. */
	static String said(IssueLog.Report report, String why) {
		String message = report.message().length() > QUOTED ? report.message().substring(0, QUOTED).stripTrailing() + "..." : report.message();
		String what = switch (report.kind()) {
			case Routing.IDEA -> "Your idea \"" + message + "\" has an answer";
			case Routing.MESS -> "The mess you reported, \"" + message + "\", is dealt with";
			default -> "The bug you reported, \"" + message + "\", is sorted";
		};
		return why == null || why.isEmpty() ? what + "." : what + ": " + why;
	}

	private static String wrong(String kind) {
		return kind.equals(Routing.IDEA) ? "Not quite" : "Still wrong";
	}

	private static int answer(CommandContext<CommandSourceStack> context, boolean wrong) {
		ServerPlayer player = context.getSource().getPlayer();
		int number = IntegerArgument.getInteger(context, "number");
		if (player == null || !answered(player, number, wrong)) {
			context.getSource().sendFailure(Component.literal("You have no closed report #" + number + "."));
			return 0;
		}
		return 1;
	}

	/** @return false for a report that is not this player's, or not closed */
	public static boolean answered(ServerPlayer player, int number, boolean wrong) {
		IssueLog.Snapshot snapshot = IssueLog.read();
		boolean theirs = snapshot.reports().stream().anyMatch(report -> report.number() == number
			&& player.getUUID().toString().equals(report.uuid()));
		if (!theirs || !snapshot.closed().containsKey(number)) return false;

		if (!wrong) {
			if (!snapshot.told().contains(number)) IssueLog.told(number);
			player.sendSystemMessage(Component.literal("Thanks for reporting it.").withStyle(ChatFormatting.GREEN));
			return true;
		}
		String name = player.getGameProfile().name();
		if (IssueLog.reopen(number, name) != IssueLog.Change.DONE) {
			player.sendSystemMessage(Component.literal("That did not save. Tell an admin another way, please.").withStyle(ChatFormatting.RED));
			return true;
		}
		Main.LOGGER.info("[{}] #{} reopened by {}, who sent it", Main.MOD_ID, number, name);
		player.sendSystemMessage(Component.literal("#" + number + " is open again. If there is more to say, send another report.")
			.withStyle(ChatFormatting.GREEN));
		return true;
	}
}
