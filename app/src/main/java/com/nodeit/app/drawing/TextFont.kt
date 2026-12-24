package com.nodeit.app.drawing

import androidx.annotation.FontRes
import com.nodeit.app.R

enum class TextFont(val label: String, @FontRes val resource: Int) {
    HANDWRITTEN("Handwritten", R.font.covered_by_your_grace),
    NEAT("Neat", R.font.patrick_hand),
    ROUNDED("Rounded", R.font.baloo2),
    MARKER("Marker", R.font.permanent_marker),
    SCRIPT("Script", R.font.pacifico),
}
