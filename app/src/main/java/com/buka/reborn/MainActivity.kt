package com.buka.reborn

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.buka.reborn.domain.model.ContentKind
import com.buka.reborn.ui.*
import com.buka.reborn.ui.theme.BukaColors
import com.buka.reborn.ui.theme.BukaTheme
import dagger.hilt.android.AndroidEntryPoint
import java.net.URLEncoder

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )
        setContent {
            BukaTheme {
                // 浅色状态栏 / 导航栏 + 页面浅灰底，内容自己避开系统栏
                val topBars = WindowInsets.statusBars.only(WindowInsetsSides.Top)
                val bottomBars = WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)
                Box(Modifier.fillMaxSize().background(BukaColors.Bg)) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(topBars)
                            .windowInsetsPadding(bottomBars),
                    ) {
                        BukaNavHost()
                    }
                }
            }
        }
    }
}

@Composable
private fun BukaNavHost() {
    val nav = rememberNavController()
    val mainVm: MainViewModel = hiltViewModel()

    fun openDetail(kind: ContentKind, pathWord: String, title: String) {
        nav.navigate("detail/${kind.value}/${URLEncoder.encode(pathWord, "UTF-8")}?title=${URLEncoder.encode(title, "UTF-8")}")
    }

    fun openReader(kind: ContentKind, pathWord: String, uuid: String, title: String) {
        nav.navigate(
            "reader/${kind.value}/${URLEncoder.encode(pathWord, "UTF-8")}/${URLEncoder.encode(uuid, "UTF-8")}?title=${
                URLEncoder.encode(title, "UTF-8")
            }",
        )
    }

    NavHost(navController = nav, startDestination = "main") {
        composable("main") {
            MainRoute(
                vm = mainVm,
                onOpenDetail = ::openDetail,
                onOpenReader = ::openReader,
                onOpenSettings = { nav.navigate("settings") },
                onOpenDownloads = { nav.navigate("downloads") },
                onOpenLogin = { nav.navigate("login") },
                onOpenAccount = { nav.navigate("account") },
            )
        }
        composable(
            "detail/{kind}/{pathWord}?title={title}",
            arguments = listOf(
                navArgument("kind") { type = NavType.StringType },
                navArgument("pathWord") { type = NavType.StringType },
                navArgument("title") { type = NavType.StringType; defaultValue = "" },
            ),
        ) {
            DetailRoute(
                onBack = { nav.popBackStack() },
                onOpenReader = ::openReader,
                onOpenDownloads = { _, _, _ -> nav.navigate("downloads") },
            )
        }
        composable(
            "reader/{kind}/{pathWord}/{chapterUuid}?title={title}",
            arguments = listOf(
                navArgument("kind") { type = NavType.StringType },
                navArgument("pathWord") { type = NavType.StringType },
                navArgument("chapterUuid") { type = NavType.StringType },
                navArgument("title") { type = NavType.StringType; defaultValue = "" },
            ),
        ) {
            ReaderRoute(onBack = { nav.popBackStack() })
        }
        composable("login") {
            LoginRoute(vm = mainVm, onBack = { nav.popBackStack() })
        }
        composable("account") {
            AccountRoute(
                vm = mainVm,
                onBack = { nav.popBackStack() },
                onOpenLogin = { nav.navigate("login") },
            )
        }
        composable("settings") {
            SettingsRoute(vm = mainVm, onBack = { nav.popBackStack() })
        }
        composable("downloads") {
            DownloadsRoute(vm = mainVm, onBack = { nav.popBackStack() })
        }
    }
}
