package com.squartor.reader.comic

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class VeneraRepoIndexEntry(
    val name: String,
    val url: String?,
    val filename: String?,
    val version: String,
    val description: String = "",
    val resolvedScriptUrl: String,
    val repoUrl: String,
)

@Immutable
data class VeneraSettingOption(
    val value: String,
    val text: String,
)

@Immutable
data class VeneraSourceSettingItem(
    val key: String,
    val title: String,
    val type: String, // "select" | "switch" | "input" | "callback"
    val options: List<VeneraSettingOption> = emptyList(),
    val defaultValue: String = "",
    val validator: String? = null,
    val buttonText: String = "",
)

@Immutable
data class VeneraSearchOptionGroup(
    val label: String,
    val type: String = "select", // "select" | "multi-select" | "dropdown"
    val options: List<VeneraSettingOption> = emptyList(),
    val defaultValue: String? = null,
)

@Immutable
data class VeneraExplorePageMeta(
    val title: String,
    val type: String = "multiPageComicList",
)

@Immutable
data class VeneraSourceRecord(
    val key: String,
    val name: String,
    val version: String = "1.0.0",
    val minAppVersion: String = "1.0.0",
    val updateUrl: String = "",
    val repoUrl: String = "",
    val description: String = "",
    val enabled: Boolean = true,
    val scriptFileName: String = "",
    val hasSearch: Boolean = true,
    val hasComments: Boolean = false,
    val idMatch: String? = null,
    val linkDomains: List<String> = emptyList(),
    val hasAccount: Boolean = false,
    val hasPasswordLogin: Boolean = false,
    val hasWebviewLogin: Boolean = false,
    val webviewLoginUrl: String = "",
    val hasCookieLogin: Boolean = false,
    val cookieLoginFields: List<String> = emptyList(),
    val registerWebsite: String? = null,
    val isLoggedIn: Boolean = false,
    val loggedInUsername: String = "",
    val settingsSchema: List<VeneraSourceSettingItem> = emptyList(),
    val searchOptions: List<VeneraSearchOptionGroup> = emptyList(),
    val explorePages: List<VeneraExplorePageMeta> = emptyList(),
    val installedAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("key", key)
        put("name", name)
        put("version", version)
        put("minAppVersion", minAppVersion)
        put("updateUrl", updateUrl)
        put("repoUrl", repoUrl)
        put("description", description)
        put("enabled", enabled)
        put("scriptFileName", scriptFileName)
        put("hasSearch", hasSearch)
        put("hasComments", hasComments)
        put("idMatch", idMatch ?: JSONObject.NULL)
        put("linkDomains", JSONArray(linkDomains))
        put("hasAccount", hasAccount)
        put("hasPasswordLogin", hasPasswordLogin)
        put("hasWebviewLogin", hasWebviewLogin)
        put("webviewLoginUrl", webviewLoginUrl)
        put("hasCookieLogin", hasCookieLogin)
        put("cookieLoginFields", JSONArray(cookieLoginFields))
        put("registerWebsite", registerWebsite ?: JSONObject.NULL)
        put("isLoggedIn", isLoggedIn)
        put("loggedInUsername", loggedInUsername)
        put("installedAtMillis", installedAtMillis)
        put("updatedAtMillis", updatedAtMillis)
        put("settingsSchema", JSONArray().apply {
            settingsSchema.forEach { item ->
                put(JSONObject().apply {
                    put("key", item.key)
                    put("title", item.title)
                    put("type", item.type)
                    put("defaultValue", item.defaultValue)
                    put("validator", item.validator ?: JSONObject.NULL)
                    put("buttonText", item.buttonText)
                    put("options", JSONArray().apply {
                        item.options.forEach { opt ->
                            put(JSONObject().apply {
                                put("value", opt.value)
                                put("text", opt.text)
                            })
                        }
                    })
                })
            }
        })
        put("searchOptions", JSONArray().apply {
            searchOptions.forEach { grp ->
                put(JSONObject().apply {
                    put("label", grp.label)
                    put("type", grp.type)
                    put("defaultValue", grp.defaultValue ?: JSONObject.NULL)
                    put("options", JSONArray().apply {
                        grp.options.forEach { opt ->
                            put(JSONObject().apply {
                                put("value", opt.value)
                                put("text", opt.text)
                            })
                        }
                    })
                })
            }
        })
        put("explorePages", JSONArray().apply {
            explorePages.forEach { ep ->
                put(JSONObject().apply {
                    put("title", ep.title)
                    put("type", ep.type)
                })
            }
        })
    }

    companion object {
        fun fromJson(obj: JSONObject): VeneraSourceRecord {
            val cookieFieldsArr = obj.optJSONArray("cookieLoginFields")
            val cookieFields = buildList {
                if (cookieFieldsArr != null) {
                    for (i in 0 until cookieFieldsArr.length()) {
                        val s = cookieFieldsArr.optString(i, "")
                        if (s.isNotEmpty()) add(s)
                    }
                }
            }
            val settingsArr = obj.optJSONArray("settingsSchema")
            val settings = buildList {
                if (settingsArr != null) {
                    for (i in 0 until settingsArr.length()) {
                        val o = settingsArr.optJSONObject(i) ?: continue
                        val optsArr = o.optJSONArray("options")
                        val opts = buildList {
                            if (optsArr != null) {
                                for (j in 0 until optsArr.length()) {
                                    val oo = optsArr.optJSONObject(j) ?: continue
                                    add(
                                        VeneraSettingOption(
                                            value = oo.optString("value", ""),
                                            text = oo.optString("text", oo.optString("value", "")),
                                        ),
                                    )
                                }
                            }
                        }
                        add(
                            VeneraSourceSettingItem(
                                key = o.optString("key", ""),
                                title = o.optString("title", o.optString("key", "")),
                                type = o.optString("type", "input"),
                                options = opts,
                                defaultValue = o.optString("defaultValue", ""),
                                validator = o.optString("validator").takeIf { it.isNotEmpty() && !o.isNull("validator") },
                                buttonText = o.optString("buttonText", ""),
                            ),
                        )
                    }
                }
            }
            val searchOptsArr = obj.optJSONArray("searchOptions")
            val searchOpts = buildList {
                if (searchOptsArr != null) {
                    for (i in 0 until searchOptsArr.length()) {
                        val o = searchOptsArr.optJSONObject(i) ?: continue
                        val optsArr = o.optJSONArray("options")
                        val opts = buildList {
                            if (optsArr != null) {
                                for (j in 0 until optsArr.length()) {
                                    val oo = optsArr.optJSONObject(j) ?: continue
                                    add(
                                        VeneraSettingOption(
                                            value = oo.optString("value", ""),
                                            text = oo.optString("text", oo.optString("value", "")),
                                        ),
                                    )
                                }
                            }
                        }
                        add(
                            VeneraSearchOptionGroup(
                                label = o.optString("label", ""),
                                type = o.optString("type", "select"),
                                options = opts,
                                defaultValue = o.optString("defaultValue").takeIf { !o.isNull("defaultValue") },
                            ),
                        )
                    }
                }
            }
            val exploreArr = obj.optJSONArray("explorePages")
            val exploreList = buildList {
                if (exploreArr != null) {
                    for (i in 0 until exploreArr.length()) {
                        val o = exploreArr.optJSONObject(i) ?: continue
                        val t = o.optString("title", "").trim()
                        if (t.isNotEmpty()) {
                            add(
                                VeneraExplorePageMeta(
                                    title = t,
                                    type = o.optString("type", "multiPageComicList"),
                                ),
                            )
                        }
                    }
                }
            }
            val linkDomainsArr = obj.optJSONArray("linkDomains")
            val linkDomainsList = buildList {
                if (linkDomainsArr != null) {
                    for (i in 0 until linkDomainsArr.length()) {
                        val s = linkDomainsArr.optString(i, "").trim()
                        if (s.isNotEmpty()) add(s)
                    }
                }
            }
            return VeneraSourceRecord(
                key = obj.optString("key", ""),
                name = obj.optString("name", ""),
                version = obj.optString("version", "1.0.0"),
                minAppVersion = obj.optString("minAppVersion", "1.0.0"),
                updateUrl = obj.optString("updateUrl", ""),
                repoUrl = obj.optString("repoUrl", ""),
                description = obj.optString("description", ""),
                enabled = obj.optBoolean("enabled", true),
                scriptFileName = obj.optString("scriptFileName", ""),
                hasSearch = obj.optBoolean("hasSearch", true),
                hasComments = obj.optBoolean("hasComments", false),
                idMatch = obj.optString("idMatch").takeIf { it.isNotEmpty() && !obj.isNull("idMatch") },
                linkDomains = linkDomainsList,
                hasAccount = obj.optBoolean("hasAccount", false),
                hasPasswordLogin = obj.optBoolean("hasPasswordLogin", false),
                hasWebviewLogin = obj.optBoolean("hasWebviewLogin", false),
                webviewLoginUrl = obj.optString("webviewLoginUrl", ""),
                hasCookieLogin = obj.optBoolean("hasCookieLogin", false),
                cookieLoginFields = cookieFields,
                registerWebsite = obj.optString("registerWebsite").takeIf { it.isNotEmpty() && !obj.isNull("registerWebsite") },
                isLoggedIn = obj.optBoolean("isLoggedIn", false),
                loggedInUsername = obj.optString("loggedInUsername", ""),
                settingsSchema = settings,
                searchOptions = searchOpts,
                explorePages = exploreList,
                installedAtMillis = obj.optLong("installedAtMillis", 0L),
                updatedAtMillis = obj.optLong("updatedAtMillis", 0L),
            )
        }
    }
}

@Immutable
data class VeneraComicSummary(
    val sourceKey: String,
    val sourceName: String,
    val id: String,
    val title: String,
    val subtitle: String = "",
    val cover: String = "",
    val tags: List<String> = emptyList(),
    val description: String = "",
    val maxPage: Int? = null,
    val language: String? = null,
    val stars: Double? = null,
)

@Immutable
data class VeneraComicChapter(
    val id: String,
    val title: String,
    val index: Int,
)

@Immutable
data class VeneraComicDetails(
    val sourceKey: String,
    val sourceName: String,
    val id: String,
    val title: String,
    val subtitle: String = "",
    val cover: String = "",
    val description: String = "",
    val tags: Map<String, List<String>> = emptyMap(),
    val chapters: List<VeneraComicChapter> = emptyList(),
    val uploader: String? = null,
    val updateTime: String? = null,
    val stars: Double? = null,
    val url: String? = null,
    val subId: String? = null,
)

@Immutable
data class VeneraSearchResult(
    val sourceKey: String,
    val comics: List<VeneraComicSummary>,
    val maxPage: Int? = null,
    val nextToken: String? = null,
    val error: String? = null,
)

@Immutable
data class VeneraTagAction(
    val action: String, // "category" | "search"
    val keyword: String,
    val param: String? = null,
)

@Immutable
data class VeneraCategoryItem(
    val label: String,
    val displayLabel: String = label,
    val param: String? = null,
    val itemType: String = "category", // "category" | "search" | "ranking" | "explore"
)

@Immutable
data class VeneraCategoryPart(
    val name: String,
    val itemType: String = "category",
    val items: List<VeneraCategoryItem> = emptyList(),
)

@Immutable
data class VeneraCategoryOptionGroup(
    val options: List<VeneraSettingOption> = emptyList(),
    val showWhen: List<String> = emptyList(),
    val notShowWhen: List<String> = emptyList(),
) {
    fun isVisibleFor(category: String): Boolean {
        if (notShowWhen.isNotEmpty() && notShowWhen.any { it == category }) return false
        if (showWhen.isNotEmpty() && showWhen.none { it == category }) return false
        return true
    }
}

@Immutable
data class VeneraCategorySchema(
    val sourceKey: String,
    val title: String = "",
    val supportsCategory: Boolean = false,
    val parts: List<VeneraCategoryPart> = emptyList(),
    val optionGroups: List<VeneraCategoryOptionGroup> = emptyList(),
    val supportsDedicatedRanking: Boolean = false,
    val rankingOptions: List<VeneraSettingOption> = emptyList(),
) {
    fun activeOptionGroupsFor(category: String): List<VeneraCategoryOptionGroup> =
        optionGroups.filter { it.options.isNotEmpty() && it.isVisibleFor(category) }
}

@Immutable
data class VeneraComicComment(
    val id: String,
    val userName: String,
    val avatar: String? = null,
    val content: String,
    val time: String? = null,
    val replyCount: Int? = null,
    val score: Int? = null,
)

@Immutable
data class VeneraCommentsResult(
    val comments: List<VeneraComicComment>,
    val maxPage: Int? = null,
    val error: String? = null,
    val supported: Boolean = true,
)

@Immutable
data class VeneraImageLoadConfig(
    val url: String,
    val method: String = "GET",
    val headers: Map<String, String> = emptyMap(),
    val bodyBase64: String? = null,
    val modifyImageScript: String? = null,
    val onResponseCallbackId: String? = null,
)

@Immutable
data class RemoteComicMeta(
    val sourceKey: String,
    val sourceName: String,
    val comicId: String,
    val coverUrl: String = "",
    val comicUrl: String? = null,
    val description: String = "",
    val tags: List<String> = emptyList(),
    val lastSyncedAtMillis: Long = System.currentTimeMillis(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("sourceKey", sourceKey)
        put("sourceName", sourceName)
        put("comicId", comicId)
        put("coverUrl", coverUrl)
        put("comicUrl", comicUrl ?: JSONObject.NULL)
        put("description", description)
        put("tags", JSONArray(tags))
        put("lastSyncedAtMillis", lastSyncedAtMillis)
    }

    companion object {
        fun fromJson(obj: JSONObject?): RemoteComicMeta? {
            if (obj == null) return null
            val sourceKey = obj.optString("sourceKey", "").trim()
            val comicId = obj.optString("comicId", "").trim()
            if (sourceKey.isEmpty() || comicId.isEmpty()) return null
            val tagsArr = obj.optJSONArray("tags")
            val tags = buildList {
                if (tagsArr != null) {
                    for (i in 0 until tagsArr.length()) {
                        val s = tagsArr.optString(i, "")
                        if (s.isNotEmpty()) add(s)
                    }
                }
            }
            return RemoteComicMeta(
                sourceKey = sourceKey,
                sourceName = obj.optString("sourceName", sourceKey),
                comicId = comicId,
                coverUrl = obj.optString("coverUrl", ""),
                comicUrl = obj.optString("comicUrl").takeIf { it.isNotEmpty() && !obj.isNull("comicUrl") },
                description = obj.optString("description", ""),
                tags = tags,
                lastSyncedAtMillis = obj.optLong("lastSyncedAtMillis", 0L),
            )
        }
    }
}
