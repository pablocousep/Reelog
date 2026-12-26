// LogEmAll · videojuegos
// Consulta IGDB (Twitch) desde el servidor —las claves nunca llegan a la app— y guarda cada ficha ya
// normalizada en public.media: nuestro propio catálogo. Lo que ya está guardado no se vuelve a pedir fuera.
//
// GET /functions/v1/games?op=popular|upcoming|top|featured|search&q=…|game&id=123|ping
// Claves (Supabase → Edge Functions → Secrets): IGDB_CLIENT_ID y IGDB_CLIENT_SECRET (de dev.twitch.tv)
import { createClient } from "jsr:@supabase/supabase-js@2";

const CID = Deno.env.get("IGDB_CLIENT_ID") ?? "";
const SECRET = Deno.env.get("IGDB_CLIENT_SECRET") ?? "";
const db = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, { auth: { persistSession: false } });

const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "GET, OPTIONS",
};
const json = (d: unknown, status = 200, maxAge = 0) =>
  new Response(JSON.stringify(d), {
    status,
    headers: { ...CORS, "Content-Type": "application/json; charset=utf-8", ...(maxAge ? { "Cache-Control": `public, max-age=${maxAge}` } : {}) },
  });

const H = 3600 * 1000;
/** Versión del formato de las fichas: al cambiarla, lo guardado con el formato anterior se vuelve a pedir */
const VER = 3;
/** Versión de las listas: al cambiar cómo se eligen u ordenan, las guardadas se vuelven a pedir */
const LV = 2;
const TTL: Record<string, number> = { popular: 12 * H, upcoming: 12 * H, top: 24 * H, featured: 12 * H, search: 24 * H, game: 12 * H };

/* ---------------- Catálogo propio (public.media) ---------------- */

async function cached(key: string, maxAge: number): Promise<any | null> {
  const { data } = await db.from("media").select("data,fetched_at").eq("key", key).maybeSingle();
  if (!data) return null;
  if (Date.now() - new Date(data.fetched_at).getTime() > maxAge) return null;
  return data.data;
}
async function keep(key: string, kind: string, data: unknown) {
  await db.from("media").upsert({ key, kind, source: "igdb", data, fetched_at: new Date().toISOString() });
}
/** Una ficha que ya tenemos se compara con la del proveedor antes de enseñarla: si contesta en 2,5 s va la suya; si no, la nuestra,
 *  y la nueva se guarda después de contestar */
async function latest(old: any, fresh: Promise<any>, save: (d: any) => Promise<void>): Promise<any> {
  const p = fresh.then(async (d) => {
    if (!d) return null;
    // Lo que esta vez no ha llegado (la sinopsis en español, los parecidos, la portada) no se pierde
    if (isSpanish(old.overview ?? "") && !isSpanish(d.overview ?? "")) Object.assign(d, { overview: old.overview, ovSrc: old.ovSrc, ovUrl: old.ovUrl });
    if (!d.similar?.length && old.similar?.length) d.similar = old.similar;
    if (!d.poster && old.poster) d.poster = old.poster;
    await save(d);
    return d;
  }).catch((e) => { console.error("ficha", e?.message ?? e); return null; });
  let t: ReturnType<typeof setTimeout> | undefined;
  const d = await Promise.race([p, new Promise<null>((r) => { t = setTimeout(() => r(null), 2500); })]);
  clearTimeout(t);
  if (!d) (globalThis as any).EdgeRuntime?.waitUntil?.(p);
  return d ?? old;
}

/* ---------------- IGDB ---------------- */

let token = "", tokenExp = 0;
async function igdbToken(): Promise<string> {
  if (token && Date.now() < tokenExp) return token;
  const saved = await cached("igdb:token", 50 * 24 * H);
  if (saved?.t && saved.exp > Date.now() + 60_000) { token = saved.t; tokenExp = saved.exp; return token; }
  const r = await fetch(`https://id.twitch.tv/oauth2/token?client_id=${CID}&client_secret=${SECRET}&grant_type=client_credentials`, { method: "POST" });
  if (!r.ok) throw new Error("twitch " + r.status);
  const d = await r.json();
  token = d.access_token; tokenExp = Date.now() + (d.expires_in - 3600) * 1000;
  await keep("igdb:token", "token", { t: token, exp: tokenExp });
  return token;
}
async function igdb(endpoint: string, body: string, retry = true): Promise<any[]> {
  const r = await fetch(`https://api.igdb.com/v4/${endpoint}`, {
    method: "POST",
    headers: { "Client-ID": CID, Authorization: `Bearer ${await igdbToken()}`, Accept: "application/json" },
    body,
  });
  if (r.status === 401 && retry) { token = ""; tokenExp = 0; await db.from("media").delete().eq("key", "igdb:token"); return igdb(endpoint, body, false); }
  if (!r.ok) throw Object.assign(new Error(`igdb ${r.status}: ${(await r.text()).slice(0, 200)}`), { status: r.status });
  return await r.json();
}
/** Juegos «de verdad» (sin DLC, packs, mods ni ediciones especiales). Si IGDB no entiende el filtro, se repite sin él */
const MAIN = "game_type = (0,4,8,9,10,11) & version_parent = null";
async function games(fields: string, where: string, tail: string): Promise<any[]> {
  try { return await igdb("games", `fields ${fields}; where ${[where, MAIN].filter(Boolean).join(" & ")}; ${tail}`); }
  catch (e) { if ((e as any).status === 400) return await igdb("games", `fields ${fields};${where ? ` where ${where};` : ""} ${tail}`); throw e; }
}

/* ---------------- Normalización (formato de LogEmAll, independiente del proveedor) ---------------- */

const img = (size: string, id?: string) => (id ? `https://images.igdb.com/igdb/image/upload/t_${size}/${id}.jpg` : null);
const GENRE: Record<string, string> = {
  "Adventure": "Aventura", "Role-playing (RPG)": "Rol", "Shooter": "Disparos", "Platform": "Plataformas", "Puzzle": "Puzle",
  "Racing": "Carreras", "Real Time Strategy (RTS)": "Estrategia en tiempo real", "Simulator": "Simulación", "Sport": "Deportes",
  "Strategy": "Estrategia", "Turn-based strategy (TBS)": "Estrategia por turnos", "Tactical": "Táctico", "Fighting": "Lucha",
  "Hack and slash/Beat 'em up": "Hack and slash", "Music": "Música", "Indie": "Indie", "Arcade": "Arcade", "Visual Novel": "Novela visual",
  "Card & Board Game": "Cartas y tablero", "MOBA": "MOBA", "Point-and-click": "Point and click", "Quiz/Trivia": "Preguntas", "Pinball": "Pinball",
};
const THEME: Record<string, string> = {
  "Action": "Acción", "Fantasy": "Fantasía", "Science fiction": "Ciencia ficción", "Horror": "Terror", "Thriller": "Suspense", "Survival": "Supervivencia",
  "Historical": "Histórico", "Stealth": "Sigilo", "Comedy": "Comedia", "Business": "Gestión", "Drama": "Drama", "Non-fiction": "No ficción",
  "Sandbox": "Sandbox", "Educational": "Educativo", "Kids": "Infantil", "Open world": "Mundo abierto", "Warfare": "Bélico", "Party": "Party",
  "4X (explore, expand, exploit, and exterminate)": "4X", "Mystery": "Misterio", "Romance": "Romance",
};
const MODE: Record<string, string> = {
  "Single player": "Un jugador", "Multiplayer": "Multijugador", "Co-operative": "Cooperativo", "Split screen": "Pantalla dividida",
  "Massively Multiplayer Online (MMO)": "MMO", "Battle Royale": "Battle royale",
};
const PLAT: Record<string, string> = {
  "XONE": "Xbox One", "Series X|S": "Xbox Series", "XBOX": "Xbox", "X360": "Xbox 360", "Switch": "Switch", "Switch 2": "Switch 2",
  "PS5": "PS5", "PS4": "PS4", "PS3": "PS3", "PS2": "PS2", "PS1": "PlayStation", "PSX": "PlayStation", "PSP": "PSP", "Vita": "PS Vita", "PSVR2": "PS VR2",
  "PC": "PC", "Mac": "Mac", "Linux": "Linux", "iOS": "iOS", "Android": "Android", "Stadia": "Stadia", "browser": "Navegador",
  "WiiU": "Wii U", "Wii": "Wii", "NGC": "GameCube", "N64": "Nintendo 64", "3DS": "3DS", "New 3DS": "3DS", "NDS": "Nintendo DS", "DSi": "Nintendo DS",
  "GBA": "Game Boy Advance", "GBC": "Game Boy Color", "GB": "Game Boy", "NES": "NES", "famicom": "NES", "fds": "NES", "SNES": "SNES", "SFAM": "SNES",
  "DC": "Dreamcast", "Saturn": "Saturn", "Genesis/MegaDrive": "Mega Drive", "SMS": "Master System", "Game Gear": "Game Gear", "Arcade": "Arcade",
};
const plats = (g: any): string[] => {
  const out: string[] = [];
  for (const p of g.platforms ?? []) {
    const n = /quest/i.test(p.name ?? "") ? "Meta Quest" : PLAT[p.abbreviation] ?? p.name ?? p.abbreviation;
    if (n && !out.includes(n)) out.push(n);
  }
  const order = ["PC", "PS5", "Xbox Series", "Switch 2", "Switch", "PS4", "Xbox One"];
  return out.sort((a, b) => (order.indexOf(a) + 1 || 99) - (order.indexOf(b) + 1 || 99));
};
/** Tiendas y launchers donde está (ids de LogEmAll). Del enlace de la ficha, de IGDB y, para los launchers de PC, de quién lo publica */
const WEB: Record<number, string> = { 13: "steam", 16: "epic", 17: "gog", 15: "itch", 22: "xbox", 23: "psn", 24: "eshop", 10: "appstore", 11: "appstore", 12: "gplay", 25: "meta" };
const EXT: Record<number, string> = { 1: "steam", 26: "epic", 5: "gog", 30: "itch", 11: "xbox", 31: "xbox", 36: "psn", 13: "appstore", 15: "gplay", 28: "meta" };
const PUB: [RegExp, string][] = [[/^Riot Games/i, "riot"], [/^Blizzard/i, "bnet"], [/^Electronic Arts/i, "ea"], [/^Ubisoft/i, "ubi"], [/^Rockstar Games/i, "rockstar"]];
const ORDER = ["steam", "epic", "gog", "xbox", "riot", "bnet", "ea", "ubi", "rockstar", "itch", "psn", "eshop", "appstore", "gplay", "meta"];
function stores(g: any, pl: string[]): { ids: string[]; links: Record<string, string> } {
  const links: Record<string, string> = {}, ids = new Set<string>();
  for (const w of g.websites ?? []) { const id = WEB[w.type]; if (id) { ids.add(id); if (w.url && !links[id]) links[id] = w.url; } }
  for (const e of g.external_games ?? []) { const id = EXT[e.external_game_source]; if (id) { ids.add(id); if (e.url && !links[id]) links[id] = e.url; } }
  if (pl.includes("PC")) {
    const official = (g.websites ?? []).find((w: any) => w.type === 1)?.url;
    for (const c of g.involved_companies ?? []) {
      if (!c.publisher) continue;
      for (const [re, id] of PUB) if (re.test(c.company?.name ?? "")) { ids.add(id); if (official && !links[id]) links[id] = official; }
    }
  }
  return { ids: ORDER.filter((x) => ids.has(x)), links };
}
/** Juegos sin final: competitivos, battle royale, MMO, MOBA, deportes o solo multijugador */
function endless(g: any): boolean {
  const modes = (g.game_modes ?? []).map((m: any) => m.name), gen = (g.genres ?? []).map((x: any) => x.name);
  return modes.includes("Battle Royale") || modes.some((m: string) => m.startsWith("Massively")) || gen.includes("MOBA") || gen.includes("Sport") ||
    (modes.length > 0 && !modes.includes("Single player"));
}
/* ---------------- Sinopsis en español ----------------
 * IGDB solo las tiene en inglés. Por orden: Wikipedia en español (por la ficha de Wikidata que enlaza con IGDB o por el artículo
 * en inglés), la descripción de Steam en español y, si hay clave de DeepL (secreto DEEPL_KEY), la traducción. Si no, inglés. */
const UA = { "User-Agent": "LogEmAll/1.0 (https://reelog.netlify.app)" };
const WORDS_ES = new Set("el la los las de del que y en un una es con por para su sus al se lo como más tu te le les este esta".split(" "));
const WORDS_EN = new Set("the and of to in is with for your you an as on its it this that are be from by".split(" "));
function isSpanish(t: string): boolean {
  let es = 0, en = 0;
  for (const w of t.toLowerCase().match(/[a-záéíóúñü]+/g) ?? []) { if (WORDS_ES.has(w)) es++; if (WORDS_EN.has(w)) en++; }
  return es >= 3 && es > en * 1.5;
}
const unhtml = (s: string) => s.replace(/<br\s*\/?>/gi, "\n").replace(/<[^>]+>/g, "").replace(/&quot;/g, '"').replace(/&#0?39;|&apos;/g, "'")
  .replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/&nbsp;/g, " ").replace(/&amp;/g, "&").replace(/[ \t]+\n/g, "\n").trim();
async function getJson(url: string): Promise<any> {
  const r = await fetch(url, { headers: UA, signal: AbortSignal.timeout(6000) });
  if (!r.ok) throw new Error(`${r.status}`);
  return await r.json();
}
async function wikiSummary(lang: string, title: string): Promise<{ text: string; url: string } | null> {
  const d = await getJson(`https://${lang}.wikipedia.org/api/rest_v1/page/summary/${encodeURIComponent(title.replace(/ /g, "_"))}`);
  const text = (d.extract ?? "").replace(/ {2,}/g, " ").replace(/ ([,.])/g, "$1").trim();
  if (!text || d.type === "disambiguation" || text.length < 80) return null;
  return { text, url: d.content_urls?.desktop?.page ?? `https://${lang}.wikipedia.org/wiki/${encodeURIComponent(title)}` };
}
async function wikiEs(slug: string, links: any[]): Promise<{ text: string; url: string } | null> {
  // 1) Wikidata: la ficha con el mismo identificador de IGDB (P5794) y su artículo en español
  try {
    const q = await getJson(`https://www.wikidata.org/w/api.php?action=query&list=search&srsearch=${encodeURIComponent(`haswbstatement:P5794=${slug}`)}&srlimit=1&format=json`);
    const id = q?.query?.search?.[0]?.title;
    if (id) {
      const e = await getJson(`https://www.wikidata.org/w/api.php?action=wbgetentities&ids=${id}&props=sitelinks&sitefilter=eswiki&format=json`);
      const t = e?.entities?.[id]?.sitelinks?.eswiki?.title;
      if (t) { const w = await wikiSummary("es", t); if (w) return w; }
    }
  } catch { /* sigue con el artículo en inglés */ }
  // 2) El artículo de Wikipedia que enlaza IGDB y su versión en español
  try {
    const u = links.find((w: any) => w.type === 3 && /wikipedia\.org\/wiki\//.test(w.url ?? ""))?.url as string | undefined;
    const m = u?.match(/^https?:\/\/(\w+)\.wikipedia\.org\/wiki\/([^?#]+)/);
    if (!m) return null;
    const title = decodeURIComponent(m[2]);
    if (m[1] === "es") return await wikiSummary("es", title);
    const l = await getJson(`https://${m[1]}.wikipedia.org/w/api.php?action=query&prop=langlinks&lllang=es&redirects=1&format=json&titles=${encodeURIComponent(title)}`);
    const t = (Object.values(l?.query?.pages ?? {})[0] as any)?.langlinks?.[0]?.["*"];
    return t ? await wikiSummary("es", t) : null;
  } catch { return null; }
}
async function steamEs(url?: string): Promise<string> {
  const id = url?.match(/store\.steampowered\.com\/app\/(\d+)/)?.[1];
  if (!id) return "";
  try {
    const d = (await getJson(`https://store.steampowered.com/api/appdetails?appids=${id}&l=spanish&cc=es&filters=basic`))?.[id]?.data;
    const t = unhtml(d?.short_description ?? "");
    return t.length >= 60 && isSpanish(t) ? t : "";
  } catch { return ""; }
}
async function deeplEs(text: string): Promise<string> {
  const key = Deno.env.get("DEEPL_KEY") ?? "";
  if (!key || !text) return "";
  try {
    const host = key.endsWith(":fx") ? "api-free.deepl.com" : "api.deepl.com";
    const r = await fetch(`https://${host}/v2/translate`, {
      method: "POST", signal: AbortSignal.timeout(8000),
      headers: { Authorization: `DeepL-Auth-Key ${key}`, "Content-Type": "application/json" },
      body: JSON.stringify({ text: [text], target_lang: "ES" }),
    });
    if (!r.ok) return "";
    return (await r.json())?.translations?.[0]?.text ?? "";
  } catch { return ""; }
}
/** Sinopsis en español y de dónde sale: wikipedia | steam | deepl | igdb (inglés) */
async function overviewEs(g: any, steamUrl?: string, mine?: any): Promise<{ text: string; src: string; url: string }> {
  const en = g.summary ?? g.storyline ?? "";
  const w = g.slug ? await wikiEs(g.slug, g.websites ?? []) : null;
  if (w) return { text: w.text, src: "wikipedia", url: w.url };
  const st = await steamEs(steamUrl);
  if (st) return { text: st, src: "steam", url: steamUrl ?? "" };
  const tr = mine?.ovSrc === "deepl" ? mine.overview : await deeplEs(en);   // lo ya traducido no se vuelve a traducir
  if (tr) return { text: tr, src: "deepl", url: "" };
  return { text: en, src: "igdb", url: "" };
}
const day = (s?: number) => (s ? new Date(s * 1000).toISOString().slice(0, 10) : "");

function slim(g: any) {
  const date = day(g.first_release_date), pl = plats(g);
  return {
    key: "g" + g.id, id: g.id, title: g.name ?? "", year: date.slice(0, 4), date,
    rating: g.total_rating ? Math.round(g.total_rating) / 10 : 0, votes: g.total_rating_count ?? 0,
    poster: img("cover_big", g.cover?.image_id),
    platforms: pl, stores: stores(g, pl).ids, endless: endless(g),
    genres: [...(g.genres ?? []).map((x: any) => GENRE[x.name] ?? x.name), ...(g.themes ?? []).map((x: any) => THEME[x.name]).filter(Boolean)].slice(0, 4),
  };
}
const SLIM = "name,cover.image_id,first_release_date,total_rating,total_rating_count,genres.name,themes.name,platforms.abbreviation,platforms.name,hypes," +
  "game_modes.name,websites.type,external_games.external_game_source,involved_companies.publisher,involved_companies.company.name";

async function full(id: number, mine?: any) {
  const [g] = await igdb("games", `fields ${SLIM},slug,summary,storyline,artworks.image_id,screenshots.image_id,websites.url,external_games.url,` +
    `involved_companies.developer,videos.video_id,videos.name,` +
    `similar_games.${SLIM.split(",").join(",similar_games.")},franchises.name,collections.name,url; where id = ${id};`);
  if (!g) return null;
  const links = stores(g, plats(g)).links;
  const ovP = overviewEs(g, links.steam, mine);   // a la vez que la duración
  let ttb: any = null, votes = 0;
  try {
    const [t] = await igdb("game_time_to_beats", `fields hastily,normally,completely,count; where game_id = ${id};`);
    votes = t?.count ?? 0;
    if (t && (t.count ?? 0) >= 3) {
      const d = { h: Math.round((t.hastily ?? 0) / 3600), n: Math.round((t.normally ?? 0) / 3600), c: Math.round((t.completely ?? 0) / 3600) };
      const v = [d.h, d.n, d.c].filter((x) => x > 0);
      if (v.length && v.every((x, i) => x <= 500 && (i === 0 || x >= v[i - 1]))) ttb = d;
    }
  } catch { /* sin duraciones */ }
  // Además: multijugador, ya publicado hace tiempo, sin historia y sin que nadie diga cuánto tarda en acabarlo (Counter-Strike, Roblox…)
  const modes = (g.game_modes ?? []).map((m: any) => m.name);
  const old = (g.first_release_date ?? Infinity) < now() - 180 * 86400;
  const noEnd = endless(g) || (old && votes < 3 && !g.storyline && modes.some((m: string) => m !== "Single player"));
  const cos = g.involved_companies ?? [];
  const art = g.artworks?.[0]?.image_id ?? g.screenshots?.[0]?.image_id;
  return {
    ...slim(g), endless: noEnd,
    full: true, v: VER,
    ...(await ovP.then((o) => ({ overview: o.text, ovSrc: o.src, ovUrl: o.url }))), story: "",
    backdrop: img("1080p", art),
    shots: (g.screenshots ?? []).slice(0, 12).map((s: any) => img("screenshot_big", s.image_id)),
    videos: (g.videos ?? []).map((v: any) => ({ id: v.video_id, name: v.name ?? "" })).filter((v: any) => v.id),
    dev: cos.filter((c: any) => c.developer).map((c: any) => c.company?.name).filter(Boolean).slice(0, 2),
    pub: cos.filter((c: any) => c.publisher).map((c: any) => c.company?.name).filter(Boolean).slice(0, 2),
    modes: (g.game_modes ?? []).map((m: any) => MODE[m.name] ?? m.name),
    saga: g.franchises?.[0]?.name ?? g.collections?.[0]?.name ?? "",
    similar: (g.similar_games ?? []).map(slim).filter((x: any) => x.poster).slice(0, 12),
    links,
    ttb: noEnd ? null : ttb, url: g.url ?? "",
  };
}

/* ---------------- Listas ---------------- */

const now = () => Math.floor(Date.now() / 1000);
/** Popularidad de ahora mismo: las visitas a la ficha de cada juego en IGDB */
async function visits(ids: number[]): Promise<Map<number, number>> {
  const m = new Map<number, number>();
  if (!ids.length) return m;
  try {
    const r = await igdb("popularity_primitives", `fields game_id,value; where game_id = (${ids.join(",")}) & popularity_type = 1; limit 500;`);
    r.forEach((x: any) => m.set(x.game_id, Math.max(m.get(x.game_id) ?? 0, x.value ?? 0)));
  } catch { /* sin datos de popularidad: se ordena por votos */ }
  return m;
}
const norm = (s: string) => s.toLowerCase().normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/[^a-z0-9]+/g, " ").trim();
async function list(op: string, q: string): Promise<any[]> {
  if (op === "search") {
    const s = q.replace(/["\\]/g, " ").trim().slice(0, 80);
    // La búsqueda de IGDB, más los títulos conocidos que contienen todas las palabras (la búsqueda sola a veces se los salta)
    const F = SLIM + ",alternative_names.name";
    const words = s.split(" ").filter((x) => x.length > 1).slice(0, 4);
    const [raw, known] = await Promise.all([
      games(F, "", `search "${s}"; limit 50;`),
      words.length ? games(F, words.map((x) => `name ~ *"${x}"*`).join(" & ") + " & total_rating_count > 5", "sort total_rating_count desc; limit 30;").catch(() => []) : [],
    ]);
    const seen = new Set<number>(), merged = [...raw, ...known].filter((g: any) => !seen.has(g.id) && !!seen.add(g.id));
    // Primero los que tienen todas las palabras en el título o en otro de sus nombres («GTA VI»), y en cada grupo, el más popular ahora
    const w = norm(s).split(" ").filter(Boolean);
    const all = (g: any) => [g.name ?? "", ...(g.alternative_names ?? []).map((a: any) => a.name ?? "")].some((n) => { const t = norm(n); return w.every((x) => t.includes(x)); });
    const pop = await visits(merged.map((g: any) => g.id));
    const by = (x: any, y: any) => (pop.get(y.id) ?? 0) - (pop.get(x.id) ?? 0) || (y.total_rating_count ?? 0) - (x.total_rating_count ?? 0);
    return [...merged.filter(all).sort(by), ...merged.filter((g) => !all(g)).sort(by)].map(slim).slice(0, 40);
  }
  if (op === "featured") {
    // El juego del momento, para el banner del inicio: de lo más visitado en IGDB, el primero que haya salido hace poco
    // o vaya a salir en el próximo año, con imagen grande
    const top = await igdb("popularity_primitives", "fields game_id,value; where popularity_type = 1; sort value desc; limit 50;");
    const ids = top.map((x: any) => x.game_id);
    if (!ids.length) return [];
    const l = await games(SLIM + ",artworks.image_id,screenshots.image_id", `id = (${ids.join(",")})`, "limit 50;");
    const by = new Map(l.map((g: any) => [g.id, g]));
    const art = (g: any) => (g.artworks?.[0] ?? g.screenshots?.[0])?.image_id;
    const fresh = (g: any) => { const d = g.first_release_date; return d ? d > now() - 120 * 86400 && d < now() + 365 * 86400 : (g.hypes ?? 0) > 20; };
    const ok = ids.map((i: number) => by.get(i)).filter((g: any) => g && g.cover && art(g));
    const g = ok.find(fresh) ?? ok[0];
    return g ? [{ ...slim(g), backdrop: img("1080p", art(g)) }] : [];
  }
  if (op === "upcoming") {
    const l = (await games(SLIM, `first_release_date > ${now()} & hypes > 2`, "sort hypes desc; limit 40;")).map(slim);
    return l.sort((a, b) => a.date.localeCompare(b.date));
  }
  if (op === "top") {
    const l = await games(SLIM, `first_release_date > ${now() - 365 * 86400} & first_release_date < ${now()} & total_rating_count > 10`, "sort total_rating_count desc; limit 300;");
    const sc = (g: any) => { const n = g.total_rating_count ?? 0, r = g.total_rating ?? 0; return (n / (n + 40)) * r + (40 / (n + 40)) * 70; };
    return l.sort((a, b) => sc(b) - sc(a)).map(slim).filter((x) => x.poster).slice(0, 40);
  }
  // popular: lo que más se ve y se juega ahora (Twitch, «jugando» en IGDB, jugadores en Steam); si no hay datos, lo más visitado en IGDB
  const score = new Map<number, number>();
  const rank = async (type: number) => {
    try {
      const pop = await igdb("popularity_primitives", `fields game_id,value; where popularity_type = ${type}; sort value desc; limit 50;`);
      pop.forEach((p: any, i: number) => score.set(p.game_id, (score.get(p.game_id) ?? 0) + (50 - i)));
    } catch { /* ese tipo no existe */ }
  };
  for (const t of [34, 3, 5]) await rank(t);
  if (!score.size) await rank(1);
  const ids = [...score.entries()].sort((a, b) => b[1] - a[1]).map((e) => e[0]).slice(0, 100);
  if (ids.length) {
    const l = await games(SLIM, `id = (${ids.join(",")})`, "limit 100;");
    const by = new Map(l.map((g: any) => [g.id, g]));
    const known = (g: any) => (g.total_rating_count ?? 0) >= 10 || (g.hypes ?? 0) >= 20;
    const out = ids.map((i) => by.get(i)).filter(Boolean).filter(known).map(slim)
      .filter((x: any) => x.poster && x.platforms.some((p: string) => p !== "Navegador")).slice(0, 40);
    if (out.length >= 10) return out;
  }
  return (await games(SLIM, `first_release_date > ${now() - 120 * 86400} & total_rating_count > 3`, "sort total_rating_count desc; limit 40;")).map(slim);
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: CORS });
  const u = new URL(req.url);
  const op = u.searchParams.get("op") ?? "";
  try {
    if (op === "ping") {
      const { error } = await db.from("media").select("key").limit(1);
      return json({ db: !error, claves: !!(CID && SECRET) });
    }
    // Primero nuestro catálogo: lo que ya está guardado se sirve aunque IGDB no responda
    if (op === "game") {
      const id = parseInt(u.searchParams.get("id") ?? "", 10);
      if (!id) return json({ error: "id" }, 400);
      const key = "g" + id;
      const have = await cached(key, TTL.game);
      if (have?.full && have.v === VER) return json(have, 200, 3600);
      if (!CID || !SECRET) return have ? json(have) : json({ error: "sin_claves" }, 503);
      const mine = await cached(key, Infinity);
      if (mine?.full && mine.v === VER) return json(await latest(mine, full(id, mine), (g) => keep(key, "game", g)), 200, 600);
      let stale = false;   // si IGDB falla se sirve la copia antigua, sin darla por recién descargada
      const g = await full(id).catch(async (e) => { const old = await cached(key, Infinity); if (old) { stale = true; return old; } throw e; });
      if (!g) return json({ error: "no_existe" }, 404);
      if (!stale) await keep(key, "game", g);
      return json(g, 200, 3600);
    }
    if (!["popular", "upcoming", "top", "featured", "search"].includes(op)) return json({ error: "op" }, 400);
    const q = (u.searchParams.get("q") ?? "").toLowerCase().replace(/\s+/g, " ").trim();
    if (op === "search" && q.length < 2) return json([]);
    const key = `q:games:v${VER}.${LV}:${op}${op === "search" ? ":" + q : ""}`;
    const have = await cached(key, TTL[op]);
    if (have) return json(have, 200, 600);
    if (!CID || !SECRET) { const old = await cached(key, Infinity); return old ? json(old) : json({ error: "sin_claves" }, 503); }
    let stale = false;
    const l = await list(op, q).catch(async (e) => { const old = await cached(key, Infinity); if (old) { stale = true; return old; } throw e; });
    if (!stale) await keep(key, "query", l);
    return json(l, 200, 600);
  } catch (e) {
    console.error(op, e);
    return json({ error: String((e as Error).message ?? e) }, 502);
  }
});
