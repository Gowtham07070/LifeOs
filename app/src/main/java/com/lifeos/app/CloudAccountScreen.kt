package com.lifeos.app

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.ClearCredentialStateRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private fun webClientId(context: Context):String? {
    val res=context.resources.getIdentifier("default_web_client_id","string",context.packageName)
    return if(res==0)null else context.getString(res).takeIf{it.isNotBlank()}
}

@Composable internal fun CloudAccountScreen(){
    val context=LocalContext.current
    val auth=remember{FirebaseApp.getApps(context).firstOrNull{it.name==FirebaseApp.DEFAULT_APP_NAME}?.let{FirebaseAuth.getInstance(it)}}
    val client=remember{webClientId(context)}
    var user by remember{mutableStateOf(auth?.currentUser)}
    var busy by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf("")}
    val scope=rememberCoroutineScope()
    DisposableEffect(auth){
        val listener=FirebaseAuth.AuthStateListener{user=it.currentUser}
        auth?.addAuthStateListener(listener)
        onDispose{auth?.removeAuthStateListener(listener)}
    }
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
        Text("Google account",style=MaterialTheme.typography.titleLarge)
        Text("Sign-in is optional. Your local vault stays on this device; signing in or out does not transfer its ownership or upload financial records.",style=MaterialTheme.typography.bodySmall)
        if(auth==null || client==null){
            Text("Cloud configuration unavailable. This build works offline. A registered signing certificate and updated Firebase configuration are required for Google sign-in.")
        }else if(user==null){
            StudioButton(enabled=!busy,onClick={
                if(!busy){busy=true;error="";scope.launch{
                    try{
                        val manager=CredentialManager.create(context)
                        val request=GetCredentialRequest.Builder().addCredentialOption(GetSignInWithGoogleOption.Builder(client).build()).build()
                        val credential=manager.getCredential(context,request).credential
                        require(credential is CustomCredential && credential.type==GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
                        val token=GoogleIdTokenCredential.createFrom(credential.data).idToken
                        auth.signInWithCredential(GoogleAuthProvider.getCredential(token,null)).await()
                    }catch(e:CancellationException){throw e}catch(_:Exception){error="Sign-in unavailable or cancelled. Check your network and signing configuration."}finally{busy=false}
                }}
            }){Text(if(busy)"Connecting…" else "Sign in with Google")}
        }else{
            Text(user?.email?:"Google account connected")
            Text("Shared tasks are available after the server rules are deployed. Encrypted cloud backup is separately opt-in.",style=MaterialTheme.typography.bodySmall)
            StudioSecondary(enabled=!busy,onClick={busy=true;error="";scope.launch{
                try{CloudVault(context.applicationContext).disable();auth.signOut();CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())}
                catch(e:CancellationException){throw e}catch(_:Exception){error="Account signed out locally; credential cleanup may need retry."}finally{busy=false}
            }}){Text("Sign out")}
        }
        if(error.isNotBlank())Text(error,color=MaterialTheme.colorScheme.error)
    }
}
