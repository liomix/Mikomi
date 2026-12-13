(function() {
  var app = window.mapApp;
  if (!app) return { ready: false, total: 0, hits: [] };
  var raw = app.bangumis || [];
  if (!raw.length) return { ready: false, total: 0, hits: [] };

  function text(v) {
    if (v == null) return '';
    if (typeof v === 'string') return v;
    if (v.join) return v.join(' ');
    return '';
  }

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

  // 排副本，别动站点那份数组：`bangumis` 是 getter，但返回的是内部对象引用，
  // 原地 sort 会把站点自己的顺序改掉（它按 priority 排过，改了会影响地图上的显示）。
  var list = raw.slice().sort(function(x, y) {
    var d = ((y && y.modified) || 0) - ((x && x.modified) || 0);
    if (d) return d;
    return ((y && y.points) || []).length - ((x && x.points) || []).length;
  });

  var out = [];
  var limit = Math.min(list.length, __LIMIT__);
  for (var i = 0; i < limit; i++) {
    var bgm = list[i];
    if (!bgm) continue;
    var cnText = text(bgm.cn);
    var enText = text(bgm.title);
    out.push({
      kind: 'bangumi',
      index: i,
      id: bgm.id == null ? '' : String(bgm.id),
      title: cnText || enText,
      subtitle: (cnText && enText && enText !== cnText) ? enText : '',
      city: text(bgm.city),
      cover: absolute(bgm.cover),
      points: (bgm.points || []).length
    });
  }
  return { ready: true, total: list.length, hits: out };
})()
