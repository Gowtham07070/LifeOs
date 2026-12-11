@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.lifeos.app
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import java.time.LocalDate

@Composable internal fun AdvancedTasksScreen(repo:LifeRepository){
    val tasks by repo.tasks.collectAsStateWithLifecycle(initialValue=emptyList())
    val projects by repo.projects.collectAsStateWithLifecycle(initialValue=emptyList())
    val subtasks by repo.subtasks.collectAsStateWithLifecycle(initialValue=emptyList())
    var editing by remember{mutableStateOf<Task?>(null)}
    var title by remember{mutableStateOf("")};var notes by remember{mutableStateOf("")}
    var priority by remember{mutableStateOf("NORMAL")};var due by remember{mutableStateOf("")}
    var repeat by remember{mutableStateOf("NONE")};var project by remember{mutableStateOf<String?>(null)}
    var projectTitle by remember{mutableStateOf("")};var view by remember{mutableStateOf("All")}
    var checklistTask by remember{mutableStateOf<String?>(null)};var subTitle by remember{mutableStateOf("")}
    var removing by remember{mutableStateOf<Task?>(null)}
    var expandedTask by remember{mutableStateOf<String?>(null)}
    var busy by remember{mutableStateOf(false)};var error by remember{mutableStateOf("")}
    val scope=rememberCoroutineScope()
    fun submit(block:suspend()->Unit){if(busy)return;busy=true;error="";scope.launch{try{block()}catch(e:CancellationException){throw e}catch(_:Exception){error="Unable to save. Check inputs or reload the task."}finally{busy=false}}}
    fun reset(){editing=null;title="";notes="";priority="NORMAL";due="";repeat="NONE";project=null}
    removing?.let{t->AlertDialog(onDismissRequest={if(!busy)removing=null},title={Text("Delete task and checklist?")},text={Text(t.title)},confirmButton={TextButton(enabled=!busy,onClick={submit{repo.removeTask(t);if(editing?.id==t.id)reset();removing=null}}){Text("Delete")}},dismissButton={TextButton(enabled=!busy,onClick={removing=null}){Text("Cancel")}})}
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
        StudioSection("Today")
        FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){listOf("All","Today","Board").forEach{v->StudioChip(selected=view==v,onClick={view=v},label={Text(v)})}}
        val today=LocalDate.now().toString()
        val visible=if(view=="Today")tasks.filter{it.dueDate==today || (!it.done && it.dueDate?.let{d->d<today}==true)}else tasks
        val groups=if(view=="Board")listOf("TODO","DOING","DONE").map{s->s to visible.filter{it.status==s}}else listOf("Tasks" to visible.sortedWith(compareBy<Task>{it.done}.thenBy{it.dueDate?:"9999"}.thenBy{if(it.priority=="HIGH")0 else if(it.priority=="NORMAL")1 else 2}))
        groups.forEach{(label,rows)->
            Text(when(label){"TODO"->"To do";"DOING"->"In progress";"DONE"->"Completed";else->label},style=MaterialTheme.typography.titleMedium)
            if(rows.isEmpty())Text("No tasks",style=MaterialTheme.typography.bodySmall)
            rows.forEach{t->StudioCard(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Checkbox(checked=t.done,onCheckedChange={done->submit{repo.setTaskStatus(t,if(done)"DONE" else "TODO")}},enabled=!busy)
                    Column(Modifier.weight(1f)){Text(t.title,style=MaterialTheme.typography.titleSmall,textDecoration=if(t.done)TextDecoration.LineThrough else TextDecoration.None);Text(t.priority+" · "+(t.dueDate?:"No deadline")+" · "+t.status,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                    TextButton(onClick={expandedTask=if(expandedTask==t.id)null else t.id}){Text(if(expandedTask==t.id)"Less" else "Details")}
                }
                if(expandedTask==t.id){
                if(t.notes.isNotBlank())Text(t.notes)
                if(t.projectId!=null)Text(projects.firstOrNull{it.id==t.projectId}?.title?:"Project")
                if(t.repeatRule!="NONE")Text("Repeats "+t.repeatRule.lowercase())
                FlowRow(horizontalArrangement=Arrangement.spacedBy(4.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){listOf("TODO","DOING","DONE").forEach{s->StudioChip(selected=t.status==s,onClick={submit{repo.setTaskStatus(t,s)}},enabled=!busy,label={Text(when(s){"TODO"->"To do";"DOING"->"Doing";else->"Done"})})}}
                val subs=subtasks.filter{it.taskId==t.id}
                Text("Checklist: ${subs.count{it.done}}/${subs.size}",style=MaterialTheme.typography.bodySmall)
                subs.forEach{s->Row{Checkbox(s.done,{done->submit{repo.toggleSubtask(s.id,done)}},enabled=!busy);Text(s.title,Modifier.padding(top=12.dp))}}
                FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){TextButton(enabled=!busy,onClick={editing=t;title=t.title;notes=t.notes;priority=t.priority;due=t.dueDate.orEmpty();repeat=t.repeatRule;project=t.projectId}){Text("Edit")};TextButton(enabled=!busy,onClick={checklistTask=t.id}){Text("Add subtask")};TextButton(enabled=!busy,onClick={removing=t}){Text("Delete")}}
                }
            }}}
        }
        checklistTask?.let{id->Text("New checklist item");OutlinedTextField(subTitle,{subTitle=it},label={Text("Item")},modifier=Modifier.fillMaxWidth());StudioButton(enabled=!busy && subTitle.isNotBlank(),onClick={submit{repo.addSubtask(id,subTitle);subTitle="";checklistTask=null}}){Text("Add item")};TextButton(onClick={checklistTask=null}){Text("Cancel")}}
        HorizontalDivider()
        Text(if(editing==null)"Create task" else "Edit task",style=MaterialTheme.typography.titleLarge)
        OutlinedTextField(title,{title=it},label={Text("Task title")},modifier=Modifier.fillMaxWidth())
        OutlinedTextField(notes,{notes=it},label={Text("Notes")},modifier=Modifier.fillMaxWidth())
        OutlinedTextField(due,{due=it},label={Text("Deadline YYYY-MM-DD (optional)")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){listOf("LOW","NORMAL","HIGH").forEach{p->StudioChip(selected=priority==p,onClick={priority=p},label={Text(p.lowercase().replaceFirstChar{it.uppercase()})})}}
        var repeatMenu by remember{mutableStateOf(false)}
        Box{StudioSecondary(onClick={repeatMenu=true}){Text("Repeat: "+repeat)};DropdownMenu(expanded=repeatMenu,onDismissRequest={repeatMenu=false}){listOf("NONE","DAILY","WEEKLY","MONTHLY").forEach{r->DropdownMenuItem(text={Text(r)},onClick={repeat=r;repeatMenu=false})}}}
        var projectMenu by remember{mutableStateOf(false)}
        Box{StudioSecondary(onClick={projectMenu=true}){Text(projects.firstOrNull{it.id==project}?.title?:"No project")};DropdownMenu(expanded=projectMenu,onDismissRequest={projectMenu=false}){DropdownMenuItem(text={Text("No project")},onClick={project=null;projectMenu=false});projects.forEach{p->DropdownMenuItem(text={Text(p.title)},onClick={project=p.id;projectMenu=false})}}}
        FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){StudioButton(enabled=!busy && title.isNotBlank(),onClick={submit{repo.saveTask(editing,title,priority,due.trim().takeIf{it.isNotEmpty()},notes,repeat,project);reset()}}){Text("Save task")};if(editing!=null)TextButton(onClick={reset()}){Text("Cancel")}}
        HorizontalDivider()
        StudioSection("Projects")
        if(projects.isNotEmpty())StudioCard(Modifier.fillMaxWidth()){Column(Modifier.padding(horizontal=14.dp,vertical=5.dp)){projects.forEachIndexed{i,p->
            if(i>0)HorizontalDivider(color=MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.15f))
            val group=tasks.filter{it.projectId==p.id}
            StudioRow(p.title,group.size.toString()+" tasks",if(group.isEmpty())"0%" else (100*group.count{it.done}/group.size).toString()+"%",R.drawable.nav_tasks)
        }}}
        Text("New project",style=MaterialTheme.typography.titleMedium)
        OutlinedTextField(projectTitle,{projectTitle=it},label={Text("Project name")},modifier=Modifier.fillMaxWidth())
        StudioButton(enabled=!busy && projectTitle.isNotBlank(),onClick={submit{repo.addProject(projectTitle);projectTitle=""}}){Text("Create project")}
        TrendChart("Task status",listOf(PlotPoint("To do",tasks.count{it.status=="TODO"}.toDouble()),PlotPoint("Doing",tasks.count{it.status=="DOING"}.toDouble()),PlotPoint("Done",tasks.count{it.status=="DONE"}.toDouble())),"Tasks")
        if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
    }
}
