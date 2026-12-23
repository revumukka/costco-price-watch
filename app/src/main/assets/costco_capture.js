/*
 * Costco Price Watch: document-start header capture. Injected (only on https://www.costco.com) before
 * the site's own scripts run. It wraps fetch and XMLHttpRequest and remembers the Costco API headers
 * the site itself sends (costco-x-authorization, costco-x-wcs-clientid, client-identifier, costco.env,
 * costco.service) so the importer can reuse the same session. Nothing is sent anywhere; values stay in
 * a private variable inside this page.
 */
(function () {
  'use strict';
  if (window.__cpwCaptureInstalled) { return; }
  window.__cpwCaptureInstalled = true;
  var WANTED = ['costco-x-authorization', 'costco-x-wcs-clientid', 'client-identifier', 'costco.env', 'costco.service'];

  function isCostcoApi(url) {
    try {
      var host = new URL(String(url), location.href).hostname.toLowerCase();
      return host === 'costco.com' || host.slice(-11) === '.costco.com';
    } catch (e) { return false; }
  }

  function remember(url, name, value) {
    if (!name || value === undefined || value === null) { return; }
    var key = String(name).toLowerCase();
    if (WANTED.indexOf(key) < 0) { return; }
    var cap = window.__cpwCaptured || { headers: {}, url: '', at: 0 };
    cap.headers[key] = String(value);
    try { cap.url = new URL(String(url), location.href).hostname; } catch (e) { cap.url = ''; }
    cap.at = Date.now();
    window.__cpwCaptured = cap;
  }

  function rememberAll(url, headers) {
    if (!headers || !isCostcoApi(url)) { return; }
    try {
      if (typeof Headers !== 'undefined' && headers instanceof Headers) {
        headers.forEach(function (v, k) { remember(url, k, v); });
      } else if (Array.isArray(headers)) {
        headers.forEach(function (pair) { remember(url, pair[0], pair[1]); });
      } else if (typeof headers === 'object') {
        Object.keys(headers).forEach(function (k) { remember(url, k, headers[k]); });
      }
    } catch (e) { /* ignore */ }
  }

  var originalFetch = window.fetch;
  if (typeof originalFetch === 'function') {
    window.fetch = function (input, init) {
      try {
        var url = typeof input === 'string' ? input : (input && input.url) || '';
        if (input && typeof input === 'object' && input.headers) { rememberAll(url, input.headers); }
        if (init && init.headers) { rememberAll(url, init.headers); }
      } catch (e) { /* ignore */ }
      return originalFetch.apply(this, arguments);
    };
  }

  var XHR = window.XMLHttpRequest;
  if (XHR && XHR.prototype) {
    var open = XHR.prototype.open;
    var setHeader = XHR.prototype.setRequestHeader;
    XHR.prototype.open = function (method, url) {
      this.__cpwUrl = url;
      return open.apply(this, arguments);
    };
    XHR.prototype.setRequestHeader = function (name, value) {
      try { if (isCostcoApi(this.__cpwUrl)) { remember(this.__cpwUrl, name, value); } } catch (e) { /* ignore */ }
      return setHeader.apply(this, arguments);
    };
  }
})();
