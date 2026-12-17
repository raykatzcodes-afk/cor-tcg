# CoR TCG

[![CI](https://github.com/raykatzcodes-afk/cor-tcg/actions/workflows/ci.yml/badge.svg)](https://github.com/raykatzcodes-afk/cor-tcg/actions/workflows/ci.yml)

A RuneLite plugin for collecting the CoR clan's own trading cards. Earn points, open packs and build your
collection, all tied to your CoR profile on the clan server.

Works alongside the [CoR Clan plugin](https://github.com/Nicholashuber/Runelite-Clan-Plugin); each can be
installed on its own.

## How it works

Your points and cards live on the CoR clan server, not on your computer. The plugin shows them and asks the
server to open packs; it never creates points or cards itself.

- **Points** are earned on the server from the gz's the CoR Clan plugin reports for you. This plugin only
  reads your balance.
- **Packs** are opened by the server. It takes the points and rolls the cards, and the plugin plays the
  reveal with what the server sent back.
- **The catalog** (cards, packs, prices and pack size) comes from the server and is refreshed about every
  10 minutes. Until the first fetch works, the plugin shows the small catalog bundled with it.
- Your balance and collection are refreshed after login, about once a minute, and right after a pack is
  opened. The last copy the server sent is kept on your computer so the sidebar has something to show while
  the server can't be reached.

### Turning it on

The server connection is off until you turn on **Connect to the CoR clan server** in the CoR TCG settings.
While it is off, nothing is sent anywhere, and you can't earn or spend points; you can still browse the
bundled catalog. The sidebar tells you when this is why.

When it is on, the plugin talks to the CoR clan server, which sees your IP address like any website does.
It sends:

- your character name
- your RuneLite account hash (the server uses it to tell accounts apart; it is not your login and is not
  shown to anyone)
- the name of the clan your character is in

Nothing about other players is sent. You need to be in the CoR clan: the server refuses other clans, and a
character that is in no clan can't connect. Points and packs are also unavailable on seasonal, Deadman,
beta and other special worlds.

### When something is wrong

The dot next to the title and the line under it say what is going on:

| The sidebar says | What it means |
|------------------|---------------|
| Not connected, turn on "Connect to the CoR clan server" | The setting is off |
| You are not in a clan | Your character has no clan |
| Your clan is not CoR | The server only serves the CoR clan |
| Another account already uses this character name | Ask CoR staff to unlink the name |
| Profile on hold | Staff paused your profile; ask them |
| Can't reach the CoR clan server | It is down or your connection is; the plugin keeps trying |

If opening a pack gets no answer, the plugin asks again for the *same* purchase, so you are never charged
twice for one pack. If the answer still doesn't arrive, the pack may have gone through anyway: your cards
then show up at the next refresh.

## Credits

The card framework and interface (card rendering and effects, pack opening, the collection and shop
panels) are adapted from [OSRS TCG](https://github.com/Azderi/osrs-tcg) by Az, used under the BSD 2-Clause
license. Thank you, Az! The CoR cards, points and server connection are this project's own.

## Disclaimer

CoR TCG is a fan-made game for fun. Cards have no real-world or in-game value. Do not buy or sell cards for
money, bonds, gold or items.
