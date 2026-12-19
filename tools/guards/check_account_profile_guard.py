#!/usr/bin/env python3
"""Regression fixture for the Einthusan account DOM shown in the supplied screenshots.

This checks the exact six-column list shape and active-cell marker, and asserts
that the Kotlin adapter keeps account activity separate from membership data.
"""
from html.parser import HTMLParser
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SOURCE = (ROOT / "app/src/main/java/tv/einthusan/app/account/EinthusanAccountRepository.kt").read_text()
MODEL = (ROOT / "app/src/main/java/tv/einthusan/app/account/AccountRepository.kt").read_text()
UI = (ROOT / "app/src/main/java/tv/einthusan/app/MainActivity.kt").read_text()

FIXTURE = """
<section id="PGAccount"><section id="content"><div class="wrapper">
<div class="profile"><div class="header"><div class="details">
<div><label>Active</label><p><time datetime="2026-12-17T11:50:56Z" title="Dec 17, 2026 11:50 GMT+00:00">1 day 4 hrs ago</time></p></div>
<div><label>Registration</label><p><time datetime="2012-11-23T14:14:22Z" title="Nov 23, 2012 14:14 GMT+00:00">14 years ago</time></p></div>
</div></div></div>
<div class="payments"><h4>Payment History</h4><ul class="table">
<li class="th"><p>Status</p><p>Date</p><p>Amount</p><p>Purchaser ID</p><p>Subscription</p><p>Expiry</p></li>
<li><p>Completed</p><p><time title="Mar 04, 2013 00:00 GMT+00:00">14 years ago</time></p><p>$ 20 USD</p><p>test@example.invalid</p><p>Premium Lifetime</p><p><time title="Dec 01, 2022 00:00 GMT+00:00">4 years ago</time></p></li>
<li><p class="active">Completed</p><p class="active"><time title="Dec 31, 2024 14:36 GMT+00:00">2 years ago</time></p><p class="active">$ 14 USD</p><p class="active">test@example.invalid</p><p class="active">Premium Three Years</p><p class="active"><time title="Dec 31, 2027 14:36 GMT+00:00">in 1 year</time></p></li>
</ul></div></section></section>
"""

class Rows(HTMLParser):
    def __init__(self):
        super().__init__()
        self.in_list = False
        self.in_row = False
        self.in_cell = False
        self.cell_active = False
        self.rows = []
        self.row = None
        self.cell = None
        self.time_title = None

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        classes = attrs.get("class", "").split()
        if tag == "ul" and "table" in classes:
            self.in_list = True
        elif self.in_list and tag == "li":
            self.in_row = True
            self.row = {"active": "active" in classes, "cells": []}
        elif self.in_row and tag == "p":
            self.in_cell = True
            self.cell_active = "active" in classes
            self.cell = {"text": "", "title": None, "active": self.cell_active}
        elif self.in_cell and tag == "time":
            self.time_title = attrs.get("title")

    def handle_data(self, data):
        if self.in_cell and self.cell is not None:
            self.cell["text"] += data

    def handle_endtag(self, tag):
        if tag == "time":
            pass
        elif tag == "p" and self.in_cell:
            self.cell["text"] = self.cell["text"].strip()
            self.cell["title"] = self.time_title
            self.row["cells"].append(self.cell)
            self.cell = None
            self.time_title = None
            self.in_cell = False
        elif tag == "li" and self.in_row:
            self.rows.append(self.row)
            self.row = None
            self.in_row = False
        elif tag == "ul" and self.in_list:
            self.in_list = False

parser = Rows()
parser.feed(FIXTURE)
header, *payments = parser.rows
assert [c["text"] for c in header["cells"]] == [
    "Status", "Date", "Amount", "Purchaser ID", "Subscription", "Expiry"
]
assert len(payments) == 2, f"expected both payment records, got {len(payments)}"
assert payments[0]["cells"][4]["text"] == "Premium Lifetime"
assert payments[0]["cells"][5]["title"].startswith("Dec 01, 2022")
assert payments[1]["cells"][4]["text"] == "Premium Three Years"
assert payments[1]["cells"][5]["title"].startswith("Dec 31, 2027")
assert all(cell["active"] for cell in payments[1]["cells"]), "second row active-cell marker not detected"
assert "isActive = row.hasClass(\"active\") || row.select(\".active\").isNotEmpty()" in SOURCE
assert "isActive: Boolean = false" in MODEL
assert 'AccountInlineDetail("ACTIVE", profile.active ?: "Not available")' in UI
assert 'AccountInlineDetail("REGISTRATION", profile.registration ?: registration ?: "Not available")' in UI
assert 'val paragraphCells = row.select("p")' in SOURCE
assert 'val paymentLists = document.select("ul.table").filter { list ->' in SOURCE
assert "paymentLists = (accountSection?.select(\"ul.table\") ?: document.select(\"ul.table\"))" in SOURCE
assert 'headers.getOrNull(3)?.takeIf { it.isNotBlank() } ?: "Purchaser ID"' in UI
assert 'headers.getOrNull(5)?.takeIf { it.isNotBlank() } ?: "Expiry"' in UI
assert 'AccountInlineDetail("REGISTRATION", profile.registrationAtEpochMs?.let { rememberAccountRelativeTime(it) } ?: profile.registration ?: registration ?: "Not available")' in UI
assert "activeAtEpochMs: Long? = null" in MODEL
assert "registrationAtEpochMs: Long? = null" in MODEL
assert "profile.active ?: membershipSummary" not in UI
assert "payment.isActive" in UI
assert "profile.payments.take(3)" in SOURCE

# Movie Details must read the same stable ID key that its toggle callback writes.
assert "selectedMovie!!.id in favourites" in UI
assert "selectedMovie!!.title in favourites" not in UI

# My List saving belongs on Movie Details; shared poster cards stay poster-only.
tile = UI[UI.index("private fun SearchMovieTile("): ]
assert "Keep save/remove available directly on every shared search tile." not in tile
assert 'Text(if (saved) "✓" else "+",' not in tile

# The supplied live DOM uses plain <li> transaction rows (not li.flex).
assert 'list.children().filter { it.tagName() == "li" && !it.hasClass("th") }' in SOURCE
assert 'val paymentLists = (accountSection?.select("ul.table") ?: document.select("ul.table"))' in SOURCE

# My List must merge saved Search/discovery snapshots, not just the Home catalogue.
assert "restoreSavedMovieSnapshots(context)" in UI
assert "persistSavedMovieSnapshots(context, savedMovieSnapshots)" in UI
assert "savedMovieSnapshots = (savedMovieSnapshots.filterNot { it.id == movieId } + movie)" in UI
assert "(catalogueMovies + savedMovieSnapshots)" in UI
assert "SAVED_MOVIE_SNAPSHOTS_KEY" in UI

print("Account DOM fixture and shared search save/remove control checks passed.")
