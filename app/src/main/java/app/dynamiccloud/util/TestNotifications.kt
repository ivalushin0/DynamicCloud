package app.dynamiccloud.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.util.Log
import app.dynamiccloud.R
import app.dynamiccloud.core.defaultColor
import app.dynamiccloud.core.eventColor
import kotlinx.coroutines.launch

/**
 * Real notifications for checking the capsule end to end: a chat message with a working reply
 * action (the reply comes back to [TestReplyReceiver]) and a one-time code.
 */
object TestNotifications {
    const val TAG = "dc_test"
    private const val CHANNEL = "test"
    private const val CHANNEL_ONGOING = "test_ongoing"
    private const val KEY_REPLY = "reply"

    private fun channel(context: Context): NotificationManager {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Проверка капсулы", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ONGOING, "Проверка активностей", NotificationManager.IMPORTANCE_LOW))
        return nm
    }

    fun message(context: Context, text: String = "Привет! Как дела? Ответь прямо из капсулы 🙂") {
        val nm = channel(context)
        val anna = Person.Builder().setName("Анна").setKey("anna").build()
        val me = Person.Builder().setName("Я").build()
        val remote = RemoteInput.Builder(KEY_REPLY).setLabel("Ответить Анне").build()
        val replyIntent = PendingIntent.getBroadcast(
            context, 1, Intent(context, TestReplyReceiver::class.java),
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val reply = Notification.Action.Builder(Icon.createWithResource(context, R.drawable.ic_settings_entry), "Ответить", replyIntent)
            .addRemoteInput(remote)
            .setAllowGeneratedReplies(true)
            .build()
        val n = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_settings_entry)
            .setStyle(Notification.MessagingStyle(me).addMessage(text, System.currentTimeMillis(), anna))
            .setCategory(Notification.CATEGORY_MESSAGE)
            .addAction(reply)
            .setAutoCancel(true)
            .build()
        nm.notify(TAG, 1, n)
    }

    fun code(context: Context) {
        val n = Notification.Builder(context, CHANNEL.also { channel(context) })
            .setSmallIcon(R.drawable.ic_settings_entry)
            .setContentTitle("Банк")
            .setContentText("Код подтверждения: 482913. Никому его не сообщайте.")
            .setAutoCancel(true)
            .build()
        channel(context).notify(TAG, 2, n)
    }

    /** A taxi ride as an Android 16 Live Update (ProgressStyle): [step] 0..10, the car moves along. */
    fun ride(context: Context, step: Int) {
        val nm = channel(context)
        if (step > 10) {
            nm.cancel(TAG, 3)
            return
        }
        val style = Notification.ProgressStyle()
            .setStyledByProgress(false)
            .setProgress(step * 100)
            .setProgressTrackerIcon(Icon.createWithResource(context, R.drawable.ic_taxi_car))
            .setProgressSegments(
                listOf(
                    Notification.ProgressStyle.Segment(300).setColor(0xFF6DD58C.toInt()),
                    Notification.ProgressStyle.Segment(700).setColor(0xFFFDD663.toInt()),
                ),
            )
            .setProgressPoints(listOf(Notification.ProgressStyle.Point(300).setColor(0xFF6DD58C.toInt())))
        val minutes = (10 - step).coerceAtLeast(0)
        val n = Notification.Builder(context, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_taxi_car)
            .setContentTitle(if (minutes > 0) "Водитель в пути" else "Водитель на месте")
            .setContentText("Белый Kia Rio · А 123 ВС 77")
            .setStyle(style)
            .setOngoing(true)
            .setShortCriticalText(if (minutes > 0) "$minutes мин" else "Здесь")
            .setOnlyAlertOnce(true)
            .build()
        n.extras.putBoolean(Notification.EXTRA_REQUEST_PROMOTED_ONGOING, true)
        n.extras.putString("dc_demo_pkg", "ru.yandex.taxi")
        n.extras.putString("dc_demo_label", "Яндекс Go")
        nm.notify(TAG, 3, n)
    }

    /** A plain download with a percentage, like the Play Store or a browser. */
    fun download(context: Context, step: Int, transfer: Boolean = false) {
        val nm = channel(context)
        if (step > 10) {
            nm.cancel(TAG, 5)
            return
        }
        val n = Notification.Builder(context, CHANNEL_ONGOING)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(if (transfer) "Quick Share: 3 фото от Pixel" else "Скачивание: video.mp4")
            .setProgress(100, step * 10, false)
            .apply {
                if (transfer) {
                    val cancel = PendingIntent.getBroadcast(
                        context, 7, Intent(context, TestTrigger::class.java).putExtra("run", "transferstop"),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                    addAction(Notification.Action.Builder(null, "Отмена", cancel).build())
                }
            }
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        nm.notify(TAG, 5, n)
    }

    /** A voice recorder running for a while, with a stop button. */
    fun recording(context: Context) {
        val nm = channel(context)
        val stop = PendingIntent.getBroadcast(
            context, 6, Intent(context, TestTrigger::class.java).putExtra("run", "recordstop"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(context, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_settings_entry)
            .setContentTitle("Идёт запись")
            .setUsesChronometer(true)
            .setWhen(System.currentTimeMillis() - 83_000)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Остановить", stop).build())
            .build()
        nm.notify(TAG, 6, n)
    }

    /** Ongoing phone call test scenario. */
    fun call(context: Context, dialing: Boolean = false) {
        val nm = channel(context)
        val end = PendingIntent.getBroadcast(
            context, 8, Intent(context, TestTrigger::class.java).putExtra("run", "callstop"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(context, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_settings_entry)
            .setContentTitle("Анна")
            .setContentText(if (dialing) "Вызов…" else "Мобильный · HD")
            .setCategory(Notification.CATEGORY_CALL)
            .setUsesChronometer(!dialing)
            .apply { if (!dialing) setWhen(System.currentTimeMillis() - 94_000) }
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Микрофон", end).build())
            .addAction(Notification.Action.Builder(null, "Динамик", end).build())
            .addAction(Notification.Action.Builder(null, "Завершить", end).build())
            .build()
        nm.notify(TAG, 7, n)
    }

    /** Ringing alarm test scenario (mirrors Google Clock's notification payload). */
    fun alarm(context: Context) {
        val nm = channel(context)
        val dismiss = PendingIntent.getBroadcast(
            context, 10, Intent(context, TestTrigger::class.java).putExtra("run", "alarmstop"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(context, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_settings_entry)
            .setContentTitle("Будильник")
            .setContentText("пт 08:50 • Чтобы выключить, нажмите на кнопку")
            .setCategory(Notification.CATEGORY_ALARM)
            .setFullScreenIntent(dismiss, false)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Отложить", dismiss).build())
            .addAction(Notification.Action.Builder(null, "Выключить", dismiss).build())
            .build()
        nm.notify(TAG, 9, n)
    }

    /** Turn-by-turn navigation test scenario (Google Maps style). */
    fun navigation(context: Context) {
        val nm = channel(context)
        val stop = PendingIntent.getBroadcast(
            context, 9, Intent(context, TestTrigger::class.java).putExtra("run", "navstop"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(context, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_settings_entry)
            .setContentTitle("350 м")
            .setContentText("Поверните направо на ул. Тверская")
            .setCategory(Notification.CATEGORY_NAVIGATION)
            .setShortCriticalText("12 мин")
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Завершить", stop).build())
            .build()
        n.extras.putBoolean(Notification.EXTRA_REQUEST_PROMOTED_ONGOING, true)
        n.extras.putString("dc_demo_pkg", "com.google.android.apps.maps")
        nm.notify(TAG, 8, n)
    }

    fun cancel(context: Context, id: Int) = channel(context).cancel(TAG, id)

    fun onReply(context: Context, text: String) {
        Log.i(TAG, "reply received: $text")
        val n = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_settings_entry)
            .setContentTitle("Ответ доставлен")
            .setContentText(text)
            .setAutoCancel(true)
            .build()
        channel(context).notify(TAG, 1, n)
    }
}

/**
 * Test scenarios for checking from a computer (not exported; root can reach it):
 * `su -c am broadcast -n app.dynamiccloud/.util.TestTrigger --es run ride|message|code|download|record`.
 */
class TestTrigger : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ctx = context.applicationContext
        when (intent.getStringExtra("run")) {
            "message" -> TestNotifications.message(ctx)
            "code" -> TestNotifications.code(ctx)
            "record" -> TestNotifications.recording(ctx)
            "recordstop" -> TestNotifications.cancel(ctx, 6)
            "call" -> TestNotifications.call(ctx, dialing = false)
            "calldial" -> TestNotifications.call(ctx, dialing = true)
            "callstop" -> TestNotifications.cancel(ctx, 7)
            "alarm" -> {
                val stop = PendingIntent.getBroadcast(
                    ctx, 10, Intent(ctx, TestTrigger::class.java).putExtra("run", "alarmstop"),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                val live = app.dynamiccloud.core.TimerLive(
                    key = "dc_test_alarm",
                    pkg = "com.google.android.deskclock",
                    title = "Будильник",
                    base = System.currentTimeMillis(),
                    countDown = false,
                    running = false,
                    text = "пт 08:50 • Чтобы выключить, нажмите на кнопку",
                    actions = listOf(
                        app.dynamiccloud.core.NotifAction("Отложить", stop, null),
                        app.dynamiccloud.core.NotifAction("Выключить", stop, null),
                    ),
                    contentIntent = null,
                    ringing = true,
                )
                app.dynamiccloud.Island.hub.put(live)
            }
            "alarmstop" -> app.dynamiccloud.Island.hub.remove("dc_test_alarm")
            "nav" -> TestNotifications.navigation(ctx)
            "navstop" -> TestNotifications.cancel(ctx, 8)
            "ridestop" -> TestNotifications.cancel(ctx, 3)
            "privacy" -> app.dynamiccloud.Island.hub.put(app.dynamiccloud.core.PrivacyLive(true))
            "privacystop" -> app.dynamiccloud.Island.hub.remove("privacy")
            "buds" -> app.dynamiccloud.Island.hub.flashEvent(
                app.dynamiccloud.core.EventLive(
                    type = app.dynamiccloud.core.EventType.HEADPHONES_ON,
                    title = intent.getStringExtra("title") ?: "Pixel Buds Pro 2",
                    value = "90%",
                    color = app.dynamiccloud.core.EventType.HEADPHONES_ON.defaultColor,
                    progress = 0.9f,
                    buds = app.dynamiccloud.core.BudsBattery(left = 92, right = 88, case = 64, caseCharging = true),
                ),
            )
            "charging" -> app.dynamiccloud.Island.hub.flashEvent(
                app.dynamiccloud.core.EventLive(
                    type = app.dynamiccloud.core.EventType.CHARGING_ON,
                    title = "Турбозарядка",
                    value = "84%",
                    color = app.dynamiccloud.core.EventType.CHARGING_ON.defaultColor,
                    progress = 0.84f,
                    subtitle = "45 Вт · ~18 мин до 100%",
                ),
            )
            "notifstyle" -> {
                val style = runCatching { app.dynamiccloud.core.NotifStyle.valueOf(intent.getStringExtra("style").orEmpty()) }.getOrNull() ?: return
                app.dynamiccloud.Island.settings.update { it.copy(notifStyle = style) }
            }
            // `--es run playerbg --es bg SYSTEM`: switches the player background and opens the player.
            "playerbg" -> {
                val bg = runCatching { app.dynamiccloud.core.PlayerBackground.valueOf(intent.getStringExtra("bg").orEmpty()) }.getOrNull() ?: return
                app.dynamiccloud.Island.settings.update { it.copy(playerBackground = bg) }
                app.dynamiccloud.Island.hub.state.value.lives.values.firstOrNull { it is app.dynamiccloud.core.MediaLive }
                    ?.let { app.dynamiccloud.Island.hub.expand(it.key) }
            }
            "unlock" -> app.dynamiccloud.Island.scope.launch {
                app.dynamiccloud.Island.hub.put(app.dynamiccloud.core.LockLive(false, face = intent.getBooleanExtra("face", false)))
                kotlinx.coroutines.delay(1700)
                app.dynamiccloud.Island.hub.remove("lock")
            }
            // `--es run event --es type CHARGING_ON`: shows that event pill with sample words.
            "event" -> {
                val type = runCatching { app.dynamiccloud.core.EventType.valueOf(intent.getStringExtra("type").orEmpty()) }
                    .getOrDefault(app.dynamiccloud.core.EventType.CHARGING_ON)
                val title = intent.getStringExtra("title") ?: type.name
                val custom = intent.getStringExtra("color")?.let { (it.toLong(16) or 0xFF000000).toInt() }
                app.dynamiccloud.Island.hub.flashEvent(
                    app.dynamiccloud.core.EventLive(type, title, intent.getStringExtra("value").orEmpty(),
                        custom ?: app.dynamiccloud.Island.settings.value.eventColor(type, type.defaultColor), 0.8f),
                )
            }
            "transferstop" -> TestNotifications.cancel(ctx, 5)
            "ride", "download", "transfer" -> {
                val run = intent.getStringExtra("run")
                app.dynamiccloud.Island.scope.launch {
                    for (i in 0..11) {
                        if (run == "ride") TestNotifications.ride(ctx, i) else TestNotifications.download(ctx, i, transfer = run == "transfer")
                        kotlinx.coroutines.delay(2500)
                    }
                }
            }
        }
    }
}

class TestReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence("reply")?.toString() ?: return
        TestNotifications.onReply(context, text)
    }
}
