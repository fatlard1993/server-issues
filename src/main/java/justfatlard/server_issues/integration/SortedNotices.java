package justfatlard.server_issues.integration;

import java.util.List;

import justfatlard.pandorical.api.NoticeApi;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.server_issues.Sorted;
import net.minecraft.server.level.ServerPlayer;

/**
 * A closed report as a notice in its sender's tray, for a player with Pandorical. Waits until it
 * is answered: one that leaves the tray any other way is offered again when they next join.
 *
 * <p>Only ever loaded behind {@code isModLoaded("pandorical")}, as {@link ReportMenu} is.
 */
public final class SortedNotices {
	private SortedNotices() {}

	private static final String KIND = "server-issues:sorted";
	private static final String WRONG = "wrong";

	public static void register() {
		PandoricalApi.notices().onChoice(KIND, (player, id, choice) ->
			Sorted.answered(player, Integer.parseInt(id), choice.equals(WRONG)));
	}

	/** @return false when this player's game has no notices to show */
	public static boolean offer(ServerPlayer player, int number, String said, String wrong) {
		if (!PandoricalApi.isAvailable(player)) return false;
		PandoricalApi.notices().offer(player, new NoticeApi.Notice(Integer.toString(number), KIND, "minecraft:writable_book", said,
			List.of(new NoticeApi.Choice("thanks", "minecraft:lime_dye", "Thanks"),
				new NoticeApi.Choice(WRONG, "minecraft:red_dye", wrong)), 0));
		return true;
	}

	public static void withdraw(ServerPlayer player, int number) {
		PandoricalApi.notices().withdraw(player, KIND, Integer.toString(number));
	}

	public static boolean held(ServerPlayer player) {
		return PandoricalApi.isHeld(player);
	}
}
