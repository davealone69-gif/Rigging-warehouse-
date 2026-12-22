package com.example.ui.viewport

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import com.example.engine.Mat4
import com.example.engine.MeshBuilder
import com.example.engine.SolvedRigPose
import com.example.model.BoneGroup
import com.example.model.MeshPart
import com.example.model.RenderMode
import com.example.model.RiggedModel3D
import com.example.model.Vec3
import com.example.ui.theme.BoneCore
import com.example.ui.theme.BoneFaceBrow
import com.example.ui.theme.BoneFaceEye
import com.example.ui.theme.BoneFaceJaw
import com.example.ui.theme.BoneFaceMouth
import com.example.ui.theme.BoneHead
import com.example.ui.theme.BoneLeftArm
import com.example.ui.theme.BoneLeftLeg
import com.example.ui.theme.BoneRightArm
import com.example.ui.theme.BoneRightLeg
import com.example.ui.theme.BoneSpine
import com.example.ui.theme.BoneTail
import com.example.ui.theme.BoneWingLeft
import com.example.ui.theme.BoneWingRight
import com.example.ui.theme.RigAmber
import com.example.ui.theme.RigCoral
import com.example.ui.theme.RigCyan
import com.example.ui.theme.RigMint
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioVoid
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class CameraOrbitState(
    val yawDeg: Float = 24f,
    val pitchDeg: Float = 14f,
    val distance: Float = 3.8f,
    val targetY: Float = 0.92f
)

private data class ProjectedPoint(
    val x: Float,
    val y: Float,
    val depth: Float
)

private data class RenderTri(
    val p0: Offset,
    val p1: Offset,
    val p2: Offset,
    val depth: Float,
    val fillColor: Color,
    val strokeColor: Color?,
    val strokeWidth: Float
)

private data class ScreenJointHit(
    val jointId: String,
    val center: Offset,
    val depth: Float
)

@Composable
fun Viewport3DCanvas(
    model: RiggedModel3D,
    solvedPose: SolvedRigPose,
    renderMode: RenderMode,
    selectedJointId: String?,
    showSkeletonOverlay: Boolean,
    showGrid: Boolean,
    cameraState: CameraOrbitState,
    onOrbitChange: (yawDelta: Float, pitchDelta: Float, zoomFactor: Float) -> Unit,
    onDoubleTapReset: () -> Unit,
    onSelectJoint: (String) -> Unit,
    modifier: Modifier = Modifier,
    isCloseUpPortrait: Boolean = false
) {
    val haptics = LocalHapticFeedback.current
    val latestOnOrbit by rememberUpdatedState(onOrbitChange)
    val latestOnReset by rememberUpdatedState(onDoubleTapReset)
    val latestOnSelect by rememberUpdatedState(onSelectJoint)
    var lastProjectedJoints by remember { mutableStateOf<List<ScreenJointHit>>(emptyList()) }

    val reusableTris = remember { ArrayList<RenderTri>(1500) }
    val reusablePath = remember { Path() }
    val reusableBonePath = remember { Path() }
    val keyLight = remember { Vec3(0.55f, 0.78f, 0.65f).normalized() }
    val fillLight = remember { Vec3(-0.72f, 0.35f, 0.28f).normalized() }
    val rimLight = remember { Vec3(-0.15f, 0.45f, -0.88f).normalized() }
    val gizmoLabelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 22f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }

    val bgBrush = remember {
        Brush.verticalGradient(
            colors = listOf(Color(0xFF0A1424), StudioSurface, StudioVoid)
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(bgBrush)
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val yawDelta = -pan.x * 0.42f
                    val pitchDelta = pan.y * 0.36f
                    latestOnOrbit(yawDelta, pitchDelta, zoom)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        latestOnReset()
                    },
                    onTap = { tapOffset ->
                        var bestId: String? = null
                        var bestScore = Float.POSITIVE_INFINITY
                        val hitRadiusPx = 56f
                        for (hit in lastProjectedJoints) {
                            val dx = hit.center.x - tapOffset.x
                            val dy = hit.center.y - tapOffset.y
                            val dist = sqrt(dx * dx + dy * dy)
                            if (dist < hitRadiusPx) {
                                // Slight preference for closer joint to camera when overlapping
                                val score = dist + hit.depth * 1.5f
                                if (score < bestScore) {
                                    bestScore = score
                                    bestId = hit.jointId
                                }
                            }
                        }
                        if (bestId != null) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnSelect(bestId)
                        }
                    }
                )
            }
    ) {
        val w = size.width
        val h = size.height
        val focal = min(w, h) * if (isCloseUpPortrait) 1.12f else 0.96f
        val cx = w * 0.5f
        val cy = h * if (isCloseUpPortrait) 0.53f else 0.52f

        val yawRad = (cameraState.yawDeg * PI / 180.0).toFloat()
        val pitchRad = (cameraState.pitchDeg * PI / 180.0).toFloat()
        val cosY = cos(yawRad); val sinY = sin(yawRad)
        val cosP = cos(pitchRad); val sinP = sin(pitchRad)
        val target = Vec3(0f, cameraState.targetY, 0f)

        val camDir = Vec3(
            sinY * cosP,
            sinP,
            cosY * cosP
        ).normalized()
        val camPos = target + camDir * cameraState.distance

        fun worldToCamera(p: Vec3): Vec3 {
            val rel = p - target
            // Rotate by -yaw around Y
            val x1 = rel.x * cosY - rel.z * sinY
            val z1 = rel.x * sinY + rel.z * cosY
            // Rotate by pitch around X
            val y2 = rel.y * cosP - z1 * sinP
            val z2 = rel.y * sinP + z1 * cosP
            return Vec3(x1, y2, cameraState.distance - z2)
        }

        fun project(p: Vec3): ProjectedPoint? {
            val c = worldToCamera(p)
            if (c.z <= 0.25f) return null
            val scale = focal / c.z
            return ProjectedPoint(
                x = cx + c.x * scale,
                y = cy - c.y * scale,
                depth = c.z
            )
        }

        // 0. Atmospheric studio spotlight halo (shifts subtly crimson during beast transformation)
        val crimsonFactor = solvedPose.vampireTransform?.let {
            max(it.eyeGlow * 0.55f, it.skinCrimsonGrowth)
        } ?: 0f
        val haloColor = if (crimsonFactor > 0.05f) {
            Color(
                red = RigCyan.red * (1f - crimsonFactor) + 0.88f * crimsonFactor,
                green = RigCyan.green * (1f - crimsonFactor) + 0.14f * crimsonFactor,
                blue = RigCyan.blue * (1f - crimsonFactor) + 0.22f * crimsonFactor,
                alpha = 0.14f + crimsonFactor * 0.12f
            )
        } else {
            RigCyan.copy(alpha = 0.09f)
        }
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(haloColor, Color.Transparent),
                center = Offset(cx, cy * 0.92f),
                radius = max(w, h) * 0.52f
            ),
            radius = max(w, h) * 0.52f,
            center = Offset(cx, cy * 0.92f)
        )

        // 1. Ground perspective studio grid & soft radial contact shadow
        if (showGrid) {
            drawStudioGrid(::project)
            drawGroundContactShadow(reusablePath, ::project, isCloseUpPortrait)
        }

        // 2. Render 3D volumetric mesh triangles (unless Skeleton-only mode)
        if (renderMode != RenderMode.SKELETON) {
            reusableTris.clear()
            val trianglesToDraw = reusableTris

            for (part in model.meshParts) {
                val jointMat = solvedPose.jointWorldMatrices[part.jointId] ?: continue
                val effOffset = solvedPose.meshOffsetOverrides[part.id] ?: part.offset
                val effScale = solvedPose.meshScaleOverrides[part.id] ?: part.scale
                val effHex = solvedPose.meshColorOverrides[part.id] ?: part.colorHex
                val emissive = solvedPose.meshEmissiveOverrides[part.id] ?: 0f
                val partMat = jointMat * Mat4.trs(effOffset, part.rotationDeg, effScale * 0.5f)
                val mesh = MeshBuilder.unitMeshFor(part.shapeType)
                val baseColor = when (renderMode) {
                    RenderMode.WEIGHTS -> weightHeatColor(part, selectedJointId)
                    else -> parseSafeColor(effHex)
                }

                val transformedVerts = Array<Vec3>(mesh.vertices.size) { i ->
                    partMat.transformPoint(mesh.vertices[i])
                }
                val projectedVerts = Array<ProjectedPoint?>(transformedVerts.size) { i ->
                    project(transformedVerts[i])
                }

                for (tri in mesh.triangles) {
                    val i0 = tri[0]; val i1 = tri[1]; val i2 = tri[2]
                    val p0 = projectedVerts[i0] ?: continue
                    val p1 = projectedVerts[i1] ?: continue
                    val p2 = projectedVerts[i2] ?: continue

                    val v0 = transformedVerts[i0]
                    val v1 = transformedVerts[i1]
                    val v2 = transformedVerts[i2]
                    val e1 = v1 - v0
                    val e2 = v2 - v0
                    val normal = e1.cross(e2).normalized()
                    val centroid = (v0 + v1 + v2) * (1f / 3f)
                    val viewDir = (camPos - centroid).normalized()

                    val isFrontFacing = normal.dot(viewDir) >= -0.08f
                    if (renderMode == RenderMode.SHADED || renderMode == RenderMode.WEIGHTS) {
                        if (!isFrontFacing) continue
                    }

                    val depth = (p0.depth + p1.depth + p2.depth) / 3f
                    val ndlKey = max(0f, normal.dot(keyLight))
                    val ndlFill = max(0f, normal.dot(fillLight))
                    val ndlRim = max(0f, (1f - max(0f, normal.dot(viewDir))).pow(2.4f) * max(0f, normal.dot(rimLight) + 0.35f))

                    val halfVec = (keyLight + viewDir).normalized()
                    val shininess = (6f + (1f - part.roughness) * 28f)
                    val spec = max(0f, normal.dot(halfVec)).pow(shininess) * (0.15f + part.metallic * 0.55f)

                    val (fillCol, strokeCol, strokeW) = when (renderMode) {
                        RenderMode.SHADED -> {
                            val lit = shadeColor(
                                base = baseColor,
                                key = ndlKey,
                                fill = ndlFill,
                                rim = ndlRim,
                                spec = spec,
                                metallic = part.metallic,
                                rimTint = if (crimsonFactor > 0.15f) RigCoral else RigCyan
                            )
                            val finalCol = if (emissive > 0.01f) {
                                Color(
                                    red = (lit.red * (1f - emissive * 0.6f) + baseColor.red * emissive).coerceIn(0f, 1f),
                                    green = (lit.green * (1f - emissive * 0.6f) + baseColor.green * emissive * 0.35f).coerceIn(0f, 1f),
                                    blue = (lit.blue * (1f - emissive * 0.6f) + baseColor.blue * emissive * 0.35f).coerceIn(0f, 1f),
                                    alpha = 1f
                                )
                            } else lit
                            Triple(finalCol, finalCol.copy(alpha = 0.14f), 0.5f)
                        }
                        RenderMode.WIREFRAME -> {
                            val wireBg = Color(0xFF0E1D2F).copy(alpha = 0.34f)
                            val edgeCol = RigCyan.copy(alpha = if (isFrontFacing) 0.78f else 0.16f)
                            Triple(wireBg, edgeCol, if (isFrontFacing) 1.05f else 0.55f)
                        }
                        RenderMode.X_RAY -> {
                            val lit = shadeColor(baseColor, ndlKey, ndlFill, ndlRim, spec * 0.5f, 0.2f)
                            Triple(lit.copy(alpha = 0.22f), RigCyan.copy(alpha = 0.26f), 0.55f)
                        }
                        RenderMode.WEIGHTS -> {
                            val lit = shadeColor(baseColor, ndlKey * 0.85f + 0.18f, ndlFill * 0.4f, ndlRim * 0.3f, 0.08f, 0.1f)
                            Triple(lit, Color.Black.copy(alpha = 0.22f), 0.65f)
                        }
                        RenderMode.SKELETON -> Triple(Color.Transparent, null, 0f)
                    }

                    trianglesToDraw.add(
                        RenderTri(
                            p0 = Offset(p0.x, p0.y),
                            p1 = Offset(p1.x, p1.y),
                            p2 = Offset(p2.x, p2.y),
                            depth = depth,
                            fillColor = fillCol,
                            strokeColor = strokeCol,
                            strokeWidth = strokeW
                        )
                    )
                }
            }

            // Painter's algorithm: farthest triangles first
            trianglesToDraw.sortByDescending { it.depth }
            val path = reusablePath
            for (t in trianglesToDraw) {
                path.reset()
                path.moveTo(t.p0.x, t.p0.y)
                path.lineTo(t.p1.x, t.p1.y)
                path.lineTo(t.p2.x, t.p2.y)
                path.close()
                if (t.fillColor.alpha > 0.01f) {
                    drawPath(path = path, color = t.fillColor)
                }
                if (t.strokeColor != null && t.strokeWidth > 0f) {
                    drawPath(
                        path = path,
                        color = t.strokeColor,
                        style = Stroke(width = t.strokeWidth, join = StrokeJoin.Round)
                    )
                }
            }
        }

        // 3. Draw hierarchical skeleton bones & interactive joints
        val shouldDrawBones = showSkeletonOverlay ||
            renderMode == RenderMode.SKELETON ||
            renderMode == RenderMode.X_RAY ||
            renderMode == RenderMode.WIREFRAME

        val projectedJointHits = ArrayList<ScreenJointHit>(model.joints.size)
        val jointScreenMap = HashMap<String, ProjectedPoint>(model.joints.size)
        for (joint in model.joints) {
            val wp = solvedPose.jointWorldPositions[joint.id] ?: continue
            val pp = project(wp) ?: continue
            jointScreenMap[joint.id] = pp
            projectedJointHits.add(ScreenJointHit(joint.id, Offset(pp.x, pp.y), pp.depth))
        }
        lastProjectedJoints = projectedJointHits

        if (shouldDrawBones) {
            // Draw bone edges back-to-front using octahedral DCC bone shapes
            val boneEdges = model.joints.mapNotNull { child ->
                val parentId = child.parentId ?: return@mapNotNull null
                val parentPos = solvedPose.jointWorldPositions[parentId] ?: return@mapNotNull null
                val childPos = solvedPose.jointWorldPositions[child.id] ?: return@mapNotNull null
                val parentProj = jointScreenMap[parentId] ?: return@mapNotNull null
                val childProj = jointScreenMap[child.id] ?: return@mapNotNull null
                Triple(child, parentPos to childPos, parentProj to childProj)
            }.sortedByDescending { (_, _, projPair) -> (projPair.first.depth + projPair.second.depth) * 0.5f }

            for ((child, worldPair, projPair) in boneEdges) {
                val (pWorld, cWorld) = worldPair
                val (pProj, cProj) = projPair
                val isSelectedEdge = child.id == selectedJointId || child.parentId == selectedJointId
                val boneColor = if (isSelectedEdge) RigAmber else boneGroupColor(child.boneGroup)
                val alpha = if (renderMode == RenderMode.SKELETON || renderMode == RenderMode.X_RAY) 0.96f else 0.85f
                drawOctahedralBone(
                    bonePath = reusableBonePath,
                    start = Offset(pProj.x, pProj.y),
                    end = Offset(cProj.x, cProj.y),
                    boneLengthWorld = (cWorld - pWorld).length(),
                    color = boneColor.copy(alpha = alpha),
                    highlight = isSelectedEdge
                )
            }

            // Draw joint nodes back-to-front
            val sortedJoints = model.joints.mapNotNull { j ->
                val pp = jointScreenMap[j.id] ?: return@mapNotNull null
                j to pp
            }.sortedByDescending { it.second.depth }

            for ((joint, pp) in sortedJoints) {
                val isSelected = joint.id == selectedJointId
                val isRoot = joint.parentId == null
                val center = Offset(pp.x, pp.y)
                val baseColor = if (isSelected) RigAmber else boneGroupColor(joint.boneGroup)
                val denseRigScale = if (model.joints.size >= 40) 0.62f else 1f
                val nodeRadius = (if (isSelected) 9.5f else if (isRoot) 7.5f else 5.8f) * denseRigScale * (3.6f / pp.depth).coerceIn(0.65f, 1.35f)

                if (isSelected) {
                    drawCircle(color = RigAmber.copy(alpha = 0.25f), radius = nodeRadius * 2.1f, center = center)
                    drawCircle(color = RigAmber.copy(alpha = 0.55f), radius = nodeRadius * 1.45f, center = center, style = Stroke(width = 2f))
                }
                drawCircle(color = Color(0xFF0A111D), radius = nodeRadius + 1.8f, center = center)
                drawCircle(color = baseColor, radius = nodeRadius, center = center)
                drawCircle(color = Color.White.copy(alpha = 0.72f), radius = nodeRadius * 0.34f, center = center + Offset(-nodeRadius * 0.24f, -nodeRadius * 0.24f))
            }
        }

        // 4. Corner XYZ Orientation Gizmo with crisp axis labels
        drawAxisGizmo(cosY, sinY, cosP, sinP, gizmoLabelPaint)
    }
}

private fun DrawScope.drawStudioGrid(project: (Vec3) -> ProjectedPoint?) {
    val gridExtent = 2.4f
    val step = 0.4f
    val steps = (gridExtent / step).toInt()
    for (i in -steps..steps) {
        val pos = i * step
        val isAxis = i == 0
        val color = when {
            isAxis -> RigCyan.copy(alpha = 0.36f)
            else -> Color(0xFF28415F).copy(alpha = 0.35f)
        }
        val strokeW = if (isAxis) 1.8f else 1f

        val a1 = project(Vec3(pos, 0f, -gridExtent))
        val b1 = project(Vec3(pos, 0f, gridExtent))
        if (a1 != null && b1 != null) {
            drawLine(color = color, start = Offset(a1.x, a1.y), end = Offset(b1.x, b1.y), strokeWidth = strokeW)
        }

        val a2 = project(Vec3(-gridExtent, 0f, pos))
        val b2 = project(Vec3(gridExtent, 0f, pos))
        if (a2 != null && b2 != null) {
            drawLine(color = color, start = Offset(a2.x, a2.y), end = Offset(b2.x, b2.y), strokeWidth = strokeW)
        }
    }

    // Subtle ground contact ring
    val ringSegments = 32
    val ringR = 0.85f
    var prev: ProjectedPoint? = null
    for (i in 0..ringSegments) {
        val a = 2.0 * PI * i / ringSegments
        val cur = project(Vec3(cos(a).toFloat() * ringR, 0.002f, sin(a).toFloat() * ringR))
        if (prev != null && cur != null) {
            drawLine(
                color = RigCyan.copy(alpha = 0.2f),
                start = Offset(prev.x, prev.y),
                end = Offset(cur.x, cur.y),
                strokeWidth = 1.4f
            )
        }
        prev = cur
    }
}

private fun DrawScope.drawGroundContactShadow(
    path: Path,
    project: (Vec3) -> ProjectedPoint?,
    isCloseUpPortrait: Boolean
) {
    val radii = if (isCloseUpPortrait) floatArrayOf(0.45f, 0.28f) else floatArrayOf(0.72f, 0.48f, 0.26f)
    val alphas = if (isCloseUpPortrait) floatArrayOf(0.14f, 0.24f) else floatArrayOf(0.12f, 0.22f, 0.34f)
    val segs = 28
    for (ringIdx in radii.indices) {
        val r = radii[ringIdx]
        path.reset()
        var started = false
        for (i in 0..segs) {
            val a = 2.0 * PI * i / segs
            val pt = project(Vec3(cos(a).toFloat() * r, 0.001f, sin(a).toFloat() * r * 0.85f)) ?: continue
            if (!started) {
                path.moveTo(pt.x, pt.y)
                started = true
            } else {
                path.lineTo(pt.x, pt.y)
            }
        }
        if (started) {
            path.close()
            drawPath(path = path, color = Color.Black.copy(alpha = alphas[ringIdx]))
        }
    }
}

private fun DrawScope.drawOctahedralBone(
    bonePath: Path,
    start: Offset,
    end: Offset,
    boneLengthWorld: Float,
    color: Color,
    highlight: Boolean
) {
    val dx = end.x - start.x
    val dy = end.y - start.y
    val lenPx = sqrt(dx * dx + dy * dy)
    if (lenPx < 4f) {
        drawLine(color = color, start = start, end = end, strokeWidth = 3f, cap = StrokeCap.Round)
        return
    }
    val nx = -dy / lenPx
    val ny = dx / lenPx
    val midFrac = 0.22f
    val mx = start.x + dx * midFrac
    val my = start.y + dy * midFrac
    val widthPx = (lenPx * 0.14f).coerceIn(4.5f, (boneLengthWorld * 38f).coerceIn(6f, 15f))

    bonePath.reset()
    bonePath.moveTo(start.x, start.y)
    bonePath.lineTo(mx + nx * widthPx, my + ny * widthPx)
    bonePath.lineTo(end.x, end.y)
    bonePath.lineTo(mx - nx * widthPx, my - ny * widthPx)
    bonePath.close()
    drawPath(path = bonePath, color = color.copy(alpha = if (highlight) 0.55f else 0.34f))
    drawPath(
        path = bonePath,
        color = color,
        style = Stroke(width = if (highlight) 2.2f else 1.5f, join = StrokeJoin.Round)
    )
}

private fun DrawScope.drawAxisGizmo(
    cosY: Float,
    sinY: Float,
    cosP: Float,
    sinP: Float,
    labelPaint: Paint
) {
    val origin = Offset(62f, size.height - 66f)
    val arm = 30f
    fun projAxis(v: Vec3): Offset {
        val x1 = v.x * cosY - v.z * sinY
        val z1 = v.x * sinY + v.z * cosY
        val y2 = v.y * cosP - z1 * sinP
        return Offset(origin.x + x1 * arm, origin.y - y2 * arm)
    }

    val axes = listOf(
        Triple("X", Vec3(1f, 0f, 0f), RigCoral),
        Triple("Y", Vec3(0f, 1f, 0f), RigMint),
        Triple("Z", Vec3(0f, 0f, 1f), RigCyan)
    )
    drawCircle(color = Color(0xFF0A111D).copy(alpha = 0.72f), radius = arm + 18f, center = origin)
    drawCircle(color = Color(0xFF28415F).copy(alpha = 0.65f), radius = arm + 18f, center = origin, style = Stroke(1f))
    for ((label, dir, col) in axes) {
        val end = projAxis(dir)
        val labelPos = Offset(
            origin.x + (end.x - origin.x) * 1.38f,
            origin.y + (end.y - origin.y) * 1.38f + 7f
        )
        drawLine(color = col, start = origin, end = end, strokeWidth = 2.6f, cap = StrokeCap.Round)
        drawCircle(color = col, radius = 3.6f, center = end)
        drawIntoCanvas { canvas ->
            labelPaint.color = col.toArgb()
            canvas.nativeCanvas.drawText(label, labelPos.x, labelPos.y, labelPaint)
        }
    }
    drawCircle(color = Color.White, radius = 2.6f, center = origin)
}

private fun shadeColor(
    base: Color,
    key: Float,
    fill: Float,
    rim: Float,
    spec: Float,
    metallic: Float,
    rimTint: Color = RigCyan
): Color {
    val ambient = 0.24f
    val diff = ambient + key * (0.72f - metallic * 0.14f) + fill * 0.28f
    val r = (base.red * diff + rimTint.red * rim * 0.28f + spec * (0.7f + base.red * 0.3f)).coerceIn(0f, 1f)
    val g = (base.green * diff + rimTint.green * rim * 0.34f + spec * (0.75f + base.green * 0.25f)).coerceIn(0f, 1f)
    val b = (base.blue * diff + rimTint.blue * rim * 0.42f + spec * (0.85f + base.blue * 0.15f)).coerceIn(0f, 1f)
    return Color(r, g, b, 1f)
}

private fun weightHeatColor(part: MeshPart, selectedJointId: String?): Color {
    if (selectedJointId == null) return Color(0xFF2563EB)
    val weight = if (part.jointId == selectedJointId) {
        val secSum = part.secondaryWeights.sumOf { it.weight.toDouble() }.toFloat()
        (1f - secSum).coerceIn(0.45f, 1f)
    } else {
        part.secondaryWeights.firstOrNull { it.jointId == selectedJointId }?.weight ?: 0f
    }
    return when {
        weight >= 0.7f -> Color(0xFFEF4444) // Red high weight
        weight >= 0.35f -> Color(0xFFF59E0B) // Amber medium-high
        weight >= 0.12f -> Color(0xFF22C55E) // Green transition
        weight > 0.01f -> Color(0xFF06B6D4) // Cyan light blend
        else -> Color(0xFF1E3A8A) // Deep blue uninfluenced
    }
}

fun boneGroupColor(group: BoneGroup): Color = when (group) {
    BoneGroup.CORE -> BoneCore
    BoneGroup.SPINE -> BoneSpine
    BoneGroup.HEAD -> BoneHead
    BoneGroup.LEFT_ARM -> BoneLeftArm
    BoneGroup.RIGHT_ARM -> BoneRightArm
    BoneGroup.LEFT_LEG -> BoneLeftLeg
    BoneGroup.RIGHT_LEG -> BoneRightLeg
    BoneGroup.TAIL -> BoneTail
    BoneGroup.WING_LEFT -> BoneWingLeft
    BoneGroup.WING_RIGHT -> BoneWingRight
    BoneGroup.FACE_EYE -> BoneFaceEye
    BoneGroup.FACE_BROW -> BoneFaceBrow
    BoneGroup.FACE_MOUTH -> BoneFaceMouth
    BoneGroup.FACE_JAW -> BoneFaceJaw
}

private fun parseSafeColor(hex: String): Color {
    return try {
        val clean = hex.trim().removePrefix("#")
        val value = clean.toLong(16).toInt()
        Color(0xFF000000.toInt() or value).let {
            if (it.luminance() < 0.015f) Color(0xFF1E293B) else it
        }
    } catch (_: Exception) {
        Color(0xFF94A3B8)
    }
}
