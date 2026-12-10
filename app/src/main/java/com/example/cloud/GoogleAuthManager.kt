package com.example.cloud

import android.app.Activity
import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.gms.auth.api.identity.AuthorizationClient
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class GoogleAuthManager(private val context: Context) {
    private val credentialManager = CredentialManager.create(context)
    private val driveScope = Scope("https://www.googleapis.com/auth/drive.appdata")

    suspend fun signInWithCredentialManager(serverClientId: String = ""): Result<String> = withContext(Dispatchers.IO) {
        try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(serverClientId)
                .setAutoSelectEnabled(false)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val response = credentialManager.getCredential(context, request)
            val credential = response.credential
            val googleIdCredential = GoogleIdTokenCredential.createFrom(credential.data)
            Result.success(googleIdCredential.id)
        } catch (e: Exception) {
            Result.failure(CloudError.AuthenticationError())
        }
    }

    suspend fun requestDriveScope(activity: Activity): Result<String> = withContext(Dispatchers.Main) {
        try {
            val authRequest = AuthorizationRequest.Builder()
                .setRequestedScopes(listOf(driveScope))
                .build()

            val authorizationClient: AuthorizationClient = Identity.getAuthorizationClient(activity)
            val authResult = authorizationClient.authorize(authRequest).await()
            val accessToken = authResult.accessToken
            if (accessToken != null) {
                Result.success(accessToken)
            } else {
                Result.failure(CloudError.ScopeDeclinedError())
            }
        } catch (e: Exception) {
            Result.failure(CloudError.ScopeDeclinedError())
        }
    }

    suspend fun signOut(activity: Activity): Result<Unit> = withContext(Dispatchers.Main) {
        try {
            Identity.getSignInClient(activity).signOut().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(CloudError.UnknownError(e.message))
        }
    }

    suspend fun deleteCloudCopy(driveRepository: DriveRepository, accessToken: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val fileId = driveRepository.findVaultFile(accessToken)
            if (fileId != null) {
                driveRepository.deleteVault(accessToken, fileId)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(CloudError.UnknownError(e.message))
        }
    }
}
