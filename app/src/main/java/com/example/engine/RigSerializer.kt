package com.example.engine

import com.example.model.BoneGroup
import com.example.model.MeshPart
import com.example.model.MeshShapeType
import com.example.model.RigJoint
import com.example.model.RiggedModel3D
import com.example.model.SkinWeight
import com.example.model.Vec3
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object RigSerializer {

    data class RepairResult(
        val model: RiggedModel3D,
        val repairs: List<String>
    )

    /**
     * Parses raw structured JSON output directly into a sanitized RiggedModel3D
     * with cycle-safe hierarchy, valid parent links, and grounded scale.
     */
    fun parseRiggedModel(rawJson: String): RiggedModel3D = parseRiggedModelWithReport(rawJson).model

    fun parseRiggedModelWithReport(rawJson: String): RepairResult {
        val repairs = mutableListOf<String>()
        val root = JSONObject(rawJson)
        val title = root.optString("title", "Rigged 3D Model").ifBlank { "Rigged 3D Model" }
        val category = root.optString("category", "Humanoid").ifBlank { "Humanoid" }
        val description = root.optString("description", "AI-reconstructed 3D mesh and skeletal rig.")
        val confidence = root.optDouble("confidence", 0.88).toFloat().let { if (it.isFinite()) it else 0.88f }.coerceIn(0.1f, 1.0f)
        val riggingNotes = root.optString("riggingNotes", "")

        val jointsArray = root.optJSONArray("joints") ?: JSONArray()
        val parsedJoints = ArrayList<RigJoint>(jointsArray.length())
        val seenIds = HashSet<String>()

        for (i in 0 until jointsArray.length()) {
            val jObj = jointsArray.optJSONObject(i) ?: continue
            val rawId = jObj.optString("id", "joint_$i").trim()
                .replace(Regex("[^a-zA-Z0-9_]+"), "_")
                .ifBlank { "joint_$i" }
            val uniqueId = if (seenIds.add(rawId)) rawId else "${rawId}_$i"
            seenIds.add(uniqueId)

            val name = jObj.optString("name", uniqueId).ifBlank { uniqueId }
            val parentRaw = if (jObj.isNull("parentId")) null else jObj.optString("parentId", "").trim()
            val parentId = parentRaw?.takeIf { it.isNotEmpty() && !it.equals("null", true) }
            val offset = parseVec3(jObj.optJSONObject("restOffset"), default = Vec3.Zero)
            val radius = jObj.optDouble("radius", 0.05).toFloat().coerceIn(0.02f, 0.16f)
            val group = parseBoneGroup(jObj.optString("boneGroup", ""), name, uniqueId)
            val mirrorRaw = if (jObj.isNull("mirrorId")) null else jObj.optString("mirrorId", "").trim()
            val mirrorId = mirrorRaw?.takeIf { it.isNotEmpty() && !it.equals("null", true) }

            val dofMin = parseVec3(jObj.optJSONObject("dofMin"), default = defaultDofMin(group))
            val dofMax = parseVec3(jObj.optJSONObject("dofMax"), default = defaultDofMax(group))

            parsedJoints.add(
                RigJoint(
                    id = uniqueId,
                    name = name,
                    parentId = parentId,
                    restOffset = offset,
                    radius = radius,
                    boneGroup = group,
                    mirrorId = mirrorId,
                    dofMin = Vec3(
                        dofMin.x.coerceIn(-160f, 0f),
                        dofMin.y.coerceIn(-160f, 0f),
                        dofMin.z.coerceIn(-160f, 0f)
                    ),
                    dofMax = Vec3(
                        dofMax.x.coerceIn(0f, 160f),
                        dofMax.y.coerceIn(0f, 160f),
                        dofMax.z.coerceIn(0f, 160f)
                    )
                )
            )
        }

        if (parsedJoints.isEmpty()) {
            throw IllegalStateException("No skeleton joints returned for this image.")
        }

        val sanitizedJoints = sanitizeHierarchy(parsedJoints)
        val validJointIds = sanitizedJoints.map { it.id }.toSet()
        val fallbackJointId = sanitizedJoints.first().id

        val partsArray = root.optJSONArray("meshParts") ?: JSONArray()
        val parsedParts = ArrayList<MeshPart>(partsArray.length())

        val seenPartIds = HashSet<String>()
        for (i in 0 until partsArray.length()) {
            val pObj = partsArray.optJSONObject(i) ?: continue
            val rawPartId = pObj.optString("id", "part_$i").trim()
                .replace(Regex("[^a-zA-Z0-9_]+"), "_")
                .ifBlank { "part_$i" }
            val id = if (seenPartIds.add(rawPartId)) rawPartId else {
                repairs.add("Deduplicated mesh part id '$rawPartId'")
                "${rawPartId}_$i"
            }
            seenPartIds.add(id)
            val name = pObj.optString("name", "Mesh Part ${i + 1}").ifBlank { "Mesh Part ${i + 1}" }
            val rawJointId = pObj.optString("jointId", fallbackJointId).trim()
                .replace(Regex("[^a-zA-Z0-9_]+"), "_")
            val jointId = if (rawJointId in validJointIds) rawJointId else {
                repairs.add("Rebound orphaned mesh part '$name' from '$rawJointId' to '$fallbackJointId'")
                fallbackJointId
            }
            val shape = MeshShapeType.fromId(pObj.optString("shapeType", "ellipsoid"))
            val scale = parseVec3(pObj.optJSONObject("scale"), default = Vec3(0.22f, 0.22f, 0.22f))
                .let {
                    Vec3(
                        it.x.coerceIn(0.03f, 2.2f),
                        it.y.coerceIn(0.03f, 2.2f),
                        it.z.coerceIn(0.03f, 2.2f)
                    )
                }
            val offset = parseVec3(pObj.optJSONObject("offset"), default = Vec3.Zero)
            val rot = parseVec3(pObj.optJSONObject("rotationDeg"), default = Vec3.Zero)
            val colorHex = normalizeHex(pObj.optString("colorHex", "#94A3B8"))
            val metallic = pObj.optDouble("metallic", 0.25).toFloat().let { if (it.isFinite()) it else 0.25f }.coerceIn(0f, 1f)
            val roughness = pObj.optDouble("roughness", 0.55).toFloat().let { if (it.isFinite()) it else 0.55f }.coerceIn(0.05f, 1f)

            val weightsArr = pObj.optJSONArray("secondaryWeights") ?: JSONArray()
            val secondaryWeights = ArrayList<SkinWeight>()
            for (wIdx in 0 until weightsArr.length()) {
                val wObj = weightsArr.optJSONObject(wIdx) ?: continue
                val wJoint = wObj.optString("jointId", "").trim()
                    .replace(Regex("[^a-zA-Z0-9_]+"), "_")
                val wVal = wObj.optDouble("weight", 0.0).toFloat().let { if (it.isFinite()) it else 0f }.coerceIn(0f, 1f)
                if (wJoint in validJointIds && wJoint != jointId && wVal > 0.02f) {
                    secondaryWeights.add(SkinWeight(wJoint, wVal))
                }
            }

            parsedParts.add(
                MeshPart(
                    id = id,
                    name = name,
                    jointId = jointId,
                    shapeType = shape,
                    scale = scale,
                    offset = offset,
                    rotationDeg = rot,
                    colorHex = colorHex,
                    metallic = metallic,
                    roughness = roughness,
                    secondaryWeights = secondaryWeights
                )
            )
        }

        val rawModel = RiggedModel3D(
            id = UUID.randomUUID().toString(),
            title = title,
            category = category,
            description = description,
            joints = sanitizedJoints,
            meshParts = parsedParts,
            confidenceScore = confidence,
            riggingNotes = riggingNotes
        )

        return auditAndRepair(RigFkSolver.normalizeModelScaleAndGrounding(rawModel)).let { audited ->
            audited.copy(repairs = (repairs + audited.repairs).distinct())
        }
    }

    /**
     * Audits an existing RiggedModel3D for duplicate IDs, orphan parents, cycles,
     * non-finite floats, invalid mirror pairs, detached mesh parts, bad hex colors,
     * and abnormal skin weights, repairing all issues automatically.
     */
    fun auditAndRepair(model: RiggedModel3D): RepairResult {
        val repairs = mutableListOf<String>()
        if (model.joints.isEmpty()) {
            return RepairResult(model, listOf("Model contains no skeleton joints"))
        }

        val seenJointIds = HashSet<String>()
        val dedupedJoints = model.joints.mapIndexed { idx, j ->
            val cleanId = j.id.trim().replace(Regex("[^a-zA-Z0-9_]+"), "_").ifBlank { "joint_$idx" }
            val uniqueId = if (seenJointIds.add(cleanId)) cleanId else {
                repairs.add("Renamed duplicate joint id '$cleanId'")
                "${cleanId}_$idx"
            }
            seenJointIds.add(uniqueId)
            val safeOffset = sanitizeVec3(j.restOffset, Vec3.Zero)
            if (safeOffset != j.restOffset) repairs.add("Fixed non-finite offset on joint '$uniqueId'")
            val safeRadius = if (j.radius.isFinite()) j.radius.coerceIn(0.02f, 0.16f) else 0.05f
            if (safeRadius != j.radius) repairs.add("Clamped invalid radius on joint '$uniqueId'")
            j.copy(
                id = uniqueId,
                restOffset = safeOffset,
                radius = safeRadius,
                dofMin = sanitizeVec3(j.dofMin, defaultDofMin(j.boneGroup)),
                dofMax = sanitizeVec3(j.dofMax, defaultDofMax(j.boneGroup))
            )
        }

        val repairedJoints = sanitizeHierarchyWithReport(dedupedJoints, repairs)
        val validIds = repairedJoints.map { it.id }.toSet()
        val fallbackJointId = repairedJoints.first().id

        val seenPartIds = HashSet<String>()
        val repairedParts = model.meshParts.mapIndexed { idx, p ->
            val cleanId = p.id.trim().replace(Regex("[^a-zA-Z0-9_]+"), "_").ifBlank { "part_$idx" }
            val uniqueId = if (seenPartIds.add(cleanId)) cleanId else {
                repairs.add("Renamed duplicate mesh part '$cleanId'")
                "${cleanId}_$idx"
            }
            seenPartIds.add(uniqueId)
            val jointId = if (p.jointId in validIds) p.jointId else {
                repairs.add("Reattached mesh '${p.name}' to '$fallbackJointId'")
                fallbackJointId
            }
            val safeScale = sanitizeVec3(p.scale, Vec3(0.2f, 0.2f, 0.2f)).let {
                Vec3(it.x.coerceIn(0.02f, 2.5f), it.y.coerceIn(0.02f, 2.5f), it.z.coerceIn(0.02f, 2.5f))
            }
            if (safeScale != p.scale) repairs.add("Normalized scale on '${p.name}'")
            val safeOffset = sanitizeVec3(p.offset, Vec3.Zero)
            val safeRot = sanitizeVec3(p.rotationDeg, Vec3.Zero)
            val safeHex = normalizeHex(p.colorHex)
            if (!p.colorHex.equals(safeHex, ignoreCase = true)) {
                repairs.add("Fixed hex color '${p.colorHex}' -> '$safeHex' on '${p.name}'")
            }
            val safeMetallic = if (p.metallic.isFinite()) p.metallic.coerceIn(0f, 1f) else 0.2f
            val safeRoughness = if (p.roughness.isFinite()) p.roughness.coerceIn(0.05f, 1f) else 0.55f

            val cleanSecondary = p.secondaryWeights
                .filter { it.jointId in validIds && it.jointId != jointId && it.weight.isFinite() && it.weight > 0.02f }
                .take(3)
            val secSum = cleanSecondary.sumOf { it.weight.toDouble() }.toFloat()
            val normalizedSecondary = if (secSum > 0.75f) {
                val factor = 0.75f / secSum
                repairs.add("Normalized excessive skin weights on '${p.name}'")
                cleanSecondary.map { it.copy(weight = it.weight * factor) }
            } else {
                if (cleanSecondary.size != p.secondaryWeights.size) {
                    repairs.add("Removed invalid skin weights on '${p.name}'")
                }
                cleanSecondary
            }

            p.copy(
                id = uniqueId,
                jointId = jointId,
                scale = safeScale,
                offset = safeOffset,
                rotationDeg = safeRot,
                colorHex = safeHex,
                metallic = safeMetallic,
                roughness = safeRoughness,
                secondaryWeights = normalizedSecondary
            )
        }

        return RepairResult(
            model = model.copy(joints = repairedJoints, meshParts = repairedParts),
            repairs = repairs
        )
    }

    fun exportRigToJson(model: RiggedModel3D, poseOverrides: Map<String, Vec3>): String {
        val root = JSONObject()
        root.put("format", "rigforge.skeleton.v1")
        root.put("title", model.title)
        root.put("category", model.category)
        root.put("description", model.description)
        root.put("confidence", model.confidenceScore.toDouble())
        root.put("riggingNotes", model.riggingNotes)

        val jointsArr = JSONArray()
        for (j in model.joints) {
            val jo = JSONObject()
            jo.put("id", j.id)
            jo.put("name", j.name)
            jo.put("parentId", j.parentId ?: JSONObject.NULL)
            jo.put("boneGroup", j.boneGroup.name)
            jo.put("radius", round3(j.radius))
            jo.put("restOffset", vec3ToJson(j.restOffset))
            val override = poseOverrides[j.id] ?: Vec3.Zero
            jo.put("poseRotationDeg", vec3ToJson(override))
            jo.put("dofMin", vec3ToJson(j.dofMin))
            jo.put("dofMax", vec3ToJson(j.dofMax))
            if (j.mirrorId != null) jo.put("mirrorId", j.mirrorId)
            jointsArr.put(jo)
        }
        root.put("joints", jointsArr)

        val partsArr = JSONArray()
        for (p in model.meshParts) {
            val po = JSONObject()
            po.put("id", p.id)
            po.put("name", p.name)
            po.put("primaryJointId", p.jointId)
            po.put("shapeType", p.shapeType.id)
            po.put("scale", vec3ToJson(p.scale))
            po.put("offset", vec3ToJson(p.offset))
            po.put("rotationDeg", vec3ToJson(p.rotationDeg))
            po.put("colorHex", p.colorHex)
            po.put("metallic", round3(p.metallic))
            po.put("roughness", round3(p.roughness))

            val secondarySum = p.secondaryWeights.sumOf { it.weight.toDouble() }.toFloat()
            val primaryW = (1f - secondarySum).coerceIn(0.15f, 1f)
            val wArr = JSONArray()
            wArr.put(JSONObject().put("jointId", p.jointId).put("weight", round3(primaryW)))
            for (sw in p.secondaryWeights) {
                wArr.put(JSONObject().put("jointId", sw.jointId).put("weight", round3(sw.weight)))
            }
            po.put("skinWeights", wArr)
            partsArr.put(po)
        }
        root.put("meshParts", partsArr)

        val isHeadRig = model.category.contains("head", ignoreCase = true) || model.joints.size >= 58
        if (isHeadRig) {
            val morphObj = JSONObject()
            morphObj.put("arkit52Count", ArkitBlendshapes.standard52.size)
            morphObj.put("arkit52", JSONArray(ArkitBlendshapes.arkit52Names))
            morphObj.put("vampireCustomCount", ArkitBlendshapes.vampireCustom23.size)
            morphObj.put("vampireCustom", JSONArray(ArkitBlendshapes.vampireCustomNames))
            morphObj.put("separateDentalArches", ElenithFacialRig.isVampireDentalRig(model))
            morphObj.put("upperTeethParent", "head_root")
            morphObj.put("lowerTeethParent", "jaw_base")
            morphObj.put("tongueChain", JSONArray(listOf("tongue_base", "tongue_mid", "tongue_tip")))
            root.put("facialMorphTargets", morphObj)
        }
        return root.toString(2)
    }

    private fun sanitizeHierarchy(joints: List<RigJoint>): List<RigJoint> =
        sanitizeHierarchyWithReport(joints, mutableListOf())

    private fun sanitizeHierarchyWithReport(
        joints: List<RigJoint>,
        repairs: MutableList<String>
    ): List<RigJoint> {
        val byId = joints.associateBy { it.id }
        val result = joints.mapIndexed { idx, j ->
            val cleanedParent = when {
                j.parentId == null -> null
                j.parentId == j.id -> {
                    repairs.add("Removed self-parent link on '${j.id}'")
                    null
                }
                !byId.containsKey(j.parentId) -> {
                    val target = if (idx == 0) null else joints.first().id
                    repairs.add("Reattached orphan joint '${j.id}' to '${target ?: "root"}'")
                    target
                }
                else -> j.parentId
            }
            j.copy(parentId = cleanedParent)
        }.toMutableList()

        // Ensure at least one root
        val rootIdx = result.indexOfFirst { it.parentId == null }
        val chosenRootId = if (rootIdx >= 0) {
            result[rootIdx].id
        } else {
            repairs.add("Promoted '${result[0].id}' as root joint")
            result[0] = result[0].copy(parentId = null)
            result[0].id
        }

        // Break any cycles safely
        val map = result.associateBy { it.id }.toMutableMap()
        for (i in result.indices) {
            var cursor: String? = result[i].parentId
            val visited = hashSetOf(result[i].id)
            var hasCycle = false
            while (cursor != null) {
                if (!visited.add(cursor)) {
                    hasCycle = true
                    break
                }
                cursor = map[cursor]?.parentId
            }
            if (hasCycle) {
                val fixedParent = if (result[i].id == chosenRootId) null else chosenRootId
                repairs.add("Broke circular parent cycle on '${result[i].id}'")
                result[i] = result[i].copy(parentId = fixedParent)
                map[result[i].id] = result[i]
            }
        }

        // Auto-infer missing left/right mirror links using strict boundary swaps
        val idSet = result.map { it.id }.toSet()
        return result.map { j ->
            if (j.mirrorId != null && j.mirrorId in idSet && j.mirrorId != j.id) {
                j
            } else {
                val inferred = inferMirrorId(j.id, idSet)
                if (j.mirrorId != inferred && inferred != null) {
                    repairs.add("Linked symmetric mirror pair '${j.id}' <-> '$inferred'")
                }
                j.copy(mirrorId = inferred)
            }
        }
    }

    internal fun inferMirrorId(id: String, allIds: Set<String>): String? {
        val candidates = mutableListOf<String>()
        val lower = id.lowercase()

        // Suffix swaps (only end of string so "upper_leg_l" -> "upper_leg_r", never "upper_reg_r")
        val suffixes = listOf("_l" to "_r", "_r" to "_l", "_left" to "_right", "_right" to "_left")
        for ((from, to) in suffixes) {
            if (lower.endsWith(from)) {
                candidates.add(id.dropLast(from.length) + to)
            }
        }
        // Prefix swaps (only start of string)
        val prefixes = listOf("left_" to "right_", "right_" to "left_", "l_" to "r_", "r_" to "l_")
        for ((from, to) in prefixes) {
            if (lower.startsWith(from)) {
                candidates.add(to + id.drop(from.length))
            }
        }
        // Mid-token swaps (delimited by underscores on both sides)
        val midTokens = listOf("_l_" to "_r_", "_r_" to "_l_", "_left_" to "_right_", "_right_" to "_left_")
        for ((from, to) in midTokens) {
            val idx = lower.indexOf(from)
            if (idx >= 0) {
                candidates.add(id.substring(0, idx) + to + id.substring(idx + from.length))
            }
        }

        for (candidate in candidates) {
            val match = allIds.firstOrNull { it.equals(candidate, ignoreCase = true) && it != id }
            if (match != null) return match
        }
        return null
    }

    private fun sanitizeVec3(v: Vec3, default: Vec3): Vec3 = Vec3(
        x = if (v.x.isFinite()) v.x else default.x,
        y = if (v.y.isFinite()) v.y else default.y,
        z = if (v.z.isFinite()) v.z else default.z
    )

    private fun parseVec3(obj: JSONObject?, default: Vec3): Vec3 {
        if (obj == null) return default
        val x = obj.optDouble("x", default.x.toDouble()).toFloat()
        val y = obj.optDouble("y", default.y.toDouble()).toFloat()
        val z = obj.optDouble("z", default.z.toDouble()).toFloat()
        return sanitizeVec3(Vec3(x, y, z), default)
    }

    private fun vec3ToJson(v: Vec3): JSONObject = JSONObject()
        .put("x", round3(if (v.x.isFinite()) v.x else 0f))
        .put("y", round3(if (v.y.isFinite()) v.y else 0f))
        .put("z", round3(if (v.z.isFinite()) v.z else 0f))

    private fun round3(v: Float): Double = kotlin.math.round(v * 1000.0) / 1000.0

    internal fun normalizeHex(raw: String): String {
        val cleaned = raw.trim().removePrefix("#")
        return when {
            cleaned.matches(Regex("[0-9a-fA-F]{6}")) -> "#${cleaned.uppercase()}"
            cleaned.matches(Regex("[0-9a-fA-F]{3}")) -> {
                val r = cleaned[0]; val g = cleaned[1]; val b = cleaned[2]
                "#$r$r$g$g$b$b".uppercase()
            }
            else -> "#94A3B8"
        }
    }

    private fun parseBoneGroup(raw: String, name: String, id: String): BoneGroup {
        val upper = raw.uppercase().trim()
        BoneGroup.entries.firstOrNull { it.name == upper }?.let { return it }

        val combined = "$name $id".lowercase()
        val isLeft = combined.contains("left") || Regex("(^|_)l($|_)").containsMatchIn(combined)
        val isRight = combined.contains("right") || Regex("(^|_)r($|_)").containsMatchIn(combined)
        return when {
            combined.contains("wing") && isLeft -> BoneGroup.WING_LEFT
            combined.contains("wing") && isRight -> BoneGroup.WING_RIGHT
            combined.contains("tail") || combined.contains("wing") || combined.contains("ear") || combined.contains("horn") -> BoneGroup.TAIL
            combined.contains("head") || combined.contains("neck") || combined.contains("jaw") || combined.contains("snout") -> BoneGroup.HEAD
            isLeft && (combined.contains("arm") || combined.contains("shoulder") || combined.contains("clav") || combined.contains("elbow") || combined.contains("hand") || combined.contains("wrist") || combined.contains("front")) -> BoneGroup.LEFT_ARM
            isRight && (combined.contains("arm") || combined.contains("shoulder") || combined.contains("clav") || combined.contains("elbow") || combined.contains("hand") || combined.contains("wrist") || combined.contains("front")) -> BoneGroup.RIGHT_ARM
            isLeft && (combined.contains("leg") || combined.contains("hip") || combined.contains("thigh") || combined.contains("knee") || combined.contains("shin") || combined.contains("foot") || combined.contains("ankle") || combined.contains("paw") || combined.contains("hind")) -> BoneGroup.LEFT_LEG
            isRight && (combined.contains("leg") || combined.contains("hip") || combined.contains("thigh") || combined.contains("knee") || combined.contains("shin") || combined.contains("foot") || combined.contains("ankle") || combined.contains("paw") || combined.contains("hind")) -> BoneGroup.RIGHT_LEG
            combined.contains("spine") || combined.contains("chest") || combined.contains("torso") || combined.contains("back") -> BoneGroup.SPINE
            else -> BoneGroup.CORE
        }
    }

    private fun defaultDofMin(group: BoneGroup): Vec3 = when (group) {
        BoneGroup.HEAD -> Vec3(-55f, -75f, -40f)
        BoneGroup.SPINE -> Vec3(-40f, -45f, -35f)
        BoneGroup.LEFT_ARM, BoneGroup.RIGHT_ARM -> Vec3(-120f, -90f, -135f)
        BoneGroup.LEFT_LEG, BoneGroup.RIGHT_LEG -> Vec3(-120f, -45f, -55f)
        BoneGroup.WING_LEFT, BoneGroup.WING_RIGHT -> Vec3(-65f, -100f, -95f)
        else -> Vec3(-90f, -75f, -75f)
    }

    private fun defaultDofMax(group: BoneGroup): Vec3 = when (group) {
        BoneGroup.HEAD -> Vec3(55f, 75f, 40f)
        BoneGroup.SPINE -> Vec3(65f, 45f, 35f)
        BoneGroup.LEFT_ARM, BoneGroup.RIGHT_ARM -> Vec3(120f, 90f, 135f)
        BoneGroup.LEFT_LEG, BoneGroup.RIGHT_LEG -> Vec3(105f, 45f, 55f)
        BoneGroup.WING_LEFT, BoneGroup.WING_RIGHT -> Vec3(65f, 100f, 95f)
        else -> Vec3(90f, 75f, 75f)
    }
}
