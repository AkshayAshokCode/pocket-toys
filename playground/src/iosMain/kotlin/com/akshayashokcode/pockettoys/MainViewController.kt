package com.akshayashokcode.pockettoys

import androidx.compose.runtime.remember
import androidx.compose.ui.window.ComposeUIViewController
import com.akshayashokcode.pockettoys.platform.iosServices

fun MainViewController() = ComposeUIViewController { App(remember { iosServices() }) }
