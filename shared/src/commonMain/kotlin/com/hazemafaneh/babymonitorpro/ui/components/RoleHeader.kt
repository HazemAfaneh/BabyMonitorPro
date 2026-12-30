package com.hazemafaneh.babymonitorpro.ui.components

import androidx.compose.ui.unit.em
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hazemafaneh.babymonitorpro.core.Role
import com.hazemafaneh.babymonitorpro.ui.icons.BmpIcons
import com.hazemafaneh.babymonitorpro.ui.nav.Shared
import com.hazemafaneh.babymonitorpro.ui.nav.SharedSurface
import com.hazemafaneh.babymonitorpro.ui.nav.onShared
import com.hazemafaneh.babymonitorpro.ui.nav.shared
import com.hazemafaneh.babymonitorpro.ui.theme.BmpTheme
import com.hazemafaneh.babymonitorpro.ui.theme.Space
import com.hazemafaneh.babymonitorpro.ui.theme.Tint

/** What a role looks like, on the card that offers it and on the screen that is it. */
val Role.icon: ImageVector get() = if (this == Role.CAMERA) BmpIcons.Camera else BmpIcons.Moon

val Role.title: String
    get() = if (this == Role.CAMERA) "Use this device\nas Camera" else "Watch a camera"

val Role.tint: Tint
    @Composable get() = if (this == Role.CAMERA) BmpTheme.tints.sky else BmpTheme.tints.grape

/** The mark and the title, drawn the same in both places because they travel between them. */
@Composable
fun RoleMark(role: Role) {
    IconPlate(
        icon = role.icon,
        // White, so the glyph reads as sitting on the card rather than being printed into it.
        fill = MaterialTheme.colorScheme.surface,
        contentColor = role.tint.glyph,
        size = PlateSize.medium,
        modifier = Modifier.shared(Shared.RoleMark(role)),
    )
}

@Composable
fun RoleTitle(
    role: Role,
    modifier: Modifier = Modifier,
    /** Beside buttons, where a small phone with large text leaves it very little room. */
    shrinks: Boolean = false,
) {
    Text(
        text = role.title,
        style = MaterialTheme.typography.titleLarge.copy(fontSize = TITLE, lineHeight = 1.2.em),
        autoSize = if (shrinks) TextAutoSize.StepBased(TITLE_SMALLEST, TITLE, 1.sp) else null,
        maxLines = if (shrinks) 3 else Int.MAX_VALUE,
        fontWeight = FontWeight.Bold,
        color = role.tint.content,
        modifier = modifier.shared(Shared.RoleTitle(role)),
    )
}

/** The role's card, folded up into the top of its screen. */
@Composable
fun RoleHeader(
    role: Role,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit,
) {
    val tint = role.tint
    SharedSurface(
        key = Shared.RoleCard(role),
        color = tint.fill,
        border = tint.border,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = HEADER_HEIGHT)
                .padding(start = Space.md, end = Space.sm, top = Space.xs, bottom = Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoleMark(role)
            Spacer(Modifier.width(Space.sm))
            // Weighted outside the title, which has to be only as wide as its words: that is
            // the size it travels at.
            Row(Modifier.weight(1f)) { RoleTitle(role, shrinks = true) }
            Row(Modifier.onShared(), verticalAlignment = Alignment.CenterVertically, content = actions)
        }
    }
}

private val TITLE = 20.sp
private val TITLE_SMALLEST = 13.sp
private val HEADER_HEIGHT = 72.dp
