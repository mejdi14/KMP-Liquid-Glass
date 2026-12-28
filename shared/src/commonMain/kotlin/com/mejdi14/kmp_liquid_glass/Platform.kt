package com.mejdi14.kmp_liquid_glass

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform
