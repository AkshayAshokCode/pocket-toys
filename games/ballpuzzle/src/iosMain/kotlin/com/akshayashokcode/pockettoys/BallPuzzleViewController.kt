package com.akshayashokcode.pockettoys

import androidx.compose.runtime.remember
import com.akshayashokcode.pockettoys.platform.iosServices
import com.akshayashokcode.pockettoys.ui.glass.MakeGlass
import com.akshayashokcode.pockettoys.ui.glass.glassViewController

/** The iOS app's whole screen: called from the Xcode target's Swift. */
fun BallPuzzleViewController(makeGlass: MakeGlass?) = glassViewController(makeGlass) { BallPuzzleApp(remember { iosServices() }) }
