import test from "node:test";
import assert from "node:assert/strict";
import { buildSubtitleSearchAttempts, buildCanonicalSubtitleSearchUrl, supportedSubtitleFiles } from "./subtitle-search.mjs";

test("search uses IMDb and TMDB identifiers separately from title/year filters", () => {
  assert.deepEqual(buildSubtitleSearchAttempts({
    title:"Jailer 2",year:"2026",imdbId:"tt00123456",tmdbId:"001234",aliases:["Jailer II","Jailer 2"],
  }), [
    {mode:"imdb",query:"",year:"",imdbId:"123456",tmdbId:""},
    {mode:"tmdb",query:"",year:"",imdbId:"",tmdbId:"1234"},
    {mode:"title-year",query:"Jailer 2",year:"2026",imdbId:"",tmdbId:""},
    {mode:"release-name",query:"2026 - Jailer 2",year:"",imdbId:"",tmdbId:""},
    {mode:"title",query:"Jailer 2",year:"",imdbId:"",tmdbId:""},
    {mode:"title-year",query:"Jailer II",year:"2026",imdbId:"",tmdbId:""},
    {mode:"release-name",query:"2026 - Jailer II",year:"",imdbId:"",tmdbId:""},
    {mode:"title",query:"Jailer II",year:"",imdbId:"",tmdbId:""},
  ]);
});
test("invalid year and malformed identifiers are omitted", () => {
  assert.deepEqual(buildSubtitleSearchAttempts({title:"A Film",year:"20xx",imdbId:"ttbad",tmdbId:"bad"}), [
    {mode:"title",query:"A Film",year:"",imdbId:"",tmdbId:""},
  ]);
});
test("year is only included with a query and parameters are sorted", () => {
  const url=buildCanonicalSubtitleSearchUrl("https://api.opensubtitles.com/api/v1/subtitles","ta",{
    mode:"title-year",query:"Jailer 2",year:"2026",imdbId:"",tmdbId:"",
  });
  assert.equal(url,"https://api.opensubtitles.com/api/v1/subtitles?languages=ta&query=jailer+2&year=2026");
});
test("TMDB ID lookup adds movie type and strips leading zeroes", () => {
  const url=buildCanonicalSubtitleSearchUrl("https://api.opensubtitles.com/api/v1/subtitles","ta",{
    mode:"tmdb",query:"",year:"",imdbId:"",tmdbId:"001234",
  });
  assert.equal(url,"https://api.opensubtitles.com/api/v1/subtitles?languages=ta&tmdb_id=1234&type=movie");
});
test("accepts positive OpenSubtitles file IDs even when release names have no extension", () => {
  assert.deepEqual(supportedSubtitleFiles([
    {file_id:10,file_name:"Jailer.2.2026.1080p.AMZN.WEB-DL.eng"},
    {file_id:11,file_name:"Jailer 2 (2026)"},
    {file_id:12,file_name:"Tamil.ass"},
    {file_id:0,file_name:"empty.srt"},
    {file_id:"bad",file_name:"bad.vtt"},
    {file_id:-1,file_name:"negative"},
  ]), [
    {file_id:10,file_name:"Jailer.2.2026.1080p.AMZN.WEB-DL.eng"},
    {file_id:11,file_name:"Jailer 2 (2026)"},
    {file_id:12,file_name:"Tamil.ass"},
  ]);
});
