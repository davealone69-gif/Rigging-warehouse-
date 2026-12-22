package com.example.data

data class CostumeStylePreset(
    val id: String,
    val name: String,
    val category: String,
    val elements: String,
    val palette: String
)

enum class CostumeLayoutMode(val label: String, val promptPhrase: String) {
    GHOST_MANNEQUIN(
        label = "Ghost Mannequin",
        promptPhrase = "centered invisible ghost-mannequin 3D render where garments hold a full sculpted body shape with no model visible"
    ),
    FLAT_LAY(
        label = "Flat-Lay Sheet",
        promptPhrase = "overhead flat-lay fashion breakdown sheet with garments laid cleanly side by side"
    ),
    CONCEPT_SHEET(
        label = "Concept Callout",
        promptPhrase = "full game costume concept art callout sheet with front/back garment details and material swatches"
    )
}

object CostumeSheetPresets {

    val styles: List<CostumeStylePreset> = listOf(
        CostumeStylePreset(
            id = "medieval_plate",
            name = "Medieval Plate",
            category = "Medieval",
            elements = "fluted brushed steel breastplate cuirass, riveted chainmail hauberk, layered shoulder pauldrons, brown leather war belt with brass buckle, articulated tassets, visored sallet helm, gauntlets, greaves, sabatons, heater shield",
            palette = "polished steel, dark chainmail iron, saddle brown leather, burnished brass"
        ),
        CostumeStylePreset(
            id = "gothic_plate",
            name = "Gothic Plate Armor",
            category = "Gothic Armor",
            elements = "fluted blackened steel gothic cuirass with silver filigree ribs, spiked beveled pauldrons, cathedral-arch gorget collar, crimson velvet waist tabard, visored gothic helm, spiked articulated gauntlets, pointed sabatons, iron shield medallion",
            palette = "blackened iron, antique silver filigree, deep crimson velvet, obsidian"
        ),
        CostumeStylePreset(
            id = "crusader_chainmail",
            name = "Crusader Mail",
            category = "Medieval",
            elements = "heavy riveted steel chainmail hauberk, belted wool surcoat tabard, flat-top great helm, kite shield, reinforced leather vambraces, steel knee poleyns, strapped boots",
            palette = "aged steel, parchment ivory, crimson cross trim, weathered leather"
        ),
        CostumeStylePreset(
            id = "cathedral_knight",
            name = "Cathedral Knight",
            category = "Gothic Armor",
            elements = "high-collared engraved steel carapace, ribbed lancet-arch pauldrons, long tattered charcoal mantle, winged gothic visor helm, plated gauntlets, chained relic belt",
            palette = "gunmetal steel, pewter silver, ash charcoal, tarnished gold"
        ),
        CostumeStylePreset(
            id = "dark_paladin",
            name = "Dark Paladin",
            category = "Gothic Armor",
            elements = "obsidian enameled plate cuirass, etched gold gothic trim, billowing midnight cape, crowned barbute helm, heavy plated cuisses and greaves, embossed gauntlets",
            palette = "obsidian black, gilded gold, deep sapphire velvet"
        ),
        CostumeStylePreset(
            id = "iron_berserker",
            name = "Iron Vanguard",
            category = "Medieval",
            elements = "forged hammered iron chestplate, asymmetric wolf-pelt shoulder guard, wide studded leather girdle, horned iron nasal helm, riveted bracers, armored combat boots",
            palette = "hammered raw iron, dark espresso hide, slate fur, antique bronze"
        ),
        CostumeStylePreset(
            id = "victorian_gothic",
            name = "Victorian Gothic",
            category = "Gothic",
            elements = "structured high-collar velvet corset, intricate black lace trim, dramatic pleated skirt, lace choker, buttoned boots",
            palette = "obsidian black, charcoal, antique silver"
        ),
        CostumeStylePreset(
            id = "vampire_couture",
            name = "Vampire Couture",
            category = "Gothic",
            elements = "deep crimson velvet cape coat, sculpted bodice, sharp high collar, ornate ruby clasp, tall heeled boots",
            palette = "blood crimson, midnight black, burnished gold"
        ),
        CostumeStylePreset(
            id = "dark_elven",
            name = "Dark Elven",
            category = "Fantasy",
            elements = "layered flowing black silk gown, pointed asymmetric shoulders, ornate silver leaf filigree jewelry, sculpted bracers",
            palette = "void black, moonlit silver, deep indigo"
        ),
        CostumeStylePreset(
            id = "fallen_angel",
            name = "Fallen Angel",
            category = "Fantasy",
            elements = "sculptural dark feathered wings, layered sheer charcoal drapery, metallic chest harness over structured bodice, sleek boots",
            palette = "raven black, slate gray, gunmetal"
        ),
        CostumeStylePreset(
            id = "cyber_vampire",
            name = "Cyber Vampire",
            category = "Cyberpunk",
            elements = "glossy tailored obsidian bodysuit jacket, crimson neon seam accents, chrome collar, geometric visor, armored boots",
            palette = "gloss black, crimson red, brushed chrome"
        ),
        CostumeStylePreset(
            id = "vampire_cyberpunk",
            name = "Vampire Cyberpunk",
            category = "Hybrid",
            elements = "Victorian structured corset fused with sleek chrome shoulder armor, neon crimson piping, modular leather straps",
            palette = "noir black, liquid chrome, electric crimson"
        ),
        CostumeStylePreset(
            id = "post_apoc_queen",
            name = "Post-Apocalyptic Queen",
            category = "Hybrid",
            elements = "weathered tactical leather coat, distressed structured corsetry, asymmetric metal pauldrons, utility pouches, heavy boots",
            palette = "dusty charcoal, worn bronze, faded olive"
        ),
        CostumeStylePreset(
            id = "chrome_futurism",
            name = "Chrome Futurism",
            category = "Cyberpunk",
            elements = "sculpted metallic couture armor plates, iridescent translucent panels, sharp architectural collar, chrome gloves",
            palette = "mirror silver, pearl titanium, ice cyan"
        ),
        CostumeStylePreset(
            id = "techwear",
            name = "Dystopian Techwear",
            category = "Cyberpunk",
            elements = "modular utility straps, matte waterproof shell jacket, articulated cargo layers, quick-release buckles, chunky boots",
            palette = "graphite, tactical black, acid cyan accent"
        ),
        CostumeStylePreset(
            id = "gothic_warrior",
            name = "Gothic Warrior",
            category = "Fantasy",
            elements = "armored leather corset, engraved steel pauldrons, layered war skirt, gauntlets, plated greaves",
            palette = "blackened steel, espresso leather, muted gold"
        ),
        CostumeStylePreset(
            id = "witch_queen",
            name = "Witch Queen",
            category = "Fantasy",
            elements = "dramatic velvet cloak, occult silver emblem fasteners, bell sleeves, ornate crown headpiece, pointed boots",
            palette = "plum black, antique brass, royal violet"
        ),
        CostumeStylePreset(
            id = "baroque_goth",
            name = "Baroque Goth",
            category = "Alternative",
            elements = "gold-embroidered brocade vest, velvet longcoat, jeweled medallion, ornate cuff gauntlets, lace-up boots",
            palette = "ebony, gilded gold, deep burgundy"
        ),
        CostumeStylePreset(
            id = "industrial_goth",
            name = "Industrial Goth",
            category = "Alternative",
            elements = "heavy metal chain accents, distressed dark canvas jacket, steel grommet straps, platform combat boots",
            palette = "matte black, raw iron, weathered slate"
        ),
        CostumeStylePreset(
            id = "dark_academia",
            name = "Dark Academia",
            category = "Alternative",
            elements = "tailored double-breasted wool coat, structured waistcoat, silk cravat, leather satchel belt, oxford boots",
            palette = "espresso, charcoal tweed, warm brass"
        ),
        CostumeStylePreset(
            id = "demon_wings_rig",
            name = "Demon Wings",
            category = "Wings",
            elements = "articulated obsidian bat-wing bone structure, curved elbow claws, three spreading finger rays, taut crimson-black leathery membrane webbing, dorsal shoulder harness",
            palette = "obsidian bone, deep crimson membrane, gunmetal claw"
        ),
        CostumeStylePreset(
            id = "angel_wings_rig",
            name = "Angel Wings",
            category = "Wings",
            elements = "layered ivory covert, secondary, and elongated primary flight feathers, flexible golden-edged wing tips, sculpted silver-gold shoulder root harness",
            palette = "pearl ivory, champagne gold, antique silver"
        ),
        CostumeStylePreset(
            id = "valkyrie_wings_rig",
            name = "Valkyrie Wings",
            category = "Wings",
            elements = "armored gilded shoulder root plates, interlocking steel leading-edge wing spars, sculpted metallic blade-feathers, articulated hinge joints, combat back harness",
            palette = "brushed steel, burnished gold, alabaster blade"
        )
    )

    fun buildCalloutPrompt(style: CostumeStylePreset, layout: CostumeLayoutMode): String {
        return "Full outfit callout sheet, ${layout.promptPhrase}, isolated on a pure solid white #FFFFFF background. " +
            "${style.name} haute-couture aesthetic featuring ${style.elements}. " +
            "Color palette: ${style.palette}. " +
            "Matching accessories neatly arranged around the center garment with clean spacing: " +
            "headpiece/collar, gloves/bracers, belt/hardware, jewelry accents, and matching boots. " +
            "Crisp studio product lighting, sharp material contrast, high-fashion editorial design, no text or watermarks."
    }
}
