package com.lifeos.app

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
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
            val expected=when(tab){"Finance"->"Ledger";"Tasks"->"Personal";"Focus"->"Focus timer";else->"Appearance"}
            assertTrue("Missing section: "+expected,device.wait(Until.hasObject(By.text(expected)),10000))
        }
        } finally { prefs.edit().putBoolean("v27_completed",previous).commit() }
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
            val ready=LifePermissions.payment(context)&&context.getSharedPreferences("payment_detection",android.content.Context.MODE_PRIVATE).getBoolean("enabled",false)&&LifePermissions.reels(context)&&context.getSharedPreferences(ReelLocal.PREFS,android.content.Context.MODE_PRIVATE).getBoolean("enabled",false)&&LifePermissions.usage(context)&&LifePermissions.notifications(context)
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
