package com.akshayashokcode.pockettoys

import androidx.compose.runtime.remember
import com.akshayashokcode.pockettoys.platform.iosServices
import com.akshayashokcode.pockettoys.ui.glass.MakeGlass
import com.akshayashokcode.pockettoys.ui.glass.glassViewController

fun MainViewController(makeGlass: MakeGlass?) = glassViewController(makeGlass) { App(remember { iosServices() }) }
