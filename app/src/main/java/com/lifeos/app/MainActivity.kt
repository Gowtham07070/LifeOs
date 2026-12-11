package com.lifeos.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) MidnightDark else MidnightLight) {
                var repo by remember { mutableStateOf<LifeRepository?>(null) }
                var failure by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    try { repo = withContext(Dispatchers.IO) { (application as LifeOSApplication).repository } }
                    catch (e: CancellationException) { throw e } catch (_: Exception) { failure = true }
                }
                Surface(modifier=Modifier.fillMaxSize()) {
                    val current = repo
                    if(current != null) LifeScreen(current) else Box(Modifier.safeDrawingPadding().padding(24.dp)) { Text(if(failure) "Local storage could not be initialized. Existing data has not been erased." else "Opening local vault…") }
                }
            }
        }
    }
}
@Composable private fun LifeScreen(repo: LifeRepository) {
    val expenses by repo.expenses.collectAsStateWithLifecycle(initialValue=emptyList())
    val tasks by repo.tasks.collectAsStateWithLifecycle(initialValue=emptyList())
    val pending by repo.pending.collectAsStateWithLifecycle(initialValue=0)
    var tab by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf("") }; var amount by remember { mutableStateOf("") }; var error by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun perform(block: suspend () -> Unit) { scope.launch { busy=true; error=""; try { block() } catch(e:CancellationException){throw e} catch(_:Exception){error="Unable to save. Check input and try again."} finally {busy=false} } }
    Scaffold(bottomBar={ NavigationBar { listOf("Home","Finance","Tasks").forEachIndexed { i,label -> NavigationBarItem(selected=tab==i,onClick={tab=i; name=""; amount=""; error=""},icon={Text(listOf("⌂","₹","✓")[i])},label={Text(label)},enabled=!busy) } } }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal=20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            item { Spacer(Modifier.height(12.dp)); Text("LifeOS",style=MaterialTheme.typography.headlineLarge); Text("Local mode · $pending queued changes · cloud not connected",style=MaterialTheme.typography.bodySmall) }
            if(tab==0) item { Card(Modifier.fillMaxWidth()){ Column(Modifier.padding(20.dp)){Text("Recorded expenses",style=MaterialTheme.typography.labelLarge);Text(Money.display(expenses.sumOf{it.amountPaise}),style=MaterialTheme.typography.headlineMedium);Text("${tasks.count{it.done}} / ${tasks.size} tasks complete");Text("Data is saved on this device. Cloud sync is not yet implemented.") } } }
            if(tab==1 || tab==2) item {
                Text(if(tab==1) "Add private expense" else "Add private task",style=MaterialTheme.typography.titleLarge)
                OutlinedTextField(name,{name=it},label={Text("Title")},singleLine=true,modifier=Modifier.fillMaxWidth(),enabled=!busy)
                if(tab==1) OutlinedTextField(amount,{amount=it},label={Text("Amount (₹)")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),singleLine=true,modifier=Modifier.fillMaxWidth(),enabled=!busy)
                Button(onClick={perform { if(tab==1) repo.addExpense(name,amount) else repo.addTask(name); name="";amount="" }},enabled=!busy && name.isNotBlank() && (tab!=1 || amount.isNotBlank())){ Text("Save locally") }
                if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
            }
            if(tab==1) items(expenses,key={it.id}) { e -> Card(Modifier.fillMaxWidth()){Row(Modifier.padding(16.dp)){Text(e.title,Modifier.weight(1f));Text(Money.display(e.amountPaise))}} }
            if(tab==2) items(tasks,key={it.id}) { task -> Card(Modifier.fillMaxWidth()){Row(Modifier.padding(12.dp)){Checkbox(task.done,{done -> perform{repo.setTask(task,done)}},enabled=!busy);Text(task.title,Modifier.padding(top=12.dp))}} }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}
