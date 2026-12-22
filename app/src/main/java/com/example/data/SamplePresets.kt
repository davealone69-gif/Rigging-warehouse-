package com.example.data

import com.example.R
import com.example.model.RigCategory
import com.example.model.SampleAsset

object SamplePresets {
    val samples: List<SampleAsset> = listOf(
        SampleAsset(
            id = "sample_medieval_armor",
            title = "Medieval Plate",
            subtitle = "Steel armor • Ghost mannequin",
            drawableRes = R.drawable.img_sample_medieval_armor,
            suggestedCategory = RigCategory.COSTUME_SHEET
        ),
        SampleAsset(
            id = "sample_gothic_armor",
            title = "Gothic Armor",
            subtitle = "Blackened fluted • Callout sheet",
            drawableRes = R.drawable.img_sample_gothic_armor,
            suggestedCategory = RigCategory.COSTUME_SHEET
        ),
        SampleAsset(
            id = "sample_gothic_outfit",
            title = "Gothic Couture",
            subtitle = "Ghost mannequin • Callout sheet",
            drawableRes = R.drawable.img_sample_gothic_outfit,
            suggestedCategory = RigCategory.COSTUME_SHEET
        ),
        SampleAsset(
            id = "sample_cyber_outfit",
            title = "Cyber Vampire",
            subtitle = "Ghost mannequin • Tech armor",
            drawableRes = R.drawable.img_sample_cyber_outfit,
            suggestedCategory = RigCategory.COSTUME_SHEET
        ),
        SampleAsset(
            id = "sample_demon_wings",
            title = "Demon Wings",
            subtitle = "Bone rays • Leathery membrane",
            drawableRes = R.drawable.img_sample_demon_wings,
            suggestedCategory = RigCategory.COSTUME_SHEET
        ),
        SampleAsset(
            id = "sample_angel_wings",
            title = "Angel Wings",
            subtitle = "Feather rows • Gold harness",
            drawableRes = R.drawable.img_sample_angel_wings,
            suggestedCategory = RigCategory.COSTUME_SHEET
        ),
        SampleAsset(
            id = "sample_elenith",
            title = "Elenith",
            subtitle = "Vampire • 74-rig dental & Beast morph",
            drawableRes = R.drawable.img_sample_elenith,
            suggestedCategory = RigCategory.HEAD_CLONE
        ),
        SampleAsset(
            id = "sample_head",
            title = "Nova Portrait",
            subtitle = "Close-up bust • 62-bone head rig",
            drawableRes = R.drawable.img_sample_head,
            suggestedCategory = RigCategory.HEAD_CLONE
        ),
        SampleAsset(
            id = "sample_mech",
            title = "Vanguard Mech",
            subtitle = "Bipedal armor • Hard-surface rig",
            drawableRes = R.drawable.img_sample_mech,
            suggestedCategory = RigCategory.MECH
        ),
        SampleAsset(
            id = "sample_knight",
            title = "Aegis Knight",
            subtitle = "Steel plate • Full humanoid rig",
            drawableRes = R.drawable.img_sample_knight,
            suggestedCategory = RigCategory.HUMANOID
        ),
        SampleAsset(
            id = "sample_fox",
            title = "Cyber Fox",
            subtitle = "Quadruped chassis • Tail chain",
            drawableRes = R.drawable.img_sample_fox,
            suggestedCategory = RigCategory.QUADRUPED
        )
    )
}
