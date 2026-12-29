package com.buka.reborn.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.buka.reborn.BuildConfig
import com.buka.reborn.R
import com.buka.reborn.data.local.ReadMode
import com.buka.reborn.domain.model.ContentKind
import com.buka.reborn.ui.components.*
import com.buka.reborn.ui.theme.BukaColors
import com.buka.reborn.ui.theme.BukaTextSizes

/** 登录页：品牌 logo + 圆角卡片表单（带图标与密码可见切换） */
@Composable
fun LoginRoute(
    onBack: () -> Unit,
    vm: MainViewModel = hiltViewModel(),
) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun doRegister() {
        if (busy) return
        if (username.isBlank() || password.isBlank()) {
            message = "请输入账号和密码"
            return
        }
        busy = true
        message = null
        vm.register(username, password) { result ->
            busy = false
            message = result.exceptionOrNull()?.message ?: "注册成功，已同步书架"
            if (result.isSuccess) onBack()
        }
    }

    fun doLogin() {
        if (busy) return
        if (username.isBlank() || password.isBlank()) {
            message = "请输入账号和密码"
            return
        }
        busy = true
        message = null
        vm.login(username, password) { result ->
            busy = false
            message = result.exceptionOrNull()?.message ?: "登录成功，已同步书架"
            if (result.isSuccess) onBack()
        }
    }

    BukaBackground {
        Column(Modifier.fillMaxSize()) {
            BukaTopBar("登录", onBack)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(30.dp))
                Image(
                    painter = painterResource(R.drawable.brand_logo),
                    contentDescription = "剪切漫画",
                    modifier = Modifier.height(84.dp),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "剪切漫画",
                    color = BukaColors.ListTitle,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    "登录后同步收藏与阅读历史",
                    color = BukaColors.Text,
                    fontSize = BukaTextSizes.Info,
                )
                Spacer(Modifier.height(26.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .shadow(1.dp, RoundedCornerShape(18.dp), ambientColor = BukaColors.Shadow, spotColor = BukaColors.Shadow)
                        .clip(RoundedCornerShape(18.dp))
                        .background(BukaColors.Card),
                ) {
                    BukaInput(
                        hint = "剪切漫画账号 / 邮箱",
                        value = username,
                        onChange = { username = it },
                        icon = Icons.Rounded.Person,
                        maxLength = 32,
                    )
                    HorizontalDivider(
                        color = BukaColors.Divider,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    BukaInput(
                        hint = "密码",
                        value = password,
                        onChange = { password = it },
                        icon = Icons.Rounded.Lock,
                        password = true,
                        showPassword = showPassword,
                        onTogglePassword = { showPassword = !showPassword },
                        maxLength = 16,
                        onDone = { doLogin() },
                    )
                }
                if (!message.isNullOrBlank()) {
                    Text(
                        message.orEmpty(),
                        color = BukaColors.Emphasize,
                        fontSize = BukaTextSizes.Info,
                        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 10.dp),
                    )
                }
                Spacer(Modifier.height(20.dp))
                BukaPrimaryButton(
                    text = if (busy) "请稍候..." else "登 录",
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    onClick = { doLogin() },
                )
                Spacer(Modifier.height(10.dp))
                BukaSecondaryButton(
                    text = "注 册",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { doRegister() },
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    "登录后自动同步线上漫画与轻小说收藏、阅读历史",
                    color = BukaColors.Text,
                    fontSize = BukaTextSizes.Info,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun BukaInput(
    hint: String,
    value: String,
    onChange: (String) -> Unit,
    icon: ImageVector,
    password: Boolean = false,
    showPassword: Boolean = true,
    onTogglePassword: (() -> Unit)? = null,
    maxLength: Int = Int.MAX_VALUE,
    onDone: (() -> Unit)? = null,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = BukaColors.Text,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        BasicTextField(
            value = value,
            onValueChange = { if (it.length <= maxLength) onChange(it) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = if (password) ImeAction.Done else ImeAction.Next),
            keyboardActions = KeyboardActions(onDone = {
                keyboard?.hide()
                onDone?.invoke()
            }),
            visualTransformation = if (password && !showPassword) PasswordVisualTransformation() else VisualTransformation.None,
            textStyle = TextStyle(color = BukaColors.ListTitle, fontSize = 15.sp),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text(hint, color = BukaColors.Text, fontSize = 15.sp)
                    inner()
                }
            },
        )
        if (password && onTogglePassword != null) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onTogglePassword),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (showPassword) "隐藏密码" else "显示密码",
                    tint = BukaColors.Text,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** 个人中心：头像卡片 + 收藏/历史统计 + 同步 / 退出登录 */
@Composable
fun AccountRoute(
    onBack: () -> Unit,
    onOpenLogin: () -> Unit,
    vm: MainViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsState()
    val context = LocalContext.current
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var showNicknameDialog by remember { mutableStateOf(false) }
    var nicknameInput by remember { mutableStateOf("") }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && !busy) {
            val bytes = readAvatarBytes(context, uri)
            if (bytes == null) {
                status = "图片读取失败，请换一张图片"
            } else {
                busy = true
                status = "正在上传头像..."
                vm.updateAvatar(bytes) { result ->
                    busy = false
                    status = result.getOrElse { "头像更新失败：${it.message ?: "网络异常"}" }
                }
            }
        }
    }
    BukaBackground {
        Column(Modifier.fillMaxSize()) {
            BukaTopBar("个人中心", onBack)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                BukaCard(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        BukaAvatar(url = if (ui.loggedIn) ui.avatar else null, size = 80.dp)
                        Spacer(Modifier.height(14.dp))
                        Text(
                            if (ui.loggedIn) (ui.username ?: "已登录") else "未登录",
                            color = BukaColors.ListTitle,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (ui.loggedIn) "已登录 · 书架与阅读进度自动同步" else "登录后可同步线上书架与阅读进度",
                            color = BukaColors.Text,
                            fontSize = BukaTextSizes.Info,
                        )
                        if (ui.loggedIn) {
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                ProfileActionChip("修改昵称", Icons.Rounded.Edit, enabled = !busy) {
                                    nicknameInput = ui.username.orEmpty()
                                    showNicknameDialog = true
                                }
                                ProfileActionChip("更换头像", Icons.Rounded.PhotoCamera, enabled = !busy) {
                                    status = null
                                    avatarPicker.launch("image/*")
                                }
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(BukaColors.CardAlt)
                                .padding(vertical = 12.dp),
                        ) {
                            AccountStat("收藏", ui.favorites.size, Modifier.weight(1f))
                            Box(
                                Modifier
                                    .width(1.dp)
                                    .height(30.dp)
                                    .background(BukaColors.Outline),
                            )
                            AccountStat("历史", ui.history.size, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(20.dp))
                        if (ui.loggedIn) {
                            BukaPrimaryButton(
                                text = if (busy) "请稍候..." else "同步线上书架与进度",
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !busy,
                                icon = Icons.Rounded.Sync,
                            ) {
                                busy = true
                                status = "正在同步书架与阅读进度..."
                                vm.syncCloud { ok ->
                                    busy = false
                                    status = if (ok) "同步完成" else "同步失败，请稍后重试"
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            BukaSecondaryButton(
                                text = "退出登录",
                                modifier = Modifier.fillMaxWidth(),
                                icon = Icons.Rounded.Logout,
                            ) {
                                vm.logout()
                                status = "已退出登录"
                            }
                        } else {
                            BukaPrimaryButton(
                                text = "登录 / 注册",
                                modifier = Modifier.fillMaxWidth(),
                            ) { onOpenLogin() }
                        }
                        if (status != null) {
                            Spacer(Modifier.height(12.dp))
                            Text(status.orEmpty(), color = BukaColors.Emphasize, fontSize = BukaTextSizes.Info)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                BukaCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Info,
                                contentDescription = null,
                                tint = BukaColors.Emphasize,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "账号说明",
                                color = BukaColors.ListTitle,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "使用剪切漫画账号登录后，收藏、阅读进度与头像昵称会在本机与线上同步。",
                            color = BukaColors.Text,
                            fontSize = BukaTextSizes.Info,
                            lineHeight = 19.sp,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
    if (showNicknameDialog) {
        AlertDialog(
            onDismissRequest = { if (!busy) showNicknameDialog = false },
            containerColor = BukaColors.Card,
            title = {
                Text("修改昵称", color = BukaColors.ListTitle, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            },
            text = {
                Column {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(BukaColors.CardAlt)
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        BasicTextField(
                            value = nicknameInput,
                            onValueChange = { if (it.length <= 20) nicknameInput = it },
                            singleLine = true,
                            textStyle = TextStyle(color = BukaColors.ListTitle, fontSize = 15.sp),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (nicknameInput.isEmpty()) {
                                    Text("输入新昵称（最多 20 字）", color = BukaColors.Text, fontSize = 14.sp)
                                }
                                inner()
                            },
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("昵称会同步到剪切漫画账号", color = BukaColors.Text, fontSize = BukaTextSizes.Small)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !busy && nicknameInput.trim().isNotEmpty(),
                    onClick = {
                        busy = true
                        status = "正在保存昵称..."
                        vm.updateNickname(nicknameInput) { result ->
                            busy = false
                            showNicknameDialog = false
                            status = result.fold(
                                onSuccess = { "昵称已更新" },
                                onFailure = { "昵称修改失败：${it.message ?: "网络异常"}" },
                            )
                        }
                    },
                ) {
                    Text("保存", color = BukaColors.Emphasize, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { if (!busy) showNicknameDialog = false }) {
                    Text("取消", color = BukaColors.Text)
                }
            },
        )
    }
}

@Composable
private fun ProfileActionChip(
    text: String,
    icon: ImageVector,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(BukaColors.EmphasizeSoft)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = BukaColors.Emphasize, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(text, color = BukaColors.Emphasize, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

/** 读取相册图片并压缩为 512px 以内的 JPEG 字节，用于上传头像 */
private fun readAvatarBytes(context: android.content.Context, uri: android.net.Uri): ByteArray? = runCatching {
    val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
    val decoded = BitmapFactory.decodeByteArray(raw, 0, raw.size) ?: return null
    val maxSide = 512
    val scale = minOf(1f, maxSide.toFloat() / maxOf(decoded.width, decoded.height))
    val scaled = if (scale < 1f) {
        Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * scale).toInt().coerceAtLeast(1),
            (decoded.height * scale).toInt().coerceAtLeast(1),
            true,
        )
    } else {
        decoded
    }
    val out = java.io.ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
    if (scaled !== decoded) scaled.recycle()
    decoded.recycle()
    out.toByteArray()
}.getOrNull()

@Composable
private fun AccountStat(label: String, value: Int, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value.toString(),
            color = BukaColors.ListTitle,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(2.dp))
        Text(label, color = BukaColors.Text, fontSize = BukaTextSizes.Small)
    }
}

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    vm: MainViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsState()
    val s = ui.settings
    BukaBackground {
        Column(Modifier.fillMaxSize()) {
            BukaTopBar("阅读设置", onBack)
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item {
                    ThemeModeSection(
                        current = ui.themeMode,
                        onSelect = { mode -> vm.setThemeMode(mode) },
                    )
                }
                item {
                    SettingsSection(
                        title = "阅读",
                        rows = listOf(
                            SettingsToggle("默认竖向滚动", s.readMode == ReadMode.VERT) { v ->
                                vm.updateSettings { it.copy(readMode = if (v) ReadMode.VERT else ReadMode.HORZ) }
                            },
                            SettingsToggle("章节倒序", s.reverseChapterOrder) { v ->
                                vm.updateSettings { it.copy(reverseChapterOrder = v) }
                            },
                            SettingsToggle("显示阅读信息栏", s.showInfoBar) { v ->
                                vm.updateSettings { it.copy(showInfoBar = v) }
                            },
                        ),
                    )
                }
                item {
                    SettingsSection(
                        title = "线路",
                        rows = listOf(
                            SettingsToggle("自动选择线路", s.regionAuto) { v ->
                                vm.updateSettings { it.copy(regionAuto = v) }
                            },
                            SettingsToggle("国内线路", s.mainland) { v ->
                                vm.updateSettings { it.copy(mainland = v) }
                            },
                        ),
                    )
                }
                item {
                    SettingsSection(
                        title = "轻小说",
                        rows = listOf(
                            SettingsToggle("字号放大（20sp）", s.fontSize >= 20) { v ->
                                vm.updateSettings { it.copy(fontSize = if (v) 20 else 18, lineHeight = if (v) 30 else 28) }
                            },
                        ),
                    )
                }
                item {
                    Column(Modifier.fillMaxWidth()) {
                        Text(
                            "关于",
                            color = BukaColors.Text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                        )
                        BukaCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "当前 API 节点",
                                        color = BukaColors.ListTitle,
                                        fontSize = 14.sp,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        ui.host.ifBlank { "自动" },
                                        color = BukaColors.Text,
                                        fontSize = BukaTextSizes.Info,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1.2f),
                                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                HorizontalDivider(color = BukaColors.Divider)
                                Spacer(Modifier.height(10.dp))
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "应用版本",
                                        color = BukaColors.ListTitle,
                                        fontSize = 14.sp,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        "剪切漫画 v${BuildConfig.VERSION_NAME}",
                                        color = BukaColors.Text,
                                        fontSize = BukaTextSizes.Info,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 全局外观：跟随系统 / 浅色 / 深色 */
@Composable
private fun ThemeModeSection(current: String, onSelect: (String) -> Unit) {
    val options = listOf(
        "system" to "跟随系统",
        "light" to "浅色",
        "dark" to "深色",
    )
    Column(Modifier.fillMaxWidth()) {
        Text(
            "外观",
            color = BukaColors.Text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        BukaCard(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                options.forEach { (value, label) ->
                    val selected = current == value
                    Box(
                        Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) BukaColors.EmphasizeSoft else Color.Transparent)
                            .clickable { onSelect(value) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            color = if (selected) BukaColors.Emphasize else BukaColors.Text,
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}

private data class SettingsToggle(val label: String, val checked: Boolean, val onChange: (Boolean) -> Unit)

@Composable
private fun SettingsSection(title: String, rows: List<SettingsToggle>) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            title,
            color = BukaColors.Text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        BukaCard(Modifier.fillMaxWidth()) {
            rows.forEachIndexed { idx, row ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clickable { row.onChange(!row.checked) },
                ) {
                    Row(
                        Modifier.fillMaxSize().padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            row.label,
                            color = BukaColors.ListTitle,
                            fontSize = 15.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = row.checked,
                            onCheckedChange = row.onChange,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = BukaColors.White,
                                checkedTrackColor = BukaColors.Emphasize,
                                checkedBorderColor = BukaColors.Emphasize,
                                uncheckedThumbColor = BukaColors.White,
                                uncheckedTrackColor = BukaColors.CardAlt,
                                uncheckedBorderColor = BukaColors.Outline,
                            ),
                        )
                    }
                    if (idx != rows.lastIndex) {
                        HorizontalDivider(
                            color = BukaColors.Divider,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(start = 16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DownloadsRoute(
    onBack: () -> Unit,
    onOpenReader: (ContentKind, String, String, String) -> Unit = { _, _, _, _ -> },
    vm: MainViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsState()
    BukaBackground {
        Column(Modifier.fillMaxSize()) {
            BukaTopBar("下载管理", onBack)
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(ui.downloads, key = { it.chapterUuid }) { dl ->
                    val statusText = when (dl.status) {
                        "complete" -> "已完成"
                        "downloading" -> "下载中"
                        "failed" -> "失败"
                        else -> "等待中"
                    }
                    val active = dl.status == "complete" || dl.status == "downloading"
                    val canRead = dl.status == "complete" && dl.kind == ContentKind.COMIC.value
                    BukaCard(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .then(
                                    if (canRead) {
                                        Modifier.clickable {
                                            onOpenReader(ContentKind.from(dl.kind), dl.pathWord, dl.chapterUuid, dl.title)
                                        }
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(14.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(if (active) BukaColors.EmphasizeSoft else BukaColors.CardAlt),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = when (dl.status) {
                                            "complete" -> Icons.Rounded.CheckCircle
                                            "downloading" -> Icons.Rounded.Download
                                            "failed" -> Icons.Rounded.ErrorOutline
                                            else -> Icons.Rounded.Schedule
                                        },
                                        contentDescription = null,
                                        tint = if (active) BukaColors.Emphasize else BukaColors.Text,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        dl.title,
                                        color = BukaColors.ListTitle,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        if (canRead) "${dl.chapterName} · 已下载 · 点击阅读"
                                        else "${dl.chapterName} · $statusText (${dl.downloaded}/${dl.total})",
                                        color = if (canRead) BukaColors.Emphasize else BukaColors.Text,
                                        fontSize = BukaTextSizes.Info,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Row(
                                    Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(BukaColors.EmphasizeSoft)
                                        .clickable { vm.deleteDownload(dl.chapterUuid) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        tint = BukaColors.Emphasize,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        "删除",
                                        color = BukaColors.Emphasize,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                            if (dl.status == "downloading" && dl.total > 0) {
                                Spacer(Modifier.height(10.dp))
                                LinearProgressIndicator(
                                    progress = { dl.downloaded.toFloat() / dl.total },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = BukaColors.Emphasize,
                                    trackColor = BukaColors.EmphasizeSoft,
                                )
                            }
                        }
                    }
                }
                if (ui.downloads.isEmpty()) {
                    item {
                        BukaEmptyState(
                            title = "暂无下载任务",
                            subtitle = "在作品详情页点章节右侧的下载图标即可",
                            icon = Icons.Rounded.Download,
                        )
                    }
                }
            }
        }
    }
}
