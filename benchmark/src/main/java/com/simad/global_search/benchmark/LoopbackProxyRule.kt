package com.simad.global_search.benchmark

import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import java.io.IOException
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI

internal class LoopbackProxyRule : TestRule {
    override fun apply(
        base: Statement,
        description: Description,
    ): Statement = object : Statement() {
        override fun evaluate() {
            val previous = ProxySelector.getDefault()
            val selector = object : ProxySelector() {
                override fun select(uri: URI): List<Proxy> = if (uri.host?.removeSurrounding(
                        "[",
                        "]",
                    ) in
                    setOf(
                        "localhost",
                        "127.0.0.1",
                        "::1",
                    )
                ) {
                    listOf(Proxy.NO_PROXY)
                } else {
                    previous?.select(uri) ?: listOf(Proxy.NO_PROXY)
                }

                override fun connectFailed(
                    uri: URI,
                    address: SocketAddress,
                    failure: IOException,
                ) {
                    previous?.connectFailed(
                        uri,
                        address,
                        failure,
                    )
                }
            }
            ProxySelector.setDefault(selector)
            try {
                base.evaluate()
            } finally {
                ProxySelector.setDefault(previous)
            }
        }
    }
}
