# FOE+ reports

What the O menu's **Report a bug** and **Suggest a feature** send to. It's a [Cloudflare Worker](https://developers.cloudflare.com/workers/) that posts each one in a private Discord forum with a Discord bot, so the mod itself holds no key to that Discord.

- `foe-plus-reports.js`: all of its code. What it needs is at the top of the file; the keys are secrets in the Worker's settings, never in here.
- `events.test.mjs`, `setups.test.mjs`: the same for the last events and the shared setups.
- `test.mjs`: tries it against a made-up Discord. `npm i miniflare@4`, then `node test.mjs`.

It counts who sent how many (20 an hour and 60 a day each, 300 a day for everyone) by a scrambled form of the internet address, kept for a day at most.

## The last events

It also keeps when the last Blooming Oasis, Gold Rush, Fish Frenzy, Thunderstorm, Supercell and Rainbow were, for `/foe last` and the Timers HUD. Each FOE+ says when it sees one start (`POST /events`: which one, how long ago, how sure, and a frenzy's place) and asks for the last times every nine minutes (`GET /events`). One counts once a quarter of those on, and two at the very least, say the same; until then it's only a "maybe". Who said it is a scrambled form of the internet address, kept for less than a day. It needs a D1 database bound as `EVENTS`; the tables are made by themselves, and without it only this part is off.

## Shared setups

Share Setup's short codes (`FOE+K7M4QX`). `POST /setup` takes a long code (`FOE+2:...`), checks that it really is a setup and answers its short one (the same setup always has the same code); `GET /setup/K7M4QX` gives the long code back. They're in the same D1 database and are kept for good. One person can make 20 an hour, everybody 1,000 a day.
