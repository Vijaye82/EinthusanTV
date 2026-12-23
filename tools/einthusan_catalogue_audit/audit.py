#!/usr/bin/env python3
"""Read-only audit of Einthusan's official numeric and A-Z result listings."""
import argparse, csv, json, re, sys, threading, time
from concurrent.futures import ThreadPoolExecutor, as_completed
from datetime import datetime, timezone
from pathlib import Path
from urllib.parse import urlencode, urljoin, urlparse, parse_qs
import requests
from bs4 import BeautifulSoup

BASE = "https://einthusan.tv/movie/results/"
LANGUAGES = ["tamil", "telugu", "hindi", "malayalam", "kannada", "bengali", "punjabi", "marathi"]
FILTERS = ["#"] + list("ABCDEFGHIJKLMNOPQRSTUVWXYZ")
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36"
MAX_PAGES, WORKERS, GAP = 500, 3, 0.30
lock, next_request = threading.Lock(), 0.0

def now():
    return datetime.now(timezone.utc).isoformat()

def get(session, url):
    global next_request
    with lock:
        wait = max(0, next_request-time.monotonic())
        if wait:
            time.sleep(wait)
        next_request = time.monotonic()+GAP
    return session.get(url, timeout=(12,25), allow_redirects=True)

def absolute_url(page_url, raw):
    return urljoin(page_url, raw.strip()) if raw and raw.strip() else ""

def parse_card(root, page_url, lang, mid, href):
    details = root.select_one(".block2") or root
    poster_block = root.select_one(".block1") or root
    title_node = details.select_one(".title h3") or details.select_one("h3") or details.select_one(".title")
    title = title_node.get_text(" ", strip=True) if title_node else ""
    img = poster_block.select_one("img")
    if not title:
        title = (img.get("alt", "") if img else "") or mid

    poster_url = ""
    if img:
        raw = img.get("data-src") or img.get("data-original") or img.get("data-lazy-src") or img.get("src") or ""
        poster_url = absolute_url(page_url, raw)

    year = ""
    info = details.select(".info p")
    for p in info:
        if "cc" in p.get("class", []) or "synopsis" in p.get("class", []):
            continue
        match = re.search(r"\b(19\d{2}|20\d{2})\b", p.get_text(" ", strip=True))
        if match:
            year = match.group(1)
            break

    title_anchor = details.select_one(".title")
    dubbed = bool((title_anchor or details).select_one(".dubbed"))
    # Einthusan uses both <i> and <span> for listing badges (4K is a span).
    quality_set = set()
    for marker in details.select(".info i, .info span"):
        classes = {value.lower() for value in marker.get("class", [])}
        label = " ".join([marker.get("title", ""), marker.get_text(" ", strip=True)]).lower()
        if "sd" in classes: quality_set.add("sd")
        if "hd" in classes or ("high definition" in label and "ultra" not in label): quality_set.add("hd")
        if classes.intersection({"uhd", "ultrahd"}) or "ultra hd" in label or "ultra-high definition" in label: quality_set.add("uhd")
        if classes.intersection({"true4k", "4k", "badge-4k"}) or re.search(r"\b4k\b", label): quality_set.add("4k")
    quality_indicators = sorted(quality_set)
    must_watch = bool(details.select_one(".title .popular"))
    subtitle_available = bool(details.select_one(".info p.cc"))

    synopsis_node = details.select_one(".synopsis")
    synopsis = synopsis_node.get_text(" ", strip=True) if synopsis_node else ""

    professionals = []
    for person in details.select(".professionals .prof"):
        name_node = person.select_one("p")
        role_node = person.select_one("label")
        wrap = person.parent
        person_img = wrap.select_one("img") if wrap else None
        name = name_node.get_text(" ", strip=True) if name_node else ""
        role = role_node.get_text(" ", strip=True) if role_node else ""
        if name:
            professionals.append({
                "name": name,
                "role": role,
                "image_url": absolute_url(page_url, (person_img.get("src") or person_img.get("data-src") or "") if person_img else "")
            })

    release_node = root.select_one(".block3 .stats time[datetime]") or root.select_one("time[datetime]")
    release_date = release_node.get("datetime", "") if release_node else ""

    stats = root.select(".block3 .stats p")
    rating_count = comment_count = None
    for p in stats:
        icon = p.select_one("i[title]")
        label = (icon.get("title", "") if icon else "").lower()
        value = p.get_text(" ", strip=True)
        number = re.search(r"\d+", value)
        if not number:
            continue
        if "rated" in label:
            rating_count = int(number.group())
        elif "commented" in label:
            comment_count = int(number.group())

    genre_ratings = {}
    for item in root.select(".block3 .average-rating li"):
        label_node = item.select_one("label")
        value_node = item.select_one("p[data-value]") or item.select_one("p")
        if label_node and value_node:
            label = label_node.get_text(" ", strip=True)
            raw_value = value_node.get("data-value") or value_node.get_text(" ", strip=True)
            try:
                genre_ratings[label] = float(raw_value)
            except (TypeError, ValueError):
                pass

    wiki_url = trailer_url = ""
    for link in root.select(".block3 .extras a[href]"):
        label = link.get_text(" ", strip=True).lower()
        href_value = link.get("href", "")
        if link.get("data-disabled") == "true" or not href_value or href_value.startswith("#"):
            continue
        if "trailer" in label:
            trailer_url = absolute_url(page_url, href_value)
        elif "wiki" in label:
            wiki_url = absolute_url(page_url, href_value)

    metadata = {
        "dubbed": dubbed,
        "dubbed_status": "dubbed" if dubbed else "not_marked",
        "quality_indicators": quality_indicators,
        "hd_indicator": "hd" in quality_indicators,
        "must_watch": must_watch,
        "subtitle_available": subtitle_available,
        "subtitle_status": "listed" if subtitle_available else "not_marked",
        "synopsis": synopsis or None,
        "professionals": professionals,
        "release_date": release_date or None,
        "rating_count": rating_count,
        "comment_count": comment_count,
        "genre_ratings": genre_ratings,
        "wiki_url": wiki_url or None,
        "trailer_url": trailer_url or None
    }
    return {
        "movie_id": mid, "title": title, "language": lang,
        "poster_url": poster_url, "year": year, "source_url": href,
        "metadata_json": json.dumps(metadata, ensure_ascii=False, separators=(",", ":"))
    }

def parse(html, page_url, requested):
    soup = BeautifulSoup(html, "html.parser")
    text = soup.get_text(" ", strip=True)
    heading = re.search(r"Page\s+(\d+)\s+of\s+(\d+)", text, re.I)
    returned = int(heading.group(1)) if heading else None
    if returned is not None and returned != requested:
        raise ValueError(f"requested page {requested}, received {returned}")
    if requested > 1 and returned is None:
        raise ValueError(f"page {requested} missing pagination marker")
    if requested == 1:
        pages = int(heading.group(2)) if heading else 1
        if not heading:
            linked = []
            for a in soup.select("a[href]"):
                linked += [int(v) for v in parse_qs(urlparse(urljoin(page_url,a["href"])).query).get("page",[]) if v.isdigit()]
            pages = max(linked, default=1)
        match = re.search(r"\b(\d+)\s+results?\b", text, re.I)
        expected = int(match.group(1)) if match else None
    else:
        pages, expected = (int(heading.group(2)) if heading else 1), None

    records = {}
    for a in soup.select('a[href*="/watch/"]'):
        href = absolute_url(page_url, a.get("href", ""))
        match = re.search(r"/watch/([^/?#]+)/?", urlparse(href).path)
        if not match:
            continue
        mid = match.group(1)
        root = None
        for parent in a.parents:
            if getattr(parent, "name", None) == "li" and parent.select_one(".block1") and parent.select_one(".block2"):
                root = parent
                break
        if root is None:
            continue
        lang = (parse_qs(urlparse(href).query).get("lang") or parse_qs(urlparse(page_url).query).get("lang") or [""])[0]
        records[mid] = parse_card(root, page_url, lang, mid, href)
    return max(1, pages), expected, list(records.values())

def fetch_one(lang, alpha, page, session):
    params = [("lang",lang),("find","Numbers")] if alpha == "#" else [("lang",lang),("find","Alphabets"),("alpha",alpha)]
    if page > 1:
        params.append(("page",str(page)))
    url = BASE+"?"+urlencode(params)
    last = status = ""
    size = 0
    for attempt in range(1,4):
        started = time.monotonic()
        try:
            response = get(session,url)
            status = response.status_code
            response.raise_for_status()
            size = len(response.content)
            pages, expected, records = parse(response.text,response.url,page)
            return dict(ok=True,lang=lang,alpha=alpha,page=page,url=url,status=status,attempts=attempt,
                        ms=round((time.monotonic()-started)*1000,1),bytes=size,error="",pages=pages,expected=expected,records=records)
        except Exception as error:
            last = f"{type(error).__name__}: {error}"
            ms = round((time.monotonic()-started)*1000,1)
            if attempt < 3:
                time.sleep(.7*attempt)
    return dict(ok=False,lang=lang,alpha=alpha,page=page,url=url,status=status,attempts=3,ms=ms,bytes=size,error=last)

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--languages",default=",".join(LANGUAGES))
    parser.add_argument("--output-dir",default="reports")
    args = parser.parse_args()
    langs = [value.strip().lower() for value in args.languages.split(",") if value.strip()]
    invalid = sorted(set(langs)-set(LANGUAGES))
    if invalid:
        parser.error("unsupported languages: "+", ".join(invalid))
    if not langs:
        parser.error("at least one language is required")
    out = Path(args.output_dir)
    out.mkdir(parents=True,exist_ok=True)
    started_at = now()
    started = time.monotonic()
    session = requests.Session()
    session.headers.update({"User-Agent":UA,"Accept":"text/html,application/xhtml+xml"})
    per_lang = {}
    movies = {}
    pages_log = []
    filters_log = []
    duplicate_log = []
    failed = mismatches = truncated = 0
    metadata_counts = {key:0 for key in ["dubbed","hd_indicator","must_watch","subtitle_available","synopsis","professionals","release_date","trailer_url","wiki_url","genre_ratings"]}
    print(f"[START] {started_at} languages={','.join(langs)} filters={len(FILTERS)}",flush=True)
    print(f"[CONFIG] concurrency={WORKERS} request_gap={GAP}s retries=3 fields=listing-card-metadata",flush=True)

    with ThreadPoolExecutor(max_workers=WORKERS) as pool:
        for index,lang in enumerate(langs,1):
            language_started = time.monotonic()
            language_movies = {}
            raw_total = ok_pages = bad_pages = 0
            print(f"[LANGUAGE START] {lang} ({index}/{len(langs)})",flush=True)
            for alpha in FILTERS:
                first = fetch_one(lang,alpha,1,session)
                pages_log.append(first.copy() if not first["ok"] else {key:first[key] for key in ("lang","alpha","page","url","status","attempts","ms","bytes","ok","error")})
                if not first["ok"]:
                    failed += 1
                    bad_pages += 1
                    print(f"[PAGE FAILED] {lang}/{alpha}/1 {first['error']}",flush=True)
                    filters_log.append(dict(language=lang,filter=alpha,expected="",extracted_unique="",raw_records=0,pagination_duplicate_ids=0,unique_count_match=False,raw_count_match=False,pages_expected="",pages_succeeded=0,pages_failed=1,count_match=False,truncated=False))
                    continue
                page_count = first["pages"]
                was_truncated = page_count > MAX_PAGES
                if was_truncated:
                    truncated += 1
                page_count = min(page_count,MAX_PAGES)
                ids = {record["movie_id"] for record in first["records"]}
                raw = len(first["records"])
                ok_pages += 1
                first_page_by_id = {record["movie_id"]: 1 for record in first["records"]}
                filter_duplicates = []
                for record in first["records"]:
                    language_movies[record["movie_id"]] = record
                futures = [pool.submit(fetch_one,lang,alpha,page,session) for page in range(2,page_count+1)]
                succeeded = 1
                for future in as_completed(futures):
                    result = future.result()
                    pages_log.append({key:result.get(key,"") for key in ("lang","alpha","page","url","status","attempts","ms","bytes","ok","error")})
                    if not result["ok"]:
                        failed += 1
                        bad_pages += 1
                        print(f"[PAGE FAILED] {lang}/{alpha}/{result['page']} {result['error']}",flush=True)
                        continue
                    succeeded += 1
                    ok_pages += 1
                    raw += len(result["records"])
                    for record in result["records"]:
                        movie_id = record["movie_id"]
                        if movie_id in first_page_by_id:
                            duplicate = dict(language=lang,filter=alpha,movie_id=movie_id,title=record["title"],first_page=first_page_by_id[movie_id],duplicate_page=result["page"],source_url=record["source_url"])
                            filter_duplicates.append(duplicate)
                            duplicate_log.append(duplicate)
                        else:
                            first_page_by_id[movie_id] = result["page"]
                        ids.add(movie_id)
                        language_movies[movie_id] = record
                expected = first["expected"]
                raw_match = expected is None or expected == raw
                unique_match = expected is None or expected == len(ids)
                if not raw_match:
                    mismatches += 1
                filters_log.append(dict(language=lang,filter=alpha,expected=expected if expected is not None else "",extracted_unique=len(ids),raw_records=raw,pagination_duplicate_ids=len(filter_duplicates),unique_count_match=unique_match,raw_count_match=raw_match,pages_expected=page_count,pages_succeeded=succeeded,pages_failed=page_count-succeeded,count_match=raw_match,truncated=was_truncated))
                raw_total += raw
                print(f"[BOARD] {lang}/{alpha} pages={succeeded}/{page_count} unique={len(ids)} expected={expected if expected is not None else 'n/a'} first_ms={first['ms']}",flush=True)
            for movie_id,record in language_movies.items():
                movies[(lang,movie_id)] = record
                metadata = json.loads(record["metadata_json"])
                for field in metadata_counts:
                    value = metadata.get(field)
                    if value not in (None,False,"",[],{}):
                        metadata_counts[field] += 1
            elapsed = round(time.monotonic()-language_started,2)
            per_lang[lang] = dict(unique_listings=len(language_movies),raw_record_occurrences=raw_total,pages_succeeded=ok_pages,pages_failed=bad_pages,elapsed_seconds=elapsed)
            print(f"[LANGUAGE DONE] {lang} listings={len(language_movies)} raw={raw_total} pages={ok_pages} failed={bad_pages} elapsed={elapsed}s",flush=True)

    elapsed = round(time.monotonic()-started,2)
    finished = now()
    durations = [page["ms"] for page in pages_log if page["ok"]]
    total_listings = len(movies)
    unique_global = len({movie_id for _,movie_id in movies})
    complete = failed == 0 and mismatches == 0 and truncated == 0
    scan_succeeded = failed == 0 and truncated == 0
    summary = dict(started_at_utc=started_at,completed_at_utc=finished,elapsed_seconds=elapsed,complete=complete,scan_succeeded=scan_succeeded,
      languages=per_lang,total_language_listings=total_listings,unique_movie_ids_across_languages=unique_global,
      raw_record_occurrences=sum(value["raw_record_occurrences"] for value in per_lang.values()),
      pages_succeeded=sum(value["pages_succeeded"] for value in per_lang.values()),pages_failed=failed,
      expected_count_mismatches=mismatches,filters_with_pagination_duplicates=sum(1 for row in filters_log if row.get("pagination_duplicate_ids",0)),pagination_duplicate_occurrences=len(duplicate_log),filters_truncated_at_page_limit=truncated,
      metadata_records_with_field=metadata_counts,
      page_duration_average_ms=round(sum(durations)/len(durations),1) if durations else None,
      page_duration_slowest_ms=max(durations) if durations else None,
      counting_note="Total language listings sums distinct movie IDs within each language; the same ID in two language sections counts twice. Unique movie IDs across languages counts each ID once. Per-filter expected counts are not added into a site-wide total.")
    def write_csv(name,rows,fields):
        with (out/name).open("w",newline="",encoding="utf-8") as handle:
            writer = csv.DictWriter(handle,fieldnames=fields)
            writer.writeheader()
            writer.writerows(rows)
    listing_rows = [dict(value,language=key[0]) for key,value in sorted(movies.items())]
    write_csv("language_totals.csv",[dict(language=key,**value) for key,value in per_lang.items()],["language","unique_listings","raw_record_occurrences","pages_succeeded","pages_failed","elapsed_seconds"])
    write_csv("movie_listings.csv",listing_rows,["language","movie_id","title","poster_url","year","source_url","metadata_json"])
    write_csv("page_timings.csv",pages_log,["lang","alpha","page","ok","status","attempts","ms","bytes","url","error"])
    write_csv("filter_totals.csv",filters_log,["language","filter","expected","extracted_unique","raw_records","pagination_duplicate_ids","unique_count_match","raw_count_match","pages_expected","pages_succeeded","pages_failed","count_match","truncated"])
    write_csv("pagination_duplicates.csv",duplicate_log,["language","filter","movie_id","title","first_page","duplicate_page","source_url"])
    (out/"audit.json").write_text(json.dumps(summary,indent=2),encoding="utf-8")
    lines=["# Einthusan catalogue audit","",f"- Started UTC: {started_at}",f"- Finished UTC: {finished}",f"- Elapsed: {elapsed:.2f}s ({elapsed/60:.2f} min)",f"- Status: {'COMPLETE' if complete else ('COMPLETED WITH COUNT WARNINGS' if scan_succeeded else 'INCOMPLETE — inspect failures/mismatches')}",f"- Total language listings: {total_listings:,}",f"- Unique IDs across languages: {unique_global:,}",f"- Raw record occurrences: {summary['raw_record_occurrences']:,}",f"- Pages succeeded/failed: {summary['pages_succeeded']:,}/{failed:,}",f"- Raw listing-count mismatches: {mismatches}",f"- Filters with pagination duplicates: {summary['filters_with_pagination_duplicates']}",f"- Duplicate ID occurrences across pages: {summary['pagination_duplicate_occurrences']}",f"- Filters truncated: {truncated}","","## Metadata coverage","", "| Field | Records with value |","|---|---:|"]
    for field,count in metadata_counts.items():
        lines.append(f"| {field} | {count:,} |")
    lines += ["","## Per-language","","| Language | Unique listings | Raw records | Pages ok | Pages failed | Duration |","|---|---:|---:|---:|---:|---:|"]
    for key,value in per_lang.items():
        lines.append(f"| {key} | {value['unique_listings']:,} | {value['raw_record_occurrences']:,} | {value['pages_succeeded']:,} | {value['pages_failed']:,} | {value['elapsed_seconds']:.2f}s |")
    lines += ["","## Counting note","",summary["counting_note"],"","Pagination duplicates are reported separately in pagination_duplicates.csv. Advertised result counts are compared with scraped listing rows, while unique movie IDs remain a separate deduplicated metric. Duplicate IDs are visible warnings, not silently discarded or treated as a failed page scan.",""]
    (out/"summary.md").write_text("\n".join(lines),encoding="utf-8")
    print(f"[DONE] {finished} elapsed={elapsed}s complete={complete}",flush=True)
    print(f"[TOTAL] language_listings={total_listings} unique_global_ids={unique_global} raw_records={summary['raw_record_occurrences']}",flush=True)
    print(f"[PAGES] succeeded={summary['pages_succeeded']} failed={failed} raw_count_mismatches={mismatches} truncated={truncated}",flush=True)
    print(f"[DUPLICATES] filters={summary['filters_with_pagination_duplicates']} occurrences={summary['pagination_duplicate_occurrences']} report=pagination_duplicates.csv",flush=True)
    print(f"[METADATA] "+json.dumps(metadata_counts,sort_keys=True),flush=True)
    print(f"[TIMING] average_ms={summary['page_duration_average_ms']} slowest_ms={summary['page_duration_slowest_ms']}",flush=True)
    session.close()
    return 0 if scan_succeeded else 2

if __name__ == "__main__":
    sys.exit(main())
