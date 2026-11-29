package com.squartor.reader

import android.os.Build
import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle
import com.squartor.reader.ui.state.AppViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 「引用原文件」被用户移动 / 删除且自动找回失败时，覆盖在阅读页之上的明确兜底界面（绝不白屏）。
 */
@Composable
internal fun MissingBookSourceOverlay(
    viewModel: AppViewModel,
    book: BookEntry,
    palette: AppPalette,
    isActiveReader: Boolean,
    onForceHeroSettled: () -> Unit = {},
    onExitReader: () -> Unit,
) {
    val missingId by viewModel.missingSourceBookId.collectAsState()
    val inProgress by viewModel.sourceRecoveryInProgress.collectAsState()
    val hasAllFilesFromHost by AppViewModel.hasAllFilesAccessFlow.collectAsState()
    if (!isActiveReader || missingId != book.id) return

    LaunchedEffect(book.id, missingId) {
        onForceHeroSettled()
    }

    val scope = rememberCoroutineScope()
    val hasAllFiles = hasAllFilesFromHost || (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()
        )
    BackHandler(enabled = true) { onExitReader() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(20f)
            .background(palette.background)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            ),
    ) {
        Box(
            modifier = Modifier
                .statusBarsPadding()
                .padding(start = 20.dp, top = 12.dp)
                .size(44.dp)
                .clip(CircleShape)
                .background(palette.card)
                .clickable { onExitReader() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "返回",
                tint = palette.text,
                modifier = Modifier.size(22.dp),
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.LinkOff,
                contentDescription = null,
                tint = palette.muted,
                modifier = Modifier.size(40.dp),
            )
            Text(
                text = "原文件已移动或删除",
                color = palette.text,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = book.title,
                color = palette.muted,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Box(modifier = Modifier.height(12.dp))
            if (inProgress) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    color = palette.primary,
                    strokeWidth = 2.5.dp,
                )
                Text(
                    text = "正在查找…",
                    color = palette.muted,
                    fontSize = 13.sp,
                )
            } else {
                MissingSourcePillButton(
                    label = "重新选择文件",
                    background = palette.primary,
                    contentColor = Color.White,
                    onClick = { AppViewModel.requestPickMovedBookFileGlobal(book.id) },
                )
                if (!hasAllFiles) {
                    MissingSourcePillButton(
                        label = "开启权限自动查找",
                        background = palette.card,
                        contentColor = palette.text,
                        onClick = { AppViewModel.requestLocateMovedBookWithPermissionGlobal(book.id) },
                    )
                }
                Text(
                    text = "从书架移除",
                    color = palette.muted,
                    style = opticalCenteredButtonTextStyle(14.sp, FontWeight.Medium),
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            val id = book.id
                            onExitReader()
                            scope.launch {
                                delay(520L)
                                viewModel.removeMissingSourceBook(id)
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun MissingSourcePillButton(
    label: String,
    background: Color,
    contentColor: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(240.dp)
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(background)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = contentColor,
            style = opticalCenteredButtonTextStyle(15.sp, FontWeight.SemiBold),
            maxLines = 1,
        )
    }
}
