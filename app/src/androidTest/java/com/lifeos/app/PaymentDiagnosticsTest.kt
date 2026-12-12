package com.lifeos.app
import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lifeos.core.PaymentDetection
import com.lifeos.core.PaymentDirection
import com.lifeos.core.PaymentParser
import com.lifeos.core.PaymentReviewReason
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PaymentDiagnosticsTest{
    private val c=InstrumentationRegistry.getInstrumentation().targetContext
    @Before fun setup(){PaymentDiagnostics.clear(c)}
    @After fun cleanup(){PaymentDiagnostics.clear(c)}

    @Test fun countsOutcomesPerDayAndResetsAtMidnight(){
        val day=LocalDate.parse("2026-12-12")
        PaymentDiagnostics.alertSeen(c,1000,day);PaymentDiagnostics.alertSeen(c,2000,day);PaymentDiagnostics.alertSeen(c,3000,day)
        PaymentDiagnostics.outcome(c,PaymentOutcome.ADDED,day)
        PaymentDiagnostics.outcome(c,PaymentOutcome.SAVE_FAILED,day)
        PaymentDiagnostics.needsManualEntry(c,PaymentReviewReason.MULTIPLE_DIRECTIONS,day)
        PaymentDiagnostics.needsManualEntry(c,"unexpected free text",day)
        val s=PaymentDiagnostics.snapshot(c,day)
        assertEquals(3,s.alertsSeen);assertEquals(1,s.addedToInbox);assertEquals(1,s.saveFailures);assertEquals(2,s.manualTotal)
        assertEquals(mapOf(PaymentReviewReason.MULTIPLE_DIRECTIONS to 1,PaymentReviewReason.AMOUNT_AMBIGUOUS to 1),s.needsManualEntry)
        assertEquals(3000L,s.lastAlertAt)
        val next=day.plusDays(1)
        assertEquals(0,PaymentDiagnostics.snapshot(c,next).alertsSeen)
        PaymentDiagnostics.alertSeen(c,4000,next)
        val n=PaymentDiagnostics.snapshot(c,next)
        assertEquals(1,n.alertsSeen);assertEquals(0,n.addedToInbox);assertEquals(0,n.manualTotal)
    }

    @Test fun storesNoNotificationContent(){
        val day=LocalDate.parse("2026-12-12")
        PaymentDiagnostics.alertSeen(c,1000,day)
        PaymentDiagnostics.needsManualEntry(c,"Asha ₹100 123456789012",day)
        val stored=c.getSharedPreferences("payment_diagnostics",Context.MODE_PRIVATE).all.values.joinToString(" ")
        assertFalse(stored.contains("Asha"));assertFalse(stored.contains("123456789012"));assertFalse(stored.contains("₹"))
    }

    @Test fun listenerConnectionState(){
        PaymentDiagnostics.connected(c,100)
        assertTrue(PaymentDiagnostics.snapshot(c).listenerConnected)
        PaymentDiagnostics.disconnected(c,200)
        assertFalse(PaymentDiagnostics.snapshot(c).listenerConnected)
        PaymentDiagnostics.connected(c,300)
        assertTrue(PaymentDiagnostics.snapshot(c).listenerConnected)
    }

    @Test fun notificationTextUsesTitleAndBestBody(){
        assertEquals("₹100 received Asha paid you ₹100",paymentNotificationText("₹100 received","Asha paid you ₹100","Asha paid you",null))
        assertEquals("Paid ₹50 to Shop",paymentNotificationText("Paid ₹50",null,"to Shop",null))
        assertEquals("Payments Paid ₹50 to Shop",paymentNotificationText("Payments",null," ",arrayOf("Paid ₹50","to Shop")))
        val parser=PaymentParser(paymentSources.keys)
        val result=parser.parse("com.google.android.apps.nbu.paisa.user",paymentNotificationText("₹100 received","Asha paid you ₹100",null,null))
        assertTrue(result is PaymentDetection.Detected)
        assertEquals(PaymentDirection.CREDIT,(result as PaymentDetection.Detected).candidate.direction)
        assertEquals(10000L,result.candidate.amountPaise)
    }
}
