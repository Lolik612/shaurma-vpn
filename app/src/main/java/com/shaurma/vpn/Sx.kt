package com.shaurma.vpn

/** Строки приложения (адреса, хосты) хранятся зашифрованными и расшифровываются только на лету. */
object Sx {
    private val K = byteArrayOf(115,55,33,72,119,35,50,113,90,107)

    fun d(h: String): String {
        val b = ByteArray(h.length / 2) { (h.substring(it * 2, it * 2 + 2).toInt(16) xor K[it % K.size].toInt()).toByte() }
        return String(b, Charsets.UTF_8)
    }

    val api: String get() = d(BuildConfig.API_ENC)
    val dohComss = "1b43553804191d5e3e05001942271a50415f350516184526040e43043f190a"
    val dohCf = "1b43553804191d5e39071c42452e1b424014770f1d440f2b184e1d1534185e46542d055a"
    val dohGoogle = "1b43553804191d5e3e050019462718445e14750f1d440c3902464008"
}
