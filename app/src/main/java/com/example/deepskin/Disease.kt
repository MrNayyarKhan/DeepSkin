package com.example.deepskin

data class Disease(
    val name: String,
    val fullName: String,
    val description: String,
    val severity: Severity,
    val isCancerous: Boolean,
    val symptoms: List<String>,
    val causes: List<String>,
    val prescriptions: List<String>,
    val recommendation: String
)

enum class Severity(val label: String) {
    LOW("Low Risk"),
    MEDIUM("Medium Risk"),
    HIGH("High Risk")
}

val diseaseList = listOf(
    Disease(
        name = "akiec",
        fullName = "Actinic Keratosis / Bowen's Disease",
        description = "Rough, scaly patches on the skin caused by years of sun exposure. Can potentially progress to squamous cell carcinoma if untreated.",
        severity = Severity.HIGH,
        isCancerous = true,
        symptoms = listOf(
            "Rough, dry or scaly patch of skin",
            "Flat to slightly raised patch or bump",
            "Color varies: pink, red or brown",
            "Itching, burning or crusting",
            "Usually less than 1 inch in diameter"
        ),
        causes = listOf(
            "Prolonged UV / sun exposure",
            "Fair skin, light hair, light eyes",
            "Age over 40",
            "Weakened immune system",
            "History of frequent sunburns"
        ),
        prescriptions = listOf(
            "Fluorouracil (5-FU) cream topical",
            "Imiquimod (Aldara) cream",
            "Diclofenac gel (Solaraze)",
            "Cryotherapy (freezing)",
            "Photodynamic therapy (PDT)"
        ),
        recommendation = "Consult a dermatologist promptly. This is a pre-cancerous condition that requires professional evaluation and possible biopsy."
    ),
    Disease(
        name = "bcc",
        fullName = "Basal Cell Carcinoma",
        description = "The most common type of skin cancer. It typically appears as a slightly transparent bump on the skin, often on sun-exposed areas.",
        severity = Severity.HIGH,
        isCancerous = true,
        symptoms = listOf(
            "Pearly or waxy bump on skin",
            "Flat, flesh-colored or brown scar-like lesion",
            "Bleeding or scabbing sore that heals and returns",
            "Tiny blood vessels visible on surface",
            "Shiny, translucent appearance"
        ),
        causes = listOf(
            "Chronic sun exposure / UV radiation",
            "Radiation therapy history",
            "Fair skin complexion",
            "Increasing age",
            "Exposure to arsenic"
        ),
        prescriptions = listOf(
            "Surgical excision (Mohs surgery)",
            "Imiquimod (Aldara) cream",
            "Fluorouracil (5-FU) topical",
            "Vismodegib (Erivedge) oral",
            "Photodynamic therapy"
        ),
        recommendation = "Seek immediate medical attention. Basal cell carcinoma requires professional diagnosis and treatment, often through surgical excision."
    ),
    Disease(
        name = "bkl",
        fullName = "Benign Keratosis",
        description = "Non-cancerous skin growths including solar lentigines, seborrheic keratoses, and lichen-planus like keratoses. Generally harmless.",
        severity = Severity.LOW,
        isCancerous = false,
        symptoms = listOf(
            "Waxy, stuck-on appearance growths",
            "Brown, black or pale colored patches",
            "Round or oval shaped lesions",
            "Slightly elevated, flat surface",
            "Mild itching in some cases"
        ),
        causes = listOf(
            "Aging (most common after 50)",
            "Sun exposure over time",
            "Genetic predisposition",
            "Hormonal changes",
            "Skin friction in folds"
        ),
        prescriptions = listOf(
            "No treatment usually required",
            "Cryotherapy if cosmetically bothersome",
            "Curettage (scraping) for removal",
            "Moisturizing lotion for dryness",
            "Sunscreen SPF 30+ daily"
        ),
        recommendation = "Usually no treatment is needed. Monitor for any changes in size, shape, or color and consult a dermatologist if concerned."
    ),
    Disease(
        name = "df",
        fullName = "Dermatofibroma",
        description = "A common, benign fibrous nodule most often found on the legs. They are firm, small, and usually painless.",
        severity = Severity.LOW,
        isCancerous = false,
        symptoms = listOf(
            "Small, firm, raised bump",
            "Usually on lower legs",
            "Red-brown or purple color",
            "Tender when pressed",
            "Dimples inward when pinched"
        ),
        causes = listOf(
            "Minor skin injuries (insect bites, splinters)",
            "Abnormal fibroblast response",
            "More common in women",
            "Immune system reaction",
            "Unknown exact trigger"
        ),
        prescriptions = listOf(
            "No treatment usually required",
            "Cryotherapy for cosmetic removal",
            "Surgical excision if painful",
            "Corticosteroid injection to shrink",
            "Topical retinoid cream"
        ),
        recommendation = "Typically harmless and requires no treatment. See a doctor if it becomes painful, changes appearance, or grows rapidly."
    ),
    Disease(
        name = "mel",
        fullName = "Melanoma",
        description = "The most serious type of skin cancer, developing from the pigment-producing cells known as melanocytes. Early detection is critical.",
        severity = Severity.HIGH,
        isCancerous = true,
        symptoms = listOf(
            "Asymmetric mole or spot",
            "Irregular, ragged borders",
            "Uneven color (brown, black, red, white, blue)",
            "Diameter larger than 6mm (pencil eraser)",
            "Evolving size, shape or color over time"
        ),
        causes = listOf(
            "Intense UV radiation exposure",
            "History of severe sunburns",
            "Many moles (50+) on body",
            "Family history of melanoma",
            "Fair skin, freckles, light hair"
        ),
        prescriptions = listOf(
            "Wide surgical excision (primary treatment)",
            "Immunotherapy (Pembrolizumab / Nivolumab)",
            "Targeted therapy (Dabrafenib + Trametinib)",
            "Radiation therapy for metastasis",
            "Dacarbazine chemotherapy"
        ),
        recommendation = "URGENT: Seek immediate medical evaluation. Melanoma is a serious condition that requires rapid professional diagnosis and treatment."
    ),
    Disease(
        name = "nv",
        fullName = "Melanocytic Nevi (Mole)",
        description = "Common benign skin growths composed of melanocytes. Most moles are harmless, but some may develop into melanoma over time.",
        severity = Severity.LOW,
        isCancerous = false,
        symptoms = listOf(
            "Small, round, evenly colored spot",
            "Brown, tan or flesh-toned",
            "Flat or slightly raised",
            "Smooth, well-defined border",
            "Consistent size (usually < 6mm)"
        ),
        causes = listOf(
            "Clusters of melanocyte cells",
            "Sun exposure during childhood",
            "Genetic factors",
            "Fair skin type",
            "Hormonal changes (puberty, pregnancy)"
        ),
        prescriptions = listOf(
            "No treatment usually required",
            "Sunscreen SPF 30+ daily protection",
            "Regular self-examination (ABCDE rule)",
            "Surgical removal if atypical",
            "Annual dermatologist check-up"
        ),
        recommendation = "Monitor using the ABCDE rule (Asymmetry, Border, Color, Diameter, Evolving). Consult a dermatologist if any changes are noticed."
    ),
    Disease(
        name = "vasc",
        fullName = "Vascular Lesion",
        description = "Skin lesions involving blood vessels, including angiomas, angiokeratomas, pyogenic granulomas, and hemorrhage.",
        severity = Severity.MEDIUM,
        isCancerous = false,
        symptoms = listOf(
            "Red, purple or blue colored bumps",
            "Smooth or rough surface",
            "May bleed easily if bumped",
            "Ranges from flat to raised",
            "Usually painless"
        ),
        causes = listOf(
            "Abnormal blood vessel growth",
            "Aging and skin thinning",
            "Pregnancy / hormonal changes",
            "Genetic predisposition",
            "Trauma or injury to skin"
        ),
        prescriptions = listOf(
            "Laser therapy (Pulsed Dye Laser)",
            "Cryotherapy for small lesions",
            "Electrocauterization",
            "Topical Timolol gel for small angiomas",
            "Surgical excision if large"
        ),
        recommendation = "Most vascular lesions are benign. Consult a dermatologist for proper diagnosis, especially if the lesion bleeds or grows."
    )
)
