package com.squartor.reader.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.CharacterNote
import com.squartor.reader.model.DictionaryLookupResult
import com.squartor.reader.model.ProcessTextAppOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Extensible local/plugin dictionary provider boundary (e.g. future MDX / StarDict adapters).
 */
interface DictionaryProvider {
    val id: String
    val name: String
    suspend fun lookup(word: String): String?
}

/**
 * Offline-first dictionary engine combining:
 * 1. User's per-book [CharacterNote] matches;
 * 2. Offline ICU Han-Latin pinyin transliteration (API 29+);
 * 3. Built-in Chinese literary / light-novel lexicon + pluggable [DictionaryProvider]s;
 * 4. First-appearance & occurrence count context inside the current book;
 * 5. System `ACTION_PROCESS_TEXT` external dictionary apps.
 */
object ReaderDictionaryEngine {

    private val providers = CopyOnWriteArrayList<DictionaryProvider>()

    fun registerProvider(provider: DictionaryProvider) {
        providers.removeAll { it.id == provider.id }
        providers.add(provider)
    }

    fun unregisterProvider(id: String) {
        providers.removeAll { it.id == id }
    }

    suspend fun lookup(
        context: Context,
        book: BookEntry,
        word: String,
        characterNotes: List<CharacterNote>,
    ): DictionaryLookupResult {
        val cleanWord = sanitizeLookupWord(word)
        if (cleanWord.isEmpty()) {
            return DictionaryLookupResult(
                word = "",
                pinyin = null,
                characterNote = null,
                builtInDefinition = null,
                bookContext = null,
                externalApps = emptyList(),
            )
        }

        val matchedCharacter = matchCharacterNote(cleanWord, characterNotes)
        val pinyin = resolveOfflinePinyin(cleanWord)

        var definition = lookupDirectBuiltInOrProvider(cleanWord)
        if (definition == null && cleanWord.length > 4) {
            definition = lookupSentenceKeywordFallback(cleanWord)
        }

        val bookContext = BookSearchAndGalleryEngine.findWordContextInBook(book, cleanWord)
        val externalApps = withContext(Dispatchers.IO) {
            queryProcessTextApps(context)
        }

        return DictionaryLookupResult(
            word = cleanWord,
            pinyin = pinyin,
            characterNote = matchedCharacter,
            builtInDefinition = definition,
            bookContext = bookContext,
            externalApps = externalApps,
        )
    }

    private suspend fun lookupDirectBuiltInOrProvider(word: String): String? {
        for (provider in providers) {
            val fromProvider = runCatching { provider.lookup(word) }.getOrNull()?.takeIf { it.isNotBlank() }
            if (fromProvider != null) return fromProvider
        }
        return lookupBuiltInLexicon(word)
    }

    internal suspend fun lookupSentenceKeywordFallback(cleanSentence: String): String? {
        if (cleanSentence.length <= 4) return null
        val found = ArrayList<Pair<String, String>>(3)
        val seenWords = HashSet<String>()
        var i = 0
        while (i < cleanSentence.length - 1 && found.size < 3) {
            var matchedTerm: String? = null
            var matchedDef: String? = null
            for (len in 4 downTo 2) {
                if (i + len > cleanSentence.length) continue
                val sub = cleanSentence.substring(i, i + len)
                if (sub.any { it.isWhitespace() }) continue
                val subDef = lookupDirectBuiltInOrProvider(sub)
                if (!subDef.isNullOrBlank()) {
                    matchedTerm = sub
                    matchedDef = subDef
                    break
                }
            }
            if (matchedTerm != null && matchedDef != null) {
                if (seenWords.add(matchedTerm)) {
                    found.add(matchedTerm to matchedDef)
                }
                i += matchedTerm.length
            } else {
                i++
            }
        }
        if (found.isEmpty()) return null
        return found.joinToString("\n") { (term, def) -> "【$term】$def" }
    }

    fun launchProcessTextApp(
        context: Context,
        app: ProcessTextAppOption,
        word: String,
    ): Boolean {
        val cleanWord = word.trim()
        if (cleanWord.isEmpty() || app.packageName.isBlank() || app.activityName.isBlank()) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_PROCESS_TEXT).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_PROCESS_TEXT, cleanWord)
                putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
                setClassName(app.packageName, app.activityName)
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    internal fun queryProcessTextApps(context: Context): List<ProcessTextAppOption> {
        return runCatching {
            val pm = context.packageManager ?: return emptyList()
            val queryIntent = Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    queryIntent,
                    android.content.pm.PackageManager.ResolveInfoFlags.of(0L),
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(queryIntent, 0)
            }
            resolved.mapNotNull { info ->
                val act = info.activityInfo ?: return@mapNotNull null
                if (act.packageName == context.packageName) return@mapNotNull null
                val label = info.loadLabel(pm).toString().trim().takeUnless { it.isEmpty() }
                    ?: act.packageName
                ProcessTextAppOption(
                    packageName = act.packageName,
                    activityName = act.name,
                    label = label,
                )
            }.distinctBy { "${it.packageName}/${it.activityName}" }
        }.getOrElse { emptyList() }
    }

    internal fun matchCharacterNote(
        cleanWord: String,
        notes: List<CharacterNote>,
    ): CharacterNote? {
        if (notes.isEmpty()) return null
        notes.firstOrNull { it.name.trim().equals(cleanWord, ignoreCase = true) }?.let { return it }
        if (cleanWord.length >= 2) {
            notes.firstOrNull {
                val n = it.name.trim()
                n.isNotEmpty() && (n.contains(cleanWord, ignoreCase = true) || cleanWord.contains(n, ignoreCase = true))
            }?.let { return it }
        }
        return null
    }

    internal fun resolveOfflinePinyin(word: String): String? {
        if (word.none { it.code in 0x4E00..0x9FFF }) return null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val transliterator = android.icu.text.Transliterator.getInstance("Han-Latin")
            transliterator.transliterate(word).trim().takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    internal fun sanitizeLookupWord(raw: String): String {
        val trimChars = charArrayOf(
            ' ', '\t', '\n', '\r', '\u3000', '\u00A0',
            '。', '，', '、', '；', '：', '！', '？', '…', '—',
            '“', '”', '‘', '’', '「', '」', '『', '』', '《', '》', '（', '）', '【', '】',
            '.', ',', ';', ':', '!', '?', '"', '\'', '(', ')', '[', ']',
        )
        return raw.trim(*trimChars)
    }

    internal fun lookupBuiltInLexicon(word: String): String? =
        builtInLiteraryLexicon[word] ?: builtInLiteraryLexicon[word.lowercase()]

    private val builtInLiteraryLexicon: Map<String, String> = mapOf(
        // 轻小说 / 青春文学常见词
        "青梅竹马" to "自幼相识、一同成长的伙伴，常见于青春与恋爱叙事中的情感纽带。",
        "败犬" to "在恋爱竞争或角逐中未能胜出的一方（源自日本轻小说与ACG文化用语）。",
        "傲娇" to "内心害羞或关切却在言行上故意表现得冷淡、强硬的性格特征。",
        "修罗场" to "多方情感或立场正面冲突、气氛紧绷难以收场的局面。",
        "羁绊" to "人与人之间难以割舍的深厚情谊、联系或牵挂。",
        "电波" to "思想或感受难以被常人理解，或仅与特定对象产生共鸣的状态。",
        "伏笔" to "叙事中预先埋下的暗示或线索，用以呼应后续情节揭示。",
        "救赎" to "从困境、痛苦或罪疚中被拯救并获得精神解脱。",
        "执念" to "对特定人、事、愿望长久且难以放下的强烈执着。",
        "宿命" to "仿佛命中注定、难以抗拒的命运安排。",
        "契约" to "双方或多方约定彼此权利与义务的正式协定或誓约。",
        "共鸣" to "情感、思想或频率彼此呼应而产生深刻认同。",
        "悖论" to "表面看似自相矛盾，实则蕴含深层逻辑或哲理的命题。",
        "彼岸" to "河流或海的对岸；引申为理想境界、远方或来世。",
        "邂逅" to "不期而遇、偶然却令人难忘的相逢。",
        "重逢" to "分别之后再次相见。",
        "诀别" to "郑重而可能再难相见的告别。",
        "背叛" to "违背信任、誓言或立场而倒向对立面。",
        "宽恕" to "原谅他人的过错而不再追究。",
        "怜悯" to "对处于苦难或弱势者怀有的同情与慈悲之心。",
        // 高频文学描写词汇与意象
        "须臾" to "极短的时间；片刻之间。",
        "刹那" to "极短促的一瞬间（佛教时间单位，一弹指有数十刹那）。",
        "苍穹" to "苍茫辽阔的天空。",
        "星辰" to "星的总称；夜空中闪烁的繁星。",
        "归途" to "返回故乡、住所或原本所属之处的路途。",
        "余晖" to "傍晚落日照耀留下的光辉，亦喻残留的光彩。",
        "涟漪" to "水面被微风或外物触动泛起的细小波纹，常喻心绪微动。",
        "踌躇" to "犹豫不决、反复思量而停步不前；亦有从容得志之意。",
        "彷徨" to "徘徊走动，心神不宁、不知何去何从。",
        "唏嘘" to "哭泣后不由自主地抽噎；叹息感慨。",
        "寥落" to "稀疏冷落，少人问津或零星散布。",
        "婆娑" to "盘旋舞动的样子；枝叶摇曳或眼泪欲滴之态。",
        "旖旎" to "柔和美好、风光绚丽或情意缠绵动人。",
        "斑驳" to "多种色彩或光影交错杂陈的样子（如斑驳的树影）。",
        "沧桑" to "比喻世事变化极大（源自「沧海桑田」）。",
        "氤氲" to "烟气、云雾或气息浓郁弥漫、柔和交融的样子。",
        "婉转" to "言辞温和曲折；歌声或线条抑扬动听、柔和曲折。",
        "隽永" to "（言辞、诗文、韵味等）意味深长，耐人寻味。",
        "怅然" to "因失意、怀念或遗憾而若有所失的样子。",
        "凛冽" to "刺骨地寒冷，亦形容神情态度严肃冷峻。",
        "澄澈" to "清澈透明，常形容水、天空或心境纯明。",
        "缥缈" to "隐隐约约、若有若无，仿佛在云雾之中。",
        "朦胧" to "光线微弱不明或景物模糊不清；意识半醒半睡。",
        "缱绻" to "情意深厚绵长、难分难舍。",
        "羁旅" to "长期旅居外地、漂泊异乡。",
        "飘零" to "花叶等随风飘散凋零；比喻身世漂泊无依。",
        "萧瑟" to "形容秋风吹拂树木的声音，或凄凉冷落的景象。",
        "凛然" to "严肃可敬或令人敬畏的样子（如大义凛然）。",
        "缄默" to "闭口不言、保持沉默。",
        "倾颓" to "倾斜倒塌；势态衰落败坏。",
        "荒诞" to "极不近情理、离奇古怪而脱离现实。",
        "虚无" to "空虚无有；极度空洞虚幻的感受。",
        "宿愿" to "长久以来心中所怀的愿望。",
        "执拗" to "固执任性，不肯轻易改变主意。",
        "惘然" to "失意茫然、心里好像失去了什么的样子。",
        "依稀" to "仿佛、隐约模糊（常用于回忆或远望）。",
        "恍惚" to "神志不清、迷离不定，或隐约似真似幻。",
        "宛若" to "好像、仿佛，宛如。",
        "良久" to "过了好一会儿、相当长的时间。",
        "顿悟" to "猛然醒悟、忽然彻底理解。",
        "释然" to "疑虑、痛楚或心结消除后感到轻松宽慰。",
        "笃定" to "十分确定、毫不动摇、沉着自信。",
        "淡漠" to "冷淡漠然、缺乏热情或关切。",
        "冷冽" to "寒冷清冽；语气或目光冷峻。",
        "炽热" to "极热；情感极其热烈真挚。",
        "虔诚" to "恭敬而充满诚意、心怀敬畏。",
        "孤寂" to "孤独寂寞。",
        "寂寥" to "寂静空旷、清冷凄清。",
        "萧条" to "寂寞冷落；经济或景象衰微不景气。",
        "喧嚣" to "声音杂乱吵闹；热闹嘈杂。",
        "静谧" to "安静宁谧、没有声响。",
        "沉沦" to "陷入罪恶、痛苦或消沉境地而不能自拔。",
        "湮灭" to "埋没消灭、彻底消失不留痕迹。",
        "绽放" to "花朵开放；喻光彩、笑容或生命力充分展现。",
        "慨叹" to "有所感触而深沉叹息。",
        "慨然" to "情绪激昂、毫爽大方或感慨的样子。",
        "决绝" to "态度坚决果断、毫不留情或绝不回头。",
        // 经典四字成语
        "孤注一掷" to "把全部赌注一次押上；比喻在危急时刻竭尽全力冒险一搏。",
        "不期而遇" to "没有事先约定而意外相遇。",
        "似曾相识" to "好像曾经见过；对眼前的人、景、事有熟悉感。",
        "心照不宣" to "彼此心里都明白，不必用言语说破。",
        "耐人寻味" to "意味深长，值得仔细体会与回味。",
        "峰回路转" to "山路随着山峰回环转折；比喻事情经历挫折后出现新转机。",
        "弦外之音" to "言辞之外隐含的真正意思或深意。",
        "沧海桑田" to "大海变成农田，农田变成大海；比喻世事变迁巨大。",
        "白驹过隙" to "小白马在细小缝隙前一闪而过；形容时间过得极快。",
        "镜花水月" to "镜中之花、水中之月；比喻虚幻空灵、看得见却摸不着的事物。",
        "黄粱一梦" to "喻荣华富贵或虚妄的幻想如梦一场，转眼即空。",
        "物是人非" to "景物依旧存在，而故人已不在或已改变；怀旧感伤之词。",
        "刻骨铭心" to "铭刻在骨头上、记在心里；形容记忆极深、永志不忘。",
        "耿耿于怀" to "心里始终牵挂着、放不下（多指遗憾、不满或心事）。",
        "矢志不渝" to "立下誓言，志向永不改变。",
        "若即若离" to "好像靠近又好像疏远；形容关系或态度模棱两可、难以捉摸。",
        "若隐若现" to "好像隐藏又好像显现，隐隐约约看不真切。",
        "半推半就" to "一面推辞、一面又有些愿意或顺从。",
        "欲言又止" to "想要说话却又停住，形容有顾虑或难言之隐。",
        "言不由衷" to "话不是从内心发出来的，即心口不一。",
        "口是心非" to "嘴上说的和心里想的完全不一致。",
        "自作多情" to "单方面以为对方对自己有好感或特殊心意。",
        "一厢情愿" to "单方面一味意愿如此，并未考虑对方是否同意。",
        "义无反顾" to "为了正义或既定目标勇往直前，绝不退缩回头。",
        "孤芳自赏" to "比喻自命清高、自我欣赏。",
        "形单影只" to "只有自己的形体和影子；形容极度孤独、没有伴侣。",
        "相濡以沫" to "泉水干涸时鱼儿互相吐沫湿润对方；比喻困境中相互扶持。",
        "渐行渐远" to "随着时间或距离推移，彼此越来越疏远。",
        "念念不忘" to "心里时刻思念记挂，一直无法忘怀。",
        "戛然而止" to "形容声音（或事情、故事）突然中止。",
        "荡气回肠" to "形容文章、乐曲或故事极其感人，令人心情激荡。",
        "风起云涌" to "大风刮起、乌云涌现；比喻事物迅速兴起、声势浩大。",
        "暗流涌动" to "表面平静，暗中却在酝酿激烈的变动或冲突。",
        "剑拔弩张" to "剑已拔出、弓已张开；形容形势紧张或双方对立一触即发。",
        "危在旦夕" to "危险就在早晚之间，形容情况万分危急。",
        "千钧一发" to "一根头发系着千钧重物；比喻情况极其危急。",
        "破釜沉舟" to "砸破铁锅、凿沉渡船；比喻下定必胜决心、不留后路。",
        "背水一战" to "背靠大河布阵决战；比喻处于绝境中奋力一搏。",
        "绝处逢生" to "在走投无路的绝境中意外找到生路。",
        "柳暗花明" to "在困境迷茫中忽然出现希望与转机（源自陆游诗句）。",
        "水落石出" to "水位落下石头露出；比喻事情真相最终彻底显露。",
        "真相大白" to "事情的真实情况完全清楚地暴露出来。",
        "恍然大悟" to "一下子彻底明白过来。",
        "不寒而栗" to "不冷却浑身发抖；形容极度恐惧。",
        "百感交集" to "各种复杂的感想与情绪同时涌上心头。",
        "五味杂陈" to "多种滋味混杂在一起；形容内心情绪极其复杂。",
        "不可思议" to "无法用常理想象和理解。",
        "无微不至" to "照顾或考虑得极其细微周到，没有一处遗漏。",
        "从容不迫" to "态度镇定舒缓，一点也不慌张急迫。",
        "不动声色" to "在紧急或意外情况下保持神态、语气不变。",
        "若无其事" to "好像没有发生什么事一样（形容镇定或刻意掩饰）。",
        "镇定自若" to "面对危急或突变依然沉着镇静、神态如常。",
        "手足无措" to "手和脚都不知道放在哪里；形容惊慌窘迫不知怎么办。",
        "不知所措" to "不知道该怎么办才好。",
        "鸦雀无声" to "形容非常安静，连乌鸦和麻雀的声音都没有。",
        "万籁俱寂" to "自然界一切声响都静了下来，形容极度寂静。",
        "微不足道" to "微小得不值一提。",
        "举足轻重" to "只要脚稍一移动就会影响全局；形容地位或作用极为关键。",
        "不可或缺" to "非常重要，一点也不能缺少。",
        "独一无二" to "没有相同的或可以相比的。",
        "淋漓尽致" to "形容文章、谈话或情感表达得十分充分透彻。",
        "栩栩如生" to "形容艺术形象或描写非常逼真，好像活的一样。",
        "历历在目" to "远方景物或往事清清楚楚地浮现在眼前。",
        "记忆犹新" to "过去的事至今依然清晰地留在记忆里，就像刚发生一样。",
        "流连忘返" to "沉醉于美景或美好事物中而舍不得离开。",
    )
}
