package com.lifeos.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Tokens from the approved Design Studio HTML, with native Android font scaling.
internal val StudioTypography=Typography(
    displayLarge=TextStyle(fontSize=38.sp,lineHeight=44.sp,fontWeight=FontWeight.Bold,letterSpacing=(-1.5).sp),
    displayMedium=TextStyle(fontSize=36.sp,lineHeight=42.sp,fontWeight=FontWeight.Bold,letterSpacing=(-1.5).sp),
    displaySmall=TextStyle(fontSize=31.sp,lineHeight=38.sp,fontWeight=FontWeight.Bold,letterSpacing=(-1.5).sp),
    headlineLarge=TextStyle(fontSize=26.sp,lineHeight=32.sp,fontWeight=FontWeight.Bold,letterSpacing=(-.8).sp),
    headlineMedium=TextStyle(fontSize=23.sp,lineHeight=29.sp,fontWeight=FontWeight.Bold,letterSpacing=(-.8).sp),
    headlineSmall=TextStyle(fontSize=18.sp,lineHeight=24.sp,fontWeight=FontWeight.Bold,letterSpacing=(-.4).sp),
    titleLarge=TextStyle(fontSize=16.sp,lineHeight=22.sp,fontWeight=FontWeight.SemiBold),
    titleMedium=TextStyle(fontSize=14.sp,lineHeight=20.sp,fontWeight=FontWeight.SemiBold),
    titleSmall=TextStyle(fontSize=13.sp,lineHeight=19.sp,fontWeight=FontWeight.SemiBold),
    bodyLarge=TextStyle(fontSize=14.sp,lineHeight=21.sp),
    bodyMedium=TextStyle(fontSize=13.sp,lineHeight=19.sp),
    bodySmall=TextStyle(fontSize=11.sp,lineHeight=16.sp),
    labelLarge=TextStyle(fontSize=12.sp,lineHeight=16.sp,fontWeight=FontWeight.SemiBold),
    labelMedium=TextStyle(fontSize=11.sp,lineHeight=15.sp,fontWeight=FontWeight.Medium),
    labelSmall=TextStyle(fontSize=10.sp,lineHeight=14.sp,fontWeight=FontWeight.Medium)
)
@Composable internal fun StudioButton(onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,content:@Composable RowScope.()->Unit){
    Button(onClick=onClick,modifier=modifier.defaultMinSize(minHeight=40.dp),enabled=enabled,shape=RoundedCornerShape(13.dp),contentPadding=PaddingValues(horizontal=12.dp,vertical=11.dp),content=content)
}
@Composable internal fun StudioSecondary(onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,content:@Composable RowScope.()->Unit){
    Button(onClick=onClick,modifier=modifier.defaultMinSize(minHeight=40.dp),enabled=enabled,shape=RoundedCornerShape(13.dp),
        colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.surfaceContainer,contentColor=MaterialTheme.colorScheme.onSurface),
        contentPadding=PaddingValues(horizontal=12.dp,vertical=11.dp),content=content)
}
@Composable internal fun StudioChip(selected:Boolean,onClick:()->Unit,label:@Composable ()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true){
    FilterChip(selected=selected,onClick=onClick,label=label,modifier=modifier,enabled=enabled,shape=RoundedCornerShape(24.dp),
        colors=FilterChipDefaults.filterChipColors(containerColor=Color.Transparent,labelColor=MaterialTheme.colorScheme.onSurfaceVariant,selectedContainerColor=MaterialTheme.colorScheme.primary,selectedLabelColor=MaterialTheme.colorScheme.onPrimary))
}
@Composable internal fun StudioCard(modifier:Modifier=Modifier,shape:androidx.compose.ui.graphics.Shape=RoundedCornerShape(20.dp),
    colors:CardColors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer),content:@Composable ColumnScope.()->Unit){
    Card(modifier=modifier,shape=shape,colors=colors,content=content)
}
@Composable internal fun StudioCard(onClick:()->Unit,modifier:Modifier=Modifier,shape:androidx.compose.ui.graphics.Shape=RoundedCornerShape(20.dp),
    colors:CardColors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer),content:@Composable ColumnScope.()->Unit){
    Card(onClick=onClick,modifier=modifier,shape=shape,colors=colors,content=content)
}
@Composable internal fun StudioIcon(id:Int,modifier:Modifier=Modifier,size:Int=35){
    Box(modifier.size(size.dp).background(MaterialTheme.colorScheme.primary.copy(alpha=.13f),RoundedCornerShape(11.dp)),contentAlignment=Alignment.Center){
        Icon(painterResource(id),contentDescription=null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(18.dp))
    }
}
@Composable internal fun StudioRow(title:String,detail:String,value:String="",icon:Int=R.drawable.nav_wallet,modifier:Modifier=Modifier){
    Row(modifier.fillMaxWidth().padding(vertical=9.dp),horizontalArrangement=Arrangement.spacedBy(11.dp),verticalAlignment=Alignment.CenterVertically){
        StudioIcon(icon)
        Column(Modifier.weight(1f)){Text(title,style=MaterialTheme.typography.titleSmall);Text(detail,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        if(value.isNotEmpty())Text(value,style=MaterialTheme.typography.titleSmall)
    }
}
@Composable internal fun StudioSection(title:String,action:String="",onClick:(()->Unit)?=null){
    Row(Modifier.fillMaxWidth().padding(top=5.dp),verticalAlignment=Alignment.CenterVertically){
        Text(title,style=MaterialTheme.typography.titleMedium,modifier=Modifier.weight(1f))
        if(action.isNotEmpty()&&onClick!=null)TextButton(onClick=onClick,contentPadding=PaddingValues(horizontal=4.dp,vertical=2.dp)){Text(action,style=MaterialTheme.typography.labelMedium)}
    }
}
@Composable internal fun StudioHero(content:@Composable ColumnScope.()->Unit){
    val accent=MaterialTheme.colorScheme.primary
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.primaryContainer)){
        Canvas(Modifier.matchParentSize()){
            for(i in 0..2)drawCircle(accent.copy(alpha=.13f),radius=(80+i*23).dp.toPx(),center=Offset(size.width-3.dp.toPx(),0f),style=Stroke(1.dp.toPx()))
        }
        Column(Modifier.fillMaxWidth().padding(18.dp),verticalArrangement=Arrangement.spacedBy(6.dp),content=content)
    }
}
@Composable internal fun StudioTimerRing(clock:String,caption:String,progress:Float){
    val accent=MaterialTheme.colorScheme.primary
    Box(Modifier.size(155.dp),contentAlignment=Alignment.Center){
        CircularProgressIndicator(progress={progress.coerceIn(0f,1f)},modifier=Modifier.fillMaxSize(),color=accent,trackColor=accent.copy(alpha=.15f),strokeWidth=5.dp)
        Column(horizontalAlignment=Alignment.CenterHorizontally){
            Text(clock,style=MaterialTheme.typography.displayMedium)
            Text(caption,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
