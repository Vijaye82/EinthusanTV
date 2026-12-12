#!/usr/bin/env python3
"""Validate an audit and publish an accepted catalogue snapshot.

The comparison baseline is catalogue/current/manifest.json in the checked-out
feature branch. A first snapshot is accepted when no baseline exists.
"""
import csv
import json
import sys
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(".")
REPORTS = ROOT / "reports"
CURRENT = ROOT / "catalogue" / "current"
HISTORY = ROOT / "catalogue" / "history"


def read_json(path):
    return json.loads(path.read_text(encoding="utf-8"))


def main():
    audit_path = REPORTS / "audit.json"
    listings_path = REPORTS / "movie_listings.csv"
    if not audit_path.exists() or not listings_path.exists():
        print("[PUBLISH] Missing audit.json or movie_listings.csv; nothing published.")
        return 2

    audit = read_json(audit_path)
    if not audit.get("scan_succeeded", False):
        print("[PUBLISH] Rejected: audit scan had page failures or page-limit truncation.")
        return 2

    records = []
    with listings_path.open(newline="", encoding="utf-8") as handle:
        for row in csv.DictReader(handle):
            records.append({
                "movie_id": row.get("movie_id", ""),
                "title": row.get("title", ""),
                "language": row.get("language", ""),
                "year": int(row["year"]) if row.get("year", "").isdigit() else None,
                "poster_url": row.get("poster_url") or None,
                "source_url": row.get("source_url") or None,
                "metadata_status": {
                    "year": "present" if row.get("year") else "unavailable_on_listing_page",
                    "poster": "present" if row.get("poster_url") else "unavailable_on_listing_page",
                    "detail_page_metadata": "not_collected_in_listing_audit"
                }
            })

    today = datetime.now(timezone.utc).strftime("%Y-%m-%d")
    generated = datetime.now(timezone.utc).isoformat()
    total = int(audit.get("total_language_listings", len(records)))
    by_language = audit.get("languages", {})
    candidate = {
        "schema_version": 1,
        "generated_at_utc": generated,
        "source": "https://einthusan.tv/",
        "record_count": total,
        "unique_movie_ids_across_languages": audit.get("unique_movie_ids_across_languages"),
        "languages": by_language,
        "records": records,
        "field_scope": "Official Einthusan result-listing fields only. Detail-page metadata such as stream quality, dubbed status, subtitles and trailers is not yet collected; unavailable fields are not inferred."
    }

    old_manifest_path = CURRENT / "manifest.json"
    old_catalogue_path = CURRENT / "catalogue.json"
    previous = None
    if old_manifest_path.exists() and old_catalogue_path.exists():
        previous = read_json(old_manifest_path)

    previous_total = int(previous.get("record_count", 0)) if previous else None
    delta = None if previous_total is None else total - previous_total
    decrease_pct = 0.0 if previous_total in (None, 0) or delta is None or delta >= 0 else (-delta / previous_total) * 100.0

    decision = "ACCEPTED_FIRST_SNAPSHOT" if previous is None else "ACCEPTED"
    reason = "No previous accepted snapshot exists; this is the initial baseline." if previous is None else "Listing count is higher or has not fallen by more than 1%."
    if previous is not None and decrease_pct > 1.0:
        decision = "REJECTED_COUNT_DROP"
        reason = f"Listing count fell by {decrease_pct:.3f}%, exceeding the 1% tolerance. Previous snapshot retained."

    comparison = {
        "date_utc": today,
        "generated_at_utc": generated,
        "decision": decision,
        "reason": reason,
        "previous_record_count": previous_total,
        "candidate_record_count": total,
        "delta": delta,
        "decrease_percent": round(decrease_pct, 4),
        "expected_count_mismatches": audit.get("expected_count_mismatches", 0),
        "page_failures": audit.get("pages_failed", 0),
        "truncated_filters": audit.get("filters_truncated_at_page_limit", 0),
        "per_language_counts": {key: value.get("unique_listings", 0) for key, value in by_language.items()}
    }
    (REPORTS / "snapshot_comparison.json").write_text(json.dumps(comparison, indent=2), encoding="utf-8")
    (REPORTS / "snapshot_comparison.md").write_text(
        "# Catalogue snapshot comparison\n\n"
        f"- Decision: **{decision}**\n- Reason: {reason}\n"
        f"- Previous listings: {previous_total if previous_total is not None else 'none'}\n"
        f"- Candidate listings: {total}\n- Change: {delta if delta is not None else 'first snapshot'}\n"
        f"- Decrease: {decrease_pct:.3f}%\n- Count mismatches (warnings): {comparison['expected_count_mismatches']}\n",
        encoding="utf-8"
    )
    print(f"[SNAPSHOT] {decision}: {reason}", flush=True)

    if decision == "REJECTED_COUNT_DROP":
        return 0

    CURRENT.mkdir(parents=True, exist_ok=True)
    HISTORY.mkdir(parents=True, exist_ok=True)
    (CURRENT / "catalogue.json").write_text(json.dumps(candidate, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    manifest = {
        "schema_version": 1,
        "date_utc": today,
        "generated_at_utc": generated,
        "record_count": total,
        "unique_movie_ids_across_languages": audit.get("unique_movie_ids_across_languages"),
        "catalogue_file": "catalogue.json",
        "decision": decision,
        "comparison": comparison
    }
    (CURRENT / "manifest.json").write_text(json.dumps(manifest, indent=2), encoding="utf-8")
    history_dir = HISTORY / today
    history_dir.mkdir(parents=True, exist_ok=True)
    (history_dir / "catalogue.json").write_text(json.dumps(candidate, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    (history_dir / "manifest.json").write_text(json.dumps(manifest, indent=2), encoding="utf-8")
    return 0


if __name__ == "__main__":
    sys.exit(main())
