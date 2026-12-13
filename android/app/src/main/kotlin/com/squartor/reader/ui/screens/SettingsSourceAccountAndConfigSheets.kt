package com.squartor.reader.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.squartor.reader.comic.VeneraSourceRecord
import com.squartor.reader.comic.VeneraSourceRepository
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.InWindowVitroBottomSheet
import com.squartor.reader.ui.glass.Ios27GlassToggle
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.glassPressable
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun VeneraSourceSettingsSheet(
    visible: Boolean,
    source: VeneraSourceRecord?,
    repo: VeneraSourceRepository,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val isDark = !palette.isLight
    val accent = if (palette.isLight) palette.primary else palette.primarySoft
    val fieldBg = if (palette.isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.09f)
    val neutralOrbBg = if (palette.isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.10f)

    InWindowVitroBottomSheet(
        visible = visible && source != null,
        onDismissRequest = onDismiss,
        palette = palette,
        backdrop = backdrop,
        zIndex = 70f,
        bottomPadding = 12.dp,
        showGrabber = true,
        horizontalPadding = 18.dp,
        verticalPadding = 14.dp,
        preferOpaqueIosSheet = false,
    ) {
        val target = source ?: return@InWindowVitroBottomSheet
        val savedValues = remember(target.key) {
            mutableStateMapOf<String, Any?>().apply {
                putAll(repo.loadSourceSettings(target.key))
            }
        }
        var callbackStatus by remember(target.key) { mutableStateOf<String?>(null) }
        val optionProbeRttMs = remember(target.key) { mutableStateMapOf<String, Long?>() }
        val optionProbingKeys = remember(target.key) { mutableStateMapOf<String, Boolean>() }
        val domainProbeRttMs = remember(target.key) { mutableStateMapOf<String, Long?>() }
        var domainProbing by remember(target.key) { mutableStateOf(false) }

        // Apple iOS 26 3-segment Sheet Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(34.dp)
                    .glassPressable(
                        onClick = onDismiss,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = isDark,
                    )
                    .clip(CircleShape)
                    .background(neutralOrbBg),
            ) {
                Icon(Icons.Rounded.Close, "关闭", tint = palette.text, modifier = Modifier.size(16.dp))
            }
            Text(
                text = "${target.name} · 源设置",
                color = palette.text,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        val settingsPowerSave = LocalPowerSaveMode.current
        val settingsScrollState = rememberScrollState()
        val settingsOverscrollMod = Modifier.shelfTanhVerticalOverscroll(powerSave = settingsPowerSave)
        CompositionLocalProvider(LocalOverscrollFactory provides null) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .then(settingsOverscrollMod)
                .verticalScroll(settingsScrollState)
                .padding(top = 2.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            target.settingsSchema.forEach { item ->
                when (item.type) {
                    "switch" -> {
                        val cur = (savedValues[item.key] as? Boolean)
                            ?: (savedValues[item.key]?.toString()?.equals("true", ignoreCase = true))
                            ?: item.defaultValue.equals("true", ignoreCase = true)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = item.title,
                                color = palette.text,
                                fontSize = 13.5.sp,
                                modifier = Modifier.weight(1f),
                            )
                            Ios27GlassToggle(
                                checked = cur,
                                onCheckedChange = { next ->
                                    savedValues[item.key] = next
                                    repo.saveSourceSetting(target.key, item.key, next)
                                },
                                palette = rememberSettingsAccentPalette(palette),
                            )
                        }
                    }

                    "select" -> {
                        val cur = savedValues[item.key]?.toString() ?: item.defaultValue
                        val visibleOpts = item.options.take(5)
                        val selectedIdx = visibleOpts.indexOfFirst { it.value == cur }.coerceAtLeast(0)
                        val thumbFrac by animateFloatAsState(
                            targetValue = selectedIdx.toFloat(),
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
                            label = "srcSettingSegSlide_${item.key}",
                        )
                        val segThumbBg = if (isDark) accent.copy(alpha = 0.24f) else accent.copy(alpha = 0.16f)
                        val probeTargets = remember(visibleOpts) {
                            visibleOpts.mapNotNull { opt ->
                                val probeUrl = com.squartor.reader.comic.VeneraHttpClient.extractProbeUrl(opt.value)
                                    ?: com.squartor.reader.comic.VeneraHttpClient.extractProbeUrl(opt.text)
                                probeUrl?.let { opt.value to it }
                            }
                        }
                        val isProbingThis = optionProbingKeys[item.key] == true
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(text = item.title, color = palette.muted, fontSize = 12.5.sp)
                                if (probeTargets.size >= 2) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(accent.copy(alpha = if (isDark) 0.18f else 0.12f))
                                            .clickable(enabled = !isProbingThis) {
                                                optionProbingKeys[item.key] = true
                                                scope.launch {
                                                    try {
                                                        val results = coroutineScope {
                                                            probeTargets.map { (optVal, probeUrl) ->
                                                                async {
                                                                    optVal to repo.probeEndpointLatencyMs(probeUrl)
                                                                }
                                                            }.awaitAll()
                                                        }
                                                        results.forEach { (optVal, ms) ->
                                                            optionProbeRttMs["${item.key}::$optVal"] = ms
                                                        }
                                                        val best = results
                                                            .filter { it.second != null }
                                                            .minByOrNull { it.second!! }
                                                        if (best != null && best.first != cur) {
                                                            savedValues[item.key] = best.first
                                                            repo.saveSourceSetting(target.key, item.key, best.first)
                                                            callbackStatus = "已切换最快线路 (${best.second}ms)"
                                                        }
                                                    } finally {
                                                        optionProbingKeys[item.key] = false
                                                    }
                                                }
                                            }
                                            .padding(horizontal = 9.dp, vertical = 3.dp),
                                    ) {
                                        Text(
                                            text = if (isProbingThis) "测速中…" else "一键测速选优",
                                            color = accent,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                            if (visibleOpts.isNotEmpty()) {
                                BoxWithConstraints(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(36.dp)
                                        .clip(CircleShape)
                                        .background(fieldBg)
                                        .padding(3.dp),
                                ) {
                                    val cellW = maxWidth / visibleOpts.size.toFloat()
                                    Box(
                                        modifier = Modifier
                                            .width(cellW)
                                            .fillMaxHeight()
                                            .graphicsLayer {
                                                translationX = cellW.toPx() * thumbFrac
                                            }
                                            .clip(CircleShape)
                                            .background(segThumbBg),
                                    )
                                    Row(modifier = Modifier.fillMaxSize()) {
                                        visibleOpts.forEach { opt ->
                                            val selected = cur == opt.value
                                            val probeKey = "${item.key}::${opt.value}"
                                            val hasProbe = optionProbeRttMs.containsKey(probeKey)
                                            val rttMs = optionProbeRttMs[probeKey]
                                            val optLabel = if (hasProbe) {
                                                if (rttMs != null) "${opt.text} ${rttMs}ms" else "${opt.text} ×"
                                            } else {
                                                opt.text
                                            }
                                            val labelColor by animateColorAsState(
                                                targetValue = if (selected) accent else palette.text,
                                                animationSpec = tween(durationMillis = 160),
                                                label = "srcSettingSegText_${item.key}_${opt.value}",
                                            )
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .clip(CircleShape)
                                                    .clickable(
                                                        interactionSource = remember { MutableInteractionSource() },
                                                        indication = null,
                                                    ) {
                                                        if (cur != opt.value) {
                                                            savedValues[item.key] = opt.value
                                                            repo.saveSourceSetting(target.key, item.key, opt.value)
                                                        }
                                                    }
                                                    .padding(horizontal = 6.dp),
                                            ) {
                                                Text(
                                                    text = optLabel,
                                                    color = labelColor,
                                                    fontSize = if (hasProbe) 11.sp else 12.sp,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "callback" -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = item.title,
                                color = palette.text,
                                fontSize = 13.5.sp,
                                modifier = Modifier.weight(1f),
                            )
                            Box(
                                modifier = Modifier
                                    .glassPressable(
                                        onClick = {
                                            scope.launch {
                                                callbackStatus = "执行中…"
                                                runCatching { repo.runSettingCallback(target.key, item.key) }
                                                    .onSuccess { callbackStatus = "已执行「${item.title}」" }
                                                    .onFailure { callbackStatus = "执行失败：${it.message}" }
                                            }
                                        },
                                        shape = CircleShape,
                                        tier = GlassPressTier.CapsuleItem,
                                        isDarkSurface = isDark,
                                    )
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.18f))
                                    .padding(horizontal = 13.dp, vertical = 6.5.dp),
                            ) {
                                Text(
                                    text = item.buttonText.ifBlank { "执行" },
                                    color = accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    else -> {
                        val cur = savedValues[item.key]?.toString() ?: item.defaultValue
                        SheetInputField(
                            label = item.title,
                            value = cur,
                            onValueChange = { next ->
                                savedValues[item.key] = next
                                repo.saveSourceSetting(target.key, item.key, next)
                            },
                            palette = palette,
                            fieldBg = fieldBg,
                            accent = accent,
                        )
                    }
                }
            }

            if (target.linkDomains.isNotEmpty()) {
                val uniqueDomains = remember(target.linkDomains) {
                    target.linkDomains.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(6)
                }
                if (uniqueDomains.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(text = "源域名连通性", color = palette.muted, fontSize = 12.5.sp)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = if (isDark) 0.18f else 0.12f))
                                    .clickable(enabled = !domainProbing) {
                                        domainProbing = true
                                        scope.launch {
                                            try {
                                                val res = coroutineScope {
                                                    uniqueDomains.map { dom ->
                                                        async { dom to repo.probeEndpointLatencyMs(dom) }
                                                    }.awaitAll()
                                                }
                                                res.forEach { (dom, ms) -> domainProbeRttMs[dom] = ms }
                                            } finally {
                                                domainProbing = false
                                            }
                                        }
                                    }
                                    .padding(horizontal = 9.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = if (domainProbing) "测速中…" else "检测延迟",
                                    color = accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        if (domainProbeRttMs.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                uniqueDomains.forEach { dom ->
                                    if (domainProbeRttMs.containsKey(dom)) {
                                        val ms = domainProbeRttMs[dom]
                                        val badgeColor = when {
                                            ms == null -> Color(0xFFE5534B)
                                            ms < 300L -> Color(0xFF2EA043)
                                            ms < 900L -> Color(0xFFD29922)
                                            else -> Color(0xFFE5534B)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(fieldBg)
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                        ) {
                                            Text(
                                                text = if (ms != null) "$dom · ${ms}ms" else "$dom · 超时",
                                                color = badgeColor,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!callbackStatus.isNullOrBlank()) {
                Text(text = callbackStatus.orEmpty(), color = accent, fontSize = 12.sp)
            }
        }
        }
    }
}

@Composable
internal fun VeneraSourceAccountSheet(
    visible: Boolean,
    source: VeneraSourceRecord?,
    repo: VeneraSourceRepository,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    onOpenWebviewLogin: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val readingStyle = LocalReadingStyle.current
    val isDark = !palette.isLight
    val accent = if (palette.isLight) palette.primary else palette.primarySoft
    val fieldBg = if (palette.isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.09f)
    val neutralOrbBg = if (palette.isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.10f)

    InWindowVitroBottomSheet(
        visible = visible && source != null,
        onDismissRequest = onDismiss,
        palette = palette,
        backdrop = backdrop,
        zIndex = 70f,
        bottomPadding = 12.dp,
        showGrabber = true,
        horizontalPadding = 18.dp,
        verticalPadding = 14.dp,
        preferOpaqueIosSheet = false,
    ) {
        val target = source ?: return@InWindowVitroBottomSheet
        val isLight = palette.isLight
        var username by remember(target.key) { mutableStateOf("") }
        var password by remember(target.key) { mutableStateOf("") }
        val cookieFieldValues = remember(target.key) {
            mutableStateMapOf<String, String>().apply {
                target.cookieLoginFields.forEach { put(it, "") }
            }
        }
        var loading by remember(target.key) { mutableStateOf(false) }
        var feedback by remember(target.key) { mutableStateOf<String?>(null) }

        val canPasswordLogin = !target.isLoggedIn && target.hasPasswordLogin && !loading && username.isNotBlank()
        val canCookieLogin = !target.isLoggedIn && !target.hasPasswordLogin &&
            target.hasCookieLogin && target.cookieLoginFields.isNotEmpty() &&
            !loading && target.cookieLoginFields.any { cookieFieldValues[it].orEmpty().isNotBlank() }
        val showHeaderPrimaryAction = !target.isLoggedIn &&
            (target.hasPasswordLogin || (target.hasCookieLogin && target.cookieLoginFields.isNotEmpty()))
        val headerActionEnabled = if (target.hasPasswordLogin) canPasswordLogin else canCookieLogin
        val headerActionLabel = when {
            loading && target.hasPasswordLogin -> "登录中"
            loading -> "校验中"
            target.hasPasswordLogin -> "登录"
            else -> "校验"
        }
        val submitAccountAction: () -> Unit = {
            if (target.hasPasswordLogin) {
                scope.launch {
                    loading = true
                    feedback = null
                    runCatching { repo.loginWithPassword(target.key, username.trim(), password) }
                        .onSuccess { onDismiss() }
                        .onFailure { feedback = "登录失败：${it.message}" }
                    loading = false
                }
            } else if (target.hasCookieLogin && target.cookieLoginFields.isNotEmpty()) {
                scope.launch {
                    loading = true
                    feedback = null
                    val vals = target.cookieLoginFields.map { cookieFieldValues[it].orEmpty().trim() }
                    runCatching { repo.loginWithCookies(target.key, vals) }
                        .onSuccess { ok ->
                            if (ok) onDismiss() else feedback = "Cookie 校验未通过，请检查填写内容"
                        }
                        .onFailure { feedback = "校验失败：${it.message}" }
                    loading = false
                }
            }
        }

        // Apple iOS 26 3-segment Sheet Navigation Header: [×]   <书源> · 账号   [登录/校验]
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(34.dp)
                    .glassPressable(
                        onClick = onDismiss,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = isDark,
                    )
                    .clip(CircleShape)
                    .background(neutralOrbBg),
            ) {
                Icon(Icons.Rounded.Close, "关闭", tint = palette.text.copy(alpha = 0.78f), modifier = Modifier.size(16.dp))
            }
            Text(
                text = "${target.name} · 账号",
                color = palette.text,
                style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(17.sp, FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center),
            )
            if (showHeaderPrimaryAction) {
                val headerBtnBg by animateColorAsState(
                    targetValue = if (headerActionEnabled) {
                        palette.primary.copy(alpha = if (isLight) 0.94f else 0.90f)
                    } else {
                        palette.text.copy(alpha = if (isLight) 0.08f else 0.12f)
                    },
                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                    label = "accountHeaderBtnBg",
                )
                val headerBtnTextColor by animateColorAsState(
                    targetValue = if (headerActionEnabled) Color.White else palette.text.copy(alpha = 0.36f),
                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                    label = "accountHeaderBtnText",
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .height(34.dp)
                        .glassPressable(
                            onClick = submitAccountAction,
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            enabled = headerActionEnabled,
                            isDarkSurface = isDark,
                            contentDescription = headerActionLabel,
                        )
                        .clip(CircleShape)
                        .background(headerBtnBg)
                        .padding(horizontal = 15.dp),
                ) {
                    Text(
                        text = headerActionLabel,
                        color = headerBtnTextColor,
                        style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(14.sp, FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        val accountPowerSave = LocalPowerSaveMode.current
        val accountScrollState = rememberScrollState()
        val accountOverscrollMod = Modifier.shelfTanhVerticalOverscroll(powerSave = accountPowerSave)
        val secondaryStripBg = if (isLight) Color.Black.copy(alpha = 0.045f) else Color.White.copy(alpha = 0.075f)
        CompositionLocalProvider(LocalOverscrollFactory provides null) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .then(accountOverscrollMod)
                .verticalScroll(accountScrollState)
                .padding(top = 2.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (target.isLoggedIn) {
                Text(
                    text = "当前已登录${if (target.loggedInUsername.isNotBlank()) " · ${target.loggedInUsername}" else ""}",
                    color = accent,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFFE5484D).copy(alpha = if (isLight) 0.10f else 0.16f))
                        .glassPressable(
                            onClick = {
                                scope.launch {
                                    loading = true
                                    runCatching { repo.logout(target.key) }
                                        .onSuccess { feedback = "已退出登录" }
                                        .onFailure { feedback = "退出失败：${it.message}" }
                                    loading = false
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            tier = GlassPressTier.CapsuleItem,
                            enabled = !loading,
                            isDarkSurface = isDark,
                        ),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, null, tint = Color(0xFFE5484D), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("退出登录", color = Color(0xFFE5484D), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                if (target.hasPasswordLogin) {
                    SheetInputField(
                        label = "账号",
                        placeholder = "输入账号或邮箱",
                        value = username,
                        onValueChange = { username = it },
                        palette = palette,
                        fieldBg = fieldBg,
                        accent = accent,
                    )
                    SheetInputField(
                        label = "密码",
                        placeholder = "输入密码",
                        value = password,
                        onValueChange = { password = it },
                        palette = palette,
                        fieldBg = fieldBg,
                        accent = accent,
                        isPassword = true,
                    )
                } else if (target.hasCookieLogin && target.cookieLoginFields.isNotEmpty()) {
                    target.cookieLoginFields.forEach { field ->
                        SheetInputField(
                            label = field,
                            placeholder = "输入 $field",
                            value = cookieFieldValues[field].orEmpty(),
                            onValueChange = { cookieFieldValues[field] = it },
                            palette = palette,
                            fieldBg = fieldBg,
                            accent = accent,
                        )
                    }
                }

                if (target.hasWebviewLogin && target.webviewLoginUrl.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(secondaryStripBg)
                            .glassPressable(
                                onClick = onOpenWebviewLogin,
                                shape = RoundedCornerShape(16.dp),
                                tier = GlassPressTier.CapsuleItem,
                                enabled = !loading,
                                isDarkSurface = isDark,
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "打开网页登录",
                            color = accent,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            if (!feedback.isNullOrBlank()) {
                Text(
                    text = feedback.orEmpty(),
                    color = Color(0xFFE5484D),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
        }
    }
}

@Composable
internal fun SheetInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    palette: AppPalette,
    fieldBg: Color,
    accent: Color,
    placeholder: String = "输入$label",
    isPassword: Boolean = false,
) {
    val isLight = palette.isLight
    var focused by remember { mutableStateOf(false) }
    var passwordVisible by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(fieldBg)
            .then(
                if (focused) {
                    Modifier.border(
                        width = 1.dp,
                        color = accent.copy(alpha = if (isLight) 0.45f else 0.58f),
                        shape = RoundedCornerShape(16.dp),
                    )
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 15.dp, vertical = 12.dp),
    ) {
        Text(
            text = label,
            color = palette.muted.copy(alpha = 0.82f),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(end = 12.dp),
        )
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .weight(1f)
                .clipToBounds(),
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = palette.muted.copy(alpha = 0.58f),
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                visualTransformation = if (isPassword && !passwordVisible) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
                textStyle = TextStyle(
                    color = palette.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                ),
                cursorBrush = SolidColor(accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused },
            )
        }
        if (value.isNotEmpty()) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onValueChange("") },
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "清空$label",
                    tint = palette.text.copy(alpha = 0.58f),
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun VeneraWebviewLoginSheet(
    visible: Boolean,
    source: VeneraSourceRecord?,
    repo: VeneraSourceRepository,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    onSuccess: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val isDark = !palette.isLight
    val accent = if (palette.isLight) palette.primary else palette.primarySoft
    val neutralOrbBg = if (palette.isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.10f)

    InWindowVitroBottomSheet(
        visible = visible && source != null,
        onDismissRequest = onDismiss,
        palette = palette,
        backdrop = backdrop,
        zIndex = 72f,
        bottomPadding = 12.dp,
        showGrabber = true,
        horizontalPadding = 14.dp,
        verticalPadding = 12.dp,
        preferOpaqueIosSheet = false,
    ) {
        val target = source ?: return@InWindowVitroBottomSheet
        val context = androidx.compose.ui.platform.LocalContext.current
        var currentUrl by remember(target.key) { mutableStateOf(target.webviewLoginUrl) }
        var currentTitle by remember(target.key) { mutableStateOf("") }

        // Apple iOS 26 3-segment Sheet Header: [×]   网页登录   [完成]
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(34.dp)
                    .glassPressable(
                        onClick = onDismiss,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = isDark,
                    )
                    .clip(CircleShape)
                    .background(neutralOrbBg),
            ) {
                Icon(Icons.Rounded.Close, "关闭", tint = palette.text, modifier = Modifier.size(16.dp))
            }

            Text(
                text = "${target.name} · 网页登录",
                color = palette.text,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center),
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .height(34.dp)
                    .glassPressable(
                        onClick = {
                            val cm = CookieManager.getInstance()
                            runCatching { cm.flush() }
                            val cookieHeader = cm.getCookie(currentUrl)
                            val fallbackCookies = buildList {
                                val loginUrl = target.webviewLoginUrl
                                if (loginUrl.isNotBlank() && loginUrl != currentUrl) {
                                    cm.getCookie(loginUrl)?.takeIf { it.isNotBlank() }?.let { add(loginUrl to it) }
                                }
                                val originRoot = runCatching {
                                    val parsed = android.net.Uri.parse(currentUrl.ifBlank { loginUrl })
                                    if (!parsed.scheme.isNullOrBlank() && !parsed.host.isNullOrBlank()) {
                                        "${parsed.scheme}://${parsed.host}/"
                                    } else {
                                        null
                                    }
                                }.getOrNull()
                                if (!originRoot.isNullOrBlank() && originRoot != currentUrl && originRoot != loginUrl) {
                                    cm.getCookie(originRoot)?.takeIf { it.isNotBlank() }?.let { add(originRoot to it) }
                                }
                            }
                            scope.launch {
                                val ok = runCatching {
                                    repo.checkWebviewLogin(
                                        sourceKey = target.key,
                                        url = currentUrl,
                                        title = currentTitle,
                                        cookieHeader = cookieHeader,
                                        fallbackCookies = fallbackCookies,
                                        allowCookieFallbackOnManualComplete = true,
                                    )
                                }.getOrDefault(false)
                                if (ok) {
                                    onSuccess(target.name)
                                } else {
                                    android.widget.Toast.makeText(
                                        context,
                                        "尚未检测到有效 Cookie，请先完成登录或验证后再点完成",
                                        android.widget.Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                        },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = isDark,
                    )
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.18f))
                    .padding(horizontal = 13.dp),
            ) {
                Text("完成", color = accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(480.dp)
                .clip(RoundedCornerShape(18.dp)),
        ) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        CookieManager.getInstance().setAcceptCookie(true)
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                val u = url ?: return
                                currentUrl = u
                                currentTitle = view?.title.orEmpty()
                                val cookieHeader = CookieManager.getInstance().getCookie(u)
                                scope.launch {
                                    val ok = runCatching {
                                        repo.checkWebviewLogin(target.key, u, currentTitle, cookieHeader)
                                    }.getOrDefault(false)
                                    if (ok) onSuccess(target.name)
                                }
                            }
                        }
                        loadUrl(target.webviewLoginUrl)
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
