/*
 * Costco Price Watch receipt importer. Runs INSIDE the costco.com page the user signed in to,
 * using that page's own session (no credentials are read, stored or automated).
 *
 * It calls the same GraphQL endpoint the costco.com "Orders & Purchases" page uses:
 *   POST https://ecom-api.costco.com/ebusiness/order/v1/orders/graphql
 *   headers: costco-x-authorization: Bearer <localStorage.idToken>,
 *            costco-x-wcs-clientId: <localStorage.clientID>, client-identifier, costco.env, costco.service
 *   query:   receiptsWithCounts(startDate, endDate, documentType: "all", documentSubType: "all")
 *            (falls back to the legacy receipts(startDate, endDate) query)
 *   detail:  receiptsWithCounts(barcode, documentType: "warehouse") when a list entry has no items
 *
 * Results are posted back to the app with CostcoPriceWatchBridge.postMessage(JSON).
 * Placeholders replaced by the app: __LOOKBACK_MONTHS__
 */
(function () {
  'use strict';
  var BRIDGE = window.CostcoPriceWatchBridge;
  function post(msg) {
    try { BRIDGE.postMessage(JSON.stringify(msg)); } catch (e) { /* bridge unavailable */ }
  }
  if (!BRIDGE) { return; }
  if (window.__cpwImportRunning) { post({ type: 'error', message: 'BUSY: An import is already running.' }); return; }
  window.__cpwImportRunning = true;

  var LOOKBACK_MONTHS = __LOOKBACK_MONTHS__;
  var ENDPOINT = 'https://ecom-api.costco.com/ebusiness/order/v1/orders/graphql';
  var CLIENT_IDENTIFIER = '481b1aec-aa3b-454b-b81b-48187e28f205';
  var NON_MERCH = /gas|fuel|car\s*wash/i;

  var RECEIPT_FIELDS = ['warehouseName', 'receiptType', 'documentType', 'transactionDateTime', 'transactionDate',
    'companyNumber', 'warehouseNumber', 'operatorNumber', 'warehouseShortName', 'registerNumber',
    'transactionNumber', 'transactionType', 'transactionBarcode', 'total', 'totalItemCount', 'subTotal',
    'taxes', 'instantSavings'];
  var ITEM_FIELDS = ['itemNumber', 'itemDescription01', 'frenchItemDescription1', 'itemDescription02',
    'frenchItemDescription2', 'itemIdentifier', 'unit', 'amount', 'taxFlag'];

  function fieldSet() { return { receipt: RECEIPT_FIELDS.slice(), item: ITEM_FIELDS.slice() }; }
  var listFields = fieldSet();
  var legacyFields = fieldSet();
  var detailFields = fieldSet();
  var mode = 'counts';
  var credentialsMode = null;
  var useIso = false;

  function sleep(ms) { return new Promise(function (r) { setTimeout(r, ms); }); }
  function pad(n) { return (n < 10 ? '0' : '') + n; }
  function fmt(d) {
    return useIso
      ? d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate())
      : pad(d.getMonth() + 1) + '/' + pad(d.getDate()) + '/' + d.getFullYear();
  }
  function readToken() {
    try { return localStorage.getItem('idToken') || sessionStorage.getItem('idToken'); } catch (e) { return null; }
  }
  function selection(fields) {
    return fields.receipt.join(' ') + (fields.item.length ? ' itemArray { ' + fields.item.join(' ') + ' }' : '');
  }
  function listQueryWithCounts(f) {
    return 'query receiptsWithCounts($startDate: String!, $endDate: String!, $documentType: String!, $documentSubType: String!) ' +
      '{ receiptsWithCounts(startDate: $startDate, endDate: $endDate, documentType: $documentType, documentSubType: $documentSubType) ' +
      '{ receipts { ' + selection(f) + ' } } }';
  }
  function listQueryLegacy(f) {
    return 'query receipts($startDate: String!, $endDate: String!) { receipts(startDate: $startDate, endDate: $endDate) { ' +
      selection(f) + ' } }';
  }
  function detailQuery(f) {
    return 'query receiptsWithCounts($barcode: String!, $documentType: String!) ' +
      '{ receiptsWithCounts(barcode: $barcode, documentType: $documentType) { receipts { ' + selection(f) + ' } } }';
  }

  async function gql(query, variables) {
    var token = readToken();
    if (!token) { throw new Error('NOT_SIGNED_IN: No Costco session was found on this page. Please sign in first.'); }
    var clientId = '';
    try { clientId = localStorage.getItem('clientID') || ''; } catch (e) { clientId = ''; }
    var init = {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json-patch+json',
        'Costco.Env': 'ecom',
        'Costco.Service': 'restOrders',
        'Costco-X-Wcs-Clientid': clientId,
        'Client-Identifier': CLIENT_IDENTIFIER,
        'Costco-X-Authorization': 'Bearer ' + token
      },
      body: JSON.stringify({ query: query, variables: variables })
    };
    if (credentialsMode) { init.credentials = credentialsMode; }
    var resp;
    try {
      resp = await fetch(ENDPOINT, init);
    } catch (netErr) {
      /* Same request the Orders page makes; if CORS rejects the cookie-less form, retry once with cookies. */
      if (!credentialsMode) {
        credentialsMode = 'include';
        return gql(query, variables);
      }
      throw netErr;
    }
    if (resp.status === 401 || resp.status === 403) {
      throw new Error('AUTH_EXPIRED: Costco did not accept the session (HTTP ' + resp.status + '). Please sign in again.');
    }
    var text = await resp.text();
    var json;
    try { json = JSON.parse(text); } catch (e) {
      throw new Error('BAD_RESPONSE: HTTP ' + resp.status + ' returned non-JSON: ' + text.slice(0, 160));
    }
    if (!resp.ok && !(json && json.errors)) { throw new Error('HTTP_' + resp.status + ': ' + text.slice(0, 160)); }
    return json;
  }

  /* Runs a query; when Costco's schema no longer has a field, drop it and retry. */
  async function gqlAdaptive(build, variables, fields) {
    for (var attempt = 0; attempt < 15; attempt++) {
      var json = await gql(build(fields), variables);
      if (!json.errors || !json.errors.length) { return json; }
      var removed = false;
      json.errors.forEach(function (err) {
        var m = /Cannot query field ["']?(\w+)["']?/i.exec((err && err.message) || '');
        if (!m) { return; }
        var f = m[1];
        if (f === 'itemArray') { fields.item = []; removed = true; return; }
        var i = fields.receipt.indexOf(f);
        if (i >= 0) { fields.receipt.splice(i, 1); removed = true; }
        var j = fields.item.indexOf(f);
        if (j >= 0) { fields.item.splice(j, 1); removed = true; }
      });
      if (!removed) {
        var hasData = json.data && Object.keys(json.data).some(function (k) { return json.data[k]; });
        if (hasData) { return json; }
        throw new Error('GRAPHQL: ' + json.errors.map(function (x) { return x && x.message; }).join('; ').slice(0, 300));
      }
    }
    throw new Error('GRAPHQL: Too many schema mismatches; Costco may have changed its receipts API.');
  }

  async function fetchRange(start, end) {
    var vars = { startDate: fmt(start), endDate: fmt(end), documentType: 'all', documentSubType: 'all' };
    if (mode === 'counts') {
      try {
        var json = await gqlAdaptive(listQueryWithCounts, vars, listFields);
        var rwc = json.data && json.data.receiptsWithCounts;
        if (!rwc || !Array.isArray(rwc.receipts)) {
          if (rwc && rwc.receipts === null) { return []; }
          throw new Error('SHAPE: data.receiptsWithCounts.receipts is missing.');
        }
        return rwc.receipts;
      } catch (e) {
        var msg = String((e && e.message) || e);
        if (/NOT_SIGNED_IN|AUTH_EXPIRED/.test(msg)) { throw e; }
        if (!useIso && /date/i.test(msg)) {
          useIso = true;
          post({ type: 'log', message: 'Retrying with ISO dates: ' + msg.slice(0, 120) });
          return fetchRange(start, end);
        }
        post({ type: 'log', message: 'receiptsWithCounts failed (' + msg.slice(0, 160) + '); trying the legacy receipts query.' });
        mode = 'legacy';
      }
    }
    var legacy = await gqlAdaptive(listQueryLegacy, { startDate: vars.startDate, endDate: vars.endDate }, legacyFields);
    if (!legacy.data || !Array.isArray(legacy.data.receipts)) {
      throw new Error('SHAPE: Neither receiptsWithCounts nor receipts returned a list. Costco may have changed its site.');
    }
    return legacy.data.receipts;
  }

  async function fetchDetail(barcode) {
    var json = await gqlAdaptive(detailQuery, { barcode: barcode, documentType: 'warehouse' }, detailFields);
    var rwc = json.data && json.data.receiptsWithCounts;
    return (rwc && Array.isArray(rwc.receipts) && rwc.receipts[0]) || null;
  }

  function needsDetail(r) {
    if (NON_MERCH.test([r.receiptType, r.documentType].join(' '))) { return false; }
    return !Array.isArray(r.itemArray) || (r.itemArray.length === 0 && (r.totalItemCount || 0) > 0);
  }

  (async function main() {
    var total = 0;
    var seen = {};
    var detailFailures = 0;
    try {
      if (!readToken()) { throw new Error('NOT_SIGNED_IN: No Costco session was found on this page. Please sign in first.'); }
      var now = new Date();
      for (var i = 0; i < LOOKBACK_MONTHS; i++) {
        var end = new Date(now.getFullYear(), now.getMonth() - i, now.getDate());
        var start = new Date(now.getFullYear(), now.getMonth() - i - 1, now.getDate() + 1);
        post({ type: 'progress', message: 'Fetching receipts ' + fmt(start) + ' to ' + fmt(end) + '…', step: i + 1, steps: LOOKBACK_MONTHS });
        var list = await fetchRange(start, end);
        var batch = [];
        for (var k = 0; k < list.length; k++) {
          var r = list[k];
          if (!r) { continue; }
          var key = r.transactionBarcode || [r.transactionDateTime, r.transactionDate, r.warehouseNumber, r.total].join('|');
          if (seen[key]) { continue; }
          seen[key] = true;
          if (needsDetail(r) && r.transactionBarcode) {
            try {
              var detail = await fetchDetail(r.transactionBarcode);
              if (detail) { r = Object.assign({}, r, detail); }
              await sleep(250);
            } catch (de) {
              detailFailures++;
              post({ type: 'log', message: 'Detail failed for ' + r.transactionBarcode + ': ' + String(de.message || de).slice(0, 120) });
            }
          }
          batch.push(r);
        }
        total += batch.length;
        if (batch.length) { post({ type: 'receipts', receipts: batch }); }
        await sleep(300);
      }
      post({ type: 'done', count: total, mode: mode, dateFormat: useIso ? 'iso' : 'us', detailFailures: detailFailures });
    } catch (e) {
      post({ type: 'error', message: String((e && e.message) || e), partialCount: total });
    } finally {
      window.__cpwImportRunning = false;
    }
  })();
})();
