package com.squartor.reader.ui.reader

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BilingualJapaneseDetectionTest {

    @Test
    fun `detects short kana and kanji-heavy Japanese lines in bilingual contents`() {
        val paragraphs = listOf(
            "contents",
            "第8话 左手的去向",
            "第8話 左手の行方",
            "第9话 打破门禁",
            "第9話 門限破り",
            "第10话 窗帘之中",
            "第10話 カーテンのなか",
            "第11话 想踹的背影",
            "第11話 蹴りたい背中",
            "第12话 应用篇",
            "第12話 応用編",
            "第13话 百分之百的女友",
            "第13話 一〇〇パーセン",
        )
        val flags = NativeLayoutPaintAndCache.computeJapaneseParagraphDimFlags(paragraphs)

        assertFalse("contents", flags[0])
        assertFalse("第8话 左手的去向", flags[1])
        assertTrue("第8話 左手の行方", flags[2])
        assertFalse("第9话 打破门禁", flags[3])
        assertTrue("第9話 門限破り", flags[4])
        assertFalse("第10话 窗帘之中", flags[5])
        assertTrue("第10話 カーテンのなか", flags[6])
        assertFalse("第11话 想踹的背影", flags[7])
        assertTrue("第11話 蹴りたい背中", flags[8])
        assertFalse("第12话 应用篇", flags[9])
        assertTrue("第12話 応用編", flags[10])
        assertFalse("第13话 百分之百的女友", flags[11])
        assertTrue("第13話 一〇〇パーセン", flags[12])
    }

    @Test
    fun `detects short Japanese utterances and pure kanji bilingual pairs in prose`() {
        val paragraphs = listOf(
            "「咦，学长也有吗？」",
            "「え、先輩も？」",
            "得知学长喜欢同一部漫画，早坂同学明显地表现得很开心。",
            "同じマンガを好きと知り、早坂さんはわかりやすくはしゃぐ。",
            "「我因为很好奇后续，一个晚上就看完了。」",
            "「私ね、先が気になるから、ひと晩で読んじゃったんだ」",
            "「一个晚上真厉害呢。」",
            "「ひと晩はすごいな」",
            "「……学长？」",
            "「……先輩？」",
        )
        val flags = NativeLayoutPaintAndCache.computeJapaneseParagraphDimFlags(paragraphs)

        assertFalse(flags[0])
        assertTrue("「え、先輩も？」", flags[1])
        assertFalse(flags[2])
        assertTrue(flags[3])
        assertFalse(flags[4])
        assertTrue(flags[5])
        assertFalse(flags[6])
        assertTrue(flags[7])
        assertFalse(flags[8])
        assertTrue("「……先輩？」", flags[9])
    }

    @Test
    fun `does not falsely dim pure Simplified Chinese paragraphs`() {
        val paragraphs = listOf(
            "第一章 山边小村",
            "韩立睁开眼睛，看着窗外透进来的晨光，心中有些忐忑。",
            "「你在想什么呢？」",
            "他在街角看见一家写着「の」字招牌的小店，觉得颇为新奇。",
            "第二章 拜师学艺",
            "这里的人们大多过着日出而作、日落而息的平静生活。",
        )
        val flags = NativeLayoutPaintAndCache.computeJapaneseParagraphDimFlags(paragraphs)

        for (i in paragraphs.indices) {
            assertFalse("Unexpectedly dimmed Chinese line: ${paragraphs[i]}", flags[i])
        }
    }
}
