import { Miniflare } from "miniflare"; import http from "node:http"; import { readFileSync } from "node:fs";
const TOKEN = "good"; let posts = [], patches = 0, mode = {}, n429 = 0, tagsOf = {}; let nid = 900000000000000000n;
const B = "111111111111111111", I = "222222222222222222", T = "333333333333333333";
const srv = http.createServer((q, s) => { const c = []; q.on("data", (d) => c.push(d)); q.on("end", async () => {
  const body = Buffer.concat(c), out = (st, o) => { s.writeHead(st, { "content-type": "application/json" }); s.end(JSON.stringify(o)); };
  if (q.headers.authorization !== "Bot " + TOKEN) return out(401, {});
  if (mode.r429 && n429++ < 1) return out(429, { retry_after: 0.2 });
  if (q.url === "/applications/@me") return out(200, { id: "424242" });
  let m = q.url.match(/^\/channels\/(\d+)$/);
  if (m) { const id = m[1]; if (mode.hidden === id || ![B, I, T].includes(id)) return out(403, {}); if (id === T) return out(200, { type: 0, name: "text" });
    tagsOf[id] ??= [{ id: "5", name: "new" }]; if (q.method === "PATCH") { if (mode.nomanage) return out(403, {}); patches++; tagsOf[id] = JSON.parse(body).available_tags.map((t) => ({ id: t.id ?? String(nid++), ...t })); }
    return out(200, { type: 15, name: id === B ? "bugs" : "ideas", guild_id: "1", flags: 0, available_tags: tagsOf[id] }); }
  m = q.url.match(/^\/channels\/(\d+)\/threads$/);
  if (m) { if (mode.fail) return out(500, { message: "x" }); const f = await new Response(body, { headers: { "content-type": q.headers["content-type"] } }).formData(); const p = JSON.parse(f.get("payload_json")); posts.push({ ch: m[1], p, files: [...f.entries()].filter(([k]) => k !== "payload_json").map(([k, v]) => [k, v.name, v.size]) }); return out(201, { id: "77" }); }
  out(404, {}); }); }).listen(8799);
const script = readFileSync("foe-plus-reports.js", "utf8"); let bad = 0, all = 0; const is = (w, g, x) => { all++; if (JSON.stringify(g) !== JSON.stringify(x)) { bad++; console.log("BAD", w, JSON.stringify(g), "want", JSON.stringify(x)); } };
const mk = (b = {}, kv = true) => new Miniflare({ modules: true, script, compatibilityDate: "2025-09-01", ...(kv ? { kvNamespaces: ["LIMITS"] } : {}), bindings: { API: "http://127.0.0.1:8799", BOT_TOKEN: TOKEN, BUGS_FORUM: `https://discord.com/channels/999999999999999999/${B}`, IDEAS_FORUM: I, ...b } });
const png = new Uint8Array(700_000); png.set([0x89, 0x50, 0x4e, 0x47]); const jpg = new Uint8Array(700_000); jpg.set([0xff, 0xd8, 0xff]);
async function send(mf, r, files = {}, h = {}, ip = "1.1.1.1") { const f = new FormData(); f.append("report", typeof r === "string" ? r : JSON.stringify(r)); for (const [k, v] of Object.entries(files)) f.append(k, new Blob([v]), "C:\\Users\\max\\" + k); const q = new Response(f); const b = Buffer.from(await q.arrayBuffer());
  const a = await mf.dispatchFetch("http://x/report", { method: "POST", body: b, headers: { "content-type": q.headers.get("content-type"), "content-length": String(b.length), "X-FOE": "1", "CF-Connecting-IP": ip, ...h } }); return [a.status, await a.json()]; }
const ok = { kind: "bug", title: "Top bar shows\nthe sun @everyone", text: "I was at Cypress.\nIt rained. @everyone", about: "HUDs", player: "phckd", discord: "phckd", foe: "1.1.17", mc: "1.21.11", style: "FOE+", scale: 2 };
let mf = mk();
let r = await mf.dispatchFetch("http://x/"), t = await r.text(); is("status good", t.includes("Everything works"), true); is("tags made", [patches, tagsOf[B].length, tagsOf[I].length], [2, 12, 12]); is("no keys shown", /good"|1{18}|2{18}/.test(t), false);
await (await mf.dispatchFetch("http://x/")).text(); is("tags once", patches, 2);
r = await send(mf, ok, { pic0: png, pic2: jpg, log: "log text", mods: "a\nb" }); is("sent", r, [200, { ok: true }]);
let p = posts.at(-1); is("where", p.ch, B); is("files", p.files.map((f) => f.slice(0, 2)), [["files[0]", "screenshot-1.png"], ["files[1]", "screenshot-3.jpg"], ["files[2]", "latest.log"], ["files[3]", "mods.txt"]]); is("sizes", p.files.map((f) => f[2]), [700000, 700000, 8, 3]); is("name", p.p.name, "Top bar shows the sun @everyone"); is("no pings", p.p.message.allowed_mentions, { parse: [] });
is("tags", p.p.applied_tags, [tagsOf[B].find((t) => t.name === "new").id, tagsOf[B].find((t) => t.name === "HUDs").id]); is("fields", p.p.message.embeds[0].fields.map((f) => f.value), ["phckd", "phckd", "1.1.17", "1.21.11", "FOE+", "2"]); is("text", p.p.message.content, "I was at Cypress.\nIt rained. @everyone");
r = await send(mf, { ...ok, kind: "idea", about: "Fixing", text: "x".repeat(5000) }, { log: "secret" }, {}, "2.2.2.2"); p = posts.at(-1); is("idea", [r[0], p.ch, p.files, p.p.message.content.length, p.p.applied_tags.length], [200, I, [], 1500, 1]);
const n = posts.length;
is("no header", (await send(mf, ok, {}, { "X-FOE": "0" }, "3"))[0], 400); is("junk", (await send(mf, "{", {}, {}, "4"))[0], 400); is("kind", (await send(mf, { ...ok, kind: "constructor" }, {}, {}, "4"))[0], 400); is("null", (await send(mf, "null", {}, {}, "4"))[0], 400); is("no title", (await send(mf, { ...ok, title: " \u200b" }, {}, {}, "4"))[0], 400); is("not a picture", (await send(mf, ok, { pic0: "<script>" }, {}, "5"))[0], 400); is("too big", (await send(mf, ok, { log: new Uint8Array(9_600_000) }, {}, "6").catch((e) => [e.cause?.code === "ECONNRESET" || e.cause?.code === "EPIPE" ? 413 : String(e.cause)]))[0], 413); is("nothing posted", posts.length, n);
for (let i = 0; i < 5; i++) r = await send(mf, ok, {}, {}, "9.9.9.9"); is("five ok", r[0], 200); is("sixth", (await send(mf, ok, {}, {}, "9.9.9.9"))[0], 429); is("others fine", (await send(mf, ok, {}, {}, "9.9.9.8"))[0], 200);
mode = { fail: 1 }; r = await send(mf, ok, {}, {}, "10"); is("discord down", [r[0], r[1].ok], [502, false]); mode = { r429: 1 }; n429 = 0; is("told to wait", (await send(mf, ok, {}, {}, "11"))[0], 200); mode = {};
r = await mf.dispatchFetch("http://x/test", { headers: { "CF-Connecting-IP": "12" } }); is("test", [r.status, posts.at(-2).ch, posts.at(-1).ch], [200, B, I]); is("other path", (await mf.dispatchFetch("http://x/wp-admin")).status, 404);
const kv = await mf.getKVNamespace("LIMITS"); const keys = (await kv.list()).keys.map((k) => k.name); is("no addresses kept", keys.some((k) => k.includes("9.9.9")), false);
await kv.put("all:" + new Date().toISOString().slice(0, 10), "150"); is("everyone's", (await send(mf, ok, {}, {}, "13"))[0], 429);
const time = []; mf = mk(); for (let i = 0; i < 12; i++) { const s = performance.now(); await send(mf, ok, { pic0: png, pic1: png, pic2: jpg, pic3: jpg, log: new Uint8Array(900_000) }, {}, "t" + i); time.push(Math.round(performance.now() - s)); } console.log("3.7 MB report, ms all told:", time.join(" "));
const st = async (b, kv) => (await (await mk(b, kv).dispatchFetch("http://x/")).text()).replace(/<[^>]+>/g, " ").replace(/\s+/g, " ");
is("bad token", (await st({ BOT_TOKEN: "no" })).includes("doesn't accept it") || (await st({ BOT_TOKEN: "no" })).includes("&#39;t accept it"), true); is("no token", (await st({ BOT_TOKEN: "" })).includes("Missing. Add it as a secret"), true); is("no kv", (await st({}, false)).includes("KV namespace binding named LIMITS"), true); is("text channel", (await st({ IDEAS_FORUM: T })).includes("isn't a forum"), true); is("same", (await st({ IDEAS_FORUM: B })).includes("same forum"), true);
mode = { hidden: B }; r = await (await mk().dispatchFetch("http://x/")).text(); is("invite", r.includes("client_id=424242&scope=bot&permissions=" + (16 + 1024 + 2048 + 16384 + 32768 + 65536 + 2 ** 38)), true); mode = { nomanage: 1 }; tagsOf = {}; is("no manage", (await st({})).includes("Manage Channels"), true); is("still posts", (await send(mk(), ok))[0], 200);
is("no kv refuses", (await send(mk({}, false), ok))[0], 429);
console.log(`${all - bad} of ${all} right`); process.exit(0);
