package dev.greednim.daycap.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

/**
 * Prompts for the existing PIN and calls [verify] with the entered digits.
 * [verify] reports success through its callback so PBKDF2 stays off the main
 * thread in the ViewModel.
 */
@Composable
fun PinVerifyDialog(
    title: String,
    message: String,
    confirmLabel: String = "Confirm",
    destructive: Boolean = false,
    onDismiss: () -> Unit,
    onVerified: () -> Unit,
    verify: (String, (Boolean) -> Unit) -> Unit,
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    fun submit() {
        if (loading || pin.length !in 4..6) return
        loading = true
        error = null
        verify(pin) { ok ->
            loading = false
            if (ok) {
                onVerified()
            } else {
                error = "Incorrect PIN. Try again."
                pin = ""
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!loading) onDismiss() },
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PinField(
                    value = pin,
                    label = "PIN",
                    enabled = !loading,
                    isError = error != null,
                    onValueChange = {
                        pin = it
                        error = null
                    },
                    onDone = ::submit,
                    supportingError = error,
                    modifier = Modifier.focusRequester(focusRequester),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = ::submit,
                enabled = pin.length in 4..6 && !loading,
                colors = if (destructive) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
            ) {
                Text(if (loading) "Checking…" else confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !loading) { Text("Cancel") }
        },
    )
}

/**
 * Sets a new 4-6 digit PIN. When [requireCurrent] is true the current PIN is
 * required first, and [onSubmit] receives it alongside the new PIN.
 */
@Composable
fun PinSetDialog(
    title: String,
    message: String,
    requireCurrent: Boolean,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onSubmit: (currentPin: String, newPin: String, (Boolean) -> Unit) -> Unit,
) {
    var current by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    fun submit() {
        if (loading) return
        when {
            requireCurrent && current.length !in 4..6 -> {
                error = "Enter your current PIN."
                return
            }
            newPin.length !in 4..6 -> {
                error = "PIN must be 4–6 digits."
                return
            }
            newPin != confirmPin -> {
                error = "PINs do not match."
                return
            }
        }
        loading = true
        error = null
        onSubmit(if (requireCurrent) current else "", newPin) { ok ->
            loading = false
            if (ok) {
                onDismiss()
            } else {
                error = if (requireCurrent) "Current PIN is incorrect." else "Could not save PIN."
                if (requireCurrent) current = ""
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!loading) onDismiss() },
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (requireCurrent) {
                    PinField(
                        value = current,
                        label = "Current PIN",
                        enabled = !loading,
                        isError = error != null,
                        onValueChange = {
                            current = it
                            error = null
                        },
                        modifier = Modifier.focusRequester(focusRequester),
                    )
                }
                PinField(
                    value = newPin,
                    label = "New PIN (4–6 digits)",
                    enabled = !loading,
                    isError = error != null,
                    onValueChange = {
                        newPin = it
                        error = null
                    },
                    modifier = if (!requireCurrent) {
                        Modifier.focusRequester(focusRequester)
                    } else {
                        Modifier
                    },
                )
                PinField(
                    value = confirmPin,
                    label = "Confirm new PIN",
                    enabled = !loading,
                    isError = error != null,
                    onValueChange = {
                        confirmPin = it
                        error = null
                    },
                    onDone = ::submit,
                )
                error?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = ::submit,
                enabled = !loading &&
                    (!requireCurrent || current.length in 4..6) &&
                    newPin.length in 4..6 &&
                    confirmPin.length in 4..6,
            ) {
                Text(if (loading) "Saving…" else confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !loading) { Text("Cancel") }
        },
    )
}

@Composable
private fun PinField(
    value: String,
    label: String,
    enabled: Boolean,
    isError: Boolean,
    onValueChange: (String) -> Unit,
    onDone: (() -> Unit)? = null,
    supportingError: String? = null,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { input ->
            if (input.length <= 6 && input.all(Char::isDigit)) onValueChange(input)
        },
        label = { Text(label) },
        singleLine = true,
        enabled = enabled,
        isError = isError,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.NumberPassword,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        supportingText = if (supportingError != null) {
            {
                Text(
                    text = supportingError,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                )
            }
        } else {
            null
        },
        shape = MaterialTheme.shapes.small,
        modifier = modifier.fillMaxWidth(),
    )
}
