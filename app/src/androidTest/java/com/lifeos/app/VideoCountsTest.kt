package com.lifeos.app
import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VideoCountsTest{
    @Test fun keepsOriginalCountsIndependentAndResetsDaily(){
        val c=InstrumentationRegistry.getInstrumentation().targetContext
        val old=c.getSharedPreferences("test_legacy_video_counts",Context.MODE_PRIVATE)
        val manual=c.getSharedPreferences("test_manual_video_counts",Context.MODE_PRIVATE)
        old.edit().clear().putString("ig_date","2026-12-11").putInt("ig_count",32).putString("yt_date","2026-12-11").putInt("yt_count",19).commit()
        manual.edit().clear().commit()
        try{
            var day="2026-12-11"
            val s=VideoCounts(manual,old){day}
            assertEquals(32,s.get("ig").count);assertEquals(19,s.get("yt").count)
            assertTrue(s.add("ig",1));assertEquals(33,s.get("ig").count)
            assertTrue(s.add("yt",5));assertEquals(24,s.get("yt").count)
            assertTrue(s.setGoal("ig",30));assertEquals(30,s.get("ig").goal)
            assertTrue(s.add("ig",1));assertEquals(34,s.get("ig").count)
            assertTrue(s.setManual("ig",0));assertEquals(32,s.get("ig").count)
            assertEquals(32,old.getInt("ig_count",0));assertEquals(19,old.getInt("yt_count",0))
            day="2026-12-12"
            assertEquals(0,s.get("ig").count);assertEquals(0,s.get("yt").count)
            assertEquals(32,s.get("ig").lastDetectedCount);assertEquals(30,s.get("ig").goal)
            assertTrue(s.add("ig",1));assertEquals(1,s.get("ig").count)
        }finally{old.edit().clear().commit();manual.edit().clear().commit()}
    }
}
