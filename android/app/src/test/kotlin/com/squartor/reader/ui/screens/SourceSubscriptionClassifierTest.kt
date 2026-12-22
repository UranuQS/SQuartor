package com.squartor.reader.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class SourceSubscriptionClassifierTest {

    @Test
    fun classifySourceSubscriptionPayload_detectsLegadoNovelJsonArrayAndObject() {
        val arrayPayload = """[{"bookSourceName":"Sample Novel","bookSourceUrl":"https://novel.example.test"}]"""
        val objPayload = """{"bookSourceName":"Single Novel","bookSourceUrl":"https://novel.example.test","ruleSearch":{}}"""
        assertEquals(SourceSubscriptionKind.LegadoNovelJson, classifySourceSubscriptionPayload(arrayPayload))
        assertEquals(SourceSubscriptionKind.LegadoNovelJson, classifySourceSubscriptionPayload("\uFEFF  $objPayload"))
    }

    @Test
    fun classifySourceSubscriptionPayload_detectsVeneraComicRepoIndexArrayAndWrappedObject() {
        val indexArr = """[{"name":"Sample Comic","fileName":"sample.js","version":"1.2.0"}]"""
        val wrappedObj = """{"sources":[{"name":"Sample Comic","url":"https://cdn.example.test/sample.js","version":"1.0.0"}]}"""
        assertEquals(
            SourceSubscriptionKind.VeneraComicRepoIndex,
            classifySourceSubscriptionPayload(indexArr, "https://cdn.example.test/index.json"),
        )
        assertEquals(
            SourceSubscriptionKind.VeneraComicRepoIndex,
            classifySourceSubscriptionPayload(wrappedObj, "https://cdn.example.test/repo"),
        )
    }

    @Test
    fun classifySourceSubscriptionPayload_detectsVeneraComicScriptByUrlOrContent() {
        val jsScript = """
            class DemoComic extends ComicSource {
                name = "Demo"
                key = "demo"
            }
        """.trimIndent()
        assertEquals(
            SourceSubscriptionKind.VeneraComicScript,
            classifySourceSubscriptionPayload(jsScript, "https://cdn.example.test/raw/script"),
        )
        assertEquals(
            SourceSubscriptionKind.VeneraComicScript,
            classifySourceSubscriptionPayload("console.log('ok')", "https://cdn.example.test/demo.js?v=2"),
        )
    }

    @Test
    fun classifySourceSubscriptionPayload_returnsUnknownForHtmlErrorOrEmpty() {
        assertEquals(
            SourceSubscriptionKind.Unknown,
            classifySourceSubscriptionPayload("<!DOCTYPE html><html><body>404</body></html>", "https://cdn.example.test/missing.json"),
        )
        assertEquals(SourceSubscriptionKind.Unknown, classifySourceSubscriptionPayload("   "))
    }

    @Test
    fun formatSourceRepoDisplay_extractsDistinctPathAndHost() {
        val (title, host) = formatSourceRepoDisplay("https://cdn.example.test/gh/user/repo@main/novel/source_a.json")
        assertEquals("novel / source_a.json", title)
        assertEquals("cdn.example.test", host)
    }
}
