# Custom Gamble

A client-side Fabric mod for Minecraft 26.4 (Java 25). It reads your Twitch chat and gives you:

- **Giveaways**: a chat raffle with an entry word you choose, a timer, and a name wheel.
- **Blackjack**: you deal. Type the player's **Twitch name**. They play by typing `!hit` or `!stand` in your chat.
- **Auction** (Tools tab): viewers bid with `!bid 300K`. You can show your main hand item (display only, nothing is taken).
- **Overview**: session net and top payers, read from `/pay` messages in game chat.
- **HUD**, **Themes** (colour themes and seasons) and **Settings**.

It only reads Twitch chat (anonymous, no login) and never posts. It never sends `/pay` for you. After a blackjack round it shows the command to copy.

## Build it on GitHub

1. Make a new GitHub repository and upload everything in this folder (keep the `.github` folder).
2. Open the **Actions** tab. The `build` workflow runs on every push.
3. When it finishes, open the run and download the **custom-gamble** artifact. The jar inside goes in your `mods` folder with Fabric API.

If the build fails, open the failed step and copy the error text. Most likely causes are listed below.

## Status

- The game logic (blackjack, raffle, auction, Twitch parsing, payments) has 17 unit tests, and they pass.
- **The Minecraft screens and HUD have never been compiled.** Minecraft 26.x renames its GUI classes often, and I wrote these against Fabric's current docs without being able to build. If a compile error appears, it will be in `GambleScreen.java`, `GambleHud.java`, `Sfx.java` or `CustomGambleClient.java`. These are the only files that touch Minecraft code.
- `fabric_api_version` in `gradle.properties` (0.167.0+26.4) is my best match. Check https://fabricmc.net/develop for the exact one.
- The `/pay` patterns in Settings are guesses. Paste in real chat lines if they do not match your server.
- Heads next to names are drawn from the name (a stand-in), not the real skin.
- Sound effects: fireworks play when the raffle wheel stops on a winner, and the Ender Dragon defeat sound plays when an auction ends with a bid. They use Minecraft's own sounds (`Sfx.java`). Turn them off, change the volume or test them in Settings.
- Not built yet: the in-world podium and 3D player, real skins, and the confirm-large-`/pay` tool.
- One jar covers one Minecraft version. Fabric's 26.x releases change GUI code, so each needs a small port.
