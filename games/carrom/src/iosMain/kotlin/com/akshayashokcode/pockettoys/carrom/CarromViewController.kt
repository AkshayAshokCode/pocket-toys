package com.akshayashokcode.pockettoys.carrom

import androidx.compose.runtime.remember
import androidx.compose.ui.window.ComposeUIViewController
import com.akshayashokcode.pockettoys.platform.iosServices

/** The iOS app's whole screen: called from the Xcode target's Swift. */
fun CarromViewController() = ComposeUIViewController { CarromApp(remember { iosServices() }) }
