package com.lifeos.app
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class LifeWidget:AppWidgetProvider(){
    override fun onUpdate(context:Context,manager:AppWidgetManager,ids:IntArray){
        ids.forEach{id->
            val views=RemoteViews(context.packageName,R.layout.life_widget)
            for((view,tab) in listOf(R.id.widget_finance to 1,R.id.widget_tasks to 2,R.id.widget_focus to 3)){
                val intent=Intent(context,MainActivity::class.java).putExtra("start_tab",tab).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                views.setOnClickPendingIntent(view,PendingIntent.getActivity(context,tab,intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
            manager.updateAppWidget(id,views)
        }
    }
}
