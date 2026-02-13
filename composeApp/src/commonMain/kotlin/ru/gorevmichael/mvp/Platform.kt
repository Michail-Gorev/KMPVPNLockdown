package ru.gorevmichael.mvp

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform