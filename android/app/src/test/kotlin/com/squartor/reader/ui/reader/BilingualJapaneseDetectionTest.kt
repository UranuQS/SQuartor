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

    @Test
    fun `hide mode strips Japanese originals in bilingual chapter including T2S pure kanji line`() {
        val paragraphs = listOf(
            "第81话",
            "ˢ放学后。",
            "放课后。",
            "ˢ我们两人打扫完后，按照约定一起出去玩。",
            "二人で扫除をし终えてから、约束通り游びに出かけていた。",
            "ʸ “不记得了……。”",
            "「覚えてないです…。」",
            "ʸ “床上的事。”虽然可以想象，但还是完全想不起来。",
            "“ベッドでしたこと”予想はつくが、やはり全く思い出せない。",
        )
        val isTitle = booleanArrayOf(true, false, false, false, false, false, false, false, false)
        val hideFlags = NativeLayoutPaintAndCache.computeJapaneseParagraphHideFlags(paragraphs, isTitle)

        assertFalse("Title must never be hidden", hideFlags[0])
        assertFalse("Chinese line 1 kept", hideFlags[1])
        assertTrue("T2S pure-kanji JP line after translator-marked CN line hidden", hideFlags[2])
        assertFalse("Chinese line 2 kept", hideFlags[3])
        assertTrue("JP line 2 hidden", hideFlags[4])
        assertFalse("Chinese line 3 kept", hideFlags[5])
        assertTrue("JP line 3 hidden", hideFlags[6])
        assertFalse("Chinese line 4 kept", hideFlags[7])
        assertTrue("JP line 4 hidden", hideFlags[8])
    }

    @Test
    fun `hide mode never blanks pure Japanese chapters even with pure kanji title`() {
        val paragraphs = listOf(
            "第1話",
            "放課後、教室に残っていた。",
            "窓の外を見ると雨が降っていた。",
        )
        val isTitle = booleanArrayOf(true, false, false)
        val hideFlags = NativeLayoutPaintAndCache.computeJapaneseParagraphHideFlags(paragraphs, isTitle)

        for (i in paragraphs.indices) {
            assertFalse("Pure-Japanese chapter line must never be hidden: ${paragraphs[i]}", hideFlags[i])
        }
    }

    @Test
    fun `hide mode never deletes occasional Japanese quotes inside pure Chinese chapter`() {
        val paragraphs = listOf(
            "第一章 偶遇",
            "他在东京街头漫步，耳边传来一阵轻快的招呼声。",
            "「おはようございます！」",
            "女孩笑着挥了挥手，随即小跑着穿过人行横道。",
            "他回过神来，沿着银杏树荫继续向前走去。",
            "午后的阳光透过枝叶洒在石板路上，格外柔和。",
            "远处的电车缓缓驶过，车窗映出晴朗的天空。",
            "他掏出笔记本，顺手记下了刚才一闪而过的灵感。",
            "街道转角处飘来刚出炉的面包香气，令人精神一振。",
            "推开咖啡馆的木门，风铃发出一声清脆的响动。",
        )
        val isTitle = BooleanArray(paragraphs.size) { it == 0 }
        val hideFlags = NativeLayoutPaintAndCache.computeJapaneseParagraphHideFlags(paragraphs, isTitle)

        for (i in paragraphs.indices) {
            assertFalse("Pure-Chinese chapter quote must not be hidden: ${paragraphs[i]}", hideFlags[i])
        }
    }
}
