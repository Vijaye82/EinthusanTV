import test from "node:test";
import assert from "node:assert/strict";
import { buildSubtitleSearchAttempts, buildCanonicalSubtitleSearchUrl, supportedSubtitleFiles } from "./subtitle-search.mjs";

test("search uses separate year filter and safe fallback attempts", () => {
  assert.deepEqual(buildSubtitleSearchAttempts({title:"Jailer 2",year:"2026",imdbId:"tt00123456"}), [
    {query:"Jailer 2",year:"2026",imdbId:"123456"},
    {query:"Jailer 2",year:"2026",imdbId:""},
    {query:"Jailer 2",year:"",imdbId:""},
    {query:"",year:"",imdbId:"123456"},
  ]);
});
test("invalid year and IMDb values are omitted", () => {
  assert.deepEqual(buildSubtitleSearchAttempts({title:"A Film",year:"20xx",imdbId:"ttbad"}), [
    {query:"A Film",year:"",imdbId:""},
  ]);
});
test("query parameters are sorted and canonicalised", () => {
  assert.equal(buildCanonicalSubtitleSearchUrl("https://api.opensubtitles.com/api/v1/subtitles","ta",{query:"Jailer 2",year:"2026",imdbId:"00123456"}),
    "https://api.opensubtitles.com/api/v1/subtitles?imdb_id=123456&languages=ta&query=jailer+2&year=2026");
});
test("only valid SRT/VTT files with positive integer IDs are selectable", () => {
  assert.deepEqual(supportedSubtitleFiles([
    {file_id:10,file_name:"Tamil.srt"},{file_id:11,file_name:"captions.VTT"},
    {file_id:12,file_name:"archive.zip"},{file_id:0,file_name:"empty.srt"},
    {file_id:"bad",file_name:"bad.vtt"},
  ]), [{file_id:10,file_name:"Tamil.srt"},{file_id:11,file_name:"captions.VTT"}]);
});
