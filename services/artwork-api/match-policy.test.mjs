import test from "node:test";
import assert from "node:assert/strict";
import { isConfidentMovieMatch, compareMovieCandidates, normaliseMovieTitle, selectMusicCredits, findExactMovieIdentityMatch } from "./match-policy.mjs";

const haikuTamil2026 = {
  title: "Haiku",
  original_title: "Haiku",
  release_date: "2026-10-23",
  original_language: "ta",
  poster_path: "/haiku-poster.jpg",
};


test("normalises ampersand and the word and to the same title in both directions", () => {
  const tmdbAmpersandTitle = normaliseMovieTitle("Vishwanath & Sons");
  const einthusanAndTitle = normaliseMovieTitle("Vishwanath and Sons");
  const einthusanAmpersandTitle = normaliseMovieTitle("Vishwanath & Sons");
  const tmdbAndTitle = normaliseMovieTitle("Vishwanath and Sons");

  assert.equal(tmdbAmpersandTitle, einthusanAndTitle);
  assert.equal(einthusanAmpersandTitle, tmdbAndTitle);
  assert.equal(tmdbAmpersandTitle, "vishwanath and sons");
});

test("canonical ampersand spelling retains the existing confident-match safeguards", () => {
  const movie = {
    ...haikuTamil2026,
    title: "Vishwanath & Sons",
    original_title: "Vishwanath & Sons",
  };
  assert.equal(normaliseMovieTitle(movie.title), normaliseMovieTitle("Vishwanath and Sons"));
  assert.equal(isConfidentMovieMatch(movie, {
    similarity: 1, year: 2026, language: "Tamil",
  }), true);
  assert.equal(isConfidentMovieMatch({ ...movie, release_date: "2025-01-01" }, {
    similarity: 1, year: 2026, language: "Tamil",
  }), false);
});

test("accepts exact title, year and Tamil original-language match", () => {
  assert.equal(isConfidentMovieMatch(haikuTamil2026, {
    similarity: 1, year: 2026, language: "Tamil",
  }), true);
});

test("accepts an exact-title, exact-year dubbed edition from another original language", () => {
  assert.equal(isConfidentMovieMatch({
    ...haikuTamil2026, original_language: "te",
  }, { similarity: 1, year: 2026, language: "Tamil" }), true);
});

test("rejects cross-language matches unless title is exact and year is confirmed", () => {
  assert.equal(isConfidentMovieMatch({
    ...haikuTamil2026, original_language: "te",
  }, { similarity: 0.98, year: 2026, language: "Tamil" }), false);
  assert.equal(isConfidentMovieMatch({
    ...haikuTamil2026, original_language: "te",
  }, { similarity: 1, year: null, language: "Tamil" }), false);
});

test("rejects same-title film from a different year", () => {
  assert.equal(isConfidentMovieMatch({
    ...haikuTamil2026, release_date: "2020-01-01",
  }, { similarity: 1, year: 2026, language: "Tamil" }), false);
});

test("rejects candidates with no release year when catalogue year is known", () => {
  assert.equal(isConfidentMovieMatch({
    ...haikuTamil2026, release_date: "",
  }, { similarity: 1, year: 2026, language: "Tamil" }), false);
});

test("rejects candidates whose title similarity is below the stricter threshold", () => {
  assert.equal(isConfidentMovieMatch(haikuTamil2026, {
    similarity: 0.89, year: 2026, language: "Tamil",
  }), false);
});

test("still allows a strong match when the catalogue has no year", () => {
  assert.equal(isConfidentMovieMatch(haikuTamil2026, {
    similarity: 1, year: null, language: "Tamil",
  }), true);
});

test("prefers Tamil original-language artwork over a better-populated dubbed match", () => {
  const tamil = {
    movie: { original_language: "ta", poster_path: null },
    similarity: 0.95,
  };
  const teluguDub = {
    movie: { original_language: "te", poster_path: "/wrong-dub-poster.jpg" },
    similarity: 1,
  };
  assert.ok(compareMovieCandidates(tamil, teluguDub, "ta") < 0);
});


test("selects TMDB Music department composer and music director credits with person IDs", () => {
  const credits = selectMusicCredits([
    { id: 123, name: "A. R. Rahman", department: "Sound", job: "Original Music Composer" },
    { id: 123, name: "A. R. Rahman", department: "Music", job: "Composer" },
    { id: 456, name: "Someone Else", department: "Directing", job: "Director" },
    { id: 789, name: "Music Editor", department: "Editing", job: "Music Editor" },
    { id: 321, name: "Music Director", department: "Music", job: "Music Director" },
    { id: 0, name: "Missing ID", department: "Music", job: "Composer" },
    { id: 654, name: "", department: "Music", job: "Composer" },
  ]);
  assert.deepEqual(credits, [
    { personId: "123", name: "A. R. Rahman", job: "Original Music Composer", department: "Sound" },
    { personId: "123", name: "A. R. Rahman", job: "Composer", department: "Music" },
    { personId: "321", name: "Music Director", job: "Music Director", department: "Music" },
  ]);
});

test("accepts exact composer jobs under Sound and Music but rejects unrelated Sound jobs", () => {
  assert.deepEqual(selectMusicCredits([
    { id: 10, name: "Composer", department: "Sound", job: "Composer" },
    { id: 11, name: "Score Composer", department: "Sound", job: "Original Score" },
    { id: 12, name: "Sound Editor", department: "Sound", job: "Sound Editor" },
    { id: 13, name: "Music Editor", department: "Editing", job: "Music Editor" },
  ]), [
    { personId: "10", name: "Composer", job: "Composer", department: "Sound" },
    { personId: "11", name: "Score Composer", job: "Original Score", department: "Sound" },
  ]);
});

test("returns an empty music credit list for missing or non-array crew", () => {
  assert.deepEqual(selectMusicCredits(null), []);
  assert.deepEqual(selectMusicCredits({}), []);
});


test("resolves an IMDb lookup candidate only for exact normalized title and year", () => {
  const candidates = [
    { id: 101, title: "Jailer 2", original_title: "Jailer 2", release_date: "2026-08-14" },
    { id: 102, title: "Jailer", original_title: "Jailer", release_date: "2023-08-10" },
    { id: 103, title: "Jailer 2", original_title: "Jailer 2", release_date: "2025-12-31" },
  ];
  assert.equal(findExactMovieIdentityMatch(candidates, "Jailer 2", "2026")?.id, 101);
  assert.equal(findExactMovieIdentityMatch(candidates, "Jailer 2", "2025")?.id, 103);
  assert.equal(findExactMovieIdentityMatch(candidates, "Jailer 2", "2024"), null);
  assert.equal(findExactMovieIdentityMatch(candidates, "Jailer", "2026"), null);
});

test("rejects ambiguous exact-title and exact-year TMDB results", () => {
  assert.equal(findExactMovieIdentityMatch([
    { id: 201, title: "Jailer 2", release_date: "2026-01-01" },
    { id: 202, title: "Jailer 2", original_title: "Jailer 2", release_date: "2026-02-01" },
  ], "Jailer 2", "2026"), null);
});

test("rejects missing year, missing title, and malformed identity candidates", () => {
  assert.equal(findExactMovieIdentityMatch([{ id: 1, title: "Jailer 2", release_date: "2026-01-01" }], "Jailer 2", ""), null);
  assert.equal(findExactMovieIdentityMatch([{ id: 1, title: "Jailer 2", release_date: "2026-01-01" }], "", "2026"), null);
  assert.equal(findExactMovieIdentityMatch([{ id: 1, title: "Jailer 2", release_date: "" }], "Jailer 2", "2026"), null);
});
