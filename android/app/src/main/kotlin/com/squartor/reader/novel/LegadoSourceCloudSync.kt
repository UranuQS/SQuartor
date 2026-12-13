package com.squartor.reader.novel

import java.util.concurrent.ConcurrentHashMap
import org.json.JSONArray
import org.json.JSONObject

/**
 * Exports all installed Legado light-novel sources (preserving user-edited mirror URLs,
 * enabled flags, and custom order), repository subscriptions, saved login/session state,
 * and domain cookies for WebDAV cloud sync.
 */
internal fun LegadoSourceRepository.exportCloudSyncSnapshotImpl(): JSONObject {
    val root = JSONObject()
    val reposArr = JSONArray()
    _repoUrls.value.forEach { reposArr.put(it) }
    root.put("repoUrls", reposArr)

    val sourcesArr = JSONArray()
    _sources.value.forEach { sourcesArr.put(it.toPersistedJson()) }
    root.put("sources", sourcesArr)

    val loginStateObj = JSONObject()
    val headersObj = JSONObject()
    savedLoginHeaders.forEach { (k, v) -> if (v.isNotBlank()) headersObj.put(k, v) }
    val infosObj = JSONObject()
    savedLoginInfos.forEach { (srcUrl, map) ->
        if (map.isNotEmpty()) {
            val mObj = JSONObject()
            map.forEach { (fk, fv) -> mObj.put(fk, fv) }
            infosObj.put(srcUrl, mObj)
        }
    }
    val varsObj = JSONObject()
    sourceVariables.forEach { (k, v) -> if (v.isNotBlank()) varsObj.put(k, v) }
    val kvsObj = JSONObject()
    sourceKvStores.forEach { (srcUrl, map) ->
        if (map.isNotEmpty()) {
            val mObj = JSONObject()
            map.forEach { (fk, fv) -> mObj.put(fk, fv) }
            kvsObj.put(srcUrl, mObj)
        }
    }
    val redirectsObj = JSONObject()
    sourceUrlRedirects.forEach { (k, v) -> if (k.isNotBlank() && v.isNotBlank()) redirectsObj.put(k, v) }
    val webStorageObj = JSONObject()
    savedWebLocalStorage.forEach { (srcUrl, map) ->
        if (map.isNotEmpty()) {
            val mObj = JSONObject()
            map.forEach { (fk, fv) -> if (fk.isNotBlank() && fv.isNotEmpty()) mObj.put(fk, fv) }
            if (mObj.length() > 0) webStorageObj.put(srcUrl, mObj)
        }
    }
    loginStateObj.put("headers", headersObj)
    loginStateObj.put("infos", infosObj)
    loginStateObj.put("vars", varsObj)
    loginStateObj.put("kvs", kvsObj)
    loginStateObj.put("redirects", redirectsObj)
    loginStateObj.put("webStorage", webStorageObj)
    root.put("loginState", loginStateObj)

    root.put("cookies", cookieStore.exportCookiesJson())
    return root
}

/**
 * Restores Legado light-novel sources, repository subscriptions, saved login/session state,
 * and domain cookies downloaded from WebDAV cloud sync.
 */
internal fun LegadoSourceRepository.importCloudSyncSnapshotImpl(
    snapshot: JSONObject?,
    overwriteExisting: Boolean = true,
): Int {
    if (snapshot == null) return 0
    var changedCount = 0

    val reposArr = snapshot.optJSONArray("repoUrls")
    if (reposArr != null) {
        val mergedRepos = _repoUrls.value.toMutableList()
        var reposChanged = false
        for (i in 0 until reposArr.length()) {
            val u = reposArr.optString(i, "").trim()
            if (u.isNotEmpty() && !mergedRepos.contains(u)) {
                mergedRepos.add(u)
                reposChanged = true
                changedCount++
            }
        }
        if (reposChanged) {
            _repoUrls.value = mergedRepos
            persistRepoUrls(mergedRepos)
        }
    }

    var loginChanged = false
    val loginObj = snapshot.optJSONObject("loginState")
    if (loginObj != null) {
        val headersObj = loginObj.optJSONObject("headers")
        if (headersObj != null) {
            val ks = headersObj.keys()
            while (ks.hasNext()) {
                val k = ks.next()
                val v = headersObj.optString(k, "").trim()
                if (k.isNotBlank() && v.isNotEmpty() && (overwriteExisting || !savedLoginHeaders.containsKey(k))) {
                    if (savedLoginHeaders[k] != v) {
                        savedLoginHeaders[k] = v
                        loginChanged = true
                        changedCount++
                    }
                }
            }
        }
        val infosObj = loginObj.optJSONObject("infos")
        if (infosObj != null) {
            val ks = infosObj.keys()
            while (ks.hasNext()) {
                val srcUrl = ks.next()
                val mapObj = infosObj.optJSONObject(srcUrl) ?: continue
                val targetMap = savedLoginInfos.getOrPut(srcUrl) { ConcurrentHashMap() }
                val fks = mapObj.keys()
                while (fks.hasNext()) {
                    val fk = fks.next()
                    val fv = mapObj.optString(fk, "")
                    if (fk.isNotBlank() && (overwriteExisting || !targetMap.containsKey(fk))) {
                        if (targetMap[fk] != fv) {
                            targetMap[fk] = fv
                            loginChanged = true
                            changedCount++
                        }
                    }
                }
            }
        }
        val varsObj = loginObj.optJSONObject("vars")
        if (varsObj != null) {
            val ks = varsObj.keys()
            while (ks.hasNext()) {
                val srcUrl = ks.next()
                val v = varsObj.optString(srcUrl, "")
                if (srcUrl.isNotBlank() && v.isNotEmpty() && (overwriteExisting || !sourceVariables.containsKey(srcUrl))) {
                    if (sourceVariables[srcUrl] != v) {
                        sourceVariables[srcUrl] = v
                        loginChanged = true
                        changedCount++
                    }
                }
            }
        }
        val kvsObj = loginObj.optJSONObject("kvs")
        if (kvsObj != null) {
            val ks = kvsObj.keys()
            while (ks.hasNext()) {
                val srcUrl = ks.next()
                val mapObj = kvsObj.optJSONObject(srcUrl) ?: continue
                val targetMap = sourceKvStores.getOrPut(srcUrl) { ConcurrentHashMap() }
                val fks = mapObj.keys()
                while (fks.hasNext()) {
                    val fk = fks.next()
                    val fv = mapObj.optString(fk, "")
                    if (fk.isNotBlank() && (overwriteExisting || !targetMap.containsKey(fk))) {
                        if (targetMap[fk] != fv) {
                            targetMap[fk] = fv
                            loginChanged = true
                            changedCount++
                        }
                    }
                }
            }
        }
        val redirectsObj = loginObj.optJSONObject("redirects")
        if (redirectsObj != null) {
            val ks = redirectsObj.keys()
            while (ks.hasNext()) {
                val oldKey = ks.next()
                val newUrl = redirectsObj.optString(oldKey, "").trim()
                if (oldKey.isNotBlank() && newUrl.isNotBlank() && (overwriteExisting || !sourceUrlRedirects.containsKey(oldKey))) {
                    if (sourceUrlRedirects[oldKey] != newUrl) {
                        sourceUrlRedirects[oldKey] = newUrl
                        loginChanged = true
                        changedCount++
                    }
                }
            }
        }
        val webStorageObj = loginObj.optJSONObject("webStorage")
        if (webStorageObj != null) {
            val ks = webStorageObj.keys()
            while (ks.hasNext()) {
                val srcUrl = ks.next()
                val mapObj = webStorageObj.optJSONObject(srcUrl) ?: continue
                val targetMap = savedWebLocalStorage.getOrPut(srcUrl) { ConcurrentHashMap() }
                val fks = mapObj.keys()
                while (fks.hasNext()) {
                    val fk = fks.next()
                    val fv = mapObj.optString(fk, "")
                    if (fk.isNotBlank() && fv.isNotEmpty() && (overwriteExisting || !targetMap.containsKey(fk))) {
                        if (targetMap[fk] != fv) {
                            targetMap[fk] = fv
                            loginChanged = true
                            changedCount++
                        }
                    }
                }
            }
        }
    }
    val cookiesChanged = cookieStore.mergeCookiesJson(snapshot.optJSONArray("cookies"), overwriteExisting)
    changedCount += cookiesChanged
    if (loginChanged) {
        persistLoginState()
    }

    val sourcesArr = snapshot.optJSONArray("sources")
    if (sourcesArr != null && sourcesArr.length() > 0) {
        val merged = _sources.value.toMutableList()
        var sourcesChanged = false
        for (i in 0 until sourcesArr.length()) {
            val o = sourcesArr.optJSONObject(i) ?: continue
            val incoming = LegadoBookSource.fromJson(o) ?: continue
            val incomingCanon = LegadoSourceRepository.canonicalSourceKey(incoming.bookSourceUrl)
            val incomingSld = LegadoSourceRepository.extractRegistrableSld(incoming.bookSourceUrl)
            val existingIdx = merged.indexOfFirst { cur ->
                cur.bookSourceUrl == incoming.bookSourceUrl ||
                    (incomingCanon.isNotBlank() && LegadoSourceRepository.canonicalSourceKey(cur.bookSourceUrl) == incomingCanon) ||
                    (
                        incomingSld != null &&
                            LegadoSourceRepository.extractRegistrableSld(cur.bookSourceUrl) == incomingSld &&
                            cur.bookSourceName.trim().equals(incoming.bookSourceName.trim(), ignoreCase = true)
                        )
            }
            if (existingIdx >= 0) {
                if (overwriteExisting && merged[existingIdx] != incoming) {
                    merged[existingIdx] = incoming
                    sourcesChanged = true
                    changedCount++
                }
            } else {
                merged.add(incoming)
                sourcesChanged = true
                changedCount++
            }
        }
        if (sourcesChanged) {
            _sources.value = merged
            persistSources(merged)
            clearMemoryCaches()
        }
    } else if (loginChanged || cookiesChanged > 0) {
        clearMemoryCaches()
    }
    return changedCount
}
