// Reelog · datos
// Por aquí pasa todo lo que enseñan la web y la app de otros servicios. La primera vez se pide fuera, se enseña y se guarda en
// public.media (y de ahí, al catálogo: ver supabase/catalogo.sql). Desde entonces sale lo nuestro, pero antes de contestar se compara
// con lo del proveedor: si ha cambiado algo (notas, episodios, fechas…) va lo nuevo y se actualiza lo guardado. Si el proveedor falla
// o tarda más de WAIT, va lo nuestro y se actualiza después de contestar.
//
// GET ?sec=tmdb&type=all|movie|tv&q=…&p=…  buscar: catálogo propio + TMDB, en una sola lista → { results, total_pages }
// GET ?sec=games|books&q=…                 buscar: catálogo propio + las funciones games y books → […fichas cortas…]
// GET ?sec=api&path=/movie/603&…           cualquier otra consulta a TMDB de las que hacen la web y la app
// GET ?sec=imdb&id=tt0133093               nota de IMDb (OMDb)
// POST { img: ["image.tmdb.org/t/p/w342/….jpg"…] }  imágenes que se han enseñado y aún no eran nuestras: se copian al almacén
// Todo contesta { d: los datos, img: las imágenes de esos datos que ya están en nuestro almacén (covers) }.
//
// Claves (Supabase → Edge Functions → Secrets): TMDB_KEY y, para las notas de IMDb, OMDB_KEY. Sin ellas esa parte contesta 503 y la
// web y la app preguntan directamente al proveedor.
import { createClient } from "jsr:@supabase/supabase-js@2";

const SB = Deno.env.get("SUPABASE_URL") ?? "";
const db = createClient(SB, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "-", { auth: { persistSession: false } });
const TMDB = Deno.env.get("TMDB_API") ?? "https://api.themoviedb.org/3";
const TMDB_KEY = (Deno.env.get("TMDB_KEY") ?? "").trim(), OMDB_KEY = (Deno.env.get("OMDB_KEY") ?? "").trim();
/** Un error del proveedor, con su código */
class Fail extends Error { constructor(public status: number, m: string) { super(m); } }

const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
};
const json = (d: unknown, status = 200, maxAge = 0) =>
  new Response(JSON.stringify(d), {
    status,
    headers: { ...CORS, "Content-Type": "application/json; charset=utf-8", ...(maxAge ? { "Cache-Control": `public, max-age=${maxAge}` } : {}) },
  });
const MIN = 60 * 1000, DAY = 24 * 60 * MIN;
const WAIT = 2500;        // lo que se espera al proveedor cuando ya tenemos copia
const MAX = 170 * DAY;    // TMDB no deja usar copias de más de seis meses
/** Trabajo para después de contestar: quien busca no lo espera */
function later(p: Promise<unknown>) {
  const q = p.catch((e) => console.error("después", e));
  (globalThis as any).EdgeRuntime?.waitUntil?.(q);
}
const VER = 1;
const norm = (s: unknown) => String(s ?? "").toLowerCase().normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/[^a-z0-9]+/g, " ").trim();

type Item = Record<string, any>;
type Hit = { key: string; tier: number; pop: number; data: Item };

/* ---------------- Lo nuestro ---------------- */

async function ours(q: string, kinds: string): Promise<Hit[]> {
  if (!norm(q)) return [];
  try {
    const { data, error } = await db.rpc("catalog_search", { q, kinds, lim: 30 });
    if (error) throw error;
    return (data ?? []) as Hit[];
  } catch (e) { console.error("catalogo", e); return []; }   // sin catálogo se sigue con el proveedor
}

/** El mismo texto para los mismos datos (jsonb no conserva el orden de las claves) */
const canon = (x: any): string => Array.isArray(x) ? `[${x.map(canon)}]`
  : x && typeof x === "object" ? `{${Object.keys(x).filter((k) => x[k] !== undefined).sort().map((k) => JSON.stringify(k) + ":" + canon(x[k]))}}` : JSON.stringify(x) ?? "null";

type Opt<T> = { empty?: (d: T) => boolean; every?: number; feed?: (d: T) => Item[] };
/** Lo guardado, comparado antes con el proveedor. every: comprobado hace menos de esto, no se vuelve a preguntar.
 *  empty: respuesta vacía, que nunca borra lo que ya había. feed: títulos que lleva dentro, para el catálogo */
async function remember<T>(key: string, source: string, ask: () => Promise<T>, { empty = () => false, every = 10 * MIN, feed }: Opt<T> = {}): Promise<T> {
  let have: { data: T; age: number } | null = null;
  try {
    const { data } = await db.from("media").select("data,fetched_at").eq("key", key).maybeSingle();
    if (data) have = { data: data.data as T, age: Date.now() - new Date(data.fetched_at).getTime() };
  } catch { /* sin copia */ }
  if (have && have.age > MAX) have = null;
  if (have && have.age < every) return have.data;
  const old = have && !empty(have.data) ? have : null;
  const fresh = ask().then((d) => {
    if (old && empty(d)) return old.data;
    later(save(key, source, d, old, feed));
    return d;
  });
  if (!old) return await fresh;
  let t: ReturnType<typeof setTimeout> | undefined;
  const now = await Promise.race([fresh.catch((e) => { console.error(key, e?.message ?? e); return null; }), new Promise<null>((r) => { t = setTimeout(() => r(null), WAIT); })]);
  clearTimeout(t);
  if (now !== null) return now;
  later(fresh);
  return old.data;
}
async function save<T>(key: string, source: string, d: T, old: { data: T; age: number } | null, feed?: (d: T) => Item[]) {
  const at = new Date().toISOString();
  // Igual que antes: solo se apunta que sigue al día (una vez al día se reescribe, para que el catálogo también lo sepa)
  if (old && old.age < DAY && canon(old.data) === canon(d)) { await db.from("media").update({ fetched_at: at }).eq("key", key); return; }
  const { error } = await db.from("media").upsert({ key, kind: "query", source, data: d, fetched_at: at });
  if (error) throw error;
  const items = feed?.(d) ?? [];
  if (items.length) { const r = await db.rpc("catalog_put", { items }); if (r.error) throw r.error; }
  if (Math.random() < 0.02) await clean();
}

/* ---------------- El proveedor ---------------- */

async function ask(path: string, params: Record<string, string>): Promise<any> {
  const u = new URL(TMDB + path);
  for (const [k, v] of Object.entries(params)) u.searchParams.set(k, v);
  const h: Record<string, string> = { Accept: "application/json" };
  if (TMDB_KEY.length > 60) h.Authorization = "Bearer " + TMDB_KEY; else u.searchParams.set("api_key", TMDB_KEY);
  const r = await fetch(u, { headers: h, signal: AbortSignal.timeout(7000) });
  if (!r.ok) { await r.body?.cancel(); throw new Fail(r.status, "tmdb " + r.status); }
  return await r.json();
}
const pick = (x: Item, l: string[]) => { const o: Item = {}; for (const f of l) if (x?.[f] !== undefined) o[f] = x[f]; return o; };
const list = (l: any, f: string[]) => Array.isArray(l) ? l.map((x) => pick(x, f)) : undefined;
/** Lo que usan la web y la app de cada título en una lista */
const FIELDS = ["id", "media_type", "title", "name", "original_title", "original_name", "original_language", "release_date", "first_air_date",
  "genre_ids", "overview", "poster_path", "backdrop_path", "vote_average", "vote_count", "popularity"];
/** Títulos de una lista; mt: de qué son cuando TMDB no lo dice */
const titles = (l: any, mt?: string, more: string[] = []): Item[] | undefined => Array.isArray(l) ? l.map((x) => ({ ...pick(x, [...FIELDS, ...more]), ...(x.media_type || !mt ? {} : { media_type: mt }) })) : undefined;
const isTitle = (x: Item) => x.media_type === "movie" || x.media_type === "tv";

async function tmdb(type: string, q: string, p: number): Promise<{ results: Item[]; total_pages: number }> {
  return await remember(`q:tmdb:v${VER}:${type}:${p}:${q}`, "tmdb", async () => {
    const d = await ask(`/search/${type === "all" ? "multi" : type}`, { language: "es-ES", query: q, page: String(p), include_adult: "false" });
    return { results: (titles(d.results, type === "all" ? undefined : type) ?? []).filter(isTitle), total_pages: d.total_pages ?? 1 };
  }, { empty: (d) => !d.results?.length });
}

/** Las consultas a TMDB que hacen la web y la app; ninguna más */
const PATHS = /^\/(genre\/(movie|tv)\/list|trending\/all\/week|(movie|tv)\/popular|movie\/upcoming|discover\/(movie|tv)|search\/(multi|movie|tv)|(movie|tv)\/\d{1,9}(\/(external_ids|recommendations|watch\/providers))?|tv\/\d{1,9}\/season\/\d{1,4}|collection\/\d{1,9}|person\/\d{1,9}|find\/(tt)?\d{1,10}|watch\/providers\/(movie|tv))$/;
const REGION = "ES";
/** Quita lo que no se enseña en ningún sitio: las fichas enteras ocupan diez veces más */
function trim(path: string, d: Item): Item {
  const mt = path.match(/^\/(movie|tv)\//)?.[1] ?? path.match(/^\/(?:discover|search)\/(movie|tv)$/)?.[1];
  const prov = (x: any) => x?.results && !Array.isArray(x.results) ? { results: x.results[REGION] ? { [REGION]: x.results[REGION] } : {} } : x;
  if (path.startsWith("/watch/providers/")) {
    return { results: (d.results ?? []).map((x: Item) => ({ ...pick(x, ["provider_id", "provider_name", "logo_path", "display_priority"]), display_priorities: pick(x.display_priorities ?? {}, [REGION]) })) };
  }
  if (path.endsWith("/watch/providers")) return prov(d);
  if (path.includes("/season/")) return { ...pick(d, ["id", "name", "season_number", "air_date"]), episodes: list(d.episodes, ["id", "episode_number", "season_number", "name", "air_date", "runtime", "overview", "still_path"]) ?? [] };
  if (path.startsWith("/find/")) {
    return { movie_results: titles(d.movie_results, "movie") ?? [], tv_results: titles(d.tv_results, "tv") ?? [], tv_episode_results: list(d.tv_episode_results, ["id", "show_id", "season_number", "episode_number", "name"]) ?? [] };
  }
  if (Array.isArray(d.results)) return { page: d.page, results: titles(d.results, mt), total_pages: d.total_pages ?? 1 };
  if (path.startsWith("/collection/")) return { ...d, parts: titles(d.parts, "movie") };
  const { production_companies: _a, production_countries: _b, spoken_languages: _c, networks: _d, also_known_as: _e, ...o } = d;
  if (o.created_by) o.created_by = list(o.created_by, ["id", "name"]);
  if (o.seasons) o.seasons = list(o.seasons, ["season_number", "episode_count", "name", "air_date", "poster_path"]);
  if (o.credits) o.credits = { cast: list((o.credits.cast ?? []).slice(0, 20), ["id", "name", "character", "profile_path"]), crew: list((o.credits.crew ?? []).filter((c: Item) => c.job === "Director"), ["id", "name", "job"]) };
  if (o.videos) o.videos = { results: list((o.videos.results ?? []).filter((v: Item) => v.site === "YouTube" && (v.type === "Trailer" || v.type === "Teaser")).slice(0, 20), ["key", "site", "type", "iso_639_1", "name"]) };
  if (o.similar) o.similar = { results: titles(o.similar.results, mt) ?? [] };
  if (o["watch/providers"]) o["watch/providers"] = prov(o["watch/providers"]);
  if (o.combined_credits) o.combined_credits = { cast: titles(o.combined_credits.cast, undefined, ["character", "episode_count"]), crew: titles(o.combined_credits.crew, undefined, ["job", "department", "episode_count"]) };
  return o;
}
/** Los títulos que vienen dentro de una ficha, para el catálogo (las listas ya las recoge la base de datos) */
function inside(path: string, d: Item): Item[] {
  const mt = path.match(/^\/(movie|tv)\/\d+$/)?.[1];
  const self = mt && d.id ? [{ ...pick(d, FIELDS), media_type: mt, genre_ids: (d.genres ?? []).map((g: Item) => g.id) }] : [];
  return [...self, ...(d.similar?.results ?? []), ...(d.parts ?? []), ...(d.combined_credits?.cast ?? []), ...(d.combined_credits?.crew ?? []), ...(d.movie_results ?? []), ...(d.tv_results ?? [])].filter(isTitle);
}
async function api(path: string, u: URLSearchParams): Promise<Item> {
  const params: Record<string, string> = {};
  for (const [k, v] of [...u].sort((a, b) => a[0] < b[0] ? -1 : 1)) if (!["sec", "path", "api_key", "session_id", "guest_session_id"].includes(k) && /^[a-z_]{2,40}(\.(gte|lte))?$/.test(k) && v.length <= 200) params[k] = v;
  params.language ??= "es-ES";
  const key = `q:api:v${VER}:${path}?${Object.entries(params).map(([k, v]) => `${k}=${v}`).join("&")}`.slice(0, 900);
  return await remember(key, "tmdb", async () => trim(path, await ask(path, params)), { empty: (d) => Array.isArray(d.results) && !d.results.length, feed: (d) => inside(path, d) });
}
/** Nota de IMDb. OMDb da mil consultas al día para todos, así que cada título se comprueba cada tres días */
async function imdb(id: string): Promise<Item> {
  return await remember(`q:imdb:v${VER}:${id}`, "omdb", async () => {
    const r = await fetch(`https://www.omdbapi.com/?i=${id}&apikey=${encodeURIComponent(OMDB_KEY)}`, { signal: AbortSignal.timeout(7000) }), d = await r.json();
    if (d.Response !== "True" && !/not found|incorrect/i.test(d.Error ?? "")) throw new Fail(r.status === 200 ? 502 : r.status, "omdb: " + String(d.Error ?? r.status).slice(0, 60));
    return pick(d, ["Response", "Error", "imdbRating", "imdbVotes"]);
  }, { every: 3 * DAY, empty: (d) => d.Response !== "True" });
}
/** Juegos y libros: su propia función, que ya consulta y ordena */
async function sibling(sec: string, q: string): Promise<Item[]> {
  return await remember(`q:search:v${VER}:${sec}:${q}`, sec, async () => {
    const r = await fetch(`${SB}/functions/v1/${sec}?op=search&q=${encodeURIComponent(q)}`, { signal: AbortSignal.timeout(14000) });
    if (!r.ok) throw new Error(`${sec} ${r.status}`);
    const l = await r.json();
    return (Array.isArray(l) ? l : []) as Item[];
  }, { empty: (l) => !l.length });
}

/* ---------------- Las imágenes ---------------- */

// En el almacén cada imagen se llama como su dirección sin el https://, así la web y la app saben cuál es sin preguntar.
// Solo se copian las que se enseñan, y solo de los proveedores.
const SRC = [
  /^image\.tmdb\.org\/t\/p\/w(92|154|185|342|500|780|1280)\/[\w-]{5,80}\.(jpg|png)$/,
  /^images\.igdb\.com\/igdb\/image\/upload\/t_\w{3,30}\/\w{3,40}\.(jpg|png|webp)$/,
  /^covers\.openlibrary\.org\/b\/(id|olid|isbn)\/[\w-]{1,40}\.jpg$/,
  /^s4\.anilist\.co\/file\/anilistcdn\/(?:[\w-]+\/){1,6}[\w-]{1,80}\.(jpg|png|webp)$/,
];
const HOST = /^https:\/\/(image\.tmdb\.org|images\.igdb\.com|covers\.openlibrary\.org|s4\.anilist\.co)\//;
const IMG_FROM = Deno.env.get("IMG_FROM") ?? "https://";   // solo cambia en las pruebas
const store = () => db.storage.from("covers");
/** En los datos de TMDB viene «/abc.jpg», sin tamaño; en los demás, la dirección entera */
const pathOf = (src: string) => src.startsWith("image.tmdb.org/") ? src.slice(src.lastIndexOf("/")) : src;
function paths(x: any, out = new Set<string>()): Set<string> {
  if (typeof x === "string") { if (/^\/[\w-]+\.(jpg|png)$/.test(x)) out.add(x); else if (HOST.test(x)) out.add(pathOf(x.slice(8))); }
  else if (x && typeof x === "object") for (const v of Object.values(x)) paths(v, out);
  return out;
}
/** De las imágenes que llevan estos datos, las que ya son nuestras */
async function reply(d: unknown, maxAge = 60): Promise<Response> {
  let img: string[] = [];
  try {
    const l = [...paths(d)].slice(0, 1000);
    if (l.length) { const { data, error } = await db.rpc("pics_of", { paths: l }); if (error) throw error; img = (data ?? []) as string[]; }
  } catch (e) { console.error("imágenes", e); }
  return json({ d, img }, 200, maxAge);
}
async function copy(src: string) {
  const r = await fetch(IMG_FROM + src, { signal: AbortSignal.timeout(15000) }), type = (r.headers.get("content-type") ?? "").split(";")[0];
  if (!r.ok || !["image/jpeg", "image/png", "image/webp"].includes(type)) { await r.body?.cancel(); return; }
  const b = await r.arrayBuffer();
  if (b.byteLength < 200 || b.byteLength > 1048576) return;
  const up = await store().upload(src, b, { contentType: type, cacheControl: "2592000", upsert: true });
  if (up.error) throw up.error;
  const { error } = await db.from("pics").upsert({ src, path: pathOf(src), size: b.byteLength, at: new Date().toISOString() });
  if (error) throw error;
}
/** Borra lo que TMDB ya no deja guardar. Devuelve si caben más imágenes */
async function clean(): Promise<boolean> {
  const { data, error } = await db.rpc("media_clean");
  if (error) throw error;
  const st = (data ?? [])[0] as { room: boolean; old: string[] } | undefined;
  if (st?.old?.length) { const r = await store().remove(st.old); if (!r.error) await db.from("pics").delete().in("src", st.old); }
  return !!st?.room;
}
/** Imágenes que se acaban de enseñar: contesta cuáles ya eran nuestras y copia las demás */
async function shown(l: unknown): Promise<Response> {
  const src = [...new Set(Array.isArray(l) ? l.filter((x) => typeof x === "string" && x.length < 200 && SRC.some((r) => r.test(x))) as string[] : [])].slice(0, 80);
  if (!src.length) return json({ d: null, img: [] });
  const { data, error } = await db.rpc("pics_of", { paths: src.map(pathOf) });
  if (error) throw error;
  const have = new Set((data ?? []) as string[]), q = src.filter((s) => !have.has(s));
  if (q.length) later((async () => {
    if (!await clean()) return;   // almacén lleno: se siguen viendo desde el proveedor
    await Promise.all(Array.from({ length: 6 }, async () => { for (let s = q.shift(); s; s = q.shift()) await copy(s).catch((e) => console.error("imagen", e?.message ?? e)); }));
  })());
  return json({ d: null, img: src.filter((s) => have.has(s)) });
}

/* ---------------- La mezcla ---------------- */

const keyOf = (x: Item) => x.key ?? (x.media_type === "movie" ? "m" : "t") + x.id;
const titleOf = (x: Item) => norm(x.title ?? x.name);
const popOf = (x: Item) => x.media_type ? (x.vote_count ?? 0) + 20 * (x.popularity ?? 0) : (x.votes ?? 0);
/** Cuánto vale un resultado: lo que se parece el título a lo buscado y, después, lo conocido que es */
const SCORE = [4, 2.5, 1.5, 0];
const score = (tier: number, pop: number) => SCORE[tier] + Math.log10(1 + Math.max(0, pop));
function tierOf(x: Item, qn: string): number {
  const names = [titleOf(x), norm(x.original_title ?? x.original_name)].filter(Boolean), all = [...names, norm(x.author)].join(" ");
  if (names.includes(qn)) return 0;
  if (names.some((n) => n.startsWith(qn))) return 1;
  return qn.split(" ").every((w) => (" " + all).includes(" " + w)) ? 2 : 3;
}
/** El orden del proveedor no se toca: lo nuestro que no trae entra delante del primer resultado que encaje peor */
function merge(theirs: Item[], mine: Hit[], q: string): Item[] {
  const qn = norm(q), have = new Set(theirs.map(keyOf));
  let extra = mine.filter((h) => h.tier < 3 && !have.has(h.key));
  if (theirs.some((x) => /^[bc]/.test(x.key ?? "")) || mine.some((h) => /^[bc]/.test(h.key))) {
    // Libros: fuera los tomos sueltos de una serie que ya sale entera y los títulos repetidos
    const pool = [...theirs, ...extra.map((h) => h.data)];
    const series = pool.filter((x) => x.key?.[0] === "c").map(titleOf).filter((t) => t.length > 3), seen = new Set(theirs.filter((x) => x.key?.[0] === "b").map(titleOf));
    extra = extra.filter((h) => { if (h.key[0] !== "b") return true; const t = titleOf(h.data); if (seen.has(t) || series.some((s) => t !== s && t.startsWith(s + " "))) return false; seen.add(t); return true; });
  }
  const out = theirs.map((x) => ({ x, s: score(tierOf(x, qn), popOf(x)) }));
  for (const h of extra.slice(0, 12)) {
    const s = score(h.tier, h.pop); let i = out.findIndex((o) => o.s < s); if (i < 0) i = out.length;
    out.splice(i, 0, { x: h.data, s });
  }
  // Casi nada: puede ser una errata («intersetlar»), así que valen los títulos nuestros que se parecen
  if (out.length < 3) { const k = new Set(out.map((o) => keyOf(o.x))); for (const h of mine.filter((h) => h.tier === 3 && !k.has(h.key)).slice(0, 9)) out.push({ x: h.data, s: 0 }); }
  return out.map((o) => o.x);
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: CORS });
  const u = new URL(req.url), sec = u.searchParams.get("sec") ?? "";
  try {
    if (req.method === "POST") return await shown((await req.json().catch(() => null))?.img);
    if (sec === "ping") { const { error } = await db.rpc("catalog_search", { q: "ping", kinds: "m", lim: 1 }); return json({ catalogo: !error, tmdb: !!TMDB_KEY, omdb: !!OMDB_KEY }); }
    if (!["tmdb", "api", "imdb", "games", "books"].includes(sec)) return json({ error: "sec" }, 400);
    if (sec === "imdb" ? !OMDB_KEY : (sec === "tmdb" || sec === "api") && !TMDB_KEY) return json({ error: "sin_claves" }, 503);
    if (sec === "imdb") { const id = u.searchParams.get("id") ?? ""; return /^tt\d{5,10}$/.test(id) ? await reply(await imdb(id)) : json({ error: "id" }, 400); }
    if (sec === "api") { const path = u.searchParams.get("path") ?? ""; return PATHS.test(path) ? await reply(await api(path, u.searchParams)) : json({ error: "path" }, 400); }

    const q = (u.searchParams.get("q") ?? "").toLowerCase().replace(/\s+/g, " ").trim().slice(0, 80);
    const t = u.searchParams.get("type") ?? "all", type = ["movie", "tv"].includes(t) ? t : "all";
    const p = Math.min(500, Math.max(1, parseInt(u.searchParams.get("p") ?? "1", 10) || 1));
    if (q.length < (sec === "tmdb" ? 1 : 2)) return json({ d: sec === "tmdb" ? { results: [], total_pages: 1 } : [], img: [] });
    if (sec === "tmdb" && p > 1) return await reply(await tmdb(type, q, p));   // lo nuestro ya salió en la primera página
    let fail: unknown = null;
    const bad = (e: unknown) => { fail = e; return null; };
    if (sec === "tmdb") {
      const [d, mine] = await Promise.all([tmdb(type, q, 1).catch(bad), ours(q, type === "movie" ? "m" : type === "tv" ? "t" : "mt")]);
      const results = merge(d?.results ?? [], mine, q);
      if (fail && !results.length) throw fail;
      return await reply({ results, total_pages: d?.total_pages ?? 1 }, fail ? 0 : 60);
    }
    const [l, mine] = await Promise.all([sibling(sec, q).catch(bad), ours(q, sec === "games" ? "g" : "bc")]);
    const out = merge(l ?? [], mine, q).slice(0, 50);
    if (fail && !out.length) throw fail;
    return await reply(out, fail ? 0 : 60);
  } catch (e) {
    const st = e instanceof Fail ? e.status : 0;
    console.error(sec, (e as Error)?.message ?? e);
    if (st === 404) return json({ error: "no existe", status: 404 });      // el título no está en el proveedor: no es un fallo nuestro
    if (st === 401) return json({ error: "clave" }, 503);                  // nuestra clave no vale: que pregunten directamente
    return json({ error: String((e as Error)?.message ?? e) }, 502);
  }
});
