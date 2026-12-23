/* Mock costco.com page environment for assets/costco_receipts.js (run with run.swift on macOS). */
var window = globalThis;
var messages = [];
var calls = [];
window.CostcoPriceWatchBridge = { postMessage: function (s) { messages.push(JSON.parse(s)); } };
var store = { idToken: 'tok123', clientID: 'cid-456' };
window.localStorage = { getItem: function (k) { return store[k] || null; } };
window.sessionStorage = { getItem: function () { return null; } };
window.setTimeout = function (fn) { Promise.resolve().then(fn); return 0; };

var R1 = { transactionBarcode: '21000100000002612050001', transactionDate: '2026-12-05', warehouseNumber: 1001,
  warehouseName: 'MAIN', total: 49.99, totalItemCount: 1,
  itemArray: [{ itemNumber: '1648210', itemDescription01: 'HUGGIES', unit: 1, amount: 49.99 }] };
var R2 = { transactionBarcode: '21000100000002612100002', transactionDate: '2026-12-10', warehouseNumber: 1001,
  warehouseName: 'MAIN', total: 3.99, totalItemCount: 1 };
var R2_DETAIL = { transactionBarcode: R2.transactionBarcode,
  itemArray: [{ itemNumber: '782796', itemDescription01: 'KS WATER', unit: 1, amount: 3.99 }] };
var G1 = { transactionBarcode: '31000300000002612110003', receiptType: 'Gas Station', transactionDate: '2026-12-11', totalItemCount: 1 };
var listCalls = 0;

window.fetch = function (url, init) {
  var body = JSON.parse(init.body);
  calls.push({ url: url, headers: init.headers, query: body.query, variables: body.variables, credentials: init.credentials });
  var payload;
  if (body.query.indexOf('$barcode') >= 0) {
    payload = { data: { receiptsWithCounts: { receipts: [R2_DETAIL] } } };
  } else if (body.query.indexOf('instantSavings') >= 0) {
    payload = { errors: [{ message: 'Cannot query field "instantSavings" on type "Receipt".' }], data: null };
  } else {
    listCalls++;
    var receipts = listCalls === 1 ? [R1, R2, G1] : listCalls === 2 ? [R1] : [];
    payload = { data: { receiptsWithCounts: { receipts: receipts } } };
  }
  var text = JSON.stringify(payload);
  return Promise.resolve({ status: 200, ok: true, text: function () { return Promise.resolve(text); } });
};

function results() {
  var failures = [];
  function check(cond, msg) { if (!cond) { failures.push(msg); } }
  var done = messages.filter(function (m) { return m.type === 'done'; })[0];
  var errors = messages.filter(function (m) { return m.type === 'error'; });
  var receipts = [].concat.apply([], messages.filter(function (m) { return m.type === 'receipts'; }).map(function (m) { return m.receipts; }));
  check(errors.length === 0, 'unexpected error: ' + JSON.stringify(errors));
  check(!!done, 'no done message');
  check(done && done.count === 3, 'expected 3 unique receipts, got ' + (done && done.count));
  check(receipts.length === 3, 'expected 3 receipts posted, got ' + receipts.length);
  var r2 = receipts.filter(function (r) { return r.transactionBarcode === R2.transactionBarcode; })[0];
  check(r2 && r2.itemArray && r2.itemArray.length === 1, 'detail query did not fill itemArray for R2');
  check(calls.every(function (c) { return c.url === 'https://ecom-api.costco.com/ebusiness/order/v1/orders/graphql'; }), 'wrong endpoint');
  check(calls.every(function (c) { return c.headers['Costco-X-Authorization'] === 'Bearer tok123'; }), 'missing bearer token');
  check(calls.every(function (c) { return c.headers['Costco-X-Wcs-Clientid'] === 'cid-456'; }), 'missing client id');
  check(calls.filter(function (c) { return c.query.indexOf('$barcode') >= 0; }).length === 1, 'expected exactly one detail query (gas skipped)');
  var later = calls.slice(1).filter(function (c) { return c.query.indexOf('$barcode') < 0; });
  check(later.length > 0 && later.every(function (c) { return c.query.indexOf('instantSavings') < 0; }), 'pruned field was queried again');
  check(calls[0].variables.documentType === 'all' && calls[0].variables.documentSubType === 'all', 'documentType/subType not "all"');
  check(/^\d{2}\/\d{2}\/\d{4}$/.test(calls[0].variables.startDate), 'dates should be MM/DD/YYYY: ' + calls[0].variables.startDate);
  var progress = messages.filter(function (m) { return m.type === 'progress'; }).length;
  check(progress === 6, 'expected 6 monthly chunks, got ' + progress);
  return failures.length ? 'FAIL\n' + failures.join('\n') : 'PASS (' + calls.length + ' requests, ' + receipts.length + ' receipts)';
}
