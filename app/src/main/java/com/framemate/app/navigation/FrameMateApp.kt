package com.framemate.app.navigation

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.framemate.app.analysis.CompositionAnalyzer
import com.framemate.app.analysis.MlKitCompositionAnalyzer
import com.framemate.app.camera.ReferenceSlot
import com.framemate.app.travel.PersonPlacement
import com.framemate.app.data.PracticeRecord
import com.framemate.app.data.PracticeRepository
import com.framemate.app.data.User
import com.framemate.app.home.HomeScreen
import com.framemate.app.learn.CheckKind
import com.framemate.app.learn.LearnCameraScreen
import com.framemate.app.learn.LearnGoalScreen
import com.framemate.app.learn.LearningGoal
import com.framemate.app.learn.PrincipleScreen
import com.framemate.app.learn.ReportScreen
import com.framemate.app.photospot.PhotoSpotScreen
import com.framemate.app.records.RecordsScreen
import com.framemate.app.ui.components.FmBottomNav
import com.framemate.app.ui.components.MainTab
import com.framemate.app.ui.theme.FmColors
import com.framemate.app.ui.theme.FrameMateTheme

private object Routes {
    const val MAIN = "main"
    const val LEARN_GOAL = "learn/goal/{goal}"
    const val LEARN_CAMERA = "learn/camera/{goal}"
    const val REPORT = "learn/report/{id}?fromCamera={fromCamera}"
    const val PRINCIPLE = "principle/{kind}"
    const val FOLLOW = "follow"

    fun learnGoal(goal: LearningGoal) = "learn/goal/${goal.name}"
    fun learnCamera(goal: LearningGoal) = "learn/camera/${goal.name}"
    fun report(id: Long, fromCamera: Boolean) = "learn/report/$id?fromCamera=$fromCamera"
    fun principle(kind: CheckKind) = "principle/${kind.name}"
}

/**
 * 앱 전체 화면 연결 (UI 담당).
 *
 * 로그인 → 홈(하단 탭: 홈 · 여행지 · 학습 · 내 기록)
 * 학습: 목표 선택 → 학습 카메라 → 촬영 리포트, 카메라 ↔ 원리 상세
 * 따라 찍기: 기존 카메라 흐름([followFlow], 이지현) 그대로 사용
 *
 * @param analyzerFactory 학습 카메라용 분석기. 실제 분석 모듈이 합쳐지면 여기서 교체.
 */
@Composable
fun FrameMateApp(
    userId: String,
    email: String,
    onSignOut: () -> Unit,
    followFlow: @Composable (referenceUri: Uri?, slot: ReferenceSlot, placement: PersonPlacement?, onExit: () -> Unit) -> Unit,
    analyzerFactory: () -> CompositionAnalyzer = { MlKitCompositionAnalyzer() },
) {
    val context = LocalContext.current.applicationContext
    // 계정이 바뀌면 저장소(캐시·Firestore 경로)도 새로 만들어 이전 사용자 기록이 보이지 않게 한다.
    val practice = remember(userId) { PracticeRepository(context, userId) }
    DisposableEffect(practice) {
        val registration = practice.start()
        onDispose { registration.remove() }
    }
    val user = remember(userId, email) {
        User(
            email = email,
            name = email.substringBefore('@').ifBlank { "사용자" },
            provider = "이메일",
        )
    }

    FrameMateTheme {
        AppNavHost(userId, email, user, practice, onSignOut, followFlow, analyzerFactory)
    }
}

@Composable
private fun AppNavHost(
    userId: String,
    email: String,
    user: User,
    practice: PracticeRepository,
    onSignOut: () -> Unit,
    followFlow: @Composable (referenceUri: Uri?, slot: ReferenceSlot, placement: PersonPlacement?, onExit: () -> Unit) -> Unit,
    analyzerFactory: () -> CompositionAnalyzer,
) {
    val nav = rememberNavController()
    val records by practice.records.collectAsStateWithLifecycle()
    var followReferenceUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    // 홈 "따라 찍기"와 포토스팟 탭은 마지막 참고 사진을 따로 기억한다
    var followSlot by rememberSaveable { mutableStateOf(ReferenceSlot.FOLLOW) }
    // 하단 탭 상태를 여기서 들고 있어서, 촬영 결과 화면의 "홈으로"가 홈 탭으로 돌아갈 수 있다
    var mainTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    // 포토스팟에 저장된 실루엣 인물 위치 [x, y, 어깨 너비] (없으면 null)
    var followPlacement by rememberSaveable { mutableStateOf<FloatArray?>(null) }

    NavHost(nav, startDestination = Routes.MAIN) {
        composable(Routes.MAIN) {
            MainTabs(
                userId = userId,
                email = email,
                user = user,
                records = records,
                nav = nav,
                tab = mainTab,
                onTabChange = { mainTab = it },
                onSignOut = onSignOut,
                onStartFollowing = { uri, placement ->
                    followReferenceUri = uri
                    followPlacement = placement?.let { floatArrayOf(it.shoulderX, it.shoulderY, it.shoulderWidth) }
                    followSlot = ReferenceSlot.PHOTO_SPOT
                    nav.navigate(Routes.FOLLOW)
                },
                onStartWithoutReference = {
                    followReferenceUri = null
                    followPlacement = null
                    followSlot = ReferenceSlot.PHOTO_SPOT
                    nav.navigate(Routes.FOLLOW)
                },
                onStartFollowFromHome = {
                    followReferenceUri = null
                    followPlacement = null
                    followSlot = ReferenceSlot.FOLLOW
                    nav.navigate(Routes.FOLLOW)
                },
            )
        }

        composable(Routes.LEARN_GOAL, listOf(navArgument("goal") { type = NavType.StringType })) { entry ->
            LearnGoalScreen(
                initial = entry.goalArg(),
                onBack = { nav.popBackStack() },
                onStart = { nav.navigate(Routes.learnCamera(it)) },
            )
        }

        composable(Routes.LEARN_CAMERA, listOf(navArgument("goal") { type = NavType.StringType })) { entry ->
            val analyzer = remember(entry, analyzerFactory) { analyzerFactory() }
            DisposableEffect(analyzer) { onDispose { analyzer.close() } }
            LearnCameraScreen(
                initialGoal = entry.goalArg(),
                analyzer = analyzer,
                lastRecord = records.lastOrNull(),
                onClose = { nav.popBackStack(Routes.MAIN, inclusive = false) },
                onWhy = { nav.navigate(Routes.principle(it)) },
                onOpenRecord = { nav.navigate(Routes.report(it.id, fromCamera = true)) },
                onCaptured = { goal, coaching, file ->
                    val record = practice.add(goal, coaching, file.absolutePath)
                    nav.navigate(Routes.report(record.id, fromCamera = true))
                },
            )
        }

        composable(
            Routes.REPORT,
            listOf(
                navArgument("id") { type = NavType.LongType },
                navArgument("fromCamera") { type = NavType.BoolType; defaultValue = false },
            ),
        ) { entry ->
            val id = entry.arguments?.getLong("id") ?: 0L
            val fromCamera = entry.arguments?.getBoolean("fromCamera") ?: false
            val record = records.firstOrNull { it.id == id }
            if (record == null) {
                LaunchedEffect(id) { nav.popBackStack() }
                return@composable
            }
            ReportScreen(
                record = record,
                previous = practice.previousOf(record),
                onClose = { nav.popBackStack(Routes.MAIN, inclusive = false) },
                onRetake = {
                    if (fromCamera) {
                        nav.popBackStack()
                    } else {
                        nav.navigate(Routes.learnCamera(record.goal)) {
                            popUpTo(Routes.REPORT) { inclusive = true }
                        }
                    }
                },
                onSaved = { practice.markSaved(record.id) },
            )
        }

        composable(Routes.PRINCIPLE, listOf(navArgument("kind") { type = NavType.StringType })) { entry ->
            val kind = entry.arguments?.getString("kind")?.let { runCatching { CheckKind.valueOf(it) }.getOrNull() }
                ?: CheckKind.HEADROOM
            PrincipleScreen(kind, onBack = { nav.popBackStack() })
        }

        composable(Routes.FOLLOW) {
            // 따라 찍기도 학습 카메라와 같은 밝은 앱 테마를 쓴다
            val placement = followPlacement?.takeIf { it.size == 3 }?.let { PersonPlacement(it[0], it[1], it[2]) }
            followFlow(followReferenceUri, followSlot, placement) {
                // 촬영 결과 화면 "홈으로": 홈 탭으로 바꾸고 메인 화면까지 돌아감
                mainTab = MainTab.HOME
                nav.popBackStack(Routes.MAIN, inclusive = false)
            }
        }
    }
}

@Composable
private fun MainTabs(
    userId: String,
    email: String,
    user: User,
    records: List<PracticeRecord>,
    nav: NavHostController,
    tab: MainTab,
    onTabChange: (MainTab) -> Unit,
    onSignOut: () -> Unit,
    onStartFollowing: (Uri, PersonPlacement?) -> Unit,
    /** 포토스팟 탭의 "카메라 열기" */
    onStartWithoutReference: () -> Unit,
    /** 홈의 "따라 찍기" */
    onStartFollowFromHome: () -> Unit,
) {
    fun openTab(next: MainTab) {
        if (next == MainTab.LEARN) nav.navigate(Routes.learnGoal(records.lastOrNull()?.goal ?: LearningGoal.PORTRAIT))
        else onTabChange(next)
    }

    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when (tab) {
                MainTab.HOME, MainTab.LEARN -> HomeScreen(
                    userName = user.name,
                    records = records,
                    onProfile = { onTabChange(MainTab.RECORDS) },
                    onContinue = { nav.navigate(Routes.learnCamera(it)) },
                    onFollow = onStartFollowFromHome,
                    onTravel = { onTabChange(MainTab.TRAVEL) },
                    onLearn = { openTab(MainTab.LEARN) },
                    onOpenReport = { nav.navigate(Routes.report(it.id, fromCamera = false)) },
                    onSeeAllReports = { onTabChange(MainTab.RECORDS) },
                )
                // 앱 바깥(MainActivity)은 어두운 테마라서, 다른 탭처럼 밝은 배경과 글자색을 깔아 준다.
                MainTab.TRAVEL -> Surface(color = FmColors.SurfaceBase, contentColor = FmColors.Fg) {
                    PhotoSpotScreen(
                        userId = userId,
                        email = email,
                        onStartFollowing = onStartFollowing,
                        onStartWithoutReference = onStartWithoutReference,
                    )
                }
                MainTab.RECORDS -> RecordsScreen(
                    user = user,
                    records = records,
                    onBrowseSpots = { onTabChange(MainTab.TRAVEL) },
                    onSignOut = onSignOut,
                )
            }
        }
        FmBottomNav(selected = tab, onSelect = ::openTab)
    }
}

private fun androidx.navigation.NavBackStackEntry.goalArg(): LearningGoal =
    arguments?.getString("goal")?.let { runCatching { LearningGoal.valueOf(it) }.getOrNull() } ?: LearningGoal.PORTRAIT
