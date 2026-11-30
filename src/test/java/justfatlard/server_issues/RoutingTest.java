package justfatlard.server_issues;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class RoutingTest {

	private static void moves(String asked, String message, String to) {
		assertEquals(Optional.of(to), Routing.better(asked, message), "/" + asked + " " + message);
	}

	private static void stays(String asked, String message) {
		assertEquals(Optional.empty(), Routing.better(asked, message), "/" + asked + " " + message);
	}

	@Test
	void lostPetsSentAsAMessAreABug() {
		moves(Routing.MESS, "i lost 5 of my 6 dogs when i teleported..", Routing.BUG);
	}

	@Test
	void eachKindMovesToEachOther() {
		moves(Routing.MESS, "could you add a way to dye wolves", Routing.IDEA);
		moves(Routing.BUG, "someone griefed my house with tnt", Routing.MESS);
		moves(Routing.BUG, "it would be cool to have horse armor", Routing.IDEA);
		moves(Routing.IDEA, "the furnace doesn't work after i log out", Routing.BUG);
		moves(Routing.IDEA, "theres a netherrack pillar by spawn", Routing.MESS);
	}

	@Test
	void anyWordForItsOwnKindKeepsIt() {
		stays(Routing.MESS, "someone griefed it and i lost my chest");
		stays(Routing.BUG, "the bug made lava flood my base");
		stays(Routing.IDEA, "idea: the crash screen should say why");
	}

	@Test
	void wordsForNothingOrForTwoKindsEquallyStay() {
		stays(Routing.MESS, "over here");
		stays(Routing.MESS, "my farm is stuck and someone could you add a fix");
	}

	@Test
	void wordsAreWholeAndApostrophesDropped() {
		// "message" is not "mess", and "doesn't" is "doesnt".
		stays(Routing.IDEA, "a message board");
		moves(Routing.IDEA, "the map doesn’t load", Routing.BUG);
	}
}
