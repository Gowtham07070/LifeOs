@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.lifeos.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifeos.core.EntryKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** The six pages under Finance, in the order of their chips. */
private enum class FinancePage(val label: String, val subtitle: String) {
    LEDGER("Ledger", "Your private ledger, kept on this phone."),
    ACCOUNTS("Accounts", "Estimated from your entries. LifeOS never connects to your bank."),
    PLANNING("Planning", "Limits for the month and money set aside."),
    BILLS("Bills", "Due dates on this phone. Nothing is paid automatically."),
    CAPTURED("Captured", "Payments LifeOS captured from your apps."),
    REPORTS("Reports", "Your recorded entries, not your bank balance."),
}

/** The four pages under Tasks, in the order of their chips. */
private enum class TaskPage(val label: String, val subtitle: String) {
    PERSONAL("Personal", "Make time for what matters."),
    HABITS("Habits", "Small things, every day."),
    COMPANY("Company", "Kept apart from your own money."),
    SHARED("Shared", "Tasks you share with friends."),
}

/** Settings rows that open a page of their own. */
private enum class SettingsPage(val title: String) {
    ACCOUNT("Google account"), BACKUP("Encrypted backup"), LOCK("App lock"), SYNC("Cloud sync"), REMINDERS("Reminders"),
}

private val Tabs = listOf("Home", "Finance", "Tasks", "Focus", "Settings")
private val TabIcons = listOf(R.drawable.nav_home, R.drawable.nav_wallet, R.drawable.nav_tasks, R.drawable.nav_focus, R.drawable.nav_settings)

class MainActivity : FragmentActivity() {
    private var locked by mutableStateOf(false)
    private var lockEnabledState by mutableStateOf(false)
    private var authenticating by mutableStateOf(false)
    private var lockError by mutableStateOf("")
    private var requestedTab by mutableIntStateOf(0)
    private var permissionSetup by mutableStateOf(false)
    private val lockPrefs by lazy { getSharedPreferences(AppLock.PREFS, MODE_PRIVATE) }
    private fun unlock(){ if(authenticating)return; authenticating=true;lockError=""; AppLock.authenticate(this,{authenticating=false;locked=false},{authenticating=false;lockError=it}) }
    override fun onStop(){super.onStop();if(lockPrefs.getBoolean("enabled",false)&&!authenticating)locked=true}
    override fun onNewIntent(intent:Intent){super.onNewIntent(intent);setIntent(intent);requestedTab=intent.getIntExtra("start_tab",0).coerceIn(0,4)}
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if(android.os.Build.VERSION.SDK_INT>=35) enableEdgeToEdge()
        else WindowCompat.setDecorFitsSystemWindows(window,true)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        lockEnabledState=lockPrefs.getBoolean("enabled",false)
        locked=lockEnabledState
        requestedTab=intent.getIntExtra("start_tab",0).coerceIn(0,4)
        val prefs = getSharedPreferences("appearance", MODE_PRIVATE)
        val setupPrefs=getSharedPreferences("permission_setup",MODE_PRIVATE)
        permissionSetup=!setupPrefs.getBoolean("v27_completed",false)
        setContent {
            var look by remember { mutableStateOf(AppLook.fromSaved(prefs.getString("palette", null))) }
            var mode by remember { mutableStateOf(AppearanceMode.fromSaved(prefs.getString("mode", null))) }
            val systemDark = isSystemInDarkTheme()
            val dark = when (mode) {
                AppearanceMode.SYSTEM -> systemDark
                AppearanceMode.LIGHT -> false
                AppearanceMode.DARK -> true
            }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            LifeTheme(look, dark) {
                var repo by remember { mutableStateOf<LifeRepository?>(null) }
                var failure by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    try { repo = withContext(Dispatchers.IO) { (application as LifeOSApplication).repository } }
                    catch (e: CancellationException) { throw e } catch (_: Exception) { failure = true }
                }
                Surface(modifier=Modifier.fillMaxSize().then(if(android.os.Build.VERSION.SDK_INT>=35)Modifier.safeDrawingPadding() else Modifier),color=MaterialTheme.colorScheme.background) {
                    val current = repo
                    if(locked) LockedScreen(authenticating, lockError, ::unlock)
                    else if(permissionSetup) PermissionSetup(onFinish={setupPrefs.edit().putBoolean("v27_completed",true).apply();permissionSetup=false})
                    else if(current != null) LifeScreen(current, look, mode, requestedTab,
                        onPermissionSetup={permissionSetup=true},
                        lockEnabled=lockEnabledState,
                        onLockChange={enabled->
                            if(AppLock.available(this)&&!authenticating){
                                authenticating=true;lockError=""
                                AppLock.authenticate(this,{authenticating=false;lockPrefs.edit().putBoolean("enabled",enabled).apply();lockEnabledState=enabled},{authenticating=false;lockError=it})
                            } else lockError="Set up a screen lock or fingerprint on your phone first."
                        }, lockError=lockError,
                        onLook = { look = it; prefs.edit().putString("palette", it.name).apply() },
                        onMode = { mode = it; prefs.edit().putString("mode", it.name).apply() })
                    else Box(Modifier.safeDrawingPadding().padding(24.dp)) {
                        Text(if(failure) "LifeOS couldn't open its storage on this phone. Your existing data has not been erased." else "Opening your private vault…",style=MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

@Composable private fun LockedScreen(authenticating: Boolean, error: String, onUnlock: () -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),verticalArrangement=Arrangement.spacedBy(14.dp,Alignment.CenterVertically),horizontalAlignment=Alignment.CenterHorizontally){
        Icon(painterResource(R.drawable.sunrise_mark),contentDescription=null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(48.dp))
        Text("LifeOS locked",style=MaterialTheme.typography.headlineMedium)
        Text("Unlock with your phone's screen lock.",style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
        StudioButton(enabled=!authenticating,onClick=onUnlock){Text("Unlock")}
        if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error,textAlign=TextAlign.Center)
    }
}

@Composable private fun LifeScreen(
    repo: LifeRepository, look: AppLook, mode: AppearanceMode, requestedTab:Int,
    onPermissionSetup:()->Unit,
    lockEnabled:Boolean,onLockChange:(Boolean)->Unit,lockError:String,
    onLook: (AppLook) -> Unit, onMode: (AppearanceMode) -> Unit
) {
    val context = LocalContext.current
    val expenses by repo.expenses.collectAsStateWithLifecycle(initialValue=emptyList())
    val accounts by repo.accounts.collectAsStateWithLifecycle(initialValue=emptyList())
    val captured by repo.paymentsAwaitingReview.collectAsStateWithLifecycle(initialValue=0)
    var tab by remember { mutableIntStateOf(requestedTab) }
    LaunchedEffect(requestedTab){tab=requestedTab}
    var financePage by remember { mutableStateOf(FinancePage.LEDGER) }
    var taskPage by remember { mutableStateOf(TaskPage.PERSONAL) }
    var focusSection by remember { mutableIntStateOf(0) }
    var focusVisit by remember { mutableIntStateOf(0) }
    var settingsPage by remember { mutableStateOf<SettingsPage?>(null) }
    var sheetOpen by remember { mutableStateOf(false) }
    var sheetEntry by remember { mutableStateOf<Expense?>(null) }
    var filter by remember { mutableStateOf<EntryKind?>(null) }
    var sharedRefresh by remember { mutableIntStateOf(0) }
    val shared by rememberSharedSummary(sharedRefresh)
    // Steps sent from Home wait in the encrypted queue; hide them until the next reload shows the new state.
    var sharedQueued by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(shared){ sharedQueued = sharedQueued.filterTo(mutableSetOf()){ id -> shared.needs.any{ it.stepKey == id } } }
    val sharedWaiting = shared.needs.count { it.stepKey !in sharedQueued } + shared.requests
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    LaunchedEffect(tab, financePage, taskPage, settingsPage){ listState.scrollToItem(0) }

    fun open(newTab: Int) { tab = newTab; settingsPage = null }
    fun openFinance(page: FinancePage) { financePage = page; open(1) }
    fun openTasks(page: TaskPage) { taskPage = page; open(2) }
    fun openFocus(section: Int) { focusSection = section; focusVisit++; open(3) }
    fun openSheet(entry: Expense?) { sheetEntry = entry; sheetOpen = true }

    BackHandler(enabled = settingsPage != null || tab != 0) {
        if (settingsPage != null) settingsPage = null else open(0)
    }

    if (sheetOpen) LedgerSheet(repo, accounts, sheetEntry, onDismiss = { sheetOpen = false; sheetEntry = null })

    val actions = HomeActions(
        onMoney = { openSheet(null) },
        onTask = { openTasks(TaskPage.PERSONAL) },
        onShare = { openTasks(TaskPage.SHARED) },
        onTasks = { openTasks(TaskPage.PERSONAL) },
        onHabits = { openTasks(TaskPage.HABITS) },
        onFocus = { openFocus(0) },
        onReels = { openFocus(3) },
        onCaptured = { openFinance(FinancePage.CAPTURED) },
        onReports = { openFinance(FinancePage.REPORTS) },
        onPlanning = { openFinance(FinancePage.PLANNING) },
        onLedger = { openFinance(FinancePage.LEDGER) },
        onSignIn = { open(4); settingsPage = SettingsPage.ACCOUNT },
        onEdit = { openSheet(it) },
        onSharedStep = { need ->
            val uid = shared.uid
            if (uid != null && need.stepKey !in sharedQueued) {
                sharedQueued = sharedQueued + need.stepKey
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { queueSharedStep(context, uid, need) }
                        snackbar.showSnackbar("${need.actionLabel}: ${need.task.title}. " + (need.friend?.let { "$it will see it once you're online." } ?: "Your friend will see it once you're online."))
                    } catch (e: CancellationException) { throw e } catch (_: Exception) {
                        sharedQueued = sharedQueued - need.stepKey
                        snackbar.showSnackbar("That step couldn't be saved. Try again from the Shared page.")
                    }
                }
            }
        },
    )

    Scaffold(containerColor=MaterialTheme.colorScheme.background,contentWindowInsets=WindowInsets(0,0,0,0),
        snackbarHost={SnackbarHost(snackbar)},
        topBar={ TopBar(onBell={ open(4) }) },
        bottomBar={ BottomNav(tab, sharedWaiting) { i -> if (i == 3) openFocus(0) else open(i) } }) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding(),contentAlignment=Alignment.TopCenter){
            val sidePadding=if(maxWidth<360.dp)14.dp else if(maxWidth<600.dp)18.dp else 24.dp
            LazyColumn(Modifier.widthIn(max=760.dp).fillMaxWidth().fillMaxHeight().padding(horizontal=sidePadding),state=listState,verticalArrangement=Arrangement.spacedBy(14.dp)) {
                item(key = "header") {
                    when (tab) {
                        0 -> HomeHeader()
                        1 -> PageHeader("Finance", financePage.subtitle)
                        2 -> PageHeader("Tasks and habits", taskPage.subtitle)
                        3 -> PageHeader("Focus", "Less scrolling. More living.")
                        else -> settingsPage?.let { page -> SubPageHeader(page.title) { settingsPage = null } } ?: PageHeader("Settings", "Your app, your preferences.")
                    }
                }
                when (tab) {
                    0 -> item(key = "home") { HomeScreen(repo, shared, sharedQueued, actions) }
                    1 -> {
                        item(key = "finance-chips") {
                            FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                                FinancePage.entries.forEach { page ->
                                    StudioChip(selected = financePage == page, onClick = { financePage = page }, label = { Text(page.label) },
                                        count = if (page == FinancePage.CAPTURED) captured else 0)
                                }
                            }
                        }
                        when (financePage) {
                            FinancePage.LEDGER -> {
                                item(key = "ledger-top") {
                                    LedgerTop(expenses, captured, filter, onFilter = { filter = it }, onAdd = { openSheet(null) },
                                        onCaptured = { financePage = FinancePage.CAPTURED })
                                }
                                val rows = expenses.filter { filter == null || it.kind == filter?.name }
                                if (rows.isEmpty()) item(key = "ledger-empty") {
                                    Text(if (expenses.isEmpty()) "Nothing in your ledger yet. Add what you spent or what came in, or approve a captured payment."
                                        else "No entries match this filter.",
                                        style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                items(rows, key = { it.id }) { e -> LedgerRow(e, accounts) { openSheet(e) } }
                            }
                            FinancePage.ACCOUNTS -> item(key = "accounts") { AccountsScreen(repo) }
                            FinancePage.PLANNING -> item(key = "planning") { PlanningScreen(repo) }
                            FinancePage.BILLS -> item(key = "bills") { BillsScreen(repo) }
                            FinancePage.CAPTURED -> item(key = "captured") { PaymentInboxScreen(repo) }
                            FinancePage.REPORTS -> item(key = "reports") { ReportsScreen(repo) }
                        }
                    }
                    2 -> {
                        item(key = "task-chips") {
                            FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                                TaskPage.entries.forEach { page ->
                                    StudioChip(selected = taskPage == page, onClick = { taskPage = page; if (page == TaskPage.SHARED) sharedRefresh++ },
                                        label = { Text(page.label) }, count = if (page == TaskPage.SHARED) sharedWaiting else 0)
                                }
                            }
                        }
                        when (taskPage) {
                            TaskPage.PERSONAL -> item(key = "personal") { AdvancedTasksScreen(repo) }
                            TaskPage.HABITS -> item(key = "habits") { HabitScreen(repo.habits) }
                            TaskPage.COMPANY -> item(key = "company") {
                                Column(verticalArrangement=Arrangement.spacedBy(14.dp)){
                                    CompanyScreen(repo.company)
                                    HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                                    CloudCompanyScreen()
                                }
                            }
                            TaskPage.SHARED -> item(key = "shared") { CloudFriendsScreen() }
                        }
                    }
                    3 -> item(key = "focus-$focusVisit") { FocusScreen(repo, focusSection) }
                    else -> item(key = "settings-${settingsPage?.name ?: "main"}") {
                        when (settingsPage) {
                            null -> SettingsHome(look, mode, onLook, onMode, lockEnabled,
                                onOpen = { settingsPage = it }, onPermissionSetup = onPermissionSetup)
                            SettingsPage.ACCOUNT -> CloudAccountScreen()
                            SettingsPage.BACKUP -> BackupScreen(repo.backup)
                            SettingsPage.SYNC -> CloudVaultScreen()
                            SettingsPage.REMINDERS -> ReminderSettings()
                            SettingsPage.LOCK -> AppLockPage(lockEnabled, onLockChange, lockError)
                        }
                    }
                }
                item(key = "end") { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable private fun TopBar(onBell: () -> Unit) {
    Surface(color=MaterialTheme.colorScheme.background){
        Row(Modifier.fillMaxWidth().padding(start=18.dp,end=12.dp,top=8.dp,bottom=8.dp),verticalAlignment=Alignment.CenterVertically){
            Icon(painterResource(R.drawable.sunrise_mark),contentDescription=null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(30.dp))
            Spacer(Modifier.width(9.dp))
            Text("LifeOS",style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
            IconButton(onClick=onBell,modifier=Modifier.size(48.dp)){
                Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh,CircleShape),contentAlignment=Alignment.Center){
                    Icon(painterResource(R.drawable.nav_bell),contentDescription="Notifications and account",modifier=Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable private fun BottomNav(tab: Int, tasksWaiting: Int, onSelect: (Int) -> Unit) {
    Surface(color=MaterialTheme.colorScheme.surfaceContainer){
        Row(Modifier.fillMaxWidth().selectableGroup().padding(horizontal=4.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
            Tabs.forEachIndexed{i,label->
                val selected=tab==i
                val tint=if(selected)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                val badge = if (i == 2) tasksWaiting else 0
                Column(Modifier.weight(1f).heightIn(min=60.dp).selectable(selected=selected,role=Role.Tab,onClick={onSelect(i)}).padding(vertical=4.dp,horizontal=1.dp)
                    .semantics{ if (badge > 0) contentDescription = "Open $label, $badge waiting on you" },
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                    Box(contentAlignment=Alignment.Center){
                        Box(Modifier.size(width=56.dp,height=32.dp).background(if(selected)MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,RoundedCornerShape(16.dp)),contentAlignment=Alignment.Center){
                            Icon(painterResource(TabIcons[i]),contentDescription=if(badge>0)null else "Open "+label,
                                tint=if(selected)MaterialTheme.colorScheme.onSecondaryContainer else tint,modifier=Modifier.size(22.dp))
                        }
                        if (badge > 0) CountBadge(badge, Modifier.align(Alignment.TopEnd).offset(x=2.dp,y=(-4).dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(label,style=MaterialTheme.typography.labelMedium,color=tint,maxLines=1,overflow=TextOverflow.Ellipsis,textAlign=TextAlign.Center)
                }
            }
        }
    }
}

@Composable private fun HomeHeader() {
    val now = LocalTime.now()
    val part = when { now.hour < 12 -> "morning"; now.hour < 17 -> "afternoon"; else -> "evening" }
    Column(Modifier.padding(top=4.dp)){
        Text(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Good $part, Gowtham",style=MaterialTheme.typography.headlineMedium,modifier=Modifier.semantics{heading()})
    }
}

@Composable private fun PageHeader(title: String, subtitle: String) {
    Column(Modifier.padding(top=4.dp)){
        Text(title,style=MaterialTheme.typography.headlineMedium,modifier=Modifier.semantics{heading()})
        Text(subtitle,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable private fun SubPageHeader(title: String, onBack: () -> Unit) {
    Row(Modifier.padding(top=2.dp),verticalAlignment=Alignment.CenterVertically){
        IconButton(onClick=onBack){Icon(painterResource(R.drawable.studio_back),contentDescription="Back to settings",modifier=Modifier.size(22.dp))}
        Text(title,style=MaterialTheme.typography.headlineMedium,modifier=Modifier.semantics{heading()})
    }
}

@Composable private fun LedgerTop(expenses: List<Expense>, captured: Int, filter: EntryKind?, onFilter: (EntryKind?) -> Unit, onAdd: () -> Unit, onCaptured: () -> Unit) {
    val zone = remember { ZoneId.systemDefault() }
    val month = remember(expenses) {
        runCatching {
            com.lifeos.core.FinanceReport.monthly(expenses.map { com.lifeos.core.ReportEntry(EntryKind.valueOf(it.kind), it.amountPaise, it.category, it.createdAt) },
                YearMonth.now(zone), zone)
        }.getOrNull()
    }
    Column(verticalArrangement=Arrangement.spacedBy(14.dp)){
        MonthHero(month)
        if (captured > 0) StudioBanner(if (captured == 1) "1 captured payment to approve" else "$captured captured payments to approve",
            "They reach your ledger only after you approve them.", "Review", onCaptured)
        StudioAccent(onClick=onAdd,modifier=Modifier.fillMaxWidth()){
            Icon(painterResource(R.drawable.studio_plus),contentDescription=null,modifier=Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp));Text("Add money")
        }
        StudioSection("Entries")
        FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            listOf<EntryKind?>(null,EntryKind.INCOME,EntryKind.EXPENSE).forEach { option ->
                StudioChip(selected=filter==option,onClick={onFilter(option)},label={Text(when(option){null->"All";EntryKind.INCOME->"Came in";EntryKind.EXPENSE->"Spent"})})
            }
        }
    }
}

@Composable private fun SettingsHome(
    look: AppLook, mode: AppearanceMode, onLook: (AppLook) -> Unit, onMode: (AppearanceMode) -> Unit,
    lockEnabled: Boolean, onOpen: (SettingsPage) -> Unit, onPermissionSetup: () -> Unit,
) {
    val context = LocalContext.current
    val capturePrefs = remember { context.getSharedPreferences("payment_detection", Context.MODE_PRIVATE) }
    var capturing by remember { mutableStateOf(capturePrefs.getBoolean("enabled", false)) }
    Column(verticalArrangement=Arrangement.spacedBy(14.dp)){
        StudioSection("Look")
        BoxWithConstraints {
            val columns = if (maxWidth < 300.dp) 1 else 2
            Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
                AppLook.entries.chunked(columns).forEach { row ->
                    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        row.forEach { option -> LookCard(option, option == look, Modifier.weight(1f)) { onLook(option) } }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
            listOf(AppearanceMode.LIGHT, AppearanceMode.DARK, AppearanceMode.SYSTEM).forEach { option ->
                StudioChip(selected=mode==option,onClick={onMode(option)},label={Text(option.label)})
            }
        }
        StudioSection("Your app")
        StudioCard(Modifier.fillMaxWidth()){Column(Modifier.padding(horizontal=6.dp,vertical=4.dp)){
            SettingsRow("Google account","Sign in to share tasks with friends",R.drawable.nav_settings){onOpen(SettingsPage.ACCOUNT)}
            SettingsDivider()
            SettingsRow("Encrypted backup","A locked copy you can restore",R.drawable.nav_settings){onOpen(SettingsPage.BACKUP)}
            SettingsDivider()
            Row(Modifier.fillMaxWidth().heightIn(min=64.dp).toggleable(value=capturing,role=Role.Switch,onValueChange={ capturing = it; capturePrefs.edit().putBoolean("enabled", it).apply() })
                .padding(horizontal=8.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
                StudioIcon(R.drawable.nav_wallet,size=36,tone=Tone.GOLD)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)){
                    Text("Capture payments",style=MaterialTheme.typography.titleSmall)
                    Text("Google Pay, PhonePe, Paytm",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked=capturing,onCheckedChange=null)
            }
            SettingsDivider()
            SettingsRow("App lock",if(lockEnabled)"On, asks for your screen lock" else "Asks for your screen lock",R.drawable.nav_settings){onOpen(SettingsPage.LOCK)}
            SettingsDivider()
            SettingsRow("Permissions","What LifeOS can see on this phone",R.drawable.nav_settings,onPermissionSetup)
            SettingsDivider()
            SettingsRow("Cloud sync","Optional, encrypted before it leaves the phone",R.drawable.nav_settings){onOpen(SettingsPage.SYNC)}
            SettingsDivider()
            SettingsRow("Reminders","When LifeOS may notify you",R.drawable.nav_bell){onOpen(SettingsPage.REMINDERS)}
        }}
    }
}

@Composable private fun SettingsDivider() = HorizontalDivider(Modifier.padding(start=56.dp),color=MaterialTheme.colorScheme.outlineVariant)

@Composable private fun SettingsRow(title: String, detail: String, icon: Int, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=64.dp).clickable(role=Role.Button,onClick=onClick).padding(horizontal=8.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
        StudioIcon(icon,size=36)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)){
            Text(title,style=MaterialTheme.typography.titleSmall)
            Text(detail,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(painterResource(R.drawable.studio_chevron),contentDescription=null,tint=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.size(18.dp))
    }
}

@Composable private fun LookCard(option: AppLook, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val border = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Column(modifier.heightIn(min=96.dp).background(MaterialTheme.colorScheme.surfaceContainerLow,RoundedCornerShape(18.dp))
        .border(if(selected)2.dp else 1.dp,border,RoundedCornerShape(18.dp))
        .selectable(selected=selected,role=Role.RadioButton,onClick=onClick).padding(14.dp),
        verticalArrangement=Arrangement.spacedBy(8.dp)){
        Row(horizontalArrangement=Arrangement.spacedBy((-6).dp)){
            option.swatches.forEach { c -> Box(Modifier.size(24.dp).background(c,CircleShape).border(2.dp,MaterialTheme.colorScheme.surfaceContainerLow,CircleShape)) }
            Spacer(Modifier.weight(1f))
            if (selected) Icon(painterResource(R.drawable.studio_check),contentDescription=null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(20.dp))
        }
        Column{
            Text(option.label,style=MaterialTheme.typography.titleSmall)
            Text(option.description,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable private fun AppLockPage(enabled: Boolean, onChange: (Boolean) -> Unit, error: String) {
    StudioCard(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f)){
                Text("Ask for my screen lock",style=MaterialTheme.typography.titleMedium)
                Text("LifeOS locks whenever you leave it, and opens with your PIN, pattern or fingerprint.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked=enabled,onCheckedChange=onChange)
        }
        if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
    }}
}
