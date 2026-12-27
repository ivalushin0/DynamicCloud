package app.dynamiccloud.ui.island

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dynamiccloud.Island
import app.dynamiccloud.core.NotifAction
import app.dynamiccloud.core.NotificationLive
import app.dynamiccloud.service.NotifService
import app.dynamiccloud.util.copyToClipboard
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun BannerContent(n: NotificationLive, expanded: Boolean, replying: Boolean, gap: Dp, h: Dp, width: Dp) {
    val context = LocalContext.current
    val hub = Island.hub
    val settings by Island.settings.state.collectAsState()
    val scope = rememberCoroutineScope()
    val dragX = remember(n.key) { Animatable(0f) }
    val bodyText = n.messages.lastOrNull()?.second ?: n.text
    val canExpand = n.messages.size > 1 || n.picture != null || n.actions.isNotEmpty() || n.smartReplies.isNotEmpty() ||
        bodyText.length > 72 || bodyText.contains('\n')

    Column(
        Modifier
            .width(width)
            .offset { IntOffset(dragX.value.roundToInt(), 0) }
            .pointerInput(n.key) {
                detectTapGestures(
                    onTap = {
                        Island.actions.haptic()
                        if (!Island.actions.send(n.contentIntent)) Island.actions.launchApp(n.pkg)
                        hub.removeBanner(n.key)
                    },
                    onLongPress = { copyUseful(context, n) },
                )
            }
            .pointerInput(n.key) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (settings.swipeToDismiss && abs(dragX.value) > size.width * 0.28f) {
                                dragX.animateTo(if (dragX.value > 0) size.width.toFloat() else -size.width.toFloat())
                                if (n.clearable) NotifService.dismiss(n.key)
                                hub.removeBanner(n.key)
                            } else {
                                dragX.animateTo(0f)
                            }
                        }
                    },
                    onHorizontalDrag = { _, d -> scope.launch { dragX.snapTo(dragX.value + d) } },
                )
            }
            .pointerInput(n.key, expanded, canExpand) {
                val threshold = 40.dp.toPx()
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        if (total < -threshold) hub.clearBanners()
                        else if (total > threshold && canExpand && !expanded) hub.setBannerExpanded(true)
                    },
                    onVerticalDrag = { _, d -> total += d },
                )
            },
    ) {
        Spacer(Modifier.height(h + 4.dp))
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                BannerAvatar(n, Modifier.padding(top = 2.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            n.title, color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(n.appName, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        if (canExpand) {
                            Spacer(Modifier.width(8.dp))
                            Box(
                                Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                    .clickable {
                                        Island.actions.haptic()
                                        hub.setBannerExpanded(!expanded)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    if (expanded) "Свернуть" else "Развернуть",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    if (expanded && n.messages.size > 1) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            n.messages.forEach { (sender, text) ->
                                Text(
                                    buildAnnotatedString {
                                        if (sender.isNotEmpty() && sender != n.title) {
                                            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = Color.White)) {
                                                append("$sender: ")
                                            }
                                        }
                                        append(text)
                                    },
                                    color = Color(0xFFDADCE0),
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    } else {
                        Text(
                            bodyText,
                            color = Color(0xFFDADCE0),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = if (expanded) settings.maxLines else 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    // The code is offered right away, even on the small banner (like Pixel's "Copy code").
                    n.code?.let { code ->
                        Spacer(Modifier.height(10.dp))
                        Chip("Скопировать $code", Color(n.color), filled = true, icon = Icons.Rounded.ContentCopy) {
                            copyText(context, code)
                            hub.removeBanner(n.key)
                        }
                    }
                }
            }
            AnimatedVisibility(expanded) {
                Column {
                    n.picture?.let {
                        Spacer(Modifier.height(8.dp))
                        BitmapImage(it, Modifier.fillMaxWidth().heightIn(max = 220.dp), corner = 14.dp)
                    }
                    if (replying) {
                        ReplyField(n)
                    } else {
                        if (n.smartReplies.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            SmartReplies(n)
                        }
                        if (n.actions.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            ActionsRow(n)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BannerAvatar(n: NotificationLive, modifier: Modifier = Modifier) {
    Box(modifier.size(42.dp)) {
        if (n.avatar != null) {
            BitmapImage(n.avatar, Modifier.size(42.dp), corner = 21.dp)
            Box(
                Modifier.align(Alignment.BottomEnd).size(18.dp).clip(CircleShape).background(Color.Black),
                contentAlignment = Alignment.Center,
            ) { AppIcon(n.pkg, 14.dp) }
        } else if (n.code != null && n.pkg == Island.app.packageName) {
            Box(
                Modifier.size(42.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(Color(n.color).copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Key, null, tint = Color(n.color), modifier = Modifier.size(22.dp)) }
        } else {
            AppIcon(n.pkg, 42.dp)
        }
    }
}

/** A pill button with native Material 3 ripple feedback. */
@Composable
private fun Chip(text: String, color: Color, filled: Boolean = false, icon: ImageVector? = null, onClick: () -> Unit) {
    Surface(
        onClick = {
            Island.actions.haptic()
            onClick()
        },
        shape = CircleShape,
        color = if (filled) color else color.copy(alpha = 0.22f),
        modifier = Modifier.heightIn(min = 38.dp),
    ) {
        Box(Modifier.padding(horizontal = 16.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
            val onFill = onAccent(color)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(icon, null, tint = if (filled) onFill else color, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(text, color = if (filled) onFill else color, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ActionsRow(n: NotificationLive) {
    val hub = Island.hub
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(n.actions) { a ->
            Chip(a.title, Color(n.color)) {
                if (a.remoteInput != null) {
                    hub.setReplying(true)
                } else {
                    Island.actions.send(a.intent)
                    hub.removeBanner(n.key)
                }
            }
        }
    }
}

/** Android's suggested replies: one tap sends through the reply action. */
@Composable
private fun SmartReplies(n: NotificationLive) {
    val action = n.actions.firstOrNull { it.remoteInput != null } ?: return
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(n.smartReplies) { reply ->
            Surface(
                onClick = {
                    NotifService.reply(action, reply)
                    Island.actions.haptic(strong = true)
                    Island.hub.removeBanner(n.key)
                },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier.heightIn(min = 38.dp),
            ) {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
                    Text(reply, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun ReplyField(n: NotificationLive) {
    val hub = Island.hub
    val action: NotifAction = n.actions.firstOrNull { it.remoteInput != null } ?: return
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        // The window becomes focusable a frame after `replying` flips.
        delay(150)
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }
    fun send() {
        if (text.isBlank()) return
        NotifService.reply(action, text.trim())
        Island.actions.haptic()
        hub.setReplying(false)
        hub.removeBanner(n.key)
    }
    Row(
        Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = text,
            onValueChange = { text = it },
            textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
            cursorBrush = SolidColor(Color(n.color)),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
            maxLines = 4,
            modifier = Modifier.weight(1f).padding(vertical = 10.dp).focusRequester(focus),
            decorationBox = { inner ->
                if (text.isEmpty()) Text(action.remoteInput?.label?.toString() ?: "Ответ", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp)
                inner()
            },
        )
        IconButton(onClick = { hub.setReplying(false) }) { Icon(Icons.Rounded.Close, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        IconButton(onClick = { send() }) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(Color(n.color)), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Rounded.Send, null, tint = onAccent(Color(n.color)), modifier = Modifier.size(18.dp))
            }
        }
    }
}

private val CODE = Regex("""\b\d{4,8}\b""")
private val PHONE = Regex("""\+?\d[\d\s\-()]{8,}\d""")
private val EMAIL = Regex("""[\w.+-]+@[\w-]+\.[\w.]+""")

/** Long press copies a code, phone number or e-mail from the notification, else the whole text. */
private fun copyUseful(context: android.content.Context, n: NotificationLive) {
    val text = (n.messages.lastOrNull()?.second ?: n.text)
    copyText(context, n.code ?: CODE.find(text)?.value ?: PHONE.find(text)?.value ?: EMAIL.find(text)?.value ?: text)
}

private fun copyText(context: android.content.Context, text: String) {
    context.copyToClipboard(text, showToastOnLegacy = true)
    Island.actions.haptic(strong = true)
}
