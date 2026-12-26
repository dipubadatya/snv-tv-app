(function (globalScope) {
  "use strict";

  var nextFetchId = 1;
  var pendingFetches = {};

  function base64ToUint8Array(b64) {
    if (!b64) return new Uint8Array(0);
    var bin = globalScope.atob(b64);
    var len = bin.length;
    var out = new Uint8Array(len);
    for (var i = 0; i < len; i++) {
      out[i] = bin.charCodeAt(i);
    }
    return out;
  }

  function uint8ArrayToUtf8(bytes) {
    if (!bytes || !bytes.length) return "";
    if (typeof TextDecoder !== "undefined") {
      try {
        return new TextDecoder("utf-8").decode(bytes);
      } catch (e) {}
    }
    var s = "";
    for (var i = 0; i < bytes.length; i++) {
      s += String.fromCharCode(bytes[i]);
    }
    try {
      return decodeURIComponent(escape(s));
    } catch (e2) {
      return s;
    }
  }

  function utf8ToUint8Array(str) {
    if (typeof TextEncoder !== "undefined") {
      return new TextEncoder().encode(String(str || ""));
    }
    var encoded = unescape(encodeURIComponent(String(str || "")));
    var out = new Uint8Array(encoded.length);
    for (var i = 0; i < encoded.length; i++) {
      out[i] = encoded.charCodeAt(i);
    }
    return out;
  }

  function createHeadersWrapper(rawMap) {
    var lower = {};
    if (rawMap && typeof rawMap === "object") {
      Object.keys(rawMap).forEach(function (k) {
        lower[String(k).toLowerCase()] = String(rawMap[k]);
      });
    }
    return {
      get: function (name) {
        var val = lower[String(name || "").toLowerCase()];
        return val === undefined ? null : val;
      },
      has: function (name) {
        return Object.prototype.hasOwnProperty.call(lower, String(name || "").toLowerCase());
      },
      forEach: function (cb) {
        Object.keys(lower).forEach(function (k) {
          cb(lower[k], k);
        });
      },
      entries: function () {
        var pairs = Object.keys(lower).map(function (k) { return [k, lower[k]]; });
        var idx = 0;
        return {
          next: function () {
            if (idx < pairs.length) return { value: pairs[idx++], done: false };
            return { done: true };
          },
          [Symbol.iterator]: function () { return this; }
        };
      }
    };
  }

  globalScope.__nuvioResolveFetch = function (reqId, ok, status, statusText, finalUrl, headersJson, bodyB64, errMsg) {
    var entry = pendingFetches[reqId];
    if (!entry) return;
    delete pendingFetches[reqId];
    if (entry.timer) clearTimeout(entry.timer);
    if (errMsg) {
      entry.reject(new Error(errMsg));
      return;
    }
    var hdrObj = {};
    try { hdrObj = JSON.parse(headersJson || "{}"); } catch (e) {}
    var bytes = base64ToUint8Array(bodyB64 || "");
    var cachedText = null;
    var readText = function () {
      if (cachedText === null) cachedText = uint8ArrayToUtf8(bytes);
      return cachedText;
    };
    entry.resolve({
      ok: !!ok,
      status: status || 0,
      statusText: statusText || "",
      url: finalUrl || entry.url,
      headers: createHeadersWrapper(hdrObj),
      text: function () { return Promise.resolve(readText()); },
      json: function () { return Promise.resolve(JSON.parse(readText() || "null")); },
      arrayBuffer: function () { return Promise.resolve(bytes.buffer.slice(0)); }
    });
  };

  globalScope.fetch = function (input, init) {
    var url = typeof input === "string" ? input : (input && input.url ? input.url : String(input || ""));
    var opts = init || {};
    var method = String(opts.method || (input && input.method) || "GET").toUpperCase();
    var headers = {};
    var rawHeaders = opts.headers || (input && input.headers) || {};
    if (typeof rawHeaders.forEach === "function") {
      rawHeaders.forEach(function (v, k) { headers[k] = String(v); });
    } else if (rawHeaders && typeof rawHeaders === "object") {
      Object.keys(rawHeaders).forEach(function (k) { headers[k] = String(rawHeaders[k]); });
    }
    var bodyStr = null;
    if (opts.body !== undefined && opts.body !== null) {
      bodyStr = typeof opts.body === "string" ? opts.body : String(opts.body);
    }
    var reqId = nextFetchId++;
    return new Promise(function (resolve, reject) {
      var timer = setTimeout(function () {
        if (pendingFetches[reqId]) {
          delete pendingFetches[reqId];
          reject(new Error("Fetch timeout for " + url));
        }
      }, 10000);
      pendingFetches[reqId] = { resolve: resolve, reject: reject, timer: timer, url: url };
      try {
        globalScope.__nuvioBridge.httpRequest(reqId, url, method, JSON.stringify(headers), bodyStr);
      } catch (e) {
        clearTimeout(timer);
        delete pendingFetches[reqId];
        reject(e);
      }
    });
  };

  // Minimal Buffer polyfill
  if (typeof globalScope.Buffer === "undefined") {
    var BufferShim = function (arr) {
      this._bytes = arr instanceof Uint8Array ? arr : new Uint8Array(arr || 0);
      this.length = this._bytes.length;
    };
    BufferShim.isBuffer = function (o) { return o instanceof BufferShim; };
    BufferShim.from = function (data, enc) {
      if (data instanceof BufferShim) return new BufferShim(data._bytes.slice());
      if (data instanceof Uint8Array) return new BufferShim(data.slice());
      if (Array.isArray(data)) return new BufferShim(new Uint8Array(data));
      var str = String(data || "");
      var e = String(enc || "utf8").toLowerCase();
      if (e === "base64") return new BufferShim(base64ToUint8Array(str));
      if (e === "hex") {
        var out = new Uint8Array(Math.floor(str.length / 2));
        for (var i = 0; i < out.length; i++) out[i] = parseInt(str.substr(i * 2, 2), 16) || 0;
        return new BufferShim(out);
      }
      return new BufferShim(utf8ToUint8Array(str));
    };
    BufferShim.concat = function (list) {
      var total = 0;
      for (var i = 0; i < list.length; i++) total += list[i].length;
      var out = new Uint8Array(total);
      var off = 0;
      for (var j = 0; j < list.length; j++) {
        var item = list[j]._bytes || list[j];
        out.set(item, off);
        off += item.length;
      }
      return new BufferShim(out);
    };
    BufferShim.prototype.toString = function (enc) {
      var e = String(enc || "utf8").toLowerCase();
      if (e === "base64") {
        var bin = "";
        for (var i = 0; i < this._bytes.length; i++) bin += String.fromCharCode(this._bytes[i]);
        return globalScope.btoa(bin);
      }
      if (e === "hex") {
        var hex = "";
        for (var j = 0; j < this._bytes.length; j++) {
          hex += ("0" + this._bytes[j].toString(16)).slice(-2);
        }
        return hex;
      }
      return uint8ArrayToUtf8(this._bytes);
    };
    globalScope.Buffer = BufferShim;
  }

  // Cheerio-compatible DOM wrapper backed by Chromium DOMParser
  var domParser = new DOMParser();
  function queryAllSafe(root, selector) {
    if (!root || !selector) return [];
    var sel = String(selector).trim();
    if (!sel) return [];
    var containsMatch = sel.match(/^(.*):contains\((['"]?)(.*?)\2\)(.*)$/);
    if (containsMatch) {
      var baseSel = (containsMatch[1] || "*") + (containsMatch[4] || "");
      var needle = containsMatch[3] || "";
      var candidates = queryAllSafe(root, baseSel.trim() || "*");
      return candidates.filter(function (el) {
        return (el.textContent || "").indexOf(needle) !== -1;
      });
    }
    var mapped = sel.replace(/:first\b/g, "").replace(/:last\b/g, "").replace(/:eq\(\d+\)/g, "");
    try {
      return Array.prototype.slice.call(root.querySelectorAll(mapped));
    } catch (e) {
      return [];
    }
  }

  function makeCheerioCollection(nodes) {
    var arr = Array.isArray(nodes) ? nodes.filter(Boolean) : (nodes ? [nodes] : []);
    var col = {
      length: arr.length,
      get: function (idx) { return idx === undefined ? arr.slice() : arr[idx < 0 ? arr.length + idx : idx]; },
      toArray: function () { return arr.slice(); },
      eq: function (idx) {
        var i = idx < 0 ? arr.length + idx : idx;
        return makeCheerioCollection(i >= 0 && i < arr.length ? [arr[i]] : []);
      },
      first: function () { return col.eq(0); },
      last: function () { return col.eq(-1); },
      find: function (selector) {
        var found = [];
        arr.forEach(function (n) {
          queryAllSafe(n, selector).forEach(function (child) {
            if (found.indexOf(child) === -1) found.push(child);
          });
        });
        return makeCheerioCollection(found);
      },
      children: function (selector) {
        var out = [];
        arr.forEach(function (n) {
          if (!n.children) return;
          for (var i = 0; i < n.children.length; i++) {
            var ch = n.children[i];
            if (!selector || (ch.matches && ch.matches(selector))) {
              if (out.indexOf(ch) === -1) out.push(ch);
            }
          }
        });
        return makeCheerioCollection(out);
      },
      parent: function () {
        var out = arr.map(function (n) { return n.parentElement; }).filter(Boolean);
        return makeCheerioCollection(out);
      },
      closest: function (selector) {
        var out = [];
        arr.forEach(function (n) {
          var c = n.closest ? n.closest(selector) : null;
          if (c && out.indexOf(c) === -1) out.push(c);
        });
        return makeCheerioCollection(out);
      },
      next: function () {
        return makeCheerioCollection(arr.map(function (n) { return n.nextElementSibling; }).filter(Boolean));
      },
      prev: function () {
        return makeCheerioCollection(arr.map(function (n) { return n.previousElementSibling; }).filter(Boolean));
      },
      siblings: function (selector) {
        var out = [];
        arr.forEach(function (n) {
          if (!n.parentElement) return;
          var kids = n.parentElement.children;
          for (var i = 0; i < kids.length; i++) {
            if (kids[i] !== n && (!selector || kids[i].matches(selector))) {
              if (out.indexOf(kids[i]) === -1) out.push(kids[i]);
            }
          }
        });
        return makeCheerioCollection(out);
      },
      filter: function (pred) {
        if (typeof pred === "function") {
          return makeCheerioCollection(arr.filter(function (el, i) { return pred.call(el, i, el); }));
        }
        return makeCheerioCollection(arr.filter(function (el) {
          try { return el.matches && el.matches(String(pred)); } catch (e) { return false; }
        }));
      },
      not: function (pred) {
        if (typeof pred === "function") {
          return makeCheerioCollection(arr.filter(function (el, i) { return !pred.call(el, i, el); }));
        }
        return makeCheerioCollection(arr.filter(function (el) {
          try { return !(el.matches && el.matches(String(pred))); } catch (e) { return true; }
        }));
      },
      hasClass: function (cls) {
        return arr.some(function (n) { return n.classList && n.classList.contains(cls); });
      },
      attr: function (name) {
        if (!arr.length) return undefined;
        var val = arr[0].getAttribute ? arr[0].getAttribute(name) : null;
        return val === null ? undefined : val;
      },
      prop: function (name) { return arr.length ? arr[0][name] : undefined; },
      data: function (name) { return col.attr("data-" + name); },
      val: function () { return arr.length ? (arr[0].value || "") : ""; },
      text: function () { return arr.map(function (n) { return n.textContent || ""; }).join(""); },
      html: function () { return arr.length ? (arr[0].innerHTML || "") : null; },
      each: function (fn) {
        for (var i = 0; i < arr.length; i++) {
          if (fn.call(arr[i], i, arr[i]) === false) break;
        }
        return col;
      },
      map: function (fn) {
        var mapped = [];
        for (var i = 0; i < arr.length; i++) {
          var v = fn.call(arr[i], i, arr[i]);
          if (v !== null && v !== undefined) mapped.push(v);
        }
        return {
          get: function () { return mapped; },
          toArray: function () { return mapped; },
          each: function (cb) { mapped.forEach(function (v, idx) { cb(idx, v); }); }
        };
      }
    };
    for (var i = 0; i < arr.length; i++) col[i] = arr[i];
    return col;
  }

  var cheerioShim = {
    load: function (html) {
      var doc = domParser.parseFromString(String(html || ""), "text/html");
      var dollar = function (selector, context) {
        if (!selector) return makeCheerioCollection([]);
        if (typeof selector === "string") {
          var trimmed = selector.trim();
          if (trimmed.charAt(0) === "<") {
            var fragDoc = domParser.parseFromString(trimmed, "text/html");
            return makeCheerioCollection(Array.prototype.slice.call(fragDoc.body.children));
          }
          var ctxNodes = context ? dollar(context).toArray() : [doc];
          var res = [];
          ctxNodes.forEach(function (root) {
            queryAllSafe(root, trimmed).forEach(function (el) {
              if (res.indexOf(el) === -1) res.push(el);
            });
          });
          return makeCheerioCollection(res);
        }
        if (selector.nodeType) return makeCheerioCollection([selector]);
        if (selector.toArray) return selector;
        return makeCheerioCollection([]);
      };
      dollar.html = function () { return doc.documentElement ? doc.documentElement.outerHTML : ""; };
      dollar.text = function () { return doc.body ? (doc.body.textContent || "") : ""; };
      return dollar;
    }
  };

  // Pure-JS CryptoJS compatible engine (WordArray, Encodings, MD5, SHA1, SHA256, HMAC, PBKDF2, AES-CBC/ECB/CTR)
  var CryptoJSShim = (function () {
    function WordArray(words, sigBytes) {
      this.words = words || [];
      this.sigBytes = sigBytes !== undefined ? sigBytes : this.words.length * 4;
    }
    WordArray.prototype.toString = function (encoder) {
      return (encoder || Hex).stringify(this);
    };
    WordArray.prototype.concat = function (wa) {
      var a = toBytes(this), b = toBytes(wa);
      var merged = new Uint8Array(a.length + b.length);
      merged.set(a, 0);
      merged.set(b, a.length);
      return fromBytes(merged);
    };
    WordArray.prototype.clone = function () {
      return new WordArray(this.words.slice(), this.sigBytes);
    };
    WordArray.random = function (nBytes) {
      var arr = new Uint8Array(nBytes);
      if (globalScope.crypto && globalScope.crypto.getRandomValues) {
        globalScope.crypto.getRandomValues(arr);
      } else {
        for (var i = 0; i < nBytes; i++) arr[i] = Math.floor(Math.random() * 256);
      }
      return fromBytes(arr);
    };

    function fromBytes(bytes) {
      var words = [];
      for (var i = 0; i < bytes.length; i += 4) {
        words.push(
          ((bytes[i] || 0) << 24) |
          ((bytes[i + 1] || 0) << 16) |
          ((bytes[i + 2] || 0) << 8) |
          (bytes[i + 3] || 0)
        );
      }
      return new WordArray(words, bytes.length);
    }

    function toBytes(wa) {
      var out = new Uint8Array(wa.sigBytes);
      for (var i = 0; i < wa.sigBytes; i++) {
        out[i] = (wa.words[i >>> 2] >>> (24 - (i % 4) * 8)) & 0xff;
      }
      return out;
    }

    var Utf8 = {
      parse: function (str) { return fromBytes(utf8ToUint8Array(str)); },
      stringify: function (wa) { return uint8ArrayToUtf8(toBytes(wa)); }
    };
    var Latin1 = {
      parse: function (str) {
        var b = new Uint8Array(str.length);
        for (var i = 0; i < str.length; i++) b[i] = str.charCodeAt(i) & 0xff;
        return fromBytes(b);
      },
      stringify: function (wa) {
        var b = toBytes(wa), s = "";
        for (var i = 0; i < b.length; i++) s += String.fromCharCode(b[i]);
        return s;
      }
    };
    var Hex = {
      parse: function (hex) {
        var clean = String(hex || "");
        var b = new Uint8Array(Math.floor(clean.length / 2));
        for (var i = 0; i < b.length; i++) b[i] = parseInt(clean.substr(i * 2, 2), 16) || 0;
        return fromBytes(b);
      },
      stringify: function (wa) {
        var b = toBytes(wa), out = "";
        for (var i = 0; i < b.length; i++) out += ("0" + b[i].toString(16)).slice(-2);
        return out;
      }
    };
    var Base64 = {
      parse: function (b64) { return fromBytes(base64ToUint8Array(b64)); },
      stringify: function (wa) {
        var b = toBytes(wa), bin = "";
        for (var i = 0; i < b.length; i++) bin += String.fromCharCode(b[i]);
        return globalScope.btoa(bin);
      }
    };

    function asWordArray(input) {
      return input instanceof WordArray ? input : Utf8.parse(String(input || ""));
    }

    // MD5
    var MD5_K = [];
    for (var mk = 0; mk < 64; mk++) MD5_K[mk] = (Math.abs(Math.sin(mk + 1)) * 0x100000000) | 0;
    var MD5_S = [7,12,17,22,7,12,17,22,7,12,17,22,7,12,17,22,5,9,14,20,5,9,14,20,5,9,14,20,5,9,14,20,4,11,16,23,4,11,16,23,4,11,16,23,4,11,16,23,6,10,15,21,6,10,15,21,6,10,15,21,6,10,15,21];
    function md5Bytes(msgBytes) {
      var bitLen = msgBytes.length * 8;
      var paddedLen = (((msgBytes.length + 8) >> 6) + 1) << 6;
      var padded = new Uint8Array(paddedLen);
      padded.set(msgBytes, 0);
      padded[msgBytes.length] = 0x80;
      padded[paddedLen - 8] = bitLen & 0xff;
      padded[paddedLen - 7] = (bitLen >>> 8) & 0xff;
      padded[paddedLen - 6] = (bitLen >>> 16) & 0xff;
      padded[paddedLen - 5] = (bitLen >>> 24) & 0xff;
      var h0 = 0x67452301, h1 = 0xefcdab89 | 0, h2 = 0x98badcfe | 0, h3 = 0x10325476;
      for (var off = 0; off < paddedLen; off += 64) {
        var M = new Int32Array(16);
        for (var j = 0; j < 16; j++) {
          var idx = off + j * 4;
          M[j] = padded[idx] | (padded[idx + 1] << 8) | (padded[idx + 2] << 16) | (padded[idx + 3] << 24);
        }
        var A = h0, B = h1, C = h2, D = h3;
        for (var i = 0; i < 64; i++) {
          var F, g;
          if (i < 16) { F = (B & C) | ((~B) & D); g = i; }
          else if (i < 32) { F = (D & B) | ((~D) & C); g = (5 * i + 1) & 15; }
          else if (i < 48) { F = B ^ C ^ D; g = (3 * i + 5) & 15; }
          else { F = C ^ (B | (~D)); g = (7 * i) & 15; }
          var temp = (A + F + MD5_K[i] + M[g]) | 0;
          A = D; D = C; C = B;
          var s = MD5_S[i];
          B = (B + ((temp << s) | (temp >>> (32 - s)))) | 0;
        }
        h0 = (h0 + A) | 0; h1 = (h1 + B) | 0; h2 = (h2 + C) | 0; h3 = (h3 + D) | 0;
      }
      var out = new Uint8Array(16);
      [h0, h1, h2, h3].forEach(function (w, idx) {
        out[idx * 4] = w & 0xff; out[idx * 4 + 1] = (w >>> 8) & 0xff;
        out[idx * 4 + 2] = (w >>> 16) & 0xff; out[idx * 4 + 3] = (w >>> 24) & 0xff;
      });
      return out;
    }
    function MD5(msg) { return fromBytes(md5Bytes(toBytes(asWordArray(msg)))); }

    // SHA-256
    var SHA256_K = [
      0x428a2f98,0x71374491,0xb5c0fbcf,0xe9b5dba5,0x3956c25b,0x59f111f1,0x923f82a4,0xab1c5ed5,
      0xd807aa98,0x12835b01,0x243185be,0x550c7dc3,0x72be5d74,0x80deb1fe,0x9bdc06a7,0xc19bf174,
      0xe49b69c1,0xefbe4786,0x0fc19dc6,0x240ca1cc,0x2de92c6f,0x4a7484aa,0x5cb0a9dc,0x76f988da,
      0x983e5152,0xa831c66d,0xb00327c8,0xbf597fc7,0xc6e00bf3,0xd5a79147,0x06ca6351,0x14292967,
      0x27b70a85,0x2e1b2138,0x4d2c6dfc,0x53380d13,0x650a7354,0x766a0abb,0x81c2c92e,0x92722c85,
      0xa2bfe8a1,0xa81a664b,0xc24b8b70,0xc76c51a3,0xd192e819,0xd6990624,0xf40e3585,0x106aa070,
      0x19a4c116,0x1e376c08,0x2748774c,0x34b0bcb5,0x391c0cb3,0x4ed8aa4a,0x5b9cca4f,0x682e6ff3,
      0x748f82ee,0x78a5636f,0x84c87814,0x8cc70208,0x90befffa,0xa4506ceb,0xbef9a3f7,0xc67178f2
    ];
    function rotr(x, n) { return (x >>> n) | (x << (32 - n)); }
    function sha256Bytes(msgBytes) {
      var bitLen = msgBytes.length * 8;
      var paddedLen = (((msgBytes.length + 8) >> 6) + 1) << 6;
      var padded = new Uint8Array(paddedLen);
      padded.set(msgBytes, 0);
      padded[msgBytes.length] = 0x80;
      padded[paddedLen - 4] = (bitLen >>> 24) & 0xff;
      padded[paddedLen - 3] = (bitLen >>> 16) & 0xff;
      padded[paddedLen - 2] = (bitLen >>> 8) & 0xff;
      padded[paddedLen - 1] = bitLen & 0xff;
      var H = [0x6a09e667,0xbb67ae85|0,0x3c6ef372,0xa54ff53a|0,0x510e527f,0x9b05688c|0,0x1f83d9ab,0x5be0cd19];
      var W = new Int32Array(64);
      for (var off = 0; off < paddedLen; off += 64) {
        for (var i = 0; i < 16; i++) {
          var k = off + i * 4;
          W[i] = (padded[k] << 24) | (padded[k + 1] << 16) | (padded[k + 2] << 8) | padded[k + 3];
        }
        for (var t = 16; t < 64; t++) {
          var s0 = rotr(W[t - 15], 7) ^ rotr(W[t - 15], 18) ^ (W[t - 15] >>> 3);
          var s1 = rotr(W[t - 2], 17) ^ rotr(W[t - 2], 19) ^ (W[t - 2] >>> 10);
          W[t] = (W[t - 16] + s0 + W[t - 7] + s1) | 0;
        }
        var a = H[0], b = H[1], c = H[2], d = H[3], e = H[4], f = H[5], g = H[6], h = H[7];
        for (var r = 0; r < 64; r++) {
          var S1 = rotr(e, 6) ^ rotr(e, 11) ^ rotr(e, 25);
          var ch = (e & f) ^ ((~e) & g);
          var temp1 = (h + S1 + ch + SHA256_K[r] + W[r]) | 0;
          var S0 = rotr(a, 2) ^ rotr(a, 13) ^ rotr(a, 22);
          var maj = (a & b) ^ (a & c) ^ (b & c);
          var temp2 = (S0 + maj) | 0;
          h = g; g = f; f = e; e = (d + temp1) | 0; d = c; c = b; b = a; a = (temp1 + temp2) | 0;
        }
        H[0]=(H[0]+a)|0; H[1]=(H[1]+b)|0; H[2]=(H[2]+c)|0; H[3]=(H[3]+d)|0;
        H[4]=(H[4]+e)|0; H[5]=(H[5]+f)|0; H[6]=(H[6]+g)|0; H[7]=(H[7]+h)|0;
      }
      return toBytes(new WordArray(H, 32));
    }
    function SHA256(msg) { return fromBytes(sha256Bytes(toBytes(asWordArray(msg)))); }
    function hmac(hashFnBytes, blockSize, msg, key) {
      var keyBytes = toBytes(asWordArray(key));
      if (keyBytes.length > blockSize) keyBytes = hashFnBytes(keyBytes);
      var iKey = new Uint8Array(blockSize), oKey = new Uint8Array(blockSize);
      for (var i = 0; i < blockSize; i++) {
        var kb = i < keyBytes.length ? keyBytes[i] : 0;
        iKey[i] = kb ^ 0x36; oKey[i] = kb ^ 0x5c;
      }
      var mBytes = toBytes(asWordArray(msg));
      var innerIn = new Uint8Array(blockSize + mBytes.length);
      innerIn.set(iKey, 0); innerIn.set(mBytes, blockSize);
      var innerHash = hashFnBytes(innerIn);
      var outerIn = new Uint8Array(blockSize + innerHash.length);
      outerIn.set(oKey, 0); outerIn.set(innerHash, blockSize);
      return fromBytes(hashFnBytes(outerIn));
    }
    function HmacSHA256(msg, key) { return hmac(sha256Bytes, 64, msg, key); }
    function HmacMD5(msg, key) { return hmac(md5Bytes, 64, msg, key); }

    // AES tables & core
    var SBOX = [
      0x63,0x7c,0x77,0x7b,0xf2,0x6b,0x6f,0xc5,0x30,0x01,0x67,0x2b,0xfe,0xd7,0xab,0x76,
      0xca,0x82,0xc9,0x7d,0xfa,0x59,0x47,0xf0,0xad,0xd4,0xa2,0xaf,0x9c,0xa4,0x72,0xc0,
      0xb7,0xfd,0x93,0x26,0x36,0x3f,0xf7,0xcc,0x34,0xa5,0xe5,0xf1,0x71,0xd8,0x31,0x15,
      0x04,0xc7,0x23,0xc3,0x18,0x96,0x05,0x9a,0x07,0x12,0x80,0xe2,0xeb,0x27,0xb2,0x75,
      0x09,0x83,0x2c,0x1a,0x1b,0x6e,0x5a,0xa0,0x52,0x3b,0xd6,0xb3,0x29,0xe3,0x2f,0x84,
      0x53,0xd1,0x00,0xed,0x20,0xfc,0xb1,0x5b,0x6a,0xcb,0xbe,0x39,0x4a,0x4c,0x58,0xcf,
      0xd0,0xef,0xaa,0xfb,0x43,0x4d,0x33,0x85,0x45,0xf9,0x02,0x7f,0x50,0x3c,0x9f,0xa8,
      0x51,0xa3,0x40,0x8f,0x92,0x9d,0x38,0xf5,0xbc,0xb6,0xda,0x21,0x10,0xff,0xf3,0xd2,
      0xcd,0x0c,0x13,0xec,0x5f,0x97,0x44,0x17,0xc4,0xa7,0x7e,0x3d,0x64,0x5d,0x19,0x73,
      0x60,0x81,0x4f,0xdc,0x22,0x2a,0x90,0x88,0x46,0xee,0xb8,0x14,0xde,0x5e,0x0b,0xdb,
      0xe0,0x32,0x3a,0x0a,0x49,0x06,0x24,0x5c,0xc2,0xd3,0xac,0x62,0x91,0x95,0xe4,0x79,
      0xe7,0xc8,0x37,0x6d,0x8d,0xd5,0x4e,0xa9,0x6c,0x56,0xf4,0xea,0x65,0x7a,0xae,0x08,
      0xba,0x78,0x25,0x2e,0x1c,0xa6,0xb4,0xc6,0xe8,0xdd,0x74,0x1f,0x4b,0xbd,0x8b,0x8a,
      0x70,0x3e,0xb5,0x66,0x48,0x03,0xf6,0x0e,0x61,0x35,0x57,0xb9,0x86,0xc1,0x1d,0x9e,
      0xe1,0xf8,0x98,0x11,0x69,0xd9,0x8e,0x94,0x9b,0x1e,0x87,0xe9,0xce,0x55,0x28,0xdf,
      0x8c,0xa1,0x89,0x0d,0xbf,0xe6,0x42,0x68,0x41,0x99,0x2d,0x0f,0xb0,0x54,0xbb,0x16
    ];
    var INV_SBOX = new Uint8Array(256);
    for (var si = 0; si < 256; si++) INV_SBOX[SBOX[si]] = si;
    var RCON = [0x00,0x01,0x02,0x04,0x08,0x10,0x20,0x40,0x80,0x1b,0x36];
    function xtime(a) { return ((a << 1) ^ ((a & 0x80) ? 0x1b : 0)) & 0xff; }
    function gmul(a, b) {
      var p = 0;
      for (var i = 0; i < 8; i++) {
        if (b & 1) p ^= a;
        var hi = a & 0x80;
        a = (a << 1) & 0xff;
        if (hi) a ^= 0x1b;
        b >>>= 1;
      }
      return p;
    }
    function expandKey(keyBytes) {
      var nk = Math.floor(keyBytes.length / 4);
      var nr = nk + 6;
      var w = new Uint8Array(16 * (nr + 1));
      w.set(keyBytes, 0);
      var bytesGenerated = nk * 4, rconIter = 1;
      while (bytesGenerated < w.length) {
        var t0 = w[bytesGenerated - 4], t1 = w[bytesGenerated - 3], t2 = w[bytesGenerated - 2], t3 = w[bytesGenerated - 1];
        if ((bytesGenerated / 4) % nk === 0) {
          var tmp = t0;
          t0 = SBOX[t1] ^ RCON[rconIter++]; t1 = SBOX[t2]; t2 = SBOX[t3]; t3 = SBOX[tmp];
        } else if (nk > 6 && (bytesGenerated / 4) % nk === 4) {
          t0 = SBOX[t0]; t1 = SBOX[t1]; t2 = SBOX[t2]; t3 = SBOX[t3];
        }
        w[bytesGenerated] = w[bytesGenerated - nk * 4] ^ t0;
        w[bytesGenerated + 1] = w[bytesGenerated - nk * 4 + 1] ^ t1;
        w[bytesGenerated + 2] = w[bytesGenerated - nk * 4 + 2] ^ t2;
        w[bytesGenerated + 3] = w[bytesGenerated - nk * 4 + 3] ^ t3;
        bytesGenerated += 4;
      }
      return { rk: w, nr: nr };
    }
    function addRoundKey(s, rk, off) { for (var i = 0; i < 16; i++) s[i] ^= rk[off + i]; }
    function aesEncryptBlock(block, exp) {
      var s = new Uint8Array(block), rk = exp.rk, nr = exp.nr;
      addRoundKey(s, rk, 0);
      for (var r = 1; r <= nr; r++) {
        for (var i = 0; i < 16; i++) s[i] = SBOX[s[i]];
        var t = s[1]; s[1] = s[5]; s[5] = s[9]; s[9] = s[13]; s[13] = t;
        t = s[2]; s[2] = s[10]; s[10] = t; t = s[6]; s[6] = s[14]; s[14] = t;
        t = s[15]; s[15] = s[11]; s[11] = s[7]; s[7] = s[3]; s[3] = t;
        if (r < nr) {
          for (var c = 0; c < 4; c++) {
            var k = c * 4, a0 = s[k], a1 = s[k+1], a2 = s[k+2], a3 = s[k+3];
            s[k] = xtime(a0) ^ xtime(a1) ^ a1 ^ a2 ^ a3;
            s[k+1] = a0 ^ xtime(a1) ^ xtime(a2) ^ a2 ^ a3;
            s[k+2] = a0 ^ a1 ^ xtime(a2) ^ xtime(a3) ^ a3;
            s[k+3] = xtime(a0) ^ a0 ^ a1 ^ a2 ^ xtime(a3);
          }
        }
        addRoundKey(s, rk, r * 16);
      }
      return s;
    }
    function aesDecryptBlock(block, exp) {
      var s = new Uint8Array(block), rk = exp.rk, nr = exp.nr;
      addRoundKey(s, rk, nr * 16);
      for (var r = nr - 1; r >= 0; r--) {
        var t = s[13]; s[13] = s[9]; s[9] = s[5]; s[5] = s[1]; s[1] = t;
        t = s[2]; s[2] = s[10]; s[10] = t; t = s[6]; s[6] = s[14]; s[14] = t;
        t = s[3]; s[3] = s[7]; s[7] = s[11]; s[11] = s[15]; s[15] = t;
        for (var i = 0; i < 16; i++) s[i] = INV_SBOX[s[i]];
        addRoundKey(s, rk, r * 16);
        if (r > 0) {
          for (var c = 0; c < 4; c++) {
            var k = c * 4, a0 = s[k], a1 = s[k+1], a2 = s[k+2], a3 = s[k+3];
            s[k] = gmul(a0,0x0e) ^ gmul(a1,0x0b) ^ gmul(a2,0x0d) ^ gmul(a3,0x09);
            s[k+1] = gmul(a0,0x09) ^ gmul(a1,0x0e) ^ gmul(a2,0x0b) ^ gmul(a3,0x0d);
            s[k+2] = gmul(a0,0x0d) ^ gmul(a1,0x09) ^ gmul(a2,0x0e) ^ gmul(a3,0x0b);
            s[k+3] = gmul(a0,0x0b) ^ gmul(a1,0x0d) ^ gmul(a2,0x09) ^ gmul(a3,0x0e);
          }
        }
      }
      return s;
    }

    function evpBytesToKey(passBytes, saltBytes, keyLen, ivLen) {
      var needed = keyLen + ivLen;
      var derived = new Uint8Array(needed);
      var pos = 0, block = null;
      while (pos < needed) {
        var inpLen = (block ? block.length : 0) + passBytes.length + (saltBytes ? saltBytes.length : 0);
        var inp = new Uint8Array(inpLen), p = 0;
        if (block) { inp.set(block, p); p += block.length; }
        inp.set(passBytes, p); p += passBytes.length;
        if (saltBytes) inp.set(saltBytes, p);
        block = md5Bytes(inp);
        var copyLen = Math.min(block.length, needed - pos);
        derived.set(block.subarray(0, copyLen), pos);
        pos += copyLen;
      }
      return {
        key: derived.subarray(0, keyLen),
        iv: derived.subarray(keyLen, keyLen + ivLen)
      };
    }

    function normalizeKeyLen(b) {
      if (b.length === 16 || b.length === 24 || b.length === 32) return b;
      var out = new Uint8Array(b.length <= 16 ? 16 : (b.length <= 24 ? 24 : 32));
      out.set(b.subarray(0, out.length));
      return out;
    }

    var modeECB = { name: "ECB" }, modeCBC = { name: "CBC" }, modeCTR = { name: "CTR" };
    var padPkcs7 = { name: "Pkcs7" }, padNo = { name: "NoPadding" };

    var AES = {
      encrypt: function (message, keyOrPass, cfg) {
        cfg = cfg || {};
        var msgBytes = toBytes(asWordArray(message));
        var usePadding = cfg.padding !== padNo;
        var mode = cfg.mode || modeCBC;
        var keyBytes, ivBytes, salt = null;
        if (typeof keyOrPass === "string") {
          salt = toBytes(WordArray.random(8));
          var evp = evpBytesToKey(utf8ToUint8Array(keyOrPass), salt, 32, 16);
          keyBytes = evp.key; ivBytes = evp.iv;
        } else {
          keyBytes = normalizeKeyLen(toBytes(keyOrPass));
          ivBytes = cfg.iv ? toBytes(cfg.iv) : new Uint8Array(16);
        }
        var exp = expandKey(keyBytes);
        var padLen = usePadding ? (16 - (msgBytes.length % 16)) : 0;
        var input = new Uint8Array(msgBytes.length + padLen);
        input.set(msgBytes, 0);
        for (var p = msgBytes.length; p < input.length; p++) input[p] = padLen;
        var out = new Uint8Array(input.length);
        var prev = new Uint8Array(ivBytes.subarray(0, 16));
        for (var off = 0; off < input.length; off += 16) {
          var blk = input.subarray(off, off + 16);
          var enc;
          if (mode === modeECB) {
            enc = aesEncryptBlock(blk, exp);
          } else if (mode === modeCTR) {
            var ks = aesEncryptBlock(prev, exp);
            enc = new Uint8Array(16);
            for (var c = 0; c < 16; c++) enc[c] = blk[c] ^ ks[c];
            for (var idx = 15; idx >= 0; idx--) { if (++prev[idx] !== 0) break; }
          } else {
            var xored = new Uint8Array(16);
            for (var x = 0; x < 16; x++) xored[x] = blk[x] ^ prev[x];
            enc = aesEncryptBlock(xored, exp);
            prev = enc;
          }
          out.set(enc, off);
        }
        var cipherWa = fromBytes(out);
        if (salt) {
          var prefix = Utf8.parse("Salted__").concat(fromBytes(salt)).concat(cipherWa);
          return { ciphertext: cipherWa, salt: fromBytes(salt), toString: function (encFmt) { return (encFmt || Base64).stringify(prefix); } };
        }
        return { ciphertext: cipherWa, toString: function (encFmt) { return (encFmt || Base64).stringify(cipherWa); } };
      },
      decrypt: function (cipherInput, keyOrPass, cfg) {
        cfg = cfg || {};
        var mode = cfg.mode || modeCBC;
        var usePadding = cfg.padding !== padNo;
        var cipherBytes, salt = null;
        if (typeof cipherInput === "string") {
          var raw = base64ToUint8Array(cipherInput);
          if (raw.length >= 16 && uint8ArrayToUtf8(raw.subarray(0, 8)) === "Salted__") {
            salt = raw.subarray(8, 16);
            cipherBytes = raw.subarray(16);
          } else {
            cipherBytes = raw;
          }
        } else if (cipherInput && cipherInput.ciphertext) {
          cipherBytes = toBytes(cipherInput.ciphertext);
          if (cipherInput.salt) salt = toBytes(cipherInput.salt);
        } else {
          cipherBytes = toBytes(asWordArray(cipherInput));
        }
        var keyBytes, ivBytes;
        if (typeof keyOrPass === "string") {
          var evp = evpBytesToKey(utf8ToUint8Array(keyOrPass), salt, 32, 16);
          keyBytes = evp.key; ivBytes = cfg.iv ? toBytes(cfg.iv) : evp.iv;
        } else {
          keyBytes = normalizeKeyLen(toBytes(keyOrPass));
          ivBytes = cfg.iv ? toBytes(cfg.iv) : new Uint8Array(16);
        }
        var exp = expandKey(keyBytes);
        var out = new Uint8Array(cipherBytes.length);
        var prev = new Uint8Array(ivBytes.subarray(0, 16));
        for (var off = 0; off < cipherBytes.length; off += 16) {
          var blk = cipherBytes.subarray(off, off + 16);
          if (mode === modeECB) {
            out.set(aesDecryptBlock(blk, exp), off);
          } else if (mode === modeCTR) {
            var ks = aesEncryptBlock(prev, exp);
            for (var c = 0; c < Math.min(16, cipherBytes.length - off); c++) out[off + c] = blk[c] ^ ks[c];
            for (var idx = 15; idx >= 0; idx--) { if (++prev[idx] !== 0) break; }
          } else {
            var dec = aesDecryptBlock(blk, exp);
            for (var x = 0; x < 16; x++) out[off + x] = dec[x] ^ prev[x];
            prev = blk;
          }
        }
        if (usePadding && out.length > 0 && mode !== modeCTR) {
          var pad = out[out.length - 1];
          if (pad >= 1 && pad <= 16 && pad <= out.length) {
            var validPad = true;
            for (var pi = out.length - pad; pi < out.length; pi++) {
              if (out[pi] !== pad) { validPad = false; break; }
            }
            if (validPad) out = out.subarray(0, out.length - pad);
          }
        }
        return fromBytes(out);
      }
    };

    return {
      lib: { WordArray: WordArray },
      enc: { Utf8: Utf8, Latin1: Latin1, Hex: Hex, Base64: Base64 },
      mode: { ECB: modeECB, CBC: modeCBC, CTR: modeCTR },
      pad: { Pkcs7: padPkcs7, NoPadding: padNo },
      MD5: MD5,
      SHA256: SHA256,
      HmacSHA256: HmacSHA256,
      HmacMD5: HmacMD5,
      AES: AES
    };
  })();

  var axiosShim = (function () {
    function buildAxiosUrl(url, params) {
      if (!params || typeof params !== "object") return String(url || "");
      var pairs = [];
      Object.keys(params).forEach(function (k) {
        if (params[k] !== undefined && params[k] !== null) {
          pairs.push(encodeURIComponent(k) + "=" + encodeURIComponent(String(params[k])));
        }
      });
      if (!pairs.length) return String(url || "");
      var sep = String(url).indexOf("?") >= 0 ? "&" : "?";
      return String(url) + sep + pairs.join("&");
    }
    function request(configOrUrl, maybeConfig) {
      var cfg = (typeof configOrUrl === "string")
        ? Object.assign({}, maybeConfig || {}, { url: configOrUrl })
        : Object.assign({}, configOrUrl || {});
      var fullUrl = buildAxiosUrl(cfg.baseURL ? (cfg.baseURL.replace(/\/+$/, "") + "/" + String(cfg.url || "").replace(/^\/+/, "")) : cfg.url, cfg.params);
      var method = String(cfg.method || "GET").toUpperCase();
      var body = cfg.data;
      var headers = Object.assign({}, cfg.headers || {});
      if (body && typeof body === "object") {
        body = JSON.stringify(body);
        if (!headers["Content-Type"] && !headers["content-type"]) headers["Content-Type"] = "application/json";
      }
      return globalScope.fetch(fullUrl, { method: method, headers: headers, body: body }).then(function (res) {
        return res.text().then(function (raw) {
          var parsedData = raw;
          try { parsedData = JSON.parse(raw); } catch (e) {}
          return { data: parsedData, status: res.status, headers: res.headers || {}, config: cfg };
        });
      });
    }
    request.get = function (u, c) { return request(Object.assign({}, c || {}, { url: u, method: "GET" })); };
    request.post = function (u, data, c) { return request(Object.assign({}, c || {}, { url: u, method: "POST", data: data })); };
    request.head = function (u, c) { return request(Object.assign({}, c || {}, { url: u, method: "HEAD" })); };
    request.create = function (defaults) {
      return function (cfg) { return request(Object.assign({}, defaults || {}, cfg || {})); };
    };
    request.default = request;
    return request;
  })();

  globalScope.require = function (moduleName) {
    var name = String(moduleName || "").toLowerCase();
    if (name === "cheerio" || name === "cheerio-without-node-native") return cheerioShim;
    if (name === "crypto-js" || name.indexOf("crypto-js/") === 0) return CryptoJSShim;
    if (name === "axios") return axiosShim;
    if (name === "node-fetch" || name === "cross-fetch" || name === "isomorphic-fetch") return globalScope.fetch;
    if (name === "url") return { URL: globalScope.URL };
    if (name === "querystring") {
      return {
        stringify: function (obj) {
          return Object.keys(obj || {}).map(function (k) {
            return encodeURIComponent(k) + "=" + encodeURIComponent(String(obj[k]));
          }).join("&");
        },
        parse: function (qs) {
          var out = {};
          String(qs || "").replace(/^\?/, "").split("&").forEach(function (pair) {
            if (!pair) return;
            var idx = pair.indexOf("=");
            var k = idx >= 0 ? decodeURIComponent(pair.slice(0, idx)) : decodeURIComponent(pair);
            var v = idx >= 0 ? decodeURIComponent(pair.slice(idx + 1).replace(/\+/g, " ")) : "";
            out[k] = v;
          });
          return out;
        }
      };
    }
    return {};
  };

  globalScope.__nuvioRunProvider = function (execId, codeB64, tmdbId, mediaType, season, episode) {
    Promise.resolve().then(function () {
      var codeStr = uint8ArrayToUtf8(base64ToUint8Array(codeB64));
      var mod = { exports: {} };
      var fn = new Function("module", "exports", "require", "global", codeStr);
      fn(mod, mod.exports, globalScope.require, globalScope);
      var candidate = mod.exports;
      var runFn = null;
      if (candidate && typeof candidate.getStreams === "function") {
        runFn = function (id, type, s, e) { return candidate.getStreams(id, type, s, e); };
      } else if (candidate && candidate.default && typeof candidate.default.getStreams === "function") {
        runFn = function (id, type, s, e) { return candidate.default.getStreams(id, type, s, e); };
      } else if (typeof candidate === "function") {
        runFn = candidate;
      } else if (candidate && typeof candidate.default === "function") {
        runFn = candidate.default;
      } else if (typeof globalScope.getStreams === "function") {
        runFn = globalScope.getStreams;
      }
      if (typeof runFn !== "function") {
        throw new Error("Provider does not export getStreams()");
      }
      var sArg = season > 0 ? season : undefined;
      var eArg = episode > 0 ? episode : undefined;
      var timeoutPromise = new Promise(function (_, reject) {
        setTimeout(function () { reject(new Error("Provider timed out")); }, 8200);
      });
      return Promise.race([
        Promise.resolve(runFn(String(tmdbId || ""), String(mediaType || "movie"), sArg, eArg)),
        timeoutPromise
      ]);
    }).then(function (streams) {
      var safeList = Array.isArray(streams)
        ? streams
        : (streams && Array.isArray(streams.streams) ? streams.streams : []);
      globalScope.__nuvioBridge.onExecResult(execId, JSON.stringify(safeList), null);
    }).catch(function (err) {
      var msg = (err && err.message) ? err.message : String(err || "Unknown JS error");
      globalScope.__nuvioBridge.onExecResult(execId, "[]", msg);
    });
  };
})(window);
