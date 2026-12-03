package dev.eren.ajanda.ekran.sahne.cizim

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.PathParser

/**
 * Ayrıştırılmış parça: yol bir kez kurulur ve çizimler arasında paylaşılır (SAHNE.md §7.4). Yalnız ana iş
 * parçacığında kullanılır (Compose çizimi).
 */
internal class HazirParca(
    val parca: Parca,
    val yol: Path,
    /** Sınır kutusu (dönüş uygulanmış); pırıltı ve köpük kendi merkezinde ölçeklenir. */
    val sinir: Rect,
    /** İmza için yol ölçeri (uzunluk ve kırpma); öteki parçalarda `null`. */
    val olcer: PathMeasure?,
) {
    val merkez: Offset get() = sinir.center

    /** İmzanın kırpılmış hâli için yeniden kullanılan yol. */
    val kirpik: Path? = if (olcer != null) Path() else null

    /** Boyalı hâldeki çizgi (yuvarlak uç ve köşe); dolgu parçasında `null`. */
    val boyaliCizgi: Stroke? = parca.cizgi?.let { Stroke(width = it, cap = StrokeCap.Round, join = StrokeJoin.Round) }

    /** Mürekkep kipinde parçanın görevi (DEFTER.md §8.5); yapıcıdaki rol, saydamlık ve canlanmadan bir kez çıkarılır. */
    val murekkepRolu: MurekkepRolu = murekkepRolu(parca)
}

/**
 * Mürekkep kipinin (DEFTER.md §8.5) parça görevleri. `Parca` hangi kurucuyla (`pf`, `pd`, `zemin`…) eklendiğini
 * saklamaz; rol, saydamlık, çizgi ve canlanmadan geri çıkarılır.
 */
internal enum class MurekkepRolu {
    /** `pf`: dolgu `murekkep` %16 + 1.2 birim kontur. */
    GOVDE,

    /** `pd`: dolgu `murekkep` %78 (parçanın kendi saydamlığıyla çarpılır). */
    KOYU,

    /** `pl`: dolgu `kagit` (kâğıdın kendi ışığı) + kontur. */
    ACIK,

    /** `zemin` (yer gölgesi, `rs-zemin`): dolgu `murekkep` %10. */
    GOLGE,

    /** Köpük: yalnız kontur. */
    KONTUR,

    /** `ps`, `ps2`, `ps3`, imza: rolün kalınlığında `murekkep` çizgi, parçanın saydamlığıyla. */
    CIZGI,

    /** `pb2`: çizilmez. */
    ATLA,
}

private fun murekkepRolu(p: Parca): MurekkepRolu = when {
    p.cizgi != null -> MurekkepRolu.CIZGI
    p.rol == Rol.B -> MurekkepRolu.ATLA
    p.canli == Canlanma.KOPUK -> MurekkepRolu.KONTUR
    p.rol == Rol.F -> MurekkepRolu.GOVDE
    p.rol == Rol.L -> MurekkepRolu.ACIK
    p.rol == Rol.D && p.alfa == 0.28f -> MurekkepRolu.GOLGE
    else -> MurekkepRolu.KOYU
}

internal class HazirCizim(val parcalar: List<HazirParca>) {
    /** Sürekli döngüsü olan parça var mı (köpük, buhar, pırıltı): yoksa saat hiç kurulmaz. */
    val surekliVar: Boolean = parcalar.any { it.parca.canli?.surekli == true }

    /** Bir kez oynayan parça var mı (imza, kalem). */
    val tekSeferVar: Boolean = parcalar.any { it.parca.canli?.surekli == false }

    val kopukVar: Boolean = parcalar.any { it.parca.canli == Canlanma.KOPUK }

    companion object {
        fun kur(cizim: Cizim): HazirCizim = HazirCizim(cizim.parcalar.map { hazirla(it) })

        fun hazirla(p: Parca): HazirParca {
            val yol = PathParser().parsePathString(p.yol).toPath()
            p.donus?.let { d ->
                val m = android.graphics.Matrix().apply { setRotate(d.aci, d.cx, d.cy) }
                yol.asAndroidPath().transform(m)
            }
            val olcer = if (p.canli == Canlanma.IMZA) PathMeasure().apply { setPath(yol, false) } else null
            return HazirParca(p, yol, yol.getBounds(), olcer)
        }
    }
}
