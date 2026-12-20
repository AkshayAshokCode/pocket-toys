package com.akshayashokcode.pockettoys.copyme

import com.akshayashokcode.pockettoys.GameActivity
import com.akshayashokcode.pockettoys.copyme.CopyMeApp

class MainActivity : GameActivity({ services, _ -> CopyMeApp(services) })
