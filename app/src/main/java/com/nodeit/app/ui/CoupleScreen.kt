package com.nodeit.app.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nodeit.app.couple.Couple
import com.nodeit.app.widget.NoteWidget
import kotlinx.coroutines.delay

private const val CODE_LENGTH = 8
private const val PARTNER_CHECK_MS = 5_000L

@Composable
fun CoupleScreen(couple: CoupleViewModel) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { couple.refresh() }
    ShowMessage(couple.message, snackbar) { if (couple.message == it) couple.message = null }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val partner = couple.couple
            TwoNodes(partner, couple.myPicture, couple.partnerPicture)
            when {
                partner != null -> Paired(partner, couple)
                couple.account == Account.SIGNED_OUT -> SignIn(couple)
                couple.account == Account.SIGNED_IN -> Pairing(couple)
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun SignIn(couple: CoupleViewModel) {
    val activity = LocalActivity.current ?: return
    Title("Draw for each other")
    Body("Sign in, pair with your partner, and your notes go straight to them.")
    Button({ couple.signIn(activity) }, enabled = !couple.busy) { Text("Continue with Google") }
}

@Composable
private fun Pairing(couple: CoupleViewModel) {
    val context = LocalContext.current
    val code = couple.inviteCode
    var typedCode by remember { mutableStateOf("") }

    Title("Pair with your partner")
    if (code == null) {
        Body("One of you creates a code, and the other enters it.")
        Button(couple::createInvite, enabled = !couple.busy) { Text("Create a code") }
    } else {
        LaunchedEffect(code) {
            while (true) {
                delay(PARTNER_CHECK_MS)
                couple.refresh()
            }
        }
        Text(code, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.headlineLarge, fontSize = 40.sp, letterSpacing = 4.sp)
        Body("Send this to your partner. It works once and lasts a day.")
        Button({ shareCode(context, code) }) { Text("Share code") }
    }

    Spacer(Modifier.height(16.dp))
    Text("Have a code?", style = MaterialTheme.typography.titleMedium)
    OutlinedTextField(
        typedCode,
        onValueChange = { typedCode = it.filter(Char::isLetterOrDigit).take(CODE_LENGTH).uppercase() },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Your partner's code") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
    )
    OutlinedButton({ couple.join(typedCode) }, enabled = !couple.busy && typedCode.length == CODE_LENGTH) { Text("Pair") }
    TextButton(couple::signOut, enabled = !couple.busy) { Text("Sign out") }
}

@Composable
private fun Paired(pair: Couple, couple: CoupleViewModel) {
    var editingDetails by remember { mutableStateOf(false) }
    var editingName by remember { mutableStateOf(false) }
    var unpairing by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) couple.setPicture(uri)
    }
    Title("You and ${pair.partnerName}")
    Body("You're paired. Notes you send appear in ${pair.partnerName}'s Feed and on their widget.")
    TogetherCard(pair, couple.partnerPicture) { editingDetails = true }
    OutlinedButton({ editingName = true }, enabled = !couple.busy) { Text("Change my name") }
    OutlinedButton({ picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }, enabled = !couple.busy) {
        Text(if (couple.myPicture == null) "Add my picture" else "Change my picture")
    }
    if (editingName) NameDialog(pair, onSave = couple::saveName, onClose = { editingName = false })
    if (editingDetails) TogetherDialog(pair, onSave = couple::saveDetails, onClose = { editingDetails = false })
    AddWidget()
    TextButton(couple::signOut, enabled = !couple.busy) { Text("Sign out") }
    TextButton({ unpairing = true }, enabled = !couple.busy) { Text("Unpair", color = MaterialTheme.colorScheme.error) }
    if (unpairing) UnpairDialog(pair.partnerName, onUnpair = couple::unpair, onClose = { unpairing = false })
}

@Composable
private fun AddWidget() {
    val context = LocalContext.current
    val manager = AppWidgetManager.getInstance(context)
    if (!manager.isRequestPinAppWidgetSupported) return
    Button({ manager.requestPinAppWidget(ComponentName(context, NoteWidget::class.java), null, null) }) {
        Text("Add the widget")
    }
}

@Composable
private fun Title(text: String) = Text(text, style = MaterialTheme.typography.headlineLarge)

@Composable
private fun Body(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)

private fun shareCode(context: Context, code: String) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, "Pair with me on Node it! Open the Us tab and enter this code: $code")
    context.startActivity(Intent.createChooser(send, null))
}
