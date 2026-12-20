package com.akshayashokcode.pockettoys.marbles

import androidx.compose.runtime.remember
import androidx.compose.ui.window.ComposeUIViewController
import com.akshayashokcode.pockettoys.platform.iosServices

/** The iOS app's whole screen: called from the Xcode target's Swift. */
fun MarblesViewController() = ComposeUIViewController { MarblesApp(remember { iosServices() }) }
