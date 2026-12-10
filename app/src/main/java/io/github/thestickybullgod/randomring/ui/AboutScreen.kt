// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

package io.github.thestickybullgod.randomring.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.thestickybullgod.randomring.BuildConfig
import io.github.thestickybullgod.randomring.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val licenseText = remember {
        runCatching { context.assets.open("LICENSE.txt").bufferedReader().use { it.readText() } }
            .getOrDefault("")
    }
    val sourceUrl = stringResource(R.string.source_url)
    val licenseUrl = stringResource(R.string.license_url)
    val donateUrl = stringResource(R.string.donate_url)
    fun open(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        } catch (_: ActivityNotFoundException) {
            // No browser installed; the URL is shown on screen anyway.
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.about)) },
                navigationIcon = { TextButton(onClick = onBack) { Text("← " + stringResource(R.string.back)) } },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.about_version, BuildConfig.VERSION_NAME))
            Text(stringResource(R.string.about_copyright))
            Text(stringResource(R.string.about_free))
            if (BuildConfig.SHOW_DONATE) {
                Text(stringResource(R.string.about_donate_note))
                Button(onClick = { open(donateUrl) }) { Text("♥ " + stringResource(R.string.about_donate)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { open(sourceUrl) }) { Text(stringResource(R.string.about_source)) }
                OutlinedButton(onClick = { open(licenseUrl) }) { Text(stringResource(R.string.about_license_online)) }
            }
            Text(sourceUrl, style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.about_license_text), style = MaterialTheme.typography.titleSmall)
            Text(licenseText, fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 14.sp)
        }
    }
}
