#!/usr/bin/env python3
"""Read-only audit of Einthusan's public A-Z and numeric result listings."""
import argparse, csv, json, re, sys, threading, time
from collections import defaultdict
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

def now(): return datetime.now(timezone.utc).isoformat()

def get(session, url):
    global next_request
    with lock:
        wait = max(0, next_request-time.monotonic())
        if wait: time.sleep(wait)
        next_request = time.monotonic()+GAP
    return session.get(url, timeout=(12,25), allow_redirects=True)

def parse(html, page_url, requested):
    soup = BeautifulSoup(html, "html.parser")
    text = soup.get_text(" ", strip=True)
    heading = re.search(r"Page\s+(\d+)\s+of\s+(\d+)", text, re.I)
    returned = int(heading.group(1)) if heading else None
    if returned is not None and returned != requested: raise ValueError(f"requested page {requested}, received {returned}")
    if requested > 1 and returned is None: raise ValueError(f"page {requested} missing pagination marker")
    if requested == 1:
        pages = int(heading.group(2)) if heading else 1
        if not heading:
            linked = []
            for a in soup.select("a[href]"):
                linked += [int(v) for v in parse_qs(urlparse(urljoin(page_url,a["href"])).query).get("page",[]) if v.isdigit()]
            pages = max(linked, default=1)
        m = re.search(r"\b(\d+)\s+results?\b", text, re.I)
        expected = int(m.group(1)) if m else None
    else: pages, expected = (int(heading.group(2)) if heading else 1), None
    records = {}
    for a in soup.select('a[href*="/watch/"]'):
        href = urljoin(page_url,a.get("href",""))
        m = re.search(r"/watch/([^/?#]+)/?",urlparse(href).path)
        if not m: continue
        mid=m.group(1); root=a
        for parent in a.parents:
            if getattr(parent,"name",None)=="li" and parent.select_one(".block1") and parent.select_one(".block2"):
                root=parent; break
        poster=root.select_one(".block1") or root
        details=root.select_one(".block2") or root
        title_node=details.select_one(".title h3") or details.select_one("h3") or details.select_one(".title")
        title=title_node.get_text(" ",strip=True) if title_node else a.get_text(" ",strip=True)
        img=poster.select_one("img")
        if not title: title=(img.get("alt","") if img else "") or mid
        info=details.select(".info > p, .info p")
        year=""
        for p in info:
            if "cc" in p.get("class",[]) or "synopsis" in p.get("class",[]): continue
            ym=re.search(r"\b(19\d{2}|20\d{2})\b",p.get_text(" ",strip=True))
            if ym: year=ym.group(1); break
        poster_url=""
        if img:
            raw=img.get("data-src") or img.get("data-original") or img.get("src") or ""
            poster_url=urljoin(page_url,raw) if raw else ""
        lang=(parse_qs(urlparse(href).query).get("lang") or parse_qs(urlparse(page_url).query).get("lang") or [""])[0]
        records[mid]={"movie_id":mid,"title":title,"language":lang,"poster_url":poster_url,"year":year,"source_url":href}
    return max(1,pages), expected, list(records.values())

def fetch_one(lang, alpha, page, session):
    params=[("lang",lang),("find","Numbers")] if alpha=="#" else [("lang",lang),("find","Alphabets"),("alpha",alpha)]
    if page>1: params.append(("page",str(page)))
    url=BASE+"?"+urlencode(params); last=""; status=""; size=0
    for attempt in range(1,4):
        started=time.monotonic()
        try:
            r=get(session,url); status=r.status_code; r.raise_for_status(); size=len(r.content)
            pages,expected,records=parse(r.text,r.url,page)
            return dict(ok=True,lang=lang,alpha=alpha,page=page,url=url,status=status,attempts=attempt,
                        ms=round((time.monotonic()-started)*1000,1),bytes=size,error="",pages=pages,expected=expected,records=records)
        except Exception as e:
            last=f"{type(e).__name__}: {e}"
            ms=round((time.monotonic()-started)*1000,1)
            if attempt<3: time.sleep(.7*attempt)
    return dict(ok=False,lang=lang,alpha=alpha,page=page,url=url,status=status,attempts=3,ms=ms,bytes=size,error=last)

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument("--languages",default=",".join(LANGUAGES))
    ap.add_argument("--output-dir",default="reports")
    args=ap.parse_args(); langs=[x.strip().lower() for x in args.languages.split(",") if x.strip()]
    if not langs: ap.error("at least one language is required")
    out=Path(args.output_dir); out.mkdir(parents=True,exist_ok=True)
    started_at=now(); started=time.monotonic(); session=requests.Session()
    session.headers.update({"User-Agent":UA,"Accept":"text/html,application/xhtml+xml"})
    per_lang={}; movies={}; pages_log=[]; filters_log=[]
    failed=mismatches=truncated=0
    print(f"[START] {started_at} languages={','.join(langs)} filters={len(FILTERS)}",flush=True)
    print(f"[CONFIG] concurrency={WORKERS} request_gap={GAP}s retries=3",flush=True)
    with ThreadPoolExecutor(max_workers=WORKERS) as pool:
      for ix,lang in enumerate(langs,1):
        lt=time.monotonic(); lm={}; raw_total=ok_pages=bad_pages=0
        print(f"[LANGUAGE START] {lang} ({ix}/{len(langs)})",flush=True)
        for alpha in FILTERS:
            first=fetch_one(lang,alpha,1,session)
            pages_log.append(first.copy() if not first["ok"] else {k:first[k] for k in ("lang","alpha","page","url","status","attempts","ms","bytes","ok","error")})
            if not first["ok"]:
                failed+=1; bad_pages+=1
                print(f"[PAGE FAILED] {lang}/{alpha}/1 {first['error']}",flush=True)
                filters_log.append(dict(language=lang,filter=alpha,expected="",extracted_unique="",raw_records=0,pages_expected="",pages_succeeded=0,pages_failed=1,count_match=False,truncated=False))
                continue
            page_count=first["pages"]; was_truncated=page_count>MAX_PAGES
            if was_truncated: truncated+=1
            page_count=min(page_count,MAX_PAGES)
            ids={m["movie_id"] for m in first["records"]}; raw=len(first["records"]); ok_pages+=1
            for m in first["records"]: lm[m["movie_id"]]=m
            futures=[pool.submit(fetch_one,lang,alpha,n,session) for n in range(2,page_count+1)]
            succeeded=1
            for future in as_completed(futures):
                result=future.result()
                pages_log.append({k:result.get(k,"") for k in ("lang","alpha","page","url","status","attempts","ms","bytes","ok","error")})
                if not result["ok"]:
                    failed+=1; bad_pages+=1
                    print(f"[PAGE FAILED] {lang}/{alpha}/{result['page']} {result['error']}",flush=True); continue
                succeeded+=1; ok_pages+=1; raw+=len(result["records"])
                for m in result["records"]: ids.add(m["movie_id"]); lm[m["movie_id"]]=m
            expected=first["expected"]; match=expected is None or expected==len(ids)
            if not match: mismatches+=1
            filters_log.append(dict(language=lang,filter=alpha,expected=expected if expected is not None else "",extracted_unique=len(ids),raw_records=raw,pages_expected=page_count,pages_succeeded=succeeded,pages_failed=page_count-succeeded,count_match=match,truncated=was_truncated))
            raw_total+=raw
            print(f"[BOARD] {lang}/{alpha} pages={succeeded}/{page_count} unique={len(ids)} expected={expected if expected is not None else 'n/a'} first_ms={first['ms']}",flush=True)
        for mid,m in lm.items(): movies[(lang,mid)]=m
        elapsed=round(time.monotonic()-lt,2)
        per_lang[lang]=dict(unique_listings=len(lm),raw_record_occurrences=raw_total,pages_succeeded=ok_pages,pages_failed=bad_pages,elapsed_seconds=elapsed)
        print(f"[LANGUAGE DONE] {lang} listings={len(lm)} raw={raw_total} pages={ok_pages} failed={bad_pages} elapsed={elapsed}s",flush=True)
    elapsed=round(time.monotonic()-started,2); finished=now()
    durations=[p["ms"] for p in pages_log if p["ok"]]
    total_listings=len(movies); unique_global=len({mid for _,mid in movies})
    complete=failed==0 and mismatches==0 and truncated==0
    scan_succeeded=failed==0 and truncated==0
    summary=dict(started_at_utc=started_at,completed_at_utc=finished,elapsed_seconds=elapsed,complete=complete,scan_succeeded=scan_succeeded,
      languages=per_lang,total_language_listings=total_listings,unique_movie_ids_across_languages=unique_global,
      raw_record_occurrences=sum(v["raw_record_occurrences"] for v in per_lang.values()),
      pages_succeeded=sum(v["pages_succeeded"] for v in per_lang.values()),pages_failed=failed,
      expected_count_mismatches=mismatches,filters_truncated_at_page_limit=truncated,
      page_duration_average_ms=round(sum(durations)/len(durations),1) if durations else None,
      page_duration_slowest_ms=max(durations) if durations else None,
      counting_note="Total language listings sums distinct movie IDs within each language; the same ID in two language sections counts twice. Unique movie IDs across languages counts each ID once. Per-filter expected counts are not added into a site-wide total.")
    def write_csv(name,rows,fields):
        with (out/name).open("w",newline="",encoding="utf-8") as f:
            w=csv.DictWriter(f,fieldnames=fields); w.writeheader(); w.writerows(rows)
    write_csv("language_totals.csv",[dict(language=k,**v) for k,v in per_lang.items()],["language","unique_listings","raw_record_occurrences","pages_succeeded","pages_failed","elapsed_seconds"])
    write_csv("movie_listings.csv",[dict(v, language=k[0]) for k,v in sorted(movies.items())],["language","movie_id","title","poster_url","year","source_url"])
    write_csv("page_timings.csv",pages_log,["lang","alpha","page","ok","status","attempts","ms","bytes","url","error"])
    write_csv("filter_totals.csv",filters_log,["language","filter","expected","extracted_unique","raw_records","pages_expected","pages_succeeded","pages_failed","count_match","truncated"])
    (out/"audit.json").write_text(json.dumps(summary,indent=2),encoding="utf-8")
    lines=["# Einthusan catalogue audit","",f"- Started UTC: {started_at}",f"- Finished UTC: {finished}",f"- Elapsed: {elapsed:.2f}s ({elapsed/60:.2f} min)",f"- Status: {'COMPLETE' if complete else ('COMPLETED WITH COUNT WARNINGS' if scan_succeeded else 'INCOMPLETE — inspect failures/mismatches')}",f"- Total language listings: {total_listings:,}",f"- Unique IDs across languages: {unique_global:,}",f"- Raw record occurrences: {summary['raw_record_occurrences']:,}",f"- Pages succeeded/failed: {summary['pages_succeeded']:,}/{failed:,}",f"- Filter count mismatches: {mismatches}",f"- Filters truncated: {truncated}",f"- Average/slowest page ms: {summary['page_duration_average_ms']}/{summary['page_duration_slowest_ms']}","","## Per-language","", "| Language | Unique listings | Raw records | Pages ok | Pages failed | Duration |","|---|---:|---:|---:|---:|---:|"]
    for k,v in per_lang.items(): lines.append(f"| {k} | {v['unique_listings']:,} | {v['raw_record_occurrences']:,} | {v['pages_succeeded']:,} | {v['pages_failed']:,} | {v['elapsed_seconds']:.2f}s |")
    lines+=["","## Counting note","",summary["counting_note"],""]
    (out/"summary.md").write_text("\n".join(lines),encoding="utf-8")
    print(f"[DONE] {finished} elapsed={elapsed}s complete={complete}",flush=True)
    print(f"[TOTAL] language_listings={total_listings} unique_global_ids={unique_global} raw_records={summary['raw_record_occurrences']}",flush=True)
    print(f"[PAGES] succeeded={summary['pages_succeeded']} failed={failed} mismatches={mismatches} truncated={truncated}",flush=True)
    print(f"[TIMING] average_ms={summary['page_duration_average_ms']} slowest_ms={summary['page_duration_slowest_ms']}",flush=True)
    session.close()
    return 0 if scan_succeeded else 2

if __name__=="__main__": sys.exit(main())
