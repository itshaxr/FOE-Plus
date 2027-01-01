import { Miniflare } from "miniflare"; import { readFileSync } from "node:fs";
import http from "node:http"; http.createServer((q, s) => { s.writeHead(401); s.end("{}"); }).listen(8796);
let src = readFileSync("foe-plus-reports.js", "utf8").replaceAll("Date.now()", "(Date.now() + (globalThis.SHIFT || 0))").replace("const path = new URL(request.url).pathname;", "globalThis.SHIFT = Number(request.headers.get('T')) || 0; const path = new URL(request.url).pathname;");
const mk = (d1 = true) => new Miniflare({ modules: true, script: src, compatibilityDate: "2025-09-01", kvNamespaces: ["LIMITS"], ...(d1 ? { d1Databases: ["EVENTS"] } : {}), bindings: { BOT_TOKEN: "x", BUGS_FORUM: "1", IDEAS_FORUM: "2", API: "http://127.0.0.1:8796" } });
let bad = 0, all = 0; const is = (w, g, x) => { all++; if (JSON.stringify(g) !== JSON.stringify(x)) { bad++; console.log("BAD", w, JSON.stringify(g), "want", JSON.stringify(x)); } };
const M = 60_000; let mf, t = 0;   // t: the time, minutes from the start
const call = async (who, body, h = {}) => { const b = body && (typeof body === "string" ? body : JSON.stringify(body)); const r = await mf.dispatchFetch("http://x/events", { method: body ? "POST" : "GET", body: b, headers: { "X-FOE": "1", "CF-Connecting-IP": who, T: String(Math.round(t * M)), ...(b ? { "content-length": String(b.length) } : {}), ...h } }); return [r.status, await r.json()]; };
const see = (who, kind, ago, level = 2, place) => call(who, { kind, ago: ago * M, level, place });
const look = async () => { const e = (await call("looker"))[1].events; for (const k in e) e[k].ago = Math.round(e[k].ago / M * 10) / 10; return e; };
const fresh = async () => { mf = mk(); t = 0; };
await fresh(); is("empty", await look(), {}); is("no header", (await call("1", null, { "X-FOE": "0" }))[0], 400);
await see("1", "gold", 0); is("one isn't enough", await look(), { "gold?": { ago: 0, level: 2, n: 1 } }); await see("1", "gold", 0); is("same one twice", (await look())["gold?"].n, 1);
await see("2", "gold", 0.1); is("two", await look(), { gold: { ago: 0.1, level: 2, n: 2 } }); t = 40; for (const s of [20, 30, 40]) { t = s; await look(); } is("ago", (await look()).gold, { ago: 40.1, level: 2, n: 2 });
t = 41; await see("9", "gold", 0); is("a made up one is kept apart", [(await look()).gold.ago, (await look())["gold?"].n], [41.1, 1]); await see("9", "gold", 5); is("and not again", (await look())["gold?"].ago, 0);
t = 50; await see("3", "gold", 0); await see("4", "gold", 0); await see("5", "gold", 0); is("the real one wins over it", await look(), { gold: { ago: 0, level: 2, n: 3 } });
t = 50.2; await see("6", "gold", 10); is("an odd one out changes nothing", await look(), { gold: { ago: 0.2, level: 2, n: 3 } });
// seen only when it was on, then its end, then somebody who saw it start
await fresh(); t = 6; await see("1", "oasis", 0, 0); await see("2", "oasis", 0, 0); is("on since", (await look()).oasis, { ago: 0, level: 0, n: 2 }); t = 15.5; await see("1", "oasis", 15.5, 1); is("worked out from its end", (await look()).oasis, { ago: 15.5, level: 1, n: 2 }); await see("3", "oasis", 15.3, 2); is("seen starting", (await look()).oasis, { ago: 15.3, level: 2, n: 3 });
// a frenzy, its place, two in a row
await fresh(); t = 1; await see("1", "frenzy", 1, 2, "Nile River"); await see("2", "frenzy", 1, 2, "Nile River"); await see("3", "frenzy", 1, 2, "Oil Rig"); is("place", (await look()).frenzy, { ago: 1, level: 2, n: 3, place: "Nile River" }); await see("4", "frenzy", 1, 2, "<b>x"); is("no junk in the place", (await look()).frenzy.place, "Nile River"); t = 61; await see("1", "frenzy", 0, 2, "Key West"); await see("2", "frenzy", 0, 2, "Key West"); is("right after", (await look()).frenzy, { ago: 0, level: 2, n: 2, place: "Key West" }); t = 81; await see("1", "frenzy", 0, 2, "Hawaii"); is("one elsewhere", (await look())["frenzy?"]?.place, "Hawaii"); await see("2", "frenzy", 0, 2, "Hawaii"); is("and sure", (await look()).frenzy, { ago: 0, level: 2, n: 2, place: "Hawaii" }); await see("7", "gold", 3, 2, "Key West"); is("only frenzies have one", "place" in (await look())["gold?"], false);
// many on: two made up aren't enough
await fresh(); for (let i = 0; i < 20; i++) await call("p" + i); await see("x1", "gold", 0); await see("x2", "gold", 0); is("two of twenty", Object.keys(await look()), ["gold?"]); for (let i = 0; i < 8; i++) await see("p" + i, "gold", 0); is("enough", Object.keys(await look()), ["gold"]);
// everybody at once
await fresh(); await Promise.all(Array.from({ length: 40 }, (_, i) => see("q" + i, "gold", (i % 10) / 60))); is("forty at once", (await look()).gold.n, 40);
// nobody on for a while
await fresh(); await see("1", "gold", 0); await see("2", "gold", 0); await see("1", "frenzy", 0, 2, "Nile River"); await see("2", "frenzy", 0, 2, "Nile River"); for (t = 5; t < 60; t += 5) await look(); is("watched all along", (await look()).gold.missed, undefined); t = 100; let e = await look(); is("nobody for 45m", [e.gold.missed, e.frenzy.missed], [true, undefined]); t = 300; e = await look(); is("nobody for 3h", [e.gold.missed, e.frenzy.missed], [true, true]); await see("1", "gold", 1); await see("2", "gold", 1); is("a new one clears it", (await look()).gold, { ago: 1, level: 2, n: 2 });
// junk
for (const [w, b] of Object.entries({ text: "{", nul: "null", kind: { kind: "constructor", ago: 0, level: 2 }, kinds: { kind: ["gold"], ago: 0, level: 2 }, future: { kind: "gold", ago: -5, level: 2 }, old: { kind: "gold", ago: 30 * M, level: 2 }, nan: { kind: "gold", ago: "1", level: 2 }, level: { kind: "gold", ago: 0, level: 9 }, long: JSON.stringify({ kind: "gold", ago: 0, level: 2, place: "x".repeat(600) }) })) { const r = await call("j", b); is("junk " + w, r[0] === 400 || r[0] === 413, true); }
await fresh(); let n = 0; for (let i = 0; i < 20; i++) { t = i * 17; if ((await see("s", "gold", 0))[0] === 429) n++; } is("one sender's most", n > 0, true);
// three days on and off: reads stay small
await fresh(); for (t = 0; t < 60 * 72; t += 60) { await look(); if (t % 180 === 0) { await see("1", "gold", 0); await see("2", "gold", 0); } } is("days on", (await look()).gold.n, 2);
await fresh(); await see("1", "gold", 0); await see("2", "gold", 0); for (t = 5; t < 60; t += 5) await mf.dispatchFetch("http://x/events?look", { headers: { "X-FOE": "1", T: String(t * M) } }); is("only asking isn't watching", (await look()).gold.missed, true);
const db = await mf.getD1Database("EVENTS"); is("no addresses kept", JSON.stringify((await db.prepare("SELECT who FROM seen").all()).results).match(/"1"|looker/), null);
let p = await (await mf.dispatchFetch("http://x/")).text(); is("status", /EVENTS<\/b><br>Works\. On FOE\+ just now/.test(p), true); mf = mk(false); p = await (await mf.dispatchFetch("http://x/")).text(); is("status without", p.includes("D1 database binding named EVENTS"), true); is("off", (await call("1"))[0], 503);
console.log(`${all - bad} of ${all} right`); process.exit(0);
