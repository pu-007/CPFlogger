package com.cpflogger.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

enum class MealGlyph(data: String) {
    Pulse("M2 12H7L10 4L14 20L17 12H22"),
    Leaf("M5 19C0 6 13 6 21 3C20 15 16 22 5 19Z M3 22L15 10 M9 16V11 M11 14H16"),
    Crystal("M3 9L8 3H16L21 9L12 21Z M3 9H21 M12 3L8 9L12 21L16 9Z"),
    File("M5 5Q5 3 7 3H14L20 9V19Q20 21 18 21H7Q5 21 5 19Z M14 3V9H20 M9 13H16 M9 17H14"),
    Add("M5 12H19 M12 5V19"),
    Link("M9 15L15 9 M8 10L5 13C0 18 6 24 11 19L14 16 M10 8L13 5C18 0 24 6 19 11L16 14"),
    Edit("M4 16L16 4Q18 2 20 4Q22 6 20 8L8 20L3 21Z M14 6L18 10"),
    Copy("M8 11Q8 8 11 8H18Q21 8 21 11V18Q21 21 18 21H11Q8 21 8 18Z M4 16Q3 16 3 13V6Q3 3 6 3H13Q16 3 16 5"),
    Paste("M8 5H6Q4 5 4 8V18Q4 21 7 21H17Q20 21 20 18V8Q20 5 16 5 M8 5Q8 3 10 3H14Q16 3 16 5Q16 7 14 7H10Q8 7 8 5 M9 12H15 M9 16H13"),
    Delete("M3 6H21 M9 6V5Q9 3 11 3H13Q15 3 15 5V6 M6 7L7 18Q7 21 10 21H14Q17 21 17 18L18 7 M10 11V16 M14 11V16"),
    Magic("M10 4Q11 12 19 13Q11 14 10 22Q9 14 2 13Q9 12 10 4Z M18 2V8 M15 5H21"),
    Bowl("M2 11H22Q21 20 12 20Q3 20 2 11Z M8 21H16 M6 8Q5 6 7 4 M12 8Q11 6 13 3 M18 8Q17 6 19 4 M10 14V15 M14 14V15"),
    Camera("M4 7H7L9 4H15L17 7H20Q22 7 22 10V17Q22 20 19 20H5Q2 20 2 17V10Q2 7 4 7Z M8 13a4 4 0 1 0 8 0a4 4 0 1 0 -8 0 M18 10H19"),
    Image("M7 3H17Q21 3 21 7V17Q21 21 17 21H7Q3 21 3 17V7Q3 3 7 3Z M4 17L9 12L13 16L16 13L21 18 M14 8a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0"),
    Tag("M3 5Q3 3 5 3H12L21 12Q22 13 20 15L15 20Q13 22 11 20L3 12Z M8 8H8.5"),
    Scale("M4 8H20 M4 16H20 M8 6V10 M16 14V18"),
    Switch("M3 8H20L16 4 M21 16H4L8 20"),
    Goal("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0 M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0 M12 12L21 3"),
    Chart("M4 20V13 M12 20V4 M20 20V9"),
    History("M3 10A9 9 0 1 1 4 16 M3 5V10H8 M12 7V12L16 14");

    val path = PathParser().parsePathString(data).toPath()
}

@Composable
fun Glyph(symbol: MealGlyph, tint: Color = LocalContentColor.current) {
    Canvas(Modifier.size(21.dp)) {
        scale(size.width / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(symbol.path,tint,style = Stroke(2f,cap = StrokeCap.Round,join = StrokeJoin.Round))
        }
    }
}

@Composable
fun ActionLabel(symbol: MealGlyph, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Glyph(symbol)
        Text(label,maxLines = 1)
    }
}

data class MealAction(val symbol: MealGlyph, val label: String, val short: String = label, val run: () -> Unit)

@Composable
fun MealActions(actions: List<MealAction>) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(16.dp),color = scheme.surfaceContainerLow) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val space = maxWidth / actions.size / LocalDensity.current.fontScale
            Row {
                actions.forEach { action ->
                    val color = when (action.symbol) {
                        MealGlyph.Delete -> scheme.error
                        MealGlyph.Magic -> scheme.tertiary
                        else -> scheme.primary
                    }
                    Column(Modifier.weight(1f).heightIn(min = 52.dp)
                        .clickable(role = Role.Button,onClick = action.run)
                        .semantics { contentDescription = action.label }.padding(vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,verticalArrangement = Arrangement.spacedBy(3.dp,Alignment.CenterVertically)) {
                        Glyph(action.symbol,color)
                        val caption = if (space >= (action.label.length * 13 + 4).dp) action.label else action.short
                        if (space >= 28.dp) Text(caption,color = color,style = MaterialTheme.typography.labelMedium,maxLines = 1)
                    }
                }
            }
        }
    }
}
