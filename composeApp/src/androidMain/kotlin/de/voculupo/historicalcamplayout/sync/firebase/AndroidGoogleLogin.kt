package de.voculupo.historicalcamplayout.sync.firebase

import android.app.Activity
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import de.voculupo.historicalcamplayout.sync.CloudException
import de.voculupo.historicalcamplayout.sync.CloudProblem

/** Android's own sheet with the Google accounts on the device. */
internal class AndroidGoogleLogin(
    /** The project's web client; Firebase accepts only tokens made for that. */
    private val webClientId: String,
    private val activity: () -> Activity?,
) : GoogleLogin {
    override suspend fun idToken(): String? {
        val context = activity() ?: return null
        val request = GetCredentialRequest.Builder().addCredentialOption(GetSignInWithGoogleOption.Builder(webClientId).build()).build()
        return try {
            val credential = CredentialManager.create(context).getCredential(context, request).credential
            GoogleIdTokenCredential.createFrom(credential.data).idToken
        } catch (_: GetCredentialCancellationException) {
            null
        } catch (e: GetCredentialException) {
            throw CloudException(CloudProblem.OTHER, e)
        }
    }
}
