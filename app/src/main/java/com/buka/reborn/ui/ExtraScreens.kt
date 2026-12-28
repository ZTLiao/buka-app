package com.buka.reborn.ui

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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.buka.reborn.R
import com.buka.reborn.data.local.ReadMode
import com.buka.reborn.data.local.ReaderSettings
import com.buka.reborn.domain.model.ContentKind
import com.buka.reborn.ui.components.*
import com.buka.reborn.ui.theme.BukaColors
import com.buka.reborn.ui.theme.BukaTextSizes

/** 登录页：品牌 logo + 圆角卡片表单 */
@Composable
fun LoginRoute(
    onBack: () -> Unit,
    vm: MainViewModel = hiltViewModel(),
) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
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
            BukaTopBar("登录拷贝", onBack)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(28.dp))
                Image(
                    painter = painterResource(R.drawable.brand_logo),
                    contentDescription = "拷贝漫画",
                    modifier = Modifier.height(88.dp),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "拷贝漫画",
                    color = BukaColors.ListTitle,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "登录后同步收藏与阅读历史",
                    color = BukaColors.Text,
                    fontSize = BukaTextSizes.Info,
                )
                Spacer(Modifier.height(24.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(BukaColors.Card),
                ) {
                    BukaInput("拷贝漫画账号 / 邮箱", username, { username = it }, maxLength = 32)
                    HorizontalDivider(
                        color = BukaColors.Divider,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    BukaInput("密码", password, { password = it }, password = true, maxLength = 16, onDone = { doLogin() })
                }
                if (!message.isNullOrBlank()) {
                    Text(
                        message.orEmpty(),
                        color = BukaColors.Emphasize,
                        fontSize = BukaTextSizes.Info,
                        modifier = Modifier.fillMaxWidth().padding(start = 6.dp, top = 10.dp),
                    )
                }
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BukaSecondaryButton(
                        text = "注 册",
                        modifier = Modifier.weight(1f),
                        onClick = { doRegister() },
                    )
                    BukaPrimaryButton(
                        text = if (busy) "请稍候..." else "登 录",
                        modifier = Modifier.weight(1f),
                        enabled = !busy,
                        onClick = { doLogin() },
                    )
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    "登录后自动同步线上漫画与轻小说收藏、阅读历史",
                    color = BukaColors.Text,
                    fontSize = BukaTextSizes.Info,
                )
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun BukaInput(
    hint: String,
    value: String,
    onChange: (String) -> Unit,
    password: Boolean = false,
    maxLength: Int = Int.MAX_VALUE,
    onDone: (() -> Unit)? = null,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(54.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicTextField(
            value = value,
            onValueChange = { if (it.length <= maxLength) onChange(it) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = if (password) ImeAction.Done else ImeAction.Next),
            keyboardActions = KeyboardActions(onDone = {
                keyboard?.hide()
                onDone?.invoke()
            }),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            textStyle = TextStyle(color = BukaColors.ListTitle, fontSize = 15.sp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            decorationBox = { inner ->
                if (value.isEmpty()) Text(hint, color = BukaColors.Text, fontSize = 15.sp)
                inner()
            },
        )
    }
}

/** 个人中心：头像卡片 + 同步 / 退出登录 */
@Composable
fun AccountRoute(
    onBack: () -> Unit,
    onOpenLogin: () -> Unit,
    vm: MainViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsState()
    var status by remember { mutableStateOf<String?>(null) }
    BukaBackground {
        Column(Modifier.fillMaxSize()) {
            BukaTopBar("个人中心", onBack)
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                BukaCard(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        BukaAvatar(url = if (ui.loggedIn) ui.avatar else null, size = 76.dp)
                        Spacer(Modifier.height(12.dp))
                        Text(
                            if (ui.loggedIn) (ui.username ?: "已登录") else "未登录",
                            color = BukaColors.ListTitle,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (ui.loggedIn) "已登录 · 书架自动同步" else "登录后可同步线上书架",
                            color = BukaColors.Text,
                            fontSize = BukaTextSizes.Info,
                        )
                        Spacer(Modifier.height(20.dp))
                        if (ui.loggedIn) {
                            BukaPrimaryButton(
                                text = "同步线上书架",
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                status = "正在同步..."
                                vm.syncRemoteFavorites(ContentKind.COMIC)
                                vm.syncRemoteFavorites(ContentKind.NOVEL)
                                status = "同步完成"
                            }
                            Spacer(Modifier.height(10.dp))
                            BukaSecondaryButton(
                                text = "退出登录",
                                modifier = Modifier.fillMaxWidth(),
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
                        Text("账号说明", color = BukaColors.ListTitle, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "使用拷贝漫画账号登录后，收藏与阅读历史会在本机与线上同步。",
                            color = BukaColors.Text,
                            fontSize = BukaTextSizes.Info,
                            lineHeight = 18.sp,
                        )
                    }
                }
            }
        }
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
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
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
                    Text(
                        "当前 API 节点：${ui.host}\n剪切漫画 · 仅漫画与轻小说",
                        color = BukaColors.Text,
                        fontSize = BukaTextSizes.Info,
                        lineHeight = 18.sp,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                    )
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
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
        )
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(BukaColors.Card),
        ) {
            rows.forEachIndexed { idx, row ->
                Box(Modifier.fillMaxWidth().height(54.dp)) {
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
                                uncheckedTrackColor = Color(0xFFD8D8DE),
                                uncheckedBorderColor = Color(0xFFD8D8DE),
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
    vm: MainViewModel = hiltViewModel(),
) {
    val ui by vm.ui.collectAsState()
    BukaBackground {
        Column(Modifier.fillMaxSize()) {
            BukaTopBar("下载管理", onBack)
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(ui.downloads, key = { it.chapterUuid }) { dl ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(BukaColors.Card)
                            .padding(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BukaDrawable(
                                resId = if (dl.status == "complete") R.drawable.dl_complete else R.drawable.dl_waiting,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    dl.title,
                                    color = BukaColors.ListTitle,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val statusText = when (dl.status) {
                                    "complete" -> "已完成"
                                    "downloading" -> "下载中"
                                    "failed" -> "失败"
                                    else -> "等待中"
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "${dl.chapterName} · $statusText (${dl.downloaded}/${dl.total})",
                                    color = BukaColors.Text,
                                    fontSize = BukaTextSizes.Info,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "删除",
                                color = BukaColors.Emphasize,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { vm.deleteDownload(dl.chapterUuid) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                        if (dl.status == "downloading" && dl.total > 0) {
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { dl.downloaded.toFloat() / dl.total },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = BukaColors.Emphasize,
                                trackColor = BukaColors.EmphasizeSoft,
                            )
                        }
                    }
                }
                if (ui.downloads.isEmpty()) {
                    item {
                        BukaEmptyState("暂无下载任务", "在作品详情页点章节右侧的下载图标即可")
                    }
                }
            }
        }
    }
}
