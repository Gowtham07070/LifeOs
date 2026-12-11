package com.lifeos.app
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import com.lifeos.core.BillSchedule
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.util.concurrent.TimeUnit

internal object DailyReminder{
    const val PREFS="daily_reminder"
    fun schedule(context:Context,enabled:Boolean){
        val manager=WorkManager.getInstance(context)
        context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putBoolean("enabled",enabled).apply()
        if(enabled)manager.enqueueUniquePeriodicWork("lifeos-daily-review",ExistingPeriodicWorkPolicy.KEEP,PeriodicWorkRequestBuilder<ReminderWorker>(1,TimeUnit.HOURS).build())
        else manager.cancelUniqueWork("lifeos-daily-review")
    }
}
class ReminderWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    override suspend fun doWork():Result{
        val context=applicationContext
        val prefs=context.getSharedPreferences(DailyReminder.PREFS,Context.MODE_PRIVATE)
        if(!prefs.getBoolean("enabled",false))return Result.success()
        val date=LocalDate.now()
        if(java.time.LocalTime.now().hour<prefs.getInt("hour",9)||prefs.getString("last",null)==date.toString())return Result.success()
        if(Build.VERSION.SDK_INT>=33&&ContextCompat.checkSelfPermission(context,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return Result.success()
        return try{
            val repo=(context as LifeOSApplication).repository
            val tasks=repo.tasks.first().any{!it.done&&it.dueDate?.let{d->d<=date.toString()}==true}
            val bills=repo.bills.first().any{it.active&&BillSchedule.due(it.firstDue,it.intervalMonths,it.paidCount)<=date.toString()}
            val checkins=repo.habits.days.first().filter{it.day==date.toString()}.map{it.habitId}.toSet()
            val habits=repo.habits.habits.first().any{it.active&&it.id !in checkins}
            if(tasks||bills||habits){
                val manager=context.getSystemService(NotificationManager::class.java)
                manager.createNotificationChannel(NotificationChannel("daily_review","Daily review",NotificationManager.IMPORTANCE_DEFAULT))
                val intent=PendingIntent.getActivity(context,42,Intent(context,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                manager.notify(42,NotificationCompat.Builder(context,"daily_review").setSmallIcon(android.R.drawable.ic_popup_reminder).setContentTitle("LifeOS daily review").setContentText("You have items to review. Open LifeOS when ready.").setVisibility(NotificationCompat.VISIBILITY_SECRET).setContentIntent(intent).setAutoCancel(true).build())
                prefs.edit().putString("last",date.toString()).apply()
            }
            Result.success()
        }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){Result.retry()}
    }
}
