# Do Over: Continue a Game from a Replay Position

Status: **implemented**.
Scope: **BB2025** and **collaborative replays** only.

---

## 1. Goal

Coaches watch a replay together, stop at a position and play on from there:

* The feature is only available in **collaborative replays**. Solo replays have no server connection anymore and are not
  supported.
* Only the coach **controlling** the replay can start it (*Replay → Do Over*).
* They select **two of the connected coaches** (themselves included) to control the teams.
* All other connected coaches become **spectators**.
* The client mode of the two coaches is called **Do Over** (`ClientMode.DO_OVER`).
* The created game is **always a test game**: no FUMBBL game state, no result upload, deleted when closed.
* The replay session is **terminated** for everyone when the game starts.

### 1.1 Non-goals

* Solo replays, links, join tickets, additional start parameters or restarting the client.
* Seats that are filled later. Both coaches have to be connected when the game is created.
* Continuing at arbitrary commands, e.g. during an activation or a kick-off, see §3.
* Rulesets other than BB2025. The server rejects them and the menu entry is disabled.

---

## 2. Flow

| Step | Where |
|---|---|
| 1. Controlling coach clicks *Do Over*. The replay is paused and moves to the closest position the game can be continued from (§3). | `ReplayMenu`, `ClientReplayer.moveToDoOverPosition` |
| 2. Dialog to select the coaches. Original coaches are preselected if they are connected. | `DialogDoOver` |
| 3. `CLIENT_DO_OVER` with position and both coach names. | `ClientCommandDoOver` |
| 4. Server checks control, both coaches and that the server accepts new games. | `ServerCommandHandlerDoOver`, `DoOverService.isValid` |
| 5. Replayed game is taken from cache, database or backup service. The request is checked again if it had to be loaded from the backup service. | `ServerRequestLoadDoOver`, `ServerCommandHandlerDoOverLoaded` |
| 6. Game is created (§4). On failure the replay goes on and only the requesting coach is informed with `ServerStatus.DO_OVER_UNAVAILABLE`. | `DoOverGameFactory` |
| 7. Replay is terminated (§5), game is started. | `DoOverService.convert` |

Clients only send a position, never any game data, so states can not be forged.

---

## 3. Positions

The server only stores the steps for the latest state of a game, so a game can only be continued where the steps are
known: **right before a player is activated in a regular turn** (no acting player, no dialog, not waiting for the
opponent, game not finished). There the `Select` sequence is pushed, like after every activation.

`DoOverPositionService` (`ffb-common`) is used by client and server. The client moves the replay to the last such position
that is not after the current one, so everybody sees what the game continues from. If there is none, e.g. during
the first kick-off, a message is shown. The server only accepts exact positions.

A position counts the replayable commands that have been applied. Both sides use the same list, the command log of the
game.

---

## 4. Creating the game

`ReplayStateReconstructionService` (`ffb-common`) creates the state before the first command and applies the commands up to
the position. `ClientReplayer` uses it for the initial state as well, so client and server do not diverge.

`DoOverGameFactory` then

1. marks the game as test game, resets times, dialog and field markers and sets the selected coaches,
2. creates a new game state with its own id, the replayed game itself is not changed,
3. copies the commands up to the position to the log, so the new game can be replayed from its start,
4. restores server side state derivable from the model and the log: prayers, additional assists, zapped players,
   leaders, shadowing attempts of the current turn,
5. pushes `Select`, sets the game active and stores it.

Server side state that can neither be derived from the model nor from the log is not restored.

---

## 5. Terminating the replay

Server (`DoOverService.terminateReplay`), in this order:

1. All sessions are registered for the new game, so they always belong to something.
2. Their sketches are removed and they are removed from the `ReplaySessionManager`, including control, marking and
   authentication data.
3. The replay is removed from the `ReplayCache`. Its name can be used again.
4. Each client gets `SERVER_DO_OVER` with the new game id and its mode, followed by the usual commands of a starting game.

Client (`ClientCommandHandlerDoOver`), on the event dispatch thread:

* Stops the replay timer, forgets all replay commands and markings and clears the log.
* Removes sketches, overlays, cursor and the information about the controlling coach.
* Hides the replay control and switches the mode. The menu is rebuilt with the state of the new game.
* Blocks the old game and drops its markers until the new state arrives.

---

## 6. Modes

`ClientMode.DO_OVER` behaves like `PLAYER` on the client. `ClientMode.isPlaying()` is true for both and has to be used
instead of comparing with `PLAYER`. The window title shows "Do Over".

On the server the two coaches are registered as `PLAYER`, `DO_OVER` is only sent to clients to switch their mode.

---

## 7. Security

* Coach names in a replay are not verified unless the client has authenticated. Sessions with unverified names are marked
  with `SessionManager.PROPERTY_UNVERIFIED`, their user settings apply to the game but are **not stored**.
* Team setups are stored per team, and the selected coaches do not need to own the teams. Do Over games can therefore
  **neither read nor change stored team setups** (`GameState.isDoOver`, persisted with the game).
* Only automatic player markings are loaded. Manual ones are stored for the team.
* Test games never trigger FUMBBL requests for game state or results.

---

## 8. Protocol

| Command | Direction | Content |
|---|---|---|
| `CLIENT_DO_OVER` | C→S | position, home coach, away coach |
| `SERVER_DO_OVER` | S→C | game id, client mode (`DO_OVER` or `SPECTATOR`), not part of the game log |
| `SERVER_STATUS` with `DO_OVER_UNAVAILABLE` | S→C | the replay is not affected |
| `INTERNAL_SERVER_DO_OVER_LOADED` | internal | replayed game from the backup service |

---

## 9. Tests

* `DoOverPositionServiceTest`, `DoOverCommandJsonTest` (`ffb-common`)
* `ServerCommandHandlerDoOverTest`, `ServerCommandHandlerUserSettingsTest`, `ReplaySessionManagerTest` (`ffb-server`)
* `ClientCommandHandlerDoOverTest`, `ReplayLogicModuleTest`, `GameTitleTest` (`ffb-client-logic`)
* `DoOverTest` (`ffb-statetest`): plays a game, continues it from its log and terminates the replay

---

## 10. Possible extensions

* Positions at the start of a setup, by pushing the matching part of the kick-off sequence.
* Storing the server side state at the start of each turn to restore it completely.
* Other rulesets with their own classes.
