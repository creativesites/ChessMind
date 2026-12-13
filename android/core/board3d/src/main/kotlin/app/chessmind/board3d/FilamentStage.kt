package app.chessmind.board3d

import app.chessmind.model.PieceSet
import android.content.Context
import android.view.Choreographer
import android.view.Surface
import android.view.TextureView
import app.chessmind.board3d.mesh.ChessSet
import app.chessmind.board3d.mesh.Glb
import app.chessmind.board3d.mesh.SetAssets
import app.chessmind.chess.PieceType
import app.chessmind.chess.Side
import com.google.android.filament.Box
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndexBuffer
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.RenderableManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.SwapChain
import com.google.android.filament.Texture
import com.google.android.filament.ToneMapper
import com.google.android.filament.VertexBuffer
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.FilamentInstance
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.KTX1Loader
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Renders [StageFrame]s with Filament into a translucent [TextureView], lit like the prototype's three.js stage:
 * a warm key light that casts shadows, a rim light from behind, the "room" environment for reflections, ACES tone
 * mapping at exposure 0.92. It draws only when the frame changes, so a still board costs nothing.
 *
 * Every Filament call happens on the main thread. [onFirstFrame] fires once a frame has actually been presented.
 */
class FilamentStage(
    context: Context,
    private val textureView: TextureView,
    private val onFirstFrame: () -> Unit,
) : Stage {
    private val engine: Engine = Engine.create()
    private val renderer: Renderer = engine.createRenderer()
    private val scene: Scene = engine.createScene()
    private val view: View = engine.createView()
    private val cameraEntity = EntityManager.get().create()
    private val camera: Camera = engine.createCamera(cameraEntity)
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    private var swapChain: SwapChain? = null

    private val materials = UbershaderProvider(engine)
    private val assetLoader = AssetLoader(engine, materials, EntityManager.get())
    private val resourceLoader = ResourceLoader(engine)

    private val indirectLight: IndirectLight
    private val iblTexture: Texture
    private val keyLight = EntityManager.get().create()
    private val rimLight = EntityManager.get().create()

    private val overlayMaterial: Material
    private val shadowMaterial: Material
    private val quad: Pair<VertexBuffer, IndexBuffer>
    private val ground: Int
    private val groundMaterial: MaterialInstance

    private var board: FilamentAsset? = null
    private var boardColours = 0L
    private val pieces = HashMap<Pair<PieceType, Side>, PieceGroup>()
    private var pieceSet = PieceSet.CLASSIC
    private val marks = ArrayList<MarkSlot>()

    private var frame: StageFrame? = null
    private var appliedCamera: StageCamera? = null
    private var drawn: StageFrame? = null
    private var presented = false
    private var destroyed = false
    private var framePending = false

    init {
        val assets = context.assets
        fun read(name: String): ByteBuffer = assets.open(name).use { it.readBytes() }.let { b ->
            ByteBuffer.allocateDirect(b.size).order(ByteOrder.nativeOrder()).put(b).also { it.flip() }
        }

        view.scene = scene
        view.camera = camera
        view.blendMode = View.BlendMode.TRANSLUCENT
        view.multiSampleAntiAliasingOptions = view.multiSampleAntiAliasingOptions.apply { enabled = true; sampleCount = 4 }
        view.antiAliasing = View.AntiAliasing.NONE
        view.shadowType = View.ShadowType.PCF
        view.colorGrading = ColorGrading.Builder().toneMapper(ToneMapper.ACESLegacy()).build(engine)
        renderer.clearOptions = Renderer.ClearOptions().apply {
            clear = true
            setClearColor(0.0, 0.0, 0.0, 0.0)
        }
        camera.setExposure(EXPOSURE)

        val ibl = KTX1Loader.createIndirectLight(engine, read("board3d/room_ibl.ktx"), KTX1Loader.Options())
        indirectLight = ibl.indirectLight ?: error("no indirect light")
        iblTexture = ibl.cubemap ?: error("no cubemap")
        indirectLight.intensity = IBL_INTENSITY
        scene.indirectLight = indirectLight

        fun material(name: String) = read(name).let { Material.Builder().payload(it, it.remaining()).build(engine) }
        overlayMaterial = material("board3d/overlay.filamat")
        shadowMaterial = material("board3d/shadow.filamat")
        quad = buildQuad()

        // An invisible floor below the board that only shows the board's shadow (prototype `ShadowMaterial` at y -.42).
        groundMaterial = shadowMaterial.createInstance().apply { setParameter("strength", 0.5f) }
        ground = EntityManager.get().create()
        RenderableManager.Builder(1)
            .boundingBox(Box(0f, 0f, 0f, 0.5f, 0.01f, 0.5f))
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, quad.first, quad.second, 0, 6)
            .material(0, groundMaterial)
            .castShadows(false)
            .receiveShadows(true)
            .culling(false)
            .build(engine, ground)
        setTransform(ground, 0f, ChessSet.FRAME_BOTTOM - 0.01f, 0f, 30f, 1f)
        scene.addEntity(ground)

        uiHelper.isOpaque = false
        uiHelper.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                swapChain?.let { engine.destroySwapChain(it) }
                swapChain = engine.createSwapChain(surface, uiHelper.swapChainFlags)
                drawn = null
                requestFrame()
            }

            override fun onDetachedFromSurface() {
                swapChain?.let {
                    engine.destroySwapChain(it)
                    engine.flushAndWait()
                }
                swapChain = null
            }

            override fun onResized(width: Int, height: Int) {
                view.viewport = Viewport(0, 0, width, height)
                drawn = null
                requestFrame()
            }
        }
        uiHelper.attachTo(textureView)
        textureView.isOpaque = false
    }

    override fun draw(frame: StageFrame) {
        if (destroyed) return
        this.frame = frame
        requestFrame()
    }

    private fun requestFrame() {
        if (framePending || destroyed) return
        framePending = true
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    private val frameCallback = Choreographer.FrameCallback { nanos ->
        framePending = false
        if (destroyed) return@FrameCallback
        val f = frame ?: return@FrameCallback
        val chain = swapChain ?: return@FrameCallback
        if (!uiHelper.isReadyToRender || f == drawn) return@FrameCallback
        apply(f)
        if (renderer.beginFrame(chain, nanos)) {
            renderer.render(view)
            renderer.endFrame()
            drawn = f
            if (!presented) {
                presented = true
                onFirstFrame()
            }
        } else {
            requestFrame() // the renderer skipped this vsync; try the next one
        }
    }

    private fun apply(f: StageFrame) {
        if (f.camera !== appliedCamera) {
            appliedCamera = f.camera
            camera.setCustomProjection(f.camera.projection, f.camera.near, f.camera.far)
            camera.setModelMatrix(f.camera.model)
            // The lights and reflections turn with the view, so Black's side looks exactly like White's.
            placeLights(f.camera.yaw)
        }
        val colours = (f.light.toLong() shl 32) or (f.dark.toLong() and 0xFFFFFFFFL)
        if (board == null || colours != boardColours) {
            boardColours = colours
            board?.let { scene.removeEntities(it.entities); assetLoader.destroyAsset(it) }
            board = load(SetAssets.board(f.light, f.dark)).also { scene.addEntities(it.entities) }
        }
        // A new piece set swaps every group's mesh asset; groups are rebuilt lazily below.
        if (f.pieceSet != pieceSet) {
            pieceSet = f.pieceSet
            pieces.values.forEach { it.show(0); it.destroy() }
            pieces.clear()
        }
        // Pieces: identical pieces are interchangeable, so each group just shows its first n instances.
        val byGroup = f.pieces.groupBy { it.type to it.side }
        for (key in (pieces.keys + byGroup.keys).toSet()) {
            val draws = byGroup[key].orEmpty()
            val group = pieces.getOrPut(key) { PieceGroup(key.first, key.second) }
            group.ensure(draws.size)
            draws.forEachIndexed { i, d -> group.place(i, d) }
            group.show(draws.size)
        }
        while (marks.size < f.marks.size) marks += MarkSlot()
        marks.forEachIndexed { i, slot -> slot.set(f.marks.getOrNull(i)) }
    }

    private fun placeLights(yaw: Double) {
        val lm = engine.lightManager
        listOf(keyLight, rimLight).forEach { if (lm.hasComponent(it)) { scene.remove(it); lm.destroy(it) } }
        fun dir(x: Double, y: Double, z: Double): FloatArray {
            // From the light's position towards the board's centre, turned with the view.
            val c = cos(yaw); val s = sin(yaw)
            val rx = -(x * c + z * s); val ry = -y; val rz = -(-x * s + z * c)
            val l = sqrt(rx * rx + ry * ry + rz * rz)
            return floatArrayOf((rx / l).toFloat(), (ry / l).toFloat(), (rz / l).toFloat())
        }
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1.0f, 0.896f, 0.745f) // #FFF3E0
            .intensity(KEY_LUX)
            .direction(dir(-4.0, 13.0, 7.0))
            .castShadows(true)
            .shadowOptions(LightManager.ShadowOptions().apply { mapSize = 2048; normalBias = 0.6f })
            .build(engine, keyLight)
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1.0f, 0.686f, 0.319f) // #FFD89A
            .intensity(RIM_LUX)
            .direction(dir(3.0, 5.0, -9.0))
            .build(engine, rimLight)
        scene.addEntity(keyLight)
        scene.addEntity(rimLight)
        val c = cos(yaw).toFloat(); val s = sin(yaw).toFloat()
        indirectLight.setRotation(floatArrayOf(c, 0f, -s, 0f, 1f, 0f, s, 0f, c))
    }

    private fun load(glb: ByteArray): FilamentAsset {
        val asset = assetLoader.createAsset(direct(glb)) ?: error("glTF asset failed to load")
        resourceLoader.loadResources(asset)
        shadows(asset.entities)
        return asset
    }

    private fun shadows(entities: IntArray) {
        val rm = engine.renderableManager
        for (e in entities) {
            if (!rm.hasComponent(e)) continue
            val i = rm.getInstance(e)
            rm.setCastShadows(i, true)
            rm.setReceiveShadows(i, true)
        }
    }

    private fun setTransform(entity: Int, x: Float, y: Float, z: Float, s: Float, sy: Float) {
        val tm = engine.transformManager
        if (!tm.hasComponent(entity)) tm.create(entity)
        tm.setTransform(tm.getInstance(entity), floatArrayOf(s, 0f, 0f, 0f, 0f, sy, 0f, 0f, 0f, 0f, s, 0f, x, y, z, 1f))
    }

    /** All instances of one kind of piece, sharing one mesh. */
    private inner class PieceGroup(type: PieceType, side: Side) {
        private val instances = ArrayList<FilamentInstance>()
        private val asset: FilamentAsset
        private var shown = 0

        init {
            val slots = arrayOfNulls<FilamentInstance>(PRESET.getValue(type))
            asset = assetLoader.createInstancedAsset(direct(SetAssets.piece(type, side, pieceSet)), slots) ?: error("piece failed to load")
            resourceLoader.loadResources(asset)
            slots.forEach { it?.let { inst -> instances += inst; shadows(inst.entities) } }
        }

        fun ensure(n: Int) {
            while (instances.size < n) {
                val inst = assetLoader.createInstance(asset) ?: return
                shadows(inst.entities)
                instances += inst
            }
        }

        fun place(i: Int, d: PieceDraw) {
            val inst = instances.getOrNull(i) ?: return
            val width = d.scale / sqrt(d.squash)
            setTransform(inst.root, d.x, d.y, d.z, width, d.scale * d.squash)
        }

        fun show(n: Int) {
            val target = n.coerceAtMost(instances.size)
            for (i in shown until target) scene.addEntities(instances[i].entities)
            for (i in target until shown) scene.removeEntities(instances[i].entities)
            shown = target
        }

        fun destroy() = assetLoader.destroyAsset(asset)
    }

    /** One overlay quad on the board. */
    private inner class MarkSlot {
        val entity = EntityManager.get().create()
        val material: MaterialInstance = overlayMaterial.createInstance()
        private var current: MarkDraw? = null
        private var visible = false

        init {
            RenderableManager.Builder(1)
                .boundingBox(Box(0f, 0f, 0f, 0.5f, 0.01f, 0.5f))
                .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, quad.first, quad.second, 0, 6)
                .material(0, material)
                .castShadows(false)
                .receiveShadows(false)
                .culling(false)
                .priority(5)
                .build(engine, entity)
        }

        fun set(m: MarkDraw?) {
            if (m == current) return
            current = m
            if (m == null) {
                if (visible) scene.remove(entity)
                visible = false
                return
            }
            val c = Glb.linear((m.color and 0xFFFFFF).toInt())
            val alpha = ((m.color ushr 24) and 0xFF) / 255f
            material.setParameter("color", c[0], c[1], c[2], alpha)
            material.setParameter("shape", m.shape.ordinal.toFloat(), m.line, m.radius, m.width)
            setTransform(entity, m.x, ChessSet.TOP + 0.004f, m.z, m.size, 1f)
            if (!visible) scene.addEntity(entity)
            visible = true
        }
    }

    private fun buildQuad(): Pair<VertexBuffer, IndexBuffer> {
        // A unit square on the XZ plane with UVs, facing up.
        val v = floatArrayOf(
            -0.5f, 0f, -0.5f, 0f, 0f,
            0.5f, 0f, -0.5f, 1f, 0f,
            0.5f, 0f, 0.5f, 1f, 1f,
            -0.5f, 0f, 0.5f, 0f, 1f,
        )
        val vb = VertexBuffer.Builder()
            .bufferCount(1)
            .vertexCount(4)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 20)
            .attribute(VertexBuffer.VertexAttribute.UV0, 0, VertexBuffer.AttributeType.FLOAT2, 12, 20)
            .build(engine)
        vb.setBufferAt(engine, 0, ByteBuffer.allocateDirect(v.size * 4).order(ByteOrder.nativeOrder()).apply { asFloatBuffer().put(v) })
        val ib = IndexBuffer.Builder().indexCount(6).bufferType(IndexBuffer.Builder.IndexType.USHORT).build(engine)
        ib.setBuffer(
            engine,
            ByteBuffer.allocateDirect(12).order(ByteOrder.nativeOrder()).apply { shortArrayOf(0, 2, 1, 0, 3, 2).forEach { putShort(it) }; flip() },
        )
        return vb to ib
    }

    override fun destroy() {
        if (destroyed) return
        destroyed = true
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        uiHelper.detach()
        swapChain?.let { engine.destroySwapChain(it) }
        swapChain = null
        board?.let { assetLoader.destroyAsset(it) }
        pieces.values.forEach { it.destroy() }
        marks.forEach { engine.destroyEntity(it.entity); engine.destroyMaterialInstance(it.material) }
        engine.destroyEntity(ground)
        engine.destroyMaterialInstance(groundMaterial)
        engine.destroyMaterial(overlayMaterial)
        engine.destroyMaterial(shadowMaterial)
        engine.destroyVertexBuffer(quad.first)
        engine.destroyIndexBuffer(quad.second)
        resourceLoader.destroy()
        assetLoader.destroy()
        materials.destroyMaterials()
        materials.destroy()
        engine.destroyIndirectLight(indirectLight)
        engine.destroyTexture(iblTexture)
        engine.lightManager.let { lm -> listOf(keyLight, rimLight).forEach { if (lm.hasComponent(it)) lm.destroy(it) } }
        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)
        engine.destroy()
    }

    companion object {
        const val EXPOSURE = 0.92f
        /** three.js legacy light units × π (it scales punctual lights by π), as illuminance at exposure 1. */
        const val KEY_LUX = 1.9f * Math.PI.toFloat()
        const val RIM_LUX = 0.9f * Math.PI.toFloat()
        /** Average of the prototype's per-material `envMapIntensity`. */
        const val IBL_INTENSITY = 0.4f

        private val PRESET = mapOf(
            PieceType.PAWN to 8, PieceType.KNIGHT to 2, PieceType.BISHOP to 2,
            PieceType.ROOK to 2, PieceType.QUEEN to 1, PieceType.KING to 1,
        )

        private fun direct(bytes: ByteArray): ByteBuffer =
            ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.flip() }
    }
}
