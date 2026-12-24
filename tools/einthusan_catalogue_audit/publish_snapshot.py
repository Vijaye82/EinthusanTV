#!/usr/bin/env python3
"""Validate, compare and publish enriched official Einthusan listing snapshots."""
import csv, hashlib, json, sys
from datetime import datetime, timezone
from pathlib import Path

REPORTS=Path("reports")
CURRENT=Path("catalogue/current")
HISTORY=Path("catalogue/history")

def read_json(path):
    return json.loads(path.read_text(encoding="utf-8"))

def main():
    audit_path=REPORTS/"audit.json"
    listings_path=REPORTS/"movie_listings.csv"
    if not audit_path.exists() or not listings_path.exists():
        print("[PUBLISH] Missing audit.json or movie_listings.csv; nothing published.")
        return 2
    audit=read_json(audit_path)
    if not audit.get("scan_succeeded",False):
        print("[PUBLISH] Rejected: audit scan had page failures or page-limit truncation.")
        return 2

    records=[]
    with listings_path.open(newline="",encoding="utf-8") as handle:
        for row in csv.DictReader(handle):
            try:
                metadata=json.loads(row.get("metadata_json") or "{}")
            except json.JSONDecodeError:
                metadata={}
            year=int(row["year"]) if row.get("year","").isdigit() else None
            records.append({
                "movie_id":row.get("movie_id",""),"title":row.get("title",""),
                "language":row.get("language",""),"year":year,
                "poster_url":row.get("poster_url") or None,
                "source_url":row.get("source_url") or None,
                "dubbed":metadata.get("dubbed",False),
                "dubbed_status":metadata.get("dubbed_status","not_marked"),
                "quality_indicators":metadata.get("quality_indicators",[]),
                "hd_indicator":metadata.get("hd_indicator",False),
                "must_watch":metadata.get("must_watch",False),
                "subtitle_available":metadata.get("subtitle_available",False),
                "subtitle_status":metadata.get("subtitle_status","not_marked"),
                "synopsis":metadata.get("synopsis"),
                "professionals":metadata.get("professionals",[]),
                "release_date":metadata.get("release_date"),
                "rating_count":metadata.get("rating_count"),
                "comment_count":metadata.get("comment_count"),
                "genre_ratings":metadata.get("genre_ratings",{}),
                "wiki_url":metadata.get("wiki_url"),
                "trailer_url":metadata.get("trailer_url"),
                "metadata_status":{
                    "year":"present" if year is not None else "not_listed",
                    "poster":"present" if row.get("poster_url") else "not_listed",
                    "dubbed":"marked_dubbed" if metadata.get("dubbed") else "not_marked",
                    "must_watch":"marked" if metadata.get("must_watch") else "not_marked",
                    "quality":"present" if metadata.get("quality_indicators") else "not_listed",
                    "subtitles":"listed" if metadata.get("subtitle_available") else "not_marked",
                    "synopsis":"present" if metadata.get("synopsis") else "not_listed",
                    "professionals":"present" if metadata.get("professionals") else "not_listed",
                    "trailer":"present" if metadata.get("trailer_url") else "not_listed",
                    "wiki":"present" if metadata.get("wiki_url") else "not_listed"
                }
            })

    today=datetime.now(timezone.utc).strftime("%Y-%m-%d")
    generated=datetime.now(timezone.utc).isoformat()
    total=int(audit.get("total_language_listings",len(records)))
    by_language=audit.get("languages",{})
    candidate={
        "schema_version":1,"generated_at_utc":generated,"source":"https://einthusan.tv/",
        "record_count":total,"unique_movie_ids_across_languages":audit.get("unique_movie_ids_across_languages"),
        "languages":by_language,"records":records,
        "field_scope":"Official Einthusan movie results listing-card fields. Availability is recorded as shown on the listing; an unmarked or absent field is not interpreted as proof that the underlying movie lacks that feature."
    }

    # Hash stable catalogue content only; timestamps and publication metadata are excluded.
    fingerprint_payload={
        "schema_version":1,
        "record_count":total,
        "unique_movie_ids_across_languages":audit.get("unique_movie_ids_across_languages"),
        "languages":by_language,
        "records":sorted(records,key=lambda row:(row.get("language",""),row.get("movie_id","")))
    }
    canonical=json.dumps(fingerprint_payload,ensure_ascii=False,sort_keys=True,separators=(",",":"))
    content_sha256=hashlib.sha256(canonical.encode("utf-8")).hexdigest()

    old_manifest_path=CURRENT/"manifest.json"
    old_catalogue_path=CURRENT/"catalogue.json"
    previous=None
    if old_manifest_path.exists() and old_catalogue_path.exists():
        previous=read_json(old_manifest_path)
    previous_catalogue=read_json(old_catalogue_path) if previous else {}
    previous_total=int(previous.get("record_count",0)) if previous else None
    delta=None if previous_total is None else total-previous_total
    decrease_pct=0.0 if previous_total in (None,0) or delta is None or delta>=0 else (-delta/previous_total)*100.0

    previous_fingerprint=previous.get("content_sha256") if previous else None
    if previous and not previous_fingerprint:
        old_payload={
            "schema_version":previous_catalogue.get("schema_version",1),
            "record_count":previous_catalogue.get("record_count",0),
            "unique_movie_ids_across_languages":previous_catalogue.get("unique_movie_ids_across_languages"),
            "languages":previous_catalogue.get("languages",{}),
            "records":sorted(previous_catalogue.get("records",[]),key=lambda row:(row.get("language",""),row.get("movie_id","")))
        }
        old_canonical=json.dumps(old_payload,ensure_ascii=False,sort_keys=True,separators=(",",":"))
        previous_fingerprint=hashlib.sha256(old_canonical.encode("utf-8")).hexdigest()

    old_records=previous_catalogue.get("records",[])
    old_by_key={(r.get("language",""),r.get("movie_id","")):r for r in old_records}
    new_by_key={(r.get("language",""),r.get("movie_id","")):r for r in records}
    added=sorted(set(new_by_key)-set(old_by_key))
    removed=sorted(set(old_by_key)-set(new_by_key))
    common=set(old_by_key)&set(new_by_key)
    core_fields=("title","year","poster_url","source_url")
    metadata_fields=("dubbed","dubbed_status","quality_indicators","hd_indicator","must_watch","subtitle_available","subtitle_status","synopsis","professionals","release_date","rating_count","comment_count","genre_ratings","wiki_url","trailer_url")
    core_changed=metadata_changed=0
    language_changes={}
    for key in common:
        old,new=old_by_key[key],new_by_key[key]
        language=key[0]
        bucket=language_changes.setdefault(language,{"core_listing_records_changed":0,"metadata_records_changed":0})
        if any(old.get(field)!=new.get(field) for field in core_fields):
            core_changed+=1
            bucket["core_listing_records_changed"]+=1
        if any(old.get(field)!=new.get(field) for field in metadata_fields):
            metadata_changed+=1
            bucket["metadata_records_changed"]+=1

    old_lang={k:int(v.get("unique_listings",0)) for k,v in previous_catalogue.get("languages",{}).items()} if previous else {}
    new_lang={k:int(v.get("unique_listings",0)) for k,v in by_language.items()}
    per_language={}
    for language in sorted(set(old_lang)|set(new_lang)|set(language_changes)):
        before=old_lang.get(language,0)
        after=new_lang.get(language,0)
        language_added=sum(1 for key in added if key[0]==language)
        language_removed=sum(1 for key in removed if key[0]==language)
        changed=language_changes.get(language,{})
        per_language[language]={
            "previous":before if previous else None,
            "current":after,
            "delta":after-before if previous else None,
            "new_listings":language_added if previous else None,
            "removed_listings":language_removed if previous else None,
            "core_listing_records_changed":changed.get("core_listing_records_changed",0) if previous else None,
            "metadata_records_changed":changed.get("metadata_records_changed",0) if previous else None
        }

    decision="ACCEPTED_FIRST_SNAPSHOT" if previous is None else "ACCEPTED"
    reason="No previous accepted snapshot exists; this is the initial baseline." if previous is None else "Listing count is higher or has not fallen by more than 1%."
    if previous is not None and decrease_pct>1.0:
        decision="REJECTED_COUNT_DROP"
        reason=f"Listing count fell by {decrease_pct:.3f}%, exceeding the 1% tolerance. Previous snapshot retained."

    comparison={
        "date_utc":today,"generated_at_utc":generated,"decision":decision,"reason":reason,
        "previous_record_count":previous_total,"candidate_record_count":total,"delta":delta,
        "decrease_percent":round(decrease_pct,4),
        "expected_count_mismatches":audit.get("expected_count_mismatches",0),
        "page_failures":audit.get("pages_failed",0),"truncated_filters":audit.get("filters_truncated_at_page_limit",0),
        "per_language":per_language,
        "new_listings":len(added),"removed_listings":len(removed),
        "core_listing_records_changed":core_changed,"metadata_records_changed":metadata_changed,
        "metadata_records_with_field":audit.get("metadata_records_with_field",{})
    }
    (REPORTS/"snapshot_comparison.json").write_text(json.dumps(comparison,indent=2),encoding="utf-8")
    lines=[
        "# Catalogue snapshot comparison","",f"- Decision: **{decision}**",f"- Reason: {reason}",
        f"- Previous listings: {previous_total if previous_total is not None else 'none'}",
        f"- Candidate listings: {total}",f"- Change: {delta if delta is not None else 'first snapshot'}",
        f"- Decrease: {decrease_pct:.3f}%",f"- New listings: {len(added)}",f"- Removed listings: {len(removed)}",
        f"- Existing records with core listing changes: {core_changed}",
        f"- Existing records with enriched metadata changes: {metadata_changed}",
        f"- Count mismatches (warnings): {comparison['expected_count_mismatches']}","","## Per-language comparison","","| Language | Previous | Current | Change | New | Removed | Core changes | Metadata changes |","|---|---:|---:|---:|---:|---:|---:|---:|"
    ]
    for language,values in per_language.items():
        lines.append(
            f"| {language} | {values['previous'] if values['previous'] is not None else '—'} | {values['current']} | "
            f"{values['delta'] if values['delta'] is not None else '—'} | "
            f"{values['new_listings'] if values['new_listings'] is not None else '—'} | "
            f"{values['removed_listings'] if values['removed_listings'] is not None else '—'} | "
            f"{values['core_listing_records_changed'] if values['core_listing_records_changed'] is not None else '—'} | "
            f"{values['metadata_records_changed'] if values['metadata_records_changed'] is not None else '—'} |"
        )
    lines += ["","## Listing-page metadata coverage","","| Field | Records with value |","|---|---:|"]
    for field,count in comparison["metadata_records_with_field"].items():
        lines.append(f"| {field} | {count:,} |")
    (REPORTS/"snapshot_comparison.md").write_text("\n".join(lines)+"\n",encoding="utf-8")
    print(f"[SNAPSHOT] {decision}: {reason}",flush=True)
    print(f"[COMPARE] added={len(added)} removed={len(removed)} core_changed={core_changed} metadata_changed={metadata_changed}",flush=True)
    if decision=="REJECTED_COUNT_DROP":
        return 0

    existing_file_sha256=hashlib.sha256(old_catalogue_path.read_bytes()).hexdigest() if old_catalogue_path.exists() else None
    manifest_is_current=(
        previous is not None
        and int(previous.get("catalogue_version",0))>0
        and previous.get("content_sha256")==content_sha256
        and previous.get("file_sha256")==existing_file_sha256
        and previous.get("catalogue_file")=="catalogue.json"
    )
    if manifest_is_current and previous_fingerprint==content_sha256:
        reason="Candidate content fingerprint and published file checksum match the last accepted snapshot; no files rewritten."
        comparison["decision"]="UNCHANGED"
        comparison["reason"]=reason
        (REPORTS/"snapshot_comparison.json").write_text(json.dumps(comparison,indent=2),encoding="utf-8")
        lines[2]="- Decision: **UNCHANGED**"
        lines[3]=f"- Reason: {reason}"
        (REPORTS/"snapshot_comparison.md").write_text("\\n".join(lines)+"\\n",encoding="utf-8")
        print(f"[SNAPSHOT] UNCHANGED: SHA-256 {content_sha256}; retaining version {previous.get('catalogue_version',1)}.",flush=True)
        return 0

    catalogue_version=(int(previous.get("catalogue_version",1))+1) if previous else 1
    candidate["catalogue_version"]=catalogue_version
    candidate["content_sha256"]=content_sha256

    CURRENT.mkdir(parents=True,exist_ok=True)
    HISTORY.mkdir(parents=True,exist_ok=True)
    (CURRENT/"catalogue.json").write_text(json.dumps(candidate,ensure_ascii=False,separators=(",",":")),encoding="utf-8")
    file_sha256=hashlib.sha256((CURRENT/"catalogue.json").read_bytes()).hexdigest()
    manifest={
        "schema_version":1,"catalogue_version":catalogue_version,"content_sha256":content_sha256,
        "fingerprint_algorithm":"sha256-canonical-json-v1","file_sha256":file_sha256,"date_utc":today,"generated_at_utc":generated,
        "record_count":total,"unique_movie_ids_across_languages":audit.get("unique_movie_ids_across_languages"),
        "catalogue_file":"catalogue.json","decision":decision,"comparison":comparison
    }
    (CURRENT/"manifest.json").write_text(json.dumps(manifest,indent=2),encoding="utf-8")
    history_dir=HISTORY/today
    history_dir.mkdir(parents=True,exist_ok=True)
    (history_dir/"catalogue.json").write_text(json.dumps(candidate,ensure_ascii=False,separators=(",",":")),encoding="utf-8")
    (history_dir/"manifest.json").write_text(json.dumps(manifest,indent=2),encoding="utf-8")
    return 0

if __name__=="__main__":
    sys.exit(main())
