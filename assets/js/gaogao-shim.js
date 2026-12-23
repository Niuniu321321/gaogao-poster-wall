// GAOGAO JS spider shim (self-written, v0.7.18).
// Provides the host surface CatVod-style JS spiders and drpy rule
// files expect, on top of the synchronous __host bridge injected by
// JsSpider.java (req/log/md5/sha/base64/aes/local storage).
// Nothing is built in: spider code itself is user-added only.
(function () {
  var G = globalThis;
  var host = G.__host || {};
  function hcall(name, a, b, c, d) {
    if (typeof host[name] !== 'function') throw new Error('host.' + name + ' unavailable');
    return host[name](a, b, c, d);
  }
  G.console = G.console || {};
  ['log', 'info', 'warn', 'error', 'debug'].forEach(function (k) {
    if (typeof G.console[k] === 'function') return;
    G.console[k] = function () {
      try { hcall('log', Array.prototype.map.call(arguments, function (x) {
        return typeof x === 'string' ? x : JSON.stringify(x);
      }).join(' ')); } catch (e) {}
    };
  });
  // ---- timers: queued here, pumped by Java between evaluates ----
  var timers = [], timerSeq = 1;
  G.setTimeout = function (fn, ms) {
    var id = timerSeq++;
    timers.push({ id: id, at: Date.now() + (ms || 0), fn: fn,
      args: Array.prototype.slice.call(arguments, 2) });
    return id;
  };
  G.clearTimeout = function (id) {
    timers = timers.filter(function (t) { return t.id !== id; });
  };
  G.setInterval = G.setTimeout;
  G.clearInterval = G.clearTimeout;
  G.__gaogaoPump = function () {
    var now = Date.now(), due = [], keep = [];
    timers.forEach(function (t) { (t.at <= now ? due : keep).push(t); });
    timers = keep;
    due.forEach(function (t) { try { t.fn.apply(null, t.args); } catch (e) {} });
    return timers.length;
  };
  G.sleep = function (ms) {
    return new Promise(function (res) { G.setTimeout(res, ms || 0); });
  };
  // ---- synchronous HTTP via host ----
  function reqRaw(url, opts) {
    opts = opts || {};
    var payload = {
      method: (opts.method || (opts.data || opts.body ? 'POST' : 'GET')).toUpperCase(),
      headers: opts.headers || {},
      data: opts.data != null ? String(opts.data)
        : (opts.body != null ? String(opts.body) : ''),
      timeout: opts.timeout || 15000,
      charset: opts.charset || ''
    };
    var out = JSON.parse(hcall('req', String(url), JSON.stringify(payload)));
    return out; // {code, content, headers}
  }
  G.req = function (url, opts) {
    if (opts && typeof opts === 'function') opts = {};
    var r = reqRaw(url, opts || {});
    r.content = r.content || '';
    return r;
  };
  G.fetch = function (url, opts) {
    return Promise.resolve().then(function () {
      var r = reqRaw(url, opts || {});
      return {
        ok: r.code >= 200 && r.code < 300, status: r.code,
        headers: { get: function (k) {
          var hs = r.headers || {};
          for (var key in hs) if (key.toLowerCase() === String(k).toLowerCase()) return hs[key];
          return null;
        } },
        text: function () { return Promise.resolve(r.content || ''); },
        json: function () { return Promise.resolve(JSON.parse(r.content || 'null')); }
      };
    });
  };
  // ---- storage ----
  G.localStorage = {
    getItem: function (k) { var v = hcall('localGet', String(k)); return v === '' ? null : v; },
    setItem: function (k, v) { hcall('localSet', String(k), String(v)); },
    removeItem: function (k) { hcall('localSet', String(k), ''); }
  };
  G.local = { get: function (k) { return G.localStorage.getItem(k); },
              set: function (k, v) { G.localStorage.setItem(k, v); } };
  // ---- encoding / crypto helpers ----
  G.md5 = function (s) { return hcall('md5', String(s)); };
  G.base64Encode = function (s) { return hcall('b64enc', String(s)); };
  G.base64Decode = function (s) { return hcall('b64dec', String(s)); };
  function wordArray(text) {
    return { _text: String(text), toString: function () { return this._text; } };
  }
  var Crypto = {
    MD5: function (s) { return wordArray(hcall('md5', String(s && s._text != null ? s._text : s))); },
    SHA1: function (s) { return wordArray(hcall('sha1', String(s && s._text != null ? s._text : s))); },
    SHA256: function (s) { return wordArray(hcall('sha256', String(s && s._text != null ? s._text : s))); },
    enc: {
      Utf8: { parse: function (s) { return wordArray(s); },
              stringify: function (w) { return String(w && w._text != null ? w._text : w); } },
      Base64: { parse: function (s) { return wordArray(hcall('b64dec', String(s))); },
                stringify: function (w) { return hcall('b64enc', String(w && w._text != null ? w._text : w)); } },
      Hex: { parse: function (s) { return wordArray(s); },
             stringify: function (w) { return String(w && w._text != null ? w._text : w); } }
    },
    mode: { CBC: 'CBC', ECB: 'ECB' },
    pad: { Pkcs7: 'Pkcs7', ZeroPadding: 'ZeroPadding', NoPadding: 'NoPadding' },
    AES: {
      encrypt: function (text, key, cfg) {
        cfg = cfg || {};
        var out = hcall('aes', JSON.stringify({ enc: true,
          text: String(text && text._text != null ? text._text : text),
          key: String(key && key._text != null ? key._text : key),
          iv: cfg.iv ? String(cfg.iv._text != null ? cfg.iv._text : cfg.iv) : '',
          mode: cfg.mode || 'CBC' }));
        return { toString: function () { return out; },
                 ciphertext: wordArray(out) };
      },
      decrypt: function (text, key, cfg) {
        cfg = cfg || {};
        var out = hcall('aes', JSON.stringify({ enc: false,
          text: String(text && text._text != null ? text._text : text),
          key: String(key && key._text != null ? key._text : key),
          iv: cfg.iv ? String(cfg.iv._text != null ? cfg.iv._text : cfg.iv) : '',
          mode: cfg.mode || 'CBC' }));
        return wordArray(out);
      }
    }
  };
  G.Crypto = Crypto; G.CryptoJS = Crypto;
  // ---- tiny lodash subset ----
  function isEmpty(v) {
    if (v == null) return true;
    if (typeof v === 'string' || Array.isArray(v)) return v.length === 0;
    if (typeof v === 'object') return Object.keys(v).length === 0;
    return false;
  }
  G._ = {
    map: function (c, f) { return (c || []).map(f); },
    filter: function (c, f) { return (c || []).filter(f); },
    each: function (c, f) { (c || []).forEach(f); },
    forEach: function (c, f) { (c || []).forEach(f); },
    find: function (c, f) { return (c || []).find(f); },
    sortBy: function (c, k) { return (c || []).slice().sort(function (a, b) {
      var x = typeof k === 'function' ? k(a) : a[k], y = typeof k === 'function' ? k(b) : b[k];
      return x < y ? -1 : x > y ? 1 : 0; }); },
    groupBy: function (c, k) { var o = {}; (c || []).forEach(function (x) {
      var key = typeof k === 'function' ? k(x) : x[k]; (o[key] = o[key] || []).push(x); }); return o; },
    uniq: function (c) { return Array.from(new Set(c || [])); },
    cloneDeep: function (v) { return v == null ? v : JSON.parse(JSON.stringify(v)); },
    isEmpty: isEmpty,
    trim: function (s) { return String(s == null ? '' : s).trim(); },
    get: function (o, path, def) { var cur = o;
      String(path).split('.').forEach(function (p) { cur = cur == null ? cur : cur[p]; });
      return cur === undefined ? def : cur; },
    keys: Object.keys, values: Object.values,
    assign: Object.assign, merge: Object.assign,
    debounce: function (f) { return f; }, throttle: function (f) { return f; },
    includes: function (c, v) { return (c || []).includes(v); },
    join: function (c, s) { return (c || []).join(s); },
    split: function (s, sep) { return String(s).split(sep); },
    replace: function (s, a, b) { return String(s).replace(a, b); },
    now: Date.now
  };
  // ---- URL / TextEncoder minimal polyfills ----
  if (typeof G.URL === 'undefined') {
    G.URL = function (url, base) {
      var u = String(url);
      if (base && !/^https?:\/\//i.test(u)) u = G.__resolveUrl(String(base), u);
      var m = u.match(/^(https?):\/\/([^\/:?#]+)(?::(\d+))?([^?#]*)(\?[^#]*)?(#.*)?$/i);
      this.href = u;
      this.protocol = m ? m[1] + ':' : '';
      this.hostname = m ? m[2] : '';
      this.port = m && m[3] ? m[3] : '';
      this.host = this.hostname + (this.port ? ':' + this.port : '');
      this.origin = this.protocol + '//' + this.host;
      this.pathname = m && m[4] ? m[4] : '/';
      this.search = m && m[5] ? m[5] : '';
      this.hash = m && m[6] ? m[6] : '';
      var params = {};
      this.search.replace(/^\?/, '').split('&').forEach(function (kv) {
        if (!kv) return; var i = kv.indexOf('=');
        params[decodeURIComponent(i < 0 ? kv : kv.slice(0, i))] =
          decodeURIComponent(i < 0 ? '' : kv.slice(i + 1));
      });
      this.searchParams = { get: function (k) { return params[k] != null ? params[k] : null; } };
    };
  }
  G.__resolveUrl = function (base, rel) {
    if (!rel) return base || '';
    if (/^https?:\/\//i.test(rel)) return rel;
    if (rel.indexOf('//') === 0) return (base && base.indexOf('https:') === 0 ? 'https:' : 'http:') + rel;
    var m = String(base || '').match(/^(https?:\/\/[^\/]+)(\/[^?#]*)?/i);
    if (!m) return rel;
    if (rel.charAt(0) === '/') return m[1] + rel;
    var dir = (m[2] || '/').replace(/[^\/]*$/, '');
    var parts = (dir + rel).split('/'), out = [];
    parts.forEach(function (p) {
      if (p === '..') out.pop(); else if (p !== '.') out.push(p);
    });
    return m[1] + out.join('/');
  };
  if (typeof G.TextEncoder === 'undefined') {
    G.TextEncoder = function () {};
    G.TextEncoder.prototype.encode = function (s) {
      var utf8 = unescape(encodeURIComponent(String(s))), arr = [];
      for (var i = 0; i < utf8.length; i++) arr.push(utf8.charCodeAt(i));
      return new Uint8Array(arr);
    };
    G.TextDecoder = function () {};
    G.TextDecoder.prototype.decode = function (bytes) {
      var s = '';
      for (var i = 0; i < bytes.length; i++) s += String.fromCharCode(bytes[i]);
      try { return decodeURIComponent(escape(s)); } catch (e) { return s; }
    };
  }
  G.dayjs = function (t) {
    var d = t ? new Date(t) : new Date();
    return { format: function (fmt) {
      fmt = fmt || 'YYYY-MM-DD HH:mm:ss';
      var p = function (n) { return (n < 10 ? '0' : '') + n; };
      return fmt.replace('YYYY', d.getFullYear()).replace('MM', p(d.getMonth() + 1))
        .replace('DD', p(d.getDate())).replace('HH', p(d.getHours()))
        .replace('mm', p(d.getMinutes())).replace('ss', p(d.getSeconds()));
    }, valueOf: function () { return d.getTime(); }, unix: function () {
      return Math.floor(d.getTime() / 1000); } };
  };
  G.Jinja2render = function (tpl, data) {
    return String(tpl).replace(/\{\{\s*(\w+)\s*\}\}/g, function (_, k) {
      return data && data[k] != null ? data[k] : ''; });
  };
  G.模板 = { getMubans: function () { return {}; } };
  G.Uri = G.URI = function (u) { return new G.URL(u); };
  // ---- cheerio-lite: small HTML parser + selector subset ----
  var VOID = { img: 1, br: 1, hr: 1, input: 1, meta: 1, link: 1, source: 1, area: 1, base: 1, col: 1, embed: 1, track: 1, wbr: 1 };
  function decodeEnt(s) {
    return String(s).replace(/&nbsp;/gi, ' ').replace(/&amp;/gi, '&')
      .replace(/&lt;/gi, '<').replace(/&gt;/gi, '>').replace(/&quot;/gi, '"')
      .replace(/&#39;|&apos;/gi, "'")
      .replace(/&#(\d+);/g, function (_, n) { return String.fromCharCode(+n); });
  }
  function parseHtml(html) {
    var root = { tag: '#root', attrs: {}, children: [], parent: null };
    var stack = [root];
    var re = /<!--[\s\S]*?-->|<(\/?)([a-zA-Z][\w:-]*)((?:\s+[\w:-]+(?:\s*=\s*(?:"[^"]*"|'[^']*'|[^\s>]+))?)*)\s*(\/?)>|([^<]+)/g;
    var m;
    html = String(html || '').replace(/<script[\s\S]*?<\/script>/gi, '')
      .replace(/<style[\s\S]*?<\/style>/gi, '');
    while ((m = re.exec(html)) !== null) {
      if (m[5] !== undefined) {
        if (m[5].trim()) stack[stack.length - 1].children.push(
          { tag: '#text', text: decodeEnt(m[5]), children: [], parent: stack[stack.length - 1] });
        continue;
      }
      var tag = m[2].toLowerCase();
      if (m[1] === '/') {
        for (var i = stack.length - 1; i > 0; i--) {
          if (stack[i].tag === tag) { stack.length = i; break; }
        }
        continue;
      }
      var attrs = {}, are = /([\w:-]+)(?:\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+)))?/g, am;
      while ((am = are.exec(m[3] || '')) !== null) {
        attrs[am[1].toLowerCase()] = decodeEnt(am[2] != null ? am[2]
          : am[3] != null ? am[3] : am[4] != null ? am[4] : '');
      }
      var node = { tag: tag, attrs: attrs, children: [], parent: stack[stack.length - 1] };
      stack[stack.length - 1].children.push(node);
      if (!VOID[tag] && m[4] !== '/') stack.push(node);
    }
    return root;
  }
  function nodeText(n) {
    if (n.tag === '#text') return n.text;
    return n.children.map(nodeText).join('');
  }
  function matchSimple(n, sel) {
    if (n.tag === '#text' || n.tag === '#root') return false;
    var eq = sel.match(/:eq\((-?\d+)\)/);
    sel = sel.replace(/:(eq\([^)]*\)|first|last|nth-child\(\d+\))/g, '');
    var tagM = sel.match(/^[a-zA-Z][\w-]*/);
    if (tagM && n.tag !== tagM[0].toLowerCase()) return false;
    var idM = sel.match(/#([\w-]+)/);
    if (idM && n.attrs.id !== idM[1]) return false;
    var cls = sel.match(/\.[\w-]+/g) || [];
    var have = ' ' + (n.attrs.class || '') + ' ';
    for (var i = 0; i < cls.length; i++)
      if (have.indexOf(' ' + cls[i].slice(1) + ' ') < 0) return false;
    var attrRe = /\[([\w:-]+)(?:([*^$]?=)"?([^"\]]*)"?)?\]/g, am;
    while ((am = attrRe.exec(sel)) !== null) {
      var v = n.attrs[am[1].toLowerCase()];
      if (v == null) return false;
      if (am[2] === '=' && v !== am[3]) return false;
      if (am[2] === '*=' && v.indexOf(am[3]) < 0) return false;
      if (am[2] === '^=' && v.indexOf(am[3]) !== 0) return false;
      if (am[2] === '$=' && !v.endsWith(am[3])) return false;
    }
    return true;
  }
  function queryAll(roots, selector) {
    var groups = String(selector).split(',').map(function (s) { return s.trim(); })
      .filter(Boolean);
    var out = [];
    groups.forEach(function (group) {
      var parts = group.replace(/\s*>\s*/g, ' > ').split(/\s+/).filter(Boolean);
      var current = roots;
      var childOnly = false;
      parts.forEach(function (part) {
        if (part === '>') { childOnly = true; return; }
        var eqM = part.match(/:eq\((-?\d+)\)/);
        var found = [];
        function walk(n, direct) {
          n.children.forEach(function (ch) {
            if (matchSimple(ch, part)) found.push(ch);
            if (!direct) walk(ch, false);
          });
        }
        current.forEach(function (r) { walk(r, childOnly); });
        if (eqM) {
          var idx = +eqM[1];
          found = idx < 0 ? found.slice(idx, idx + 1 || undefined) : found.slice(idx, idx + 1);
        } else if (/:first\b/.test(part)) found = found.slice(0, 1);
        else if (/:last\b/.test(part)) found = found.slice(-1);
        current = found;
        childOnly = false;
      });
      current.forEach(function (n) { if (out.indexOf(n) < 0) out.push(n); });
    });
    return out;
  }
  function wrap(nodes) {
    var w = { length: nodes.length, _nodes: nodes };
    nodes.forEach(function (n, i) { w[i] = n; });
    w.text = function () { return nodes.map(nodeText).join('').trim(); };
    w.html = function () { return nodes.length ? nodeText(nodes[0]) : ''; };
    w.attr = function (name) {
      return nodes.length ? nodes[0].attrs[String(name).toLowerCase()] : undefined;
    };
    w.each = function (fn) {
      nodes.forEach(function (n, i) { fn.call(wrap([n]), i, n); });
      return w;
    };
    w.map = function (fn) {
      return { get: function () {
        return nodes.map(function (n, i) { return fn.call(wrap([n]), i, n); }); } };
    };
    w.find = function (sel) { return wrap(queryAll(nodes, sel)); };
    w.eq = function (i) { return wrap(nodes.slice(i, i + 1)); };
    w.first = function () { return wrap(nodes.slice(0, 1)); };
    w.last = function () { return wrap(nodes.slice(-1)); };
    w.parent = function () {
      var ps = [];
      nodes.forEach(function (n) { if (n.parent && ps.indexOf(n.parent) < 0) ps.push(n.parent); });
      return wrap(ps);
    };
    w.children = function (sel) {
      var cs = [];
      nodes.forEach(function (n) { n.children.forEach(function (c) {
        if (c.tag !== '#text') cs.push(c); }); });
      return sel ? wrap(cs.filter(function (c) { return matchSimple(c, sel); })) : wrap(cs);
    };
    return w;
  }
  G.load = function (html) {
    var root = parseHtml(html);
    var $ = function (sel) {
      if (typeof sel === 'string') return wrap(queryAll([root], sel));
      if (sel && sel.tag) return wrap([sel]);
      if (sel && sel._nodes) return sel;
      return wrap([]);
    };
    $.html = function () { return nodeText(root); };
    return $;
  };
  G.cheerio = { load: G.load };
  // drpy pdf helpers on top of cheerio-lite
  function pdfParse(html, parse) {
    var $ = G.load(html);
    var parts = String(parse).split('&&');
    var sel = parts[0].trim(), what = (parts[1] || 'Text').trim();
    var el = $(sel);
    if (!el.length) return '';
    if (/^text$/i.test(what)) return el.text();
    if (/^html$/i.test(what)) return el.html();
    return el.attr(what) || '';
  }
  G.pdfh = pdfParse; G.pjfh = pdfParse;
  G.pdfa = function (html, parse) {
    var $ = G.load(html);
    return $(String(parse).split('&&')[0].trim())._nodes.map(function (n) {
      return { _node: n, _html: nodeText(n) };
    });
  };
  G.pd = function (html, parse, base) {
    var v = typeof html === 'object' && html._node
      ? pdfParseNode(html._node, parse) : pdfParse(html, parse);
    return base && v ? G.__resolveUrl(base, v) : v;
  };
  function pdfParseNode(node, parse) {
    var parts = String(parse).split('&&');
    var sel = parts[0].trim(), what = (parts[1] || 'Text').trim();
    if (parts.length === 1 && /^(text|html)$/i.test(sel)) {
      return nodeText(node).trim();
    }
    if (!sel || sel === 'body') {
      return /^text$/i.test(what) ? nodeText(node).trim()
        : (node.attrs[what.toLowerCase()] || '');
    }
    var found = queryAll([node], sel);
    if (!found.length) {
      // selector may match the node itself
      if (matchSimple(node, sel)) found = [node]; else return '';
    }
    return /^text$/i.test(what) ? nodeText(found[0]).trim()
      : /^html$/i.test(what) ? nodeText(found[0])
      : (found[0].attrs[what.toLowerCase()] || '');
  }
  G.pdfhNode = pdfParseNode;
  G.setResult = function (list) { G.__drpyResult = list; };
  // ---- drpy rule adapter (basic string-rule subset) ----
  function drpySpider(rule) {
    var host = String(rule.host || '').replace(/\/$/, '');
    function abs(u) { return G.__resolveUrl(host + '/', String(u || '')); }
    function fetchHtml(url) {
      var r = G.req(url, { headers: rule.headers || {}, timeout: rule.timeout || 15000 });
      return r.content || '';
    }
    function parseList(html, spec) {
      if (typeof spec === 'function') {
        G.__drpyResult = null;
        var ret = spec.call(rule, html);
        return G.__drpyResult || ret || [];
      }
      var parts = String(spec || '').split(';');
      if (parts.length < 2) return [];
      var $ = G.load(html);
      var items = $(parts[0].trim())._nodes;
      return items.map(function (node) {
        function field(i) {
          return parts[i] ? pdfParseNode(node, parts[i].trim()) : '';
        }
        return { vod_name: field(1), vod_pic: abs(field(2)),
                 vod_remarks: field(3), vod_id: abs(field(4)) };
      }).filter(function (v) { return v.vod_name; });
    }
    return {
      init: function () {},
      home: function () {
        var classes = [];
        if (rule.class_name && rule.class_url) {
          var names = String(rule.class_name).split('&'), ids = String(rule.class_url).split('&');
          names.forEach(function (n, i) { classes.push({ type_id: ids[i] || n, type_name: n }); });
        } else if (rule.class_parse) {
          var html = fetchHtml(host + (rule.homeUrl || ''));
          var spec = String(rule.class_parse).split(';');
          var $ = G.load(html);
          $(spec[0].trim())._nodes.forEach(function (node) {
            var name = pdfParseNode(node, (spec[1] || '').trim());
            var id = pdfParseNode(node, (spec[2] || '').trim());
            var m = id.match(new RegExp(spec[3] || '.*'));
            classes.push({ type_id: m ? (m[1] || m[0]) : id, type_name: name });
          });
        }
        return { class: classes, list: [] };
      },
      category: function (tid, pg) {
        var url = abs(String(rule.url || '').replace('fyclass', tid)
          .replace('fypage', pg || 1).replace(/fyfilter/g, ''));
        var list = parseList(fetchHtml(url), rule['一级']);
        return { page: pg || 1, pagecount: list.length ? (pg || 1) + 1 : (pg || 1),
                 list: list };
      },
      detail: function (id) {
        var html = fetchHtml(abs(id));
        var spec = rule['二级'] || {};
        var vod = { vod_id: id, vod_name: '', vod_pic: '', vod_content: '',
                    vod_play_from: '', vod_play_url: '' };
        if (typeof spec === 'function') {
          G.__drpyResult = null;
          var ret = spec.call(rule, html);
          var got = (G.__drpyResult || ret || [])[0] || {};
          Object.keys(got).forEach(function (k) { vod[k] = got[k]; });
          return { list: [vod] };
        }
        if (spec.title) vod.vod_name = pdfParse(html, String(spec.title).split(';')[0]);
        if (spec.img) vod.vod_pic = abs(pdfParse(html, spec.img));
        if (spec.desc) vod.vod_remarks = pdfParse(html, String(spec.desc).split(';')[0]);
        if (spec.content) vod.vod_content = pdfParse(html, spec.content);
        var tabs = ['线路1'];
        if (spec.tabs) {
          var $t = G.load(html);
          var tn = $t(String(spec.tabs).split(';')[0].trim())._nodes
            .map(function (n) { return nodeText(n).trim(); }).filter(Boolean);
          if (tn.length) tabs = tn;
        }
        var groups = [];
        if (spec.lists) {
          var listSpecs = Array.isArray(spec.lists) ? spec.lists : [spec.lists];
          listSpecs.forEach(function (ls) {
            var parts = String(ls).split(';');
            var $ = G.load(html);
            var eps = $(parts[0].trim())._nodes.map(function (node) {
              var name = parts[1] ? pdfParseNode(node, parts[1].trim()) : '';
              var link = parts[2] ? pdfParseNode(node, parts[2].trim()) : '';
              return name && link ? name + '$' + abs(link) : '';
            }).filter(Boolean);
            groups.push(eps.join('#'));
          });
        }
        vod.vod_play_from = tabs.slice(0, Math.max(groups.length, 1)).join('$$$');
        vod.vod_play_url = groups.join('$$$');
        return { list: [vod] };
      },
      search: function (key, quick, pg) {
        var url = abs(String(rule.searchUrl || '').replace('**', encodeURIComponent(key))
          .replace('fypage', pg || 1));
        return { page: pg || 1, list: parseList(fetchHtml(url), rule['搜索'] || rule['一级']) };
      },
      play: function (flag, id) {
        var input = id;
        if (typeof rule.lazy === 'function') {
          var ret = rule.lazy.call(rule, flag, id, []);
          if (typeof ret === 'string') return { parse: 0, url: ret };
          if (ret && ret.url) return ret;
        } else if (typeof rule.lazy === 'string' && rule.lazy.indexOf('js:') === 0) {
          var fn = new Function('input', 'flag', rule.lazy.slice(3) + '\n;return input;');
          var out = fn(input, flag);
          if (typeof out === 'string') return { parse: 0, url: out };
          if (out && out.url) return out;
        }
        return { parse: 1, url: id };
      }
    };
  }
  G.__drpySpider = drpySpider;
  G.__jsEvalReturn = function (x) { return x; };
})();
