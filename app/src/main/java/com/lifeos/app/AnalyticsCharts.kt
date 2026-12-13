@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.lifeos.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.lifeos.core.*
import java.time.*
import kotlinx.coroutines.delay

internal data class PlotPoint(val label:String,val first:Double,val second:Double=0.0)
@Composable internal fun TrendChart(title:String,points:List<PlotPoint>,firstLabel:String,secondLabel:String?=null,line:Boolean=false,format:(Double)->String={it.toLong().toString()},showGrid:Boolean=true,action:String?=null,onAction:(()->Unit)?=null){
    if(points.isEmpty())return
    val primary=MaterialTheme.colorScheme.primary
    val secondary=Life.tones.gold
    val grid=MaterialTheme.colorScheme.outlineVariant
    var selected by remember(points){mutableIntStateOf(points.lastIndex)}
    val hi=maxOf(1.0,points.maxOf{maxOf(it.first,if(secondLabel!=null)it.second else 0.0)})
    val lo=minOf(0.0,points.minOf{minOf(it.first,if(secondLabel!=null)it.second else 0.0)})
    StudioCard(Modifier.fillMaxWidth()){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Text(title,style=MaterialTheme.typography.headlineSmall,modifier=Modifier.weight(1f))
                if(action!=null&&onAction!=null)TextButton(onClick=onAction){Text(action)}
            }
            FlowRow(horizontalArrangement=Arrangement.spacedBy(14.dp)){
                ChartKey(firstLabel,primary)
                if(secondLabel!=null)ChartKey(secondLabel,secondary)
            }
            Canvas(Modifier.fillMaxWidth().height(142.dp).pointerInput(points){detectTapGestures{p->selected=((p.x/size.width)*points.size).toInt().coerceIn(0,points.lastIndex)}}){
                val gap=size.width/points.size;val h=size.height-8.dp.toPx()
                fun y(v:Double)=(4.dp.toPx()+h*(hi-v)/(hi-lo)).toFloat()
                if(showGrid)for(i in 0..3){val yy=y(lo+(hi-lo)*i/3);drawLine(grid,Offset(0f,yy),Offset(size.width,yy),1.dp.toPx())}
                val zero=y(0.0)
                val series=if(secondLabel==null)listOf(primary) else listOf(primary,secondary)
                series.forEachIndexed{j,color->
                    fun value(p:PlotPoint)=if(j==0)p.first else p.second
                    if(line){
                        points.zipWithNext().forEachIndexed{i,(a,b)->drawLine(color,Offset(gap*(i+.5f),y(value(a))),Offset(gap*(i+1.5f),y(value(b))),2.dp.toPx(),cap=StrokeCap.Round)}
                        points.forEachIndexed{i,p->drawCircle(color,if(i==selected)4.dp.toPx() else 2.5.dp.toPx(),Offset(gap*(i+.5f),y(value(p))))}
                    }else points.forEachIndexed{i,p->
                        val v=value(p);val yy=y(v);val w=gap*(if(series.size==1).50f else .26f)
                        val x=gap*(i+.5f)-w*series.size/2+j*w
                        drawRoundRect(color.copy(alpha=if(i==selected)1f else .72f),Offset(x,minOf(yy,zero)),Size(w*.88f,kotlin.math.abs(zero-yy)),cornerRadius=androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
                    }
                }
            }
            Row(Modifier.fillMaxWidth()){points.forEach{p->Text(p.label,Modifier.weight(1f),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant,textAlign=TextAlign.Center,maxLines=1)}}
            val p=points[selected]
            Text(p.label+": "+firstLabel.lowercase()+" "+format(p.first)+(secondLabel?.let{", "+it.lowercase()+" "+format(p.second)}?:""),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable private fun ChartKey(label:String,color:Color){
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
        Canvas(Modifier.size(10.dp)){drawCircle(color)}
        Text(label,style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable internal fun SpendingDonut(categories:Map<String,Long>){
    val t=Life.tones
    val colors=listOf(MaterialTheme.colorScheme.primary,t.gold,t.lotus,t.sky,t.win,MaterialTheme.colorScheme.outline)
    val entries=categories.entries.toList()
    val total=entries.sumOf{it.value.toDouble()}
    StudioCard(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text("Where it went",style=MaterialTheme.typography.headlineSmall)
        if(total<=0.0)Text("No expenses in this period.") else{
            Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){Canvas(Modifier.size(138.dp)){
                var start=-90f
                entries.forEachIndexed{i,e->val sweep=(e.value/total*360).toFloat();drawArc(colors[i%colors.size],start,sweep,false,style=Stroke(18.dp.toPx()),topLeft=Offset(10.dp.toPx(),10.dp.toPx()),size=Size(size.width-20.dp.toPx(),size.height-20.dp.toPx()));start+=sweep}
            };Column(horizontalAlignment=Alignment.CenterHorizontally){Text("Spent",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant);Text(Inr.whole(total.toLong()),style=MoneyText)}}
            entries.forEachIndexed{i,e->Row(verticalAlignment=Alignment.CenterVertically){Canvas(Modifier.size(10.dp)){drawCircle(colors[i%colors.size])};Spacer(Modifier.width(8.dp));Text(e.key,Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium);Text(Inr.format(e.value),style=MoneyText)}}
        }
    }}
}
