package com.shaurma.vpn

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.security.MessageDigest

/**
 * Проверка подлинности сборки.
 *
 * 1) Сверяем отпечаток ключа, которым подписан установленный apk, с тем, что зашит в сборку
 *    (Sx.sig, записан при компиляции из shaurma.jks). Если кто-то разобрал приложение и
 *    пересобрал его своим ключом (единственный способ переподписать apk без нашего ключа) —
 *    отпечаток не совпадёт. В этом случае показываем экран "ставь из официального источника"
 *    и дальше приложение не работает.
 * 2) Проверяем, что важные части на месте (нативное ядро Xray, ключевые классы). Если их нет —
 *    кто-то вырезал код, оставив только интерфейс — тогда работать не даём вообще (краш).
 */
object Guard {
    var sigOk = true; private set

    fun check(c: Context): Boolean {
        sigOk = checkSignature(c)
        if (sigOk) checkIntegrity(c) // при нарушении целостности бросает исключение — приложение падает
        return sigOk
    }

    private fun sha256Hex(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    private fun checkSignature(c: Context): Boolean {
        return try {
            val expected = Sx.d(BuildConfig.SIG_ENC)
            val pm = c.packageManager
            val sigs: List<ByteArray> = if (Build.VERSION.SDK_INT >= 28) {
                val info = pm.getPackageInfo(c.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val si = info.signingInfo ?: return false
                (if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory).map { it.toByteArray() }
            } else {
                @Suppress("DEPRECATION")
                val info = pm.getPackageInfo(c.packageName, PackageManager.GET_SIGNATURES)
                @Suppress("DEPRECATION")
                (info.signatures ?: emptyArray()).map { it.toByteArray() }
            }
            sigs.isNotEmpty() && sigs.any { sha256Hex(it) == expected }
        } catch (e: Exception) {
            false
        }
    }

    private fun checkIntegrity(c: Context) {
        // Ядро Xray — отдельный native-файл; без него туннель не работает, значит код вырезан.
        // Проверяем сам файл на диске (а не классы по имени: их имена всё равно переименовывает R8).
        val lib = File(c.applicationInfo.nativeLibraryDir, "libxray.so")
        if (!lib.exists() || lib.length() < 1_000_000L) throw IllegalStateException("core missing")
    }
}
