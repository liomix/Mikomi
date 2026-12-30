package com.liomix.mikomi.core.data.source.video.plugin.stream

import com.liomix.mikomi.core.data.source.video.plugin.stream.sites.CyfzStreamResolver
import com.liomix.mikomi.core.data.source.video.plugin.stream.sites.Dm84StreamResolver
import com.liomix.mikomi.core.data.source.video.plugin.stream.sites.K9dmStreamResolver
import com.liomix.mikomi.core.data.source.video.plugin.stream.sites.KekeStreamResolver
import com.liomix.mikomi.core.data.source.video.plugin.stream.sites.LibvioStreamResolver
import com.liomix.mikomi.core.data.source.video.plugin.stream.sites.Lmm21StreamResolver
import com.liomix.mikomi.core.data.source.video.plugin.stream.sites.SefunStreamResolver
import com.liomix.mikomi.core.data.source.video.plugin.stream.sites.SkrStreamResolver
import com.liomix.mikomi.core.data.source.video.plugin.stream.sites.XmfyyStreamResolver
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

/** 把内置站点 resolver 收集进 [StreamResolverRegistry]；新增站点在这里加一行绑定 */
@Module
@InstallIn(SingletonComponent::class)
abstract class StreamResolverModule {

    @Binds
    @IntoSet
    abstract fun bindDm84(impl: Dm84StreamResolver): StreamResolver

    @Binds
    @IntoSet
    abstract fun bindSefun(impl: SefunStreamResolver): StreamResolver

    @Binds
    @IntoSet
    abstract fun bindLmm21(impl: Lmm21StreamResolver): StreamResolver

    @Binds
    @IntoSet
    abstract fun bindKeke(impl: KekeStreamResolver): StreamResolver

    @Binds
    @IntoSet
    abstract fun bindK9dm(impl: K9dmStreamResolver): StreamResolver

    @Binds
    @IntoSet
    abstract fun bindLibvio(impl: LibvioStreamResolver): StreamResolver

    @Binds
    @IntoSet
    abstract fun bindCyfz(impl: CyfzStreamResolver): StreamResolver

    @Binds
    @IntoSet
    abstract fun bindSkr(impl: SkrStreamResolver): StreamResolver

    @Binds
    @IntoSet
    abstract fun bindXmfyy(impl: XmfyyStreamResolver): StreamResolver

    @Binds
    @IntoSet
    abstract fun bindGeneric(impl: GenericStreamResolver): StreamResolver
}
