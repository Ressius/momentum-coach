# Guide d'installation — Firebase & Pixel 10

## 1. Installer l'APK sur ton Pixel 10

1. Télécharge `Momentum-debug.apk` (depuis les artefacts GitHub Actions ou le fichier généré localement).
2. Ouvre le fichier sur ton Pixel 10 et autorise l'installation depuis cette source (usage personnel).
3. **Mode local immédiat** : dès l'installation, l'application fonctionne hors-ligne avec DataStore sans aucune configuration préalable.

---

## 2. Connecter ton projet Firebase (Firestore + Gemini AI Logic)

> **Sécurité** : Le dépôt GitHub est **public**. Ne commite jamais ton vrai `app/google-services.json` (il est déjà exclu dans `.gitignore`).

1. Va sur [Firebase Console](https://console.firebase.google.com/) et crée un projet gratuit (plan **Spark**).
2. Clique sur **Ajouter une application → Android** :
   - Package Android : `com.momentum.coach`
   - Télécharge `google-services.json`.
3. Active les services suivants dans la console Firebase :
   - **Authentication → Sign-in method** : active **Anonymous** (et Google Sign-In si souhaité plus tard).
   - **Firestore Database** : crée la base en mode production avec ces règles strictes :
     ```js
     rules_version = '2';
     service cloud.firestore {
       match /databases/{database}/documents {
         match /users/{userId}/{document=**} {
           allow read, write: if request.auth != null && request.auth.uid == userId;
         }
       }
     }
     ```
   - **AI Services → AI Logic** : lance l'assistant et choisis **Gemini Developer API** (gratuit pour démarrer) + note le jeton de débogage **App Check** lors du premier lancement en debug.
4. **Pour compiler automatiquement ton APK connecté à Firebase via GitHub Actions (100 % mobile, sans Base64 requis)** :
   - Ouvre `google-services.json` sur ton Pixel 10 (avec Chrome, Files ou un éditeur de texte), puis fais **Tout sélectionner → Copier**.
   - Dans ton dépôt GitHub → **Settings → Secrets and variables → Actions → New repository secret** :
     - Nom : `GOOGLE_SERVICES_JSON` (ou `GOOGLE_SERVICES_JSON_BASE64` — les deux acceptent le JSON brut ou le Base64)
     - Valeur : colle directement le contenu du fichier `google-services.json`.
   - Va dans **Actions → Build Momentum APK → Run workflow** et télécharge ton APK connecté à Firebase !
