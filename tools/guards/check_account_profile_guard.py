#!/usr/bin/env python3
"""Behavioural fixture for the supplied Einthusan PGAccount HTML structure."""
from html.parser import HTMLParser
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SOURCE = (ROOT / "app/src/main/java/tv/einthusan/app/account/EinthusanAccountRepository.kt").read_text()
PARSER = (ROOT / "app/src/main/java/tv/einthusan/app/account/AccountProfileHtmlParser.kt").read_text()
MODEL = (ROOT / "app/src/main/java/tv/einthusan/app/account/AccountRepository.kt").read_text()
UI = (ROOT / "app/src/main/java/tv/einthusan/app/MainActivity.kt").read_text()
FIXTURE = (ROOT / "tools/fixtures/einthusan_account_profile.html").read_text()


class FixtureParser(HTMLParser):
    def __init__(self):
        super().__init__()
        self.details = {}
        self.rows = []
        self.row = None
        self.cell = None
        self.in_details = False
        self.label = None
        self.value = None
        self.in_label = False
        self.in_detail_time = False
        self.in_list = False
        self.in_row = False
        self.in_cell = False
        self.time_title = None

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        classes = attrs.get("class", "").split()
        if tag == "div" and "details" in classes:
            self.in_details = True
        elif self.in_details and tag == "label":
            self.label = ""
            self.value = {"text": "", "title": None}
            self.in_label = True
        elif self.in_details and tag == "time" and self.value is not None:
            self.value["title"] = attrs.get("title")
            self.in_detail_time = True
        if tag == "ul" and "table" in classes:
            self.in_list = True
        elif self.in_list and tag == "li":
            self.in_row = True
            self.row = {"header": "th" in classes, "cells": []}
        elif self.in_row and tag == "p":
            self.in_cell = True
            self.cell = {"text": "", "title": None, "active": "active" in classes}
        elif self.in_cell and tag == "time":
            self.time_title = attrs.get("title")

    def handle_data(self, data):
        if self.in_label and self.label is not None:
            self.label += data
        if self.in_detail_time and self.value is not None:
            self.value["text"] += data
        if self.in_cell and self.cell is not None:
            self.cell["text"] += data

    def handle_endtag(self, tag):
        if tag == "label":
            self.in_label = False
        elif tag == "time" and self.in_details:
            self.in_detail_time = False
        elif tag == "p" and self.in_cell:
            self.cell["text"] = self.cell["text"].strip()
            self.cell["title"] = self.time_title
            self.row["cells"].append(self.cell)
            self.cell, self.time_title, self.in_cell = None, None, False
        elif tag == "li" and self.in_row:
            self.rows.append(self.row)
            self.row, self.in_row = None, False
        elif tag == "ul" and self.in_list:
            self.in_list = False
        elif tag == "div" and self.in_details and self.label is not None and self.value is not None:
            label = self.label.strip().lower()
            if label in {"active", "registration"}:
                self.details[label] = {"text": self.value["text"].strip(), "title": self.value["title"]}
            self.label, self.value = None, None


parser = FixtureParser()
parser.feed(FIXTURE)
assert parser.details["active"]["text"] == "1 day 4 hrs ago"
assert parser.details["registration"]["text"] == "14 years ago"
header, *payments = parser.rows
assert [cell["text"] for cell in header["cells"]] == [
    "Status", "Date", "Amount", "Purchaser ID", "Subscription", "Expiry"
]
assert len(payments) == 2
assert [row["cells"][4]["text"] for row in payments] == [
    "Premium Lifetime", "Premium Three Years"
]
assert payments[0]["cells"][5]["title"].startswith("Dec 01, 2022")
assert payments[1]["cells"][5]["title"].startswith("Dec 31, 2027")
assert all(cell["active"] for cell in payments[1]["cells"])

# Stable behaviour contracts only; avoid asserting implementation-specific selectors.
assert "active: String?" in MODEL and "registration: String?" in MODEL
assert "payments: List<AccountPayment>" in MODEL
assert 'AccountInlineDetail("ACTIVE", profile.active ?: "Not available")' in UI
assert 'AccountInlineDetail("REGISTRATION", profile.registration ?: registration ?: "Not available")' in UI
assert "profile.payments.take(3)" in SOURCE
assert "AccountProfileHtmlParser.parse(html)" in SOURCE
assert "Jsoup.parse(html)" in PARSER
assert "AccountProfileHtmlParser.parse(html)" in SOURCE
assert "payment.isActive" in UI

# Account page regression contract: preserve absolute values and derive relative ages
# only from those displayed values, with a one-shot TV-clock sample (no ticker).
active_block = """AccountInlineDetail("ACTIVE", profile.active ?: "Not available")
                rememberAccountRelativeTime(profile.active)?.let { relative ->
                    Text(relative, color = TextMuted, fontSize = 9.sp, maxLines = 1)
                }"""
registration_block = """AccountInlineDetail("REGISTRATION", profile.registration ?: registration ?: "Not available")
                rememberAccountRelativeTime(profile.registration ?: registration)?.let { relative ->
                    Text(relative, color = TextMuted, fontSize = 9.sp, maxLines = 1)
                }"""
assert active_block in UI, "Active absolute date/relative age layout changed"
assert registration_block in UI, "Registration absolute date/relative age layout changed"
relative_helper_start = UI.rfind("private fun rememberAccountRelativeTime")
assert relative_helper_start >= 0, "Account relative-date helper missing"
relative_helper_end = UI.find("private fun AccountDetailCard", relative_helper_start)
relative_helper = UI[relative_helper_start:relative_helper_end if relative_helper_end >= 0 else None]
assert "remember(displayDate)" in relative_helper, "Relative age must be sampled once per displayed date"
assert 'SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.UK)' in relative_helper
assert 'TimeZone.getTimeZone("UTC")' in relative_helper
assert "System.currentTimeMillis()" in relative_helper
assert "delay(" not in relative_helper and "while (" not in relative_helper, "Do not add a repeating Account-page timer"
assert 'Text("Payment History"' in UI and "AccountPaymentTable(profile.paymentHeaders, profile.payments)" in UI
assert 'AccountDetailCard("LOCATION"' in UI and 'AccountDetailCard("IP ADDRESS"' in UI

# Movie Details must read the same stable ID key that its toggle callback writes.
assert "selectedMovie!!.id in favourites" in UI
assert "selectedMovie!!.title in favourites" not in UI

# My List saving belongs on Movie Details; shared poster cards stay poster-only.
tile = UI[UI.index("private fun SearchMovieTile("): ]
assert "Keep save/remove available directly on every shared search tile." not in tile
assert 'Text(if (saved) "✓" else "+",' not in tile

# My List must merge saved Search/discovery snapshots, not just the Home catalogue.
assert "restoreSavedMovieSnapshots(context)" in UI
assert "persistSavedMovieSnapshots(context, savedMovieSnapshots)" in UI
assert "savedMovieSnapshots = (savedMovieSnapshots.filterNot { it.id == movieId } + movie)" in UI
assert "(catalogueMovies + savedMovieSnapshots)" in UI
assert "SAVED_MOVIE_SNAPSHOTS_KEY" in UI

# Home Test Shelf uses the standard MovieShelf when audit-backed movies exist,
# and retains a focusable empty state while the audit has no composer films.
test_shelf_start = UI.index("val testShelfTitle = testShelfComposer?")
test_shelf_end = UI.index("private fun BrandMark", test_shelf_start)
test_shelf_block = UI[test_shelf_start:test_shelf_end]
assert "downEntryFocus = testShelfEntryFocus" in UI
assert "upEntryFocus = recommendationsEntryFocus" in test_shelf_block
assert "firstItemFocusRequester = testShelfEntryFocus" in test_shelf_block
assert "Key.DirectionUp" in test_shelf_block
assert "recommendationsEntryFocus.requestFocus()" in test_shelf_block
assert "homeContentScrollState.animateScrollBy(" in test_shelf_block
assert "LaunchedEffect(auditSnapshotReady, language)" in UI
assert 'val shelfLanguage = if (language == "All")' in UI
assert "findComposerLanguages(minimumMovieCount = 8)" in UI
assert "findComposerNames(it, minimumMovieCount = 8)" in UI
assert "findMoviesByComposer(composer, shelfLanguage)" in UI
database = (ROOT / "app/src/main/java/tv/einthusan/app/catalogue/CatalogueDatabase.kt").read_text()
assert "fun findComposerLanguages(minimumMovieCount: Int = 8): List<String>" in database
# Composer eligibility is aggregated in Kotlin because verified aliases must be
# unioned by canonical identity. Each source row is grouped by movie ID, then
# inserted into a Set before the minimum threshold is applied.
assert "fun findComposerNames(language: String, minimumMovieCount: Int = 8)" in database
assert "WHERE LOWER(TRIM(p.language)) = ?" in database
assert "GROUP BY TRIM(p.name), m.movie_id" in database
assert "groups.getOrPut(language to identity) { linkedSetOf() }.add(movieId)" in database
assert "entry.second.add(movieId)" in database
assert "groups.values.filter { it.second.size >= minimum }" in database
assert "fun findMoviesByComposer(name: String, language: String)" in database
assert "WHERE LOWER(TRIM(m.language)) = ? AND LOWER(TRIM(p.language)) = ?" in database
assert "LOWER(TRIM(p.name)) IN ($placeholders)" in database
assert '"home-test-musical"' in test_shelf_block
assert 'language = record.getAsString("language").orEmpty().replaceFirstChar { it.titlecase(Locale.ROOT) }' in UI
assert '.shuffled(kotlin.random.Random(seed xor 0x5DEECE66DL))' in UI
assert '}.take(20)' in UI
assert 'ShelfHeading(testShelfTitle, null)' in test_shelf_block
assert 'if (subtitle != null) Text(subtitle' in UI
assert 'random films from the daily audit' not in test_shelf_block

print("Account DOM, Home Test Shelf focus, and shared search save/remove guards passed.")
