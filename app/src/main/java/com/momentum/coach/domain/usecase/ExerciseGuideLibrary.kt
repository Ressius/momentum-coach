package com.momentum.coach.domain.usecase

import com.momentum.coach.domain.model.ExercisePrescription
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

enum class MovementPattern(val label: String) {
    SQUAT("Flexion jambes"),
    HINGE("Chaîne postérieure"),
    PUSH("Poussée haut du corps"),
    PULL("Tirage dos"),
    CORE("Gainage & tronc"),
    CARDIO("Cardio Zone 2"),
    MOBILITY("Mobilité & récupération"),
}

data class ResolvedExerciseGuide(
    val pattern: MovementPattern,
    val steps: List<String>,
    val commonMistake: String,
    val breathingTip: String,
    val videoQuery: String,
    val youtubeUrl: String,
)

/**
 * Resolves rich step-by-step form instructions, breathing cues, mistake warnings,
 * movement diagram patterns, and curated YouTube tutorial links for any exercise
 * (combining Gemini output with a comprehensive French fitness knowledge fallback).
 */
object ExerciseGuideLibrary {

    fun resolveGuide(exercise: ExercisePrescription): ResolvedExerciseGuide {
        val text = "${exercise.name} ${exercise.muscleGroup}".lowercase()
        val pattern = detectPattern(text)
        val fallback = buildFallbackFor(text, pattern)

        val steps = if (exercise.executionSteps.size >= 2) {
            exercise.executionSteps
        } else {
            fallback.steps
        }
        val mistake = exercise.commonMistakeToAvoid.ifBlank { fallback.commonMistake }
        val breathing = exercise.breathingTip.ifBlank { fallback.breathingTip }
        val query = exercise.videoSearchQuery.ifBlank {
            "${exercise.name} technique exécution tutoriel"
        }

        return ResolvedExerciseGuide(
            pattern = pattern,
            steps = steps,
            commonMistake = mistake,
            breathingTip = breathing,
            videoQuery = query,
            youtubeUrl = buildYoutubeSearchUrl(query),
        )
    }

    fun buildYoutubeSearchUrl(query: String): String {
        val clean = query.trim().ifBlank { "exercice musculation technique débutant" }
        val encoded = URLEncoder.encode(clean, StandardCharsets.UTF_8.name())
        return "https://www.youtube.com/results?search_query=$encoded"
    }

    fun detectPattern(lowerText: String): MovementPattern = when {
        anyIn(lowerText, "marche", "vélo", "velo", "tapis", "elliptique", "cardio", "zone 2", "côte", "rameur") ->
            MovementPattern.CARDIO
        anyIn(lowerText, "squat", "presse à cuisses", "leg press", "fente", "lunge", "chaise") ->
            MovementPattern.SQUAT
        anyIn(lowerText, "pont fessier", "glute bridge", "leg curl", "ischio", "soulevé", "hip thrust", "rdl") ->
            MovementPattern.HINGE
        anyIn(lowerText, "tirage", "row", "pulldown", "traction", "dos", "dorsal", "biceps") ->
            MovementPattern.PULL
        anyIn(lowerText, "développé", "press", "pompe", "push", "pectoraux", "épaule", "triceps") &&
            !lowerText.contains("pallof") && !lowerText.contains("leg press") ->
            MovementPattern.PUSH
        anyIn(lowerText, "planche", "plank", "dead bug", "pallof", "bird-dog", "abdo", "gainage", "core") ->
            MovementPattern.CORE
        else -> MovementPattern.MOBILITY
    }

    private data class GuideFallback(
        val steps: List<String>,
        val commonMistake: String,
        val breathingTip: String,
    )

    private fun buildFallbackFor(lowerText: String, pattern: MovementPattern): GuideFallback {
        return when {
            "goblet" in lowerText || ("squat" in lowerText && "chaise" !in lowerText) -> GuideFallback(
                steps = listOf(
                    "Place tes pieds légèrement plus larges que les épaules, orteils pointés de 15° vers l'extérieur.",
                    "Tiens l'haltère verticalement contre ta poitrine (ou bras devant toi), coudes pointés vers le bas et poitrine fière.",
                    "Pousse les hanches vers l'arrière et descends en contrôle sur 2–3 secondes jusqu'à ce que tes cuisses soient parallèles (ou touche doucement le banc).",
                    "Pousse fermement par tout le pied pour remonter en contractant les fessiers en haut.",
                ),
                commonMistake = "Laisser les genoux rentrer vers l'intérieur ou décoller les talons : garde le poids bien centré sur tout le pied.",
                breathingTip = "Inspire avant de descendre, gaine le ventre, puis expire en poussant pour remonter.",
            )
            "chaise" in lowerText -> GuideFallback(
                steps = listOf(
                    "Tiens-toi debout devant une chaise solide, pieds largeur des épaules.",
                    "Envoie les hanches vers l'arrière et descends lentement (3 secondes) jusqu'à effleurer le siège.",
                    "Sans t'écraser sur la chaise, pousse dans tes talons pour te relever complètement.",
                    "Contracte les fessiers en haut et garde le regard devant toi.",
                ),
                commonMistake = "Se laisser tomber sur la chaise ou arrondir le dos en remontant.",
                breathingTip = "Inspire à la descente, expire en te relevant.",
            )
            "leg press" in lowerText || "presse à cuisses" in lowerText -> GuideFallback(
                steps = listOf(
                    "Installe ton bas du dos et tes fessiers bien plaqués contre le dossier du siège.",
                    "Place tes pieds à largeur d'épaules au milieu de la plateforme, pointes légèrement ouvertes.",
                    "Déverrouille les sécurités et descends lentement jusqu'à un angle de ~90° aux genoux sans décoller le bassin.",
                    "Pousse par tout le pied jusqu'à presque tendre les jambes (garde une micro-flexion aux genoux).",
                ),
                commonMistake = "Verrouiller complètement les genoux en haut ou laisser le bas du dos se décoller du siège en bas.",
                breathingTip = "Inspire en descendant le plateau, expire durant la poussée.",
            )
            "leg curl" in lowerText -> GuideFallback(
                steps = listOf(
                    "Ajuste le coussin au-dessus des chevilles et cale bien tes genoux dans l'axe de la machine.",
                    "Garde les hanches plaquées sur le siège et tire les talons vers l'arrière en contrôlant.",
                    "Marque une pause d'1 seconde en contraction complète des ischio-jambiers.",
                    "Reviens lentement sur 2–3 secondes sans laisser les plaques claquer.",
                ),
                commonMistake = "Utiliser l'élan du dos ou remonter trop vite la charge.",
                breathingTip = "Expire en fléchissant les jambes, inspire au retour contrôlé.",
            )
            "chest press" in lowerText || "développé poitrine" in lowerText -> GuideFallback(
                steps = listOf(
                    "Règle le siège pour que les poignées soient alignées avec le milieu de ta poitrine.",
                    "Serre les omoplates contre le dossier et garde les pieds bien ancrés au sol.",
                    "Pousse les poignées vers l'avant jusqu'à l'extension presque complète sans décoller les épaules.",
                    "Reviens lentement sur 2 secondes en gardant les coudes légèrement sous la ligne des épaules (~45°).",
                ),
                commonMistake = "Hausser les épaules vers les oreilles ou ouvrir les coudes à 90°.",
                breathingTip = "Expire pendant la poussée, inspire lors du retour contrôlé.",
            )
            "pompe" in lowerText -> GuideFallback(
                steps = listOf(
                    "Place tes mains sur un comptoir, un banc ou une table stable, légèrement plus larges que les épaules.",
                    "Recule les pieds pour former une ligne droite de la tête aux talons, abdos et fessiers serrés.",
                    "Descends la poitrine vers le support avec les coudes à ~45° du tronc.",
                    "Repousse fermement le support jusqu'à tendre les bras sans cambrer le bas du dos.",
                ),
                commonMistake = "Laisser le bassin s'affaisser vers le bas ou écarter les coudes trop haut.",
                breathingTip = "Inspire en descendant la poitrine, expire en repoussant.",
            )
            "épaules" in lowerText || "shoulder" in lowerText -> GuideFallback(
                steps = listOf(
                    "Assieds-toi dos droit contre un dossier, pieds bien à plat au sol.",
                    "Place les haltères à hauteur des oreilles, coudes légèrement en avant du corps (plan scapulaire).",
                    "Pousse les haltères au-dessus de la tête sans cogner les poids ensemble.",
                    "Redescends lentement sur 2–3 secondes jusqu'au niveau des oreilles.",
                ),
                commonMistake = "Cambrer fortement le bas du dos pour pousser plus lourd : gaine les abdos.",
                breathingTip = "Expire en poussant vers le haut, inspire en redescendant.",
            )
            "pulldown" in lowerText || "vertical" in lowerText -> GuideFallback(
                steps = listOf(
                    "Saisis la barre légèrement plus large que les épaules et cale tes cuisses sous les coussins.",
                    "Abaisse d'abord les épaules (loin des oreilles) et bombe légèrement la poitrine.",
                    "Tire la barre vers le haut de la poitrine en amenant les coudes vers le bas et l'arrière.",
                    "Remonte la barre en contrôle complet jusqu'à l'étirement du dos.",
                ),
                commonMistake = "Se pencher excessivement en arrière ou tirer uniquement avec les biceps.",
                breathingTip = "Expire en tirant la barre vers la poitrine, inspire en remontant.",
            )
            "row" in lowerText || "tirage" in lowerText -> GuideFallback(
                steps = listOf(
                    "Place le dos bien neutre et plat (assis à la poulie ou en appui main/genou sur un banc).",
                    "Garde les épaules basses et amorce le mouvement en resserrant l'omoplate.",
                    "Tire le coude vers ta hanche (pas vers l'épaule) et marque 1 seconde de contraction.",
                    "Relâche en contrôle complet sur 2 secondes sans tourner le buste.",
                ),
                commonMistake = "Arrondir le dos ou donner un coup de rein pour lancer la charge.",
                breathingTip = "Expire pendant le tirage, inspire en revenant.",
            )
            "pallof" in lowerText -> GuideFallback(
                steps = listOf(
                    "Place-toi de profil par rapport à la poulie réglée à hauteur de poitrine, genoux légèrement fléchis.",
                    "Tiens la poignée à deux mains contre le sternum et fais un pas de côté pour créer une tension.",
                    "Tends lentement les bras droit devant toi en empêchant la poulie de faire tourner ton buste.",
                    "Maintiens 2 secondes bras tendus puis ramène la poignée à la poitrine.",
                ),
                commonMistake = "Laisser les épaules ou les hanches pivoter vers la poulie.",
                breathingTip = "Expire longuement en tendant les bras devant toi, inspire en revenant.",
            )
            "pont fessier" in lowerText || "glute bridge" in lowerText -> GuideFallback(
                steps = listOf(
                    "Allonge-toi sur le dos, genoux pliés, pieds à plat largeur des hanches près des fessiers.",
                    "Engage les abdos et pousse dans tes talons pour soulever le bassin jusqu'à aligner épaules-hanches-genoux.",
                    "Serre fort les fessiers pendant 2 secondes en haut sans cambrer le bas du dos.",
                    "Redescends lentement vertèbre par vertèbre.",
                ),
                commonMistake = "Pousser trop haut en cambrant les lombaires au lieu de contracter les fessiers.",
                breathingTip = "Expire en montant le bassin, inspire en redescendant.",
            )
            "bird-dog" in lowerText -> GuideFallback(
                steps = listOf(
                    "Positionne-toi à quatre pattes : mains sous les épaules, genoux sous les hanches, dos plat.",
                    "Engage doucement le nombril vers la colonne pour stabiliser le bassin.",
                    "Allonge simultanément le bras droit devant et la jambe gauche derrière sans lever la hanche.",
                    "Maintiens 2 secondes, reviens au centre avec contrôle, puis alterne de côté.",
                ),
                commonMistake = "Creuser le bas du dos ou lever la jambe trop haut en tournant le bassin.",
                breathingTip = "Expire en allongeant bras et jambe, inspire en revenant.",
            )
            pattern == MovementPattern.CORE -> GuideFallback(
                steps = listOf(
                    "Installe-toi avec la colonne neutre (planche inclinée sur banc ou Dead Bug sur le dos).",
                    "Rentre légèrement les côtes basses et contracte les abdos comme si tu préparais un petit impact.",
                    "Maintiens la position ou exécute le mouvement lentement sans jamais cambrer le bas du dos.",
                    "Stoppe la série dès que la posture se dégrade pour garder une qualité parfaite.",
                ),
                commonMistake = "Bloquer sa respiration ou laisser les hanches s'affaisser.",
                breathingTip = "Respire calmement et régulièrement par le nez/bouche tout au long de l'effort.",
            )
            pattern == MovementPattern.CARDIO -> GuideFallback(
                steps = listOf(
                    "Démarre par 3 minutes à allure douce pour laisser la fréquence cardiaque monter graduellement.",
                    "Ajuste la vitesse, la résistance ou l'inclinaison pour rester en Zone 2 (tu peux parler en phrases courtes).",
                    "Garde une posture haute, épaules relâchées (évite de t'agripper aux poignées du tapis roulant).",
                    "Termine par 2–3 minutes de récupération lente pour faire redescendre le rythme cardiaque.",
                ),
                commonMistake = "Partir trop vite dès le début ou s'appuyer sur les poignées (ce qui réduit l'effort et fatigue le dos).",
                breathingTip = "Respiration rythmée et profonde ; si tu ne peux plus prononcer 3–4 mots, baisse légèrement l'allure.",
            )
            else -> GuideFallback(
                steps = listOf(
                    "Adopte une posture stable, pieds bien ancrés et tronc gainé avant chaque répétition.",
                    "Exécute la phase d'effort avec contrôle sur 1 à 2 secondes.",
                    "Freine toujours la descente ou le retour sur 2 à 3 secondes sans à-coups.",
                    "Respecte le temps de repos indiqué pour garder une technique propre jusqu'à la dernière série.",
                ),
                commonMistake = "Sacrifier l'amplitude ou la posture pour aller plus vite ou plus lourd.",
                breathingTip = "Expire pendant l'effort principal et inspire pendant la phase de retour.",
            )
        }
    }

    private fun anyIn(text: String, vararg keywords: String): Boolean =
        keywords.any { it in text }
}
