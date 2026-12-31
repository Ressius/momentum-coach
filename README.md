<p align="center">
  <img src="docs/assets/momentum-icon.png" alt="Momentum App Icon" width="128" />
</p>

# Momentum — Coach Fitness Adaptatif (Pixel 10 + Health Connect + Gemini)

**Momentum** (`com.momentum.coach`) est une application Android native (Kotlin + Jetpack Compose + Material 3) conçue pour accompagner une perte de poids durable et progressive vers 2027, connectée à **Google Health Connect** (Pixel Watch / Fitbit + balance connectée), **Cloud Firestore** (hors-ligne) et **Gemini** via **Firebase AI Logic**.

## Feuille de route

- [x] **Phase 1 — Fondations Android, Firebase & Paramétrage**
  - Projet Android natif ciblant Android 16 (Pixel 10), icône adaptative Material You
  - Moteur de paliers réalistes 2027 adapté à la taille (6'0" / 183 cm, départ 290 lb) avec garde-fous sécurité
  - Onboarding en 3 étapes + Tableau de bord + Écran Paramètres complet
  - Stockage *offline-first* (DataStore + Cloud Firestore) & workflow CI GitHub Actions pour générer l'APK
- [x] **Phase 2 — Intégration Google Health Connect**
  - Permissions granulaires Android 16 (lecture/écriture poids et séances, pas, FC, FC repos, calories actives/totales, sommeil, lecture en arrière-plan)
  - Moteur analytique (`ComputeHealthSummaryUseCase`) : moyenne mobile de poids sur 7 jours, pente hebdomadaire, TDEE observé, score de récupération (0–100) et déduplication automatique Momentum / Pixel Watch (Fitbit)
  - Synchronisation *offline-first* (DataStore + miroir Cloud Firestore) et tâche périodique `WorkManager` toutes les 6 heures
  - Tableau de bord biométrique en direct et gestion des permissions dans les réglages
- [x] **Phase 3 — Moteur IA Gemini (Firebase AI Logic)**
  - Génération de plans hebdomadaires JSON structurés (`gemini-helium`) nourris par tes données Health Connect (poids lissé 7j, sommeil, FC repos, score de récupération)
  - Garde-fous de sécurité déterministes (`SafetyGuardrailsUseCase`) : plafond RPE selon la fatigue, plancher calorique sécuritaire, remplacement automatique des exercices à fort impact articulaire
  - Adaptation 1-clic de la séance du jour (Maison / Gym / Extérieur, durée express, fatigue) et secours adaptatif complet hors-ligne (`LocalAdaptivePlanGenerator`)
  - Chat Coach Gemini en streaming avec suggestions rapides contextuelles et historique persistant
- [x] **Phase 4 — Mode Séance Guidée, Alimentation 2 Personnes & Épicerie Maxi**
  - Séance guidée en direct (`ActiveWorkoutScreen`) : chronomètre global, validation série par série, minuteur de repos automatique avec haptique, écran maintenu actif et export Health Connect avec protection anti-doublon Pixel Watch
  - Budget calorique & protéique dynamique (`CalorieBudgetUseCase`) relié aux calories brûlées de la montre + journal repas rapide
  - Plan de repas hebdomadaire pour **2 personnes (Toi + Conjointe)** généré par Gemini (`gemini-helium`) ou hors-ligne avec portions distinctes pour un seul plat cuisiné
  - Liste d'épicerie consolidée par rayon avec **Assistant Maxi / PC Express** (recherche 1-clic `maxi.ca`, ouverture directe PC Express et partage à ta conjointe)
- [x] **Phase 5 — Graphiques & Tableau de bord complet 2027 (Design OLED Bento)**
  - Refonte visuelle *Executive Dark Performance* pour Pixel 10 : cartes obsidienne/ardoise (`#131B30`) avec bordure fine `1 dp` (`#283558`), boutons pilules **Turquoise (`#00D4E6`) & Mauve (`#A855F7`)** et grille Bento asymétrique
  - Courbe de poids OLED (`WeightTrendChart`) avec moyenne mobile 7 jours, dégradé turquoise→mauve, sélecteur `7j / 14j / 30j / 90j` et ligne pointillée du prochain palier 2027
  - Anneau circulaire de récupération (`RecoveryScoreRing`), histogrammes interactifs **Pas / Calories / Sommeil** (`DailyMetricBarChart`) et suivi de constance bienveillante (jours actifs / 14j, série active et estimation en semaines vers le prochain palier)
- [x] **Phase 6 — Finitions Pixel 10, Rappels intelligents & Release `v1.0.0`**
  - Nouveau logo adaptatif **Turquoise & Mauve** + *Splash Screen* natif Android 16 (`themes.xml`)
  - Vague 2 du design system : unification `MomentumCard` + boutons pilules sur **tous les écrans** (Plan, Alimentation, Coach, Onboarding, Réglages), barre de navigation OLED dédiée et transitions fluides `Crossfade`
  - Rappels locaux intelligents via `WorkManager` (`CoachingReminderWorker` + `ReminderDecisionUseCase`) : bilan hebdomadaire du dimanche soir et rappel doux de séance (avec permission `POST_NOTIFICATIONS` gérée dans les réglages)

## Compiler l'APK localement

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

L'APK est généré dans `app/build/outputs/apk/debug/app-debug.apk`.

## Configuration Firebase & Installation Pixel 10

Voir le guide complet dans [`docs/SETUP_FIREBASE_AND_PIXEL10.md`](docs/SETUP_FIREBASE_AND_PIXEL10.md).
