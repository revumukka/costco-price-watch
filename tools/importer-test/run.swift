// Runs the Costco receipts importer script against a mocked costco.com page in JavaScriptCore.
// Usage (macOS): swift tools/importer-test/run.swift
import Foundation
import JavaScriptCore

let root = URL(fileURLWithPath: #filePath).deletingLastPathComponent()
let harness = try String(contentsOf: root.appendingPathComponent("harness.js"), encoding: .utf8)
let importer = try String(contentsOf: root.appendingPathComponent("../../app/src/main/assets/costco_receipts.js"), encoding: .utf8)
  .replacingOccurrences(of: "__LOOKBACK_MONTHS__", with: "6")
let ctx = JSContext()!
var failed = false
ctx.exceptionHandler = { _, value in
  print("JS exception: \(value?.toString() ?? "?")")
  failed = true
}
ctx.evaluateScript(harness)
ctx.evaluateScript(importer)
// Microtasks drain after each evaluation; give chained awaits a few extra turns.
for _ in 0..<50 { ctx.evaluateScript("void 0") }
let result = ctx.evaluateScript("results()")?.toString() ?? "no result"
print(result)
exit(result.hasPrefix("PASS") && !failed ? 0 : 1)
