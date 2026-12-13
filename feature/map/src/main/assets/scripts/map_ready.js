(function() {
  var app = window.mapApp;
  if (!app) return 0;
  var map = app.map;
  if (!map || typeof map.loaded !== 'function') return 0;
  var canvas = document.querySelector('.mapboxgl-canvas');
  if (!canvas || !canvas.clientWidth || !canvas.clientHeight) return 0;
  // 作品数据没到之前地图上没有任何标记，等于半个空页。
  // `bangumis` 是每次访问都重算的 getter（Object.values + 排序），
  // 这里读 `BangumiIds` 这个普通对象，避免 8 次/秒的重复计算。
  var ids = app.BangumiIds;
  var hasData = ids ? Object.keys(ids).length > 0 : !!(app.bangumis && app.bangumis.length);
  if (!hasData) return 0;
  try {
    if (map.loaded()) return 2;
  } catch (e) { }
  try {
    if (map.areTilesLoaded && map.areTilesLoaded()) return 1;
  } catch (e) { }
  return 0;
})()
