(function() {
  var app = window.mapApp;
  if (!app) return 'no-app';
  var map = app.map || null;
  var kind = __KIND__;
  var id = __ID__;
  var name = __NAME__;
  var log = [];
  window.__mikomiFit = '';

  function text(v) {
    if (v == null) return '';
    if (typeof v === 'string') return v;
    if (v.join) return v.join(' ');
    return '';
  }

  // 站点存的地标坐标偶尔有脏值（缺字段、越界、0,0），一个坏点就能把 bbox
  // 撑到半个地球 —— 落到世界视图，看起来就像没动。
  function usable(lat, lng) {
    if (!isFinite(lat) || !isFinite(lng)) return false;
    if (Math.abs(lat) > 85) return false;
    if (Math.abs(lng) > 200) return false;
    return !(Math.abs(lat) < 0.01 && Math.abs(lng) < 0.01);
  }

  // 球面距离（米），仅用于离群点裁剪。
  function dist(a, b) {
    var R = 6371000;
    var dLat = (b[0] - a[0]) * Math.PI / 180;
    var dLng = (b[1] - a[1]) * Math.PI / 180;
    var la1 = a[0] * Math.PI / 180, la2 = b[0] * Math.PI / 180;
    var h = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
      Math.cos(la1) * Math.cos(la2) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
    return 2 * R * Math.asin(Math.min(1, Math.sqrt(h)));
  }

  // 与站点 `nr(points, .8)` 同口径的离群点裁剪：按「到其余各点距离之和」取
  // (max+avg)/2*0.8 作阈值。城市项会把多部作品的点合在一起，不裁就会把
  // 横滨撑成整个关东（实测 zoom 5.5 → 7.8）。
  function trimOutliers(list) {
    if (list.length < 4) return list;
    var sums = [];
    var i, j;
    for (i = 0; i < list.length; i++) {
      var s = 0;
      for (j = 0; j < list.length; j++) {
        if (j !== i) s += dist(list[i], list[j]);
      }
      sums.push(s / (list.length - 1));
    }
    var max = -Infinity, total = 0;
    for (i = 0; i < sums.length; i++) {
      if (sums[i] > max) max = sums[i];
      total += sums[i];
    }
    var th = (max + total / sums.length) / 2 * 0.8;
    var kept = [];
    for (i = 0; i < list.length; i++) {
      if (sums[i] <= th) kept.push(list[i]);
    }
    return kept.length < 3 ? list : kept;
  }

  function boundsOf(points) {
    if (!points || !points.length) return null;
    var geos = [];
    for (var i = 0; i < points.length; i++) {
      var geo = points[i] && points[i].geo;
      if (!geo || geo.length < 2) continue;
      var lat = Number(geo[0]);
      var lng = Number(geo[1]);
      if (!usable(lat, lng)) continue;
      geos.push([lat, lng]);
    }
    if (!geos.length) return null;
    var kept = trimOutliers(geos);
    var minLat = 90, maxLat = -90, minLng = 180, maxLng = -180;
    for (var k = 0; k < kept.length; k++) {
      var la = kept[k][0], ln = kept[k][1];
      if (la < minLat) minLat = la;
      if (la > maxLat) maxLat = la;
      if (ln < minLng) minLng = ln;
      if (ln > maxLng) maxLng = ln;
    }
    return { minLat: minLat, maxLat: maxLat, minLng: minLng, maxLng: maxLng, count: kept.length };
  }

  function centerOf(b) {
    return [(b.minLng + b.maxLng) / 2, (b.minLat + b.maxLat) / 2];
  }

  function isSingle(b) {
    return (b.maxLat - b.minLat) < 0.0001 && (b.maxLng - b.minLng) < 0.0001;
  }

  // 墨卡托 y（0..1，赤道 0.5）。自己算缩放是为了不依赖 mapbox 的
  // cameraForBounds —— v1/v2 的签名与返回结构都变过，而 fitBounds 的
  // 内边距语义在不同版本里也不一致。
  function mercY(lat) {
    var s = Math.sin(lat * Math.PI / 180);
    if (s > 0.9999) s = 0.9999;
    if (s < -0.9999) s = -0.9999;
    return 0.5 - Math.log((1 + s) / (1 - s)) / (4 * Math.PI);
  }

  // 与站点 fitBoundsByBangumi 同口径：min(宽,高) 的 7% 作内边距、maxZoom 17。
  // 世界宽 = 512 * 2^zoom 像素，所以 zoom = log2(可用像素 / (跨度 * 512))。
  //
  // @param minZoom 0 表示不设下限。城市项给一个城市尺度的下限：横滨这类
  //   「一部作品一个城市、点散在都市圈」的数据按 bbox 算出来只有 z7~8，
  //   跟默认的日本全景几乎没差别，用户会以为没飞。
  function cameraOf(b, minZoom) {
    var pad = Math.round(Math.min(window.innerWidth || 400, window.innerHeight || 800) * 0.07);
    var z;
    if (isSingle(b)) {
      z = 15;
    } else {
      var w = Math.max(32, (window.innerWidth || 400) - pad * 2);
      var h = Math.max(32, (window.innerHeight || 800) - pad * 2);
      var dx = Math.abs(b.maxLng - b.minLng) / 360;
      var dy = Math.abs(mercY(b.minLat) - mercY(b.maxLat));
      var zx = dx > 0 ? Math.log2(w / (dx * 512)) : 17;
      var zy = dy > 0 ? Math.log2(h / (dy * 512)) : 17;
      z = Math.min(zx, zy, 17);
    }
    if (!isFinite(z)) z = 15;
    if (minZoom && z < minZoom) z = minZoom;
    if (z > 17) z = 17;
    if (z < 1) z = 1;
    return { center: centerOf(b), zoom: Math.round(z * 100) / 100 };
  }

  function snap() {
    try {
      var c = map.getCenter();
      return { lat: c.lat, lng: c.lng, zoom: map.getZoom() };
    } catch (e) {
      return null;
    }
  }

  function fmt(s) {
    return s ? s.zoom.toFixed(2) + '@' + s.lat.toFixed(2) + ',' + s.lng.toFixed(2) : 'null';
  }

  function nearlySame(a, b) {
    if (!a || !b) return true;
    return Math.abs(a.zoom - b.zoom) < 0.05 &&
      Math.abs(a.lat - b.lat) < 0.001 &&
      Math.abs(a.lng - b.lng) < 0.001;
  }

  // 飞一次，并且**确认它真的飞了**。
  //
  // 只调 fitBounds 是不够的，有两层静默失败：
  // ① 站点自己那条链（setBangumiNoFly 的六个副作用 → nextTick(fitBoundsByBangumi)）
  //    任何一步抛异常都会断在起飞之前，而 nextTick 是 Promise.resolve().then()，
  //    异常回不到调用方；我们这条也在 setTimeout 里，同样静默。
  // ② **setPadding 会立刻掐掉正在跑的动画**（实测：飞行途中 300ms 调一次，
  //    相机冻在 z=4.61 再也不动）。而点击后收起键盘 / insets 变化会改变 WebView
  //    高度 → 站点的 resize 监听 → `map.setPadding(Xn())`。所以站点自己的 2s 飞行
  //    也会被打断 —— 这才是「定位 ok 但没飞」的真凶。
  //
  // 对策：resize 之后把这次飞行重发一遍（等布局稳定），再配两道验收。
  function flyToBounds(b, minZoom) {
    if (!map) { log.push('no-map'); window.__mikomiFit = log.join(' '); return; }
    var before = snap();
    var cam = cameraOf(b, minZoom);
    var tries = 0;
    log.push('from=' + fmt(before), 'to=' + fmt({ zoom: cam.zoom, lat: cam.center[1], lng: cam.center[0] }));

    // 只用 flyTo + 自己算的相机，不调 fitBounds：
    // 相机口径完全在我们手里，缩放能夹、落点可复现，也不踩 mapbox 各版本
    // 之间 fitBounds / cameraForBounds 的差异。
    function apply() {
      tries++;
      try { map.resize(); } catch (e) { }
      try {
        map.flyTo({ center: cam.center, zoom: cam.zoom, duration: 1200, essential: true });
        log.push('fly#' + tries);
      } catch (e2) {
        log.push('fly-err=' + (e2 && e2.message ? e2.message : 'err'));
      }
    }

    function moved() {
      var now = snap();
      return !!(before && now && !nearlySame(before, now));
    }

    var guard = 0;
    function onResize() {
      clearTimeout(guard);
      guard = setTimeout(apply, 220);
    }
    try { window.addEventListener('resize', onResize); } catch (e) { }

    apply();

    // 700ms 还在原地（多半是刚起跑就被打断）再发一次；
    // 1.8s 仍未到位就直接 jumpTo 硬落位。
    setTimeout(function () { if (!moved()) apply(); }, 700);
    setTimeout(function () {
      try { window.removeEventListener('resize', onResize); } catch (e) { }
      clearTimeout(guard);
      var aim = { zoom: cam.zoom, lat: cam.center[1], lng: cam.center[0] };
      var jumped = false;
      if (!moved() && !nearlySame(snap(), aim)) {
        try {
          map.jumpTo({ center: cam.center, zoom: cam.zoom });
          jumped = true;
        } catch (e3) { }
      }
      window.__mikomiFit = log.join(' ') + ' | end=' + fmt(snap()) + (jumped ? ' (jumped)' : ' (eased)');
    }, 1800);
  }

  function findBangumi() {
    var byId = app.BangumiIds || {};
    if (byId[id]) return byId[id];
    var list = app.bangumis || [];
    for (var i = 0; i < list.length; i++) {
      if (list[i] && String(list[i].id) === id) return list[i];
    }
    return null;
  }

  function findPoint() {
    var byId = app.PointIds || {};
    if (byId[id]) return byId[id];
    var list = app.bangumis || [];
    for (var i = 0; i < list.length; i++) {
      var pts = (list[i] && list[i].points) || [];
      for (var j = 0; j < pts.length; j++) {
        if (pts[j] && String(pts[j].id) === id) return pts[j];
      }
    }
    return null;
  }

  // 某座城市下所有作品的取景点（城市项是从「作品自己填的 city」反推的，精确比对即可）。
  function pointsOfCity(cityName) {
    var all = [];
    if (!cityName) return all;
    var list = app.bangumis || [];
    for (var i = 0; i < list.length; i++) {
      var b = list[i];
      if (!b || text(b.city) !== cityName) continue;
      var pts = b.points || [];
      for (var j = 0; j < pts.length; j++) all.push(pts[j]);
    }
    return all;
  }

  var target = null;

  if (kind === 'bangumi') {
    var bgm = findBangumi();
    if (!bgm) return 'miss-bangumi';
    target = boundsOf(bgm.points);
    if (!target) {
      // 极少数条目一个取景点都没有（数据还没细化到坐标），站点自己此时也是
      // `if (!o.length) return`，等于点了没反应。用同城其它作品的点兜底。
      target = boundsOf(pointsOfCity(text(bgm.city)));
    }
    try { app.setBangumi(bgm); } catch (e) {
      try { app.setBangumiNoFly(bgm); } catch (e2) { }
    }
  } else if (kind === 'point') {
    var p = findPoint();
    if (!p) return 'miss-point';
    var owner = app.BangumiIds ? app.BangumiIds[p.aid] : null;
    target = boundsOf([p]);
    // 站点原始点上没有 aid（那是它搜索时临时补的），`setBangumiAndPoint` 靠它反查作品。
    var spot = p.aid == null && owner ? Object.assign({}, p, { aid: owner.id }) : p;
    try { app.setBangumiAndPoint(spot); } catch (e3) {
      try { if (owner) app.setBangumiNoFly(owner); } catch (e4) { }
    }
  } else if (kind === 'city') {
    target = boundsOf(pointsOfCity(name));
  } else {
    return 'miss-kind';
  }

  if (!target) return 'no-geo';

  // 无条件自己飞一次：站点那条链可能断在中途（见上面的说明），必须确保相机移动。
  setTimeout(function () { flyToBounds(target, kind === 'city' ? 11 : 0); }, 60);
  return 'ok|map=' + (map ? 1 : 0) + '|pts=' + target.count;
})()
