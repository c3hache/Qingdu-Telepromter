package cn.qingdu.prompt

import android.graphics.Path
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.dp
import androidx.core.graphics.PathParser
import kotlin.math.*

val Ink = Color(0xFF182F2B)
val Sub = Color(0xFF61736F)
val Teal = Color(0xFF006B58)
val Mint = Color(0xFFB6F1DA)
val Paper = Color(0xFFF5F8F6)
val Night = Color(0xFF0C1313)
val Panel = Color(0xFF192321)
val Light = Color(0xFFF2F7F4)
val Muted = Color(0xFFACC0BA)
data class ReadingPalette(val name:Int, val background:Color, val text:Color, val focus:Color)
// The list index is persisted, so new palettes are appended.
val palettesForReading=listOf(
    ReadingPalette(R.string.pine,Night,Color(0xFFEFF6F4),Color(0xFF8FF1CB)),
    ReadingPalette(R.string.gold,Color.Black,Color.White,Color(0xFFFFDC6A)),
    ReadingPalette(R.string.brown,Color(0xFF251B18),Color(0xFFFFECC4),Color(0xFFFFBC85)),
    ReadingPalette(R.string.ivory,Color(0xFFFFF8E8),Color(0xFF25332C),Teal),
    ReadingPalette(R.string.white_on_black,Color.Black,Color.White,Color.White),
    ReadingPalette(R.string.black_on_white,Color.White,Color.Black,Color.Black)
)
val Prefs.palette get() = palettesForReading.getOrElse(theme) { palettesForReading.first() }
val Scheme = lightColorScheme(primary=Teal, onPrimary=Color.White, secondaryContainer=Color(0xFFD8F1E8),
    surface=Paper, background=Paper, onSurface=Ink, onBackground=Ink, surfaceContainerLow=Color.White,
    onSurfaceVariant=Sub, outlineVariant=Color(0xFFDDE7E2))
val corners = RoundedCornerShape(24.dp)

enum class Mark(val path: String) {
    Globe("M2 12A10 10 0 1 1 22 12A10 10 0 1 1 2 12 M2 12H22 M12 2C6 7 6 17 12 22C18 17 18 7 12 2"),
    Picture("M5 3H19Q21 3 21 5V19Q21 21 19 21H5Q3 21 3 19V5Q3 3 5 3Z M3 17L9 11L13 15L16 12L21 17 M15 8A1.5 1.5 0 1 1 18 8A1.5 1.5 0 1 1 15 8"),
    Import("M12 3V15 M7 10L12 15L17 10 M4 14V18Q4 21 7 21H17Q20 21 20 18V14"),
    Sort("M3 5H14 M3 11H11 M3 17H8 M17 5V20 M13 16L17 20L21 16"),
    History("M3 10A9 9 0 1 1 5 18 M3 4V10H9 M12 7V12L15 14"),
    Range("M3 8V5Q3 3 5 3H8 M16 3H19Q21 3 21 5V8 M21 16V19Q21 21 19 21H16 M8 21H5Q3 21 3 19V16 M7 9H17 M7 13H17 M7 17H13"),
    Mirror("M12 2V22 M8 5L2 17H8Z M16 5L22 17H16Z"),
    Float("M20 9V5Q20 3 18 3H4Q2 3 2 5V16Q2 18 4 18H7 M11 12H22V21H11Z"),
    Full("M3 9V3H9 M15 3H21V9 M21 15V21H15 M9 21H3V15"),
    ExitFull("M3 9H9V3 M15 3V9H21 M21 15H15V21 M9 21V15H3"),
    Type("M2 19L8 4L14 19 M4 14H12 M21 19V10 M21 14.5A3.5 4.5 0 1 0 14 14.5 A3.5 4.5 0 1 0 21 14.5"),
    Tune("M3 7H7 M13 7H21 M3 17H12 M18 17H21 M7 7A3 3 0 1 0 13 7A3 3 0 1 0 7 7 M12 17A3 3 0 1 0 18 17A3 3 0 1 0 12 17"),
    Pause("M8 5V19 M16 5V19"),
    Restart("M5 5V19 M19 5L9 12L19 19Z"),
    Clock("M12 2A10 10 0 1 1 11.99 2 M12 6V12L16 14"),
    Copy("M9 8H21V21H9Z M15 4V3H3V16H5"),
    Star("M12 2L15.1 8.5L22 9.5L17 14.5L18.2 21.5L12 18.2L5.8 21.5L7 14.5L2 9.5L8.9 8.5Z")
}

@Composable
fun Symbol(mark: Mark, tint: Color = LocalContentColor.current, side: Int = 23) {
    val path = remember(mark) { PathParser.createPathFromPathData(mark.path)!!.asComposePath() }
    Canvas(Modifier.size(side.dp)) {
        drawIntoCanvas {
            it.save()
            it.scale(size.width / 24f, size.height / 24f)
            it.drawPath(path, androidx.compose.ui.graphics.Paint().apply {
                color = tint
                style = PaintingStyle.Stroke
                strokeWidth = if(mark == Mark.Pause) 4f else 1.85f
                strokeCap = StrokeCap.Round
                strokeJoin = StrokeJoin.Round
            })
            it.restore()
        }
    }
}

private val palettes = listOf(
    listOf("D5F2E8","FDF4D9","A8DCD1","70BFB3","439E92","1F7D72","105950"),
    listOf("DFE7FF","FFF4DE","BDC7F2","A5ACE2","7E89CF","626DB0","394778"),
    listOf("FFE5D1","FFF7DE","F9CEAC","FAB584","DC8D6D","BD6855","8C4843"),
    listOf("D9EFFE","FFF9E6","B7DFF6","86BEDF","62A3C5","367BA4","27516B")
).map { row -> row.map { android.graphics.Color.parseColor("#$it") } }

// Layered mountains and a winding river, drawn at the actual display resolution.
@Composable
fun Scenery(art: Int, modifier: Modifier, cover: Boolean = false) {
    val colors = palettes[art % palettes.size]
    Canvas(modifier) {
        val c = drawContext.canvas.nativeCanvas
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.save()
        c.scale(size.width / 360f, size.height / 190f)
        if (!cover) { c.scale(1.95f,1f); c.translate(-164f,0f) }
        fun path(i: Int, d: String) {
            p.color = colors[i]
            c.drawPath(PathParser.createPathFromPathData(d)!!, p)
        }
        c.drawColor(colors[0])
        p.color = colors[1]
        val sunX = if (cover) 294f else 255f + art%3*15
        val sunY = if (cover) 54f else 57f
        c.save()
        c.scale(1f,(if(cover) 1f else 1.95f)*size.width/360*190/size.height,sunX,sunY)
        c.drawCircle(sunX,sunY,if(cover) 27f else 31f,p)
        c.restore()
        path(2,"M105 157Q175 118 201 107L225 88L237 91L260 75L281 87L300 68L340 87L360 80V190H105Z")
        path(3,"M120 159L188 125Q204 115 223 116L256 98Q267 93 284 96L308 82L327 77L360 50V190H120Z")
        path(4,"M121 167Q164 145 197 132Q228 121 248 126L285 108Q308 98 324 100L360 81V190H121Z")
        path(2,"M142 155L230 134H360V190H142Z")
        path(5,"M212 135Q268 132 301 121Q343 104 360 109V142Q321 149 212 135Z")
        path(3,"M117 146Q183 135 241 145Q291 156 238 160L154 170L129 190H117Z")
        path(5,"M218 190Q219 173 293 162L360 143V190Z")
        path(6,"M271 190Q300 169 360 157V190Z")
        p.color=colors[6]
        fun fir(x: Float,y: Float,h: Float) {
            val pine=Path()
            pine.moveTo(x,y-h)
            for(k in 1..5) {
                val w=h*(0.045f+k*.024f)
                val bottom=y-h*(.88f-.171f*k)
                pine.lineTo(x-w,bottom); pine.lineTo(x-w*.4f,bottom-.04f*h)
            }
            pine.lineTo(x,y)
            for(k in 5 downTo 1) {
                val w=h*(0.045f+k*.024f)
                val bottom=y-h*(.88f-.171f*k)
                pine.lineTo(x+w*.4f,bottom-.04f*h); pine.lineTo(x+w,bottom)
            }
            pine.close(); c.drawPath(pine,p)
        }
        for(i in 0..16) fir(278f+i*5,189f-i*1.7f,9f+abs(sin(i*54f))*i*1.7f)
        fir(344f,169f,64f); fir(329f,171f,48f); fir(356f,166f,49f)
        path(6, "M227 53Q232 52 235 56Q238 50 245 50Q239 52 235 59Q232 55 227 53Z M248 38Q252 38 254 40Q256 36 261 36Q257 38 254 43Z")
        if (cover) {
            p.shader = android.graphics.LinearGradient(80f,0f,241f,0f,colors[0],colors[0] and 0xffffff,android.graphics.Shader.TileMode.CLAMP)
            c.drawRect(0f,0f,360f,190f,p)
        }
        c.restore()
    }
}
