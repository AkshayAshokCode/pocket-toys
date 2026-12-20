package com.akshayashokcode.pockettoys.marbles

import com.akshayashokcode.pockettoys.GameActivity
import com.akshayashokcode.pockettoys.marbles.MarblesApp

class MainActivity : GameActivity({ services, _ -> MarblesApp(services) })
