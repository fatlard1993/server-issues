package justfatlard.server_issues.mess;

/** Whether words typed in a hurry name a thing. */
final class Misspelt {
	private Misspelt() {}

	/** Shorter words are a letter away from too many others. */
	private static final int SHORTEST = 6;

	/** A single long word, right or one letter wrong, missing or extra. */
	static boolean says(String words, String word) {
		if (word.length() < SHORTEST || word.indexOf(' ') >= 0) return false;
		for (String said : words.split("[^a-z]+")) if (oneLetterOut(said, word)) return true;
		return false;
	}

	static boolean oneLetterOut(String said, String word) {
		if (Math.abs(said.length() - word.length()) > 1) return false;
		int same = 0, shorter = Math.min(said.length(), word.length());
		while (same < shorter && said.charAt(same) == word.charAt(same)) same++;
		int saidFrom = same + (said.length() >= word.length() ? 1 : 0), wordFrom = same + (word.length() >= said.length() ? 1 : 0);
		return said.equals(word) || said.substring(saidFrom).equals(word.substring(wordFrom));
	}
}
