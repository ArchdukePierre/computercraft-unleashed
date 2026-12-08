// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.gametest.core

import dan200.computercraft.client.gui.AbstractComputerScreen
import dan200.computercraft.client.gui.code.QuillDocument
import dan200.computercraft.client.gui.code.QuillScreen
import dan200.computercraft.gametest.api.isRenderingStable
import dan200.computercraft.shared.computer.blocks.AbstractComputerBlockEntity
import net.minecraft.client.CloudStatus
import net.minecraft.client.Minecraft
import net.minecraft.client.ParticleStatus
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.TitleScreen
import net.minecraft.client.tutorial.TutorialSteps
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.registries.Registries
import net.minecraft.sounds.SoundSource
import net.minecraft.world.Difficulty
import net.minecraft.world.InteractionHand
import net.minecraft.world.level.GameRules
import net.minecraft.world.level.GameType
import net.minecraft.world.level.LevelSettings
import net.minecraft.world.level.WorldDataConfiguration
import net.minecraft.world.level.levelgen.WorldOptions
import net.minecraft.world.level.levelgen.presets.WorldPresets
import net.minecraft.world.level.storage.LevelResource
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.Vec3
import org.lwjgl.glfw.GLFW
import org.slf4j.LoggerFactory
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.util.ArrayDeque
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object TrailerDirector {
    private val LOG = LoggerFactory.getLogger(TrailerDirector::class.java)
    private const val LEVEL_NAME = "trailer"

    private val dir: Path? = System.getProperty("cctrailer.dir")?.let { Path.of(it).toAbsolutePath() }

    @JvmStatic
    val enabled: Boolean get() = dir != null

    private val random = Random(20261125)

    private var openedWorld = false

    @JvmStatic
    fun onOpenScreen(screen: Screen): Boolean {
        if (enabled && openedWorld) note("screen ${screen.javaClass.simpleName}")
        if (!enabled || openedWorld) return false
        if (screen !is TitleScreen && screen !is AccessibilityOnboardingScreen) return false
        openedWorld = true
        setUpWindowAndOptions()
        openWorld(screen)
        return true
    }

    private fun setUpWindowAndOptions() {
        val mc = Minecraft.getInstance()
        val o = mc.options
        o.autoJump().set(false)
        o.tutorialStep = TutorialSteps.NONE
        o.pauseOnLostFocus = false
        o.renderDistance().set(Integer.getInteger("cctrailer.renderDistance", 16))
        o.simulationDistance().set(10)
        o.cloudStatus().set(CloudStatus.FANCY)
        o.particles().set(ParticleStatus.ALL)
        o.bobView().set(false)
        o.fovEffectScale().set(0.0)
        o.screenEffectScale().set(0.0)
        o.fov().set(70)
        o.framerateLimit().set(60)
        o.enableVsync().set(false)
        o.guiScale().set(Integer.getInteger("cctrailer.guiScale", 3))
        o.gamma().set(0.5)
        for (source in SoundSource.entries) o.getSoundSourceOptionInstance(source).set(0.0)
        o.save()

        val width = Integer.getInteger("cctrailer.width", 2560)
        val height = Integer.getInteger("cctrailer.height", 1440)
        val window = mc.window.window
        GLFW.glfwSetWindowAttrib(window, GLFW.GLFW_DECORATED, GLFW.GLFW_FALSE)
        GLFW.glfwSetWindowSize(window, width, height)
        GLFW.glfwSetWindowPos(window, Integer.getInteger("cctrailer.x", 0), Integer.getInteger("cctrailer.y", 0))
    }

    private fun openWorld(parent: Screen) {
        val mc = Minecraft.getInstance()
        if (mc.levelSource.levelExists(LEVEL_NAME)) {
            mc.createWorldOpenFlows().loadLevel(parent, LEVEL_NAME)
            return
        }

        val rules = GameRules()
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null)
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null)
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null)
        rules.getRule(GameRules.RULE_SENDCOMMANDFEEDBACK).set(false, null)
        rules.getRule(GameRules.RULE_LOGADMINCOMMANDS).set(false, null)
        rules.getRule(GameRules.RULE_ANNOUNCE_ADVANCEMENTS).set(false, null)
        rules.getRule(GameRules.RULE_DO_TRADER_SPAWNING).set(false, null)
        rules.getRule(GameRules.RULE_DOINSOMNIA).set(false, null)
        val seed = System.getProperty("cctrailer.seed")?.toLongOrNull() ?: WorldOptions.randomSeed()
        mc.createWorldOpenFlows().createFreshLevel(
            LEVEL_NAME,
            LevelSettings("MAINFRAME", GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT),
            WorldOptions(seed, true, false),
        ) { it.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.NORMAL).createWorldDimensions() }
    }

    @JvmStatic
    var hideHudBits = false

    private var spectating = false
    private var linesRead = 0
    private val queue = ArrayDeque<String>()
    private var current: Step? = null
    private var commandIndex = 0

    private interface Step {
        fun tick(): Boolean = false

        fun frame(now: Long): Boolean = false
    }

    @JvmStatic
    fun onClientTick() {
        val dir = dir ?: return
        val mc = Minecraft.getInstance()
        mc.toasts.clear()
        val player = mc.player ?: return
        if (!spectating) {
            spectating = true
            runCommand("gamemode spectator")
        }
        player.abilities.flying = true
        player.deltaMovement = Vec3.ZERO

        val abort = dir.resolve("abort.txt")
        if (Files.exists(abort)) {
            Files.deleteIfExists(abort)
            if (current != null) {
                note("aborted step $commandIndex")
                finish("aborted")
            }
        }
        readCommands(dir)
        while (true) {
            val step = current ?: nextStep() ?: break
            current = step
            if (!step.tick()) break
            finish("done")
        }
    }

    @JvmStatic
    fun onFrame() {
        if (!enabled) return
        val now = clock()
        applyCamera(now)
        val step = current ?: return
        if (step.frame(now)) finish("done")
    }

    private fun readCommands(dir: Path) {
        val file = dir.resolve("commands.txt")
        if (!Files.exists(file)) return
        val lines = try {
            Files.readAllLines(file, StandardCharsets.UTF_8)
        } catch (e: Exception) {
            return
        }
        while (linesRead < lines.size) {
            val line = lines[linesRead++].trim()
            if (line.isNotEmpty() && !line.startsWith("#")) queue.add(line)
        }
    }

    private fun nextStep(): Step? {
        val line = queue.poll() ?: return null
        commandIndex++
        status("start", line)
        return try {
            parse(line)
        } catch (e: Exception) {
            LOG.error("Trailer command failed: {}", line, e)
            status("error", "$line: $e")
            null
        }
    }

    private fun finish(state: String) {
        current = null
        status(state, "")
    }

    private fun status(state: String, detail: String) {
        val dir = dir ?: return
        val text = "$commandIndex $state $detail\n"
        try {
            Files.writeString(dir.resolve("status.txt"), text, StandardCharsets.UTF_8)
            Files.writeString(
                dir.resolve("log.txt"),
                "${System.currentTimeMillis()} $text",
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.APPEND,
            )
        } catch (e: Exception) {
            LOG.warn("Cannot write trailer status", e)
        }
    }

    private fun note(text: String) {
        val dir = dir ?: return
        LOG.info("Trailer: {}", text)
        try {
            Files.writeString(dir.resolve("notes.txt"), "$text\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND)
        } catch (e: Exception) {
            LOG.warn("Cannot write trailer note", e)
        }
    }

    private fun once(action: () -> Unit) = object : Step {
        override fun tick(): Boolean {
            action()
            return true
        }
    }

    private fun parse(line: String): Step {
        val word = line.substringBefore(' ')
        val rest = line.substringAfter(' ', "")
        val args = rest.split(' ').filter { it.isNotEmpty() }
        val mc = Minecraft.getInstance()
        return when (word) {
            "cmd" -> once { runCommand(rest) }

            "wait" -> waitFor((args[0].toDouble() * 1e9).toLong())

            "waitchunks" -> object : Step {
                var stableTicks = 0
                var waited = 0
                override fun tick(): Boolean {
                    waited++
                    stableTicks = if (allChunksLoaded() && mc.isRenderingStable()) stableTicks + 1 else 0
                    return (stableTicks > 60 && waited > 80) || waited > 20 * 60
                }
            }

            "cam" -> once {
                pose = Pose(args[0].toDouble(), args[1].toDouble(), args[2].toDouble(), args[3].toDouble(), args[4].toDouble())
                path = null
            }

            "path" -> startPath(args)

            "fov" -> once { mc.options.fov().set(args[0].toInt()) }

            "hud" -> once { mc.options.hideGui = args[0] == "off" }

            "gui" -> once {
                mc.options.guiScale().set(args[0].toInt())
                mc.resizeDisplay()
            }

            "use" -> once { useBlock(pos(args), if (args.size > 3) Direction.byName(args[3]) ?: Direction.UP else Direction.UP) }

            "close" -> once { mc.setScreen(null) }

            "quill" -> once {
                val screen = mc.screen
                if (screen is AbstractComputerScreen<*>) screen.openQuill(args.getOrNull(0))
            }

            "quillzoom" -> once {
                QuillScreen::class.java.getDeclaredField("zoomSetting").also { it.isAccessible = true }.setInt(null, args[0].toInt())
                mc.resizeDisplay()
            }

            "openfile" -> once { (mc.screen as? QuillScreen)?.openFile(args[0]) }

            "mouse" -> MouseMove(args[0].toDouble(), args[1].toDouble(), args.getOrNull(2)?.toDouble() ?: 0.6)

            "click" -> Click(1)

            "dblclick" -> Click(2)

            "key" -> KeyPress(args[0], args.getOrNull(1)?.toInt() ?: 1)

            "quillgo" -> once {
                val screen = mc.screen as? QuillScreen ?: return@once
                val doc = quillDocument(screen) ?: return@once
                val line = args[0].toInt() - 1
                doc.moveTo(QuillDocument.Pos(line, doc.line(line).length), false)
            }

            "quillend" -> once {
                val screen = mc.screen as? QuillScreen ?: return@once
                val doc = quillDocument(screen) ?: return@once
                doc.moveTo(doc.end(), false)
            }

            "type" -> {
                val text = Files.readString(dir!!.resolve(args[0]), StandardCharsets.UTF_8).replace("\r\n", "\n").trimEnd('\n')
                Typer(text, args.getOrNull(1)?.toDouble() ?: 1.0)
            }

            "file" -> once {
                val server = mc.singleplayerServer ?: return@once
                val source = Files.readString(dir!!.resolve(args[4]), StandardCharsets.UTF_8).replace("\r\n", "\n")
                val p = pos(args)
                server.execute {
                    val be = server.overworld().getBlockEntity(p) as? AbstractComputerBlockEntity ?: return@execute
                    val id = be.createServerComputer().id
                    val target = server.getWorldPath(LevelResource.ROOT).resolve("computercraft/computer/$id/${args[3]}")
                    Files.createDirectories(target.parent)
                    Files.writeString(target, source, StandardCharsets.UTF_8)
                }
            }

            "launch" -> once {
                val server = mc.singleplayerServer ?: return@once
                val p = pos(args)
                val command = args.drop(3).joinToString(" ")
                server.execute {
                    val be = server.overworld().getBlockEntity(p) as? AbstractComputerBlockEntity ?: return@execute
                    be.createServerComputer().queueEvent("home_launch", arrayOf(command))
                }
            }

            "power" -> once {
                val server = mc.singleplayerServer ?: return@once
                val p = pos(args)
                server.execute {
                    val be = server.overworld().getBlockEntity(p) as? AbstractComputerBlockEntity ?: return@execute
                    val computer = be.createServerComputer()
                    if (args.getOrNull(3) == "reboot") computer.reboot() else computer.turnOn()
                }
            }

            "locate" -> once {
                val server = mc.singleplayerServer ?: return@once
                val key = net.minecraft.resources.ResourceLocation(args[0])
                val origin = mc.player!!.blockPosition()
                server.execute {
                    val found = server.overworld().findClosestBiome3d({ it.`is`(net.minecraft.resources.ResourceKey.create(Registries.BIOME, key)) }, origin, 6400, 32, 64)
                    note("locate ${args[0]} ${found?.first?.toShortString() ?: "none"}")
                }
            }

            "place" -> once { serverUse(pos(args), args[3], Direction.byName(args.getOrNull(4) ?: "north") ?: Direction.NORTH, args.getOrNull(5) == "sneak", args.getOrNull(6)?.toInt() ?: 0) }

            "useair" -> once {
                val server = mc.singleplayerServer ?: return@once
                server.execute {
                    val player = server.playerList.players.firstOrNull() ?: return@execute
                    val mode = player.gameMode.gameModeForPlayer
                    if (mode == GameType.SPECTATOR) player.setGameMode(GameType.CREATIVE)
                    val result = player.gameMode.useItem(player, server.overworld(), player.mainHandItem, InteractionHand.MAIN_HAND)
                    if (mode == GameType.SPECTATOR) player.setGameMode(GameType.SPECTATOR)
                    note("useair with ${player.mainHandItem.item}: $result")
                }
            }

            "hudbits" -> once { hideHudBits = args[0] == "off" }

            "useitem" -> once { serverUse(pos(args), null, Direction.byName(args.getOrNull(3) ?: "north") ?: Direction.NORTH, args.getOrNull(4) == "sneak", 0) }

            "scan" -> once {
                val server = mc.singleplayerServer ?: return@once
                val cx = args[0].toInt()
                val cz = args[1].toInt()
                val radius = args[2].toInt()
                val step = args[3].toInt()
                server.execute {
                    val level = server.overworld()
                    val out = StringBuilder("scan $cx $cz r$radius s$step (rows north to south, columns west to east: height and biome letter)\n")
                    var z = cz - radius
                    while (z <= cz + radius) {
                        var x = cx - radius
                        while (x <= cx + radius) {
                            val h = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z)
                            val biome = level.getBiome(BlockPos(x, h, z)).unwrapKey().map { it.location().path }.orElse("?")
                            val letter = when {
                                biome.contains("cherry") -> 'c'
                                biome.contains("ocean") || biome.contains("river") -> 'w'
                                biome.contains("meadow") -> 'm'
                                biome.contains("forest") -> 'f'
                                biome.contains("peak") || biome.contains("slope") || biome.contains("snow") -> 's'
                                else -> biome[0]
                            }
                            out.append(String.format("%4d%c", h, letter))
                            x += step
                        }
                        out.append("\n")
                        z += step
                    }
                    note(out.toString())
                }
            }

            "report" -> once {
                val p = mc.player!!
                note("report pos ${p.x} ${p.eyeY} ${p.z} yaw ${p.yRot} pitch ${p.xRot} fps ${mc.fps} screen ${mc.screen?.javaClass?.simpleName}")
            }

            "capture" -> once { startCapture(args[0]) }

            "endcapture" -> once { stopCapture() }

            "still" -> object : Step {
                var asked = false
                override fun frame(now: Long): Boolean {
                    if (!asked) {
                        asked = true
                        still(args[0])
                        return false
                    }
                    return stillName == null
                }
            }

            "quit" -> once {
                stopCapture()
                mc.stop()
            }

            else -> throw IllegalArgumentException("Unknown command $word")
        }
    }

    private fun serverUse(pos: BlockPos, item: String?, facing: Direction, sneak: Boolean, tilt: Int) {
        val server = Minecraft.getInstance().singleplayerServer ?: return
        server.execute {
            val player = server.playerList.players.firstOrNull() ?: return@execute
            val level = server.overworld()
            if (item != null) {
                val holder = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation(item))
                player.setItemInHand(InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack(holder))
            }
            player.yRot = facing.opposite.toYRot()
            player.yHeadRot = player.yRot
            player.xRot = tilt.toFloat()
            val mode = player.gameMode.gameModeForPlayer
            if (mode == GameType.SPECTATOR) player.setGameMode(GameType.CREATIVE)
            player.isShiftKeyDown = sneak || item != null
            val hit = if (item != null) {
                BlockHitResult(Vec3.atCenterOf(pos.below()).add(0.0, 0.5, 0.0), Direction.UP, pos.below(), false)
            } else {
                BlockHitResult(Vec3.atCenterOf(pos).relative(facing, 0.5), facing, pos, false)
            }
            val result = player.gameMode.useItemOn(player, level, player.mainHandItem, InteractionHand.MAIN_HAND, hit)
            player.isShiftKeyDown = false
            if (mode == GameType.SPECTATOR) player.setGameMode(GameType.SPECTATOR)
            if (item == null || !result.consumesAction()) {
                note("use at ${pos.toShortString()} with ${player.mainHandItem.item}: $result crouching ${player.isCrouching} menu ${player.containerMenu.javaClass.simpleName}")
            }
        }
    }

    private fun allChunksLoaded(): Boolean {
        val mc = Minecraft.getInstance()
        val level = mc.level ?: return false
        val camera = mc.gameRenderer.mainCamera.blockPosition
        val radius = mc.options.renderDistance().get() - 1
        val cx = camera.x shr 4
        val cz = camera.z shr 4
        for (dx in -radius..radius) {
            for (dz in -radius..radius) {
                if (dx * dx + dz * dz > radius * radius) continue
                if (!level.chunkSource.hasChunk(cx + dx, cz + dz)) return false
            }
        }
        return true
    }

    private fun pos(args: List<String>) = BlockPos(args[0].toInt(), args[1].toInt(), args[2].toInt())

    private fun waitFor(nanos: Long) = object : Step {
        var until = 0L
        override fun frame(now: Long): Boolean {
            if (until == 0L) until = now + nanos
            return now >= until
        }
    }

    private fun runCommand(command: String) {
        val mc = Minecraft.getInstance()
        val server = mc.singleplayerServer ?: return
        server.execute {
            val player = server.playerList.players.firstOrNull() ?: return@execute
            server.commands.performPrefixedCommand(player.createCommandSourceStack().withPermission(4).withSuppressedOutput(), command)
        }
    }

    private fun useBlock(pos: BlockPos, face: Direction) {
        val mc = Minecraft.getInstance()
        val player = mc.player ?: return
        val hit = BlockHitResult(Vec3.atCenterOf(pos).relative(face, 0.5), face, pos, false)
        mc.gameMode?.useItemOn(player, InteractionHand.MAIN_HAND, hit)
    }

    private data class Pose(val x: Double, val y: Double, val z: Double, val yaw: Double, val pitch: Double)

    private class CameraPath(val keys: List<Pose>, val nanos: Long, val ease: String) {
        var start = 0L
    }

    private var pose: Pose? = null
    private var path: CameraPath? = null

    private fun startPath(args: List<String>): Step {
        val seconds = args[0].toDouble()
        val ease = args[1]
        val keys = ArrayList<Pose>()
        var lastYaw: Double? = null
        for (token in args.drop(2)) {
            val v = token.split(',').map { it.toDouble() }
            var yaw = v[3]
            if (lastYaw != null) {
                while (yaw - lastYaw > 180) yaw -= 360
                while (yaw - lastYaw < -180) yaw += 360
            }
            lastYaw = yaw
            keys.add(Pose(v[0], v[1], v[2], yaw, v[4]))
        }
        val p = CameraPath(keys, (seconds * 1e9).toLong(), ease)
        return object : Step {
            override fun tick(): Boolean {
                if (path !== p) {
                    path = p
                    pose = keys.first()
                }
                return false
            }

            override fun frame(now: Long): Boolean {
                if (path !== p) return false
                return p.start != 0L && now - p.start >= p.nanos
            }
        }
    }

    private fun ease(t: Double, kind: String): Double = when (kind) {
        "inout" -> t * t * (3 - 2 * t)
        "in" -> t * t
        "out" -> 1 - (1 - t) * (1 - t)
        "sine" -> 0.5 - 0.5 * cos(PI * t)
        else -> t
    }

    private fun catmull(p0: Double, p1: Double, p2: Double, p3: Double, t: Double): Double {
        val t2 = t * t
        val t3 = t2 * t
        return 0.5 * (2 * p1 + (-p0 + p2) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t2 + (-p0 + 3 * p1 - 3 * p2 + p3) * t3)
    }

    private fun sample(keys: List<Pose>, u: Double): Pose {
        if (keys.size == 1) return keys[0]
        val segments = keys.size - 1
        val f = min(max(u, 0.0), 1.0) * segments
        val i = min(f.toInt(), segments - 1)
        val t = f - i
        val k0 = keys[max(i - 1, 0)]
        val k1 = keys[i]
        val k2 = keys[i + 1]
        val k3 = keys[min(i + 2, segments)]
        return Pose(
            catmull(k0.x, k1.x, k2.x, k3.x, t),
            catmull(k0.y, k1.y, k2.y, k3.y, t),
            catmull(k0.z, k1.z, k2.z, k3.z, t),
            catmull(k0.yaw, k1.yaw, k2.yaw, k3.yaw, t),
            catmull(k0.pitch, k1.pitch, k2.pitch, k3.pitch, t),
        )
    }

    private fun applyCamera(now: Long) {
        val player = Minecraft.getInstance().player ?: return
        val active = path
        val target = if (active != null) {
            if (active.start == 0L) active.start = now
            val t = min(1.0, (now - active.start).toDouble() / active.nanos)
            val p = sample(active.keys, ease(t, active.ease))
            pose = p
            p
        } else {
            pose
        } ?: return

        val eye = player.getEyeHeight().toDouble()
        val x = target.x
        val y = target.y - eye
        val z = target.z
        player.setPos(x, y, z)
        player.xo = x
        player.yo = y
        player.zo = z
        player.xOld = x
        player.yOld = y
        player.zOld = z
        val yaw = target.yaw.toFloat()
        val pitch = target.pitch.toFloat()
        player.yRot = yaw
        player.yRotO = yaw
        player.xRot = pitch
        player.xRotO = pitch
        player.yHeadRot = yaw
        player.yHeadRotO = yaw
        player.yBodyRot = yaw
        player.yBodyRotO = yaw
        player.deltaMovement = Vec3.ZERO
    }

    private var injecting = false

    @JvmStatic
    fun blockRealInput(): Boolean = enabled && !injecting

    private inline fun inject(action: () -> Unit) {
        injecting = true
        try {
            action()
        } finally {
            injecting = false
        }
    }
    private fun window() = Minecraft.getInstance().window.window

    private val onMove by lazy {
        net.minecraft.client.MouseHandler::class.java.getDeclaredMethod("onMove", Long::class.javaPrimitiveType, Double::class.javaPrimitiveType, Double::class.javaPrimitiveType)
            .also { it.isAccessible = true }
    }
    private val onPress by lazy {
        net.minecraft.client.MouseHandler::class.java.getDeclaredMethod("onPress", Long::class.javaPrimitiveType, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
            .also { it.isAccessible = true }
    }
    private val charTyped by lazy {
        net.minecraft.client.KeyboardHandler::class.java.getDeclaredMethod("charTyped", Long::class.javaPrimitiveType, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
            .also { it.isAccessible = true }
    }

    private fun cursor(): Pair<Double, Double> {
        val x = DoubleArray(1)
        val y = DoubleArray(1)
        GLFW.glfwGetCursorPos(window(), x, y)
        return x[0] to y[0]
    }

    private fun moveCursor(x: Double, y: Double) {
        GLFW.glfwSetCursorPos(window(), x, y)
        inject { onMove.invoke(Minecraft.getInstance().mouseHandler, window(), x, y) }
    }

    private class MouseMove(gx: Double, gy: Double, val seconds: Double) : Step {
        val scale = Minecraft.getInstance().window.guiScale
        val tx = gx * scale
        val ty = gy * scale
        var start = 0L
        var fromX = 0.0
        var fromY = 0.0
        val arc = (random.nextDouble() - 0.5) * 0.18

        override fun frame(now: Long): Boolean {
            if (start == 0L) {
                start = now
                val (x, y) = cursor()
                fromX = x
                fromY = y
            }
            val t = min(1.0, (now - start) / (seconds * 1e9))
            val e = 0.5 - 0.5 * cos(PI * t)
            val dx = tx - fromX
            val dy = ty - fromY
            val bend = sin(PI * e) * arc
            moveCursor(fromX + dx * e - dy * bend, fromY + dy * e + dx * bend)
            return t >= 1.0
        }
    }

    private class Click(val count: Int) : Step {
        var start = 0L
        var done = 0
        var pressed = false

        override fun frame(now: Long): Boolean {
            if (start == 0L) start = now
            val handler = Minecraft.getInstance().mouseHandler
            val elapsed = (now - start) / 1e6
            val due = done * 140.0 + (if (pressed) 85.0 else 0.0)
            if (elapsed < due) return false
            if (!pressed) {
                logInput("click")
                inject { onPress.invoke(handler, window(), GLFW.GLFW_MOUSE_BUTTON_LEFT, GLFW.GLFW_PRESS, 0) }
                pressed = true
            } else {
                inject { onPress.invoke(handler, window(), GLFW.GLFW_MOUSE_BUTTON_LEFT, GLFW.GLFW_RELEASE, 0) }
                pressed = false
                done++
            }
            return done >= count
        }
    }

    private val KEYS = mapOf(
        "enter" to GLFW.GLFW_KEY_ENTER, "escape" to GLFW.GLFW_KEY_ESCAPE, "backspace" to GLFW.GLFW_KEY_BACKSPACE,
        "tab" to GLFW.GLFW_KEY_TAB, "up" to GLFW.GLFW_KEY_UP, "down" to GLFW.GLFW_KEY_DOWN, "left" to GLFW.GLFW_KEY_LEFT,
        "right" to GLFW.GLFW_KEY_RIGHT, "home" to GLFW.GLFW_KEY_HOME, "end" to GLFW.GLFW_KEY_END,
        "f1" to GLFW.GLFW_KEY_F1, "f5" to GLFW.GLFW_KEY_F5, "delete" to GLFW.GLFW_KEY_DELETE,
    )

    private fun press(key: Int) {
        logInput("key$key")
        val keyboard = Minecraft.getInstance().keyboardHandler
        val scancode = GLFW.glfwGetKeyScancode(key)
        inject {
            keyboard.keyPress(window(), key, scancode, GLFW.GLFW_PRESS, 0)
            keyboard.keyPress(window(), key, scancode, GLFW.GLFW_RELEASE, 0)
        }
    }

    private fun typeChar(c: Char) {
        logInput(if (c == ' ') "space" else "char")
        inject { charTyped.invoke(Minecraft.getInstance().keyboardHandler, window(), c.code, 0) }
    }

    private class KeyPress(name: String, val count: Int) : Step {
        val key = KEYS[name.lowercase()] ?: throw IllegalArgumentException("Unknown key $name")
        var done = 0
        var nextAt = 0L

        override fun frame(now: Long): Boolean {
            if (now < nextAt) return false
            press(key)
            nextAt = now + (logNormal(95.0, 0.25) * 1e6).toLong()
            return ++done >= count
        }
    }

    private fun gauss(mean: Double, spread: Double, lo: Double, hi: Double) = min(hi, max(lo, mean + random.nextGaussian() * spread))

    private fun logNormal(median: Double, sigma: Double) = median * kotlin.math.exp(random.nextGaussian() * sigma)

    private fun isWord(c: Char?) = c != null && (c.isLetterOrDigit() || c == '_')

    private const val SHIFTED = "~!@#$%^&*()_+{}|:\"<>?"

    private val ROLLS = setOf(
        "th", "he", "in", "er", "an", "re", "on", "en", "at", "es", "ed", "or", "te", "ti", "st", "ar", "nd", "to",
        "nt", "is", "of", "it", "al", "as", "ha", "ng", "co", "se", "me", "de", "ou", "le", "ri", "ra", "io", "pr",
        "ce", "ne", "ve", "li", "ro", "ma", "ur", "ll", "ea", "ct", "ri", "ni", "pe", "un", "fo", "et",
    )

    private val NEARBY = mapOf(
        'q' to "wa", 'w' to "qes", 'e' to "wrd", 'r' to "etf", 't' to "ryg", 'y' to "tuh", 'u' to "yij", 'i' to "uok",
        'o' to "ipl", 'p' to "o[l", 'a' to "qsz", 's' to "adwx", 'd' to "sfec", 'f' to "dgrv", 'g' to "fhtb",
        'h' to "gjyn", 'j' to "hkum", 'k' to "jlim", 'l' to "kop", 'z' to "asx", 'x' to "zsdc", 'c' to "xdfv",
        'v' to "cfgb", 'b' to "vghn", 'n' to "bhjm", 'm' to "njk",
    )

    private class Rhythm(val speed: Double) {
        var tempo = 1.08

        fun delay(c: Char, prev: Char?, prev2: Char?): Double {
            tempo *= kotlin.math.exp(random.nextGaussian() * 0.045)
            tempo += (1.0 - tempo) * 0.06
            tempo = min(1.4, max(0.74, tempo))

            var ms = when {
                c == '\n' -> logNormal(150.0, 0.30)

                prev == null || prev == '\n' -> logNormal(if (prev2 == '\n') 900.0 else 480.0, 0.40)

                prev == '.' && c.isLetter() -> logNormal(250.0, 0.35)

                isWord(prev) && isWord(c) -> {
                    var t = logNormal(80.0, 0.33)
                    val pair = "${prev!!.lowercaseChar()}${c.lowercaseChar()}"
                    if (pair in ROLLS) t *= 0.72
                    if (prev == c) t *= 0.8
                    t
                }

                isWord(c) -> logNormal(140.0, 0.38)

                c == ' ' -> logNormal(95.0, 0.30)

                c in SHIFTED -> logNormal(175.0, 0.33)

                else -> logNormal(130.0, 0.33)
            }
            if (c.isUpperCase()) ms *= 1.3
            if (isWord(c) && !isWord(prev) && random.nextDouble() < 0.05) ms += logNormal(650.0, 0.4)
            return min(2600.0, max(32.0, ms * tempo / speed))
        }
    }

    private class Slip(val c: Char?, val delay: Double)

    private fun planSlip(target: String, p: Int, rhythm: Rhythm): List<Slip>? {
        val c = target[p]
        if (!c.isLetter() || !isWord(target.getOrNull(p - 1))) return null
        val slips = ArrayList<Slip>()
        var typed: Int
        val kind = random.nextDouble()
        if (kind < 0.2 && target.getOrNull(p + 1)?.isLetter() == true && target[p + 1] != c) {
            slips.add(Slip(target[p + 1], logNormal(70.0, 0.25)))
            slips.add(Slip(c, logNormal(60.0, 0.25)))
            typed = 2
        } else if (kind < 0.3) {
            slips.add(Slip(c, logNormal(60.0, 0.2)))
            slips.add(Slip(c, logNormal(55.0, 0.2)))
            typed = 2
            slips.add(Slip(null, logNormal(330.0, 0.35)))
            return slips
        } else {
            val near = NEARBY[c.lowercaseChar()] ?: return null
            var wrong = near[random.nextInt(near.length)]
            if (c.isUpperCase()) wrong = wrong.uppercaseChar()
            slips.add(Slip(wrong, rhythm.delay(c, target.getOrNull(p - 1), target.getOrNull(p - 2))))
            typed = 1
            val more = when {
                random.nextDouble() < 0.45 -> 0
                random.nextDouble() < 0.65 -> 1
                else -> 2
            }
            for (i in 1..more) {
                val next = target.getOrNull(p + i) ?: break
                if (!isWord(next)) break
                slips.add(Slip(next, rhythm.delay(next, target[p + i - 1], target.getOrNull(p + i - 2))))
                typed++
            }
        }
        slips.add(Slip(null, logNormal(330.0, 0.35)))
        for (i in 1 until typed) slips.add(Slip(null, logNormal(85.0, 0.22)))
        return slips
    }

    private fun quillEditor(screen: QuillScreen): Any =
        QuillScreen::class.java.getDeclaredField("editor").also { it.isAccessible = true }.get(screen)

    private fun quillDocument(screen: QuillScreen): QuillDocument? {
        val editor = quillEditor(screen)
        val file = editor.javaClass.getDeclaredField("file").also { it.isAccessible = true }.get(editor) ?: return null
        return file.javaClass.getDeclaredField("document").also { it.isAccessible = true }.get(file) as QuillDocument
    }

    private fun quillSuggestion(screen: QuillScreen): String? {
        val editor = quillEditor(screen)
        val list = editor.javaClass.getDeclaredField("suggestions").also { it.isAccessible = true }.get(editor) as List<*>
        if (list.isEmpty()) return null
        val index = editor.javaClass.getDeclaredField("suggestion").also { it.isAccessible = true }.getInt(editor)
        return list[min(index, list.size - 1)] as? String
    }

    private class Typer(val target: String, speed: Double) : Step {
        val rhythm = Rhythm(speed)
        var nextAt = 0L
        var plan: ArrayDeque<Slip>? = null
        var slips = 0
        var lastSlipAt = -100
        var position = 0
        var lastText: String? = null
        var stuck = 0
        var tabs = 0

        val keyTimes = ArrayList<Long>()

        fun schedule(now: Long, ms: Double) {
            nextAt = now + (ms * 1e6).toLong()
        }

        override fun frame(now: Long): Boolean {
            if (nextAt == 0L) schedule(now, 350.0)
            if (now < nextAt) return false
            keyTimes.add(now)
            val screen = Minecraft.getInstance().screen
            val done = if (screen is QuillScreen) quill(screen, now) else terminal(now)
            if (done) report()
            return done
        }

        fun report() {
            val gaps = keyTimes.zipWithNext { a, b -> (b - a) / 1e6 }.filter { it < 1500 }
            if (gaps.isEmpty()) return
            val mean = gaps.average()
            val sd = kotlin.math.sqrt(gaps.map { (it - mean) * (it - mean) }.average())
            val sorted = gaps.sorted()
            val seconds = (keyTimes.last() - keyTimes.first()) / 1e9
            note(
                "typed ${target.length} chars in ${"%.1f".format(seconds)} s (${"%.1f".format(target.length / seconds)}/s), " +
                    "gap mean ${"%.0f".format(mean)} ms sd ${"%.0f".format(sd)} (cv ${"%.2f".format(sd / mean)}), " +
                    "p10 ${"%.0f".format(sorted[sorted.size / 10])} p50 ${"%.0f".format(sorted[sorted.size / 2])} " +
                    "p90 ${"%.0f".format(sorted[sorted.size * 9 / 10])}, slips $slips, tabs $tabs",
            )
        }

        fun playSlip(now: Long): Boolean {
            val keys = plan ?: return false
            val slip = keys.poll()
            if (slip == null) {
                plan = null
                return false
            }
            if (slip.c == null) press(GLFW.GLFW_KEY_BACKSPACE) else typeChar(slip.c)
            val next = keys.peek()
            if (next == null) {
                plan = null
                schedule(now, logNormal(130.0, 0.3))
            } else {
                schedule(now, next.delay)
            }
            return true
        }

        fun maybeSlip(now: Long, p: Int): Boolean {
            if (p < 12 || p - lastSlipAt < 35 || slips >= max(1, target.length / 45)) return false
            if (random.nextDouble() > 0.022) return false
            val planned = planSlip(target, p, rhythm) ?: return false
            slips++
            lastSlipAt = p
            plan = ArrayDeque(planned)
            schedule(now, 0.0)
            return playSlip(now)
        }

        fun terminal(now: Long): Boolean {
            if (playSlip(now)) return false
            if (position >= target.length) return true
            if (maybeSlip(now, position)) return false
            val c = target[position]
            if (c == '\n') press(GLFW.GLFW_KEY_ENTER) else typeChar(c)
            position++
            if (position >= target.length) return true
            schedule(now, rhythm.delay(target[position], c, target.getOrNull(position - 2)))
            return false
        }

        fun quill(screen: QuillScreen, now: Long): Boolean {
            if (playSlip(now)) return false
            val doc = quillDocument(screen) ?: return false
            val text = doc.getText()
            if (text == lastText) {
                if (++stuck > 12) {
                    note("type: the editor is not taking keys (focus?), stopped at ${text.length} of ${target.length} characters")
                    return true
                }
            } else {
                stuck = 0
            }
            lastText = text
            if (text == target) return true
            val cursor = doc.cursor()
            var offset = 0
            for (i in 0 until cursor.line()) offset += doc.line(i).length + 1
            offset += cursor.column()
            val prefix = text.substring(0, offset)
            val suffix = text.substring(offset)

            if (!target.startsWith(prefix)) {
                press(GLFW.GLFW_KEY_BACKSPACE)
                schedule(now, logNormal(90.0, 0.22))
                return false
            }

            val p = prefix.length
            if (p >= target.length) return true
            val c = target[p]
            val prev = target.getOrNull(p - 1)

            if (c == '\n') {
                if (quillSuggestion(screen) != null) {
                    press(GLFW.GLFW_KEY_ESCAPE)
                    schedule(now, logNormal(110.0, 0.25))
                    return false
                }
                val nextTarget = target.substring(p + 1).substringBefore('\n')
                if (suffix.startsWith("\n")) {
                    val nextDoc = suffix.substring(1).substringBefore('\n')
                    if (nextDoc.isNotBlank() && nextDoc == nextTarget) {
                        press(GLFW.GLFW_KEY_DOWN)
                        press(GLFW.GLFW_KEY_END)
                        schedule(now, rhythm.delay('x', '\n', c))
                        return false
                    }
                }
                press(GLFW.GLFW_KEY_ENTER)
                schedule(now, rhythm.delay(target.getOrElse(p + 1) { 'x' }, c, prev))
                return false
            }

            val suggestion = quillSuggestion(screen)
            if (suggestion != null && isWord(prev) && isWord(c)) {
                var start = p
                while (start > 0 && isWord(target[start - 1])) start--
                var end = p
                while (end < target.length && isWord(target[end])) end++
                val word = target.substring(start, end)
                if (suggestion == word && p - start >= 3 && end - p >= 4 && tabs < 3 && random.nextDouble() < 0.6) {
                    tabs++
                    press(GLFW.GLFW_KEY_TAB)
                    schedule(now, logNormal(160.0, 0.3))
                    return false
                }
            }

            if (maybeSlip(now, p)) return false

            typeChar(c)
            schedule(now, rhythm.delay(target.getOrElse(p + 1) { 'x' }, c, prev))
            return false
        }
    }

    private const val FPS = 60
    private var recording = false
    private var captureName = ""
    private var process: Process? = null
    private var writer: Thread? = null
    private var frameIndex = 0L
    private var virtualBase = 0L
    private var recWidth = 0
    private var recHeight = 0
    private var pbos = IntArray(0)
    private var pboIndex = 0
    private var pboPending = false
    private var cursorLog: java.io.BufferedWriter? = null
    private var keyLog: java.io.BufferedWriter? = null

    private fun logInput(kind: String) {
        val log = keyLog ?: return
        log.write("$frameIndex,$kind")
        log.newLine()
    }
    private var stillName: String? = null
    private val emptyFrame: java.nio.ByteBuffer = java.nio.ByteBuffer.allocateDirect(0)
    private val pool = java.util.concurrent.LinkedBlockingQueue<java.nio.ByteBuffer>()
    private val frames = java.util.concurrent.LinkedBlockingQueue<java.nio.ByteBuffer>(8)
    private var lastFrame = 0L
    private val frameTimes = ArrayList<Double>()

    private fun ffmpeg() = System.getProperty("cctrailer.ffmpeg", "ffmpeg")

    private fun clock(): Long = if (recording) virtualBase + frameIndex * 1_000_000_000L / FPS else System.nanoTime() + nanoOffset

    private var nanoOffset = 0L
    private var millisOffset = 0L
    private var virtualMillisBase = 0L
    private var lastMillis = 0L

    @JvmStatic
    fun timerMillis(real: Long): Long {
        if (!enabled) return real
        val t = if (recording) virtualMillisBase + frameIndex * 1000L / FPS else real + millisOffset
        lastMillis = max(lastMillis, t)
        return lastMillis
    }

    private fun startCapture(name: String) {
        stopCapture()
        val dir = dir ?: return
        val target = Minecraft.getInstance().mainRenderTarget
        recWidth = target.width
        recHeight = target.height
        val out = dir.resolve("captures/$name.mkv")
        Files.createDirectories(out.parent)
        val p = ProcessBuilder(
            ffmpeg(), "-hide_banner", "-y", "-f", "rawvideo", "-pix_fmt", "bgr0", "-s", "${recWidth}x$recHeight",
            "-framerate", "$FPS", "-i", "-", "-vf", "vflip,format=gbrp", "-c:v", "hevc_nvenc", "-preset", "p2",
            "-tune", "hq", "-rc", "vbr", "-cq", "14", "-b:v", "0", "-g", "$FPS", out.toString(),
        ).redirectErrorStream(true).redirectOutput(dir.resolve("captures/$name.log").toFile()).start()
        process = p

        val size = recWidth * recHeight * 4
        pool.clear()
        frames.clear()
        repeat(10) { pool.add(java.nio.ByteBuffer.allocateDirect(size)) }
        val channel = java.nio.channels.Channels.newChannel(java.io.BufferedOutputStream(p.outputStream, 1 shl 20))
        writer = Thread({
            try {
                while (true) {
                    val buffer = frames.take()
                    if (buffer === emptyFrame) break
                    while (buffer.hasRemaining()) channel.write(buffer)
                    buffer.clear()
                    pool.add(buffer)
                }
                channel.close()
            } catch (e: Exception) {
                LOG.error("Trailer frame writer failed", e)
            }
        }, "Trailer frame writer").also {
            it.isDaemon = true
            it.start()
        }

        pbos = IntArray(2) { org.lwjgl.opengl.GL15.glGenBuffers() }
        for (pbo in pbos) {
            org.lwjgl.opengl.GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER, pbo)
            org.lwjgl.opengl.GL15.glBufferData(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER, size.toLong(), org.lwjgl.opengl.GL15.GL_STREAM_READ)
        }
        org.lwjgl.opengl.GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER, 0)
        pboIndex = 0
        pboPending = false

        keyLog = Files.newBufferedWriter(dir.resolve("captures/$name.keys.csv"), StandardCharsets.UTF_8)
        cursorLog = Files.newBufferedWriter(dir.resolve("captures/$name.cursor.csv"), StandardCharsets.UTF_8)
        cursorLog!!.write("frame,x,y,visible\n")

        frameTimes.clear()
        lastFrame = 0L
        frameIndex = 0
        virtualBase = clock()
        virtualMillisBase = lastMillis
        captureName = name
        recording = true
        LOG.info("Recording {}", out)
    }

    private fun collect(pbo: Int) {
        val pack = org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER
        val size = recWidth * recHeight * 4
        org.lwjgl.opengl.GL15.glBindBuffer(pack, pbo)
        val mapped = org.lwjgl.opengl.GL15.glMapBuffer(pack, org.lwjgl.opengl.GL15.GL_READ_ONLY, size.toLong(), null)
        if (mapped != null) {
            val buffer = pool.take()
            buffer.clear()
            buffer.put(mapped)
            buffer.flip()
            frames.put(buffer)
        }
        org.lwjgl.opengl.GL15.glUnmapBuffer(pack)
        org.lwjgl.opengl.GL15.glBindBuffer(pack, 0)
    }

    @JvmStatic
    fun onFrameRendered() {
        if (!enabled) return
        val mc = Minecraft.getInstance()
        val name = stillName
        if (name != null) {
            stillName = null
            saveStill(name)
        }
        if (!recording) return
        val target = mc.mainRenderTarget
        if (target.width != recWidth || target.height != recHeight) {
            note("capture $captureName stopped: the window changed size")
            stopCapture()
            return
        }

        val now = System.nanoTime()
        if (lastFrame != 0L) frameTimes.add((now - lastFrame) / 1e6)
        lastFrame = now

        val previousRead = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER_BINDING)
        org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, target.frameBufferId)
        val current = pboIndex
        val pack = org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER
        org.lwjgl.opengl.GL15.glBindBuffer(pack, pbos[current])
        org.lwjgl.opengl.GL11.glPixelStorei(org.lwjgl.opengl.GL11.GL_PACK_ALIGNMENT, 4)
        org.lwjgl.opengl.GL11.glReadPixels(0, 0, recWidth, recHeight, org.lwjgl.opengl.GL12.GL_BGRA, org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE, 0L)
        org.lwjgl.opengl.GL15.glBindBuffer(pack, 0)
        org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, previousRead)

        if (pboPending) collect(pbos[1 - current])
        pboPending = true
        pboIndex = 1 - current

        val (x, y) = cursor()
        val visible = mc.screen != null && !mc.mouseHandler.isMouseGrabbed
        cursorLog?.write("$frameIndex,${"%.1f".format(x)},${"%.1f".format(y)},${if (visible) 1 else 0}\n")
        frameIndex++
    }

    private fun stopCapture() {
        if (!recording) return
        if (pboPending) collect(pbos[1 - pboIndex])
        pboPending = false
        val endNanos = clock()
        val endMillis = lastMillis
        recording = false
        nanoOffset = endNanos - System.nanoTime()
        millisOffset = endMillis - net.minecraft.Util.getMillis()
        frames.put(emptyFrame)
        writer?.join(20_000)
        writer = null
        org.lwjgl.opengl.GL15.glDeleteBuffers(pbos)
        pbos = IntArray(0)
        cursorLog?.close()
        cursorLog = null
        keyLog?.close()
        keyLog = null
        val p = process
        process = null
        if (p != null && !p.waitFor(30, java.util.concurrent.TimeUnit.SECONDS)) p.destroy()
        pool.clear()
        if (frameTimes.isNotEmpty()) {
            val sorted = frameTimes.sorted()
            val over = frameTimes.count { it > 20.0 }
            note("capture $captureName frames $frameIndex median ${"%.2f".format(sorted[sorted.size / 2])} ms p99 ${"%.2f".format(sorted[(sorted.size * 99) / 100])} ms worst ${"%.2f".format(sorted.last())} ms over20ms $over")
        }
    }

    private fun still(name: String) {
        stillName = name
    }

    private fun saveStill(name: String) {
        val dir = dir ?: return
        val target = Minecraft.getInstance().mainRenderTarget
        val w = target.width
        val h = target.height
        val buffer = java.nio.ByteBuffer.allocateDirect(w * h * 4)
        val previousRead = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER_BINDING)
        org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, target.frameBufferId)
        org.lwjgl.opengl.GL11.glPixelStorei(org.lwjgl.opengl.GL11.GL_PACK_ALIGNMENT, 4)
        org.lwjgl.opengl.GL11.glReadPixels(0, 0, w, h, org.lwjgl.opengl.GL12.GL_BGRA, org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE, buffer)
        org.lwjgl.opengl.GL30.glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, previousRead)
        val out = dir.resolve("stills/$name.png")
        Files.createDirectories(out.parent)
        val p = ProcessBuilder(
            ffmpeg(), "-hide_banner", "-y", "-f", "rawvideo", "-pix_fmt", "bgr0", "-s", "${w}x$h", "-i", "-",
            "-vf", "vflip", "-frames:v", "1", "-update", "1", out.toString(),
        ).redirectErrorStream(true).redirectOutput(dir.resolve("stills/$name.log").toFile()).start()
        Thread({
            java.nio.channels.Channels.newChannel(p.outputStream).use { ch -> while (buffer.hasRemaining()) ch.write(buffer) }
        }, "Trailer still").start()
    }
}
