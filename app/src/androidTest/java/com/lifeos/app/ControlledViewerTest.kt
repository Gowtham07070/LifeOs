package com.lifeos.app

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ControlledViewerTest{
    @Test fun acceptsOnlySupportedPublicLinkShapes(){
        val yt=ViewerItem.parse("https://www.youtube.com/shorts/abcdefghijk?si=example")
        val ig=ViewerItem.parse("https://www.instagram.com/reel/Abc_123/")
        assertEquals(VideoSource.YOUTUBE,yt?.source)
        assertEquals("https://www.youtube.com/shorts/abcdefghijk",yt?.url)
        assertEquals(VideoSource.INSTAGRAM,ig?.source)
        assertNull(ViewerItem.parse("https://www.youtube.com.evil.example/shorts/abcdefghijk"))
        assertNull(ViewerItem.parse("http://www.youtube.com/shorts/abcdefghijk"))
        assertNull(ViewerItem.parse("https://evil@example.com/reel/Abc"))
        assertNull(ViewerItem.parse("https://www.youtube.com/watch?v=abcdefghijk"))
        assertNull(ViewerItem.parse("https://www.instagram.com/reel/a/b"))
    }
    @Test fun independentLimitsAndMidnightReset(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=ctx.getSharedPreferences("viewer_test_fixture",Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        try{
            var date="2026-12-11"
            val store=ViewerStore(prefs){date}
            val yt=VideoSource.YOUTUBE;val ig=VideoSource.INSTAGRAM
            assertTrue(store.saveLimit(yt,2));assertTrue(store.saveLimit(ig,3))
            assertTrue(store.admit(yt));assertTrue(store.admit(yt));assertFalse(store.admit(yt))
            assertEquals(2,store.quota(yt).count)
            assertEquals(0,store.quota(ig).count)
            assertTrue(store.admit(ig));assertEquals(1,store.quota(ig).count)
            assertTrue(store.saveLimit(yt,100));assertFalse(store.admit(yt))
            assertEquals(2,ViewerStore(prefs){date}.quota(yt).count)
            date="2026-12-12";assertEquals(0,store.quota(yt).count);assertEquals(100,store.quota(yt).limit);assertTrue(store.admit(yt))
        }finally{prefs.edit().clear().commit()}
    }
    @Test fun queueIsLocalDeduplicatedAndIndependent(){
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val prefs=ctx.getSharedPreferences("viewer_queue_test_fixture",Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        try{
            val store=ViewerStore(prefs)
            val yt=ViewerItem.parse("https://www.youtube.com/shorts/abcdefghijk")!!
            val ig=ViewerItem.parse("https://www.instagram.com/reel/Abc_123/")!!
            assertTrue(store.add(VideoSource.YOUTUBE,listOf(yt,yt,ig)))
            assertEquals(listOf(yt),store.queue(VideoSource.YOUTUBE))
            assertTrue(store.queue(VideoSource.INSTAGRAM).isEmpty())
            assertEquals(0,store.quota(VideoSource.YOUTUBE).count)
            assertTrue(store.remove(VideoSource.YOUTUBE,yt));assertTrue(store.queue(VideoSource.YOUTUBE).isEmpty())
        }finally{prefs.edit().clear().commit()}
    }
}
