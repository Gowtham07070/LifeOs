package com.lifeos.app

import android.content.Context

/**
 * Owner choices for payment capture, kept beside the detection switch in the "payment_detection" preferences.
 * Automatic recording is on unless the owner turns it off: clear alerts go into the ledger at once and wait
 * in the inbox for Approve (keep) or Reject (remove from the ledger).
 */
internal object PaymentCaptureSettings {
    private const val PREFS="payment_detection"
    private const val AUTO_RECORD="auto_record"
    fun autoRecord(context:Context):Boolean=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getBoolean(AUTO_RECORD,true)
    fun setAutoRecord(context:Context,on:Boolean){
        check(context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putBoolean(AUTO_RECORD,on).commit())
    }
}
