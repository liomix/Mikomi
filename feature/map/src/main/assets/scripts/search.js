(function() {
  var app = window.mapApp;
  if (!app) return { ready: false, total: 0, hits: [] };
  var keyword = (__KEYWORD__ || '').trim();
  if (!keyword) return { ready: true, total: 0, hits: [] };

  // 站点把关键词直接当正则用（不转义）。输入「(」这类非法模式会抛异常，
  // 这里兜住并按「没有结果」处理，别让一次输入把页面搞崩。
  var re;
  try { re = new RegExp(keyword, 'i'); } catch (e) { return { ready: true, total: 0, hits: [] }; }

  // bangumis 的 getter 每次都 Object.values + 全量排序，输入过程中反复调用
  // 会在几千部作品上白做一次 O(n log n)。按条数变化缓存一份。
  var raw = app.bangumis || [];
  if (!window.__mikomiIndex || window.__mikomiIndexSize !== raw.length) {
    window.__mikomiIndex = raw;
    window.__mikomiIndexSize = raw.length;
  }
  var list = window.__mikomiIndex;

  // 城市等字段在站点数据里可能是字符串，也可能是数组，统一成字符串再比。
  function text(v) {
    if (v == null) return '';
    if (typeof v === 'string') return v;
    if (v.join) return v.join(' ');
    return '';
  }

  // 站点存的是相对路径，补成绝对地址交给 Coil：
  // /images/xxx 走图片 CDN（与站点自己的替换规则一致），其余按站点域名补全。
  function absolute(src) {
    var s = text(src);
    if (!s) return '';
    // 站点有一部分老数据的 cover 是 http:// 明文地址，Android 默认禁明文，
    // 原样交给 Coil 会直接失败；统一升成 https（站点自己也做这一步）。
    if (/^http:\/\//i.test(s)) s = 'https://' + s.slice(7);
    // 官方 Bangumi 图（lain.bgm.tv）先并到 anitabi 的图床上，路径不变、加 /img 前缀。
    if (/^(https?:)?\/\/lain\.bgm\.tv/i.test(s)) {
      s = s.replace(/^(https?:)?\/\/lain\.bgm\.tv/i, 'https://bgm-api.anitabi.cn/img');
    }
    // 关键一步：`bgm-api` 是接口域名，直连会被 Cloudflare 挡成 403（浏览器单独打开
    // 同一张图也打不开，Chrome 报 ERR_BLOCKED_BY_ORB）。站点自己取图时把它换成转存域名
    // `bgm-tc`（见 af0fb620.js 的 T$），这里跟它保持同一口径。
    s = s.replace('https://bgm-api.anitabi.cn', 'https://bgm-tc.anitabi.cn');
    if (/^https:/i.test(s)) return s;
    if (s.indexOf('//') === 0) return 'https:' + s;
    if (s.indexOf('/images/') === 0) return 'https://image-anitabi.magiconch.com/' + s.slice(8);
    if (s.charAt(0) === '/') return 'https://www.anitabi.cn' + s;
    return 'https://www.anitabi.cn/' + s;
  }

  var spots = [];
  var works = [];
  // 城市项从「作品实际填的 city」反推，而不是站点那份 `Citys`：
  // 后者是按行政区划树统计的（省 / 市 / 区每一级都有条目），拿它当关键词会出现
  // 「点进去一个作品都没有」的中间级城市。用作品自己的 city 值，点了一定有东西可飞。
  var cityCounts = {};
  var cityOrder = [];
  for (var i = 0; i < list.length; i++) {
    var b = list[i];
    if (!b) continue;

    var ownCity = text(b.city);
    if (ownCity) {
      if (!cityCounts[ownCity]) { cityCounts[ownCity] = 0; cityOrder.push(ownCity); }
      cityCounts[ownCity]++;
    }

    // 一、地标：命中就记下所属作品，点的时候连同作品一起选中。
    // 这里故意不合并同名点：同一处取景地会按集数拆成多条记录（坐标差几十米、
    // id 各不相同），站点自己的 `L()` 也是逐点 push，保持一致。
    var pts = b.points || [];
    for (var j = 0; j < pts.length; j++) {
      var p = pts[j];
      if (!p) continue;
      if (re.test(text(p.cn)) || re.test(text(p.name)) || (p.image && re.test(text(p.image)))) {
        spots.push({ point: p, owner: b });
      }
    }

    // 二、作品本身：中文名 / 英文名 / 原名 / 分类。
    if ((b.cn && re.test(b.cn)) || (b.en && re.test(b.en)) ||
        (b.title && re.test(b.title)) || (b.cat && re.test(b.cat))) {
      works.push(b);
      continue;
    }

    // 三、城市：与站点同样的口径（父级路径取不到就只比城市名本身）。
    if (b.city) {
      var cityText = text(b.city);
      if (app.getFullCityAddress) {
        try {
          var path = app.getFullCityAddress(b.city);
          if (path && path.length) cityText = path.slice(1).join(',');
        } catch (e2) { }
      }
      if (re.test(cityText)) works.push(b);
    }
  }

  // 作品按取景点数量降序：同名作品里先给能在地图上看到东西的那一部。
  works.sort(function(x, y) { return (y.points || []).length - (x.points || []).length; });

  // 命中关键词的城市按作品数降序，最多三条（多级行政区很容易一次命中十几个）。
  var cities = [];
  for (var co = 0; co < cityOrder.length; co++) {
    if (re.test(cityOrder[co])) cities.push(cityOrder[co]);
  }
  cities.sort(function(x, y) { return cityCounts[y] - cityCounts[x]; });
  if (cities.length > 3) cities = cities.slice(0, 3);

  var items = [];
  for (var a = 0; a < cities.length; a++) items.push({ kind: 'city', name: cities[a] });
  for (var sp = 0; sp < spots.length; sp++) {
    items.push({ kind: 'point', point: spots[sp].point, owner: spots[sp].owner });
  }
  for (var w = 0; w < works.length; w++) items.push({ kind: 'bangumi', bangumi: works[w] });

  // 完整对象留在页面里，点击时按下标取回；回传的只是精简字段。
  window.__mikomiHits = items;

  var out = [];
  var limit = Math.min(items.length, __LIMIT__);
  for (var k = 0; k < limit; k++) {
    var it = items[k];
    if (it.kind === 'city') {
      out.push({ kind: 'city', index: k, id: '', title: it.name, subtitle: '', city: it.name, cover: '', points: 0 });
    } else if (it.kind === 'point') {
      var owner = it.owner;
      out.push({
        kind: 'point',
        index: k,
        // 点击时按 id 在页面里现取对象；下标那份快照会随页面重建失效。
        id: it.point.id == null ? '' : String(it.point.id),
        title: text(it.point.cn) || text(it.point.name),
        subtitle: owner ? (text(owner.cn) || text(owner.title)) : '',
        city: owner ? text(owner.city) : '',
        cover: absolute(it.point.image || (owner && owner.cover)),
        points: 0
      });
    } else {
      var bgm = it.bangumi;
      var cnText = text(bgm.cn);
      var enText = text(bgm.title);
      out.push({
        kind: 'bangumi',
        index: k,
        id: bgm.id == null ? '' : String(bgm.id),
        title: cnText || enText,
        subtitle: (cnText && enText && enText !== cnText) ? enText : '',
        city: text(bgm.city),
        cover: absolute(bgm.cover),
        points: (bgm.points || []).length
      });
    }
  }
  // 作品列表还是空的，说明地图数据没加载完——这时候「没找到」是假象。
  return { ready: list.length > 0, total: items.length, hits: out };
})()
