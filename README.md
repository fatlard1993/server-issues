# Server Issues

<a href="https://fatlard1993.github.io/ender-index/mod/github/fatlard1993/server-issues"><img src="https://fatlard1993.github.io/ender-index/badge.svg" alt="Get it on ender index"></a>

Players tell the admins what went wrong, or what could be better, from inside the game.

![The Report a bug box over a blurred hillside, its What happened field filled in with "the furnace by the spawn eats coal and smelts nothing", above Send and Cancel buttons](screenshots/report.jpg)

- `/bug <what happened>`: something is broken.
- `/idea <what you would like>`: a change or a new thing.
- `/mess <what is wrong here>`: grief or a mess, reported standing at it; the mod cleans what it can tell is mess on its own (see [Messes](docs/messes.md)).

Any of the three with nothing after it opens a box to write the report in, with a Send button, so a report never needs typing out as a command: a controller's on-screen keyboard types into the box. On a server with [Pandorical](https://github.com/fatlard1993/pandorical), the action menus (J, or up on a controller's d-pad) have a **Report** menu whose **Bug**, **Idea** and **Mess** buttons open the same box.

A report sent with the wrong one of the three is filed as the one it reads as, and the player is told so: `/mess i lost my dogs when i teleported` goes in as a bug, `/bug someone griefed my house` as a mess (scanned and cleaned like any other). It moves only when nothing in it speaks for the command it was sent with and its words point one way; anything less clear stays where it was sent.

Each report is saved with the time it was sent, who sent it, where they were standing and the block they were looking at.

**When a report is closed, its sender is told**, with whatever reason was given: straight away if they are on, or the next time they join. On a server with Pandorical it waits in their notices (N) with two buttons, **Thanks** and **Still wrong**; anyone else gets a line in chat with the same two to click. Still wrong opens the report again.

A player can send one every few seconds at most (an op, any number), and a report is as long as a chat message can be.

## Learn more

- [Messes](docs/messes.md): what `/mess` looks for and cleans, what it leaves, and for server owners the account each report gets, cleaning by hand, undoing, and the `onMess` setting.
- [Maintainers](docs/maintainers.md): working through reports with Claude from inside the game, through paude, and how to set it up safely.
- [Crashes](docs/crashes.md): a crash saved as a bug report, and the `onCrash` setting that can send it to a Claude session.

## For server owners

Server-side only, beside [Fabric API](https://modrinth.com/mod/fabric-api); works with vanilla clients on a server without Pandorical. Pandorical is optional: with it on the server, players get the Report menu, and every Java player needs it to join.

### Reports

- `/issues [count]`: ops read back the latest open reports (five unless told, up to 50).
- `/issues close <number> [why]`, `/issues reopen <number>`: ops mark a report dealt with, or not after all. The player who sent it is shown the reason, so write it for them.

A misfiled report that moved keeps the command it came in with as `"sentAs"`. A mess the server cannot take (mess reports `off`, or sent from the console) goes in as a bug.

Reports are kept one line of JSON per report in `server-issues.jsonl` in the server's folder. Closing or reopening one adds a line too (`{"closes": 6, "time": ..., "by": ..., "why": ...}`, `{"reopens": 6, ...}`, and `{"told": 6, ...}` once its sender has heard): the file is appended and never rewritten, so a crash costs at most the report being written, and it reads in any editor or script. Each report also gets a line in the server log.

### Development

Installing is in [DEVELOPMENT.md](DEVELOPMENT.md).

### License

MIT, see [LICENSE](LICENSE).
