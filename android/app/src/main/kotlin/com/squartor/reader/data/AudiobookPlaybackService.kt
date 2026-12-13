package com.squartor.reader.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import com.squartor.reader.MainActivity
import java.io.File

/**
 * Lightweight Foreground Media Playback Service hosting a native Android [MediaSession] +
 * MediaStyle notification so audiobook playback survives screen-off, backgrounding,
 * lockscreen controls, and Bluetooth headset AVRCP buttons with zero extra dependency overhead.
 */
class AudiobookPlaybackService : Service() {

    private var mediaSession: MediaSession? = null
    private var lastCoverPath: String? = null
    private var cachedCoverBitmap: Bitmap? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
        val session = MediaSession(this, "SQuartorAudiobook").apply {
            setCallback(
                object : MediaSession.Callback() {
                    override fun onPlay() {
                        actionBridge?.onPlay()
                    }

                    override fun onPause() {
                        actionBridge?.onPause()
                    }

                    override fun onStop() {
                        actionBridge?.onStop()
                    }

                    override fun onSkipToNext() {
                        actionBridge?.onNextSentence()
                    }

                    override fun onSkipToPrevious() {
                        actionBridge?.onPrevSentence()
                    }
                },
            )
            isActive = true
        }
        mediaSession = session
        activeInstance = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> actionBridge?.onTogglePlayPause()
            ACTION_PREV -> actionBridge?.onPrevSentence()
            ACTION_NEXT -> actionBridge?.onNextSentence()
            ACTION_STOP -> {
                actionBridge?.onStop()
                stopSelfSafe()
                return START_NOT_STICKY
            }
            ACTION_SYNC -> {
                val title = intent.getStringExtra(EXTRA_BOOK_TITLE).orEmpty().ifBlank { "听书播放中" }
                val subtitle = intent.getStringExtra(EXTRA_CHAPTER_TITLE).orEmpty()
                val coverPath = intent.getStringExtra(EXTRA_COVER_PATH)
                val isPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, false)
                val rate = intent.getFloatExtra(EXTRA_SPEECH_RATE, 1.0f)
                updateSessionAndNotification(title, subtitle, coverPath, isPlaying, rate)
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        activeInstance = null
        mediaSession?.isActive = false
        mediaSession?.release()
        mediaSession = null
        cachedCoverBitmap?.recycle()
        cachedCoverBitmap = null
        super.onDestroy()
    }

    private fun stopSelfSafe() {
        runCatching {
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
        stopSelf()
    }

    private fun updateSessionAndNotification(
        bookTitle: String,
        chapterTitle: String,
        coverPath: String?,
        isPlaying: Boolean,
        speechRate: Float,
    ) {
        val coverBmp = resolveCoverBitmap(coverPath)
        val session = mediaSession
        if (session != null) {
            val pbState = PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or
                        PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_NEXT or
                        PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                        PlaybackState.ACTION_STOP,
                )
                .setState(
                    if (isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                    if (isPlaying) speechRate else 0f,
                )
                .build()
            session.setPlaybackState(pbState)

            val metaBuilder = MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, bookTitle)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, chapterTitle.ifBlank { "SQuartor 听书" })
                .putString(MediaMetadata.METADATA_KEY_ALBUM, "SQuartor")
            if (coverBmp != null) {
                metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, coverBmp)
            }
            session.setMetadata(metaBuilder.build())
        }

        val notification = buildMediaNotification(bookTitle, chapterTitle, coverBmp, isPlaying)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }
    }

    private fun buildMediaNotification(
        bookTitle: String,
        chapterTitle: String,
        coverBmp: Bitmap?,
        isPlaying: Boolean,
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val prevPending = serviceActionIntent(ACTION_PREV, 101)
        val togglePending = serviceActionIntent(ACTION_TOGGLE, 102)
        val nextPending = serviceActionIntent(ACTION_NEXT, 103)
        val stopPending = serviceActionIntent(ACTION_STOP, 104)

        val builder = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(bookTitle)
            .setContentText(chapterTitle.ifBlank { "听书播放中" })
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentIntent(openAppIntent)
            .setOngoing(isPlaying)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, android.R.drawable.ic_media_previous),
                    "上一句",
                    prevPending,
                ).build(),
            )
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(
                        this,
                        if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                    ),
                    if (isPlaying) "暂停" else "播放",
                    togglePending,
                ).build(),
            )
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, android.R.drawable.ic_media_next),
                    "下一句",
                    nextPending,
                ).build(),
            )
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel),
                    "关闭",
                    stopPending,
                ).build(),
            )

        if (coverBmp != null) {
            builder.setLargeIcon(coverBmp)
        }
        val style = Notification.MediaStyle()
            .setShowActionsInCompactView(0, 1, 2)
        mediaSession?.sessionToken?.let { style.setMediaSession(it) }
        builder.setStyle(style)
        return builder.build()
    }

    private fun serviceActionIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, AudiobookPlaybackService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val existing = nm.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "听书播放控制",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "锁屏与通知栏听书播放控制"
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(channel)
    }

    private fun resolveCoverBitmap(coverPath: String?): Bitmap? {
        if (coverPath.isNullOrBlank()) return null
        if (coverPath == lastCoverPath && cachedCoverBitmap?.isRecycled == false) {
            return cachedCoverBitmap
        }
        val f = File(coverPath)
        if (!f.isFile || f.length() <= 0L) return null
        val decoded = runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.absolutePath, opts)
            var sample = 1
            while (opts.outWidth / (sample * 2) >= 256 && opts.outHeight / (sample * 2) >= 256) {
                sample *= 2
            }
            BitmapFactory.decodeFile(
                f.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sample },
            )
        }.getOrNull()
        if (decoded != null) {
            cachedCoverBitmap?.recycle()
            cachedCoverBitmap = decoded
            lastCoverPath = coverPath
        }
        return decoded
    }

    interface ActionBridge {
        fun onPlay()
        fun onPause()
        fun onTogglePlayPause()
        fun onPrevSentence()
        fun onNextSentence()
        fun onStop()
    }

    companion object {
        private const val CHANNEL_ID = "squartor_audiobook_playback"
        private const val NOTIFICATION_ID = 42071

        private const val ACTION_SYNC = "com.squartor.reader.action.AUDIO_SYNC"
        private const val ACTION_TOGGLE = "com.squartor.reader.action.AUDIO_TOGGLE"
        private const val ACTION_PREV = "com.squartor.reader.action.AUDIO_PREV"
        private const val ACTION_NEXT = "com.squartor.reader.action.AUDIO_NEXT"
        private const val ACTION_STOP = "com.squartor.reader.action.AUDIO_STOP"

        private const val EXTRA_BOOK_TITLE = "book_title"
        private const val EXTRA_CHAPTER_TITLE = "chapter_title"
        private const val EXTRA_COVER_PATH = "cover_path"
        private const val EXTRA_IS_PLAYING = "is_playing"
        private const val EXTRA_SPEECH_RATE = "speech_rate"

        @Volatile
        var actionBridge: ActionBridge? = null

        @Volatile
        private var activeInstance: AudiobookPlaybackService? = null

        fun sync(
            context: Context,
            bookTitle: String,
            chapterTitle: String,
            coverPath: String?,
            isPlaying: Boolean,
            speechRate: Float,
        ) {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, AudiobookPlaybackService::class.java).apply {
                action = ACTION_SYNC
                putExtra(EXTRA_BOOK_TITLE, bookTitle)
                putExtra(EXTRA_CHAPTER_TITLE, chapterTitle)
                putExtra(EXTRA_COVER_PATH, coverPath)
                putExtra(EXTRA_IS_PLAYING, isPlaying)
                putExtra(EXTRA_SPEECH_RATE, speechRate)
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appCtx.startForegroundService(intent)
                } else {
                    appCtx.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            activeInstance?.stopSelfSafe()
            runCatching {
                appCtx.stopService(Intent(appCtx, AudiobookPlaybackService::class.java))
            }
        }
    }
}
