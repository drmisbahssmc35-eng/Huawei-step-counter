package com.progresspal.app.money

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.progresspal.app.money.ui.App
import com.progresspal.app.money.ui.AppTheme
import com.progresspal.app.money.ui.MainViewModel

/**
 * Money Management inside Progress Pal. A linked Money Lover export is re-read on opening and on
 * coming back; the link and the credit card are in the Cards tab beside Budgets.
 */
@Composable
fun MoneyScreen(onBack: () -> Unit, startAdd: Boolean = false) {
    val vm: MainViewModel = viewModel()

    // Check the linked export on opening and whenever Progress Pal comes back to the front.
    LaunchedEffect(Unit) { vm.syncMoneyLover() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) vm.syncMoneyLover() }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }

    AppTheme {
        // Money Lover link and the credit card live in the Cards tab (beside Budgets).
        Box(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) { App(startAdd = startAdd, onAddDone = onBack) }
    }
}
