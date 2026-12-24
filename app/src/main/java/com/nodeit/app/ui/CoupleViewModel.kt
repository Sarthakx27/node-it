package com.nodeit.app.ui

import android.app.Activity
import android.app.Application
import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nodeit.app.NodeItApp
import com.nodeit.app.couple.Couple
import com.nodeit.app.couple.PairingException
import com.nodeit.app.couple.PairingProblem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

enum class Account { LOADING, SIGNED_OUT, SIGNED_IN }

class CoupleViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as NodeItApp
    // Remembered so that sending also works without a connection.
    private val saved = application.getSharedPreferences("couple", Context.MODE_PRIVATE)

    var account by mutableStateOf(Account.LOADING)
        private set
    var couple by mutableStateOf(savedCouple())
        private set
    var inviteCode by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            try {
                load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("CoupleViewModel", "Could not refresh", e)
            }
        }
    }

    fun signIn(activity: Activity) = run("Sign-in didn't work. Check that this phone has a Google account and a connection, then try again.") {
        if (app.service.signIn(activity)) load()
    }

    fun signOut() = run("Sign-out didn't work. Check your connection and try again.") {
        app.service.signOut()
        load()
    }

    fun createInvite() = run("A code couldn't be created. Check your connection and try again.") {
        inviteCode = app.service.createInvite()
    }

    fun join(code: String) = run("Pairing didn't work. Check your connection and try again.") {
        app.service.join(code)
        load()
    }

    private suspend fun load() {
        val signedIn = app.service.userId() != null
        account = if (signedIn) Account.SIGNED_IN else Account.SIGNED_OUT
        val current = if (signedIn) app.service.couple() else null
        val justPaired = current != null && couple == null
        remember(current)
        if (current != null || !signedIn) inviteCode = null
        if (justPaired) app.requestSync()
    }

    private fun run(failure: String, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: PairingException) {
                message = when (e.problem) {
                    PairingProblem.INVALID_CODE -> "That code is wrong or has expired. Ask your partner for a new one."
                    PairingProblem.OWN_CODE -> "That's your own code. Send it to your partner to enter on their phone."
                    PairingProblem.ALREADY_PAIRED -> "One of you is already paired with someone."
                }
            } catch (e: Exception) {
                Log.e("CoupleViewModel", failure, e)
                message = failure
            } finally {
                busy = false
            }
        }
    }

    private fun savedCouple(): Couple? {
        val id = saved.getString("id", null) ?: return null
        return Couple(id, saved.getString("partner", null).orEmpty())
    }

    private fun remember(current: Couple?) {
        couple = current
        saved.edit {
            putString("id", current?.id)
            putString("partner", current?.partnerName)
        }
    }
}
