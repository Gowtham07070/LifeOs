package com.lifeos.app
import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.fragment.app.FragmentActivity
import androidx.core.content.ContextCompat

internal object AppLock{
    const val PREFS="app_lock"
    private val authenticators=BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    fun available(context:Context)=BiometricManager.from(context).canAuthenticate(authenticators)==BiometricManager.BIOMETRIC_SUCCESS
    fun authenticate(activity:FragmentActivity,onSuccess:()->Unit,onError:(String)->Unit){
        val prompt=BiometricPrompt(activity,ContextCompat.getMainExecutor(activity),object:BiometricPrompt.AuthenticationCallback(){
            override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult){onSuccess()}
            override fun onAuthenticationError(code:Int,message:CharSequence){onError(message.toString())}
        })
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Unlock LifeOS").setSubtitle("Use your biometric or device screen lock").setAllowedAuthenticators(authenticators).build())
    }
}
