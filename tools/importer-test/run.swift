// Runs the Costco receipts importer (and the document-start header capture) against mocked
// costco.com pages in JavaScriptCore, one fresh context per scenario.
// Usage (macOS): swift tools/importer-test/run.swift
import Foundation
import JavaScriptCore

let root = URL(fileURLWithPath: #filePath).deletingLastPathComponent()
let assets = root.appendingPathComponent("../../app/src/main/assets")
let harness = try String(contentsOf: root.appendingPathComponent("harness.js"), encoding: .utf8)
let importerTemplate = try String(contentsOf: assets.appendingPathComponent("costco_receipts.js"), encoding: .utf8)
let capture = try String(contentsOf: assets.appendingPathComponent("costco_capture.js"), encoding: .utf8)

// (scenario, attempt, install capture script)
let scenarios: [(String, Int, Bool)] = [
  ("legacy", 1, true),
  ("member", 1, true),
  ("msal", 1, true),
  ("captured", 1, true),
  ("navigate", 1, true),
  ("attempt2", 2, true),
  ("cookie", 2, true),
  ("signedout", 1, true),
]

var allPassed = true
for (name, attempt, installCapture) in scenarios {
  let ctx = JSContext()!
  var failed = false
  ctx.exceptionHandler = { _, value in
    print("JS exception in \(name): \(value?.toString() ?? "?")")
    failed = true
  }
  ctx.evaluateScript("var SCENARIO = '\(name)';")
  ctx.evaluateScript(harness)
  if installCapture { ctx.evaluateScript(capture) }
  ctx.evaluateScript("preImport();")
  let importer = importerTemplate
    .replacingOccurrences(of: "__LOOKBACK_MONTHS__", with: "6")
    .replacingOccurrences(of: "__ATTEMPT__", with: String(attempt))
  ctx.evaluateScript(importer)
  for _ in 0..<200 { ctx.evaluateScript("void 0") }
  let result = ctx.evaluateScript("results()")?.toString() ?? "no result"
  print(result)
  if failed || !result.hasPrefix("PASS") { allPassed = false }
}
exit(allPassed ? 0 : 1)
