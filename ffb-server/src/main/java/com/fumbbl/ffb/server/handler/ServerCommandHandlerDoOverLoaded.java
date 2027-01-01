package com.fumbbl.ffb.server.handler;

import com.fumbbl.ffb.net.NetCommandId;
import com.fumbbl.ffb.net.ServerStatus;
import com.fumbbl.ffb.server.FantasyFootballServer;
import com.fumbbl.ffb.server.net.ReceivedCommand;
import com.fumbbl.ffb.server.net.commands.InternalServerCommandDoOverLoaded;
import com.fumbbl.ffb.server.util.DoOverService;
import org.eclipse.jetty.websocket.api.Session;

/**
 * Continues a Do Over request once the replayed game has been loaded from the backup service. Coaches might have left
 * in the meantime, so the request is checked again.
 */
public class ServerCommandHandlerDoOverLoaded extends ServerCommandHandler {

	protected ServerCommandHandlerDoOverLoaded(FantasyFootballServer server) {
		super(server);
	}

	@Override
	public NetCommandId getId() {
		return NetCommandId.INTERNAL_SERVER_DO_OVER_LOADED;
	}

	@Override
	public boolean handleCommand(ReceivedCommand receivedCommand) {
		InternalServerCommandDoOverLoaded command = (InternalServerCommandDoOverLoaded) receivedCommand.getCommand();
		Session session = receivedCommand.getSession();
		if (!getServer().getReplaySessionManager().hasControl(session)) {
			return true;
		}

		DoOverService service = new DoOverService(getServer());
		if (command.getReplayedGame() == null || !service.isValid(command.getRequest(), session)) {
			getServer().getCommunication().sendStatus(session, ServerStatus.DO_OVER_UNAVAILABLE, null);
		} else {
			service.convert(command.getRequest(), session, command.getReplayedGame());
		}
		return true;
	}
}
