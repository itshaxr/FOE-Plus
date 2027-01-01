// FOE+ reports: takes the bug reports and suggestions players send from the O menu, and posts each one in your Discord forums.
//
// It needs (in this Worker's settings, never in this file):
//   BOT_TOKEN    Secret   your Discord bot's token
//   BUGS_FORUM   Secret   the link to your bugs forum
//   IDEAS_FORUM  Secret   the link to your suggestions forum
//   LIMITS       KV namespace binding (counts who sent how many, so nobody can flood you)
// Open the Worker's address in a browser to see whether all of it works.

const PER_HOUR = 20, PER_DAY = 60, EVERYONE_PER_DAY = 300;   // reports: from one person, and from everybody together
const MOST_BYTES = 9_500_000;
const TOPICS = ["HUDs", "Menus", "Chat", "Fishing", "Pets", "Prices"];
const KINDS = {
  bug: { forum: "BUGS_FORUM", name: "bugs", color: 0xff6b6b, tags: ["New", "Fixing", "Fixed", "Can't reproduce", ...TOPICS, "Crash", "Other"] },
  idea: { forum: "IDEAS_FORUM", name: "suggestions", color: 0x3fa9f5, tags: ["New", "Planned", "Done", "Not doing", ...TOPICS, "Looks", "Other"] },
};
// A forum's tags can't have colors, so the ones that say how far it is have a colored dot.
const DOTS = { "New": "🔵", "Fixing": "🟡", "Fixed": "🟢", "Can't reproduce": "⚪", "Planned": "🟣", "Done": "🟢", "Not doing": "🔴" };
const HOME = "https://github.com/itshaxr/FOE-Plus";
// What the bot is allowed to do: see the channels, post with files, and set up the forums' tags.
const ALLOWED = (1n << 10n) | (1n << 11n) | (1n << 14n) | (1n << 15n) | (1n << 16n) | (1n << 38n) | (1n << 4n);

export default {
  async fetch(request, env) {
    try {
      const path = new URL(request.url).pathname;
      if (request.method === "GET" && path === "/") return await status(env);
      if (request.method === "GET" && path === "/test") return await test(request, env);
      if (request.method === "POST" && path === "/report") return await report(request, env);
      return say(404, "There's nothing here.");
    } catch (e) {
      console.error(e && e.stack || e);
      return say(500, "Something went wrong. Please try again later.");
    }
  },
};

const say = (status, why) => Response.json({ ok: status === 200, why }, { status });

/// The channel's number, from its link (or the number itself).
const channel = (env, kind) => (String(env[KINDS[kind].forum] || "").match(/\d{15,22}/g) || []).pop() || null;

async function discord(env, method, path, body) {
  const headers = { Authorization: "Bot " + String(env.BOT_TOKEN || "").trim(), "User-Agent": "DiscordBot (https://github.com/itshaxr/FOE-Plus, 1)" };
  const json = body && !(body instanceof FormData);
  if (json) headers["Content-Type"] = "application/json";
  const go = () => fetch((env.API || "https://discord.com/api/v10") + path, { method, headers, body: json ? JSON.stringify(body) : body });
  let r = await go();
  if (r.status === 429) {   // told to wait: once, and not for long
    const wait = Number((await r.clone().json().catch(() => ({}))).retry_after) || 1;
    if (wait <= 5) { await new Promise((ok) => setTimeout(ok, wait * 1000 + 100)); r = await go(); }
  }
  return r;
}

/// A forum with its tags, made if they aren't there yet. {id, tags: {name: id}} or {error}.
const known = new Map();
async function forum(env, kind) {
  const was = known.get(kind);
  if (was && Date.now() - was.at < 300_000) return was;
  const id = channel(env, kind), k = KINDS[kind];
  if (!id) return { error: k.forum + " is missing, or isn't a channel link." };
  const r = await discord(env, "GET", "/channels/" + id);
  if (r.status === 401) return { error: "Discord doesn't accept BOT_TOKEN. Copy it again (Reset Token on the bot's page)." };
  if (r.status === 403 || r.status === 404) return { error: `The bot can't see the ${k.name} forum.`, invite: true };
  if (!r.ok) return { error: `Discord answered ${r.status} for the ${k.name} forum.` };
  let c = await r.json();
  if (c.type !== 15) return { error: `${k.forum} isn't a forum channel.` };
  const now = c.available_tags || [], has = now.map((t) => t.name.toLowerCase()), missing = k.tags.filter((t) => !has.includes(t.toLowerCase()));
  // (one you gave a picture of your own keeps it)
  const dotless = now.filter((t) => DOTS[t.name] && !t.emoji_id && !t.emoji_name);
  let note = null;
  if (missing.length || dotless.length) {
    const all = now.map((t) => (dotless.includes(t) ? { ...t, emoji_name: DOTS[t.name] } : t));
    for (const name of missing.slice(0, 20 - now.length)) all.push({ name, moderated: false, emoji_name: DOTS[name] || null });
    const p = await discord(env, "PATCH", "/channels/" + id, { available_tags: all });
    if (p.ok) c = await p.json();
    else if (missing.length) note = `It couldn't make the tags (Discord said ${p.status}): give the bot Manage Channels, or make them yourself.`;
  }
  const out = { id, name: c.name, guild: c.guild_id, needsTag: (c.flags & 16) !== 0, tags: Object.fromEntries((c.available_tags || []).map((t) => [t.name.toLowerCase(), t.id])), note, at: Date.now() };
  if (!note) known.set(kind, out);
  return out;
}

async function report(request, env) {
  // (only the mod sends this: a web page can't)
  if (request.headers.get("X-FOE") !== "1") return say(400, "This only takes reports from FOE+.");
  const size = Number(request.headers.get("Content-Length"));
  if (!size) return say(411, "That didn't come with its size.");
  if (size > MOST_BYTES) return say(413, "That's too big. Try fewer screenshots.");
  const full = await tooMany(request, env);
  if (full) return say(429, full);
  let form, r;
  try {
    form = await request.formData();
    r = JSON.parse(form.get("report"));
  } catch (e) {
    return say(400, "That report couldn't be read.");
  }
  if (!r || !Object.hasOwn(KINDS, r.kind)) return say(400, "That report couldn't be read.");
  const title = line(r.title, 80), text = clean(r.text, 1500);
  if (title.length < 3) return say(400, "Give it a title first.");
  if (text.length < 3) return say(400, "Write what it's about first.");
  const files = [];
  for (let i = 0; i < 4; i++) {
    const f = form.get("pic" + i);
    if (f instanceof File && f.size) {
      const kind = await picture(f);
      if (!kind) return say(400, "One of the screenshots isn't a picture.");
      files.push([f, `screenshot-${i + 1}.${kind}`]);
    }
  }
  if (r.kind === "bug") for (const [n, as] of [["log", "latest.log"], ["mods", "mods.txt"]]) {
    const f = form.get(n);
    if (f instanceof File && f.size) files.push([f, as]);
  }
  const answer = await post(env, { ...r, title, text }, files);
  if (answer.error) { console.error(answer.error); return say(502, "It couldn't be delivered. Please try again later."); }
  return Response.json({ ok: true });
}

/// The post: what the player wrote, a box with who and what with the pictures in it, and under that the files.
async function post(env, r, files) {
  const k = KINDS[r.kind], f = await forum(env, r.kind);
  if (f.error) return f;
  const about = k.tags.slice(4).find((t) => t.toLowerCase() === String(r.about || "").toLowerCase());
  const tags = [about, "New"].map((t) => t && f.tags[t.toLowerCase()]).filter(Boolean);
  const fields = [];
  const add = (name, value, most = 60) => { const v = line(value, most); if (v) fields.push({ name, value: v, inline: true }); };
  add("Player", r.player, 16);
  add("Discord", r.discord, 40);
  add("FOE+", r.foe, 30);
  add("Minecraft", r.mc, 20);
  add("HUD style", r.style, 20);
  add("GUI scale", r.scale, 10);
  if (r.kind === "idea") add("About", about);
  const shots = files.filter(([, name]) => name.startsWith("screenshot-")), rest = files.filter((x) => !shots.includes(x));
  // (boxes with the same link are shown as one, with all their pictures in it)
  const embeds = [{ url: HOME, color: k.color, fields }];
  shots.forEach(([, name], i) => { (embeds[i] ||= { url: HOME, color: k.color }).image = { url: "attachment://" + name }; });
  const res = await discord(env, "POST", `/channels/${f.id}/threads`, packed({
    name: title100(r.title), applied_tags: tags,
    message: { content: text2000(r.text), embeds: embeds.filter((e) => e.image || e.fields?.length), allowed_mentions: { parse: [] }, attachments: shots.map(([, name], id) => ({ id, filename: name })) },
  }, shots));
  if (!res.ok) {
    known.delete(r.kind);   // (a tag was deleted, say: looked up again next time)
    return { error: `Discord answered ${res.status} to the post: ${(await res.text()).slice(0, 300)}` };
  }
  const thread = (await res.json()).id;
  if (rest.length) await attach(env, thread, rest);
  return { ok: true, guild: f.guild, thread };
}

/// The log and the mod list, as small boxes to download. A normal message would unfold them.
async function attach(env, thread, files) {
  const attachments = files.map(([, name], id) => ({ id, filename: name }));
  const to = `/channels/${thread}/messages`, none = { parse: [] };
  let res = await discord(env, "POST", to, packed({ flags: 1 << 15, allowed_mentions: none, attachments, components: files.map(([, name]) => ({ type: 13, file: { url: "attachment://" + name } })) }, files));
  if (!res.ok) {
    console.error(`Discord answered ${res.status} to the files: ${(await res.text()).slice(0, 300)}`);
    res = await discord(env, "POST", to, packed({ allowed_mentions: none, attachments }, files));
  }
  if (!res.ok) console.error(`Discord answered ${res.status} to the files again`);
}

/// What Discord takes a message with files as.
function packed(body, files) {
  const form = new FormData();
  form.append("payload_json", JSON.stringify(body));
  files.forEach(([file, name], i) => form.append(`files[${i}]`, file, name));
  return form;
}
const title100 = (s) => s.slice(0, 100), text2000 = (s) => s.slice(0, 2000);

/// What's typed, without characters that don't show; and the same on one line, with Discord's own signs as plain text.
const clean = (s, most) => String(s ?? "").replace(/[\u0000-\u0009\u000b-\u001f\u007f\u200b-\u200f\u202a-\u202e\u2060-\u206f\ufeff]/g, "").trim().slice(0, most);
const line = (s, most) => clean(String(s ?? "").replace(/\s+/g, " "), most);

/// "png" or "jpg" by how it starts, or null.
async function picture(f) {
  const b = new Uint8Array(await f.slice(0, 4).arrayBuffer());
  return b[0] === 0x89 && b[1] === 0x50 && b[2] === 0x4e && b[3] === 0x47 ? "png" : b[0] === 0xff && b[1] === 0xd8 && b[2] === 0xff ? "jpg" : null;
}

/// Counts this one. Words to say when it's one too many, else null. Who sent it is kept scrambled, for a day at most.
async function tooMany(request, env) {
  if (!env.LIMITS) return "Reports are switched off right now.";
  const now = Date.now(), day = new Date(now).toISOString().slice(0, 10), hour = Math.floor(now / 3_600_000);
  const hash = new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(day + (env.BOT_TOKEN || "") + (request.headers.get("CF-Connecting-IP") || "?"))));
  const who = [...hash.slice(0, 12)].map((b) => b.toString(16).padStart(2, "0")).join("");
  const mine = (await env.LIMITS.get(`who:${day}:${who}`, "json")) || { day: 0, hour, n: 0 }, all = Number(await env.LIMITS.get("all:" + day)) || 0;
  if (mine.hour !== hour) { mine.hour = hour; mine.n = 0; }
  if (mine.n >= PER_HOUR) return "You've sent a few already. Please wait an hour.";
  if (mine.day >= PER_DAY) return "That's all for today. Please try again tomorrow.";
  if (all >= EVERYONE_PER_DAY) return "Too many reports today. Please try again tomorrow.";
  mine.n++; mine.day++;
  await Promise.all([env.LIMITS.put(`who:${day}:${who}`, JSON.stringify(mine), { expirationTtl: 86_400 }), env.LIMITS.put("all:" + day, String(all + 1), { expirationTtl: 172_800 })]);
  return null;
}

/// The page at the Worker's own address: what works and what's still to do. It shows no keys and no links.
async function status(env) {
  const rows = [];
  const row = (ok, name, text) => rows.push([ok, name, text]);
  row(!!env.LIMITS, "LIMITS", env.LIMITS ? "Connected." : "Missing. Add a KV namespace binding named LIMITS.");
  let invite = null;
  if (!env.BOT_TOKEN) row(false, "BOT_TOKEN", "Missing. Add it as a secret.");
  else {
    const me = await discord(env, "GET", "/applications/@me");
    if (!me.ok) row(false, "BOT_TOKEN", me.status === 401 ? "Discord doesn't accept it. Copy it again (Reset Token on the bot's page)." : `Discord answered ${me.status}.`);
    else {
      const app = await me.json();
      row(true, "BOT_TOKEN", "Works.");
      for (const kind of ["bug", "idea"]) {
        known.delete(kind);
        const f = await forum(env, kind);
        if (f.invite) invite = `https://discord.com/oauth2/authorize?client_id=${app.id}&scope=bot&permissions=${ALLOWED}`;
        row(!f.error && !f.note, KINDS[kind].forum, f.error || f.note || "Works, and its tags are ready.");
      }
      if (channel(env, "bug") && channel(env, "bug") === channel(env, "idea")) row(false, "IDEAS_FORUM", "It's the same forum as BUGS_FORUM.");
    }
  }
  const good = rows.every((r) => r[0]);
  const esc = (s) => String(s).replace(/[&<>"]/g, (c) => `&#${c.charCodeAt(0)};`);
  return new Response(`<!doctype html><meta charset=utf-8><meta name=viewport content="width=device-width"><meta name=robots content=noindex><title>FOE+ reports</title>
<style>body{background:#0b1828;color:#c9d7e6;font:16px/1.5 system-ui,sans-serif;max-width:640px;margin:48px auto;padding:0 20px}h1{color:#eaf4ff;font-size:24px}div{background:#14283f;border:1px solid #23425f;padding:12px 16px;margin:8px 0}b{color:#eaf4ff}i{font-style:normal;float:right;color:#ff7b7b}i.y{color:#6be37a}a{color:#7cc8ff}</style>
<h1>FOE+ reports</h1><p>${good ? 'Everything works. <a href="/test">Send a test to both forums</a>' : "Not ready yet: fix what's red below, then reload this page."}</p>
${rows.map(([ok, name, text]) => `<div><i class=${ok ? "y" : "n"}>${ok ? "OK" : "To do"}</i><b>${name}</b><br>${esc(text)}</div>`).join("\n")}
${invite ? `<p>The bot isn't in your server, or can't see that channel. <a href="${invite}">Add the bot to your server</a>, and if the forum is private, add the bot to it in the channel's Permissions.</p>` : ""}`,
    { headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "no-store" } });
}

/// One made-up post in each forum, to see that they arrive.
async function test(request, env) {
  const full = await tooMany(request, env);
  if (full) return say(429, full);
  for (const kind of ["bug", "idea"]) {
    const a = await post(env, { kind, title: "Test post, you can delete this", text: "If you can read this, FOE+ can post here.", about: "Other", player: "Test", foe: "test", mc: "test" }, kind === "bug" ? [[new File(["This is where a log goes."], "l"), "latest.log"], [new File(["This is where the mod list goes."], "m"), "mods.txt"]] : []);
    if (a.error) return say(502, `${KINDS[kind].name}: ${a.error}`);
  }
  return say(200, "Sent. Look in both forums.");
}
