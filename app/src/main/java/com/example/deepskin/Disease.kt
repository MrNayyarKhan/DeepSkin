package com.example.deepskin

data class Disease(
    val name: String,
    val fullName: String,
    val description: String,
    val severity: Severity,
    val isCancerous: Boolean,
    val symptoms: List<String> = emptyList(),
    val causes: List<String> = emptyList(),
    val prescriptions: List<String> = emptyList(),
    val prevention: List<String> = emptyList(),
    val diagnosticSteps: List<String> = emptyList(),
    val recommendation: String
)

enum class Severity(val label: String) {
    LOW("Low Risk"),
    MEDIUM("Medium Risk"),
    HIGH("High Risk")
}

val diseaseList = listOf(
    // 0: akiec
    Disease(
        name = "akiec",
        fullName = "Actinic Keratosis / Bowen's Disease",
        description = "Rough, scaly patches on the skin caused by years of sun exposure. Can potentially progress to squamous cell carcinoma if untreated.",
        severity = Severity.HIGH,
        isCancerous = true,
        symptoms = listOf("Rough, dry or scaly patch of skin", "Flat to slightly raised patch", "Color varies: pink, red or brown", "Itching or burning"),
        causes = listOf("Prolonged UV exposure", "Fair skin", "Age over 40"),
        prescriptions = listOf("Fluorouracil cream", "Imiquimod cream", "Cryotherapy"),
        prevention = listOf("Strict sun protection", "Regular skin checks", "Broad-spectrum sunscreen (SPF 50+)"),
        diagnosticSteps = listOf("Visual inspection by dermatologist", "Skin biopsy", "Dermoscopy"),
        recommendation = "Consult a dermatologist promptly. This is a pre-cancerous condition."
    ),
    // 1: bcc
    Disease(
        name = "bcc",
        fullName = "Basal Cell Carcinoma",
        description = "The most common type of skin cancer. It typically appears as a slightly transparent bump on the skin.",
        severity = Severity.HIGH,
        isCancerous = true,
        symptoms = listOf("Pearly or waxy bump", "Flat, flesh-colored scar-like lesion", "Bleeding or scabbing sore"),
        causes = listOf("Chronic sun exposure", "Fair skin complexion"),
        prescriptions = listOf("Surgical excision", "Mohs surgery"),
        prevention = listOf("Limit sun exposure", "Wear protective clothing", "Avoid tanning beds"),
        diagnosticSteps = listOf("Clinical examination", "Shave or punch biopsy", "Imaging if deep"),
        recommendation = "Seek medical attention. BCC requires professional diagnosis and treatment."
    ),
    // 2: bkl
    Disease(
        name = "bkl",
        fullName = "Benign Keratosis",
        description = "Non-cancerous skin growths including solar lentigines and seborrheic keratoses. Generally harmless.",
        severity = Severity.LOW,
        isCancerous = false,
        symptoms = listOf("Waxy, stuck-on appearance", "Brown, black or pale patches"),
        causes = listOf("Aging", "Sun exposure over time"),
        prescriptions = listOf("No treatment usually required", "Cryotherapy if bothersome"),
        prevention = listOf("Gentle skin care", "Sun protection to prevent new spots"),
        diagnosticSteps = listOf("Dermatologist visual check", "Dermoscopy"),
        recommendation = "Usually no treatment is needed. Monitor for any changes."
    ),
    // 3: df
    Disease(
        name = "df",
        fullName = "Dermatofibroma",
        description = "A common, benign fibrous nodule often found on the legs. They are firm and small.",
        severity = Severity.LOW,
        isCancerous = false,
        symptoms = listOf("Small, firm, raised bump", "Red-brown or purple color"),
        causes = listOf("Minor skin injuries", "Insect bites"),
        prescriptions = listOf("No treatment usually required"),
        prevention = listOf("Protect skin from minor injuries", "Avoid picking at insect bites"),
        diagnosticSteps = listOf("Physical exam (Pinch test)", "Dermoscopy"),
        recommendation = "Typically harmless. See a doctor if it becomes painful or changes."
    ),
    // 4: fungal
    Disease(
        name = "fungal",
        fullName = "Fungal Infection",
        description = "Fungal skin infection caused by various fungal species. Can affect superficial layers of skin.",
        severity = Severity.MEDIUM,
        isCancerous = false,
        symptoms = listOf("Red, itchy patches", "Scaling or peeling", "Ring-shaped lesions"),
        causes = listOf("Fungal infection", "Warm, moist environments"),
        prescriptions = listOf("Antifungal cream (Clotrimazole)", "Terbinafine"),
        prevention = listOf("Keep skin clean and dry", "Don't share towels/clothing", "Wear breathable fabrics"),
        diagnosticSteps = listOf("KOH prep test", "Wood's lamp exam", "Skin culture"),
        recommendation = "Consult a doctor for antifungal treatment. Keep area clean and dry."
    ),
    // 5: infection
    Disease(
        name = "infection",
        fullName = "Bacterial/Viral Infection",
        description = "Skin infection caused by bacteria or virus. May present as pustules or inflamed areas.",
        severity = Severity.MEDIUM,
        isCancerous = false,
        symptoms = listOf("Pustules or blisters", "Redness and inflammation", "Pain"),
        causes = listOf("Bacterial contamination", "Viral infection"),
        prescriptions = listOf("Antibiotic ointment", "Antiviral medication"),
        prevention = listOf("Wash hands frequently", "Keep wounds clean", "Avoid contact with infected persons"),
        diagnosticSteps = listOf("Swab culture", "Blood tests", "Physical exam"),
        recommendation = "Seek medical attention for proper diagnosis and treatment."
    ),
    // 6: mel
    Disease(
        name = "mel",
        fullName = "Melanoma",
        description = "The most serious type of skin cancer. Early detection is critical.",
        severity = Severity.HIGH,
        isCancerous = true,
        symptoms = listOf("Asymmetric mole", "Irregular borders", "Uneven color", "Evolving size"),
        causes = listOf("Intense UV radiation", "History of severe sunburns"),
        prescriptions = listOf("Wide surgical excision", "Immunotherapy"),
        prevention = listOf("Complete UV avoidance", "Regular professional skin mapping", "Family history monitoring"),
        diagnosticSteps = listOf("Excisional biopsy", "Sentinel lymph node biopsy", "Dermoscopy"),
        recommendation = "⚠️ URGENT: Seek immediate medical evaluation. Melanoma is serious."
    ),
    // 7: normal
    Disease(
        name = "normal",
        fullName = "Normal Skin",
        description = "Healthy skin with no visible lesions or abnormalities.",
        severity = Severity.LOW,
        isCancerous = false,
        symptoms = listOf("No visible lesions", "Even skin tone"),
        causes = listOf("Healthy skin condition"),
        prescriptions = listOf("Daily sunscreen SPF 30+"),
        prevention = listOf("Stay hydrated", "Use moisturizer", "Sun protection"),
        diagnosticSteps = listOf("Routine self-exam", "Annual checkup"),
        recommendation = "Maintain current skincare routine and sun protection."
    ),
    // 8: nv
    Disease(
        name = "nv",
        fullName = "Melanocytic Nevi (Mole)",
        description = "Common benign skin growths composed of melanocytes. Most moles are harmless.",
        severity = Severity.LOW,
        isCancerous = false,
        symptoms = listOf("Small, round, evenly colored spot", "Smooth border"),
        causes = listOf("Clusters of melanocyte cells", "Genetic factors"),
        prescriptions = listOf("No treatment usually required", "Regular self-examination"),
        prevention = listOf("Monitor for changes (ABCDE rule)", "Avoid sun damage"),
        diagnosticSteps = listOf("Visual exam", "Dermoscopy"),
        recommendation = "Monitor using the ABCDE rule. Consult a doctor if changes occur."
    ),
    // 9: vasc
    Disease(
        name = "vasc",
        fullName = "Vascular Lesion",
        description = "Skin lesions involving blood vessels, including angiomas and pyogenic granulomas.",
        severity = Severity.MEDIUM,
        isCancerous = false,
        symptoms = listOf("Red, purple or blue colored bumps", "May bleed easily"),
        causes = listOf("Abnormal blood vessel growth", "Aging"),
        prescriptions = listOf("Laser therapy", "Cryotherapy"),
        prevention = listOf("Avoid skin trauma", "Gentle skin care"),
        diagnosticSteps = listOf("Clinical evaluation", "Diascopy", "Dermoscopy"),
        recommendation = "Most are benign. Consult a dermatologist for proper diagnosis."
    )
)
