package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewStructure
import android.view.autofill.AutofillManager
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.widget.EditText
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFontFamilyResolver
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
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.LiquidGlassSheet
import com.squartor.reader.ui.glass.LiquidGlassToggle
import com.squartor.reader.ui.glass.resolveAppleCrispAccentInk
import com.squartor.reader.ui.glass.resolveAppleSolidAccentFill
import com.squartor.reader.ui.theme.SquartorDimensions
import com.squartor.reader.ui.theme.SquartorIconSizes
import com.squartor.reader.ui.theme.SquartorRadius
import com.squartor.reader.ui.theme.SquartorSpacing
import com.squartor.reader.ui.theme.SquartorSurfaces
import com.squartor.reader.ui.theme.SquartorTypography
import com.squartor.reader.ui.theme.SquartorTypography.tabularNumbers
import com.squartor.reader.ui.theme.SquartorZLayer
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
    backdrop: GlassSceneBackdrop?,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val isDark = !palette.isLight
    val accent = resolveAppleCrispAccentInk(palette, isDark)
    val solidAccentFill = resolveAppleSolidAccentFill(palette, isDark)
    val fieldBg = if (palette.isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.09f)
    val neutralOrbBg = if (palette.isLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.10f)

    LiquidGlassSheet(
        visible = visible && source != null,
        onDismissRequest = onDismiss,
        palette = palette,
        backdrop = backdrop,
        zIndex = SquartorZLayer.RootModal,
        bottomPadding = SquartorSpacing.Sm,
        showGrabber = true,
        horizontalPadding = SquartorSpacing.ScreenHorizontal,
        verticalPadding = 14.dp,
    ) {
        val target = source ?: return@LiquidGlassSheet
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

        SettingsSheetHeaderBar(
            title = "${target.name} · 源设置",
            palette = palette,
            onDismiss = onDismiss,
        )

        Spacer(modifier = Modifier.height(14.dp))

        val settingsScrollState = rememberScrollState()
        val settingsOverscrollMod = Modifier.shelfTanhVerticalOverscroll()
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
                            LiquidGlassToggle(
                                checked = cur,
                                onCheckedChange = { next ->
                                    savedValues[item.key] = next
                                    repo.saveSourceSetting(target.key, item.key, next)
                                },
                                palette = palette,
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
                        val segTrackBg = if (isDark) SquartorSurfaces.SegmentedTrackDark else SquartorSurfaces.SegmentedTrackLight
                        val segThumbBg = if (isDark) Color(0xFF636366) else Color.White
                        val segSelectedInk = if (isDark) Color.White else Color(0xFF1C1C1E)
                        val segUnselectedInk = if (isDark) {
                            Color(0xFFEBEBF5).copy(alpha = 0.60f)
                        } else {
                            Color(0xFF3C3C43).copy(alpha = 0.60f)
                        }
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
                                            .background(neutralOrbBg)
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
                                        .background(segTrackBg)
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
                                                targetValue = if (selected) segSelectedInk else segUnselectedInk,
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
                                                    style = (if (hasProbe) SquartorTypography.MicroBadge else SquartorTypography.Caption)
                                                        .tabularNumbers()
                                                        .copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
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
                                    .clip(CircleShape)
                                    .background(solidAccentFill)
                                    .settingsSolidRowPressFeedback(
                                        enabled = true,
                                        palette = palette,
                                        tintOnPress = false,
                                        onClick = {
                                            scope.launch {
                                                callbackStatus = "执行中…"
                                                runCatching { repo.runSettingCallback(target.key, item.key) }
                                                    .onSuccess { callbackStatus = "已执行「${item.title}」" }
                                                    .onFailure { callbackStatus = "执行失败：${it.message}" }
                                            }
                                        },
                                    )
                                    .padding(horizontal = 13.dp, vertical = 6.5.dp),
                            ) {
                                Text(
                                    text = item.buttonText.ifBlank { "执行" },
                                    color = com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(solidAccentFill),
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
                                    .background(neutralOrbBg)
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
                                            ms == null -> SquartorSurfaces.danger(palette.isLight)
                                            ms < 300L -> SquartorSurfaces.success(palette.isLight)
                                            ms < 900L -> if (palette.isLight) Color(0xFFD9822B) else Color(0xFFFFB340)
                                            else -> SquartorSurfaces.danger(palette.isLight)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(fieldBg)
                                                .padding(horizontal = SquartorSpacing.Xs, vertical = SquartorSpacing.Xxs),
                                        ) {
                                            Text(
                                                text = if (ms != null) "$dom · ${ms}ms" else "$dom · 超时",
                                                color = badgeColor,
                                                style = SquartorTypography.MicroBadge,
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
    backdrop: GlassSceneBackdrop?,
    onOpenWebviewLogin: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val isDark = !palette.isLight
    val accent = resolveAppleCrispAccentInk(palette, isDark)
    val solidAccentFill = resolveAppleSolidAccentFill(palette, isDark)
    val insetShape = RoundedCornerShape(SquartorRadius.InsetGroup)

    LiquidGlassSheet(
        visible = visible && source != null,
        onDismissRequest = onDismiss,
        palette = palette,
        backdrop = backdrop,
        zIndex = SquartorZLayer.RootModal,
        bottomPadding = SquartorSpacing.Sm,
        showGrabber = true,
        horizontalPadding = SquartorSpacing.ScreenHorizontal,
        verticalPadding = 14.dp,
    ) {
        val target = source ?: return@LiquidGlassSheet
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

        val canPasswordLogin = target.hasPasswordLogin && !loading && username.isNotBlank()
        val canCookieLogin = !target.hasPasswordLogin &&
            target.hasCookieLogin && target.cookieLoginFields.isNotEmpty() &&
            !loading && target.cookieLoginFields.any { cookieFieldValues[it].orEmpty().isNotBlank() }
        val showHeaderPrimaryAction =
            target.hasPasswordLogin || (target.hasCookieLogin && target.cookieLoginFields.isNotEmpty())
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
                        .onSuccess {
                            runCatching {
                                context.getSystemService(AutofillManager::class.java)?.commit()
                            }
                            onDismiss()
                        }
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

        SettingsSheetHeaderBar(
            title = "${target.name} · 账号",
            palette = palette,
            onDismiss = onDismiss,
            trailingContent = if (showHeaderPrimaryAction) {
                {
                    val headerBtnBg by animateColorAsState(
                        targetValue = if (headerActionEnabled) {
                            solidAccentFill
                        } else {
                            palette.text.copy(alpha = if (isLight) 0.08f else 0.12f)
                        },
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                        label = "accountHeaderBtnBg",
                    )
                    val headerBtnTextColor by animateColorAsState(
                        targetValue = if (headerActionEnabled) {
                            com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(solidAccentFill)
                        } else {
                            palette.text.copy(alpha = SquartorSurfaces.DisabledAlpha)
                        },
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                        label = "accountHeaderBtnText",
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .height(SquartorDimensions.SheetActionOrbSize)
                            .clip(CircleShape)
                            .background(headerBtnBg)
                            .settingsSolidRowPressFeedback(
                                enabled = headerActionEnabled,
                                palette = palette,
                                tintOnPress = false,
                                onClick = submitAccountAction,
                            )
                            .padding(horizontal = 15.dp),
                    ) {
                        Text(
                            text = headerActionLabel,
                            color = headerBtnTextColor,
                            style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(
                                SquartorTypography.Subhead.fontSize,
                                FontWeight.SemiBold,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            } else {
                null
            },
        )

        Spacer(modifier = Modifier.height(10.dp))

        val accountScrollState = rememberScrollState()
        val accountOverscrollMod = Modifier.shelfTanhVerticalOverscroll()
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
            val autofillWebDomain = remember(target.key, target.linkDomains, target.webviewLoginUrl) {
                extractAutofillWebDomain(target.linkDomains, target.webviewLoginUrl)
            }
            var passwordFieldRef by remember(target.key) { mutableStateOf<EditText?>(null) }

            if (target.isLoggedIn && target.loggedInUsername.isNotBlank()) {
                Text(
                    text = "当前账号：${target.loggedInUsername}",
                    color = settingsSecondaryTextColor(palette),
                    style = SquartorTypography.Caption.copy(fontWeight = FontWeight.Medium),
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            if (target.hasPasswordLogin) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(insetShape)
                        .background(SquartorSurfaces.insetCard(isLight), insetShape),
                ) {
                    GroupedAccountAutofillRow(
                        label = "账号",
                        placeholder = "输入账号或邮箱",
                        value = username,
                        onValueChange = { username = it },
                        palette = palette,
                        accent = accent,
                        isUsername = true,
                        isPassword = false,
                        autofillWebDomain = autofillWebDomain,
                        imeAction = EditorInfo.IME_ACTION_NEXT,
                        onImeAction = { passwordFieldRef?.requestFocus() },
                    )
                    SettingsRowDivider(palette)
                    GroupedAccountAutofillRow(
                        label = "密码",
                        placeholder = "输入密码",
                        value = password,
                        onValueChange = { password = it },
                        palette = palette,
                        accent = accent,
                        isPassword = true,
                        autofillWebDomain = autofillWebDomain,
                        imeAction = EditorInfo.IME_ACTION_DONE,
                        onImeAction = {
                            if (canPasswordLogin) submitAccountAction()
                        },
                        onEditTextReady = { passwordFieldRef = it },
                    )
                }
            } else if (target.hasCookieLogin && target.cookieLoginFields.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(insetShape)
                        .background(SquartorSurfaces.insetCard(isLight), insetShape),
                ) {
                    target.cookieLoginFields.forEachIndexed { idx, field ->
                        if (idx > 0) SettingsRowDivider(palette)
                        GroupedAccountAutofillRow(
                            label = field,
                            placeholder = "输入 $field",
                            value = cookieFieldValues[field].orEmpty(),
                            onValueChange = { cookieFieldValues[field] = it },
                            palette = palette,
                            accent = accent,
                            isPassword = false,
                            autofillWebDomain = null,
                            imeAction = if (idx == target.cookieLoginFields.lastIndex) {
                                EditorInfo.IME_ACTION_DONE
                            } else {
                                EditorInfo.IME_ACTION_NEXT
                            },
                            onImeAction = if (idx == target.cookieLoginFields.lastIndex) {
                                { if (canCookieLogin) submitAccountAction() }
                            } else {
                                null
                            },
                        )
                    }
                }
            }

            if (target.hasWebviewLogin && target.webviewLoginUrl.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(SquartorDimensions.PrimaryCtaHeight)
                        .clip(CircleShape)
                        .background(secondaryStripBg)
                        .settingsSolidRowPressFeedback(
                            enabled = !loading,
                            palette = palette,
                            onClick = onOpenWebviewLogin,
                        ),
                ) {
                    Icon(
                        imageVector = SquartorIcons.Language,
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

            if (!feedback.isNullOrBlank()) {
                Text(
                    text = feedback.orEmpty(),
                    color = SquartorSurfaces.danger(isLight),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
        }
    }
}

internal fun extractAutofillWebDomain(
    linkDomains: List<String>,
    webviewLoginUrl: String,
): String? {
    val candidates = buildList {
        linkDomains.forEach { if (it.isNotBlank()) add(it) }
        if (webviewLoginUrl.isNotBlank()) add(webviewLoginUrl)
    }
    for (raw in candidates) {
        val trimmed = raw.trim()
        val host = if (trimmed.contains("://")) {
            extractHostLower(trimmed)
        } else {
            trimmed.substringBefore('/').substringBefore(':').lowercase()
        }
        if (host.isNotBlank() && host.contains('.') && !host.contains(' ')) {
            return host
        }
    }
    return null
}

private class DomainAutofillEditText(context: Context) : EditText(context) {
    var targetWebDomain: String? = null
    var isUpdatingFromCompose: Boolean = false
    var onTextChangedCallback: ((String) -> Unit)? = null
    var onImeActionCallback: (() -> Unit)? = null

    override fun onProvideAutofillStructure(structure: ViewStructure, flags: Int) {
        super.onProvideAutofillStructure(structure, flags)
        val host = targetWebDomain?.trim().orEmpty()
        if (host.isNotEmpty()) {
            structure.setWebDomain("https://$host")
        }
    }
}

@Composable
private fun GroupedAccountAutofillRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    palette: AppPalette,
    accent: Color,
    placeholder: String = "输入$label",
    isUsername: Boolean = false,
    isPassword: Boolean = false,
    autofillWebDomain: String? = null,
    imeAction: Int = EditorInfo.IME_ACTION_DONE,
    onImeAction: (() -> Unit)? = null,
    onEditTextReady: ((EditText?) -> Unit)? = null,
) {
    val isLight = palette.isLight
    var passwordVisible by remember { mutableStateOf(false) }
    val uiFontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current
    val fontFamilyResolver = LocalFontFamilyResolver.current
    val resolvedTypeface = remember(uiFontFamily, fontFamilyResolver) {
        runCatching {
            fontFamilyResolver.resolve(
                fontFamily = uiFontFamily,
                fontWeight = FontWeight.Medium,
            ).value as? Typeface
        }.getOrNull()
    }
    val textArgb = palette.text.toArgb()
    val hintArgb = palette.muted.copy(alpha = 0.58f).toArgb()
    val accentArgb = accent.toArgb()
    val targetInputType = when {
        isPassword && !passwordVisible -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        isPassword && passwordVisible -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        else -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = SquartorDimensions.RowStandard)
            .padding(horizontal = SquartorSpacing.Md, vertical = 10.dp),
    ) {
        Text(
            text = label,
            color = palette.text,
            style = SquartorTypography.Body.copy(fontWeight = FontWeight.Medium),
            modifier = Modifier
                .width(64.dp)
                .padding(end = SquartorSpacing.Xs),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        AndroidView(
            factory = { ctx ->
                DomainAutofillEditText(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                    )
                    background = null
                    setPadding(0, 0, 0, 0)
                    includeFontPadding = false
                    gravity = Gravity.CENTER_VERTICAL or Gravity.START
                    isSingleLine = true
                    maxLines = 1
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    setTextColor(textArgb)
                    setHintTextColor(hintArgb)
                    hint = placeholder
                    inputType = targetInputType
                    imeOptions = imeAction
                    resolvedTypeface?.let { typeface = it }
                    runCatching {
                        textCursorDrawable?.mutate()?.let { drawable ->
                            drawable.setTint(accentArgb)
                            textCursorDrawable = drawable
                        }
                    }
                    importantForAutofill = if (isPassword || isUsername) {
                        View.IMPORTANT_FOR_AUTOFILL_YES
                    } else {
                        View.IMPORTANT_FOR_AUTOFILL_NO
                    }
                    targetWebDomain = autofillWebDomain
                    if (isPassword) {
                        setAutofillHints(View.AUTOFILL_HINT_PASSWORD)
                    } else if (isUsername) {
                        setAutofillHints(View.AUTOFILL_HINT_USERNAME, View.AUTOFILL_HINT_EMAIL_ADDRESS)
                    }
                    onTextChangedCallback = onValueChange
                    onImeActionCallback = onImeAction
                    if (value.isNotEmpty()) {
                        isUpdatingFromCompose = true
                        setText(value)
                        setSelection(value.length)
                        isUpdatingFromCompose = false
                    }
                    addTextChangedListener(
                        object : TextWatcher {
                            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                            override fun afterTextChanged(s: Editable?) {
                                if (!isUpdatingFromCompose) {
                                    onTextChangedCallback?.invoke(s?.toString().orEmpty())
                                }
                            }
                        },
                    )
                    setOnEditorActionListener { _, actionId, _ ->
                        val cb = onImeActionCallback
                        if (cb != null && (actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_NEXT || actionId == EditorInfo.IME_ACTION_GO)) {
                            cb.invoke()
                            true
                        } else {
                            false
                        }
                    }
                    onEditTextReady?.invoke(this)
                }
            },
            update = { edit ->
                edit.targetWebDomain = autofillWebDomain
                edit.onTextChangedCallback = onValueChange
                edit.onImeActionCallback = onImeAction
                edit.setTextColor(textArgb)
                edit.setHintTextColor(hintArgb)
                if (edit.hint?.toString() != placeholder) {
                    edit.hint = placeholder
                }
                if (edit.inputType != targetInputType) {
                    val selStart = edit.selectionStart
                    val selEnd = edit.selectionEnd
                    edit.inputType = targetInputType
                    resolvedTypeface?.let { edit.typeface = it }
                    val len = edit.text?.length ?: 0
                    if (selStart >= 0 && selEnd >= 0) {
                        edit.setSelection(selStart.coerceIn(0, len), selEnd.coerceIn(0, len))
                    }
                } else if (resolvedTypeface != null && edit.typeface !== resolvedTypeface) {
                    edit.typeface = resolvedTypeface
                }
                if (edit.text?.toString().orEmpty() != value) {
                    edit.isUpdatingFromCompose = true
                    edit.setText(value)
                    edit.setSelection(value.length)
                    edit.isUpdatingFromCompose = false
                }
            },
            onRelease = { onEditTextReady?.invoke(null) },
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 26.dp),
        )
        if (isPassword) {
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { passwordVisible = !passwordVisible },
            ) {
                Icon(
                    imageVector = if (passwordVisible) SquartorIcons.VisibilityOff else SquartorIcons.Visibility,
                    contentDescription = if (passwordVisible) "隐藏密码" else "显示密码",
                    tint = palette.text.copy(alpha = 0.56f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        if (value.isNotEmpty()) {
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onValueChange("") },
            ) {
                Icon(
                    imageVector = SquartorIcons.Close,
                    contentDescription = "清空$label",
                    tint = palette.text.copy(alpha = 0.58f),
                    modifier = Modifier.size(13.dp),
                )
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
    val passwordVisible = remember { mutableStateOf(false) }.value
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(fieldBg)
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
                    fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                    color = palette.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                ),
                cursorBrush = SolidColor(accent),
                modifier = Modifier.fillMaxWidth(),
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
                    imageVector = SquartorIcons.Close,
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
    @Suppress("UNUSED_PARAMETER") backdrop: GlassSceneBackdrop?,
    onSuccess: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current

    var retainedSource by remember { mutableStateOf<VeneraSourceRecord?>(null) }
    if (source != null) retainedSource = source
    val target = source ?: retainedSource ?: return

    var currentUrl by remember(target.key) { mutableStateOf(target.webviewLoginUrl) }
    var currentTitle by remember(target.key) { mutableStateOf("") }
    var submitting by remember(target.key) { mutableStateOf(false) }
    var feedback by remember(target.key) { mutableStateOf<String?>(null) }
    var feedbackIsError by remember(target.key) { mutableStateOf(false) }

    fun collectFallbackCookies(activeUrl: String): List<Pair<String, String>> {
        val cm = CookieManager.getInstance()
        return buildList {
            val loginUrl = target.webviewLoginUrl
            if (loginUrl.isNotBlank() && loginUrl != activeUrl) {
                cm.getCookie(loginUrl)?.takeIf { it.isNotBlank() }?.let { add(loginUrl to it) }
            }
            val originRoot = runCatching {
                val parsed = android.net.Uri.parse(activeUrl.ifBlank { loginUrl })
                if (!parsed.scheme.isNullOrBlank() && !parsed.host.isNullOrBlank()) {
                    "${parsed.scheme}://${parsed.host}/"
                } else {
                    null
                }
            }.getOrNull()
            if (!originRoot.isNullOrBlank() && originRoot != activeUrl && originRoot != loginUrl) {
                cm.getCookie(originRoot)?.takeIf { it.isNotBlank() }?.let { add(originRoot to it) }
            }
        }
    }

    val savedSeedCookieHeader = remember(target.key, target.webviewLoginUrl, target.isLoggedIn, visible) {
        if (visible && target.isLoggedIn) {
            repo.buildSavedSeedCookieHeader(target.webviewLoginUrl)
        } else {
            ""
        }
    }

    SafariImmersiveWebLoginOverlay(
        visible = visible && source != null,
        sessionKey = "comic::${target.key}",
        sourceTitle = target.name,
        initialUrl = target.webviewLoginUrl,
        palette = palette,
        hasSavedLogin = target.isLoggedIn,
        submitting = submitting,
        saveEnabled = !submitting,
        feedbackMessage = feedback,
        feedbackIsError = feedbackIsError,
        onDismissFeedback = { feedback = null },
        seedCookieHeader = savedSeedCookieHeader,
        seedUrls = listOfNotNull(target.webviewLoginUrl.takeIf { it.isNotBlank() }),
        onWebUrlChanged = { u, t ->
            currentUrl = u
            if (t.isNotBlank()) currentTitle = t
        },
        onWebPageFinished = { u, t, _ ->
            currentUrl = u
            currentTitle = t
            val cookieHeader = CookieManager.getInstance().getCookie(u)
            scope.launch {
                val ok = runCatching {
                    repo.checkWebviewLogin(target.key, u, t, cookieHeader)
                }.getOrDefault(false)
                if (ok) onSuccess(target.name)
            }
        },
        onSave = {
            if (submitting) return@SafariImmersiveWebLoginOverlay
            submitting = true
            feedback = null
            feedbackIsError = false
            val cm = CookieManager.getInstance()
            runCatching { cm.flush() }
            val activeUrl = currentUrl.ifBlank { target.webviewLoginUrl }
            val cookieHeader = cm.getCookie(activeUrl)
            val fallbackCookies = collectFallbackCookies(activeUrl)
            scope.launch {
                val ok = runCatching {
                    repo.checkWebviewLogin(
                        sourceKey = target.key,
                        url = activeUrl,
                        title = currentTitle,
                        cookieHeader = cookieHeader,
                        fallbackCookies = fallbackCookies,
                        allowCookieFallbackOnManualComplete = true,
                    )
                }.getOrDefault(false)
                submitting = false
                if (ok) {
                    onSuccess(target.name)
                } else {
                    feedback = "尚未检测到有效 Cookie，请先完成登录或验证后再点右下角确认"
                    feedbackIsError = true
                    android.widget.Toast.makeText(
                        context,
                        "尚未检测到有效 Cookie，请先完成登录或验证后再点确认",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        },
        onDismiss = onDismiss,
    )
}
