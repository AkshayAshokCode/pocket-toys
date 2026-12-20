package com.akshayashokcode.pockettoys.spinningtop

import com.akshayashokcode.pockettoys.GameActivity
import com.akshayashokcode.pockettoys.top.SpinningTopApp

class MainActivity : GameActivity({ services, _ -> SpinningTopApp(services) })
