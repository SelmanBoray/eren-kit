package dev.eren.ajanda.ekran.sahne.kulis.rekor

import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView

/** Damga vurulunca dokunsal geri bildirim (§7.3 "Damga vurulur"); testte kaydedici verilir ([LocalDamgaTitresimi]). */
fun interface DamgaTitresimi {
    fun titret()
}

/** Testlerin titreşimi kaydetmesi için; `null`: sistemin titreşimi. */
val LocalDamgaTitresimi = staticCompositionLocalOf<DamgaTitresimi?> { null }

/** §7.3: `Confirm`; API 30 altında yedeği `CONTEXT_CLICK`. */
internal fun damgaSabiti(sdk: Int = Build.VERSION.SDK_INT): Int =
    if (sdk >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CONTEXT_CLICK

/** Sistem ayarına uyar (`View.performHapticFeedback`); art arda iki tık arası en az 40 ms (§7.3 kısıtı). */
private class SistemDamgaTitresimi(private val view: View) : DamgaTitresimi {
    private var sonMs = Long.MIN_VALUE / 2

    override fun titret() {
        val simdi = SystemClock.uptimeMillis()
        if (simdi - sonMs < EN_AZ_ARALIK_MS) return
        sonMs = simdi
        view.performHapticFeedback(damgaSabiti())
    }
}

internal const val EN_AZ_ARALIK_MS = 40L

@Composable
internal fun rememberDamgaTitresimi(): DamgaTitresimi {
    val yerel = LocalDamgaTitresimi.current
    val view = LocalView.current
    return remember(yerel, view) { yerel ?: SistemDamgaTitresimi(view) }
}
