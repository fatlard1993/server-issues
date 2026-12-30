package justfatlard.server_issues.integration;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import justfatlard.pandorical.api.Capture;
import justfatlard.pandorical.api.CaptureApi;
import justfatlard.pandorical.api.PandoricalApi;
import net.minecraft.server.level.ServerPlayer;

/**
 * What a reporter sees, as a PNG their own game takes: the world alone, with no chat or HUD in it.
 *
 * <p>Only ever loaded behind {@code isModLoaded("pandorical")}, like {@link ReportMenu}.
 */
public final class ReporterView {
	private ReporterView() {}

	/** Completes on the server thread, within ten seconds and at once for a client that takes none; empty without a picture. */
	public static CompletableFuture<Optional<byte[]>> take(ServerPlayer player) {
		return PandoricalApi.capture().request(player, CaptureApi.MOST_SIDE).thenApply(taken -> taken.map(Capture::png));
	}
}
