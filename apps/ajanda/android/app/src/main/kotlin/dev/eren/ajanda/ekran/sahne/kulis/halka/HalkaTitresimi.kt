package dev.eren.ajanda.ekran.sahne.kulis.halka

import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView

/** Halkanın dokunsal geri bildirimi; testte kaydedici verilir ([LocalHalkaTitresimi]). */
fun interface HalkaTitresimi {
    fun titret(d: HalkaDokunusu)
}

/** Testlerin ve önizlemenin titreşimi kaydetmesi için; `null`: sistemin titreşimi ([rememberHalkaTitresimi]). */
val LocalHalkaTitresimi = staticCompositionLocalOf<HalkaTitresimi?> { null }

/**
 * KULIS.md §7.3 çizelgesi: API 34+ yeni segment türleri, API 30+ `CONFIRM`/`REJECT`/`GESTURE_END`; daha eskide
 * belgedeki yedekler (`VIRTUAL_KEY`, `CLOCK_TICK`, `CONTEXT_CLICK`, `LONG_PRESS`; bitişin yedeği yok). Sistem ayarına
 * uyar (`View.performHapticFeedback`), izin gerekmez. Art arda iki titreşim arası en az 40 ms (hızlı sürüklemede taşma
 * olmasın); bu kısıt sevinç ve iş gibi seyrek anları da kapsar ama onlar kendi başına 40 ms içinde iki kez gelmez.
 */
internal fun sabitler(d: HalkaDokunusu, sdk: Int = Build.VERSION.SDK_INT): Int? = when (d) {
    HalkaDokunusu.BASLA -> if (sdk >= 34) HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE else HapticFeedbackConstants.VIRTUAL_KEY
    HalkaDokunusu.CEYREK -> if (sdk >= 34) HapticFeedbackConstants.SEGMENT_FREQUENT_TICK else HapticFeedbackConstants.CLOCK_TICK
    HalkaDokunusu.SAAT -> if (sdk >= 34) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.CLOCK_TICK
    HalkaDokunusu.IS, HalkaDokunusu.SEVINC -> if (sdk >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CONTEXT_CLICK
    HalkaDokunusu.UC -> if (sdk >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
    HalkaDokunusu.BITIS -> if (sdk >= 30) HapticFeedbackConstants.GESTURE_END else null
}

private class SistemTitresimi(private val view: View) : HalkaTitresimi {
    private var sonMs = Long.MIN_VALUE / 2

    override fun titret(d: HalkaDokunusu) {
        val simdi = SystemClock.uptimeMillis()
        if (simdi - sonMs < EN_AZ_ARALIK_MS) return
        val sabit = sabitler(d) ?: return
        sonMs = simdi
        view.performHapticFeedback(sabit)
    }
}

internal const val EN_AZ_ARALIK_MS = 40L

@Composable
internal fun rememberHalkaTitresimi(): HalkaTitresimi {
    val yerel = LocalHalkaTitresimi.current
    val view = LocalView.current
    return remember(yerel, view) { yerel ?: SistemTitresimi(view) }
}
