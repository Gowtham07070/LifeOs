@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.lifeos.app

import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import android.content.Intent
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifeos.core.Money
import com.lifeos.core.EntryKind
import com.lifeos.core.LedgerAmount
import com.lifeos.core.LedgerTotals
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException

private val MidnightDark = darkColorScheme(
    primary = Color(0xFFC4B5FD), onPrimary = Color(0xFF2B185E),
    primaryContainer = Color(0xFF493583), onPrimaryContainer = Color(0xFFEDE5FF),
    secondary = Color(0xFFB6C7F5), onSecondary = Color(0xFF20315A),
    secondaryContainer = Color(0xFF303F68), onSecondaryContainer = Color(0xFFDDE6FF),
    tertiary = Color(0xFFF5B8D5), onTertiary = Color(0xFF55223E),
    tertiaryContainer = Color(0xFF713653), onTertiaryContainer = Color(0xFFFFD9E9),
    background = Color(0xFF101321), onBackground = Color(0xFFEDEDF8),
    surface = Color(0xFF151929), onSurface = Color(0xFFEDEDF8),
    surfaceVariant = Color(0xFF30364C), onSurfaceVariant = Color(0xFFC2C7DB),
    surfaceContainerLowest = Color(0xFF0D101C), surfaceContainerLow = Color(0xFF191D2D),
    surfaceContainer = Color(0xFF1E2335), surfaceContainerHigh = Color(0xFF272C40),
    surfaceContainerHighest = Color(0xFF33394F), surfaceTint = Color(0xFFC4B5FD),
    outline = Color(0xFF8E95AD), outlineVariant = Color(0xFF444B63),
    inverseSurface = Color(0xFFEDEDF8), inverseOnSurface = Color(0xFF292D3D),
    inversePrimary = Color(0xFF6246B4),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6)
)

private val MidnightLight = lightColorScheme(
    primary = Color(0xFF6246B4), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE9DFFF), onPrimaryContainer = Color(0xFF241052),
    secondary = Color(0xFF485B91), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDDE5FF), onSecondaryContainer = Color(0xFF15254F),
    tertiary = Color(0xFF91436E), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFD9E9), onTertiaryContainer = Color(0xFF3C102A),
    background = Color(0xFFF8F7FC), onBackground = Color(0xFF191B2A),
    surface = Color(0xFFFBFAFF), onSurface = Color(0xFF191B2A),
    surfaceVariant = Color(0xFFE4E5F1), onSurfaceVariant = Color(0xFF474B61),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF3F1FA),
    surfaceContainer = Color(0xFFEDEBF6), surfaceContainerHigh = Color(0xFFE7E5F2),
    surfaceContainerHighest = Color(0xFFE1DFEE), surfaceTint = Color(0xFF6246B4),
    outline = Color(0xFF73778C), outlineVariant = Color(0xFFC6C8DA),
    inverseSurface = Color(0xFF303342), inverseOnSurface = Color(0xFFF2F1FA),
    inversePrimary = Color(0xFFC4B5FD),
    error = Color(0xFFBA1A1A), onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002)
)

private enum class AppPalette(val label: String, val description: String, val swatches: List<Color>) {
    OBSIDIAN("Obsidian Gold", "Warm gold on luxurious charcoal", listOf(Color(0xFF111110), Color(0xFF413521), Color(0xFFD9B873))),
    OCEAN("Ocean Blue", "Crisp blue on deep navy", listOf(Color(0xFF081525), Color(0xFF19477C), Color(0xFF63B3FF))),
    TITANIUM("Titanium Silver", "Minimal, cool metallic neutrals", listOf(Color(0xFF111418), Color(0xFF363E4A), Color(0xFFCED7E5))),
    MIDNIGHT("Midnight Lavender", "Soft lavender on midnight blue", listOf(Color(0xFF101321), Color(0xFF493583), Color(0xFFC4B5FD))),
    BURGUNDY("Burgundy Rose", "Warm editorial", listOf(Color(0xFF1D1019),Color(0xFF30202B),Color(0xFFE9A5BC))),
    COPPER("Solar Copper", "Warm modern", listOf(Color(0xFF171310),Color(0xFF2A231E),Color(0xFFFFA56B)))
}

private enum class AppearanceMode(val label: String) {
    SYSTEM("System"), LIGHT("Light"), DARK("Dark")
}

private data class PaletteColors(
    val primary: Long, val onPrimary: Long, val primaryContainer: Long, val onPrimaryContainer: Long,
    val secondary: Long, val onSecondary: Long, val secondaryContainer: Long, val onSecondaryContainer: Long,
    val tertiary: Long, val onTertiary: Long, val tertiaryContainer: Long, val onTertiaryContainer: Long,
    val background: Long, val surface: Long, val ink: Long, val variant: Long, val muted: Long,
    val lowest: Long, val low: Long, val container: Long, val high: Long, val highest: Long,
    val outline: Long, val outlineVariant: Long, val inverseSurface: Long, val inverseInk: Long, val inversePrimary: Long
) {
    fun scheme(dark: Boolean): ColorScheme {
        val base = if (dark) MidnightDark else MidnightLight
        return base.copy(
            primary = Color(primary), onPrimary = Color(onPrimary),
            primaryContainer = Color(primaryContainer), onPrimaryContainer = Color(onPrimaryContainer),
            secondary = Color(secondary), onSecondary = Color(onSecondary),
            secondaryContainer = Color(secondaryContainer), onSecondaryContainer = Color(onSecondaryContainer),
            tertiary = Color(tertiary), onTertiary = Color(onTertiary),
            tertiaryContainer = Color(tertiaryContainer), onTertiaryContainer = Color(onTertiaryContainer),
            background = Color(background), onBackground = Color(ink),
            surface = Color(surface), onSurface = Color(ink),
            surfaceVariant = Color(variant), onSurfaceVariant = Color(muted),
            surfaceContainerLowest = Color(lowest), surfaceContainerLow = Color(low),
            surfaceContainer = Color(container), surfaceContainerHigh = Color(high),
            surfaceContainerHighest = Color(highest), surfaceDim = Color(if (dark) lowest else high),
            surfaceBright = Color(if (dark) high else surface), surfaceTint = Color(primary),
            outline = Color(outline), outlineVariant = Color(outlineVariant),
            inverseSurface = Color(inverseSurface), inverseOnSurface = Color(inverseInk),
            inversePrimary = Color(inversePrimary)
        )
    }
}

private val ObsidianDark = PaletteColors(
    0xFFD9B873, 0xFF362703, 0xFF54401B, 0xFFFFE6AC,
    0xFFC8BBA1, 0xFF342C20, 0xFF4B4132, 0xFFECE0CB,
    0xFFE4B7A1, 0xFF492B20, 0xFF654235, 0xFFFFDBCA,
    0xFF111110, 0xFF171614, 0xFFF5F0E7, 0xFF3B352B, 0xFFC9BFAE,
    0xFF0D0D0C, 0xFF1C1A17, 0xFF22211F, 0xFF2C2924, 0xFF38332A,
    0xFF9B907E, 0xFF4E473B, 0xFFF5F0E7, 0xFF302A23, 0xFF765817
).scheme(true)
private val ObsidianLight = PaletteColors(
    0xFF765817, 0xFFFFFFFF, 0xFFFFE7B4, 0xFF322200,
    0xFF6A5B42, 0xFFFFFFFF, 0xFFF2E3C8, 0xFF261D0E,
    0xFF83523E, 0xFFFFFFFF, 0xFFFFDBCA, 0xFF35180C,
    0xFFFAF7F0, 0xFFFFFCF6, 0xFF252019, 0xFFECE3D3, 0xFF51483A,
    0xFFFFFFFF, 0xFFF6F0E5, 0xFFF0E9DB, 0xFFEAE1D3, 0xFFE2D8C8,
    0xFF807564, 0xFFD0C5B3, 0xFF363027, 0xFFF8F1E5, 0xFFD9B873
).scheme(false)
private val OceanDark = PaletteColors(
    0xFF63B3FF, 0xFF082F53, 0xFF19477C, 0xFFD8EBFF,
    0xFFAFC8E7, 0xFF20354D, 0xFF354C68, 0xFFDCEBFF,
    0xFFC2B9F2, 0xFF352C61, 0xFF504479, 0xFFE8E1FF,
    0xFF081525, 0xFF0E1D30, 0xFFE7F3FF, 0xFF293D54, 0xFFAFC4DA,
    0xFF06111F, 0xFF102137, 0xFF14283F, 0xFF1C314B, 0xFF283D56,
    0xFF849BB4, 0xFF384D65, 0xFFE7F3FF, 0xFF20354D, 0xFF075F9F
).scheme(true)
private val OceanLight = PaletteColors(
    0xFF075F9F, 0xFFFFFFFF, 0xFFD1E7FF, 0xFF00294B,
    0xFF435D7A, 0xFFFFFFFF, 0xFFD7E7FC, 0xFF172D46,
    0xFF60538E, 0xFFFFFFFF, 0xFFE8E1FF, 0xFF221544,
    0xFFF4F8FD, 0xFFFAFCFF, 0xFF17283B, 0xFFE0E9F3, 0xFF40556D,
    0xFFFFFFFF, 0xFFEDF4FC, 0xFFE7EFF8, 0xFFDFE9F4, 0xFFD7E2F0,
    0xFF6D8198, 0xFFBBC9DB, 0xFF293C51, 0xFFEDF5FF, 0xFF63B3FF
).scheme(false)
private val TitaniumDark = PaletteColors(
    0xFFCED7E5, 0xFF252D39, 0xFF363E4A, 0xFFEDF2FA,
    0xFFB8C5D8, 0xFF283342, 0xFF384657, 0xFFDFE8F5,
    0xFFC9BFE0, 0xFF362E4A, 0xFF4D435F, 0xFFECE4FA,
    0xFF111418, 0xFF191D23, 0xFFF3F6FC, 0xFF333A45, 0xFFB9C2D0,
    0xFF0D1014, 0xFF1C2027, 0xFF22262D, 0xFF2B3039, 0xFF363C46,
    0xFF909BAA, 0xFF444D5A, 0xFFF3F6FC, 0xFF2B3039, 0xFF4C586A
).scheme(true)
private val TitaniumLight = PaletteColors(
    0xFF4C586A, 0xFFFFFFFF, 0xFFE0E7F1, 0xFF1A2432,
    0xFF536176, 0xFFFFFFFF, 0xFFDFE7F3, 0xFF1D293A,
    0xFF685A80, 0xFFFFFFFF, 0xFFECE3FC, 0xFF2B2040,
    0xFFF5F6F8, 0xFFFCFCFD, 0xFF1C232D, 0xFFE3E7EE, 0xFF495463,
    0xFFFFFFFF, 0xFFF0F2F5, 0xFFEAEDF1, 0xFFE3E7ED, 0xFFDCE1E8,
    0xFF747F8E, 0xFFC3CBD6, 0xFF303843, 0xFFF0F3F8, 0xFFCED7E5
).scheme(false)

private fun AppPalette.colors(dark:Boolean):ColorScheme {
    val base=when(this){
        AppPalette.OBSIDIAN->if(dark)ObsidianDark else ObsidianLight
        AppPalette.OCEAN->if(dark)OceanDark else OceanLight
        AppPalette.TITANIUM->if(dark)TitaniumDark else TitaniumLight
        AppPalette.MIDNIGHT,AppPalette.BURGUNDY,AppPalette.COPPER->if(dark)MidnightDark else MidnightLight
    }
    val tokens=when(this){
        AppPalette.OBSIDIAN->if(dark)longArrayOf(0xff111110,0xff22211f,0xffd9b873,0xfff8e9c8,0xffbdb5a5,0xff413521) else longArrayOf(0xfffbf8f0,0xffffffff,0xff795819,0xff302615,0xff766a54,0xffefe1bc)
        AppPalette.OCEAN->if(dark)longArrayOf(0xff081525,0xff14283f,0xff63b3ff,0xffe7f3ff,0xffa5bcd6,0xff19477c) else longArrayOf(0xffeef5fc,0xffffffff,0xff175caa,0xff122c46,0xff536c85,0xffd3e8fb)
        AppPalette.TITANIUM->if(dark)longArrayOf(0xff111418,0xff22262d,0xffced7e5,0xfff3f6fc,0xffadb6c4,0xff363e4a) else longArrayOf(0xfff1f3f6,0xffffffff,0xff445467,0xff172230,0xff657180,0xffe0e6ee)
        AppPalette.MIDNIGHT->if(dark)longArrayOf(0xff101321,0xff1e2335,0xffc4b5fd,0xfff5efff,0xffb9b7d0,0xff493583) else longArrayOf(0xfff8f7fc,0xffffffff,0xff6246b4,0xff25203a,0xff706783,0xffe9e0ff)
        AppPalette.BURGUNDY->if(dark)longArrayOf(0xff1d1019,0xff30202b,0xffe9a5bc,0xffffe9f0,0xffc8a6b7,0xff642f47) else longArrayOf(0xfffff5f7,0xffffffff,0xffa13c62,0xff442235,0xff865b6c,0xfff5d9e3)
        AppPalette.COPPER->if(dark)longArrayOf(0xff171310,0xff2a231e,0xffffa56b,0xfffff0e4,0xffc8b09f,0xff693b20) else longArrayOf(0xfffdf5ee,0xffffffff,0xffa84915,0xff402518,0xff886653,0xfff8ddca)
    }.map{Color(it)}
    return base.copy(background=tokens[0],surface=tokens[1],surfaceContainer=tokens[1],surfaceContainerLow=tokens[1],surfaceContainerHigh=tokens[5],primary=tokens[2],onPrimary=if(dark)tokens[0] else Color.White,onBackground=tokens[3],onSurface=tokens[3],onSurfaceVariant=tokens[4],primaryContainer=tokens[5],onPrimaryContainer=tokens[3],secondaryContainer=tokens[5],onSecondaryContainer=tokens[3],outline=tokens[4])
}

@Composable
private fun AppearanceSettings(
    palette: AppPalette, mode: AppearanceMode,
    onPalette: (AppPalette) -> Unit, onMode: (AppearanceMode) -> Unit
) {
    Text("Appearance", style = MaterialTheme.typography.headlineMedium)
    Text("Make LifeOS yours. Changes are saved on this device.", style = MaterialTheme.typography.bodyMedium)
    Spacer(Modifier.height(8.dp))
    Text("Colour theme", style = MaterialTheme.typography.titleMedium)
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AppPalette.entries.forEach { option ->
            Card(
                modifier = Modifier.fillMaxWidth().selectable(
                    selected = palette == option, onClick = { onPalette(option) }, role = Role.RadioButton
                ),
                colors = CardDefaults.cardColors(containerColor = if (palette == option)
                    MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(option.label, style = MaterialTheme.typography.titleMedium)
                        Text(option.description, style = MaterialTheme.typography.bodySmall)
                        FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                            option.swatches.forEach { swatch ->
                                Box(Modifier.size(23.dp).background(swatch, CircleShape)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
                            }
                        }
                    }
                    RadioButton(selected = palette == option, onClick = null)
                }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Text("Display mode", style = MaterialTheme.typography.titleMedium)
    Column(Modifier.selectableGroup()) {
        AppearanceMode.entries.forEach { option ->
            Row(
                Modifier.fillMaxWidth().selectable(mode == option, onClick = { onMode(option) }, role = Role.RadioButton)
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = mode == option, onClick = null)
                Spacer(Modifier.width(12.dp))
                Text(option.label)
            }
        }
    }
    Text("No internet connection is needed to change your theme.", style = MaterialTheme.typography.bodySmall)
}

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
        permissionSetup=!setupPrefs.getBoolean("v26_completed",false)
        setContent {
            var palette by remember { mutableStateOf(AppPalette.entries.firstOrNull { it.name == prefs.getString("palette", null) } ?: AppPalette.OBSIDIAN) }
            var mode by remember { mutableStateOf(AppearanceMode.entries.firstOrNull { it.name == prefs.getString("mode", null) } ?: AppearanceMode.DARK) }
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
            MaterialTheme(colorScheme = palette.colors(dark), shapes=Shapes(small=RoundedCornerShape(12.dp),medium=RoundedCornerShape(16.dp),large=RoundedCornerShape(20.dp),extraLarge=RoundedCornerShape(24.dp))) {
                var repo by remember { mutableStateOf<LifeRepository?>(null) }
                var failure by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    try { repo = withContext(Dispatchers.IO) { (application as LifeOSApplication).repository } }
                    catch (e: CancellationException) { throw e } catch (_: Exception) { failure = true }
                }
                Surface(modifier=Modifier.fillMaxSize().then(if(android.os.Build.VERSION.SDK_INT>=35)Modifier.safeDrawingPadding() else Modifier),color=MaterialTheme.colorScheme.background) {
                    val current = repo
                    if(locked) Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
                        Text("LifeOS locked",style=MaterialTheme.typography.headlineMedium)
                        Button(enabled=!authenticating,onClick={unlock()}){Text("Unlock")}
                        if(lockError.isNotBlank())Text(lockError)
                    } else if(permissionSetup) PermissionSetup(onFinish={setupPrefs.edit().putBoolean("v26_completed",true).apply();permissionSetup=false})
                    else if(current != null) LifeScreen(current, palette, mode, requestedTab,
                        onPermissionSetup={permissionSetup=true},
                        lockEnabled=lockEnabledState,
                        onLockChange={enabled->
                            if(AppLock.available(this)&&!authenticating){
                                authenticating=true;lockError=""
                                AppLock.authenticate(this,{authenticating=false;lockPrefs.edit().putBoolean("enabled",enabled).apply();lockEnabledState=enabled},{authenticating=false;lockError=it})
                            } else lockError="Set up a device screen lock or biometric first."
                        }, lockError=lockError,
                        onPalette = { palette = it; prefs.edit().putString("palette", it.name).apply() },
                        onMode = { mode = it; prefs.edit().putString("mode", it.name).apply() }) else Box(Modifier.safeDrawingPadding().padding(24.dp)) { Text(if(failure) "Local storage could not be initialized. Existing data has not been erased." else "Opening local vault…") }
                }
            }
        }
    }
}
@Composable private fun LifeScreen(
    repo: LifeRepository, palette: AppPalette, mode: AppearanceMode, requestedTab:Int,
    onPermissionSetup:()->Unit,
    lockEnabled:Boolean,onLockChange:(Boolean)->Unit,lockError:String,
    onPalette: (AppPalette) -> Unit, onMode: (AppearanceMode) -> Unit
) {
    val expenses by repo.expenses.collectAsStateWithLifecycle(initialValue=emptyList())
    val tasks by repo.tasks.collectAsStateWithLifecycle(initialValue=emptyList())
    val pending by repo.pending.collectAsStateWithLifecycle(initialValue=0)
    val accounts by repo.accounts.collectAsStateWithLifecycle(initialValue=emptyList())
    var accountId by remember { mutableStateOf<String?>(null) }
    var showAccounts by remember { mutableStateOf(false) }
    var showPlanning by remember { mutableStateOf(false) }
    var showBills by remember { mutableStateOf(false) }
    var showInbox by remember { mutableStateOf(false) }
    var showReports by remember { mutableStateOf(false) }
    var showEntry by remember { mutableStateOf(false) }
    val listState=rememberLazyListState()
    var tab by remember { mutableIntStateOf(requestedTab) }
    LaunchedEffect(requestedTab){tab=requestedTab}
    LaunchedEffect(tab,showAccounts,showPlanning,showBills,showInbox,showReports,showEntry){listState.scrollToItem(0)}
    var taskSection by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf("") }; var amount by remember { mutableStateOf("") }; var error by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    var kind by remember { mutableStateOf(EntryKind.EXPENSE) }
    var category by remember { mutableStateOf("Other") }
    var filter by remember { mutableStateOf<EntryKind?>(null) }
    var editing by remember { mutableStateOf<Expense?>(null) }
    var deleting by remember { mutableStateOf<Expense?>(null) }
    val totals = remember(expenses) { runCatching { LedgerTotals.summarize(expenses.map { LedgerAmount(EntryKind.valueOf(it.kind),it.amountPaise) }) }.getOrNull() }
    fun resetEntry() { editing=null; name=""; amount=""; kind=EntryKind.EXPENSE; category="Other"; accountId=null }
    val scope = rememberCoroutineScope()
    fun perform(block: suspend () -> Unit) { scope.launch { busy=true; error=""; try { block() } catch(e:CancellationException){throw e} catch(_:Exception){error="Unable to save. Check input and try again."} finally {busy=false} } }
    deleting?.let { row ->
        AlertDialog(onDismissRequest={if(!busy) deleting=null},title={Text("Delete transaction?")},
            text={Text(row.title+" · "+Money.display(row.amountPaise))},
            confirmButton={TextButton(enabled=!busy,onClick={perform { repo.removeEntry(row); if(editing?.id==row.id) resetEntry(); deleting=null }}){Text("Delete")}},
            dismissButton={TextButton(enabled=!busy,onClick={deleting=null}){Text("Cancel")}})
    }
    Scaffold(containerColor=MaterialTheme.colorScheme.background,contentWindowInsets=WindowInsets(0,0,0,0),topBar={
        Surface(color=MaterialTheme.colorScheme.background){Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
            Icon(painterResource(R.drawable.orbit_mark),contentDescription=null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(35.dp))
            Spacer(Modifier.width(8.dp));Text("LifeOS",style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
            IconButton(onClick={tab=4;showEntry=false}){Icon(painterResource(R.drawable.nav_bell),contentDescription="Notification and account settings",modifier=Modifier.size(22.dp))}
        }}
    },bottomBar={
        Surface(color=MaterialTheme.colorScheme.surfaceContainer,tonalElevation=3.dp){
            Row(Modifier.fillMaxWidth().selectableGroup().padding(horizontal=4.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
                listOf("Home","Finance","Tasks","Focus","Settings").forEachIndexed{i,label->
                    val selected=tab==i
                    val tint=if(selected)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    Column(Modifier.weight(1f).heightIn(min=56.dp).selectable(selected=selected,enabled=!busy,role=Role.Tab,onClick={tab=i;resetEntry();showAccounts=false;showPlanning=false;showBills=false;showInbox=false;showReports=false;showEntry=false;error=""}).padding(vertical=3.dp,horizontal=1.dp),
                        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                        Icon(painterResource(listOf(R.drawable.nav_home,R.drawable.nav_wallet,R.drawable.nav_tasks,R.drawable.nav_focus,R.drawable.nav_settings)[i]),contentDescription="Open "+label,tint=tint,modifier=Modifier.size(20.dp))
                        Spacer(Modifier.height(3.dp))
                        Text(label,style=MaterialTheme.typography.labelSmall,color=tint,maxLines=2,overflow=TextOverflow.Ellipsis,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
        }
    }) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding(),contentAlignment=Alignment.TopCenter){
        val sidePadding=if(maxWidth<360.dp)12.dp else if(maxWidth<600.dp)16.dp else 24.dp
        LazyColumn(Modifier.widthIn(max=760.dp).fillMaxWidth().fillMaxHeight().padding(horizontal=sidePadding),state=listState,verticalArrangement=Arrangement.spacedBy(12.dp)) {
            item {
                Spacer(Modifier.height(8.dp))
                Text(listOf("Your life, organized","Finance","Tasks & habits","Digital discipline","Settings")[tab],style=MaterialTheme.typography.headlineMedium)
                Text(if(tab==0)"Life, beautifully in balance." else if(tab==1)"Private ledger" else if(tab==2)"Make time for what matters." else if(tab==3)"Less scrolling. More living." else "Your app, your preferences.",color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodyMedium)
            }
            if(tab==4) item { OutlinedButton(onClick=onPermissionSetup,modifier=Modifier.fillMaxWidth()){Text("Permissions & setup")}; HorizontalDivider(); AppearanceSettings(palette, mode, onPalette, onMode); HorizontalDivider(); CloudAccountScreen(); HorizontalDivider(); BackupScreen(repo.backup); HorizontalDivider(); CloudVaultScreen(); HorizontalDivider(); Text("App protection",style=MaterialTheme.typography.titleLarge); Row{Column(Modifier.weight(1f)){Text("Require device authentication");Text("Locks when the app leaves the foreground.",style=MaterialTheme.typography.bodySmall)};Switch(checked=lockEnabled,onCheckedChange=onLockChange)}; if(lockError.isNotBlank())Text(lockError,color=MaterialTheme.colorScheme.error); HorizontalDivider(); ReminderSettings() }
            if(tab==0 || tab==1) item {
                Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)){
                    Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        Text("Recorded net income")
                        Text(totals?.let{Money.display(it.net)}?:"Review totals",style=MaterialTheme.typography.headlineMedium)
                        FlowRow(horizontalArrangement=Arrangement.spacedBy(24.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                            Column{Text("Income",style=MaterialTheme.typography.labelMedium);Text(totals?.let{Money.display(it.income)}?:"Unavailable",style=MaterialTheme.typography.titleMedium)}
                            Column{Text("Expenses",style=MaterialTheme.typography.labelMedium);Text(totals?.let{Money.display(it.expenses)}?:"Unavailable",style=MaterialTheme.typography.titleMedium)}
                        }
                        Text("All recorded transactions · not a verified bank balance",style=MaterialTheme.typography.bodySmall)
                        if(tab==0) Text("${tasks.count{it.done}} / ${tasks.size} tasks complete")
                    }
                }
            }
            if(tab==0) item {
                HomeOverview(repo,onAdd={tab=1;showAccounts=false;showPlanning=false;showBills=false;showInbox=false;showReports=false;resetEntry();showEntry=true},onTask={tab=2;taskSection=0},onReports={tab=1;showAccounts=false;showPlanning=false;showBills=false;showInbox=false;showReports=true},onPlanning={tab=1;showAccounts=false;showPlanning=true;showBills=false;showInbox=false;showReports=false},onFocus={tab=3})
            }
            if(tab==1) item {
                val current=when{showAccounts->1;showPlanning->2;showBills->3;showInbox->4;showReports->5;else->0}
                Column {
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                        listOf("Ledger","Accounts","Planning").forEachIndexed{i,label->FilterChip(selected=current==i,enabled=!busy,onClick={showAccounts=i==1;showPlanning=i==2;showBills=false;showInbox=false;showReports=false;resetEntry()},label={Text(label)})}
                    }
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                        FilterChip(selected=showBills,enabled=!busy,onClick={showAccounts=false;showPlanning=false;showBills=true;showInbox=false;showReports=false;resetEntry()},label={Text("Bills & EMI")})
                        FilterChip(selected=showInbox,enabled=!busy,onClick={showAccounts=false;showPlanning=false;showBills=false;showInbox=true;showReports=false;resetEntry()},label={Text("Payment inbox")})
                        FilterChip(selected=showReports,enabled=!busy,onClick={showAccounts=false;showPlanning=false;showBills=false;showInbox=false;showReports=true;resetEntry()},label={Text("Reports")})
                    }
                }
            }
            if(tab==1 && showReports) item { ReportsScreen(repo) }
            if(tab==1 && showBills) item { BillsScreen(repo) }
            if(tab==1 && showInbox) item { PaymentInboxScreen(repo) }
            if(tab==1 && showAccounts) item { AccountsScreen(repo) }
            if(tab==1 && showPlanning) item { PlanningScreen(repo) }
            if(tab==1 && !showAccounts && !showPlanning && !showBills && !showInbox && !showReports) item {
                if(!showEntry){Button(onClick={resetEntry();showEntry=true},modifier=Modifier.fillMaxWidth()){Text("Add transaction")}} else {
                Text(if(editing==null) "New private transaction" else "Edit transaction",style=MaterialTheme.typography.titleLarge)
                FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    EntryKind.entries.forEach { option ->
                        FilterChip(selected=kind==option,onClick={kind=option;category="Other"},enabled=!busy,label={Text(if(option==EntryKind.INCOME)"Income" else "Expense")})
                    }
                }
                OutlinedTextField(name,{name=it},label={Text("Title")},singleLine=true,modifier=Modifier.fillMaxWidth(),enabled=!busy)
                OutlinedTextField(amount,{amount=it},label={Text("Amount (₹)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true,modifier=Modifier.fillMaxWidth(),enabled=!busy)
                var expanded by remember { mutableStateOf(false) }
                val categories=if(kind==EntryKind.INCOME) listOf("Salary","Freelance","Gift","Other") else listOf("Food","Transport","Shopping","Rent","Bills","Health","Education","Other")
                Box {
                    OutlinedButton(onClick={expanded=true},enabled=!busy){Text("Category: "+category)}
                    DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}){
                        categories.forEach { option -> DropdownMenuItem(text={Text(option)},onClick={category=option;expanded=false}) }
                    }
                }
                AccountPicker("Account",accounts,accountId,true,!busy){accountId=it}
                FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    Button(onClick={perform { repo.saveEntry(editing,name,amount,kind,category,accountId); resetEntry();showEntry=false }},enabled=!busy && name.isNotBlank() && amount.isNotBlank()){Text("Save locally")}
                    TextButton(onClick={resetEntry();showEntry=false},enabled=!busy){Text("Cancel")}
                }
                if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
                }
                Text("Recent transactions",style=MaterialTheme.typography.titleLarge)
                FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    listOf(null,EntryKind.INCOME,EntryKind.EXPENSE).forEach { option ->
                        FilterChip(selected=filter==option,onClick={filter=option},label={Text(when(option){null->"All";EntryKind.INCOME->"Income";EntryKind.EXPENSE->"Expenses"})})
                    }
                }
            }
            if(tab==2) item {
                FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                    FilterChip(selected=taskSection==0,onClick={taskSection=0},label={Text("Personal")})
                    FilterChip(selected=taskSection==1,onClick={taskSection=1},label={Text("Company")})
                    FilterChip(selected=taskSection==2,onClick={taskSection=2},label={Text("Shared")})
                    FilterChip(selected=taskSection==3,onClick={taskSection=3},label={Text("Habits")})
                }
            }
            if(tab==2 && taskSection==0) item { AdvancedTasksScreen(repo) }
            if(tab==2 && taskSection==1) item { CompanyScreen(repo.company); HorizontalDivider(); CloudCompanyScreen() }
            if(tab==2 && taskSection==2) item { CloudFriendsScreen() }
            if(tab==2 && taskSection==3) item { HabitScreen(repo.habits) }
            if(tab==3) item { FocusScreen(repo) }
            if(tab==1 && !showAccounts && !showPlanning && !showBills && !showInbox && !showReports) items(expenses.filter{filter==null || it.kind==filter?.name},key={it.id}) { e ->
                Card(Modifier.fillMaxWidth()){
                    Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                        Text(e.title,style=MaterialTheme.typography.titleMedium)
                        Text(e.category+" · "+(accounts.firstOrNull{it.id==e.accountId}?.name?:"Unassigned")+" · "+(if(e.kind=="INCOME")"Income" else "Expense"),style=MaterialTheme.typography.bodySmall)
                        Text((if(e.kind=="INCOME")"+" else "−")+Money.display(e.amountPaise),style=MaterialTheme.typography.titleLarge)
                        FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                            TextButton(enabled=!busy,onClick={showEntry=true;editing=e;name=e.title;amount=java.math.BigDecimal.valueOf(e.amountPaise,2).toPlainString();kind=EntryKind.valueOf(e.kind);category=e.category;accountId=e.accountId;error=""}){Text("Edit")}
                            TextButton(enabled=!busy,onClick={deleting=e}){Text("Delete")}
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
        }
    }
}
