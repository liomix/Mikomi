package com.liomix.mikomi.core.data.source.video.plugin.rule

import com.liomix.mikomi.core.data.source.video.shared.support.resolveUrl
import com.liomix.mikomi.core.model.video.VideoFailureReason
import com.liomix.mikomi.core.model.video.VideoSourceException
import javax.xml.xpath.XPathConstants
import javax.xml.xpath.XPathFactory
import org.jsoup.Jsoup
import org.jsoup.helper.W3CDom
import org.w3c.dom.Node
import org.w3c.dom.NodeList

/**
 * 插件规则的 XPath 1.0 选择器执行器。
 *
 * 站点 HTML 大多不是合法 XML，所以先用 jsoup 解析成树，再由 W3CDom 转 DOM，
 * 最后交给 javax.xml.xpath 求值。两处语义与规则语言对齐：
 * - 相对选择器（`//div/a`）使用前改写成 `.//div/a`，否则 XPath 永远从文档根查；
 * - 文本取 textContent 并压空白，元素节点与文本节点都能用。
 */
internal object VideoRuleSelector {

    /** XPathFactory 不是线程安全的，按线程缓存 */
    private val xpathFactory = object : ThreadLocal<XPathFactory>() {
        override fun initialValue(): XPathFactory = XPathFactory.newInstance()
    }

    /**
     * 把 HTML 解析成 DOM。
     *
     * namespaceAware(false) 必须有：默认的 XHTML 命名空间下 XPath 1.0 的 `//div` 一个都命中不了。
     */
    fun document(html: String, baseUrl: String?): org.w3c.dom.Document =
        W3CDom().namespaceAware(false).fromJsoup(Jsoup.parse(html, baseUrl.orEmpty()))

    /** 在 scope 下按 expr 取节点；表达式写错算规则坏了，不静默成空结果 */
    fun select(scope: Node, expr: String): List<Node> {
        val trimmed = expr.trim()
        if (trimmed.isEmpty()) return emptyList()
        val factory = xpathFactory.get() ?: XPathFactory.newInstance().also(xpathFactory::set)
        val nodes = runCatching {
            factory.newXPath().evaluate(trimmed, scope, XPathConstants.NODESET) as NodeList
        }.getOrElse { e ->
            throw VideoSourceException(VideoFailureReason.RuleBroken, trimmed, e)
        }
        return (0 until nodes.length).map(nodes::item)
    }

    /** 相对选择器：`//x` → `.//x`、`/x` → `./x`，其余原样 */
    fun scoped(expr: String): String {
        val trimmed = expr.trim()
        return if (trimmed.startsWith("/")) ".$trimmed" else trimmed
    }

    /** 取第一条匹配文本；没有匹配或全是空白时返回 null */
    fun firstText(scope: Node, expr: String): String? =
        select(scope, scoped(expr)).firstNotNullOfOrNull { it.text()?.takeIf(String::isNotBlank) }

    /**
     * 取第一条匹配节点指向的链接：依次看 href / src / data-src，
     * 再往里找第一个 `<a>`；相对地址按 baseUrl 拼成绝对地址。
     */
    fun firstHref(scope: Node, expr: String, baseUrl: String?): String? {
        val node = select(scope, scoped(expr)).firstOrNull() ?: return null
        val raw = node.attr("href")
            ?: node.attr("src")
            ?: node.attr("data-src")
            ?: select(node, ".//a").firstOrNull()?.attr("href")
            ?: return null
        return resolveUrl(baseUrl, raw)
    }

    fun resolve(baseUrl: String?, raw: String?): String? = resolveUrl(baseUrl, raw)
}

/** 节点自身的属性；文本节点也走得通，只是永远为空 */
internal fun Node.attr(name: String): String? {
    val value = (this as? org.w3c.dom.Element)?.getAttribute(name).orEmpty()
    return value.takeIf { it.isNotBlank() }
}

/** 节点文本，压掉多余空白 */
internal fun Node.text(): String? = textContent?.let(::collapseText)

private fun collapseText(text: String): String =
    text.replace('\u00A0', ' ').replace(WHITESPACE_REGEX, " ").trim()

private val WHITESPACE_REGEX = Regex("\\s+")
