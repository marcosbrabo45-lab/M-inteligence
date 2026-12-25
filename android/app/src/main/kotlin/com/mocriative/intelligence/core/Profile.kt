package com.mocriative.intelligence.core

/** Escolha do usuário. */
enum class ProfileMode(val label: String) {
    AUTO("Automático"),
    LITE("Lite"),
    PERFORMANCE("Performance"),
}

/** Perfil efetivamente aplicado. */
enum class Profile(val label: String, val chatLimit: Int, val keepsScreens: Boolean) {
    LITE("Lite", chatLimit = 20, keepsScreens = false),
    PERFORMANCE("Performance", chatLimit = 100, keepsScreens = true),
}

data class DeviceCapability(val isLowRamDevice: Boolean, val totalMemBytes: Long)

data class ProfileDecision(val profile: Profile, val reason: String)

object ProfileResolver {
    /** Limite inicial, a ajustar com medições nos aparelhos reais. */
    const val PERFORMANCE_MIN_RAM_BYTES = 3L * 1024 * 1024 * 1024

    fun resolve(mode: ProfileMode, device: DeviceCapability, safeMode: Boolean): ProfileDecision = when {
        safeMode && mode != ProfileMode.LITE ->
            ProfileDecision(Profile.LITE, "proteção após falhas repetidas em Performance")
        mode == ProfileMode.LITE -> ProfileDecision(Profile.LITE, "escolha manual")
        mode == ProfileMode.PERFORMANCE -> ProfileDecision(Profile.PERFORMANCE, "escolha manual")
        else -> detect(device)
    }

    fun detect(device: DeviceCapability): ProfileDecision = when {
        device.isLowRamDevice ->
            ProfileDecision(Profile.LITE, "o Android classifica o aparelho como de pouca RAM")
        device.totalMemBytes < PERFORMANCE_MIN_RAM_BYTES ->
            ProfileDecision(Profile.LITE, "RAM total abaixo de 3 GB")
        else -> ProfileDecision(Profile.PERFORMANCE, "RAM total de 3 GB ou mais")
    }
}

/** Falhas recentes em Performance; duas em dez minutos ativam a proteção. */
data class CrashState(val count: Int = 0, val lastAtMillis: Long = 0L) {
    val safeMode: Boolean get() = count >= LIMIT

    fun afterCrash(profile: Profile, nowMillis: Long): CrashState {
        if (profile != Profile.PERFORMANCE) return this
        val recent = nowMillis - lastAtMillis in 0..WINDOW_MILLIS
        return CrashState(if (recent) count + 1 else 1, nowMillis)
    }

    companion object {
        const val LIMIT = 2
        const val WINDOW_MILLIS = 10 * 60 * 1000L
    }
}
