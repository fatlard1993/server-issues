# Messes

`/mess` is a report like the others, and the mod also looks at the ground around the player: 16 blocks each way, from 12 below to 24 above. It compares what is there with a sample of the ground out to 48 blocks, so it can tell a block that was brought (netherrack in a plains) from one that belongs (dirt in that same plains). Then it looks for the shapes mess and grief leave:

- pillars: one block wide, nothing beside them, three or more high (two when the player says pillar or tower), of dirt, cobblestone, netherrack and the like, or of a block that does not belong here. One that goes on past where the mod looks is followed to its foot and its top, and past a step to the side. Planks count wherever they stand, but a plank pillar is cleaned only when it stands five high (three when the player says pillar or tower) with nothing resting on it and no floor under it, since it may be a post, and so is one of anything players don't drop by the stack, like hay;
- splotches of a block that does not belong, sitting out in the open (buried blobs are left, since that is how natural ones sit);
- small clumps floating free, often all that is left after towering down;
- lava or water poured out: a few sources with most of it flowing, when that fluid does not belong here or the player named it;
- fire, unless it is soul fire or burns on something meant to keep it lit, like netherrack; and TNT.

It cleans a match only when nothing about it says a builder meant it: a door, bed, stairs, slab, fence, torch, glass or anything holding contents within two blocks keeps it, a dirt path that close keeps a splotch, farmland keeps the water beside it, a build or a path keeps water the player didn't mention, a patch of the same block round it keeps what is part of the land, like a ruined portal's netherrack, and so does being a tree, cactus, bamboo, dripstone, an icicle or ice crystal and other things that grow in shapes that look placed. A block the player names (`/mess someone covered my field in sand`) counts as out of place even where it is common, but alone only cleans specks of a few blocks. What grows here too, like logs and amethyst, is never cleaned, but when the player names it (a letter out is fine) or is looking at it, the report says where it is, trees left out. One report cleans 4096 blocks at most. The player hears what was cleaned and what was left for a closer look.

Pillars seldom come alone, so when the player says pillar or tower, the mod also looks through the loaded chunks up to four away, from 32 blocks below to 96 above. Out there it cleans only pillars five or more high with nothing resting on them, not standing on a floor, and no sign of a builder, and none made of what the ground there is made of. When the player spoke of something else but there was a pillar close by, the ones further off are written down and left.

With [Pandorical](https://github.com/fatlard1993/pandorical) on the server and the player's game, a picture of what they were looking at goes with the report, taken by their own game before anything is cleaned: the world alone, with no chat or HUD. The player is told when one went. A player with a screen open, or without Pandorical, sends the report without one.

Whatever looks wrong but might be someone's work is left alone and written down. Holes dug or blown in a build cannot be put back from a report, since nothing remembers what stood there. An op can clean the rest by hand, and put back anything cleaned by mistake.

A player can send one mess report a minute; an op as many as they like.

## For server owners

Each mess report gets an account in `server-issues-messes/<number>.md` in the server's folder: the blocks around and how common each is further out, what was cleaned and what was left with their coordinates, the pillars further out, which way the player was looking, and a map from above. The picture, when there is one, is `<number>.png` beside it.

Ops clean the rest by hand, and take back any cleaning:

- `/issues clean <number> <from> <to> [block]`: clears a box, or only the blocks matching (`minecraft:netherrack`, `#minecraft:logs`), up to 32768 blocks, in the dimension the report was made in.
- `/issues undo <number>`: puts back everything cleaned for that report since its last undo, the mod's own cleaning too, wherever the spot is still empty.

Every block cleaned is written to `server-issues-messes/<number>.jsonl` before it goes. Blocks holding anything (chests, signs, furnaces) are never cleaned, so what is written down is all there was.

Mess reports are set in `config/server-issues.json`, beside `onCrash`:

```json
{
	"onMess": "investigate"
}
```

- `clean`, or left out: the report, and the cleaning the mod can do on its own. Without [paude](https://github.com/fatlard1993/paude) set up (see [Maintainers](maintainers.md)), `investigate` and `fix` do this too.
- `investigate`: when something was left, or nothing was found, a Claude session reads the account and the logs and says what it would clean, and cleans nothing until a maintainer joins and says go.
- `fix`: the same, and Claude cleans what is plainly mess with `/issues clean`, which is written down and can be undone like the rest. It leaves anything near a build, or larger than a few hundred blocks, for a maintainer.
- `report`: the report and its account, with nothing cleaned.
- `off`: no mess reports; `/mess` goes in as a bug.

A mess report within the hour of the last one a mess session was given goes to that same session, so a griefing spree is one cleanup however long it runs, and players cannot start sessions faster than one an hour. The session shows up in `/maintain sessions` as "a mess" by the player who reported it. Its briefing can be replaced like the others, in `config/server-issues-mess-briefing.md`; `{server}`, `{mess}` (the report and where its account is) and `{leeway}` (how far it may go) are filled in. A player can report someone else's build as a mess; the briefing tells Claude to treat the report as a claim to check, and every cleaning, the mod's or Claude's, can be undone.
