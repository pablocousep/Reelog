// LogEmAll · libros, manga, manhwa, manhua y novelas ligeras
// Libros: Open Library (con el título y la portada de la edición en español). Manga y demás: AniList, que tiene cada serie
// entera (no tomo a tomo). Sinopsis en español: Wikipedia en español (por Wikidata), MangaDex (muchas de manga están en
// español) y, si hay clave de DeepL (secreto DEEPL_KEY), la traducción. Cada ficha y cada lista se guardan en public.media.
//
// GET /functions/v1/books?op=home|search&q=…|browse&t=…&g=…&p=…|item&id=b123|c456|ping
// Claves: b + número de la obra de Open Library (OL123W) · c + identificador de AniList
import { createClient } from "jsr:@supabase/supabase-js@2";

const db = createClient(Deno.env.get("SUPABASE_URL") ?? "http://localhost", Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "-", { auth: { persistSession: false } });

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
/** Versión del formato: al cambiarla, lo guardado con el formato anterior se vuelve a pedir */
const VER = 1;
const TTL: Record<string, number> = { home: 12 * H, search: 24 * H, browse: 24 * H, item: 24 * H };

/* ---------------- Catálogo propio (public.media). Si la base de datos no responde, se sigue sin guardar ---------------- */

async function cached(key: string, maxAge: number): Promise<any | null> {
  try {
    const { data } = await db.from("media").select("data,fetched_at").eq("key", key).maybeSingle();
    if (!data) return null;
    if (Date.now() - new Date(data.fetched_at).getTime() > maxAge) return null;
    return data.data;
  } catch { return null; }
}
async function keep(key: string, kind: string, source: string, data: unknown) {
  try { await db.from("media").upsert({ key, kind, source, data, fetched_at: new Date().toISOString() }); } catch { /* sin guardar */ }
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

/* ---------------- Utilidades ---------------- */

const UA = { "User-Agent": "LogEmAll/1.0 (https://reelog.netlify.app)" };
async function getJson(url: string, ms = 8000): Promise<any> {
  const r = await fetch(url, { headers: { ...UA, Accept: "application/json" }, signal: AbortSignal.timeout(ms) });
  if (!r.ok) throw new Error(`${r.status} ${new URL(url).host}`);
  return await r.json();
}
const norm = (s: string) => s.toLowerCase().normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/[^a-z0-9]+/g, " ").trim();
const WORDS_ES = new Set("el la los las de del que y en un una es con por para su sus al se lo como más tu te le les este esta".split(" "));
const WORDS_EN = new Set("the and of to in is with for your you an as on its it this that are be from by".split(" "));
function isSpanish(t: string): boolean {
  let es = 0, en = 0;
  for (const w of t.toLowerCase().match(/[a-záéíóúñü]+/g) ?? []) { if (WORDS_ES.has(w)) es++; if (WORDS_EN.has(w)) en++; }
  return es >= 3 && es > en * 1.5;
}
const unhtml = (s: string) => s.replace(/<br\s*\/?>/gi, "\n").replace(/<[^>]+>/g, "").replace(/&quot;/g, '"').replace(/&#0?39;|&apos;/g, "'")
  .replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/&nbsp;/g, " ").replace(/&amp;/g, "&").replace(/[ \t]+\n/g, "\n").replace(/\n{3,}/g, "\n\n").trim();
/** Quita la nota de la fuente («(Source: …)») y los enlaces en markdown que traen algunas sinopsis */
const clean = (s: string) => unhtml(s).replace(/\[([^\]]+)\]\([^)]+\)/g, "$1").replace(/\n*[([]\s*(source|fuente)[^)\]]*[)\]]\s*$/i, "")
  .replace(/\n*-{3,}[\s\S]*$/, "").trim();
const cy = () => new Date().getUTCFullYear();

/* ---------------- Géneros (en español), con su tema en Open Library y su género en AniList ---------------- */

const GEN: Record<string, { ol?: string; al?: string }> = {
  "Fantasía": { ol: "fantasy", al: "Fantasy" },
  "Ciencia ficción": { ol: "science_fiction", al: "Sci-Fi" },
  "Romance": { ol: "romance", al: "Romance" },
  "Misterio": { ol: "(mystery OR detective_and_mystery_stories)", al: "Mystery" },
  "Thriller": { ol: "(thriller OR suspense)", al: "Thriller" },
  "Terror": { ol: "horror", al: "Horror" },
  "Aventura": { ol: "(adventure OR adventure_stories)", al: "Adventure" },
  "Acción": { al: "Action" },
  "Comedia": { ol: "humor", al: "Comedy" },
  "Drama": { al: "Drama" },
  "Psicológico": { al: "Psychological" },
  "Sobrenatural": { ol: "supernatural", al: "Supernatural" },
  "Deportes": { ol: "sports", al: "Sports" },
  "Recuentos de la vida": { al: "Slice of Life" },
  "Histórica": { ol: "historical_fiction" },
  "Juvenil": { ol: "young_adult_fiction" },
  "Clásicos": { ol: "classics" },
  "Biografía": { ol: "(biography OR autobiography)" },
  "Historia": { ol: "history" },
  "Autoayuda": { ol: "self-help" },
  "Poesía": { ol: "poetry" },
  "Filosofía": { ol: "philosophy" },
};
const AL_GEN: Record<string, string> = Object.fromEntries(Object.entries(GEN).filter(([, v]) => v.al).map(([k, v]) => [v.al!, k]));
AL_GEN["Mahou Shoujo"] = "Fantasía"; AL_GEN["Mecha"] = "Ciencia ficción"; AL_GEN["Music"] = "Música"; AL_GEN["Ecchi"] = "Ecchi";
/** Los temas de Open Library son libres: se buscan palabras */
const OL_GEN: [RegExp, string][] = [
  [/fantas/i, "Fantasía"], [/science fiction|ciencia ficci/i, "Ciencia ficción"], [/romance|love stories|novela rom/i, "Romance"],
  [/myster|detective|polic/i, "Misterio"], [/thriller|suspense/i, "Thriller"], [/horror|terror/i, "Terror"], [/adventure|aventura/i, "Aventura"],
  [/humor|comedy|humorous/i, "Comedia"], [/historical fiction|novela hist/i, "Histórica"], [/young adult|juvenil/i, "Juvenil"],
  [/classic/i, "Clásicos"], [/biograph/i, "Biografía"], [/self-help|autoayuda/i, "Autoayuda"], [/poetry|poes/i, "Poesía"],
  [/philosoph|filosof/i, "Filosofía"], [/^history|historia$/i, "Historia"], [/drama/i, "Drama"], [/supernatural|sobrenatural/i, "Sobrenatural"],
];
function olGenres(subj: string[]): string[] {
  const out: string[] = [];
  for (const s of subj.slice(0, 60)) for (const [re, g] of OL_GEN) if (re.test(s) && !out.includes(g)) out.push(g);
  return out.slice(0, 6);
}

/* ---------------- Open Library (libros) ---------------- */

const OL_F = "key,title,author_name,author_key,cover_i,first_publish_year,number_of_pages_median,ratings_average,ratings_count,readinglog_count,subject," +
  "editions,editions.key,editions.title,editions.cover_i,editions.language,editions.publisher";
const cover = (id?: number, size = "L") => (id ? `https://covers.openlibrary.org/b/id/${id}-${size}.jpg` : null);
/** «Dune / Dune», «Hijos de Dune/Children of Dune», «Alchemised (Spanish Edition)»: solo el título en español */
function olTitle(t: string): string {
  let x = (t ?? "").replace(/\s+/g, " ").replace(/\s*[([](spanish edition|edici[oó]n en espa[nñ]ol|spanish)[)\]]/gi, "").trim();
  const parts = x.split(/\s*\/\s*/);
  if (parts.length > 1 && parts[0].length > 1 && /[a-z]/i.test(parts[1] ?? "")) x = parts[0];
  return x.trim();
}
/** Título en nuestro alfabeto (fuera los que están en coreano, japonés…, aunque lleven «(novel)») */
const latin = (t: string) => { const all = t.match(/\p{L}/gu)?.length ?? 0, lat = t.match(/\p{Script=Latin}/gu)?.length ?? 0; return all > 0 && lat / all >= 0.6; };
function olSlim(d: any) {
  const id = /OL(\d+)W/.exec(d.key ?? "")?.[1];
  if (!id) return null;
  const e = d.editions?.docs?.[0] ?? {};
  const spa = (e.language ?? []).includes("spa");
  const rc = d.ratings_count ?? 0;
  return {
    key: "b" + id, type: "libro", title: olTitle((spa ? e.title : null) ?? d.title ?? e.title ?? ""), year: d.first_publish_year ? String(d.first_publish_year) : "",
    poster: cover((spa ? e.cover_i : null) ?? d.cover_i ?? e.cover_i), author: (d.author_name ?? []).slice(0, 2).join(", "),
    pages: d.number_of_pages_median ?? 0, genres: olGenres(d.subject ?? []),
    rating: rc >= 5 && d.ratings_average ? Math.round(d.ratings_average * 20) / 10 : 0, votes: d.readinglog_count ?? 0,
  };
}
/** Lo que solo hace falta en la ficha completa: la editorial de la edición en español y el autor (para «Más de…») */
const olExtra = (d: any) => {
  const e = d.editions?.docs?.[0] ?? {};
  return { publisher: (e.language ?? []).includes("spa") ? String((e.publisher ?? [])[0] ?? "") : "", authorKey: String(d.author_key?.[0] ?? "") };
};
async function olSearch(q: string, opts: Record<string, string | number> = {}): Promise<any[]> {
  const u = new URL("https://openlibrary.org/search.json");
  u.searchParams.set("q", q); u.searchParams.set("lang", "es"); u.searchParams.set("fields", OL_F);
  for (const [k, v] of Object.entries(opts)) u.searchParams.set(k, String(v));
  const d = await getJson(u.toString(), 12000);
  return (d.docs ?? []).map((x: any) => { const o = olSlim(x); return o ? Object.assign(o, { _x: olExtra(x) }) : null; })
    .filter((x: any) => x && x.poster && x.title && latin(x.title));
}
const noX = (l: any[]) => l.map(({ _x, ...o }) => o);
/** Quita las obras repetidas (mismo título y autor) y los libros para colorear y demás de una serie de manga */
function olDedup(l: any[]): any[] {
  const seen = new Set<string>();
  return noX(l).filter((x) => { const k = norm(x.title) + "|" + norm(x.author.split(",")[0] ?? ""); if (seen.has(k)) return false; seen.add(k); return !/coloring book|libro para colorear/i.test(x.title); });
}

/* ---------------- AniList (manga, manhwa, manhua, novelas ligeras) ---------------- */

const AL_SLIM = "id title{romaji english native} synonyms format countryOfOrigin chapters volumes status startDate{year month day} genres averageScore popularity isAdult " +
  "coverImage{extraLarge large} bannerImage staff(perPage:4,sort:RELEVANCE){edges{role node{name{full}}}}";
async function anilist(query: string, variables: Record<string, unknown> = {}): Promise<any> {
  const r = await fetch("https://graphql.anilist.co", {
    method: "POST", signal: AbortSignal.timeout(9000),
    headers: { ...UA, "Content-Type": "application/json", Accept: "application/json" },
    body: JSON.stringify({ query, variables }),
  });
  if (!r.ok) throw new Error("anilist " + r.status);
  const d = await r.json();
  if (d.errors?.length) throw new Error("anilist " + d.errors[0].message);
  return d.data;
}
const STATUS: Record<string, string> = { RELEASING: "En publicación", FINISHED: "Finalizado", HIATUS: "En pausa", CANCELLED: "Cancelado", NOT_YET_RELEASED: "Próximamente" };
function alType(m: any): string {
  if (m.format === "NOVEL") return "novela ligera";
  return m.countryOfOrigin === "KR" ? "manhwa" : m.countryOfOrigin === "CN" || m.countryOfOrigin === "TW" ? "manhua" : "manga";
}
function alAuthors(m: any): string {
  const ed = (m.staff?.edges ?? []).filter((e: any) => /story|art|original|author/i.test(e.role ?? "") && !/assist|letter|transl|touch/i.test(e.role ?? ""));
  return [...new Set(ed.map((e: any) => e.node?.name?.full).filter(Boolean))].slice(0, 2).join(", ");
}
function alSlim(m: any) {
  if (!m?.id || m.isAdult) return null;
  return {
    key: "c" + m.id, type: alType(m), title: m.title?.english || m.title?.romaji || m.title?.native || "",
    year: m.startDate?.year ? String(m.startDate.year) : "", poster: m.coverImage?.extraLarge ?? m.coverImage?.large ?? null,
    backdrop: m.bannerImage ?? null, author: alAuthors(m), chapters: m.chapters ?? 0, volumes: m.volumes ?? 0, status: STATUS[m.status] ?? "",
    genres: [...new Set((m.genres ?? []).map((g: string) => AL_GEN[g]).filter(Boolean))].slice(0, 6),
    rating: m.averageScore ? m.averageScore / 10 : 0, votes: m.popularity ?? 0,
  };
}
const alList = (p: any) => (p?.media ?? []).map(alSlim).filter((x: any) => x && x.poster);
/** Filtro de AniList según el tipo: manga (Japón), manhwa (Corea), manhua (China y Taiwán) o novela ligera */
function alArgs(t: string): string {
  if (t === "manga") return "format_in:[MANGA,ONE_SHOT],countryOfOrigin:JP";
  if (t === "manhwa") return "format_in:[MANGA,ONE_SHOT],countryOfOrigin:KR";
  if (t === "manhua") return "format_in:[MANGA,ONE_SHOT],countryOfOrigin:CN";
  if (t === "novela") return "format:NOVEL";
  return "format_in:[MANGA,ONE_SHOT,NOVEL]";
}

/* ---------------- Sinopsis en español ---------------- */

async function wikiSummary(title: string): Promise<{ text: string; url: string } | null> {
  const d = await getJson(`https://es.wikipedia.org/api/rest_v1/page/summary/${encodeURIComponent(title.replace(/ /g, "_"))}`);
  const text = (d.extract ?? "").replace(/ {2,}/g, " ").replace(/ ([,.])/g, "$1").trim();
  if (!text || d.type === "disambiguation" || text.length < 80) return null;
  return { text, url: d.content_urls?.desktop?.page ?? `https://es.wikipedia.org/wiki/${encodeURIComponent(title)}` };
}
/** Artículo de Wikipedia en español de la ficha de Wikidata con esa propiedad (P648 Open Library, P8731 AniList manga) */
async function wikiByProp(prop: string, val: string): Promise<{ text: string; url: string } | null> {
  try {
    const q = await getJson(`https://www.wikidata.org/w/api.php?action=query&list=search&srsearch=${encodeURIComponent(`haswbstatement:${prop}=${val}`)}&srlimit=1&format=json`);
    const id = q?.query?.search?.[0]?.title;
    if (!id) return null;
    const e = await getJson(`https://www.wikidata.org/w/api.php?action=wbgetentities&ids=${id}&props=sitelinks&sitefilter=eswiki&format=json`);
    const t = e?.entities?.[id]?.sitelinks?.eswiki?.title;
    return t ? await wikiSummary(t) : null;
  } catch { return null; }
}
/** Sin ficha en Wikidata: el artículo de Wikipedia en español con el título del libro que nombra al autor */
async function wikiSearch(title: string, author: string): Promise<{ text: string; url: string } | null> {
  const sur = norm(author.split(",")[0] ?? "").split(" ").filter((x) => x.length > 2).pop() ?? "";
  if (!title || !sur) return null;
  try {
    const q = await getJson(`https://es.wikipedia.org/w/api.php?action=query&list=search&srsearch=${encodeURIComponent(`${title} ${sur}`)}&srlimit=3&format=json`);
    const nt = norm(title);
    for (const r of q?.query?.search ?? []) {
      const t = norm(r.title ?? "").replace(/ novela$| libro$/, "");
      if (t !== nt && !t.startsWith(nt + " ")) continue;
      const w = await wikiSummary(r.title);
      if (w && norm(w.text).includes(sur)) return w;
    }
  } catch { /* sin artículo */ }
  return null;
}
async function deeplEs(text: string): Promise<string> {
  const key = Deno.env.get("DEEPL_KEY") ?? "";
  if (!key || !text) return "";
  try {
    const host = key.endsWith(":fx") ? "api-free.deepl.com" : "api.deepl.com";
    const r = await fetch(`https://${host}/v2/translate`, {
      method: "POST", signal: AbortSignal.timeout(8000),
      headers: { Authorization: `DeepL-Auth-Key ${key}`, "Content-Type": "application/json" },
      body: JSON.stringify({ text: [text.slice(0, 4000)], target_lang: "ES" }),
    });
    if (!r.ok) return "";
    return (await r.json())?.translations?.[0]?.text ?? "";
  } catch { return ""; }
}
/** La sinopsis en español de MangaDex: se busca por título y se coge la que enlaza con el mismo identificador de AniList */
async function mangadexEs(id: number, titles: string[]): Promise<{ text: string; title: string } | null> {
  for (const t of titles.filter(Boolean).slice(0, 2)) {
    try {
      const d = await getJson(`https://api.mangadex.org/manga?title=${encodeURIComponent(t)}&limit=10&contentRating[]=safe&contentRating[]=suggestive&contentRating[]=erotica`);
      const m = (d.data ?? []).find((x: any) => String(x.attributes?.links?.al ?? "") === String(id));
      if (!m) continue;
      const a = m.attributes, text = clean(a.description?.es ?? a.description?.["es-la"] ?? "");
      const alt = (a.altTitles ?? []).map((o: any) => o.es ?? o["es-la"]).find(Boolean) ?? "";
      return text.length >= 60 ? { text, title: alt } : null;
    } catch { /* siguiente título */ }
  }
  return null;
}

/* ---------------- Fichas completas ---------------- */

async function bookFull(id: string, mine?: any): Promise<any> {
  const [w, s] = await Promise.all([
    getJson(`https://openlibrary.org/works/OL${id}W.json`),
    olSearch(`key:/works/OL${id}W`, { limit: 1 }).catch(() => []),
  ]);
  if (!w || w.type?.key === "/type/redirect") {
    const to = /OL(\d+)W/.exec(w?.location ?? "")?.[1];
    if (to && to !== id) return await bookFull(to);
  }
  const base = s[0] ?? {
    key: "b" + id, type: "libro", title: w.title ?? "", year: (w.first_publish_date ?? "").match(/\d{4}/)?.[0] ?? "", poster: cover(w.covers?.[0]),
    author: "", pages: 0, genres: olGenres(w.subjects ?? []), rating: 0, votes: 0,
  };
  const { publisher, authorKey } = s[0]?._x ?? { publisher: "", authorKey: "" };
  delete (base as any)._x;
  const desc = clean(typeof w.description === "string" ? w.description : w.description?.value ?? "");
  let ov = { text: "", src: "", url: "" };
  if (desc && isSpanish(desc)) ov = { text: desc, src: "openlibrary", url: "" };
  else {
    const wk = await wikiByProp("P648", `OL${id}W`) ?? await wikiSearch(base.title, base.author);
    if (wk) ov = { text: wk.text, src: "wikipedia", url: wk.url };
    else if (desc) { const tr = mine?.ovSrc === "deepl" ? mine.overview : await deeplEs(desc); ov = tr ? { text: tr, src: "deepl", url: "" } : { text: desc, src: "openlibrary", url: "" }; }
  }
  let similar: any[] = [];
  if (authorKey) {
    try { similar = olDedup(await olSearch(`author_key:${authorKey}`, { sort: "readinglog", limit: 16 })).filter((x) => x.key !== "b" + id).slice(0, 12); } catch { /* sin más */ }
  }
  if (!base.genres?.length) base.genres = olGenres(w.subjects ?? []);
  return {
    ...base, full: true, v: VER, overview: ov.text, ovSrc: ov.src, ovUrl: ov.url, publisher, simT: base.author ? `Más de ${base.author.split(",")[0]}` : "Más del autor",
    similar, links: { openlibrary: `https://openlibrary.org/works/OL${id}W` },
  };
}
async function mangaFull(id: number, mine?: any) {
  const d = await anilist(`query($id:Int){Media(id:$id,type:MANGA){${AL_SLIM} description(asHtml:false) siteUrl
    externalLinks{site url type language} recommendations(perPage:12,sort:RATING_DESC){nodes{mediaRecommendation{${AL_SLIM}}}}}}`, { id });
  const m = d?.Media;
  if (!m) return null;
  const base = alSlim(m);
  if (!base) return null;
  const en = clean(m.description ?? "");
  let ov = { text: "", src: "", url: "" };
  const md = await mangadexEs(id, [m.title?.romaji, m.title?.english]);
  if (md) ov = { text: md.text, src: "mangadex", url: "" };
  else {
    const wk = await wikiByProp("P8731", String(id));
    if (wk) ov = { text: wk.text, src: "wikipedia", url: wk.url };
    else if (en) { const tr = mine?.ovSrc === "deepl" ? mine.overview : await deeplEs(en); ov = tr ? { text: tr, src: "deepl", url: "" } : { text: en, src: "anilist", url: "" }; }
  }
  // Dónde leerlo: las webs oficiales que enlaza AniList (en español o sin idioma)
  const read = (m.externalLinks ?? []).filter((l: any) => l?.url && /^https:\/\//.test(l.url) && (l.type === "STREAMING" || /official/i.test(l.site ?? "")) &&
    (!l.language || /spanish/i.test(l.language))).slice(0, 6).map((l: any) => ({ site: String(l.site ?? "").slice(0, 40), url: l.url }));
  const similar = (m.recommendations?.nodes ?? []).map((n: any) => alSlim(n.mediaRecommendation)).filter((x: any) => x && x.poster);
  return { ...base, full: true, v: VER, overview: ov.text, ovSrc: ov.src, ovUrl: ov.url, simT: "Si te gusta, te gustará", similar, read,
    links: { anilist: m.siteUrl ?? `https://anilist.co/manga/${id}` } };
}

/* ---------------- Listas ---------------- */

/** Inicio: un destacado con imagen grande y las filas de libros y manga (una sola consulta a AniList) */
async function home() {
  const q = (t: string, sort: string, n = 24) => `media(type:MANGA,isAdult:false,sort:${sort},${alArgs(t)}){${AL_SLIM}}`;
  const [al, pop, nov, cla] = await Promise.all([
    anilist(`query{trend:Page(perPage:24){${q("all", "TRENDING_DESC")}} manga:Page(perPage:24){${q("manga", "POPULARITY_DESC")}}
      manhwa:Page(perPage:24){${q("manhwa", "POPULARITY_DESC")}} manhua:Page(perPage:20){${q("manhua", "POPULARITY_DESC")}}
      novel:Page(perPage:20){${q("novela", "POPULARITY_DESC")}}}`).catch(() => ({})),
    olSearch("language:spa", { sort: "readinglog", limit: 40 }).then(olDedup).catch(() => []),
    olSearch(`language:spa first_publish_year:[${cy() - 2} TO ${cy()}]`, { sort: "readinglog", limit: 40 }).then(olDedup).catch(() => []),
    olSearch("language:spa subject_key:classics", { sort: "readinglog", limit: 30 }).then(olDedup).catch(() => []),
  ]);
  const trend = alList(al.trend), hero = trend.filter((x: any) => x.backdrop).slice(0, 3);
  return {
    hero,
    rails: [
      { id: "books", t: "Libros populares", l: pop.slice(0, 24) },
      { id: "trend", t: "Tendencias en manga", l: trend },
      { id: "new", t: "Novedades", l: nov.slice(0, 24) },
      { id: "manga", t: "Manga popular", l: alList(al.manga) },
      { id: "manhwa", t: "Manhwa popular", l: alList(al.manhwa) },
      { id: "classics", t: "Clásicos", l: cla.slice(0, 24) },
      { id: "novel", t: "Novelas ligeras", l: alList(al.novel) },
      { id: "manhua", t: "Manhua popular", l: alList(al.manhua) },
    ].filter((r) => r.l.length),
  };
}
/** Por tipo y género, página a página (Explorar del inicio con filtros) */
async function browse(t: string, g: string, p: number) {
  const gen = GEN[g];
  const wantOl = (t === "all" || t === "libro") && (!g || !!gen?.ol), wantAl = t !== "libro" && (!g || !!gen?.al);
  const [ol, al] = await Promise.all([
    wantOl ? olSearch(`language:spa${gen?.ol ? " subject_key:" + gen.ol : ""}`, { sort: "readinglog", limit: 24, page: p }).then(olDedup).catch(() => []) : [],
    wantAl ? anilist(`query($p:Int){Page(page:$p,perPage:24){media(type:MANGA,isAdult:false,sort:POPULARITY_DESC,${alArgs(t)}${gen?.al ? `,genre:"${gen.al}"` : ""}){${AL_SLIM}}}}`, { p })
      .then((d) => alList(d.Page)).catch(() => []) : [],
  ]);
  const out: any[] = [];
  for (let i = 0; i < Math.max(ol.length, al.length); i++) { if (ol[i]) out.push(ol[i]); if (al[i]) out.push(al[i]); }
  return out;
}
async function search(q: string) {
  const s = q.slice(0, 80);
  const [al, ol] = await Promise.all([
    anilist(`query($s:String){Page(perPage:20){media(type:MANGA,isAdult:false,search:$s,sort:[SEARCH_MATCH,POPULARITY_DESC]){${AL_SLIM}}}}`, { s }).then((d) => alList(d.Page)).catch(() => []),
    olSearch(s, { limit: 30 }).then(olDedup).catch(() => []),
  ]);
  const qn = norm(s), w = qn.split(" ").filter(Boolean), big = w.filter((y) => y.length >= 3);
  // Los tomos sueltos de un manga que ya sale entero («One Piece nº 01») sobran,
  // y los libros sin las palabras buscadas en el título o el autor (Open Library también busca en los temas)
  const series = al.map((x: any) => norm(x.title));
  const loose = ol.filter((x: any) => !series.some((t: string) => t.length > 3 && norm(x.title).startsWith(t) && norm(x.title) !== t));
  const words = (x: any, all: boolean) => { const t = norm(x.title + " " + x.author); return !big.length || (all ? big.every((y) => t.includes(y)) : big.some((y) => t.includes(y))); };
  let books = loose.filter((x: any) => words(x, true));
  if (!books.length && !al.length) books = loose.filter((x: any) => words(x, false));
  // Primero el título exacto, luego el que empieza así, luego el que tiene todas las palabras y al final lo demás (búsquedas por autor).
  // En cada grupo, los libros del más leído al menos, sin repetir título, alternando con el manga
  const tier = (x: any) => { const t = norm(x.title); return t === qn ? 0 : t.startsWith(qn + " ") ? 1 : w.every((y) => t.includes(y)) ? 2 : 3; };
  const seen = new Set<string>();
  books = books.map((x: any, i: number) => ({ x, i })).sort((a: any, b: any) => tier(a.x) - tier(b.x) || (b.x.votes ?? 0) - (a.x.votes ?? 0) || a.i - b.i)
    .map((o: any) => o.x).filter((x: any) => { const t = norm(x.title); if (seen.has(t)) return false; seen.add(t); return true; });
  const out: any[] = [];
  for (let k = 0; k < 4; k++) {
    const a = books.filter((x: any) => tier(x) === k), b = al.filter((x: any) => tier(x) === k);
    for (let i = 0; i < Math.max(a.length, b.length); i++) { if (a[i]) out.push(a[i]); if (b[i]) out.push(b[i]); }
  }
  return out.slice(0, 40);
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: CORS });
  const u = new URL(req.url);
  const op = u.searchParams.get("op") ?? "";
  try {
    if (op === "ping") {
      const { error } = await db.from("media").select("key").limit(1);
      return json({ db: !error, deepl: !!Deno.env.get("DEEPL_KEY") });
    }
    if (op === "item") {
      const id = u.searchParams.get("id") ?? "";
      const m = /^([bc])(\d{1,10})$/.exec(id);
      if (!m) return json({ error: "id" }, 400);
      const have = await cached(id, TTL.item);
      if (have?.full && have.v === VER) return json(have, 200, 3600);
      const src = (it: any) => keep(id, m[1] === "b" ? "book" : "manga", m[1] === "b" ? "openlibrary" : "anilist", it);
      const mine = await cached(id, Infinity);
      if (mine?.full && mine.v === VER) return json(await latest(mine, m[1] === "b" ? bookFull(m[2], mine) : mangaFull(+m[2], mine), async (it: any) => { if (it.key === id) await src(it); }), 200, 600);
      let stale = false;
      const it = await (m[1] === "b" ? bookFull(m[2]) : mangaFull(+m[2]))
        .catch(async (e) => { const old = await cached(id, Infinity); if (old) { stale = true; return old; } throw e; });
      if (!it) return json({ error: "no_existe" }, 404);
      if (!stale && it.key === id) await src(it);
      return json(it, 200, 3600);
    }
    if (!["home", "search", "browse"].includes(op)) return json({ error: "op" }, 400);
    const q = (u.searchParams.get("q") ?? "").toLowerCase().replace(/\s+/g, " ").trim();
    const t = ["all", "libro", "manga", "manhwa", "manhua", "novela"].includes(u.searchParams.get("t") ?? "") ? u.searchParams.get("t")! : "all";
    const g = GEN[u.searchParams.get("g") ?? ""] ? u.searchParams.get("g")! : "";
    const p = Math.min(20, Math.max(1, parseInt(u.searchParams.get("p") ?? "1", 10) || 1));
    if (op === "search" && q.length < 2) return json([]);
    const key = `q:books:v${VER}:${op}` + (op === "search" ? ":" + q : op === "browse" ? `:${t}:${g}:${p}` : "");
    const have = await cached(key, TTL[op]);
    if (have) return json(have, 200, 600);
    let stale = false;
    const d = await (op === "home" ? home() : op === "search" ? search(q) : browse(t, g, p))
      .catch(async (e) => { const old = await cached(key, Infinity); if (old) { stale = true; return old; } throw e; });
    const empty = Array.isArray(d) ? !d.length : !(d as any).rails?.length;
    if (!stale && !empty) await keep(key, "query", "books", d);
    return json(d, 200, 600);
  } catch (e) {
    console.error(op, e);
    return json({ error: String((e as Error).message ?? e) }, 502);
  }
});
