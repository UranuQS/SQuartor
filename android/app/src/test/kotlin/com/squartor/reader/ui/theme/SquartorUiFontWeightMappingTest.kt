package com.squartor.reader.ui.theme

import androidx.compose.ui.text.font.FontWeight
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SquartorUiFontWeightMappingTest {

    @Test
    fun resolveVariableFontWeightCoords_mapsCompressedOpticalNamedInstancesExactly() {
        val meta = OpenTypeFontMeta(
            hasVariableWeightAxis = true,
            wghtMin = 150f,
            wghtDefault = 330f,
            wghtMax = 700f,
            namedWeightInstances = mapOf(
                FontWeight.Thin to 150f,
                FontWeight.ExtraLight to 200f,
                FontWeight.Light to 250f,
                FontWeight.Normal to 330f,
                FontWeight.Medium to 380f,
                FontWeight.SemiBold to 520f,
                FontWeight.Bold to 630f,
                FontWeight.Black to 700f,
            ),
        )
        val coords = resolveVariableFontWeightCoords(meta)
        assertEquals(150f, coords.getValue(FontWeight.Thin), 0.01f)
        assertEquals(200f, coords.getValue(FontWeight.ExtraLight), 0.01f)
        assertEquals(250f, coords.getValue(FontWeight.Light), 0.01f)
        assertEquals(330f, coords.getValue(FontWeight.Normal), 0.01f)
        assertEquals(380f, coords.getValue(FontWeight.Medium), 0.01f)
        assertEquals(520f, coords.getValue(FontWeight.SemiBold), 0.01f)
        assertEquals(630f, coords.getValue(FontWeight.Bold), 0.01f)
        assertEquals(665f, coords.getValue(FontWeight.ExtraBold), 0.01f)
        assertEquals(700f, coords.getValue(FontWeight.Black), 0.01f)
    }

    @Test
    fun resolveVariableFontWeightCoords_keepsStandard100To900Identity() {
        val meta = OpenTypeFontMeta(
            hasVariableWeightAxis = true,
            wghtMin = 100f,
            wghtDefault = 400f,
            wghtMax = 900f,
        )
        val coords = resolveVariableFontWeightCoords(meta)
        assertEquals(100f, coords.getValue(FontWeight.Thin), 0.01f)
        assertEquals(300f, coords.getValue(FontWeight.Light), 0.01f)
        assertEquals(400f, coords.getValue(FontWeight.Normal), 0.01f)
        assertEquals(500f, coords.getValue(FontWeight.Medium), 0.01f)
        assertEquals(600f, coords.getValue(FontWeight.SemiBold), 0.01f)
        assertEquals(700f, coords.getValue(FontWeight.Bold), 0.01f)
        assertEquals(800f, coords.getValue(FontWeight.ExtraBold), 0.01f)
        assertEquals(900f, coords.getValue(FontWeight.Black), 0.01f)
    }

    @Test
    fun readOpenTypeFontMeta_calibratesCompressedTenWeightOpticalScaleSmoothly() {
        val syntheticSfnt = buildSyntheticVariableSfnt(
            wghtMin = 150f,
            wghtDefault = 330f,
            wghtMax = 700f,
            instances = listOf(
                "Thin" to 150f,
                "ExtraLight" to 200f,
                "Light" to 250f,
                "Normal" to 305f,
                "Regular" to 330f,
                "Medium" to 380f,
                "Demibold" to 450f,
                "Semibold" to 520f,
                "Bold" to 630f,
                "Heavy" to 700f,
            ),
        )
        val tmp = File.createTempFile("synthetic_vf_", ".ttf")
        try {
            tmp.writeBytes(syntheticSfnt)
            val meta = readOpenTypeFontMeta(tmp)
            assertTrue(meta.hasVariableWeightAxis)
            assertEquals(150f, meta.wghtMin ?: -1f, 0.01f)
            assertEquals(330f, meta.wghtDefault ?: -1f, 0.01f)
            assertEquals(700f, meta.wghtMax ?: -1f, 0.01f)
            val coords = resolveVariableFontWeightCoords(meta)
            assertEquals(150f, coords.getValue(FontWeight.Thin), 0.01f)
            assertEquals(200f, coords.getValue(FontWeight.ExtraLight), 0.01f)
            assertEquals(305f, coords.getValue(FontWeight.Light), 0.01f)
            assertEquals(380f, coords.getValue(FontWeight.Normal), 0.01f)
            assertEquals(450f, coords.getValue(FontWeight.Medium), 0.01f)
            assertEquals(506f, coords.getValue(FontWeight.SemiBold), 0.01f)
            assertEquals(560f, coords.getValue(FontWeight.Bold), 0.01f)
            assertEquals(630f, coords.getValue(FontWeight.ExtraBold), 0.01f)
            assertEquals(700f, coords.getValue(FontWeight.Black), 0.01f)
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun readOpenTypeFontMeta_keepsStandard900VariableFontNamedInstancesOneToOne() {
        val syntheticSfnt = buildSyntheticVariableSfnt(
            wghtMin = 100f,
            wghtDefault = 400f,
            wghtMax = 900f,
            instances = listOf(
                "Thin" to 100f,
                "ExtraLight" to 200f,
                "Light" to 300f,
                "Regular" to 400f,
                "Medium" to 500f,
                "SemiBold" to 600f,
                "Bold" to 700f,
                "ExtraBold" to 800f,
                "Black" to 900f,
            ),
        )
        val tmp = File.createTempFile("synthetic_std_vf_", ".ttf")
        try {
            tmp.writeBytes(syntheticSfnt)
            val coords = resolveVariableFontWeightCoords(readOpenTypeFontMeta(tmp))
            assertEquals(400f, coords.getValue(FontWeight.Normal), 0.01f)
            assertEquals(500f, coords.getValue(FontWeight.Medium), 0.01f)
            assertEquals(600f, coords.getValue(FontWeight.SemiBold), 0.01f)
            assertEquals(700f, coords.getValue(FontWeight.Bold), 0.01f)
            assertEquals(800f, coords.getValue(FontWeight.ExtraBold), 0.01f)
            assertEquals(900f, coords.getValue(FontWeight.Black), 0.01f)
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun staticFileWeightPriority_prefersRegularAndSemiboldOverNormalAndDemibold() {
        assertTrue(staticFileWeightPriority("Font-Regular.ttf") > staticFileWeightPriority("Font-Normal.ttf"))
        assertTrue(staticFileWeightPriority("Font-Semibold.ttf") > staticFileWeightPriority("Font-Demibold.ttf"))
    }

    private fun buildSyntheticVariableSfnt(
        wghtMin: Float,
        wghtDefault: Float,
        wghtMax: Float,
        instances: List<Pair<String, Float>>,
    ): ByteArray {
        val nameRecords = instances.mapIndexed { idx, (label, _) -> (256 + idx) to label }
        val nameStringsOut = ByteArrayOutputStream()
        val stringEntries = nameRecords.map { (id, label) ->
            val off = nameStringsOut.size()
            val bytes = label.toByteArray(Charsets.UTF_16BE)
            nameStringsOut.write(bytes)
            Triple(id, off, bytes.size)
        }
        val nameTable = ByteArrayOutputStream().apply {
            val d = DataOutputStream(this)
            d.writeShort(0) // format
            d.writeShort(stringEntries.size)
            d.writeShort(6 + stringEntries.size * 12)
            for ((id, off, len) in stringEntries) {
                d.writeShort(3) // Windows
                d.writeShort(1) // Unicode BMP
                d.writeShort(0x0409) // en-US
                d.writeShort(id)
                d.writeShort(len)
                d.writeShort(off)
            }
            d.write(nameStringsOut.toByteArray())
        }.toByteArray()

        val fvarTable = ByteArrayOutputStream().apply {
            val d = DataOutputStream(this)
            d.writeShort(1) // majorVersion
            d.writeShort(0) // minorVersion
            d.writeShort(16) // axesArrayOffset
            d.writeShort(2) // reserved
            d.writeShort(1) // axisCount
            d.writeShort(20) // axisSize
            d.writeShort(instances.size) // instanceCount
            d.writeShort(8) // instanceSize (4 + 1*4)
            d.writeBytes("wght")
            d.writeInt((wghtMin * 65536f).toInt())
            d.writeInt((wghtDefault * 65536f).toInt())
            d.writeInt((wghtMax * 65536f).toInt())
            d.writeShort(0) // flags
            d.writeShort(256) // axisNameID
            instances.forEachIndexed { idx, (_, coord) ->
                d.writeShort(256 + idx)
                d.writeShort(0)
                d.writeInt((coord * 65536f).toInt())
            }
        }.toByteArray()

        val tables = listOf("fvar" to fvarTable, "name" to nameTable)
        val headerSize = 12 + tables.size * 16
        val out = ByteArrayOutputStream()
        val d = DataOutputStream(out)
        d.writeInt(0x00010000) // TrueType sfnt
        d.writeShort(tables.size)
        d.writeShort(0)
        d.writeShort(0)
        d.writeShort(0)
        var offset = headerSize
        for ((tag, bytes) in tables) {
            d.writeBytes(tag)
            d.writeInt(0) // checksum
            d.writeInt(offset)
            d.writeInt(bytes.size)
            offset += bytes.size
        }
        for ((_, bytes) in tables) {
            d.write(bytes)
        }
        return out.toByteArray()
    }
}
