package com.music.spotui.ui.immersive.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.myspoti.engine.R
import com.music.spotui.data.preferences.Look
import com.music.spotui.data.preferences.LookPref
import com.music.spotui.data.preferences.ThemePart
import com.music.spotui.data.preferences.ThemeParts
import com.music.spotui.data.preferences.ThemeSection
import com.music.spotui.ui.immersive.Immersive

/**
 * Settings > Display > Customize theme: for each part of the app, the look it is drawn in. The
 * change shows at once, on this page too. Every look opens this same page.
 */
@Composable
internal fun ThemePartsPage(back: () -> Unit) {
    val ctx = LocalContext.current
    ImmersivePage(title = stringResource(R.string.theme_parts_title), subtitle = stringResource(R.string.theme_parts_intro, LookPref.look.label), onBack = back) {
        for (section in ThemeSection.entries) {
            val parts = ThemePart.entries.filter { it.section == section }
            immersiveGroup(
                section.name, headerRes = section.title,
                footerRes = if (section == ThemeSection.STYLE) R.string.theme_section_style_note else null,
            ) {
                for (part in parts) row { PartRow(part) { ThemeParts.set(ctx, part, it) } }
            }
        }
        immersiveGroup("reset") {
            row {
                ImmersiveGroupRow(
                    stringResource(R.string.theme_parts_reset),
                    detail = stringResource(R.string.theme_parts_reset_detail),
                    enabled = ThemeParts.anyChosen,
                    onClick = { ThemeParts.reset(ctx) },
                )
            }
        }
    }
}

/** One part: what it is, then its choices; the first follows the app's look. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PartRow(part: ThemePart, onChoose: (Look?) -> Unit) {
    val chosen = ThemeParts.chosen(part)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(stringResource(part.title), style = Immersive.BodyStrong)
        Text(stringResource(part.detail), style = Immersive.Caption, modifier = Modifier.padding(top = 2.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 4.dp).selectableGroup(),
        ) {
            StyleChip(stringResource(R.string.theme_part_follow), selected = chosen == null) { onChoose(null) }
            for (style in part.styles) {
                // Retired looks are not offered here either.
                val offered = style.filter { it in Look.selectable }
                if (offered.isEmpty()) continue
                StyleChip(styleName(offered), selected = chosen != null && chosen in style) { onChoose(offered.first()) }
            }
        }
    }
}

/** The looks of a choice by name; two are enough to know it by. */
@Composable
private fun styleName(style: List<Look>): String {
    val old = stringResource(R.string.theme_style_squared)
    return style.take(2).joinToString(" / ") { if (it == Look.SQUARED) old else it.label }
}

@Composable
private fun StyleChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val accent = Immersive.Accent
    val fill = if (selected) accent else Immersive.Text.copy(alpha = 0.08f)
    val ink = if (!selected) Immersive.Text else if (accent.luminance() > 0.45f) Color.Black else Color.White
    // The touch target is 48 dp tall; the chip drawn in it is smaller.
    Box(
        Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick).heightIn(min = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = Immersive.Subhead,
            color = ink,
            modifier = Modifier
                .clip(Immersive.Button)
                .background(fill)
                .border(1.dp, if (selected) Color.Transparent else Immersive.Separator, Immersive.Button)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}
