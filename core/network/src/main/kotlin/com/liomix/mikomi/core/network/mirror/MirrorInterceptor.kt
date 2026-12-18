package com.liomix.mikomi.core.network.mirror

import java.io.IOException
import okhttp3.Interceptor
import okhttp3.Response

/**
 * 静态资源换源拦截器：命中镜像前缀的请求先走最快镜像，失败就回源到规范地址。
 *
 * 只改传输层 URL，不改调用方的 URL（JSON 里的地址、Coil 的缓存 key 都仍是规范地址）：
 * 所以切镜像不会换缓存，JSON 数据也不用写入镜像域名。
 *
 * 判定「失败」包括：连接/读写异常、HTTP 非 2xx（例如镜像还没同步到新文件返回 404）。
 * 调用被取消时直接向上抛，不做无意义回源。
 */
class MirrorInterceptor(
    private val mirrors: List<ResourceMirror>,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        for (mirror in mirrors) {
            val mirrorUrl = mirror.rewriteToMirror(request.url) ?: continue
            val mirrored = try {
                chain.proceed(request.newBuilder().url(mirrorUrl).build())
            } catch (error: IOException) {
                if (chain.call().isCanceled()) throw error
                null
            }
            if (mirrored != null) {
                if (mirrored.isSuccessful) return mirrored
                mirrored.close()
            }
        }
        // 没有命中规则、或所有镜像都失败：直接请求规范地址（GitHub Pages）
        return chain.proceed(request)
    }
}
