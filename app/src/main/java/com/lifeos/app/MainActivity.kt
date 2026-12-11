package com.lifeos.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary=Color(0xFF8CD8B2),background=Color(0xFF101915))) {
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
