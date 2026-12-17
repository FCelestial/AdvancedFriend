# MiragEdgeFriends

MiragEdgeFriends is a Minecraft friends plugin for Paper 26.2 and Java 25. FCelestial modified [AdvancedFriends](https://github.com/3xecute/AdvancedFriend) by execute (3xecute) starting on 2026-08-22. The fork adds Chinese localization, Java and Bedrock menus, and expanded social features.

The fork is distributed under the [GNU General Public License, version 3](LICENSE). The original project documentation follows.

## Build MiragEdgeFriends

With JDK 25 and Maven installed, run `mvn verify` from the repository root. The plugin JAR is `target/MiragEdgeFriends-1.1.0.jar`.

---

## AdvancedFriends (upstream documentation)

A free, feature-complete friends plugin for Paper / Spigot servers.

> **Author:** execute &nbsp;·&nbsp; **Minecraft:** 1.20+ &nbsp;·&nbsp; **Java:** 17 &nbsp;·&nbsp; **Free on SpigotMC**

---

## Features

- **Friends system** — add, remove, accept/deny requests with expiry timers
- **Built-in party system** — create parties, invite, kick, disband, transfer leadership
- **Party chat** — one-off messages or always-on mode (`/friend party chat always`)
- **Private messaging** — `/fmsg`, friends-only
- **Teleport requests** — send, accept, deny, per-player toggle
- **Friends GUI** — paginated skull inventory, click actions per mouse button
- **Join / leave notifications** — toggleable per player
- **PlaceholderAPI** — 6 placeholders for scoreboards and tab lists
- **SQLite storage** — zero-config, shaded driver included
- **Fully configurable** — all messages, prefixes, sounds; supports `&codes`, `&#hex`, `<gradient:#start:#end>`

---

## Commands

### `/friend` (alias: `/f`, `/friends`)

| Command | Description |
|---|---|
| `/friend add <player>` | Send a friend request |
| `/friend remove <player>` | Remove a friend |
| `/friend accept <player>` | Accept a request |
| `/friend deny <player>` | Deny a request |
| `/friend list` | List all friends |
| `/friend requests` | View pending requests |
| `/friend gui` | Open the friends GUI |
| `/friend tp <player>` | Send a teleport request |
| `/friend toggle <setting>` | Toggle a personal setting |
| `/fmsg <player> <msg>` | Private message a friend |
| `/friend reload` | Reload config *(op)* |

### `/friend party`

| Command | Description |
|---|---|
| `/friend party create` | Create a party |
| `/friend party invite <player>` | Invite a player *(auto-creates party)* |
| `/friend party accept` | Accept an invite |
| `/friend party decline` | Decline an invite |
| `/friend party kick <player>` | Kick a member *(leader)* |
| `/friend party leave` | Leave the party |
| `/friend party disband` | Disband the party *(leader)* |
| `/friend party list` | List members |
| `/friend party chat <msg>` | Send a party message |
| `/friend party chat always` | Route all chat to party |
| `/friend party chat disable` | Disable always-on mode |

**Toggle settings:** `requests` · `joinmessages` · `teleport` · `party`

---

## PlaceholderAPI

| Placeholder | Returns |
|---|---|
| `%advancedfriends_count%` | Total friends |
| `%advancedfriends_online%` | Online friends |
| `%advancedfriends_offline%` | Offline friends |
| `%advancedfriends_max%` | Max friend limit |
| `%advancedfriends_requests%` | Pending requests |
| `%advancedfriends_isfriend_<name>%` | `true` / `false` |

---

## Installation

1. Drop the `.jar` into your `plugins/` folder
2. Restart the server — `plugins/AdvancedFriends/config.yml` is generated automatically
3. *(Optional)* Install [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/) for placeholder support

**Build from source:**
```bash
mvn clean package
# Output: target/AdvancedFriends-1.0.0.jar
```

---

## Permissions

| Permission | Default | Description |
|---|---|---|
| `advancedfriends.use` | `true` | Use the friends system |
| `advancedfriends.reload` | `op` | Reload the config |

---

## Links

- **SpigotMC:** *(coming soon)*
- **Discord:** discord.gg/2DWKSwcRUb
