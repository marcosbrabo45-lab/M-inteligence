package com.mocriative.intelligence

import com.mocriative.intelligence.core.CrashState
import com.mocriative.intelligence.core.DeviceCapability
import com.mocriative.intelligence.core.Profile
import com.mocriative.intelligence.core.ProfileMode
import com.mocriative.intelligence.core.ProfileResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileTest {
    private val gb = 1024L * 1024 * 1024

    // Valores nominais de fichas técnicas, não medições dos aparelhos.
    private val j2Core = DeviceCapability(isLowRamDevice = true, totalMemBytes = 1 * gb)
    private val redmi = DeviceCapability(isLowRamDevice = false, totalMemBytes = 8 * gb)

    private fun resolve(mode: ProfileMode, device: DeviceCapability, safe: Boolean = false) =
        ProfileResolver.resolve(mode, device, safe).profile

    @Test
    fun `automatico escolhe pela capacidade`() {
        assertEquals(Profile.LITE, resolve(ProfileMode.AUTO, j2Core))
        assertEquals(Profile.PERFORMANCE, resolve(ProfileMode.AUTO, redmi))
    }

    @Test
    fun `sinal de pouca RAM prevalece sobre o total`() {
        assertEquals(Profile.LITE, resolve(ProfileMode.AUTO, redmi.copy(isLowRamDevice = true)))
    }

    @Test
    fun `limite de 3 GB`() {
        val limit = ProfileResolver.PERFORMANCE_MIN_RAM_BYTES
        assertEquals(Profile.LITE, resolve(ProfileMode.AUTO, DeviceCapability(false, limit - 1)))
        assertEquals(Profile.PERFORMANCE, resolve(ProfileMode.AUTO, DeviceCapability(false, limit)))
        assertEquals(Profile.LITE, resolve(ProfileMode.AUTO, DeviceCapability(false, 0)))
    }

    @Test
    fun `escolha manual vence a deteccao`() {
        assertEquals(Profile.PERFORMANCE, resolve(ProfileMode.PERFORMANCE, j2Core))
        assertEquals(Profile.LITE, resolve(ProfileMode.LITE, redmi))
    }

    @Test
    fun `protecao forca Lite`() {
        assertEquals(Profile.LITE, resolve(ProfileMode.PERFORMANCE, redmi, safe = true))
        assertEquals(Profile.LITE, resolve(ProfileMode.AUTO, redmi, safe = true))
    }

    @Test
    fun `duas falhas proximas em Performance ativam a protecao`() {
        val first = CrashState().afterCrash(Profile.PERFORMANCE, 1_000_000)
        assertFalse(first.safeMode)
        assertTrue(first.afterCrash(Profile.PERFORMANCE, 1_060_000).safeMode)
    }

    @Test
    fun `falhas distantes ou em Lite nao ativam a protecao`() {
        val first = CrashState().afterCrash(Profile.PERFORMANCE, 1_000_000)
        assertFalse(first.afterCrash(Profile.PERFORMANCE, 1_000_000 + CrashState.WINDOW_MILLIS + 1).safeMode)
        assertEquals(first, first.afterCrash(Profile.LITE, 1_010_000))
    }
}
