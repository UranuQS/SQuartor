package com.squartor.reader.data

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.squartor.reader.ui.reader.AGSL_MANGA_ANIME4K_ENHANCE_SHADER
import com.squartor.reader.ui.reader.AGSL_MANGA_LOUPE_BEVEL_SHADER
import com.squartor.reader.ui.reader.DEFAULT_MANGA_LOUPE_ZOOM
import com.squartor.reader.ui.reader.MangaEnhancePreset
import com.squartor.reader.ui.reader.computeMangaLoupeBlitPlan
import com.squartor.reader.ui.reader.computeMangaLoupeCenter
import com.squartor.reader.ui.reader.resolveMangaUpscaleParams
import com.squartor.reader.ui.reader.supportsMangaRealtimeShader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TraditionalSimplifiedConverterTest {

    @Test
    fun originalMode_returnsExactSameStringReferenceWithoutAllocation() {
        val sample = "銀髮魔女伊蕾娜站在書架前，輕輕翻開了《魔女之旅》第一卷。"
        val result = TraditionalSimplifiedConverter.convert(sample, ChineseScriptConversionMode.Original)
        assertSame(sample, result)
    }

    @Test
    fun storageKeyParsing_handlesKnownMixedCaseAndFallbackValues() {
        assertEquals(
            ChineseScriptConversionMode.Original,
            ChineseScriptConversionMode.fromStorageKey(null),
        )
        assertEquals(
            ChineseScriptConversionMode.Original,
            ChineseScriptConversionMode.fromStorageKey("unknown_mode"),
        )
        assertEquals(
            ChineseScriptConversionMode.ToSimplified,
            ChineseScriptConversionMode.fromStorageKey("to_simplified"),
        )
        assertEquals(
            ChineseScriptConversionMode.ToSimplified,
            ChineseScriptConversionMode.fromStorageKey("ToSimplified"),
        )
        assertEquals(
            ChineseScriptConversionMode.ToTraditional,
            ChineseScriptConversionMode.fromStorageKey("  TO_TRADITIONAL "),
        )
    }

    @Test
    fun emptyAsciiPunctuationAndJapaneseKana_passThroughUntouched() {
        assertSame("", TraditionalSimplifiedConverter.toSimplified(""))
        assertSame("", TraditionalSimplifiedConverter.toTraditional(""))

        val nonChinese = "Chapter 12: Hello, World! 2026-11-25 「…」『』《》—— あいうえお カタカナ 100%"
        assertSame(nonChinese, TraditionalSimplifiedConverter.toSimplified(nonChinese))
        assertSame(nonChinese, TraditionalSimplifiedConverter.toTraditional(nonChinese))
    }

    @Test
    fun dictionaryCoverage_meetsComprehensiveLightNovelRequirements() {
        assertTrue(
            "Expected >= 2200 TC->SC character entries, got ${TraditionalSimplifiedConverter.tcToScCharCount}",
            TraditionalSimplifiedConverter.tcToScCharCount >= 2200,
        )
        assertTrue(
            "Expected >= 2000 SC->TC character entries, got ${TraditionalSimplifiedConverter.scToTcCharCount}",
            TraditionalSimplifiedConverter.scToTcCharCount >= 2000,
        )
        assertTrue(
            "Expected >= 1000 phrase disambiguation entries, got ${TraditionalSimplifiedConverter.totalPhraseCount}",
            TraditionalSimplifiedConverter.totalPhraseCount >= 1000,
        )
    }

    @Test
    fun bidirectionalRoundTrip_onRealisticLightNovelProse() {
        val simplified =
            "银发魔女伊蕾娜发现皇后在背后笑着，头发散发出淡淡香气，房间里干净又轻松。" +
                "走了三公里后，她在书店里买了一只小猫书签，并仔细阅读了第一卷的注释和后记。"
        val traditional =
            "銀髮魔女伊蕾娜發現皇后在背後笑著，頭髮散發出淡淡香氣，房間裡乾淨又輕鬆。" +
                "走了三公里後，她在書店裡買了一隻小貓書籤，並仔細閱讀了第一卷的註釋和後記。"

        val toTc = TraditionalSimplifiedConverter.toTraditional(simplified)
        assertEquals(traditional, toTc)
        assertEquals(simplified.length, toTc.length)

        val roundTripSc = TraditionalSimplifiedConverter.toSimplified(toTc)
        assertEquals(simplified, roundTripSc)
        assertEquals(traditional.length, roundTripSc.length)
    }

    @Test
    fun phraseLevelDisambiguation_scToTcResolvesOneToManyCharactersAccurately() {
        val cases = listOf(
            "皇后在背后笑着说以后再见" to "皇后在背後笑著說以後再見",
            "银发少女发现长发散发出花香" to "銀髮少女發現長髮散發出花香",
            "干净的饼干和干活干得很好，互不干涉" to "乾淨的餅乾和幹活幹得很好，互不干涉",
            "房间里很安静，离这里还有三公里" to "房間裡很安靜，離這裡還有三公里",
            "这只小猫只吃拉面，不吃面包，面对镜头非常轻松" to "這隻小貓只吃拉麵，不吃麵包，面對鏡頭非常輕鬆",
            "松树下很轻松，历史书和日历都放在宿舍的茶几上" to "松樹下很輕鬆，歷史書和日曆都放在宿舍的茶几上",
            "周末去台湾舞台看戏，桌上台灯亮着，窗外台风来了，桌旁还有一台相机" to
                "週末去臺灣舞臺看戲，桌上檯燈亮著，窗外颱風來了，桌旁還有一台相機",
            "恢复力量后解决了复杂问题，并反复确认周围情况" to "恢復力量後解決了複雜問題，並反覆確認周圍情況",
            "老板在木板上写着战斗计划，关系到整个系统的运转，千万别系错鞋带" to
                "老闆在木板上寫著戰鬥計劃，關係到整個系統的運轉，千萬別繫錯鞋帶",
            "心脏病症状和症结需要复查证明，切记别弄脏衣服" to "心臟病症狀和癥結需要複查證明，切記別弄髒衣服",
            "尽管舍不得离开，但还是要尽力做好书签、签名和注释，注意第一卷和卷发" to
                "儘管捨不得離開，但還是要盡力做好書籤、簽名和註釋，注意第一卷和捲髮",
            "冬天戴着手表看表面时间，气喘吁吁地呼吁保护五谷和山谷，不要像僵尸一样僵硬" to
                "冬天戴著手錶看表面時間，氣喘吁吁地呼籲保護五穀和山谷，不要像殭屍一樣僵硬",
            "在屏幕上点击默认字体，用鼠标打开文件夹里的软件和视频，坐地铁或出租车去修分辨率" to
                "在螢幕上點選預設字型，用滑鼠打開資料夾裡的軟體和影片，坐捷運或計程車去修解析度",
            "房间不干净但互不干涉，数据不准确导致任务好困难，一发子弹散发光芒照亮了披头散发的身影" to
                "房間不乾淨但互不干涉，數據不準確導致任務好困難，一發子彈散發光芒照亮了披頭散髮的身影",
        )
        for ((input, expected) in cases) {
            val actual = TraditionalSimplifiedConverter.toTraditional(input)
            assertEquals("SC->TC failed for: $input", expected, actual)
            assertEquals("Offset-preserving length violated for: $input", input.length, actual.length)
        }
    }

    @Test
    fun phraseLevelDisambiguation_tcToScPreservesDistinctionsAndRegionalTerms() {
        val cases = listOf(
            "著名原著非常著急，戴著項鍊去鍛鍊，站在瞭望臺瞭解情況，反覆核對覆蓋範圍，乾坤未定，給人慰藉，絕不找藉口。" to
                "著名原著非常着急，戴着项链去锻炼，站在瞭望台了解情况，反复核对覆盖范围，乾坤未定，给人慰藉，绝不找借口。",
            "她在螢幕上點選了預設字型，用滑鼠打開資料夾裡的軟體與影片，解析度清晰又流暢。" to
                "她在屏幕上点击了默认字体，用鼠标打开文件夹里的软件与视频，分辨率清晰又流畅。",
            "搭捷運轉計程車去買鳳梨、起司與義大利麵，順便買了新硬碟和伺服器配件。" to
                "搭地铁转出租车去买菠萝、芝士与意大利面，顺便买了新硬盘和服务器配件。",
            "這齣戲的臺灣輕小說單行本附有精美插畫、書籤、註釋與後記。" to
                "这出戏的台湾轻小说单行本附有精美插画、书签、注释与后记。",
        )
        for ((input, expected) in cases) {
            val actual = TraditionalSimplifiedConverter.toSimplified(input)
            assertEquals("TC->SC failed for: $input", expected, actual)
            assertEquals("Offset-preserving length violated for: $input", input.length, actual.length)
        }
    }

    @Test
    fun convertWithSpansAndConvertBlock_preservesExactOffsetsAndConvertsFootnotes() {
        val tcText = "銀髮魔女打開了書籤與註釋。"
        val spans = listOf(
            InlineStyleSpan(start = 0, end = 4, kind = InlineStyleKind.BOLD),
            InlineStyleSpan(
                start = 7,
                end = 9,
                kind = InlineStyleKind.FOOTNOTE_REF,
                noteLabel = "註1",
                noteContent = "此處為臺灣輕小說原著註解，請參閱後記。",
            ),
        )
        val block = EpubBlock(kind = "p", text = tcText, inlineSpans = spans)

        val convertedBlock = TraditionalSimplifiedConverter.convertBlock(
            block = block,
            mode = ChineseScriptConversionMode.ToSimplified,
        )

        assertEquals("银发魔女打开了书签与注释。", convertedBlock.text)
        assertEquals(tcText.length, convertedBlock.text.length)
        assertEquals(2, convertedBlock.inlineSpans.size)
        assertEquals(0, convertedBlock.inlineSpans[0].start)
        assertEquals(4, convertedBlock.inlineSpans[0].end)
        assertEquals(7, convertedBlock.inlineSpans[1].start)
        assertEquals(9, convertedBlock.inlineSpans[1].end)
        assertEquals("注1", convertedBlock.inlineSpans[1].noteLabel)
        assertEquals("此处为台湾轻小说原著注解，请参阅后记。", convertedBlock.inlineSpans[1].noteContent)
        assertEquals("书签", convertedBlock.text.substring(convertedBlock.inlineSpans[1].start, convertedBlock.inlineSpans[1].end))

        // Original mode returns the exact same block reference
        assertSame(block, TraditionalSimplifiedConverter.convertBlock(block, ChineseScriptConversionMode.Original))
    }

    @Test
    fun performance_convertsTwentyThousandCharacterChapterFast() {
        val seed = "銀髮魔女伊蕾娜站在高塔之上望向遠方的王國，微風輕輕拂過她的長髮與衣襬，懷裡的書籤、註釋與旅途筆記記錄著無數奇妙的邂逅。"
        val chapter = buildString(20_500) {
            while (length < 20_000) {
                append(seed)
            }
        }
        // Warm lazy table initialization
        val warmSc = TraditionalSimplifiedConverter.toSimplified(seed)
        assertEquals(seed.length, warmSc.length)

        val startNs = System.nanoTime()
        val simplified = TraditionalSimplifiedConverter.toSimplified(chapter)
        val scElapsedMs = (System.nanoTime() - startNs) / 1_000_000.0

        val startRevNs = System.nanoTime()
        val traditional = TraditionalSimplifiedConverter.toTraditional(simplified)
        val tcElapsedMs = (System.nanoTime() - startRevNs) / 1_000_000.0

        assertEquals(chapter.length, simplified.length)
        assertEquals(chapter.length, traditional.length)
        assertTrue(simplified.contains("银发魔女伊蕾娜"))
        assertTrue(traditional.contains("銀髮魔女伊蕾娜"))
        assertTrue(
            "TC->SC 20k chapter took ${scElapsedMs}ms (expected < 150ms even on slow CI)",
            scElapsedMs < 150.0,
        )
        assertTrue(
            "SC->TC 20k chapter took ${tcElapsedMs}ms (expected < 150ms even on slow CI)",
            tcElapsedMs < 150.0,
        )
    }

    @Test
    fun mangaUpscaleShader_gatesBelowApi33PowerSaveAndResolvesClampedUniforms() {
        assertFalse(supportsMangaRealtimeShader(sdkInt = 32, isPowerSave = false, isRobolectric = false))
        assertTrue(supportsMangaRealtimeShader(sdkInt = 33, isPowerSave = false, isRobolectric = false))
        assertFalse(supportsMangaRealtimeShader(sdkInt = 34, isPowerSave = true, isRobolectric = false))
        assertFalse(supportsMangaRealtimeShader(sdkInt = 34, isPowerSave = false, isRobolectric = true))

        val disabled = resolveMangaUpscaleParams(enabled = false, strength = 0.72f, sdkInt = 34)
        assertFalse(disabled.active)
        assertEquals(0f, disabled.strength, 0.0001f)

        val legacyApi = resolveMangaUpscaleParams(enabled = true, strength = 0.72f, sdkInt = 31)
        assertFalse(legacyApi.active)

        val nanStrength = resolveMangaUpscaleParams(enabled = true, strength = Float.NaN, sdkInt = 34)
        assertFalse(nanStrength.active)

        val standard = resolveMangaUpscaleParams(
            enabled = true,
            strength = MangaEnhancePreset.Standard.strength,
            density = 3.0f,
            sdkInt = 34,
        )
        assertTrue(standard.active)
        assertEquals(0.72f, standard.strength, 0.001f)
        assertTrue(standard.edgeThinning in 0.2f..0.55f)
        assertTrue(standard.antiAlias in 0.2f..0.58f)
        assertTrue(standard.stepPx in 0.85f..1.30f)

        val overClamped = resolveMangaUpscaleParams(enabled = true, strength = 2.5f, density = 8f, sdkInt = 35)
        assertTrue(overClamped.active)
        assertEquals(1.0f, overClamped.strength, 0.0001f)
        assertEquals(1.30f, overClamped.stepPx, 0.0001f)

        assertTrue(AGSL_MANGA_ANIME4K_ENHANCE_SHADER.contains("uniform shader uContent;"))
        assertTrue(AGSL_MANGA_ANIME4K_ENHANCE_SHADER.contains("uniform float uStrength;"))
        assertTrue(AGSL_MANGA_ANIME4K_ENHANCE_SHADER.contains("half4 main(float2 fragCoord)"))
    }

    @Test
    fun mangaLoupeCenter_positionsAboveFingerClampsToEdgesAndSidestepsNearTop() {
        val radius = 200f
        val clearance = 120f
        val margin = 40f

        // Mid-screen touch: loupe centers horizontally on finger and clears above finger
        val mid = computeMangaLoupeCenter(
            touch = Offset(540f, 1200f),
            containerWidthPx = 1080f,
            containerHeightPx = 2400f,
            lensRadiusPx = radius,
            fingerClearancePx = clearance,
            edgeMarginPx = margin,
            topSafeInsetPx = 80f,
        )
        assertEquals(540f, mid.x, 0.01f)
        assertEquals(1200f - radius - clearance, mid.y, 0.01f)

        // Left-edge touch: clamped strictly inside screen margin
        val left = computeMangaLoupeCenter(
            touch = Offset(20f, 1200f),
            containerWidthPx = 1080f,
            containerHeightPx = 2400f,
            lensRadiusPx = radius,
            fingerClearancePx = clearance,
            edgeMarginPx = margin,
        )
        assertEquals(margin + radius, left.x, 0.01f)

        // Top-left corner touch: clamps Y to top safe inset and sidesteps right away from thumb
        val topLeft = computeMangaLoupeCenter(
            touch = Offset(120f, 150f),
            containerWidthPx = 1080f,
            containerHeightPx = 2400f,
            lensRadiusPx = radius,
            fingerClearancePx = clearance,
            edgeMarginPx = margin,
            topSafeInsetPx = 80f,
        )
        assertEquals(80f + margin + radius, topLeft.y, 0.01f)
        assertTrue("Expected loupe to sidestep right of thumb, got x=${topLeft.x}", topLeft.x > 120f)
        assertTrue(topLeft.x <= 1080f - margin - radius)
    }

    @Test
    fun mangaLoupeBlitPlan_maintainsExactMagnificationAtCenterAndImageEdges() {
        val imageBounds = Rect(0f, 0f, 1000f, 1500f)
        val lensDiameter = 440f

        // Center touch -> full aperture filled at exact 2.2x zoom
        val centerPlan = computeMangaLoupeBlitPlan(
            bitmapWidth = 1000,
            bitmapHeight = 1500,
            imageBounds = imageBounds,
            touch = Offset(500f, 750f),
            lensDiameterPx = lensDiameter,
            zoomFactor = DEFAULT_MANGA_LOUPE_ZOOM,
        )
        assertNotNull(centerPlan)
        centerPlan!!
        assertEquals(400, centerPlan.srcOffsetX)
        assertEquals(650, centerPlan.srcOffsetY)
        assertEquals(200, centerPlan.srcWidth)
        assertEquals(200, centerPlan.srcHeight)
        assertEquals(0, centerPlan.dstOffsetX)
        assertEquals(0, centerPlan.dstOffsetY)
        assertEquals(440, centerPlan.dstWidth)
        assertEquals(440, centerPlan.dstHeight)

        // Top-left corner touch -> partial destination in bottom-right quadrant, zero stretching (exact 2.2x)
        val cornerPlan = computeMangaLoupeBlitPlan(
            bitmapWidth = 1000,
            bitmapHeight = 1500,
            imageBounds = imageBounds,
            touch = Offset(0f, 0f),
            lensDiameterPx = lensDiameter,
            zoomFactor = DEFAULT_MANGA_LOUPE_ZOOM,
        )
        assertNotNull(cornerPlan)
        cornerPlan!!
        assertEquals(0, cornerPlan.srcOffsetX)
        assertEquals(0, cornerPlan.srcOffsetY)
        assertEquals(100, cornerPlan.srcWidth)
        assertEquals(100, cornerPlan.srcHeight)
        assertEquals(220, cornerPlan.dstOffsetX)
        assertEquals(220, cornerPlan.dstOffsetY)
        assertEquals(220, cornerPlan.dstWidth)
        assertEquals(220, cornerPlan.dstHeight)

        // Invalid dimensions return null safely
        assertNull(
            computeMangaLoupeBlitPlan(
                bitmapWidth = 0,
                bitmapHeight = 1500,
                imageBounds = imageBounds,
                touch = Offset(500f, 750f),
                lensDiameterPx = lensDiameter,
                zoomFactor = DEFAULT_MANGA_LOUPE_ZOOM,
            ),
        )
        assertTrue(AGSL_MANGA_LOUPE_BEVEL_SHADER.contains("uniform shader uContent;"))
        assertTrue(AGSL_MANGA_LOUPE_BEVEL_SHADER.contains("uniform float uRadius;"))
    }
}
