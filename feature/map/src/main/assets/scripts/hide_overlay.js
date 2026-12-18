(function() {
  // 抢注时文档可能还没有 <head>（onPageStarted 后的一小段时间里），直接退出，
  // 由下一轮延迟注入接手；在 about:blank 上插进去的样式会随导航一起被丢弃，无副作用。
  var root = document.head || document.documentElement;
  if (!root) return;

  // 地图里站点那排「筛选作品」圆头像（`.window-bangumis-box`）的顶边位置，由页面实测
  // 搜索框底边后传入（形如 `"84.0px"`）；还没量到时为空串，样式里先把那排藏起来。
  var bangumisListTop = __BANGUMIS_LIST_TOP__;

  // 每次都先摘掉旧版本注入的 style：规则会随版本演进（新版本要藏更多东西），
  // 靠「有 id 就跳过」会让缓存下来的 WebView 永远停在旧规则上。
  ['mikomi-hide-changelog', 'mikomi-hide-overlay'].forEach(function(id) {
    var node = document.getElementById(id);
    if (node) node.parentNode.removeChild(node);
  });
  var style = document.createElement('style');
  style.id = 'mikomi-hide-overlay';
  style.textContent = [
    '.func-change-logs-fixed',
    '.mapboxgl-ctrl-group',
    '.mapboxgl-ctrl-random-to-bangumi',
    '.mapboxgl-ctrl-geolocate',
    '.mapboxgl-ctrl-schemes',
    '.mapboxgl-ctrl-zoom-in',
    '.mapboxgl-ctrl-zoom-out',
    '.mapboxgl-ctrl-compass',
    // 左下角的比例尺（mapbox 原生控件，独立一个 div，不在 group 里）。
    '.mapboxgl-ctrl-scale',
    // mapbox 自己贴的一个空链接触摸区（点中会跳 service.html），看不见但能误触。
    '.mbgl-service-link',
    // 站点自己的搜索抽屉（"城市、作品、地标"那个输入框 + 建议列表）。
    // 搜索 UI 已由 App 用 Compose 重画，站点的整套一并藏掉，
    // 否则会在左上角再叠一个输入框，且它下面还带着自己的建议层。
    '.side-search-box',
    '.mapboxgl-user-location',
    '.mapboxgl-user-location-dot',
    '.mapboxgl-user-location-accuracy-circle'
  ].join(',') + '{display:none!important}' +
    // 兜底：万一还有没点名的控件壳（站点自定义容器），把底板/阴影/边框一起抹掉，
    // 空壳就只剩透明像素，不会在画面上留灰色小方块。attribution 保留原样。
    '.mapboxgl-ctrl:not(.mapboxgl-ctrl-attrib){' +
      'background:none!important;box-shadow:none!important;border:0!important}' +
    // 供脚本动态打标：必须是样式表里的 !important，站点之后再改 inline style 也顶不掉。
    '.mikomi-hidden{display:none!important}' +
    // 站点自带的加载指示，全部藏掉 —— App 自己有一份「地图加载中」的环形提示，
    // 站点这几个只会在地图数据到位前后重复闪一下：
    //   `.g-progress-box` 是左上角那条青色进度条（`position:fixed;top:10px;width:300px`，
    //   真机实测出现约 3.4s），`.ui-loading` 是全屏蓝底启动页（里面是 1520px 的地图 SVG），
    //   `.ui-loading-box` 是局部占位容器。
    '.g-progress-box,.ui-loading,.ui-loading-box{display:none!important}' +
    // 侧栏内容区的加载占位（`padding:100px 0 1000px` 的灰字，用来把侧栏撑开）。
    // 这里只抹掉文字、保留占位：直接 display:none 会让侧栏高度跳一下。
    '.side-loading-box{visibility:hidden!important}' +
    // 站点底部的地标缩略图（`.window-point-item` 里的 `img.ui-image.cover`）在手机上偏小：
    // 站点按「一行 5 张」算宽度（`--w:calc((100vw - 70px)/5 - 2px)`，360dp 下约 56px），
    // 取景地根本认不出来。改成一行 3 张，并把容器宽度用满：
    // 容器宽 = vw - left(2) - right(48)，每张还带 2px 右边距 → w = (vw - 50) / n - 2，
    // 三张即 (vw - 56) / 3，360dp 下约 56 -> 101（+80%）。
    // 高度由 `--h:calc(var(--w) * .8)` 自动跟随，容器高度也按 `--h` 算，不用另调。
    '.window-points-box{--w:calc((100vw - 56px)/3)!important}' +
    // 站点顶部那排「筛选作品」圆头像：手机端站点规则把它钉在 `top:54px`（按它自己的
    // 顶栏高度算的），会压在 App 自绘的搜索框上。位置改由页面把搜索框底边量出来传入；
    // 还没传入时先藏起来，免得在错的位置闪一下。
    (bangumisListTop
      ? '.window-bangumis-box{top:' + bangumisListTop + '!important}'
      : '.window-bangumis-box{display:none!important}') +
    // 站点右上角那个「加载中...」是 **html 伪元素**（样式表里 html:after{content:"加载中..."}，
    // html[no-touch] 时 opacity:1 显示），DOM 里根本没有对应节点 —— 所以文本扫描永远抓不到，
    // 只能按伪元素规则点名。content:none 直接不生成盒子，比 display:none 更干净。
    'html:after,html[no-touch]:after{content:none!important;display:none!important}';
  root.appendChild(style);

  // 地图容器尺寸变了，但 mapbox 没收到通知 —— 站点的同步只挂在 `window.resize` 上，
  // 而站点自己的侧栏（作品详情）开关是改 DOM 布局，窗口尺寸一点没变。实测：
  // 打开侧栏 → 点「返回地图」→ `.map-box` 回到 759px 高，canvas 还是侧栏期间那 319px，
  // 下半屏就是一片底色，底部地标缩略图也跟着不显示（它的可见性按视口内的点算）。
  // 这里补一个 ResizeObserver：容器真的变了才 `map.resize()`（不是每帧），
  // 避免把正在跑的飞行动画打断。
  if (!window.mikomiMapResizeHooked) {
    window.mikomiMapResizeHooked = true;
    var mapLastW = 0;
    var mapLastH = 0;
    function syncMapSize() {
      try {
        if (window.mapApp && window.mapApp.map) window.mapApp.map.resize();
      } catch (e) { }
    }
    function onMapBoxResize() {
      var boxNow = document.querySelector('.map-box');
      if (!boxNow) return;
      var rect = boxNow.getBoundingClientRect();
      if (Math.abs(rect.width - mapLastW) < 1 && Math.abs(rect.height - mapLastH) < 1) return;
      mapLastW = rect.width;
      mapLastH = rect.height;
      syncMapSize();
    }
    function attachMapResize() {
      if (window.mikomiMapResizeWatched) return;
      var box = document.querySelector('.map-box');
      if (!box || !window.ResizeObserver) return;
      window.mikomiMapResizeWatched = true;
      new ResizeObserver(onMapBoxResize).observe(box);
      onMapBoxResize();
    }
    // 首屏注入时 `.map-box` 往往还没插进 DOM，隔几档再试。
    attachMapResize();
    setTimeout(attachMapResize, 900);
    setTimeout(attachMapResize, 2600);
  }

  // 「加载中…」按文本认人。标记放 window 上，onPageFinished 会重复注入，只装一套观察者。
  if (window.mikomiLoadingSweep) return;
  window.mikomiLoadingSweep = true;

  var HIDDEN = 'mikomi-hidden';
  // 判定为「提示语」而不是「正文」的长度上限：去掉空白后最多这么多个字。
  var MAX_TIP_LENGTH = 16;
  var hiddenCount = 0;
  var lastRefresh = 0;

  function norm(text) {
    return (text || '').replace(/\s+/g, '');
  }

  function isTipText(text) {
    var t = norm(text).toLowerCase();
    if (!t || t.length > MAX_TIP_LENGTH) return false;
    return t.indexOf('加载中') >= 0 ||
      t.indexOf('正在加载') >= 0 ||
      t.indexOf('载入中') >= 0 ||
      t.indexOf('loading') >= 0;
  }

  // 从命中文字的那一行往上爬：只要父级的文本同样是一句短提示，就继续把父级也算进来。
  // 这样弹窗的壳（底板、遮罩、转圈图标）会一起被藏；遇到体量正常的内容容器就停手，
  // 不会一路爬到地图容器或 body 上。
  function hideShell(el) {
    var target = el;
    for (var up = 0; up < 4; up++) {
      var parent = target.parentElement;
      if (!parent || parent === document.body || parent === document.documentElement) break;
      var text = norm(parent.textContent);
      if (!text || text.length > MAX_TIP_LENGTH) break;
      target = parent;
    }
    if (!target.classList.contains(HIDDEN)) {
      target.classList.add(HIDDEN);
      hiddenCount++;
    }
  }

  function sweepLoading(root) {
    if (!root || !root.querySelectorAll) return;
    var list = root.querySelectorAll('div,span,p,section,strong,em');
    for (var i = 0; i < list.length; i++) {
      var el = list[i];
      // 只处理「光秃秃一段字」的元素：里面还套着东西的是布局容器，藏了会连地图一起没。
      if (el.childElementCount > 1) continue;
      if (isTipText(el.textContent)) hideShell(el);
    }
  }

  // 同一个容器经常被复用：loading 结束后把子节点换成一堆真实内容，
  // 此时文本不再是提示语，必须把 mikomi-hidden 摘掉，否则内容永远不显示。
  function refreshHidden() {
    var list = document.querySelectorAll('.' + HIDDEN);
    hiddenCount = list.length;
    for (var i = 0; i < list.length; i++) {
      if (!isTipText(list[i].textContent)) list[i].classList.remove(HIDDEN);
    }
  }

  sweepLoading(document);

  new MutationObserver(function(mutations) {
    for (var i = 0; i < mutations.length; i++) {
      var added = mutations[i].addedNodes;
      for (var j = 0; j < added.length; j++) {
        var node = added[j];
        if (node.nodeType !== 1) continue;
        // 先比文本再遍历：地图上的 marker 增删很频繁，绝大多数节点不含这些字，
        // 直接跳过，避免每帧都在 DOM 上跑一遍选择器。
        if (norm(node.textContent).toLowerCase().indexOf('loading') < 0 &&
            norm(node.textContent).indexOf('载') < 0) continue;
        if (node.childElementCount === 0) {
          if (isTipText(node.textContent)) hideShell(node);
        } else {
          sweepLoading(node);
        }
      }
    }
    // 有隐藏中的壳时才回头复查，且 500ms 节流：地图平移时 DOM 变动非常密集。
    if (hiddenCount > 0 && Date.now() - lastRefresh > 500) {
      lastRefresh = Date.now();
      refreshHidden();
    }
  }).observe(document.documentElement, {
    childList: true,
    subtree: true,
    characterData: true
  });
})();
