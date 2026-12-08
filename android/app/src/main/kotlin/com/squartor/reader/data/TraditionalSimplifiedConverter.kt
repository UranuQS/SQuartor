package com.squartor.reader.data

/**
 * Chinese script conversion mode for offline EPUB / TXT reading.
 *
 * All built-in conversions are strictly 1:1 length-preserving so saved bookmarks,
 * underline highlights, annotations, search hit offsets, and [InlineStyleSpan]
 * intervals stay exact when switching scripts mid-book.
 */
enum class ChineseScriptConversionMode(
    val displayName: String,
    val storageKey: String,
) {
    Original(displayName = "原文", storageKey = "original"),
    ToSimplified(displayName = "简体", storageKey = "simplified"),
    ToTraditional(displayName = "繁体", storageKey = "traditional"),
    ;

    companion object {
        fun fromStorageKey(key: String?): ChineseScriptConversionMode {
            val normalized = key?.trim()?.lowercase() ?: return Original
            return when (normalized) {
                "simplified", "to_simplified", "tosimplified", "sc", "zh-cn" -> ToSimplified
                "traditional", "to_traditional", "totraditional", "tc", "zh-tw", "zh-hk" -> ToTraditional
                "original", "none", "" -> Original
                else -> entries.firstOrNull {
                    it.storageKey == normalized || it.name.lowercase() == normalized
                } ?: Original
            }
        }
    }
}

/**
 * Zero-dependency, millisecond-fast offline Chinese Traditional <-> Simplified
 * script converter tailored for EPUB/TXT light novels and literary prose.
 *
 * Architecture:
 * - Flat BMP CJK lookup arrays (`U+4E00..U+9FFF`, 42 KB per direction) for O(1)
 *   single-character conversion with zero boxing or hash lookups.
 * - Compact longest-match phrase trie with an O(1) first-character [ShortArray]
 *   index so context-sensitive 1-to-many disambiguations (`皇后/背後`, `頭髮/發現`,
 *   `乾淨/幹活/干涉`, `裡面/公里`, `拉麵/面對`, `一隻/只是`, `臺灣/舞臺/一台`,
 *   `輕鬆/松樹`, `歷史/日曆`, `恢復/複雜`, `關係/系統/繫鞋帶`, `心臟/骯髒`,
 *   `書籤/簽名`, `註釋/注意`, `週末/周圍`, `捨得/宿舍`, etc.) and TW<->CN light-novel
 *   & UI vocabulary (`軟體<->软件`, `螢幕<->屏幕`, `滑鼠<->鼠标`, `計程車<->出租车`,
 *   `解析度<->分辨率`, `預設<->默认`, `字型<->字体`) resolve accurately before single-char
 *   fallback.
 * - Copy-on-write output buffer: strings containing no convertible characters
 *   (ASCII, numbers, punctuation, Japanese kana, or already-target script) return
 *   the original [String] reference with zero heap allocation.
 */
object TraditionalSimplifiedConverter {

    private const val CJK_START = 0x4E00
    private const val CJK_END = 0x9FFF
    private const val CJK_TABLE_SIZE = CJK_END - CJK_START + 1

    private val EMPTY_CHAR_ARRAY = CharArray(0)
    private val EMPTY_NODE_ARRAY = emptyArray<CompactTrieNode>()

    private class MutableTrieNode {
        var value: String? = null
        var children: LinkedHashMap<Char, MutableTrieNode>? = null
    }

    private class CompactTrieNode(
        val value: String?,
        val keys: CharArray,
        val children: Array<CompactTrieNode>,
    ) {
        fun findChild(c: Char): CompactTrieNode? {
            val ks = keys
            val n = ks.size
            for (i in 0 until n) {
                if (ks[i] == c) return children[i]
            }
            return null
        }
    }

    private class PhraseTrie(
        val rootIndex: ShortArray,
        val rootNodes: Array<CompactTrieNode>,
        val entryCount: Int,
    ) {
        fun matchLongest(text: String, startIndex: Int, firstCharTableIdx: Int): String? {
            val rIdx = rootIndex[firstCharTableIdx].toInt()
            if (rIdx < 0) return null
            var node: CompactTrieNode? = rootNodes[rIdx]
            var best: String? = null
            var cursor = startIndex + 1
            val len = text.length
            while (cursor < len && node != null) {
                val next = node.findChild(text[cursor]) ?: break
                val v = next.value
                if (v != null) {
                    best = v
                }
                node = next
                cursor++
            }
            return best
        }
    }

    private class ConversionTables(
        val tcToScChars: CharArray,
        val scToTcChars: CharArray,
        val tcToScCharCount: Int,
        val scToTcCharCount: Int,
        val tcToScPhrases: PhraseTrie,
        val scToTcPhrases: PhraseTrie,
    )

    private val tables: ConversionTables by lazy(LazyThreadSafetyMode.PUBLICATION) {
        buildTables()
    }

    // Lightweight thread-safe LRU cache for short UI strings (titles, authors, tags, buttons,
    // labels <= 160 chars) so 90+ Compose displayAppZh() calls hit O(1) on recomposition
    // without re-scanning the CJK phrase trie or holding long book chapters in memory.
    private const val SHORT_UI_LRU_MAX_LEN = 160
    private const val SHORT_UI_LRU_CAPACITY = 512
    private val toSimplifiedLruLock = Any()
    private val toSimplifiedLru = object : LinkedHashMap<String, String>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
            size > SHORT_UI_LRU_CAPACITY
    }

    /** Number of single-character Traditional -> Simplified mappings loaded. */
    val tcToScCharCount: Int get() = tables.tcToScCharCount

    /** Number of single-character Simplified -> Traditional mappings loaded. */
    val scToTcCharCount: Int get() = tables.scToTcCharCount

    /** Number of Traditional -> Simplified phrase rules loaded. */
    val tcToScPhraseCount: Int get() = tables.tcToScPhrases.entryCount

    /** Number of Simplified -> Traditional phrase rules loaded. */
    val scToTcPhraseCount: Int get() = tables.scToTcPhrases.entryCount

    /** Total phrase rules across both directions. */
    val totalPhraseCount: Int get() = tcToScPhraseCount + scToTcPhraseCount

    /**
     * Converts [text] according to [mode].
     *
     * Returns [text] directly without allocation when [mode] is
     * [ChineseScriptConversionMode.Original], when [text] is empty, or when no
     * character requires conversion.
     */
    fun convert(text: String, mode: ChineseScriptConversionMode): String = when (mode) {
        ChineseScriptConversionMode.Original -> text
        ChineseScriptConversionMode.ToSimplified -> toSimplified(text)
        ChineseScriptConversionMode.ToTraditional -> toTraditional(text)
    }

    /** Converts Traditional Chinese [text] to Simplified Chinese. */
    fun toSimplified(text: String): String {
        if (text.isEmpty()) return text
        if (text.length <= SHORT_UI_LRU_MAX_LEN) {
            synchronized(toSimplifiedLruLock) {
                toSimplifiedLru[text]?.let { return it }
            }
            val t = tables
            val converted = convertInternal(text, t.tcToScChars, t.tcToScPhrases)
            synchronized(toSimplifiedLruLock) {
                toSimplifiedLru[text] = converted
            }
            return converted
        }
        val t = tables
        return convertInternal(text, t.tcToScChars, t.tcToScPhrases)
    }

    /** Converts Simplified Chinese [text] to Traditional Chinese (TW/HK literary standard). */
    fun toTraditional(text: String): String {
        if (text.isEmpty()) return text
        val t = tables
        return convertInternal(text, t.scToTcChars, t.scToTcPhrases)
    }

    /**
     * Converts [text] and any Chinese footnote text carried by [spans] while preserving
     * exact `[start, end)` character offsets.
     */
    fun convertWithSpans(
        text: String,
        spans: List<InlineStyleSpan>,
        mode: ChineseScriptConversionMode,
    ): Pair<String, List<InlineStyleSpan>> {
        if (mode == ChineseScriptConversionMode.Original || text.isEmpty()) {
            return text to spans
        }
        val convertedText = convert(text, mode)
        if (spans.isEmpty()) {
            return convertedText to spans
        }
        var anySpanChanged = false
        val updatedSpans = ArrayList<InlineStyleSpan>(spans.size)
        for (span in spans) {
            val newNoteLabel = span.noteLabel?.let { convert(it, mode) }
            val newNoteContent = span.noteContent?.let { convert(it, mode) }
            if (newNoteLabel !== span.noteLabel || newNoteContent !== span.noteContent) {
                anySpanChanged = true
                updatedSpans.add(
                    span.copy(
                        noteLabel = newNoteLabel,
                        noteContent = newNoteContent,
                    ),
                )
            } else {
                updatedSpans.add(span)
            }
        }
        return convertedText to if (anySpanChanged) updatedSpans else spans
    }

    /**
     * Convenience helper for converting a parsed [EpubBlock] (text + footnote spans)
     * with zero allocation when no characters change.
     */
    fun convertBlock(
        block: EpubBlock,
        mode: ChineseScriptConversionMode,
    ): EpubBlock {
        if (mode == ChineseScriptConversionMode.Original || block.text.isEmpty()) {
            return block
        }
        val (convertedText, convertedSpans) = convertWithSpans(block.text, block.inlineSpans, mode)
        if (convertedText === block.text && convertedSpans === block.inlineSpans) {
            return block
        }
        return block.copy(
            text = convertedText,
            inlineSpans = convertedSpans,
        )
    }

    private fun convertInternal(
        text: String,
        charTable: CharArray,
        phraseTrie: PhraseTrie,
    ): String {
        val len = text.length
        if (len == 0) return text

        var out: CharArray? = null
        var i = 0
        while (i < len) {
            val c = text[i]
            val tableIdx = c.code - CJK_START
            if (tableIdx in 0 until CJK_TABLE_SIZE) {
                val phrase = phraseTrie.matchLongest(text, i, tableIdx)
                if (phrase != null) {
                    val pLen = phrase.length
                    if (out == null) {
                        var differs = false
                        for (k in 0 until pLen) {
                            if (text[i + k] != phrase[k]) {
                                differs = true
                                break
                            }
                        }
                        if (differs) {
                            out = text.toCharArray()
                            for (k in 0 until pLen) {
                                out[i + k] = phrase[k]
                            }
                        }
                    } else {
                        for (k in 0 until pLen) {
                            out[i + k] = phrase[k]
                        }
                    }
                    i += pLen
                    continue
                }
                val mapped = charTable[tableIdx]
                if (mapped != '\u0000' && mapped != c) {
                    if (out == null) {
                        out = text.toCharArray()
                    }
                    out[i] = mapped
                }
            }
            i++
        }
        return if (out == null) text else String(out)
    }

    private fun buildTables(): ConversionTables {
        val tcToSc = CharArray(CJK_TABLE_SIZE)
        val scToTc = CharArray(CJK_TABLE_SIZE)
        var tcCount = 0
        var scCount = 0

        require(PRIMARY_TC_CHUNKS.size == PRIMARY_SC_CHUNKS.size) {
            "PRIMARY_TC_CHUNKS and PRIMARY_SC_CHUNKS chunk count mismatch"
        }
        for (chunkIdx in PRIMARY_TC_CHUNKS.indices) {
            val tcChunk = PRIMARY_TC_CHUNKS[chunkIdx]
            val scChunk = PRIMARY_SC_CHUNKS[chunkIdx]
            require(tcChunk.length == scChunk.length) {
                "PRIMARY chunk $chunkIdx length mismatch: ${tcChunk.length} vs ${scChunk.length}"
            }
            for (i in tcChunk.indices) {
                val tc = tcChunk[i]
                val sc = scChunk[i]
                val tIdx = tc.code - CJK_START
                val sIdx = sc.code - CJK_START
                if (tIdx in 0 until CJK_TABLE_SIZE && tcToSc[tIdx] == '\u0000') {
                    tcToSc[tIdx] = sc
                    tcCount++
                }
                if (sIdx in 0 until CJK_TABLE_SIZE && scToTc[sIdx] == '\u0000') {
                    scToTc[sIdx] = tc
                    scCount++
                }
            }
        }

        require(EXTRA_TC_CHUNKS.size == EXTRA_SC_CHUNKS.size) {
            "EXTRA_TC_CHUNKS and EXTRA_SC_CHUNKS chunk count mismatch"
        }
        for (chunkIdx in EXTRA_TC_CHUNKS.indices) {
            val tcChunk = EXTRA_TC_CHUNKS[chunkIdx]
            val scChunk = EXTRA_SC_CHUNKS[chunkIdx]
            require(tcChunk.length == scChunk.length) {
                "EXTRA chunk $chunkIdx length mismatch: ${tcChunk.length} vs ${scChunk.length}"
            }
            for (i in tcChunk.indices) {
                val tc = tcChunk[i]
                val sc = scChunk[i]
                val tIdx = tc.code - CJK_START
                if (tIdx in 0 until CJK_TABLE_SIZE && tcToSc[tIdx] == '\u0000') {
                    tcToSc[tIdx] = sc
                    tcCount++
                }
            }
        }

        require(DEFAULT_SC_KEYS.length == DEFAULT_TC_VALUES.length) {
            "DEFAULT_SC_KEYS and DEFAULT_TC_VALUES length mismatch"
        }
        for (i in DEFAULT_SC_KEYS.indices) {
            val sc = DEFAULT_SC_KEYS[i]
            val tc = DEFAULT_TC_VALUES[i]
            val sIdx = sc.code - CJK_START
            if (sIdx in 0 until CJK_TABLE_SIZE && scToTc[sIdx] == '\u0000') {
                scToTc[sIdx] = tc
                scCount++
            }
        }

        return ConversionTables(
            tcToScChars = tcToSc,
            scToTcChars = scToTc,
            tcToScCharCount = tcCount,
            scToTcCharCount = scCount,
            tcToScPhrases = buildPhraseTrie(TC_TO_SC_PHRASE_CHUNKS),
            scToTcPhrases = buildPhraseTrie(SC_TO_TC_PHRASE_CHUNKS),
        )
    }

    private fun buildPhraseTrie(chunks: Array<String>): PhraseTrie {
        val rootMap = LinkedHashMap<Char, MutableTrieNode>()
        var entryCount = 0

        for (chunk in chunks) {
            var pos = 0
            val len = chunk.length
            while (pos < len) {
                var sep = chunk.indexOf('|', pos)
                if (sep < 0) sep = len
                if (sep > pos) {
                    val eq = chunk.indexOf('=', pos)
                    if (eq in (pos + 1) until sep) {
                        val key = chunk.substring(pos, eq)
                        val value = chunk.substring(eq + 1, sep)
                        require(key.length >= 2 && key.length == value.length) {
                            "Phrase entry must be >=2 chars and same length: $key=$value"
                        }
                        val firstChar = key[0]
                        val firstIdx = firstChar.code - CJK_START
                        require(firstIdx in 0 until CJK_TABLE_SIZE) {
                            "Phrase lead char outside CJK BMP range: $key"
                        }
                        var node = rootMap.getOrPut(firstChar) { MutableTrieNode() }
                        for (k in 1 until key.length) {
                            val ch = key[k]
                            val children = node.children
                                ?: LinkedHashMap<Char, MutableTrieNode>().also { node.children = it }
                            node = children.getOrPut(ch) { MutableTrieNode() }
                        }
                        node.value = value
                        entryCount++
                    }
                }
                pos = sep + 1
            }
        }

        val rootIndex = ShortArray(CJK_TABLE_SIZE) { -1 }
        val rootList = ArrayList<CompactTrieNode>(rootMap.size)
        for ((ch, mutableNode) in rootMap) {
            rootIndex[ch.code - CJK_START] = rootList.size.toShort()
            rootList.add(freezeNode(mutableNode))
        }
        return PhraseTrie(
            rootIndex = rootIndex,
            rootNodes = rootList.toTypedArray(),
            entryCount = entryCount,
        )
    }

    private fun freezeNode(node: MutableTrieNode): CompactTrieNode {
        val map = node.children
        if (map == null || map.isEmpty()) {
            return CompactTrieNode(node.value, EMPTY_CHAR_ARRAY, EMPTY_NODE_ARRAY)
        }
        val entries = map.entries.toList()
        val keys = CharArray(entries.size) { entries[it].key }
        val children = Array(entries.size) { freezeNode(entries[it].value) }
        return CompactTrieNode(node.value, keys, children)
    }

    // Strictly bijective 1:1 Traditional <-> Simplified character pairs (2199 pairs).
    private val PRIMARY_TC_CHUNKS: Array<String> = arrayOf(
        "萬與專業叢東絲丟兩嚴喪個豐臨為麗舉義烏樂喬習鄉書買亂爭虧亞產畝親褻億僅從侖倉儀們價眾優會傴傘偉傳傷倀倫傖偽佇體傭僉俠侶僥偵側僑儕儔儼倆儷儉債傾儐",
        "償儲兒兌兗黨蘭關興茲養獸內岡冊寫軍農馮決況凍淨淒涼減湊凜鳳憑凱擊鑿芻劉則剛創刪別剄剎劊劌劍劑剝劇勸辦務勱動勵勁勞勢勳勻匭匱區醫華協單賣盧鹵臥衛卻",
        "廠廳厲壓厭厙廁廂厴廈廚廄廝縣參靉雙變敘疊號嘆嘰嚇呂嗎噥噦噸聽啟吳嚳嘔嚦唄員咼嗆嗚詠嚨嚀噝嚕嚶囁囂囈囉囑國圖團圓圇圍園聖埡執堅堊堖堝堯報場塊塋塏塒",
        "塗塚塢塤塵塹墊墜墮墳牆墾壋壘壙壚壞壟壢壩壯壺壼壽夠夢夾奐奧奩奪獎奮妝婦媽娛婁婭嬈嬌孌嬰嬸嬡嬪嬙嬤孫學孿寧寶實寵審憲寬賓寢對尋導將爾尷屍層屨屬屢嶼",
        "歲豈嶁崗峴嵐島嶺嶽崠崳嶔嶠嶧嶮嶴嶸巋巒巔巰幣帥師帳簾幟帶幀幫幬幘幗冪廣莊慶廬廡庫應廟龐廢廩廱開異棄張彌弳彎彈強歸當錄彠彥徹徑徠憶懺憂愾懷態慫憮慪",
        "愴愷愨慍慘懲憊憒憐憚憤憫懇懌懍懣懶懼懾戀戇戲戰戧戶撲擴捫掃揚擾撫拋摶摳掄搶護擔擬攏揀擁攔擰撥擇掛摯攣撾撻挾撓擋撟掙擠揮撏撈損撿換搗擄擲撣摻擱攪攬",
        "攜攝攄擺搖擯攤攖撐攆擷擼攛攢敗敵數斂斃斕斬斷無舊時曠暘曇暫曉曖曬朧術機殺雜權條來楊榪傑極構樅樞棗櫪槍楓梟櫃檸檉梔柵標棧櫛櫳棟櫨櫟欄樹棲樣欒檔橋樺",
        "檜槳樁檢欞橢橫檣櫻櫓櫞檮檳檻櫚櫝櫧櫫櫬櫱櫸欖欽歐歡歿殘殞殤殫殮殯殲殼毀毆畢氈毿氂氣氫氬氳漢湯洶溝沒灃漚瀝淪滄溈滬濘淚潿瀧瀘濼瀉潑澤涇潔灑窪浹淺漿",
        "澆湞溮濁測澮濟瀏渾滸濃潯濔濤澇淶漣濰渦溳渙滌潤澗漲澀澱淵漸漁滲溫灣濕潰濺漵漊滿濾濫灤濱灘澦瀕瀟瀠瀦瀨瀾瀲灄灩災烴煉煩煬煒熅煙煢煥熗熒熾燁燈燉燒燙",
        "燜營燦燭燴燼燾爍爐爛爺牘牽犖犢犧狀狹狽猙猶猻獁獄獅獨獪獫獰獲獵獷獺獻獼玀瑪瑋環現瑲璽琺琿瑣瑤瑩璣璦璫璵瓊瓏瓔瓚甕甌畫疇痙啞瘺瘍瘋瘓瘞瘡瘧療癆癇癉",
        "癘癟癡癢癤癧癩癬癭癮癰癱癲皚皸皺盜盞監盤眥睜瞇瞞瞶瞼矓矚矯礦碼磚硨硯碭碩碸確磣磧磽礎礙礪礫礬礱禮禰禱禍祿禪秈稅稈稜稱種積穎穡穢穩穭窮窯窶窺竄竅竇",
        "竈竊競筆筍築篤篩篳簀簍簞簡簣簫簹籃籌籐籔籙籜籟籠籩籪籬籮糴類糶糲粵糞糧糾紀紂約紅紆紇紈紉紋納紐純紕紗紘紙級紛紜紡緊細紱紲紳紹紺紼紿絀終組絆絎結絕",
        "絛絞絡絢給絨絰統絳絹綁綃綆綈綏經綜綞綠綢綣綬維綯綰綱網綴綸綹綺綻綽綾綿緄緇緋緒緔緘緙線緝緞締緡緣緦編緩緬緯緱緲練緶緹縈縉縊縋縑縕縛縝縞縟縫縭縮縱",
        "縲縵縶縷縹總績繃繅繆繒織繕繚繞繢繩繪繭繮繯繰繳繹繼繽繾纈纊續纏纓纖纘纜缽罌罰罵罷羅羆羈羋羥羨翹翽耬聞聯聰聲聳聵聶職聹聾肅脅脈脛脫脹腎腖腡腦腫腳腸",
        "膃膚膠膩膽膾膿臉臍臏臘臚臠艙艦艫艱艷苧荊莖莢莧萇萊萵葒葤葦藥葷蒓蒞蒼蓀蓋蓧蓮蓯蓽蔆蔕蔞蔣蔥蔦蔭蕁蕆蕎蕕蕘蕢蕩蕪蕭蕷薈薊薌薔薘薦薩薺藍藎藝藶藹藺蘄",
        "蘆蘊蘋蘚蘞蘢蘿處虛虜虯蛺蛻蜆蝕蝟蝦蝨蝸螄螞螢螻蟈蟣蟬蟯蟲蟶蟻蠅蠆蠍蠐蠑蠔蠟蠣蠨蠱蠶蠻補裝褲褳褸襉襖襝襠襤襪襯襲見規覓視覘覡覥覦覬覯覲覷覺覽覿觀觴",
        "觶觸訂訃討訐訒訓訕訖記訛訝訟訣訥訩訪設許訴訶診詁詆詎詐詒詔評詖詗詘詛詞詡詢詣試詩詫詬詭詮詰話該詳詵詼詿誄誅誆誇認誑誒誕誘誚語誠誡誣誤誥誦誨說誰課",
        "誶誹誼調諂諄談諉請諍諏諑諒論諗諛諜諝諞諡諢諤諦諧諫諭諮諱諳諶諷諸諺諼諾謀謁謂謄謅謊謎謐謔謖謗謙講謝謠謨謫謬謳謹謾譚譖譙識譜譫譯議譴譽讀讎讒讓讕讖",
        "讜讞豎豬貓貝貞負財貢貧貨販貪貫責貯貰貲貳貴貶貸貺費貼貽貿賀賁賂賃賄賅資賈賊賑賒賕賙賚賜賞賠賡賢賤賦賧質賬賭賴賺賻購賽賾贄贅贇贈贊贍贏贐贓贖贗贛赬",
        "趕趙趨跡踐踴蹌蹕蹣蹤蹺躂躉躊躋躍躑躒躓躕躚躡躥躦躪軀車軋軌軒軔軛軟軫軲軸軹軺軻軼軾較輅輇載輊輒輓輔輕輛輜輝輞輟輥輦輩輪輯輳輸輻輾輿轂轄轅轆轉轍轎",
        "轔轟轡轢轤辭辯辮這連進運過達違遙遜遞遠適遲遷選遺遼邁還邇邊邏鄧鄖鄒鄔鄰鄭鄺酇酈醬釀釁釃釋釐釓釔針釘釗釙釕釷釬釧釤釣釹釵鈁鈣鈦鈍鈔鈉鋇鋼鈑鈐鑰鈞鉤",
        "鈧鈳鈕鈀鈺錢鉦鉗鈷鈸鉕鈽鈾鈿鉀鉑鉚鉛鉞鉬鉭鉶鉸鉺鉻鉿銀銃銅銑銓銖銘銚銜銠銣銥銦銨銩銪銫銬銱銳銷銻銼鋁鋃鋅鋌鋏鋒鋝鋟鋣鋤鋥鋦鋨鋩鋪鋮鋯鋰鋱鋶鋸錁錆",
        "錇錈錒錕錘錙錚錛錟錠錡錦錨錫錮錯錸錼鍀鍁鍆鍇鍋鍍鍔鍘鍛鍠鍤鍥鍩鍬鍰鍵鍶鍺鎂鎄鎇鎊鎖鎘鎛鎡鎢鎣鎦鎧鎩鎪鎬鎮鎰鎳鎵鎸鏃鏈鏌鏍鏐鏑鏗鏘鏜鏝鏞鏟鏡鏢鏤鏨",
        "鏰鏵鏷鏹鏽鐃鐋鐐鐒鐓鐔鐙鐠鐦鐧鐮鐲鐳鐵鐶鐸鐺鐿鑄鑊鑌鑑鑔鑕鑞鑣鑥鑭鑱鑲鑷鑹鑼鑽鑾長門問閂閃閆閉閌閏閒間閔閘閡閣閥閨閩閫閬閭閱閹閻閼閽閾閿闃闈闋闌",
        "闍闐闒闓闔闕闖闞闡闤闥陣陰陳陸陽隉隊階隕際隨險隱隴隸雋雖雛雞離難電霧霽靂靄靈靚靜靨鞏鞀鞡鞱韉韋韌韓韙韞韻響頁頂頃項順頊頌頎頏預頑頒頓頗領頜頡頤頦",
        "頭頰頲頷頸頹頻顆題額顎顏顒顓願顙顛顢顥顧顫顯顰顱顳顴風颭颮颯颶颸颺颻颼飄飆飛飢飣飥飩飪飫飭飯飲飴飼飽飾飿餃餄餅餉餌餎餏餕餖餑餒餓餚餛餞餡館餳餶餷",
        "餺餼餾餿饁饃饅饈饉饊饋饌饒饗饜饞馬馭馱馳馴駁駐駑駒駔駕駘駙駛駝駟駢駭駰駱駸駿騁騂騅騌騍騎騏騖騙騤騫騭騮騰騶騷騸騾驀驁驂驃驄驅驊驌驍驏驕驗驚驛驟驢",
        "驤驥驪驫骯髏髕髖鬢鬧魎魘魚魛魢魨魯魴魷魺鮁鮃鮊鮋鮍鮎鮐鮑鮒鮓鮚鮜鮝鮞鮦鮪鮫鮭鮮鮳鮶鮺鯀鯁鯇鯉鯊鯒鯔鯕鯖鯛鯝鯡鯢鯤鯧鯨鯪鯫鯰鯴鯷鯽鯿鰂鰁鰃鰈鰉鰍鰒",
        "鰓鰏鱷鰔鰛鰜鰟鰠鰣鰥鰨鰩鰭鰱鰲鰳鰵鰷鰹鰺鰻鰼鰾鱂鱅鱈鱉鱒鱔鱖鱗鱘鱝鱟鱣鱧鱨鱭鱸鱺鳥鳩鳶鳴鳲鷗鴉鴇鴆鴣鶇鸕鴨鴞鴦鴛鴝鴕鷥鷙鴯鴰鵂鵃鴿鸞鴻鵐鵒鵓鵜鵝",
        "鵠鵡鵪鵬鵮鵯鵲鶓鶤鶉鶊鶖鶚鶬鶩鶿鷂鷊鷖鷚鷦鷫鷯鷲鷳鷸鷹鷺鸇鸌鸏鸘鸚鸛鸝鹺鹼鹽麥麩黃黌點黲黴黶黷黽黿鼉齊齋齎齏齒齔齕齗齙齜齟齠齡齦齧齪齬齲齶齷龍龔",
        "龕龜愛備暢恥醜惡槓滾鶴喚計箋節屆晉闊嘮樓慮滅悶潛熱榮陝勝訊繡懸郵醞嶄滯晝錐漬餵",
    )

    private val PRIMARY_SC_CHUNKS: Array<String> = arrayOf(
        "万与专业丛东丝丢两严丧个丰临为丽举义乌乐乔习乡书买乱争亏亚产亩亲亵亿仅从仑仓仪们价众优会伛伞伟传伤伥伦伧伪伫体佣佥侠侣侥侦侧侨侪俦俨俩俪俭债倾傧",
        "偿储儿兑兖党兰关兴兹养兽内冈册写军农冯决况冻净凄凉减凑凛凤凭凯击凿刍刘则刚创删别刭刹刽刿剑剂剥剧劝办务劢动励劲劳势勋匀匦匮区医华协单卖卢卤卧卫却",
        "厂厅厉压厌厍厕厢厣厦厨厩厮县参叆双变叙叠号叹叽吓吕吗哝哕吨听启吴喾呕呖呗员喎呛呜咏咙咛嘶噜嘤嗫嚣呓啰嘱国图团圆囵围园圣垭执坚垩垴埚尧报场块茔垲埘",
        "涂冢坞埙尘堑垫坠堕坟墙垦垱垒圹垆坏垄坜坝壮壶壸寿够梦夹奂奥奁夺奖奋妆妇妈娱娄娅娆娇娈婴婶嫒嫔嫱嬷孙学孪宁宝实宠审宪宽宾寝对寻导将尔尴尸层屦属屡屿",
        "岁岂嵝岗岘岚岛岭岳岽嵛嵚峤峄崄岙嵘岿峦巅巯币帅师帐帘帜带帧帮帱帻帼幂广庄庆庐庑库应庙庞废廪邕开异弃张弥弪弯弹强归当录彟彦彻径徕忆忏忧忾怀态怂怃怄",
        "怆恺悫愠惨惩惫愦怜惮愤悯恳怿懔懑懒惧慑恋戆戏战戗户扑扩扪扫扬扰抚抛抟抠抡抢护担拟拢拣拥拦拧拨择挂挚挛挝挞挟挠挡挢挣挤挥挦捞损捡换捣掳掷掸掺搁搅揽",
        "携摄摅摆摇摈摊撄撑撵撷撸撺攒败敌数敛毙斓斩断无旧时旷旸昙暂晓暧晒胧术机杀杂权条来杨杩杰极构枞枢枣枥枪枫枭柜柠柽栀栅标栈栉栊栋栌栎栏树栖样栾档桥桦",
        "桧桨桩检棂椭横樯樱橹橼梼槟槛榈椟槠橥榇蘖榉榄钦欧欢殁残殒殇殚殓殡歼壳毁殴毕毡毵牦气氢氩氲汉汤汹沟没沣沤沥沦沧沩沪泞泪涠泷泸泺泻泼泽泾洁洒洼浃浅浆",
        "浇浈浉浊测浍济浏浑浒浓浔沵涛涝涞涟潍涡涢涣涤润涧涨涩淀渊渐渔渗温湾湿溃溅溆溇满滤滥滦滨滩滪濒潇潆潴濑澜潋滠滟灾烃炼烦炀炜煴烟茕焕炝荧炽烨灯炖烧烫",
        "焖营灿烛烩烬焘烁炉烂爷牍牵荦犊牺状狭狈狰犹狲犸狱狮独狯猃狞获猎犷獭献猕猡玛玮环现玱玺珐珲琐瑶莹玑瑷珰玙琼珑璎瓒瓮瓯画畴痉哑瘘疡疯痪瘗疮疟疗痨痫瘅",
        "疠瘪痴痒疖疬癞癣瘿瘾痈瘫癫皑皲皱盗盏监盘眦睁眯瞒瞆睑眬瞩矫矿码砖砗砚砀硕砜确碜碛硗础碍砺砾矾砻礼祢祷祸禄禅籼税秆棱称种积颖穑秽稳稆穷窑窭窥窜窍窦",
        "灶窃竞笔笋筑笃筛筚箦篓箪简篑箫筜篮筹藤薮箓箨籁笼笾簖篱箩籴类粜粝粤粪粮纠纪纣约红纡纥纨纫纹纳纽纯纰纱纮纸级纷纭纺紧细绂绁绅绍绀绋绐绌终组绊绗结绝",
        "绦绞络绚给绒绖统绛绢绑绡绠绨绥经综缍绿绸绻绶维绹绾纲网缀纶绺绮绽绰绫绵绲缁绯绪绱缄缂线缉缎缔缗缘缌编缓缅纬缑缈练缏缇萦缙缢缒缣缊缚缜缟缛缝缡缩纵",
        "缧缦絷缕缥总绩绷缫缪缯织缮缭绕缋绳绘茧缰缳缲缴绎继缤缱缬纩续缠缨纤缵缆钵罂罚骂罢罗罴羁芈羟羡翘翙耧闻联聪声耸聩聂职聍聋肃胁脉胫脱胀肾胨脶脑肿脚肠",
        "腽肤胶腻胆脍脓脸脐膑腊胪脔舱舰舻艰艳苎荆茎荚苋苌莱莴荭荮苇药荤莼莅苍荪盖莜莲苁荜菱蒂蒌蒋葱茑荫荨蒇荞莸荛蒉荡芜萧蓣荟蓟芗蔷荙荐萨荠蓝荩艺苈蔼蔺蕲",
        "芦蕴苹藓蔹茏萝处虚虏虬蛱蜕蚬蚀猬虾虱蜗蛳蚂萤蝼蝈虮蝉蛲虫蛏蚁蝇虿蝎蛴蝾蚝蜡蛎蟏蛊蚕蛮补装裤裢褛裥袄裣裆褴袜衬袭见规觅视觇觋觍觎觊觏觐觑觉览觌观觞",
        "觯触订讣讨讦讱训讪讫记讹讶讼诀讷讻访设许诉诃诊诂诋讵诈诒诏评诐诇诎诅词诩询诣试诗诧诟诡诠诘话该详诜诙诖诔诛诓夸认诳诶诞诱诮语诚诫诬误诰诵诲说谁课",
        "谇诽谊调谄谆谈诿请诤诹诼谅论谂谀谍谞谝谥诨谔谛谐谏谕咨讳谙谌讽诸谚谖诺谋谒谓誊诌谎谜谧谑谡谤谦讲谢谣谟谪谬讴谨谩谭谮谯识谱谵译议谴誉读雠谗让谰谶",
        "谠谳竖猪猫贝贞负财贡贫货贩贪贯责贮贳赀贰贵贬贷贶费贴贻贸贺贲赂赁贿赅资贾贼赈赊赇赒赉赐赏赔赓贤贱赋赕质账赌赖赚赙购赛赜贽赘赟赠赞赡赢赆赃赎赝赣赪",
        "赶赵趋迹践踊跄跸蹒踪跷跶趸踌跻跃踯跞踬蹰跹蹑蹿躜躏躯车轧轨轩轫轭软轸轱轴轵轺轲轶轼较辂辁载轾辄挽辅轻辆辎辉辋辍辊辇辈轮辑辏输辐碾舆毂辖辕辘转辙轿",
        "辚轰辔轹轳辞辩辫这连进运过达违遥逊递远适迟迁选遗辽迈还迩边逻邓郧邹邬邻郑邝酂郦酱酿衅酾释厘钆钇针钉钊钋钌钍钎钏钐钓钕钗钫钙钛钝钞钠钡钢钣钤钥钧钩",
        "钪钶钮钯钰钱钲钳钴钹钷钸铀钿钾铂铆铅钺钼钽铏铰铒铬铪银铳铜铣铨铢铭铫衔铑铷铱铟铵铥铕铯铐铞锐销锑锉铝锒锌铤铗锋锊锓铘锄锃锔锇铓铺铖锆锂铽锍锯锞锖",
        "锫锩锕锟锤锱铮锛锬锭锜锦锚锡锢错铼镎锝锨钔锴锅镀锷铡锻锽锸锲锘锹锾键锶锗镁锿镅镑锁镉镈镃钨蓥镏铠铩锼镐镇镒镍镓镌镞链镆镙镠镝铿锵镗镘镛铲镜镖镂錾",
        "镚铧镤镪锈铙铴镣铹镦镡镫镨锎锏镰镯镭铁镮铎铛镱铸镬镔鉴镲锧镴镳镥镧镵镶镊镩锣钻銮长门问闩闪闫闭闶闰闲间闵闸阂阁阀闺闽阃阆闾阅阉阎阏阍阈阌阒闱阕阑",
        "阇阗阘闿阖阙闯瞰阐阓闼阵阴陈陆阳陧队阶陨际随险隐陇隶隽虽雏鸡离难电雾霁雳霭灵靓静靥巩鼗靰韬鞯韦韧韩韪韫韵响页顶顷项顺顼颂颀颃预顽颁顿颇领颌颉颐颏",
        "头颊颋颔颈颓频颗题额颚颜颙颛愿颡颠颟颢顾颤显颦颅颞颧风飐飑飒飓飔飏飖飕飘飙飞饥饤饦饨饪饫饬饭饮饴饲饱饰饳饺饸饼饷饵饹饻馂饾饽馁饿肴馄饯馅馆饧馉馇",
        "馎饩馏馊馌馍馒馐馑馓馈馔饶飨餍馋马驭驮驰驯驳驻驽驹驵驾骀驸驶驼驷骈骇骃骆骎骏骋骍骓鬃骒骑骐骛骗骙骞骘骝腾驺骚骟骡蓦骜骖骠骢驱骅骕骁骣骄验惊驿骤驴",
        "骧骥骊骉肮髅髌髋鬓闹魉魇鱼鱽鱾鲀鲁鲂鱿鲄鲅鲆鲌鲉鲏鲇鲐鲍鲋鲊鲒鲘鲞鲕鲖鲔鲛鲑鲜鲓鲪鲝鲧鲠鲩鲤鲨鲬鲻鲯鲭鲷鲴鲱鲵鲲鲳鲸鲮鲰鲶鲺鳀鲫鳊鲗鳈鳂鲽鳇鳅鳆",
        "鳃鲾鳄鳡鳁鳒鳑鳋鲥鳏鳎鳐鳍鲢鳌鳓鳘鲦鲣鲹鳗鳛鳔鳉鳙鳕鳖鳟鳝鳜鳞鲟鲼鲎鳣鳢鲿鲚鲈鲡鸟鸠鸢鸣鸤鸥鸦鸨鸩鸪鸫鸬鸭鸮鸯鸳鸲鸵鸶鸷鸸鸹鸺鸼鸽鸾鸿鹀鹆鹁鹈鹅",
        "鹄鹉鹌鹏鹐鹎鹊鹋鹍鹑鹒鹙鹗鸧鹜鹚鹞鹝鹥鹨鹪鹔鹩鹫鹇鹬鹰鹭鹯鹱鹲鹴鹦鹳鹂鹾碱盐麦麸黄黉点黪霉黡黩黾鼋鼍齐斋赍齑齿龀龁龂龅龇龃龆龄龈啮龊龉龋腭龌龙龚",
        "龛龟爱备畅耻丑恶杠滚鹤唤计笺节届晋阔唠楼虑灭闷潜热荣陕胜讯绣悬邮酝崭滞昼锥渍喂",
    )

    // Additional many-to-one and TW/HK variant Traditional -> Simplified pairs (202 pairs).
    private val EXTRA_TC_CHUNKS: Array<String> = arrayOf(
        "發髮後乾幹裡裏臺檯颱雲隻鐘鍾範鬆歷曆復複係繫劃鬥徵闆佔餘準遊誌麵製託捲註衝沖夥迴並併佈採嚐嘗齣剋僱匯彙幾傢藉盡儘據矇濛懞闢僕簽籤麴捨昇蘇甦壇罈鹹",
        "嚮須鬚漩葉鬱髒臟摺證緻週於著麼瞭瀋蔔鬍穀錶獃盃綵蓆薹哢紓紮禦樸鼕閎殭砲礮汙閤闇纔纍菓歎盪啓羣峯綫舘衞爲衆綉銹鑒讚蹟豔藴櫥鍊穫饑閑糰襬鎚頴頽鉢逕堿",
        "礆贋鰐鷴鷀謡鰮鯗龥鱠縴縐綳艣廧囌瘂籲癥薑颳慾睏癒樑慄噁滷彆溼祕菸牠妳牀氷麪眞値敎淸僞凔卽旣槪鄕飇飈叅叄査柺枴敍慇牐讌",
    )

    private val EXTRA_SC_CHUNKS: Array<String> = arrayOf(
        "发发后干干里里台台台云只钟钟范松历历复复系系划斗征板占余准游志面制托卷注冲冲伙回并并布采尝尝出克雇汇汇几家借尽尽据蒙蒙蒙辟仆签签曲舍升苏苏坛坛咸",
        "向须须旋叶郁脏脏折证致周于着么了沈卜胡谷表呆杯彩席苔弄抒扎御朴冬宏僵炮炮污合暗才累果叹荡启群峰线馆卫为众绣锈鉴赞迹艳蕴厨炼获饥闲团摆锤颖颓钵径碱",
        "碱赝鳄鹇鹚谣鳁鲞吁脍纤皱绷橹墙苏哑吁症姜刮欲困愈梁栗恶卤别湿秘烟它你床冰面真值教清伪沧即既概乡飙飙参参查拐拐叙殷闸宴",
    )

    // High-frequency safe defaults for Simplified -> Traditional (overridden by phrase trie where ambiguous).
    private const val DEFAULT_SC_KEYS: String = "发后么历复划余准据尽签苏坛须叶郁证范钟汇并尝着云几仆雇脏于冲里"
    private const val DEFAULT_TC_VALUES: String = "發後麼歷復劃餘準據盡簽蘇壇須葉鬱證範鐘匯並嘗著雲幾僕僱髒於衝裡"

    // Longest-match Simplified -> Traditional disambiguation & TW light-novel phrase dictionary.
    private val SC_TO_TC_PHRASE_CHUNKS: Array<String> = arrayOf(
        "皇后=皇后|王后=王后|太后=太后|母后=母后|天后=天后|影后=影后|歌后=歌后|视后=視后",
        "舞后=舞后|花后=花后|帝后=帝后|妃后=妃后|封后=封后|立后=立后|废后=廢后|皇太后=皇太后",
        "后妃=后妃|后位=后位|后羿=后羿|后土=后土|夏后=夏后|后稷=后稷|头发=頭髮|银发=銀髮",
        "黑发=黑髮|金发=金髮|白发=白髮|红发=紅髮|蓝发=藍髮|绿发=綠髮|紫发=紫髮|棕发=棕髮",
        "褐发=褐髮|灰发=灰髮|粉发=粉髮|黄发=黃髮|青发=青髮|赤发=赤髮|长发=長髮|短发=短髮",
        "卷发=捲髮|直发=直髮|秀发=秀髮|假发=假髮|毛发=毛髮|须发=鬚髮|鬓发=鬢髮|结发=結髮",
        "鹤发=鶴髮|童发=童髮|发型=髮型|发丝=髮絲|发梢=髮梢|发尾=髮尾|发际=髮際|发饰=髮飾",
        "发夹=髮夾|发带=髮帶|发圈=髮圈|发簪=髮簪|发卡=髮卡|发根=髮根|发色=髮色|发质=髮質",
        "发量=髮量|发蜡=髮蠟|发胶=髮膠|发油=髮油|发香=髮香|发辫=髮辮|发髻=髮髻|发束=髮束",
        "发网=髮網|理发=理髮|剪发=剪髮|洗发=洗髮|护发=護髮|染发=染髮|烫发=燙髮|梳发=梳髮",
        "束发=束髮|盘发=盤髮|披发=披髮|披头散发=披頭散髮|编发=編髮|脱发=脫髮|掉发=掉髮|美发=美髮",
        "生发=生髮|削发=削髮|剃发=剃髮|蓄发=蓄髮|断发=斷髮|千钧一发=千鈞一髮|令人发指=令人髮指",
        "怒发冲冠=怒髮衝冠|白发苍苍=白髮蒼蒼|间不容发=間不容髮|鹤发童颜=鶴髮童顏|散发出=散發出|散发着=散發著|散发了=散發了|干净=乾淨",
        "干燥=乾燥|饼干=餅乾|干杯=乾杯|干脆=乾脆|干粮=乾糧|干涸=乾涸|干枯=乾枯|干渴=乾渴",
        "干咳=乾咳|干笑=乾笑|干涩=乾澀|干裂=乾裂|干瘪=乾癟|干爽=乾爽|干柴=乾柴|干草=乾草",
        "干果=乾果|果干=果乾|肉干=肉乾|鱼干=魚乾|菜干=菜乾|梅干=梅乾|葡萄干=葡萄乾|风干=風乾",
        "烘干=烘乾|晒干=曬乾|晾干=晾乾|擦干=擦乾|沥干=瀝乾|吸干=吸乾|吹干=吹乾|榨干=榨乾",
        "干瞪眼=乾瞪眼|干着急=乾著急|干巴巴=乾巴巴|干干净净=乾乾淨淨|外强中干=外強中乾|干洗=乾洗|干冰=乾冰|干电池=乾電池",
        "干面=乾麵|干饭=乾飯|干妈=乾媽|干爹=乾爹|干儿子=乾兒子|干女儿=乾女兒|干妹妹=乾妹妹|干哥哥=乾哥哥",
        "干姐姐=乾姐姐|干弟弟=乾弟弟|干脆利落=乾脆俐落|干活=幹活|干嘛=幹嘛|干吗=幹嗎|干么=幹麼|干什么=幹什麼",
        "干啥=幹啥|干劲=幹勁|骨干=骨幹|树干=樹幹|躯干=軀幹|主干=主幹|才干=才幹|精干=精幹",
        "能干=能幹|实干=實幹|苦干=苦幹|蛮干=蠻幹|白干=白幹|单干=單幹|大干=大幹|干部=幹部",
        "干事=幹事|干员=幹員|干练=幹練|干掉=幹掉|干线=幹線|干道=幹道|干警=幹警|干得=幹得",
        "干完=幹完|干好=幹好|干过=幹過|干起=幹起|干出=幹出|干了=幹了|不干了=不幹了|别干了=別幹了",
        "公干=公幹|公里=公里|英里=英里|海里=海里|里程=里程",
        "万里=萬里|千里=千里|百里=百里|十里=十里|五里=五里|华里=華里|一里=一里|几里=幾里",
        "里许=里許|故里=故里|邻里=鄰里|乡里=鄉里|里弄=里弄|里长=里長|马德里=馬德里|阿里=阿里",
        "克里=克里|格里=格里|德里=德里|卡里=卡里|哈里=哈里|弗里=弗里|布里=布里|佩里=佩里",
        "梅里=梅里|巴里=巴里|欧里=歐里|帕里=帕里|瓦里=瓦里|奥里=奧里|伊里=伊里|艾里=艾里",
        "埃里=埃里|莫里=莫里|罗里=羅里|萨里=薩里|维里=維里|特里=特里|里昂=里昂|里约=里約",
        "里斯本=里斯本|里海=里海|居里=居里|面包=麵包|面条=麵條|面粉=麵粉|拉面=拉麵|泡面=泡麵",
        "炒面=炒麵|吃面=吃麵|煮面=煮麵|拌面=拌麵|汤面=湯麵|凉面=涼麵|挂面=掛麵|乌龙面=烏龍麵",
        "阳春面=陽春麵|方便面=方便麵|速食面=速食麵|意大利面=義大利麵|意面=義麵|面团=麵糰|面点=麵點|面食=麵食",
        "面馆=麵館|面摊=麵攤|白面=白麵|和面=和麵|揉面=揉麵|擀面=擀麵|发面=發麵|牛肉面=牛肉麵",
        "炸酱面=炸醬麵|担担面=擔擔麵|刀削面=刀削麵|冷面=冷麵|热干面=熱乾麵|烤面=烤麵|一只=一隻|两只=兩隻",
        "三只=三隻|四只=四隻|五只=五隻|六只=六隻|七只=七隻|八只=八隻|九只=九隻|十只=十隻",
        "几只=幾隻|这只=這隻|那只=那隻|每只=每隻|半只=半隻|单只=單隻|整只=整隻|双只=雙隻",
        "另只=另隻|数只=數隻|只手=隻手|只身=隻身|只字=隻字|只言=隻言|只眼=隻眼|船只=船隻",
        "舰只=艦隻|犬只=犬隻|形单影只=形單影隻|只言片语=隻言片語|只字不提=隻字不提|台湾=臺灣|台北=臺北|台中=臺中",
        "台南=臺南|台东=臺東|台胞=臺胞|台币=臺幣|台剧=臺劇|舞台=舞臺|阳台=陽臺|柜台=櫃臺",
        "平台=平臺|窗台=窗臺|月台=月臺|台词=臺詞|讲台=講臺|戏台=戲臺|擂台=擂臺|露台=露臺",
        "天台=天臺|楼台=樓臺|高台=高臺|看台=看臺|后台=後臺|前台=前臺|站台=站臺|炮台=砲臺",
        "灯台=燈臺|砚台=硯臺|烛台=燭臺|祭台=祭臺|电台=電臺|电视台=電視臺|气象台=氣象臺|天文台=天文臺",
        "台阶=臺階|台柱=臺柱|走下台=走下臺|走上台=走上臺|登台=登臺|拆台=拆臺|捧台=捧臺|垮台=垮臺",
        "台面=檯面|台灯=檯燈|台历=檯曆|写字台=寫字檯|梳妆台=梳妝檯|手术台=手術檯|工作台=工作檯|实验台=實驗檯",
        "台风=颱風|台球=撞球|强台=強颱|轻松=輕鬆|放松=放鬆|松手=鬆手|松开=鬆開|松口=鬆口",
        "松气=鬆氣|宽松=寬鬆|蓬松=蓬鬆|松软=鬆軟|松散=鬆散|松懈=鬆懈|松弛=鬆弛|松动=鬆動",
        "松垮=鬆垮|松绑=鬆綁|松紧=鬆緊|松快=鬆快|松脆=鬆脆|酥松=酥鬆|疏松=疏鬆|稀松=稀鬆",
        "肉松=肉鬆|鱼松=魚鬆|松了一口气=鬆了一口氣|松了口气=鬆了口氣|日历=日曆|月历=月曆|年历=年曆|农历=農曆",
        "公历=公曆|阴历=陰曆|阳历=陽曆|西历=西曆|国历=國曆|旧历=舊曆|新历=新曆|黄历=黃曆",
        "挂历=掛曆|万年历=萬年曆|历法=曆法|历书=曆書|历元=曆元|历纪=曆紀|复杂=複雜|复制=複製",
        "复合=複合|复数=複數|重复=重複|繁复=繁複|复习=複習|复试=複試|复选=複選|复赛=複賽",
        "复印=複印|复写=複寫|复述=複述|复查=複查|复诊=複診|复核=複核|复议=複議|复利=複利",
        "复方=複方|复姓=複姓|复句=複句|复眼=複眼|复式=複式|复线=複線|复色=複色|反复=反覆",
        "答复=答覆|回复=回覆|批复=批覆|关系=關係|联系=聯繫|维系=維繫|系数=係數|确系=確係",
        "实系=實係|纯系=純係|干系=干係|系鞋带=繫鞋帶|系紧=繫緊|系上=繫上|系住=繫住|系着=繫著",
        "系好=繫好|系带=繫帶|系绳=繫繩|系铃=繫鈴|系错=繫錯|系成=繫成|系起=繫起|系了=繫了",
        "系牢=繫牢|心系=心繫|情系=情繫|牵系=牽繫|系念=繫念|系泊=繫泊|系留=繫留|系狱=繫獄",
        "战斗=戰鬥|斗争=鬥爭|决斗=決鬥|格斗=格鬥|奋斗=奮鬥|激斗=激鬥|斗志=鬥志|斗殴=鬥毆",
        "斗嘴=鬥嘴|斗气=鬥氣|斗智=鬥智|斗勇=鬥勇|斗法=鬥法|斗狠=鬥狠|斗鸡=鬥雞|斗牛=鬥牛",
        "斗士=鬥士|斗兽=鬥獸|争斗=爭鬥|打斗=打鬥|缠斗=纏鬥|死斗=死鬥|恶斗=惡鬥|苦斗=苦鬥",
        "搏斗=搏鬥|角斗=角鬥|乱斗=亂鬥|明争暗斗=明爭暗鬥|斗技=鬥技|老板=老闆|占据=佔據|占有=佔有",
        "占领=佔領|占用=佔用|霸占=霸佔|独占=獨佔|抢占=搶佔|侵占=侵佔|攻占=攻佔|进占=進佔",
        "挤占=擠佔|强占=強佔|占先=佔先|占优=佔優|占尽=佔盡|占满=佔滿|占比=佔比|占率=佔率",
        "占线=佔線|占位=佔位|占座=佔座|占便宜=佔便宜|占上风=佔上風|占下风=佔下風|占优势=佔優勢|占多数=佔多數",
        "占少数=佔少數|游戏=遊戲|游玩=遊玩|旅游=旅遊|游览=遊覽|游记=遊記|漫游=漫遊|周游=周遊",
        "网游=網遊|手游=手遊|桌游=桌遊|端游=端遊|游客=遊客|游人=遊人|游子=遊子|游侠=遊俠",
        "游牧=遊牧|游历=遊歷|游学=遊學|游说=遊說|游行=遊行|游街=遊街|游击=遊擊|游荡=遊蕩",
        "游逛=遊逛|游乐=遊樂|游园=遊園|游船=遊船|游艇=遊艇|游轮=遊輪|游艺=遊藝|春游=春遊",
        "秋游=秋遊|郊游=郊遊|出游=出遊|夜游=夜遊|巡游=巡遊|神游=神遊|梦游=夢遊|壮游=壯遊",
        "导游=導遊|云游=雲遊|遨游=遨遊|游手好闲=遊手好閒|制造=製造|制作=製作|制品=製品|特制=特製",
        "定制=定製|绘制=繪製|精制=精製|自制=自製|研制=研製|配制=配製|调制=調製|缝制=縫製",
        "印制=印製|录制=錄製|摄制=攝製|烧制=燒製|炼制=煉製|酿制=釀製|腌制=醃製|熏制=燻製",
        "炮制=炮製|仿制=仿製|试制=試製|监制=監製|粗制=粗製|手工制=手工製|木制=木製|铁制=鐵製",
        "铜制=銅製|银制=銀製|金制=金製|石制=石製|纸制=紙製|皮制=皮製|布制=布製|制衣=製衣",
        "制药=製藥|制茶=製茶|制酒=製酒|制糖=製糖|制盐=製鹽|制冰=製冰|制图=製圖|制表=製表",
        "制片=製片|制版=製版|书签=書籤|标签=標籤|便签=便籤|抽签=抽籤|牙签=牙籤|竹签=竹籤",
        "木签=木籤|铁签=鐵籤|签筒=籤筒|求签=求籤|解签=解籤|上上签=上上籤|下下签=下下籤|中签=中籤",
        "诗签=詩籤|灵签=靈籤|棉签=棉籤|签条=籤條|签诗=籤詩|注释=註釋|注解=註解|脚注=腳註",
        "批注=批註|标注=標註|备注=備註|注册=註冊|注销=註銷|注明=註明|注脚=註腳|注音=註音",
        "译注=譯註|校注=校註|附注=附註|加注=加註|签注=簽註|夹注=夾註|旁注=旁註|尾注=尾註",
        "题注=題註|卷曲=捲曲|卷起=捲起|卷入=捲入|席卷=席捲|花卷=花捲|蛋卷=蛋捲|春卷=春捲",
        "手卷=手捲|肉卷=肉捲|菜卷=菜捲|卷尺=捲尺|卷轴=捲軸|卷帘=捲簾|卷门=捲門|卷烟=捲菸",
        "卷筒=捲筒|卷袖=捲袖|卷走=捲走|卷土重来=捲土重來|风卷残云=風捲殘雲|云卷云舒=雲捲雲舒|卷进=捲進|卷出=捲出",
        "卷动=捲動|卷翘=捲翹|龙卷风=龍捲風|冲泡=沖泡|冲洗=沖洗|冲凉=沖涼|冲澡=沖澡|冲茶=沖茶",
        "冲水=沖水|冲刷=沖刷|冲毁=沖毀|冲走=沖走|冲淡=沖淡|冲积=沖積|冲服=沖服|对冲=對沖",
        "冲绳=沖繩|冲印=沖印|冲厕=沖廁|冲马桶=沖馬桶|冲喜=沖喜|兴冲冲=興沖沖|气冲冲=氣沖沖|心脏=心臟",
        "内脏=內臟|肝脏=肝臟|肺脏=肺臟|肾脏=腎臟|脾脏=脾臟|胰脏=胰臟|五脏=五臟|脏器=臟器",
        "脏腑=臟腑|症结=癥結|周末=週末|周日=週日|周一=週一|周二=週二|周三=週三|周四=週四",
        "周五=週五|周六=週六|周期=週期|周年=週年|周刊=週刊|每周=每週|本周=本週|上周=上週",
        "下周=下週|这周=這週|那周=那週|双周=雙週|单周=單週|周报=週報|周记=週記|周岁=週歲",
        "黄金周=黃金週|工作周=工作週|几周=幾週|一周=一週|两周=兩週|三周=三週|舍得=捨得|舍不得=捨不得",
        "舍弃=捨棄|取舍=取捨|舍身=捨身|舍命=捨命|舍己=捨己|施舍=施捨|割舍=割捨|舍去=捨去",
        "舍下=捨下|恋恋不舍=戀戀不捨|依依不舍=依依不捨|难舍难分=難捨難分|锲而不舍=鍥而不捨|紧追不舍=緊追不捨|穷追不舍=窮追不捨|舍近求远=捨近求遠",
        "四舍五入=四捨五入|尽管=儘管|尽快=儘快|尽量=儘量|尽早=儘早|尽先=儘先|尽可能=儘可能|尽速=儘速",
        "复苏=復甦|苏醒=甦醒|回苏=回甦|更苏=更甦|胡须=鬍鬚|触须=觸鬚|长须=長鬚|白须=白鬚",
        "黑须=黑鬚|美须=美鬚|留须=留鬚|蓄须=蓄鬚|剃须=剃鬚|刮须=刮鬚|龙须=龍鬚|虾须=蝦鬚",
        "鱼须=魚鬚|猫须=貓鬚|花须=花鬚|根须=根鬚|卷须=捲鬚|须眉=鬚眉|钟爱=鍾愛|钟情=鍾情",
        "钟灵=鍾靈|钟意=鍾意|姓钟=姓鍾|钟先生=鍾先生|钟小姐=鍾小姐|钱钟书=錢鍾書|批准=批准|核准=核准",
        "准许=准許|准予=准予|准考证=准考證|准将=准將|准尉=准尉|准入=准入|不准许=不准許|获准=獲准",
        "恩准=恩准|照准=照准|准奏=准奏|准假=准假|折叠=摺疊|折纸=摺紙|折扇=摺扇|折痕=摺痕",
        "存折=存摺|折子=摺子|奏折=奏摺|百折裙=百摺裙|折皱=摺皺|对折=對摺|精致=精緻|细致=細緻",
        "别致=別緻|雅致=雅緻|紧致=緊緻|致密=緻密|景致=景緻|标致=標緻|工致=工緻|密致=密緻",
        "伙伴=夥伴|家伙=傢伙|合伙=合夥|同伙=同夥|入伙=入夥|散伙=散夥|团伙=團夥|搭伙=搭夥",
        "小伙=小夥|大伙=大夥|一伙=一夥|合并=合併|兼并=兼併|吞并=吞併|归并=歸併|并购=併購",
        "并入=併入|并发=併發|并网=併網|并轨=併軌|并案=併案|火并=火併|一并=一併|宣布=宣佈",
        "公布=公佈|发布=發佈|颁布=頒佈|分布=分佈|布置=佈置|布局=佈局|布阵=佈陣|布防=佈防",
        "布满=佈滿|密布=密佈|遍布=遍佈|星罗棋布=星羅棋佈|布告=佈告|布施=佈施|布景=佈景|布道=佈道",
        "布雷=佈雷|布控=佈控|摆布=擺佈|采用=採用|采取=採取|采集=採集|采购=採購|采访=採訪",
        "采摘=採摘|开采=開採|采纳=採納|采样=採樣|采药=採藥|采花=採花|采茶=採茶|采矿=採礦",
        "采煤=採煤|采油=採油|采光=採光|采暖=採暖|采风=採風|采血=採血|采办=採辦|采买=採買",
        "采蜜=採蜜|采蘑菇=採蘑菇|品尝=品嚐|尝鲜=嚐鮮|尝一口=嚐一口|尝起来=嚐起來|浅尝=淺嚐|偷尝=偷嚐",
        "尝味=嚐味|尝尝=嚐嚐|先尝=先嚐|遍尝=遍嚐|词汇=詞彙|字汇=字彙|语汇=語彙|汇编=彙編",
        "汇总=彙總|汇报=彙報|汇整=彙整|茶几=茶几|几案=几案|条几=條几|花几=花几|窗明几净=窗明几淨",
        "家具=傢俱|家私=傢俬|家什=傢什|借口=藉口|凭借=憑藉|借助=藉助|借机=藉機|借此=藉此",
        "借故=藉故|借端=藉端|借词=藉詞|慰借=慰藉|狼借=狼藉|蒙骗=矇騙|蒙蔽=矇蔽|蒙混=矇混",
        "蒙眼=矇眼|蒙住=矇住|蒙眬=矇矓|发蒙=發矇|蒙蒙亮=矇矇亮|蒙蒙细雨=濛濛細雨|烟雨蒙蒙=煙雨濛濛|细雨蒙蒙=細雨濛濛",
        "雾蒙蒙=霧濛濛|灰蒙蒙=灰濛濛|雨蒙蒙=雨濛濛|开辟=開闢|精辟=精闢|透辟=透闢|辟谣=闢謠|辟邪=闢邪",
        "开天辟地=開天闢地|另辟蹊径=另闢蹊徑|辟谷=辟穀|前仆后继=前仆後繼|仆倒=仆倒|仆地=仆地|酒坛=酒罈|坛子=罈子",
        "菜坛=菜罈|醋坛=醋罈|老坛=老罈|泥坛=泥罈|瓦坛=瓦罈|陶坛=陶罈|咸味=鹹味|咸菜=鹹菜",
        "咸鱼=鹹魚|咸水=鹹水|咸淡=鹹淡|咸肉=鹹肉|咸蛋=鹹蛋|咸鸭蛋=鹹鴨蛋|咸甜=鹹甜|咸涩=鹹澀",
        "好咸=好鹹|太咸=太鹹|很咸=很鹹|偏咸=偏鹹|咸酥鸡=鹹酥雞|咸猪手=鹹豬手|向往=嚮往|向导=嚮導",
        "旋涡=漩渦|象征=象徵|特征=特徵|征兆=徵兆|征集=徵集|征求=徵求|征召=徵召|征兵=徵兵",
        "征税=徵稅|征收=徵收|征用=徵用|征稿=徵稿|征婚=徵婚|征文=徵文|征询=徵詢|征得=徵得",
        "征信=徵信|体征=體徵|病征=病徵|表征=表徵|应征=應徵|征候=徵候|征聘=徵聘|征才=徵才",
        "杂志=雜誌|日志=日誌|标志=標誌|墓志铭=墓誌銘|县志=縣誌|方志=方誌|地方志=地方誌|人物志=人物誌",
        "博物志=博物誌|志哀=誌哀|志庆=誌慶|志喜=誌喜|永志不忘=永誌不忘|拜托=拜託|委托=委託|嘱托=囑託",
        "寄托=寄託|托付=託付|托管=託管|托运=託運|托梦=託夢|托辞=託辭|托词=託詞|托故=託故",
        "托病=託病|托庇=託庇|托福=託福|信托=信託|受托=受託|重托=重託|转托=轉託|请托=請託",
        "推托=推託|托人=託人|托孤=託孤|托儿所=託兒所|划船=划船|划水=划水|划桨=划槳|划艇=划艇",
        "划龙舟=划龍舟|划拳=划拳|划子=划子|划动=划動|姓余=姓余|余先生=余先生|余小姐=余小姐|姓郁=姓郁",
        "郁先生=郁先生|郁小姐=郁小姐|姓范=姓范|范先生=范先生|范小姐=范小姐|范仲淹=范仲淹|范进=范進|范蠡=范蠡",
        "范增=范增|姓于=姓于|于先生=于先生|于小姐=于小姐|单于=單于|姓涂=姓涂|涂先生=涂先生|涂小姐=涂小姐",
        "生姜=生薑|姜茶=薑茶|姜汤=薑湯|姜汁=薑汁|老姜=老薑|姜片=薑片|姜丝=薑絲|姜母鸭=薑母鴨",
        "嫩姜=嫩薑|姜糖=薑糖|姜黄=薑黃|丑角=丑角|丑时=丑時|子丑=子丑|小丑=小丑|呼吁=呼籲",
        "吁请=籲請|拮据=拮据|海淀=海淀|人云亦云=人云亦云|不知所云=不知所云|子曰诗云=子曰詩云|如此云云=如此云云|古人云=古人云",
        "诗云=詩云|了解=瞭解|明了=明瞭|了如指掌=瞭如指掌|一目了然=一目瞭然|防御=防禦|抵御=抵禦|御寒=禦寒",
        "御敌=禦敵|御侮=禦侮|守御=守禦|抗御=抗禦|手表=手錶|腕表=腕錶|怀表=懷錶|钟表=鐘錶",
        "秒表=秒錶|水表=水錶|电表=電錶|仪表盘=儀錶盤|五谷=五穀|稻谷=稻穀|谷物=穀物|谷仓=穀倉",
        "谷粒=穀粒|谷壳=穀殼|谷子=穀子|米谷=米穀|杂谷=雜穀|麦谷=麥穀|谷雨=穀雨|百谷=百穀",
        "胡子=鬍子|胡茬=鬍茬|大胡子=大鬍子|小胡子=小鬍子|络腮胡=絡腮鬍|山羊胡=山羊鬍|刮胡=刮鬍|剃胡=剃鬍",
        "萝卜=蘿蔔|沈阳=瀋陽|僵尸=殭屍|朴素=樸素|质朴=質樸|淳朴=淳樸|简朴=簡樸|古朴=古樸",
        "纯朴=純樸|朴实=樸實|朴拙=樸拙|返朴归真=返樸歸真|衣橱=衣櫥|书橱=書櫥|橱窗=櫥窗|壁橱=壁櫥",
        "碗橱=碗櫥|厨柜=櫥櫃|锻炼=鍛鍊|项链=項鍊|手链=手鍊|脚链=腳鍊|金链=金鍊|银链=銀鍊",
        "锁链=鎖鍊|铁链=鐵鍊|拉链=拉鍊|链条=鍊條|收获=收穫|秋获=秋穫|耕获=耕穫|奇迹=奇蹟",
        "古迹=古蹟|神迹=神蹟|遗迹=遺蹟|事迹=事蹟|战迹=戰蹟|胜迹=勝蹟|名胜古迹=名勝古蹟|饭团=飯糰",
        "汤团=湯糰|青团=青糰|糍团=糍糰|裙摆=裙襬|衣摆=衣襬|下摆=下襬|称赞=稱讚|赞美=讚美",
        "赞叹=讚嘆|赞赏=讚賞|赞扬=讚揚|赞誉=讚譽|赞颂=讚頌|赞许=讚許|赞歌=讚歌|赞辞=讚辭",
        "夸赞=誇讚|盛赞=盛讚|力赞=力讚|点赞=點讚|按赞=按讚|赞不绝口=讚不絕口|回廊=迴廊|轮回=輪迴",
        "回避=迴避|回响=迴響|回荡=迴盪|迂回=迂迴|回旋=迴旋|回肠=迴腸|回文=迴文|回音=迴音",
        "梦回=夢迴|百转千回=百轉千迴|升华=昇華|飞升=飛昇|旭日东升=旭日東昇|晋升=晉昇|大炮=大砲|火炮=火砲",
        "炮弹=砲彈|炮火=砲火|炮声=砲聲|炮击=砲擊|炮兵=砲兵|礼炮=禮砲|包扎=包紮|扎实=紮實",
        "扎营=紮營|驻扎=駐紮|捆扎=綑紮|扎染=紮染|扎带=紮帶|一出戏=一齣戲|两出戏=兩齣戲|克星=剋星",
        "相克=相剋|克扣=剋扣|攻克=攻剋|酒曲=酒麴|红曲=紅麴|麦曲=麥麴|曲霉=麴黴|刮风=颳風",
        "刮大风=颳大風|刮起=颳起|刮过=颳過|欲望=慾望|食欲=食慾|性欲=性慾|私欲=私慾|物欲=物慾",
        "情欲=情慾|贪欲=貪慾|求生欲=求生慾|控制欲=控制慾|占有欲=佔有慾|表现欲=表現慾|分享欲=分享慾|好困啊=好睏啊",
        "困倦=睏倦|犯困=犯睏|困意=睏意|发困=發睏|治愈=治癒|痊愈=痊癒|愈合=癒合|病愈=病癒",
        "伤愈=傷癒|自愈=自癒|未愈=未癒|不愈=不癒|桥梁=橋樑|栋梁=棟樑|房梁=房樑|鼻梁=鼻樑",
        "横梁=橫樑|屋梁=屋樑|大梁=大樑|挑梁=挑樑|战栗=戰慄|颤栗=顫慄|悚栗=悚慄|不寒而栗=不寒而慄",
        "恶心=噁心|卤肉=滷肉|卤蛋=滷蛋|卤味=滷味|卤水=滷水|卤汁=滷汁|卤煮=滷煮|卤菜=滷菜",
        "卤鹅=滷鵝|别扭=彆扭|丰采=丰采|丰神=丰神|丰姿=丰姿|丰韵=丰韻|软件=軟體|硬件=硬體",
        "网络=網路|屏幕=螢幕|鼠标=滑鼠|硬盘=硬碟|光盘=光碟|短信=簡訊|视频=影片|默认=預設",
        "字体=字型|点击=點選|地铁=捷運|出租车=計程車|自行车=腳踏車|分辨率=解析度|服务器=伺服器|文件夹=資料夾",
        "塑料=塑膠|激光=雷射|纳米=奈米|菠萝=鳳梨|芝士=起司|番茄=蕃茄|信息=資訊|光标=游標",
        "图标=圖示|界面=介面|窗口=視窗|导入=匯入|导出=匯出|电脑程序=電腦程式|应用程序=應用程式|程序设计=程式設計",
    )

    // Longest-match Traditional -> Simplified regional & disambiguation phrase dictionary.
    private val TC_TO_SC_PHRASE_CHUNKS: Array<String> = arrayOf(
        "軟體=软件|硬體=硬件|網路=网络|螢幕=屏幕|滑鼠=鼠标|硬碟=硬盘|光碟=光盘|簡訊=短信",
        "影片=视频|預設=默认|字型=字体|點選=点击|捷運=地铁|計程車=出租车|腳踏車=自行车|解析度=分辨率",
        "伺服器=服务器|資料夾=文件夹|塑膠=塑料|雷射=激光|奈米=纳米|鳳梨=菠萝|起司=芝士|蕃茄=番茄",
        "資訊=信息|游標=光标|圖示=图标|介面=界面|視窗=窗口|匯入=导入|匯出=导出|電腦程式=电脑程序",
        "應用程式=应用程序|程式設計=程序设计|撞球=台球|甚麼=什么|身分證=身份证|義大利=意大利|義麵=意面|公車=公交",
        "傢俱=家具|傢俬=家私|答覆=答复|回覆=回复|批覆=批复|反覆=反复|乾脆俐落=干脆利落|乾坤=乾坤",
        "乾隆=乾隆|乾卦=乾卦|慰藉=慰藉|狼藉=狼藉|枕藉=枕藉|著名=著名|著作=著作|著稱=著称",
        "顯著=显著|土著=土著|原著=原著|名著=名著|專著=专著|合著=合著|編著=编著|論著=论著",
        "著述=著述|著者=著者|著書=著书|著文=著文|譯著=译著|遺著=遗著|巨著=巨著|力著=力著",
        "著錄=著录|昭著=昭著|卓著=卓著|著效=著效|角徵=角徵|瞭望=瞭望|瞭哨=瞭哨|姓於=姓於",
        "於先生=於先生|於小姐=於小姐|項鍊=项链|手鍊=手链|腳鍊=脚链|金鍊=金链|銀鍊=银链|鎖鍊=锁链",
        "鐵鍊=铁链|拉鍊=拉链|鍊條=链条|燻製=熏制|煙燻=烟熏|綑紮=捆扎|綑綁=捆绑",
    )
}
