(function() {
  // 与 hide_overlay.js 同一套抢注约定：文档还没有 <head> 时直接退出，等下一轮延迟注入。
  var root = document.head || document.documentElement;
  if (!root) return;

  // 每次都摘旧重挂：样式随按钮规格演进，缓存下来的 WebView 也要拿到新规则。
  var OLD_ID = 'mikomi-back-button';
  var old = document.getElementById(OLD_ID);
  if (old) old.parentNode.removeChild(old);

  var textColor = __TEXT__;
  var glassBackground = __BACKGROUND__;
  var glassBorder = __BORDER__;
  var style = document.createElement('style');
  style.id = OLD_ID;
  // 照 core/component/Button.kt 的玻璃按钮：
  // - 真毛玻璃：backdrop-filter 糊背后 + 饱和 1.3，与 Glass 的 12dp / 1.3 一致
  // - 半透明染色（GlassRole.Overlay 的 0.92 × TintFactor 0.6）＋顶部微光＋1dp 发丝边
  // - 主色文字、48 高、8 圆角、左右 24 内边距、图标与文字隔 8
  // - 按压反馈只有水波纹：关掉 WebView 自带矩形点击高亮，波纹被圆角裁住
  // 只改外观，不动站点给 .back 的定位（桌面固定在侧栏右侧、手机在底部卡片右下角）。
  style.textContent = [
    '.side-box .back{',
      'display:inline-flex!important;',
      'align-items:center!important;',
      'justify-content:center!important;',
      'gap:8px!important;',
      'height:48px!important;',
      'line-height:1!important;',
      'padding:0 24px!important;',
      'background-color:' + glassBackground + '!important;',
      'background-image:linear-gradient(180deg,rgba(255,255,255,.10) 0%,rgba(255,255,255,0) 45%)!important;',
      'color:' + textColor + '!important;',
      'border:1px solid ' + glassBorder + '!important;',
      'border-radius:8px!important;',
      'box-shadow:none!important;',
      'overflow:hidden!important;',
      '-webkit-backdrop-filter:blur(12px) saturate(1.3)!important;',
      'backdrop-filter:blur(12px) saturate(1.3)!important;',
      '-webkit-tap-highlight-color:transparent!important;',
      '-webkit-user-select:none!important;',
      'user-select:none!important;',
      'outline:none!important;',
      'font-family:sans-serif!important;',
      'font-size:14px!important;',
      'font-weight:500!important;',
      'letter-spacing:.1px!important;',
      'white-space:nowrap!important;',
      'transform-origin:center!important;',
      'transition:transform 350ms cubic-bezier(.175,.885,.32,1.275)!important;',
    '}',
    // 左侧箭头：替换站点原来的方块阴影箭头，改成与 Button 前导图标同款的细线 chevron
    '.side-box .back:before{',
      'content:""!important;',
      'position:static!important;',
      'top:auto!important;left:auto!important;bottom:auto!important;',
      'flex:none!important;',
      'width:8px!important;height:8px!important;',
      'margin:0!important;',
      'box-shadow:none!important;',
      'border-left:2px solid currentColor!important;',
      'border-bottom:2px solid currentColor!important;',
      'transform:rotate(45deg)!important;',
    '}',
    '.side-box .back:active{',
      'transform:scale(.9)!important;',
      'transition:transform 80ms cubic-bezier(.25,.1,.25,1)!important;',
    '}',
    // 水波纹：按下时从按钮中心扩散的圆，overflow:hidden 把它裁进圆角
    '.side-box .back:after{',
      'content:""!important;',
      'position:absolute!important;',
      'left:50%!important;',
      'top:50%!important;',
      'width:180px!important;',
      'height:180px!important;',
      'margin:-90px 0 0 -90px!important;',
      'border-radius:50%!important;',
      'background:currentColor!important;',
      'opacity:0!important;',
      'pointer-events:none!important;',
      'transform:scale(0)!important;',
    '}',
    '.side-box .back:active:after{',
      'animation:mikomi-back-ripple 450ms ease-out!important;',
    '}',
    '@keyframes mikomi-back-ripple{',
      '0%{transform:scale(0);opacity:.22}',
      '100%{transform:scale(1);opacity:0}',
    '}',
  ].join('');
  root.appendChild(style);
})();
