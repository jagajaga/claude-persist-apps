package me.jagajaga.persist.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The looks the app can wear, as Settings offers them. */
enum class ThemeChoice(val id: String, val label: String, val desk: Scheme, val phone: Scheme, val oneUi: Scheme) {
    Light("light", "Light", Schemes.MacLight, Schemes.PhoneLight, Schemes.OneLight),
    VsDark("vs-dark", "Dark", Schemes.MacDark, Schemes.PhoneDark, Schemes.OneDark);

    /** A desktop window and each look of the phone have their own light and dark. */
    val scheme: Scheme get() = if (Form.desktop) desk else if (Form.oneUi) oneUi else phone

    companion object {
        /** A stored id back to its theme; nothing stored, or an id from a later version, is Light. */
        fun of(id: String?): ThemeChoice = entries.firstOrNull { it.id == id } ?: Light
    }
}

/** One hue in three steps: a card, a shape on that card, and what is written on either. In One UI the first two are the ends of an icon's gradient. */
@Immutable
data class Tone(val bg: Color, val deep: Color, val on: Color)

/** The hues of the phone's look. Each engine keeps one, everywhere it is shown. */
@Immutable
data class Tones(val claude: Tone, val codex: Tone, val gemini: Tone, val violet: Tone, val sand: Tone) {
    val all get() = listOf(claude, codex, gemini, violet)
}

/**
 * Every colour the app paints with, by role. Nothing outside this file names
 * a colour of its own (ThemeGuardTest fails the build if one does): a new
 * role goes here, with a value in each scheme.
 */
@Immutable
data class Scheme(
    val dark: Boolean,
    /** Behind everything: the editor. */
    val page: Color,
    /** Cards, bars, sheets: what sits on the page. */
    val surface: Color,
    val text: Color,
    /** Icons that name no colour of their own. */
    val icon: Color,
    val muted: Color,
    val faint: Color,
    val border: Color,
    /** The lightest divider, between rows of one card. */
    val hairline: Color,
    /** Links, selected icons, the blue of "this one". */
    val accent: Color,
    /** Selected or new, behind text. */
    val accentSoft: Color,
    /** A quoted paragraph, and the bar down its left. */
    val quoteBg: Color,
    val quoteBar: Color,
    /** The edge of something accentSoft. */
    val accentBorder: Color,
    /** The focus border: your own messages, the composer. */
    val focus: Color,
    /** A primary button, the send button, a pill that is on. */
    val button: Color,
    /** The sidebar and the status bar of a desktop window. */
    val sidebar: Color,
    /** Where you are, in the sidebar. */
    val sidebarSelected: Color,
    val sidebarSelectedText: Color,
    /** A field on the sidebar. */
    val field: Color,
    /** A row under the mouse. */
    val hover: Color,
    /** Text and icons on button, and on badge. */
    val onButton: Color,
    /** A count that waits on you, as a filled dot. */
    val badge: Color,
    val ok: Color,
    val okSoft: Color,
    val error: Color,
    val errorSoft: Color,
    val warn: Color,
    /** Text on a button filled with warn. */
    val onWarn: Color,
    /** A warning behind text: offline, a decision waiting on you. */
    val warnSoft: Color,
    /** Text on warnSoft. */
    val warnText: Color,
    val codeBg: Color,
    /** An empty meter, the track of a segmented switch. */
    val track: Color,
    /** A switch that is off: its thumb and edge. */
    val switchOff: Color,
    /** The grab handle on a sheet. */
    val handle: Color,
    /** Over the page behind a sheet. */
    val scrim: Color,
    /** A task's stage under way, still to come, and waiting. */
    val stageNow: Color,
    val stageTodo: Color,
    val waiting: Color,
    /** The open task's card. */
    val openBg: Color,
    /** An edit's removed and added lines. */
    val diffDelBg: Color,
    val diffDelText: Color,
    val diffAddBg: Color,
    val diffAddText: Color,
    /** Source files: the line numbers and the line a link pointed at. */
    val lineNumber: Color,
    val lineMark: Color,
    /** One colour per subagent, the same name always the same colour. */
    val agents: List<Color>,
    /** Bars, chips and round buttons: one step above [surface]. */
    val raised: Color,
    /** Text and icons on [accentSoft], and on [errorSoft]. */
    val onAccentSoft: Color,
    val onErrorSoft: Color,
    val tones: Tones,
    /** One UI's bar above the message box while a chat works, what is written on it, and its Stop. */
    val bar: Color = Color(0xFF16181D),
    val onBar: Color = Color(0xFFFFFFFF),
    val stop: Color = Color(0xFFD9363B),
    /** A tick, a bar or a dot that says done or failed, brighter than words in [ok] and [error] may be; null is the same as those. */
    val okMark: Color? = null,
    val errorMark: Color? = null,
)

/** What glass is made of: its own colour over what it bends, and how the light catches it. */
@Immutable
data class GlassInk(
    val body: Color,
    /** How much of its own colour it has; the edge has less. */
    val bodyAlpha: Float,
    /** How much livelier colours are behind it: 1 is as they are. */
    val saturation: Float,
    /** The bright line along its edge, and the soft light inside the far one. */
    val rim: Float,
    val glow: Float,
    /** The thin dark line that sets it off. */
    val line: Float,
    val shadow: Color,
) {
    companion object {
        val Light = GlassInk(Color(0xFFFFFFFF), 0.54f, 1.45f, 0.98f, 0.35f, 0.13f, Color(0x2B000000))
        val Dark = GlassInk(Color(0xFF333337), 0.50f, 1.45f, 0.62f, 0.10f, 0.25f, Color(0x6B000000))
    }
}

/** Pictures and video are shown on black whatever the theme, as every phone gallery does. */
object Media {
    val bg = Color(0xFF000000)
    val fg = Color(0xFFFFFFFF)
    /** Controls and the play button over a picture. */
    val scrim = Color(0x99000000)
    /** Behind a PDF page: paper. */
    val paper = Color(0xFFFFFFFF)
}

private val LightTones = Tones(
    claude = Tone(Color(0xFFF8DCCF), Color(0xFFECC6B4), Color(0xFF74300F)),
    codex = Tone(Color(0xFFCDEBDC), Color(0xFFAEDAC4), Color(0xFF0F5137)),
    gemini = Tone(Color(0xFFCFE0F7), Color(0xFFB4CDED), Color(0xFF123F78)),
    violet = Tone(Color(0xFFE4D6F6), Color(0xFFD2BEEC), Color(0xFF4C2385)),
    sand = Tone(Color(0xFFF7E3B9), Color(0xFFE9CD90), Color(0xFF5E4200)),
)

/** Samsung's own apps mark things with bright squares, the same in light and dark. */
private val OneTones = Tones(
    claude = Tone(Color(0xFFF79A5B), Color(0xFFE2653A), Color(0xFFFFFFFF)),
    codex = Tone(Color(0xFF35C58A), Color(0xFF0E9A68), Color(0xFFFFFFFF)),
    gemini = Tone(Color(0xFF5B9DFF), Color(0xFF5B62F0), Color(0xFFFFFFFF)),
    violet = Tone(Color(0xFFB184FF), Color(0xFF7B4DF0), Color(0xFFFFFFFF)),
    sand = Tone(Color(0xFFFFC24A), Color(0xFFF59A13), Color(0xFFFFFFFF)),
)

private val DarkTones = Tones(
    claude = Tone(Color(0xFF5E2E17), Color(0xFF784026), Color(0xFFFFD9C8)),
    codex = Tone(Color(0xFF174434), Color(0xFF255B47), Color(0xFFC4F0DA)),
    gemini = Tone(Color(0xFF1C3D66), Color(0xFF2B5283), Color(0xFFD2E4FF)),
    violet = Tone(Color(0xFF41296A), Color(0xFF563B85), Color(0xFFEADCFF)),
    sand = Tone(Color(0xFF4D3A0D), Color(0xFF665020), Color(0xFFFFE3A6)),
)

object Schemes {
    /**
     * The panel's look, carried over: the same light editor surface, the blue
     * focus border on your own messages and the composer, white tool cards
     * with a green status dot, and quiet grey turn footers.
     */
    val Light = Scheme(
        dark = false,
        page = Color(0xFFF8F8F8),
        surface = Color(0xFFFFFFFF),
        text = Color(0xFF1F1F1F),
        icon = Color(0xFF000000), // Compose's default content colour, which the light app always had
        muted = Color(0xFF6B6B6B),
        faint = Color(0xFF9A9A9A),
        border = Color(0xFFDADADA),
        hairline = Color(0xFFECECEC),
        accent = Color(0xFF1E6FD9),
        accentSoft = Color(0xFFE8F0FC),
        quoteBg = Color(0xFFE8F0FC),
        quoteBar = Color.Transparent,
        accentBorder = Color(0xFFB9D3F5),
        focus = Color(0xFF1E6FD9),
        button = Color(0xFF1E6FD9),
        sidebar = Color(0xFFEFEFF1),
        sidebarSelected = Color(0xFFD5E4F9),
        sidebarSelectedText = Color(0xFF123E7C),
        field = Color(0xFFFFFFFF),
        hover = Color(0xFFE3E3E6),
        onButton = Color(0xFFFFFFFF),
        badge = Color(0xFFC62828),
        ok = Color(0xFF2E7D32),
        okSoft = Color(0xFFE8F5E9),
        error = Color(0xFFC62828),
        errorSoft = Color(0xFFFDECEA),
        warn = Color(0xFFB26A00),
        onWarn = Color(0xFFFFFFFF),
        warnSoft = Color(0xFFFFF4E5),
        warnText = Color(0xFF6F4200),
        codeBg = Color(0xFFF2F2F2),
        track = Color(0xFFEDEDED),
        switchOff = Color(0xFFDADADA), // the outline Material has always drawn it in here
        handle = Color(0xFFCDD0D5),
        scrim = Color(0x52000000),
        stageNow = Color(0xFF9CC3F2),
        stageTodo = Color(0xFFE3E5E8),
        waiting = Color(0xFFAEB4BD),
        openBg = Color(0xFFFBFCFE),
        diffDelBg = Color(0xFFFDECEC),
        diffDelText = Color(0xFFB3261E),
        diffAddBg = Color(0xFFE8F5E9),
        diffAddText = Color(0xFF1B5E20),
        lineNumber = Color(0xFF9E9E9E),
        lineMark = Color(0x33FFD54F),
        agents = listOf(
            Color(0xFF2E7D32), Color(0xFF6A1B9A), Color(0xFFC2185B), Color(0xFF00838F),
            Color(0xFFEF6C00), Color(0xFF283593), Color(0xFF558B2F), Color(0xFF8D6E63),
        ),
        raised = Color(0xFFEDEDED),
        onAccentSoft = Color(0xFF123E7C),
        onErrorSoft = Color(0xFFC62828),
        tones = LightTones,
    )

    /**
     * VS Code's "Dark (Visual Studio)" (theme id "Visual Studio Dark",
     * theme-defaults/themes/dark_vs.json), with the workbench's dark defaults
     * for what that file leaves out, as VS Code 1.149 ships them. Each value
     * names its VS Code colour; a translucent one is flattened onto the
     * background it is drawn on (said where it is).
     */
    val VsDark = Scheme(
        dark = true,
        page = Color(0xFF1E1E1E), // editor.background
        surface = Color(0xFF252526), // sideBar.background, editorWidget.background, menu.background
        text = Color(0xFFD4D4D4), // editor.foreground
        icon = Color(0xFFC5C5C5), // icon.foreground
        muted = Color(0xFF989898), // descriptionForeground: foreground #CCCCCC at 70% on #1E1E1E
        faint = Color(0xFF757575), // disabledForeground #CCCCCC80 on #1E1E1E
        border = Color(0xFF454545), // menu.border, menu.separatorBackground
        hairline = Color(0xFF303031), // widget.border, editorGroupHeader.tabsBorder
        accent = Color(0xFF3794FF), // textLink.foreground
        accentSoft = Color(0xFF04395E), // list.activeSelectionBackground
        quoteBg = Color(0xFF222222), // textBlockQuote.background
        quoteBar = Color(0xFF114E77), // textBlockQuote.border #007ACC80 on #222222
        accentBorder = Color(0xFF007ACC), // inputValidation.infoBorder, activityBarBadge.background
        focus = Color(0xFF007FD4), // focusBorder
        button = Color(0xFF0E639C), // button.background
        sidebar = Color(0xFF252526), // sideBar.background
        sidebarSelected = Color(0xFF04395E), // list.activeSelectionBackground
        sidebarSelectedText = Color(0xFFFFFFFF), // list.activeSelectionForeground
        field = Color(0xFF3C3C3C), // input.background
        hover = Color(0xFF2A2D2E), // list.hoverBackground
        onButton = Color(0xFFFFFFFF), // button.foreground
        badge = Color(0xFFBE1100), // inputValidation.errorBorder: white on errorForeground would not read
        ok = Color(0xFF89D185), // charts.green
        okSoft = Color(0xFF373D29), // diffEditor.insertedLineBackground #9BB95533 on #1E1E1E
        error = Color(0xFFF48771), // errorForeground
        errorSoft = Color(0xFF5A1D1D), // inputValidation.errorBackground
        warn = Color(0xFFCCA700), // editorWarning.foreground
        onWarn = Color(0xFF1E1E1E), // editor.background: white on #CCA700 would not read
        warnSoft = Color(0xFF352A05), // inputValidation.warningBackground
        warnText = Color(0xFFCCCCCC), // foreground (inputValidation.warningForeground is unset)
        codeBg = Color(0xFF2D2D2D), // tab.inactiveBackground
        track = Color(0xFF3C3C3C), // input.background
        switchOff = Color(0xFF989898), // descriptionForeground: the border colour would vanish on the track
        handle = Color(0xFF5A5A5A), // editorRuler.foreground
        scrim = Color(0x99000000),
        stageNow = Color(0xFF007ACC), // statusBar.background, progress blue
        stageTodo = Color(0xFF3C3C3C), // input.background
        waiting = Color(0xFF858585), // editorLineNumber.foreground
        openBg = Color(0xFF2A2D2E), // list.hoverBackground
        diffDelBg = Color(0xFF4B1818), // diffEditor.removedLineBackground #FF000033 on #1E1E1E
        diffDelText = Color(0xFFF48771), // errorForeground
        diffAddBg = Color(0xFF373D29), // diffEditor.insertedLineBackground #9BB95533 on #1E1E1E
        diffAddText = Color(0xFF89D185), // charts.green
        lineNumber = Color(0xFF858585), // editorLineNumber.foreground
        lineMark = Color(0x26ADD6FF), // editor.selectionHighlightBackground
        // The theme's own token colours and the workbench chart colours, in the light list's hue order.
        agents = listOf(
            Color(0xFF89D185), Color(0xFFB180D7), Color(0xFFC586C0), Color(0xFF9CDCFE),
            Color(0xFFD18616), Color(0xFF569CD6), Color(0xFFB5CEA8), Color(0xFFD7BA7D),
        ),
        raised = Color(0xFF3C3C3C), // input.background
        onAccentSoft = Color(0xFFFFFFFF), // list.activeSelectionForeground
        onErrorSoft = Color(0xFFF48771), // errorForeground
        tones = DarkTones,
    )

    /**
     * The Mac window in Apple's own system colours, as macOS names them: a
     * white page, grey groups on it, and the system blue. Blue and red as
     * words, and under white ones, are a shade deeper, so that they read.
     */
    val MacLight = Light.copy(
        page = Color(0xFFFFFFFF), // windowBackgroundColor
        surface = Color(0xFFF5F5F7),
        raised = Color(0x12000000), // secondarySystemFill, over whatever it lies on
        track = Color(0xFFE8E8EB),
        text = Color(0xFF262626), // labelColor: black at 85%
        icon = Color(0xFF262626),
        muted = Color(0xFF6A6A6F), // secondaryLabelColor, a little darker to read on grey
        faint = Color(0xFF8E8E93),
        border = Color(0xFFDCDCE0),
        hairline = Color(0xFFE4E4E7), // separatorColor: black at 10%
        accent = Color(0xFF0064D8), // linkColor
        accentSoft = Color(0xFFE3EFFF),
        onAccentSoft = Color(0xFF00408A),
        accentBorder = Color(0xFFB5D5FF),
        quoteBg = Color(0xFFF5F5F7),
        quoteBar = Color(0xFFC7C7CC),
        focus = Color(0xFF0070E8),
        button = Color(0xFF0070E8), // controlAccentColor
        sidebar = Color(0xFFF1F2F6),
        sidebarSelected = Color(0xFF0064E1), // selectedContentBackgroundColor
        sidebarSelectedText = Color(0xFFFFFFFF),
        field = Color(0x14000000),
        hover = Color(0x0D000000),
        badge = Color(0xFFD9262D),
        ok = Color(0xFF1E7E36),
        okSoft = Color(0xFFE4F7E9),
        okMark = Color(0xFF34C759), // systemGreen
        error = Color(0xFFD70015),
        errorSoft = Color(0xFFFFE9E8),
        onErrorSoft = Color(0xFFB00012),
        errorMark = Color(0xFFFF383C), // systemRed
        warn = Color(0xFFB25000),
        warnSoft = Color(0xFFFFF1E0),
        warnText = Color(0xFF6B3A00),
        codeBg = Color(0xFFEFEFF2),
        switchOff = Color(0xFFD1D1D6),
        handle = Color(0xFFC7C7CC),
        stageNow = Color(0xFF8DBDF7),
        stageTodo = Color(0xFFE1E1E5),
        waiting = Color(0xFFAEAEB2), // systemGray2
        openBg = Color(0xFFF5F5F7),
        tones = OneTones,
    )

    /** The Mac window in the dark: the same roles in macOS's dark values. */
    val MacDark = VsDark.copy(
        page = Color(0xFF1E1E1E), // windowBackgroundColor
        surface = Color(0xFF29292B),
        raised = Color(0x1FFFFFFF),
        track = Color(0xFF3A3A3D),
        text = Color(0xFFDFDFE1), // labelColor: white at 85%
        icon = Color(0xFFDFDFE1),
        muted = Color(0xFFA1A1A7), // secondaryLabelColor: white at 55%
        faint = Color(0xFF7C7C82),
        border = Color(0xFF414145),
        hairline = Color(0xFF38383B), // separatorColor: white at 10%
        accent = Color(0xFF4DA3FF), // linkColor
        accentSoft = Color(0xFF12355C),
        onAccentSoft = Color(0xFFD5E8FF),
        accentBorder = Color(0xFF2B5E96),
        quoteBg = Color(0xFF29292B),
        quoteBar = Color(0xFF55555A),
        focus = Color(0xFF0A84FF),
        button = Color(0xFF0A6FE3), // controlAccentColor
        sidebar = Color(0xFF29292E),
        sidebarSelected = Color(0xFF0059D1), // selectedContentBackgroundColor
        field = Color(0x1FFFFFFF),
        hover = Color(0x12FFFFFF),
        badge = Color(0xFFD9302F),
        ok = Color(0xFF30D158), // systemGreen
        okSoft = Color(0xFF17381F),
        error = Color(0xFFFF6A64),
        errorSoft = Color(0xFF4A1A1B),
        onErrorSoft = Color(0xFFFFB3AF),
        errorMark = Color(0xFFFF4245), // systemRed
        warn = Color(0xFFFF9F0A),
        onWarn = Color(0xFF1E1E1E),
        warnSoft = Color(0xFF3D2A0E),
        warnText = Color(0xFFFFD9A0),
        codeBg = Color(0xFF323235),
        switchOff = Color(0xFF55555A),
        handle = Color(0xFF55555A),
        stageNow = Color(0xFF1F5C9E),
        stageTodo = Color(0xFF3F3F43),
        waiting = Color(0xFF7C7C82),
        openBg = Color(0xFF29292B),
        tones = OneTones,
    )

    /** The phone's light look: Material 3 Expressive, with the app's own blue. */
    val PhoneLight = Light.copy(
        page = Color(0xFFFAF8FF),
        surface = Color(0xFFF0EFF8),
        raised = Color(0xFFE7E6F0),
        track = Color(0xFFDEDDE8),
        text = Color(0xFF1A1B21),
        icon = Color(0xFF1A1B21),
        muted = Color(0xFF50515B),
        faint = Color(0xFF6C6D78),
        border = Color(0xFFC9C9D4),
        hairline = Color(0xFFDEDDE8),
        accent = Color(0xFF2F5FC4),
        accentSoft = Color(0xFFDAE2FF),
        onAccentSoft = Color(0xFF12347F),
        accentBorder = Color(0xFFB3C6FF),
        quoteBg = Color(0xFFF0EFF8),
        quoteBar = Color(0xFFB3C6FF),
        focus = Color(0xFF2F5FC4),
        button = Color(0xFF2F5FC4),
        field = Color(0xFFE7E6F0),
        hover = Color(0xFFE7E6F0),
        badge = Color(0xFFB3261E),
        ok = Color(0xFF1F7A4D),
        okSoft = Color(0xFFCDEBDC),
        error = Color(0xFFB3261E),
        errorSoft = Color(0xFFF9DEDC),
        onErrorSoft = Color(0xFF7A1712),
        warn = Color(0xFF8A5A00),
        warnSoft = LightTones.sand.bg,
        warnText = LightTones.sand.on,
        codeBg = Color(0xFFE7E6F0),
        switchOff = Color(0xFF777783),
        handle = Color(0xFFC9C9D4),
        stageNow = Color(0xFF9DB2E4),
        stageTodo = Color(0xFFDEDDE8),
        waiting = Color(0xFF8E8F9B),
        openBg = Color(0xFFF0EFF8),
    )

    /** The phone's dark look: the same blue and the same hues, turned for a dark page. */
    val PhoneDark = VsDark.copy(
        page = Color(0xFF101116),
        surface = Color(0xFF1B1C22),
        raised = Color(0xFF25262D),
        track = Color(0xFF32333B),
        text = Color(0xFFE5E4ED),
        icon = Color(0xFFE5E4ED),
        muted = Color(0xFFB4B4C0),
        faint = Color(0xFF9192A0),
        border = Color(0xFF44454F),
        hairline = Color(0xFF32333B),
        accent = Color(0xFFB3C6FF),
        accentSoft = Color(0xFF2C447F),
        onAccentSoft = Color(0xFFDCE3FF),
        accentBorder = Color(0xFF5873B8),
        quoteBg = Color(0xFF1B1C22),
        quoteBar = Color(0xFF5873B8),
        focus = Color(0xFFB3C6FF),
        button = Color(0xFFB3C6FF),
        onButton = Color(0xFF0B2C70),
        field = Color(0xFF25262D),
        hover = Color(0xFF25262D),
        badge = Color(0xFFFFB4AB),
        ok = Color(0xFF85D6A9),
        okSoft = Color(0xFF174434),
        error = Color(0xFFFFB4AB),
        errorSoft = Color(0xFF6E1F1A),
        onErrorSoft = Color(0xFFFFDAD6),
        warn = Color(0xFFF0C566),
        onWarn = Color(0xFF3A2A00),
        warnSoft = DarkTones.sand.bg,
        warnText = DarkTones.sand.on,
        codeBg = Color(0xFF25262D),
        switchOff = Color(0xFF9192A0),
        handle = Color(0xFF55565F),
        stageNow = Color(0xFF6D82B8),
        stageTodo = Color(0xFF32333B),
        waiting = Color(0xFF858694),
        openBg = Color(0xFF1B1C22),
        diffDelBg = Color(0xFF5A1F1B),
        diffDelText = Color(0xFFFFDAD6),
        diffAddBg = Color(0xFF174434),
        diffAddText = Color(0xFFC4F0DA),
    )

    /** Samsung's One UI, light: white cards on grey. */
    val OneLight = PhoneLight.copy(
        // Its page is darker than white: the orange needs a little more to read on it.
        agents = PhoneLight.agents.map { if (it == Color(0xFFEF6C00)) Color(0xFFDD5F00) else it },
        page = Color(0xFFF1F1F4),
        surface = Color(0xFFFFFFFF),
        raised = Color(0xFFE9E9ED),
        track = Color(0xFFE4E4EA),
        text = Color(0xFF0C0C0E),
        icon = Color(0xFF0C0C0E),
        muted = Color(0xFF62626A),
        faint = Color(0xFF6F6F78),
        border = Color(0xFFCDCDD4),
        hairline = Color(0xFFECECF0),
        accent = Color(0xFF1F5FD8),
        accentSoft = Color(0xFFE3ECFE),
        onAccentSoft = Color(0xFF1C4FB0),
        accentBorder = Color(0xFFB9CFFA),
        quoteBg = Color(0xFFFFFFFF),
        quoteBar = Color(0xFF8FB1F5),
        focus = Color(0xFF1F5FD8),
        button = Color(0xFF1F5FD8),
        field = Color(0xFFE9E9ED),
        hover = Color(0xFFE9E9ED),
        badge = Color(0xFFD9363B),
        ok = Color(0xFF0B7F3E),
        okSoft = Color(0xFFDDF5E6),
        error = Color(0xFFC92A30),
        errorSoft = Color(0xFFFDE7E7),
        onErrorSoft = Color(0xFF8E1A1F),
        warn = Color(0xFF8A5A00),
        warnSoft = Color(0xFFFFF1D6),
        warnText = Color(0xFF7A4B00),
        codeBg = Color(0xFFE2E2E8),
        handle = Color(0xFFCDCDD4),
        stageNow = Color(0xFF9DBBF5),
        stageTodo = Color(0xFFE4E4EA),
        openBg = Color(0xFFFFFFFF),
        tones = OneTones,
    )

    /** One UI's dark: cards on black, which an OLED screen leaves unlit. */
    val OneDark = PhoneDark.copy(
        page = Color(0xFF000000),
        surface = Color(0xFF18181B),
        raised = Color(0xFF2C2C31),
        track = Color(0xFF34343A),
        text = Color(0xFFF6F6F8),
        icon = Color(0xFFF6F6F8),
        muted = Color(0xFFA9A9B2),
        faint = Color(0xFF92929C),
        border = Color(0xFF47474E),
        hairline = Color(0xFF2A2A2F),
        accent = Color(0xFF7FACFF),
        accentSoft = Color(0xFF1B2C50),
        onAccentSoft = Color(0xFFB9D1FF),
        accentBorder = Color(0xFF33518F),
        quoteBg = Color(0xFF18181B),
        quoteBar = Color(0xFF33518F),
        focus = Color(0xFF7FACFF),
        button = Color(0xFF2F6BE0),
        onButton = Color(0xFFFFFFFF),
        field = Color(0xFF2C2C31),
        hover = Color(0xFF2C2C31),
        badge = Color(0xFFD9363B),
        ok = Color(0xFF3CCB7F),
        okSoft = Color(0xFF12331F),
        error = Color(0xFFFF7B7B),
        errorSoft = Color(0xFF3C1D1F),
        onErrorSoft = Color(0xFFFFC9C9),
        warnSoft = Color(0xFF33270F),
        warnText = Color(0xFFFFD98A),
        codeBg = Color(0xFF2A2A30),
        handle = Color(0xFF55555E),
        stageNow = Color(0xFF3A5792),
        stageTodo = Color(0xFF34343A),
        openBg = Color(0xFF18181B),
        tones = OneTones,
        bar = Color(0xFF2A2A30),
    )

    /** The scheme a highlighted file's own background belongs with: an older server colours in Light+ whatever was asked. */
    fun forBackground(bg: Color): Scheme = if (bg.luminance() < 0.3f) VsDark else Light
}

/**
 * The colours in use. Every role reads the current theme from Compose state,
 * so choosing another theme repaints every screen without a restart.
 */
object Palette {
    var theme: ThemeChoice by mutableStateOf(ThemeChoice.Light)
    val scheme: Scheme get() = theme.scheme

    val dark get() = scheme.dark
    val glass get() = if (dark) GlassInk.Dark else GlassInk.Light
    val page get() = scheme.page
    val surface get() = scheme.surface
    val text get() = scheme.text
    val icon get() = scheme.icon
    val quoteBg get() = scheme.quoteBg
    val quoteBar get() = scheme.quoteBar
    val muted get() = scheme.muted
    val faint get() = scheme.faint
    val border get() = scheme.border
    val hairline get() = scheme.hairline
    val accent get() = scheme.accent
    val accentSoft get() = scheme.accentSoft
    val accentBorder get() = scheme.accentBorder
    val focus get() = scheme.focus
    val button get() = scheme.button
    val sidebar get() = scheme.sidebar
    val hover get() = scheme.hover
    val sidebarSelected get() = scheme.sidebarSelected
    val sidebarSelectedText get() = scheme.sidebarSelectedText
    val field get() = scheme.field
    val onButton get() = scheme.onButton
    val badge get() = scheme.badge
    val onWarn get() = scheme.onWarn
    val ok get() = scheme.ok
    val okSoft get() = scheme.okSoft
    val error get() = scheme.error
    val errorSoft get() = scheme.errorSoft
    val warn get() = scheme.warn
    val warnSoft get() = scheme.warnSoft
    val warnText get() = scheme.warnText
    val codeBg get() = scheme.codeBg
    val track get() = scheme.track
    val switchOff get() = scheme.switchOff
    val handle get() = scheme.handle
    /** A desktop dims what is behind a window only enough to set it apart. */
    val scrim get() = if (Form.desktop) scheme.scrim.copy(alpha = if (dark) 0.4f else 0.2f) else scheme.scrim
    val stageNow get() = scheme.stageNow
    val stageTodo get() = scheme.stageTodo
    val waiting get() = scheme.waiting
    val openBg get() = scheme.openBg
    val diffDelBg get() = scheme.diffDelBg
    val diffDelText get() = scheme.diffDelText
    val diffAddBg get() = scheme.diffAddBg
    val diffAddText get() = scheme.diffAddText
    val agents get() = scheme.agents
    val raised get() = scheme.raised
    val onAccentSoft get() = scheme.onAccentSoft
    val onErrorSoft get() = scheme.onErrorSoft
    val tones get() = scheme.tones
    val bar get() = scheme.bar
    val onBar get() = scheme.onBar
    val stop get() = scheme.stop
    /** What floats over the window: a menu, a sheet, a dialog. */
    val menu get() = if (Form.desktop && !dark) scheme.page else scheme.surface
    /** The chosen one of a few, in its grey track. */
    val thumb get() = if (dark) scheme.switchOff else scheme.page
    val okMark get() = scheme.okMark ?: scheme.ok
    val errorMark get() = scheme.errorMark ?: scheme.error

    /** The name Shiki knows the matching editor theme by, for source files. */
    val codeTheme: String get() = if (dark) "dark-vs" else "light-plus"
}

val Mono = FontFamily.Monospace

/** Text styles; read each time, so their colours follow the theme. */
object Type {
    val body get() = sized(15, 21, desk = 14, deskLine = 21, Palette.text)
    val small get() = sized(13, 18, desk = 13, deskLine = 18, Palette.muted)
    val tiny get() = sized(12, 16, desk = 11, deskLine = 15, Palette.faint)
    val code get() = sized(13, 19, desk = 12, deskLine = 18, Palette.text).copy(fontFamily = Mono)
    val title get() = sized(16, 22, desk = 14, deskLine = 20, Palette.text)

    /** A phone is read at arm's length; a desktop's text is a little smaller and closer set. */
    private fun sized(size: Int, line: Int, desk: Int, deskLine: Int, color: Color) =
        if (Form.desktop) TextStyle(fontSize = desk.sp, lineHeight = deskLine.sp, color = color)
        else TextStyle(fontSize = size.sp, lineHeight = line.sp, color = color, fontFamily = Form.font)
}

/** Material's colours for a scheme: switches, dialogs, sheets, menus and fields take theirs from here. */
fun materialColors(s: Scheme): ColorScheme = if (!s.dark) {
    lightColorScheme(
        primary = s.accent,
        onPrimary = s.onButton,
        background = s.page,
        surface = s.surface,
        onSurface = s.text,
        onBackground = s.text,
        error = s.error,
        outline = s.border,
    ).let {
        // Menus, dialogs and sheets in the app's own colours, not Material's lilac.
        it.copy(
            onSurfaceVariant = s.muted,
            surfaceVariant = s.track,
            surfaceTint = s.surface,
            surfaceContainerLow = s.surface,
            surfaceContainer = s.surface,
            surfaceContainerHigh = s.surface,
            surfaceContainerHighest = s.track,
            outlineVariant = s.hairline,
        )
    }
} else {
    darkColorScheme(
        primary = s.accent,
        onPrimary = s.onButton,
        primaryContainer = s.button,
        onPrimaryContainer = s.onButton,
        secondary = s.accent,
        onSecondary = s.onButton,
        // The navigation bar's pill: the selected list row.
        secondaryContainer = s.accentSoft,
        onSecondaryContainer = s.onAccentSoft,
        tertiary = s.accent,
        onTertiary = s.onButton,
        background = s.page,
        onBackground = s.text,
        surface = s.surface,
        onSurface = s.text,
        surfaceVariant = s.track,
        onSurfaceVariant = s.muted,
        // Dialogs, sheets and menus.
        surfaceTint = s.surface,
        surfaceBright = s.surface,
        surfaceDim = s.page,
        surfaceContainerLowest = s.page,
        surfaceContainerLow = s.surface,
        surfaceContainer = s.surface,
        surfaceContainerHigh = s.surface,
        surfaceContainerHighest = s.track,
        inverseSurface = s.text,
        inverseOnSurface = s.page,
        inversePrimary = s.button,
        error = s.error,
        onError = s.page,
        errorContainer = s.errorSoft,
        onErrorContainer = s.text,
        outline = s.border,
        outlineVariant = s.hairline,
        scrim = s.scrim,
    )
}

/** Dialogs, menus and fields on a desktop, with macOS's corners: a menu's 12, a window's 20. */
private val DeskShapes = androidx.compose.material3.Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
)
private val DeskTypography = androidx.compose.material3.Typography().run {
    copy(
        headlineSmall = headlineSmall.copy(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = bodyLarge.copy(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.sp),
        bodyMedium = bodyMedium.copy(fontSize = 13.sp, lineHeight = 19.sp, letterSpacing = 0.sp),
        bodySmall = bodySmall.copy(fontSize = 11.sp, lineHeight = 15.sp, letterSpacing = 0.sp),
        labelLarge = labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.sp),
    )
}

/** Dialogs, menus and sheets on a phone: as round as its cards. */
private val PhoneShapes = androidx.compose.material3.Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(22.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
)

/** Material's own text in the phone's font, the title of a dialog in a size that suits the rest. */
private fun phoneTypography(font: FontFamily) = androidx.compose.material3.Typography().run {
    copy(
        headlineSmall = headlineSmall.copy(fontFamily = font, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold),
        titleLarge = titleLarge.copy(fontFamily = font),
        titleMedium = titleMedium.copy(fontFamily = font),
        titleSmall = titleSmall.copy(fontFamily = font),
        bodyLarge = bodyLarge.copy(fontFamily = font, letterSpacing = 0.sp),
        bodyMedium = bodyMedium.copy(fontFamily = font, letterSpacing = 0.sp),
        bodySmall = bodySmall.copy(fontFamily = font, letterSpacing = 0.sp),
        labelLarge = labelLarge.copy(fontFamily = font, letterSpacing = 0.sp, fontWeight = FontWeight.SemiBold),
        labelMedium = labelMedium.copy(fontFamily = font),
        labelSmall = labelSmall.copy(fontFamily = font),
    )
}

@Composable
fun PersistTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = materialColors(Palette.scheme),
        shapes = if (Form.desktop) DeskShapes else PhoneShapes,
        typography = if (Form.desktop) DeskTypography else androidx.compose.runtime.remember(Form.font) { phoneTypography(Form.font) },
    ) {
        // Icons outside any Material surface take this, not Compose's black.
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides Palette.icon,
            // A finger needs 48 dp to hit; a mouse does not.
            androidx.compose.material3.LocalMinimumInteractiveComponentSize provides if (Form.desktop) 0.dp else 48.dp,
            content = content,
        )
    }
}
