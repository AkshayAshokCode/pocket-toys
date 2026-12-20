package com.akshayashokcode.pockettoys.carrom

import com.akshayashokcode.pockettoys.GameActivity
import com.akshayashokcode.pockettoys.carrom.CarromApp

class MainActivity : GameActivity({ services, _ -> CarromApp(services) })
