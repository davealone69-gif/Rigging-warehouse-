package com.example.engine

import com.example.model.MeshPart
import com.example.model.MeshShapeType
import com.example.model.PosePreset
import com.example.model.RiggedModel3D
import com.example.model.Vec3
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class LocalMesh(
    val vertices: List<Vec3>,
    val triangles: List<IntArray>
)

data class ModelStats(
    val vertexCount: Int,
    val triangleCount: Int,
    val meshPartCount: Int,
    val jointCount: Int,
    val boneEdgeCount: Int,
    val heightUnits: Float,
    val totalBoneLength: Float
)

object MeshBuilder {

    private val shapeCache = HashMap<MeshShapeType, LocalMesh>()

    fun unitMeshFor(type: MeshShapeType): LocalMesh {
        return shapeCache.getOrPut(type) {
            when (type) {
                MeshShapeType.BOX -> buildBoxMesh()
                MeshShapeType.SPHERE -> buildUvSphere(stacks = 6, slices = 10)
                MeshShapeType.ELLIPSOID -> buildUvSphere(stacks = 7, slices = 12)
                MeshShapeType.CAPSULE -> buildCapsuleMesh(rings = 3, slices = 10)
                MeshShapeType.TAPERED_CYLINDER -> buildTaperedCylinder(slices = 10, topScale = 0.7f, bottomScale = 1.0f)
                MeshShapeType.CONICAL -> buildConeMesh(slices = 10)
            }
        }
    }

    fun computeStats(model: RiggedModel3D): ModelStats {
        var verts = 0
        var tris = 0
        for (part in model.meshParts) {
            val mesh = unitMeshFor(part.shapeType)
            verts += mesh.vertices.size
            tris += mesh.triangles.size
        }

        val restPose = RigFkSolver.solve(model, emptyMap(), PosePreset.T_POSE, 0f)
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var boneEdges = 0
        var boneLengthSum = 0f

        for (joint in model.joints) {
            val pos = restPose.jointWorldPositions[joint.id] ?: continue
            minY = minOf(minY, pos.y)
            maxY = maxOf(maxY, pos.y)
            val parentId = joint.parentId
            if (parentId != null) {
                val parentPos = restPose.jointWorldPositions[parentId]
                if (parentPos != null) {
                    boneEdges++
                    boneLengthSum += (pos - parentPos).length()
                }
            }
        }

        val height = if (maxY > minY && minY.isFinite() && maxY.isFinite()) maxY - minY else 0f
        return ModelStats(
            vertexCount = verts,
            triangleCount = tris,
            meshPartCount = model.meshParts.size,
            jointCount = model.joints.size,
            boneEdgeCount = boneEdges,
            heightUnits = height,
            totalBoneLength = boneLengthSum
        )
    }

    fun exportToWavefrontObj(
        model: RiggedModel3D,
        pose: SolvedRigPose
    ): String {
        val sb = StringBuilder()
        sb.appendLine("# RigForge 3D Export (Wavefront OBJ)")
        sb.appendLine("# Model: ${model.title}")
        sb.appendLine("# Category: ${model.category}")
        sb.appendLine("# Joints: ${model.joints.size}, Mesh Parts: ${model.meshParts.size}")
        sb.appendLine()

        var vertexOffset = 1
        for (part in model.meshParts) {
            val jointMat = pose.jointWorldMatrices[part.jointId] ?: Mat4.identity()
            val partMat = jointMat * Mat4.trs(part.offset, part.rotationDeg, part.scale * 0.5f)
            val mesh = unitMeshFor(part.shapeType)
            val safeName = part.name.replace(Regex("[^a-zA-Z0-9_]+"), "_")

            sb.appendLine("o $safeName")
            sb.appendLine("# bone_joint ${part.jointId} color ${part.colorHex}")
            for (v in mesh.vertices) {
                val w = partMat.transformPoint(v)
                sb.appendLine(
                    String.format(Locale.US, "v %.4f %.4f %.4f", w.x, w.y, w.z)
                )
            }
            for (tri in mesh.triangles) {
                val i0 = vertexOffset + tri[0]
                val i1 = vertexOffset + tri[1]
                val i2 = vertexOffset + tri[2]
                sb.appendLine("f $i0 $i1 $i2")
            }
            sb.appendLine()
            vertexOffset += mesh.vertices.size
        }
        return sb.toString()
    }

    private fun buildBoxMesh(): LocalMesh {
        val v = listOf(
            Vec3(-1f, -1f, -1f), Vec3(1f, -1f, -1f), Vec3(1f, 1f, -1f), Vec3(-1f, 1f, -1f),
            Vec3(-1f, -1f, 1f), Vec3(1f, -1f, 1f), Vec3(1f, 1f, 1f), Vec3(-1f, 1f, 1f)
        )
        val t = listOf(
            // Front (+Z)
            intArrayOf(4, 5, 6), intArrayOf(4, 6, 7),
            // Back (-Z)
            intArrayOf(1, 0, 3), intArrayOf(1, 3, 2),
            // Right (+X)
            intArrayOf(5, 1, 2), intArrayOf(5, 2, 6),
            // Left (-X)
            intArrayOf(0, 4, 7), intArrayOf(0, 7, 3),
            // Top (+Y)
            intArrayOf(7, 6, 2), intArrayOf(7, 2, 3),
            // Bottom (-Y)
            intArrayOf(0, 1, 5), intArrayOf(0, 5, 4)
        )
        return LocalMesh(v, t)
    }

    private fun buildUvSphere(stacks: Int, slices: Int): LocalMesh {
        val verts = ArrayList<Vec3>()
        val tris = ArrayList<IntArray>()

        // North pole
        verts.add(Vec3(0f, 1f, 0f))
        // Rings
        for (i in 1 until stacks) {
            val phi = PI * i / stacks
            val sinP = sin(phi).toFloat()
            val cosP = cos(phi).toFloat()
            for (j in 0 until slices) {
                val theta = 2.0 * PI * j / slices
                val x = sinP * cos(theta).toFloat()
                val z = sinP * sin(theta).toFloat()
                verts.add(Vec3(x, cosP, z))
            }
        }
        // South pole
        val southIdx = verts.size
        verts.add(Vec3(0f, -1f, 0f))

        // Top cap
        for (j in 0 until slices) {
            val next = (j + 1) % slices
            tris.add(intArrayOf(0, 1 + next, 1 + j))
        }
        // Body quads
        for (i in 0 until stacks - 2) {
            val rowA = 1 + i * slices
            val rowB = rowA + slices
            for (j in 0 until slices) {
                val next = (j + 1) % slices
                tris.add(intArrayOf(rowA + j, rowA + next, rowB + j))
                tris.add(intArrayOf(rowA + next, rowB + next, rowB + j))
            }
        }
        // Bottom cap
        val lastRow = 1 + (stacks - 2) * slices
        for (j in 0 until slices) {
            val next = (j + 1) % slices
            tris.add(intArrayOf(southIdx, lastRow + j, lastRow + next))
        }
        return LocalMesh(verts, tris)
    }

    private fun buildCapsuleMesh(rings: Int, slices: Int): LocalMesh {
        val verts = ArrayList<Vec3>()
        val tris = ArrayList<IntArray>()
        val capR = 0.55f
        val halfCyl = 0.45f

        val profile = ArrayList<Pair<Float, Float>>() // (y, radius)
        // Top hemisphere
        for (i in 1..rings) {
            val phi = (PI * 0.5) * i / (rings + 1)
            val y = halfCyl + cos(phi).toFloat() * capR
            val r = sin(phi).toFloat() * capR
            profile.add(y to r)
        }
        // Bottom hemisphere
        for (i in 1..rings) {
            val phi = (PI * 0.5) * (rings + 1 - i) / (rings + 1)
            val y = -halfCyl - cos(phi).toFloat() * capR
            val r = sin(phi).toFloat() * capR
            profile.add(y to r)
        }

        verts.add(Vec3(0f, halfCyl + capR, 0f)) // North
        for ((y, r) in profile) {
            for (j in 0 until slices) {
                val theta = 2.0 * PI * j / slices
                verts.add(Vec3(cos(theta).toFloat() * r, y, sin(theta).toFloat() * r))
            }
        }
        val southIdx = verts.size
        verts.add(Vec3(0f, -halfCyl - capR, 0f))

        for (j in 0 until slices) {
            val next = (j + 1) % slices
            tris.add(intArrayOf(0, 1 + next, 1 + j))
        }
        val numRings = profile.size
        for (i in 0 until numRings - 1) {
            val rowA = 1 + i * slices
            val rowB = rowA + slices
            for (j in 0 until slices) {
                val next = (j + 1) % slices
                tris.add(intArrayOf(rowA + j, rowA + next, rowB + j))
                tris.add(intArrayOf(rowA + next, rowB + next, rowB + j))
            }
        }
        val lastRow = 1 + (numRings - 1) * slices
        for (j in 0 until slices) {
            val next = (j + 1) % slices
            tris.add(intArrayOf(southIdx, lastRow + j, lastRow + next))
        }
        return LocalMesh(verts, tris)
    }

    private fun buildTaperedCylinder(slices: Int, topScale: Float, bottomScale: Float): LocalMesh {
        val verts = ArrayList<Vec3>()
        val tris = ArrayList<IntArray>()

        val topCenter = 0
        verts.add(Vec3(0f, 1f, 0f))
        val bottomCenter = 1
        verts.add(Vec3(0f, -1f, 0f))

        val topRingStart = 2
        for (j in 0 until slices) {
            val theta = 2.0 * PI * j / slices
            verts.add(Vec3(cos(theta).toFloat() * topScale, 1f, sin(theta).toFloat() * topScale))
        }
        val bottomRingStart = topRingStart + slices
        for (j in 0 until slices) {
            val theta = 2.0 * PI * j / slices
            verts.add(Vec3(cos(theta).toFloat() * bottomScale, -1f, sin(theta).toFloat() * bottomScale))
        }

        for (j in 0 until slices) {
            val next = (j + 1) % slices
            // Top cap
            tris.add(intArrayOf(topCenter, topRingStart + next, topRingStart + j))
            // Bottom cap
            tris.add(intArrayOf(bottomCenter, bottomRingStart + j, bottomRingStart + next))
            // Side
            tris.add(intArrayOf(topRingStart + j, topRingStart + next, bottomRingStart + j))
            tris.add(intArrayOf(topRingStart + next, bottomRingStart + next, bottomRingStart + j))
        }
        return LocalMesh(verts, tris)
    }

    private fun buildConeMesh(slices: Int): LocalMesh {
        val verts = ArrayList<Vec3>()
        val tris = ArrayList<IntArray>()

        verts.add(Vec3(0f, 1f, 0f)) // Apex
        verts.add(Vec3(0f, -1f, 0f)) // Base center

        val ringStart = 2
        for (j in 0 until slices) {
            val theta = 2.0 * PI * j / slices
            verts.add(Vec3(cos(theta).toFloat(), -1f, sin(theta).toFloat()))
        }

        for (j in 0 until slices) {
            val next = (j + 1) % slices
            tris.add(intArrayOf(0, ringStart + next, ringStart + j))
            tris.add(intArrayOf(1, ringStart + j, ringStart + next))
        }
        return LocalMesh(verts, tris)
    }
}
