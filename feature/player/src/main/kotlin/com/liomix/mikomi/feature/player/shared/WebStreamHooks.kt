package com.liomix.mikomi.feature.player.shared

import android.webkit.JavascriptInterface

/** JS 桥对象名：页面脚本写死这个名字，两边必须一致 */
internal const val SNIFF_BRIDGE = "MikomiSniffer"

/** 页面 → 原生的地址回传桥；只收 http(s) 字符串，不暴露任何其他能力 */
internal class WebSniffBridge(private val onUrl: (String) -> Unit) {

    @JavascriptInterface
    fun onStream(url: String) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return
        onUrl(url)
    }
}

/**
 * 页面内探测脚本：补齐网络层认不出的两种情况——fetch/XHR 读到的 `#EXTM3U` 正文，
 * 以及 `<video>/<source src>` 直接给出的媒体地址。带幂等标记，重复注入不会叠两层。
 */
internal val SNIFF_HOOK_JS: String = """
(function () {
  if (window.__mikomiHooked) return;
  window.__mikomiHooked = true;

  function abs(u) {
    if (!u || typeof u !== 'string') return null;
    if (u.indexOf('blob:') === 0 || u.indexOf('data:') === 0) return null;
    try { return new URL(u, location.href).href; } catch (e) { return null; }
  }

  function report(u) {
    var a = abs(u);
    if (!a || a.indexOf('http') !== 0) return;
    try { ${SNIFF_BRIDGE}.onStream(a); } catch (e) {}
  }

  function isPlaylist(t) {
    return typeof t === 'string' && t.slice(0, 64).indexOf('#EXTM3U') >= 0;
  }

  var _text = window.Response && window.Response.prototype && window.Response.prototype.text;
  if (_text) {
    window.Response.prototype.text = function () {
      var self = this;
      return _text.apply(this, arguments).then(function (t) {
        if (isPlaylist(t)) report(self.url);
        return t;
      });
    };
  }

  var _open = XMLHttpRequest.prototype.open;
  XMLHttpRequest.prototype.open = function (m, u) {
    this.__mikomiUrl = u;
    this.addEventListener('load', function () {
      try { if (isPlaylist(this.responseText)) report(this.__mikomiUrl); } catch (e) {}
    });
    return _open.apply(this, arguments);
  };

  function fromVideo(v) {
    if (!v) return false;
    var w = v.clientWidth || 0;
    if (w > 0 && w < 200) return false;
    var s = v.getAttribute && v.getAttribute('src');
    if (s) { report(s); return true; }
    var list = v.getElementsByTagName ? v.getElementsByTagName('source') : [];
    for (var i = 0; i < list.length; i++) {
      var src = list[i].getAttribute('src');
      if (src) { report(src); return true; }
    }
    return false;
  }

  function nudge(v) {
    try {
      if (v && v.paused && v.play) {
        var p = v.play();
        if (p && p.catch) p.catch(function () {});
      }
    } catch (e) {}
  }

  function scan() {
    var vs = document.querySelectorAll('video');
    for (var i = 0; i < vs.length; i++) { fromVideo(vs[i]); nudge(vs[i]); }
  }

  try {
    new MutationObserver(function (ms) {
      for (var i = 0; i < ms.length; i++) {
        var m = ms[i], t = m.target;
        if (t && t.nodeName === 'VIDEO') { fromVideo(t); continue; }
        var added = m.addedNodes || [];
        for (var j = 0; j < added.length; j++) {
          var n = added[j];
          if (!n) continue;
          if (n.nodeName === 'VIDEO') { fromVideo(n); continue; }
          if (n.querySelectorAll) {
            var inner = n.querySelectorAll('video');
            for (var k = 0; k < inner.length; k++) fromVideo(inner[k]);
          }
        }
      }
    }).observe(document.documentElement || document, {
      childList: true, subtree: true, attributes: true, attributeFilter: ['src']
    });
  } catch (e) {}

  setInterval(scan, 1500);
  scan();
})();
"""

/** 遮罩期间静音：同源 iframe 递归处理，定时重试防止播放器在起播时改写 muted */
internal val MUTE_JS: String = """
(function () {
  var muteIn = function (doc) {
    try {
      var list = doc.querySelectorAll('video,audio');
      for (var i = 0; i < list.length; i++) {
        try { list[i].muted = true; } catch (e) {}
      }
      var frames = doc.querySelectorAll('iframe');
      for (var j = 0; j < frames.length; j++) {
        try { if (frames[j].contentDocument) muteIn(frames[j].contentDocument); } catch (e) {}
      }
    } catch (e) {}
  };
  muteIn(document);
  if (window.__mikomiMuteTimer) clearInterval(window.__mikomiMuteTimer);
  window.__mikomiMuteTimer = setInterval(function () { muteIn(document); }, 500);
})();
"""
