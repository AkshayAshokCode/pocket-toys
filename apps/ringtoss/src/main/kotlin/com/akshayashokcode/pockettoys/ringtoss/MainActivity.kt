package com.akshayashokcode.pockettoys.ringtoss

import com.akshayashokcode.pockettoys.GameActivity
import com.akshayashokcode.pockettoys.ringtoss.RingTossApp

class MainActivity : GameActivity({ services, _ -> RingTossApp(services) })
