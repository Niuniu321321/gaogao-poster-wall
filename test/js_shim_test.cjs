// Desktop test for assets/js/gaogao-shim.js (node, no Android).
// Simulates the __host bridge JsSpider.java injects.
const fs = require('fs');
const crypto = require('crypto');
let pass = 0;
function check(ok, name) {
  if (!ok) throw new Error('FAIL: ' + name);
  pass++; console.log('ok - ' + name);
}
const pages = {
  'https://example.com/': '<html><body><div class="list">'
    + '<a class="item" href="/v/1"><img src="/p/1.jpg"><span class="t">电影一</span><span class="r">HD</span></a>'
    + '<a class="item" href="/v/2"><img src="/p/2.jpg"><span class="t">电影二</span><span class="r">4K</span></a>'
    + '</div></body></html>',
  'https://example.com/v/1': '<html><body><h1>电影一</h1><img class="cover" src="/p/1.jpg">'
    + '<div class="desc">简介一</div><div class="tabs"><span>线路A</span></div>'
    + '<ul class="eps"><li><a href="/play/1">第1集</a></li><li><a href="/play/2">第2集</a></li></ul>'
    + '</body></html>',
  'https://api.example.com/home': JSON.stringify({ class: [{ type_id: '1', type_name: '电影' }], list: [] })
};
const store = {};
globalThis.__host = {
  req: (url) => JSON.stringify({ code: pages[url] ? 200 : 404, content: pages[url] || '', headers: {} }),
  log: () => {},
  md5: (s) => crypto.createHash('md5').update(s).digest('hex'),
  sha1: (s) => crypto.createHash('sha1').update(s).digest('hex'),
  sha256: (s) => crypto.createHash('sha256').update(s).digest('hex'),
  b64enc: (s) => Buffer.from(s, 'utf8').toString('base64'),
  b64dec: (s) => Buffer.from(s, 'base64').toString('utf8'),
  aes: () => '',
  localGet: (k) => store[k] || '',
  localSet: (k, v) => { store[k] = v; }
};
const nativeSetTimeout = setTimeout;
eval(fs.readFileSync(__dirname + '/../assets/js/gaogao-shim.js', 'utf8'));

// cheerio-lite
const $ = load(pages['https://example.com/']);
check($('.list .item').length === 2, 'cheerio descendant');
check($('.item .t').first().text() === '电影一', 'cheerio text');
check($('.item').eq(1).attr('href') === '/v/2', 'cheerio attr eq');
check(pdfh(pages['https://example.com/'], '.item:eq(0) .t&&Text') === '电影一', 'pdfh eq text');
check(md5('abc') === '900150983cd24fb0d6963f7d28e17f72', 'md5 bridge');
check(Crypto.MD5('abc').toString() === md5('abc'), 'Crypto.MD5 shim');
check(_.map([1, 2], x => x + 1).join() === '2,3', 'lodash map');

// CatVod-style spider (as JsCore.transform would leave it)
globalThis.__spider = undefined;
eval(`
  let spider = {
    init: async function(ext) { this.ext = ext; },
    home: async function() {
      let r = req('https://api.example.com/home');
      return JSON.parse(r.content);
    },
    category: async function(tid, pg) {
      let html = req('https://example.com/').content;
      let $ = load(html);
      let list = [];
      $('.item').each(function() {
        list.push({ vod_name: $(this).find('.t').text(),
                    vod_id: $(this).attr('href'),
                    vod_pic: $(this).find('img').attr('src') });
      });
      return { page: pg, list };
    },
    play: async function(flag, id) { return { parse: 0, url: 'https://cdn.example.com' + id + '.m3u8' }; }
  };
  globalThis.__spider = __jsEvalReturn(spider);
`);
(async () => {
  await __spider.init('ext1');
  const home = await __spider.home();
  check(home.class[0].type_name === '电影', 'cat spider home');
  const cat = await __spider.category('1', 1);
  check(cat.list.length === 2 && cat.list[1].vod_name === '电影二', 'cat spider category');
  const play = await __spider.play('线路A', '/play/1');
  check(play.url.endsWith('.m3u8'), 'cat spider play');

  // drpy rule adapter
  const rule = {
    title: '测试', host: 'https://example.com', url: '/fyclass/fypage',
    searchUrl: '/search/**', searchable: 2,
    class_name: '电影&剧集', class_url: '1&2',
    headers: {},
    '一级': '.item;.t&&Text;img&&src;.r&&Text;a&&href',
    '二级': { title: 'h1&&Text', img: '.cover&&src', desc: '.desc&&Text',
              content: '.desc&&Text', tabs: '.tabs span', lists: '.eps li a;Text;a&&href' },
    '搜索': '.item;.t&&Text;img&&src;.r&&Text;a&&href',
    lazy: 'js:input = "https://cdn.example.com" + input + ".m3u8";'
  };
  // category url /1/1 not in pages; point rule.url at root fixture
  rule.url = '/';
  const drpy = __drpySpider(rule);
  const dhome = await drpy.home();
  check(dhome.class.length === 2, 'drpy home classes');
  const dcat = await drpy.category('1', 1);
  check(dcat.list.length === 2 && dcat.list[0].vod_name === '电影一'
    && dcat.list[0].vod_id === 'https://example.com/v/1', 'drpy category list');
  const ddetail = await drpy.detail('https://example.com/v/1');
  check(ddetail.list[0].vod_name === '电影一'
    && ddetail.list[0].vod_play_url.includes('第1集$https://example.com/play/1'),
    'drpy detail episodes');
  const dplay = await drpy.play('线路A', '/play/1');
  check(dplay.url === 'https://cdn.example.com/play/1.m3u8', 'drpy lazy js');

  // timers + sleep pump
  let fired = false;
  setTimeout(() => { fired = true; }, 10);
  await new Promise(r => nativeSetTimeout(r, 30));
  __gaogaoPump();
  check(fired, 'timer pump');

  console.log(pass + ' js shim tests passed');
})().catch(e => { console.error(e); process.exit(1); });
