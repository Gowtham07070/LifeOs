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
        context.startActivity(Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        val setup=device.wait(Until.findObject(By.text("Set up LifeOS")),10000)
        if(setup!=null){
            // On a fresh install, decline optional permissions; local functionality must still work.
            val skip=device.wait(Until.findObject(By.text("Set up later")),1000)
            if(skip!=null)skip.click() else {
                repeat(6){
                    if(device.hasObject(By.text("Set up later")))return@repeat
                    device.swipe(device.displayWidth/2,device.displayHeight*3/4,device.displayWidth/2,device.displayHeight/4,20)
                }
                val button=device.wait(Until.findObject(By.text("Set up later")),5000)
                assertNotNull("Permission setup must be skippable",button)
                button.click()
            }
        }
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
    }
}
