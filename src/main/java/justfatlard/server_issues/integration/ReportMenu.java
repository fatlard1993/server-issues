package justfatlard.server_issues.integration;

import java.util.List;

import justfatlard.pandorical.api.ActionMenuApi;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.server_issues.Routing;

/**
 * The three reports as a menu, for servers with Pandorical: each button opens the box to write one
 * in, so nobody has to type a command to say something is wrong.
 *
 * <p>Only ever loaded behind {@code isModLoaded("pandorical")}: the mod runs without it, and this
 * class names its types.
 */
public final class ReportMenu {
	private ReportMenu() {}

	public static void register() {
		PandoricalApi.actionMenus().suggestMenu("server-issues:report", "Report", List.of(
			ActionMenuApi.Button.runs("minecraft:spider_eye", "Bug", Routing.BUG),
			ActionMenuApi.Button.runs("minecraft:writable_book", "Idea", Routing.IDEA),
			ActionMenuApi.Button.runs("minecraft:brush", "Mess", Routing.MESS)));
	}
}
