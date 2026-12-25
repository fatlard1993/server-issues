package justfatlard.server_issues;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import com.mojang.brigadier.context.CommandContext;
import justfatlard.server_issues.maintain.Maintain;
import justfatlard.server_issues.mess.Messes;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.commands.CommandPermissionLevels;
/**
 * {@code /bug}, {@code /idea} and {@code /mess}: something went wrong, could be better, or was left a
 * mess, said where it happened and kept for the admins. {@code /issues} reads the latest open ones back, and
 * closes or reopens one, for ops.
 */
public class Main implements ModInitializer {
	public static final String MOD_ID = "server-issues";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	/** A report every few seconds at most, per player, so a held key does not fill the file. Ops are not held to it. */
	private static final long COOLDOWN_MILLIS = 5_000;
	/** Chat's own limit: nothing longer can be typed anyway. */
	static final int LONGEST = 256;
	/** How far a player's eyes reach for "what were you looking at". */
	private static final double LOOK_REACH = 8.0;
	private static final int SHOWN_BY_DEFAULT = 5;

	private static final Map<UUID, Long> lastSent = new ConcurrentHashMap<>();

	@Override
	public void onInitialize() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> register(dispatcher));
		Maintain.init();
		Sorted.init();
		// The reports as menu buttons, where there are menus. The mod needs nothing on the server
		// but itself, so the class that names Pandorical's types loads only when it is there.
		if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("pandorical")) {
			justfatlard.server_issues.integration.ReportMenu.register();
			justfatlard.server_issues.integration.SortedNotices.register();
		}
		// Crashes are looked for by DedicatedServer, on a dedicated server only.
		LOGGER.info("[{}] Reports go to {}", MOD_ID, IssueLog.FILE.toAbsolutePath());
	}

	private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		// Each with nothing after it opens a box to write the report in, for a player who cannot type
		// a command: a menu button, or a pad.
		dispatcher.register(Commands.literal(Routing.BUG)
			.executes(context -> ReportForm.open(context.getSource(), Routing.BUG))
			.then(Commands.argument("what happened", StringArgument.greedyString())
				.executes(context -> route(context, Routing.BUG, "what happened"))));
		dispatcher.register(Commands.literal(Routing.IDEA)
			.executes(context -> ReportForm.open(context.getSource(), Routing.IDEA))
			.then(Commands.argument("what you would like", StringArgument.greedyString())
				.executes(context -> route(context, Routing.IDEA, "what you would like"))));
		dispatcher.register(Commands.literal(Routing.MESS)
			.executes(context -> ReportForm.open(context.getSource(), Routing.MESS))
			.then(Commands.argument("what is wrong here", StringArgument.greedyString())
				.executes(context -> route(context, Routing.MESS, "what is wrong here"))));
		Sorted.register(dispatcher);
		dispatcher.register(Commands.literal("issues")
			.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
			.executes(context -> list(context.getSource(), SHOWN_BY_DEFAULT))
			.then(Commands.argument("count", IntegerArgument.integer(1, 50))
				.executes(context -> list(context.getSource(), IntegerArgument.getInteger(context, "count"))))
			.then(Commands.literal("close")
				.then(Commands.argument("number", IntegerArgument.integer(1))
					.executes(context -> close(context, ""))
					.then(Commands.argument("why", StringArgument.greedyString())
						.executes(context -> close(context, StringArgument.getString(context, "why").trim())))))
			.then(Commands.literal("reopen")
				.then(Commands.argument("number", IntegerArgument.integer(1))
					.executes(Main::reopen)))
			.then(Messes.clean())
			.then(Messes.undo()));
	}

	/**
	 * Files the report as the kind it reads as, which is usually the command it was sent with. A mess
	 * the server cannot take (mess reports off, or nobody standing at it) goes in as a bug, which is
	 * what the player would otherwise have been told to send.
	 */
	private static int route(CommandContext<CommandSourceStack> context, String sent, String argument) {
		CommandSourceStack source = context.getSource();
		String message = message(context, argument);
		boolean messes = Messes.accepting(source);

		String kind = Routing.better(sent, message).filter(better -> messes || !better.equals(Routing.MESS)).orElse(sent);
		String note = null;
		if (kind.equals(Routing.MESS) && !messes) {
			kind = Routing.BUG;
			note = "This server does not take mess reports here, so it went in as a bug.";
		} else if (!kind.equals(sent)) {
			note = "That reads more like " + a(kind) + " than " + a(sent) + ", so it went in as one.";
		}
		String sentAs = kind.equals(sent) ? null : sent;

		if (kind.equals(Routing.MESS)) return Messes.submit(source, message, lookingAt(source.getPlayer()), sentAs, note);
		return submit(source, kind, message, sentAs, note);
	}

	private static String a(String kind) {
		return (kind.equals(Routing.IDEA) ? "an " : "a ") + kind;
	}

	private static int submit(CommandSourceStack source, String kind, String message, String sentAs, String note) {
		ServerPlayer player = source.getPlayer();
		long now = System.currentTimeMillis();
		if (player != null && !isOp(source)) {
			Long last = lastSent.get(player.getUUID());
			if (last != null && now - last < COOLDOWN_MILLIS) {
				source.sendFailure(Component.literal("Give it a few seconds before sending another."));
				return 0;
			}
		}

		BlockPos at = BlockPos.containing(source.getPosition());
		int number = IssueLog.add(kind,
			player != null ? player.getGameProfile().name() : source.getTextName(),
			player != null ? player.getUUID().toString() : "",
			source.getLevel().dimension().identifier().toString(),
			at.getX(), at.getY(), at.getZ(), lookingAt(player), message, sentAs);
		if (number < 0) {
			source.sendFailure(Component.literal("That did not save. Tell an admin another way, please."));
			return 0;
		}

		if (player != null) lastSent.put(player.getUUID(), now);
		LOGGER.info("[{}] #{} {}{} from {}: {}", MOD_ID, number, kind, sentAs == null ? "" : " (sent as " + sentAs + ")",
			source.getTextName(), message);
		String what = kind.equals(Routing.BUG) ? "Bug" : "Idea";
		source.sendSuccess(() -> Component.literal((note == null ? "" : note + " ") + "Thanks! " + what + " #" + number
			+ " saved for the admins.").withStyle(ChatFormatting.GREEN), false);
		return number;
	}

	/** An op, as {@code /issues} requires: sends reports with no cooldown. */
	public static boolean isOp(CommandSourceStack source) {
		return Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS).test(source);
	}

	private static String message(CommandContext<CommandSourceStack> context, String argument) {
		String message = StringArgument.getString(context, argument).trim();
		return message.length() > LONGEST ? message.substring(0, LONGEST) : message;
	}

	/** The block in front of the player, for a bug that is about one; empty when there is none. */
	private static String lookingAt(ServerPlayer player) {
		if (player == null) return "";
		HitResult hit = player.pick(LOOK_REACH, 0F, false);
		if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK) return "";
		return BuiltInRegistries.BLOCK.getKey(player.level().getBlockState(block.getBlockPos()).getBlock()).toString();
	}

	private static int list(CommandSourceStack source, int count) {
		IssueLog.Snapshot snapshot = IssueLog.read();
		List<IssueLog.Report> open = snapshot.open();
		if (snapshot.reports().isEmpty()) {
			source.sendSuccess(() -> Component.literal("No reports yet."), false);
			return 0;
		}
		if (open.isEmpty()) {
			source.sendSuccess(() -> Component.literal("Nothing open; all " + snapshot.reports().size() + " reports are closed."), false);
			return 0;
		}
		List<IssueLog.Report> latest = open.subList(Math.max(0, open.size() - count), open.size());
		source.sendSuccess(() -> Component.literal(open.size() + " open of " + snapshot.reports().size()
			+ " reports, latest " + latest.size() + ":"), false);
		for (IssueLog.Report report : latest) {
			source.sendSuccess(() -> Component.literal("#" + report.number() + " " + report.time().replace('T', ' ')
				+ " " + report.kind() + " from " + report.player() + ": " + report.message()), false);
		}
		return latest.size();
	}

	private static int close(CommandContext<CommandSourceStack> context, String why) {
		CommandSourceStack source = context.getSource();
		int number = IntegerArgument.getInteger(context, "number");
		if (why.length() > LONGEST) why = why.substring(0, LONGEST);
		ServerPlayer closer = source.getPlayer();
		IssueLog.Change change = IssueLog.close(number, source.getTextName(), closer == null ? "" : closer.getUUID().toString(), why);
		if (change == IssueLog.Change.DONE) {
			Sorted.closed(source.getServer(), number);
			LOGGER.info("[{}] #{} closed by {}{}", MOD_ID, number, source.getTextName(), why.isEmpty() ? "" : ": " + why);
		}
		return answer(source, number, change, "closed", "is already closed");
	}

	private static int reopen(CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		int number = IntegerArgument.getInteger(context, "number");
		IssueLog.Change change = IssueLog.reopen(number, source.getTextName());
		if (change == IssueLog.Change.DONE) {
			Sorted.reopened(source.getServer(), number);
			LOGGER.info("[{}] #{} reopened by {}", MOD_ID, number, source.getTextName());
		}
		return answer(source, number, change, "reopened", "is not closed");
	}

	private static int answer(CommandSourceStack source, int number, IssueLog.Change change, String done, String already) {
		switch (change) {
			case DONE -> {
				source.sendSuccess(() -> Component.literal("#" + number + " " + done + ".").withStyle(ChatFormatting.GREEN), true);
				return 1;
			}
			case NO_SUCH_REPORT -> source.sendFailure(Component.literal("There is no report #" + number + "."));
			case ALREADY -> source.sendFailure(Component.literal("#" + number + " " + already + "."));
			case NOT_SAVED -> source.sendFailure(Component.literal("That did not save; #" + number + " is unchanged."));
		}
		return 0;
	}
}
