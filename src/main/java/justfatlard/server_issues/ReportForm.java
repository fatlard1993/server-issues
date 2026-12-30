package justfatlard.server_issues;

import java.util.List;
import java.util.Optional;

import com.mojang.serialization.JavaOps;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.ConfirmationDialog;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.Input;
import net.minecraft.server.dialog.action.CommandTemplate;
import net.minecraft.server.dialog.action.ParsedTemplate;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.dialog.input.TextInput;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /bug}, {@code /idea} and {@code /mess} with nothing after them: a box to write the report
 * in, and a Send button that sends the command with it.
 *
 * <p>A report is free text, and a command is the only way it used to arrive, so a player with no
 * keyboard (a pad, a menu button) had no way to send one. The box is the game's own dialog, so any
 * client draws it, vanilla included, and a pad's on-screen keyboard types into it like any other
 * text box. Send runs the typed command rather than answering the server some other way, so the
 * report goes through everything a typed one does: the cooldown, the routing, the mess scan.
 */
public final class ReportForm {
	private ReportForm() {}

	/** The input's key, and the template's variable. */
	private static final String TEXT = "text";
	private static final int WIDTH = 300;

	public static int open(CommandSourceStack source, String kind) {
		ServerPlayer player = source.getPlayer();
		if (player == null) {
			source.sendFailure(Component.literal("Say what it is about: /" + kind + " <" + ask(kind).toLowerCase() + ">"));
			return 0;
		}

		ParsedTemplate send = ParsedTemplate.CODEC.parse(JavaOps.INSTANCE, kind + " $(" + TEXT + ")").getOrThrow();
		// One line, as long as the report is kept: a line break would not survive the trip as a command.
		TextInput box = new TextInput(WIDTH, Component.literal(ask(kind)), true, "", Main.LONGEST, Optional.empty());
		CommonDialogData common = new CommonDialogData(
			Component.literal(title(kind)), Optional.empty(), true, false, DialogAction.CLOSE,
			List.of(new PlainMessage(Component.literal(hint(kind)), WIDTH)),
			List.of(new Input(TEXT, box)));
		player.openDialog(Holder.direct(new ConfirmationDialog(common,
			new ActionButton(new CommonButtonData(Component.literal("Send"), 150), Optional.of(new CommandTemplate(send))),
			new ActionButton(new CommonButtonData(Component.literal("Cancel"), 150), Optional.empty()))));
		return 1;
	}

	private static String title(String kind) {
		return switch (kind) {
			case Routing.IDEA -> "Suggest an idea";
			case Routing.MESS -> "Report a mess";
			default -> "Report a bug";
		};
	}

	private static String ask(String kind) {
		return switch (kind) {
			case Routing.IDEA -> "What you would like";
			case Routing.MESS -> "What is wrong here";
			default -> "What happened";
		};
	}

	private static String hint(String kind) {
		return switch (kind) {
			case Routing.IDEA -> "A change or a new thing. The admins read every one.";
			case Routing.MESS -> "Grief or a mess, sent standing at it and looking at it: where you are and a picture of your view go with it.";
			default -> "Something is broken. Where you are and what you are looking at go with it.";
		};
	}
}
