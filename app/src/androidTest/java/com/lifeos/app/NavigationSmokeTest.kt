package com.lifeos.app

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationSmokeTest {
    @Test fun appOpensAndPrimaryNavigationResponds(){
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        val device=UiDevice.getInstance(instrumentation)
        // CI navigation fixture only: onboarding is tested separately; do not grant OS access.
        val prefs=context.getSharedPreferences("permission_setup",android.content.Context.MODE_PRIVATE)
        val previous=prefs.getBoolean("v27_completed",false)
        prefs.edit().putBoolean("v27_completed",true).commit()
        try{
        context.startActivity(Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        assertTrue("LifeOS should open",device.wait(Until.hasObject(By.text("LifeOS")),20000))
        for(tab in listOf("Finance","Tasks","Focus","Settings")){
            val button=device.wait(Until.findObject(By.descContains("Open "+tab)),10000) ?: device.wait(Until.findObject(By.text(tab)),10000)
            assertNotNull("Missing navigation: "+tab,button)
            button.click()
            device.waitForIdle()
            val label=device.wait(Until.findObject(By.text(tab)),10000)
            assertNotNull("Missing navigation label: "+tab,label)
            val density=context.resources.displayMetrics.density
            assertTrue("Navigation label vertically clipped: "+tab,label.visibleBounds.height()>= (10*density).toInt())
            val bounds=button.visibleBounds
            assertTrue("Navigation item must fit screen",bounds.left>=0&&bounds.right<=device.displayWidth)
            val expected=when(tab){"Finance"->"Ledger";"Tasks"->"Personal";"Focus"->"Focus timer";else->"Look"}
            assertTrue("Missing section: "+expected,device.wait(Until.hasObject(By.text(expected)),10000))
        }
        } finally { prefs.edit().putBoolean("v27_completed",previous).commit() }
    }

    @Test fun homeCardsHaveSeparateBounds(){
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        val device=UiDevice.getInstance(instrumentation)
        val prefs=context.getSharedPreferences("permission_setup",android.content.Context.MODE_PRIVATE)
        val previous=prefs.getBoolean("v27_completed",false)
        prefs.edit().putBoolean("v27_completed",true).commit()
        try{
            context.startActivity(Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            assertTrue(device.wait(Until.hasObject(By.text("LifeOS")),20000))
            val labels=listOf("Money","Task","Share","Habits","Reports")
            val seen=mutableSetOf<String>()
            var compared=0
            // Only compare controls that are mostly on screen, not slivers at the edge of the list.
            val minVisible=(32*context.resources.displayMetrics.density).toInt()
            repeat(8){
                device.waitForIdle()
                // A node can be recycled while it scrolls away; an empty read just means "not settled yet".
                fun read()=try{labels.mapNotNull{label->
                    var node=device.findObject(By.text(label))
                    while(node!=null&&!node.isClickable)node=node.parent
                    node?.visibleBounds?.takeIf{it.width()>0&&it.height()>=minVisible}?.let{label to it}
                }}catch(_:StaleObjectException){null}
                // A swipe leaves the list gliding after waitForIdle returns; labels read mid-glide come from
                // different scroll positions and look like they overlap. Read until two passes agree.
                var bounds=read()
                for(attempt in 0 until 12){
                    Thread.sleep(250)
                    val again=read()
                    if(again!=null&&again==bounds)break
                    bounds=again
                }
                val settled=bounds ?: emptyList()
                seen.addAll(settled.map{it.first})
                for(i in settled.indices)for(j in i+1 until settled.size){
                    val (a,x)=settled[i];val (b,y)=settled[j]
                    val hGap=maxOf(y.left-x.right,x.left-y.right)
                    val vGap=maxOf(y.top-x.bottom,x.top-y.bottom)
                    // Distinct actions/cards must have a positive gap on at least one axis.
                    assertTrue("Home cards touch or overlap: "+a+" "+x.toShortString()+" / "+b+" "+y.toShortString()+" on "+device.displayWidth+"x"+device.displayHeight,hGap>0||vGap>0)
                    compared++
                }
                if(seen.containsAll(labels)&&compared>0)return
                device.swipe(device.displayWidth/2,device.displayHeight*72/100,device.displayWidth/2,device.displayHeight*35/100,25)
            }
            assertTrue("Not all Home cards reached: "+seen,seen.containsAll(labels))
            assertTrue("No visible card pairs compared",compared>0)
        }finally{prefs.edit().putBoolean("v27_completed",previous).commit()}
    }

    @Test fun accessibilityServiceIsNotRegistered(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val services=context.packageManager.getPackageInfo(context.packageName,android.content.pm.PackageManager.GET_SERVICES).services.orEmpty()
        assertFalse("LifeOS must not register an accessibility service",services.any{it.permission=="android.permission.BIND_ACCESSIBILITY_SERVICE"||it.name.endsWith(".ReelService")})
        assertTrue("Payment listener must remain",services.any{it.name.endsWith(".PaymentListener")&&it.permission=="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"})
    }

    @Test fun appUsageGoalsPersistIndependently(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=UsageGoals.prefs(context)
        val previous=prefs.all.toMap()
        try{
            UsageGoals.save(context,UsageGoals.apps[0],25)
            UsageGoals.save(context,UsageGoals.apps[1],40)
            assertEquals(25,UsageGoals.minutes(context,UsageGoals.apps[0]))
            assertEquals(40,UsageGoals.minutes(context,UsageGoals.apps[1]))
            assertEquals("Unavailable",UsageGoals.display(null))
            assertEquals("1h 5m",UsageGoals.display(65*60000L))
            try{UsageGoals.save(context,UsageGoals.apps[0],0);fail("Invalid goal accepted")}catch(_:IllegalArgumentException){}
        }finally{
            val editor=prefs.edit().clear()
            previous.forEach{(k,v)->if(v is Int)editor.putInt(k,v)}
            editor.commit()
        }
    }

    @Test fun firstLaunchRequiresPermissionChecklist(){
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        val device=UiDevice.getInstance(instrumentation)
        val prefs=context.getSharedPreferences("permission_setup",android.content.Context.MODE_PRIVATE)
        val previous=prefs.getBoolean("v27_completed",false)
        prefs.edit().putBoolean("v27_completed",false).commit()
        try{
            context.startActivity(Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            assertTrue("Required setup is shown",device.wait(Until.hasObject(By.text("Set up LifeOS")),20000))
            val button=device.wait(Until.findObject(By.text("Continue to LifeOS")),10000)
            assertNotNull("Continue must be visible",button)
            val ready=LifePermissions.payment(context)&&context.getSharedPreferences("payment_detection",android.content.Context.MODE_PRIVATE).getBoolean("enabled",false)&&LifePermissions.usage(context)&&LifePermissions.notifications(context)
            if(!ready){
                button.click()
                device.waitForIdle()
                assertTrue("Incomplete setup must remain on screen",device.hasObject(By.text("Set up LifeOS")))
                assertFalse("Main dashboard must remain locked",device.hasObject(By.descContains("Open Home")))
            }
            assertFalse("No skip option",device.hasObject(By.text("Set up later")))
        }finally{prefs.edit().putBoolean("v27_completed",previous).commit()}
    }
}
