package justfatlard.server_issues;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Which of {@code /bug}, {@code /idea} and {@code /mess} a report reads as, for when a player reached
 * for the wrong one.
 *
 * <p>A report moves only when nothing in it speaks for the command it was sent with and something
 * speaks for another: "i lost 5 of my 6 dogs when i teleported", sent as a mess, has no word of grief
 * or mess in it and two of something going wrong. A report with any word for its own kind stays,
 * however many it has for another, and so does one with words for nothing. Sending a mess report
 * cleans the world, so the bar is the same either way: the words have to be one-sided.
 */
public final class Routing {
	private Routing() {}

	public static final String BUG = "bug";
	public static final String IDEA = "idea";
	public static final String MESS = "mess";

	/** Each kind's words, matched whole after apostrophes are dropped ("doesn't" is "doesnt"). */
	private static final Map<String, Pattern> WORDS = Map.of(
		BUG, words(
			"bugs?", "bugged", "glitch\\w*", "crash\\w*", "broken", "error\\w*", "lag\\w*",
			"doesnt", "dont", "didnt", "wont", "cant", "cannot", "not working", "stopped working", "no longer",
			"lost", "disappear\\w*", "vanish\\w*", "stuck", "kicked", "invisible",
			"dupe\\w*", "duplicat\\w*", "fell through", "keeps?", "wrong", "when i", "every time", "after i"),
		IDEA, words(
			"idea", "suggest\\w*", "feature", "wish", "would be (?:cool|nice|fun|great|awesome)",
			"(?:could|can|would|will) (?:you|we|u) (?:add|make|have|get|put)", "please (?:add|make)",
			"add (?:a|an|some|more)", "should (?:be able|have|add|make)", "how about", "what if",
			"make it so", "itd be", "it would be", "id like", "i would like", "we need"),
		MESS, words(
			"grief\\w*", "greif\\w*", "mess", "messy", "trash\\w*", "litter\\w*", "spam\\w*",
			"pillars?", "towers?", "tnt", "blew up", "blown up", "explo\\w*", "craters?", "holes?",
			"burn\\w*", "fire", "flood\\w*", "lava", "destroy\\w*", "wreck\\w*", "vandal\\w*",
			"broke (?:my|our|the|his|her|their)", "someone (?:broke|took|stole|dug|put|placed|left)",
			"stole\\w*", "stolen", "floating", "random blocks", "clean\\w*",
			"netherrack", "cobble\\w*", "dirt"));

	private static final List<String> KINDS = List.of(BUG, IDEA, MESS);

	/** The kind this message reads as instead of {@code asked}, or empty to leave it where it was sent. */
	public static Optional<String> better(String asked, String message) {
		String text = message.toLowerCase(Locale.ROOT).replace("'", "").replace("’", "");
		if (count(asked, text) > 0) return Optional.empty();

		String best = null;
		int most = 0;
		boolean tied = false;
		for (String kind : KINDS) {
			if (kind.equals(asked)) continue;
			int n = count(kind, text);
			if (n > most) {
				best = kind;
				most = n;
				tied = false;
			} else if (n == most && n > 0) {
				tied = true;
			}
		}
		return tied ? Optional.empty() : Optional.ofNullable(best);
	}

	private static int count(String kind, String text) {
		return (int) WORDS.get(kind).matcher(text).results().count();
	}

	private static Pattern words(String... alternatives) {
		return Pattern.compile("\\b(?:" + String.join("|", alternatives) + ")\\b");
	}
}
