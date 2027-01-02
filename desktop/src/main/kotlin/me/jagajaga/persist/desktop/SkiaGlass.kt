package me.jagajaga.persist.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toIntSize
import me.jagajaga.persist.ui.Backdrop
import me.jagajaga.persist.ui.GlassInk
import org.jetbrains.skia.ClipMode
import org.jetbrains.skia.FilterBlurMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.MaskFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

/**
 * Liquid glass over the app's own content. Apple's glass views only see what other Mac views drew, and the whole app
 * is one of those, so this bends the app's own drawing: blurred in the middle, squeezed and split into colours at the
 * edge, lit from the upper left.
 */
val SkiaGlass: @Composable (base: Color) -> Backdrop = { base -> remember { SkiaBackdrop() }.also { it.base = base } }

private class SkiaBackdrop : Backdrop {
    var base by mutableStateOf(Color.Transparent)
    var layer by mutableStateOf<GraphicsLayer?>(null)
    var at by mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy())

    override fun source(on: Modifier) = on.then(SourceElement(this))
    override fun glass(on: Modifier, radius: Dp, ink: GlassInk, tint: Color) = on.then(GlassElement(this, radius, ink, tint))
}

private data class SourceElement(val backdrop: SkiaBackdrop) : ModifierNodeElement<SourceNode>() {
    override fun create() = SourceNode(backdrop)
    override fun update(node: SourceNode) = node.move(backdrop)
}

private class SourceNode(private var backdrop: SkiaBackdrop) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
    override fun onAttach() { backdrop.layer = requireGraphicsContext().createGraphicsLayer() }

    override fun onDetach() {
        backdrop.layer?.let(requireGraphicsContext()::releaseGraphicsLayer)
        backdrop.layer = null
        backdrop.at = null
    }

    fun move(to: SkiaBackdrop) {
        if (to === backdrop) return
        onDetach()
        backdrop = to
        onAttach()
        invalidateDraw()
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) { backdrop.at = coordinates }

    override fun ContentDrawScope.draw() {
        val layer = backdrop.layer ?: return drawContent()
        layer.record(size = size.toIntSize()) { this@draw.drawContent() }
        drawLayer(layer)
    }
}

private data class GlassElement(val backdrop: SkiaBackdrop, val radius: Dp, val ink: GlassInk, val tint: Color) : ModifierNodeElement<GlassNode>() {
    override fun create() = GlassNode(backdrop, radius, ink, tint)
    override fun update(node: GlassNode) = node.set(backdrop, radius, ink, tint)
}

private class GlassNode(private var backdrop: SkiaBackdrop, private var radius: Dp, private var ink: GlassInk, private var tint: Color) :
    Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
    private var at by mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy())
    private var lens: Paint? = null
    private var shadow: Paint? = null
    private var madeFor: Any? = null

    fun set(backdrop: SkiaBackdrop, radius: Dp, ink: GlassInk, tint: Color) {
        this.backdrop = backdrop
        this.radius = radius
        this.ink = ink
        this.tint = tint
        madeFor = null
        invalidateDraw()
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) { at = coordinates }

    override fun onDetach() { madeFor = null }

    override fun ContentDrawScope.draw() {
        drawGlass()
        drawContent()
    }

    private fun DrawScope.drawGlass() {
        val round = radius.toPx().coerceAtMost(size.minDimension / 2)
        make(round)
        val shape = RRect.makeXYWH(0f, 0f, size.width, size.height, round)
        drawIntoCanvas { c ->
            val canvas = c.nativeCanvas
            // A coloured button lies on a pane that has cast its shadow already.
            if (!tint.isSpecified) {
                canvas.save()
                canvas.clipRRect(shape, ClipMode.DIFFERENCE, true)
                canvas.drawRRect(RRect.makeXYWH(0f, SHADOW_DROP.toPx(), size.width, size.height, round), shadow!!)
                canvas.restore()
            }

            // What lies beyond the edge is needed too: the blur reaches out to it.
            val pad = PAD.toPx()
            val reach = Rect.makeLTRB(-pad, -pad, size.width + pad, size.height + pad)
            canvas.save()
            canvas.clipRect(reach)
            canvas.saveLayer(reach, lens)
            drawRect(backdrop.base, Offset(-pad, -pad), Size(size.width + 2 * pad, size.height + 2 * pad))
            val layer = backdrop.layer
            val from = backdrop.at?.takeIf { it.isAttached }
            val here = at?.takeIf { it.isAttached }
            if (layer != null && !layer.isReleased && from != null && here != null) {
                val offset = here.localPositionOf(from, Offset.Zero)
                translate(offset.x, offset.y) { drawLayer(layer) }
            }
            canvas.restore()
            canvas.restore()
        }
    }

    private fun DrawScope.make(round: Float) {
        val key = listOf(size, density, round)
        if (madeFor == key) return
        madeFor = key
        val big = size.height > 80.dp.toPx()
        val body = if (tint.isSpecified) tint else ink.body
        val shader = RuntimeShaderBuilder(EFFECT).apply {
            uniform("size", size.width, size.height)
            uniform("radius", round)
            uniform("pt", density)
            uniform("body", body.red, body.green, body.blue, if (tint.isSpecified) TINT_ALPHA else ink.bodyAlpha)
            uniform("clearEdge", if (tint.isSpecified) 0f else 0.55f)
            uniform("light", ink.rim, ink.glow, ink.line, ink.saturation)
        }
        fun blurred(sigma: Dp) = ImageFilter.makeBlur(sigma.toPx(), sigma.toPx(), FilterTileMode.CLAMP)
        lens = Paint().apply { imageFilter = ImageFilter.makeRuntimeShader(shader, arrayOf("soft", "sharp"), arrayOf(blurred(if (big) 4.2.dp else 3.2.dp), blurred(0.9.dp))) }
        shadow = Paint().apply {
            color = ink.shadow.toArgb()
            maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, 9.dp.toPx())
        }
    }

    private companion object {
        val PAD = 14.dp
        val SHADOW_DROP = 4.dp
        /** A coloured pane is nearly solid, as the system's prominent buttons are. */
        const val TINT_ALPHA = 0.82f
        val EFFECT by lazy { RuntimeEffect.makeForShader(SHADER) }
    }
}

/** d is how deep inside the edge a point lies, n points inwards from it. */
private const val SHADER = """
uniform shader soft;
uniform shader sharp;
uniform float2 size;
uniform float radius;
uniform float pt;
uniform float4 body;
uniform float4 light;
uniform float clearEdge;

half4 main(float2 p) {
    float2 c = p - size * 0.5;
    float2 q = abs(c) - (size * 0.5 - radius);
    float2 o = max(q, 0.0);
    float d = radius - length(o) - min(max(q.x, q.y), 0.0);
    float mask = clamp(d + 0.5, 0.0, 1.0);
    if (mask <= 0.0) return half4(0.0);
    float2 s = float2(c.x < 0.0 ? -1.0 : 1.0, c.y < 0.0 ? -1.0 : 1.0);
    float2 n = (q.x > 0.0 && q.y > 0.0) ? -s * o / max(length(o), 0.001) : (q.x > q.y ? float2(-s.x, 0.0) : float2(0.0, -s.y));

    float band = min(13.0 * pt, size.y * 0.42);
    float t = clamp(1.0 - d / band, 0.0, 1.0);
    float2 bend = n * (1.0 - sqrt(max(1.0 - t * t, 0.0))) * 26.0 * pt;
    float rim = pow(clamp(t * 1.15, 0.0, 1.0), 1.5);
    float3 a = float3(soft.eval(p + bend * 0.9).r, soft.eval(p + bend).g, soft.eval(p + bend * 1.1).b);
    float3 b = float3(sharp.eval(p + bend * 0.9).r, sharp.eval(p + bend).g, sharp.eval(p + bend * 1.1).b);
    float3 g = mix(a, b, rim);

    float grey = dot(g, float3(0.299, 0.587, 0.114));
    g = clamp(mix(float3(grey), g, light.w), 0.0, 1.0);
    g = mix(g, body.rgb, body.a * (1.0 - clearEdge * t * t));

    float facing = dot(n, float2(0.55, 0.83));
    float lit = pow(clamp(facing, 0.0, 1.0), 1.5) + 0.55 * pow(clamp(-facing, 0.0, 1.0), 2.0);
    float edge = exp(-pow((d - 0.9 * pt) / (0.75 * pt), 2.0));
    g = mix(g, float3(1.0), edge * lit * light.x);
    g = mix(g, float3(1.0), exp(-max(d, 0.0) / (4.5 * pt)) * clamp(-facing, 0.0, 1.0) * light.y);
    g = mix(g, float3(0.0), exp(-pow((d - 0.25 * pt) / (0.45 * pt), 2.0)) * light.z);
    // Soft dark slopes have few steps to fall through: noise hides the rings.
    g += (fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453) - 0.5) / 255.0;
    return half4(half3(clamp(g, 0.0, 1.0)) * mask, mask);
}
"""
