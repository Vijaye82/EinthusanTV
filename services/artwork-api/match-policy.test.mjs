import test from "node:test";
import assert from "node:assert/strict";
import { isConfidentMovieMatch, compareMovieCandidates, normaliseMovieTitle } from "./match-policy.mjs";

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
