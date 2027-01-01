const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const test = require("node:test");
const { assessLinkRisk } = require("./linkRisk");

const datasetPath = path.resolve(
  __dirname,
  "../app/src/main/assets/test_urls.json"
);
const dataset = JSON.parse(fs.readFileSync(datasetPath, "utf8"));

test("the labeled evaluation URLs agree with the cloud classifier", () => {
  assert.ok(dataset.length >= 30, "Use at least 30 labeled test URLs.");
  for (const sample of dataset) {
    assert.equal(
      assessLinkRisk(sample.url).verdict,
      sample.expected,
      `Unexpected label for ${sample.url}`
    );
  }
});

test("the cloud classifier flags non-HTTPS and risky URL indicators", () => {
  assert.equal(assessLinkRisk("http://safe.example").verdict, "suspicious");
  assert.equal(assessLinkRisk("https://account-login.example").verdict, "suspicious");
  assert.equal(assessLinkRisk("https://192.0.2.1").verdict, "suspicious");
  assert.equal(assessLinkRisk("https://wikipedia.org").verdict, "not suspicious");
});
