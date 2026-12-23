# Carte - Couch Games
Mise à jour : 2026-12-22

## En une phrase
Petit bac sur télé (Fire Stick), téléphones comme manettes, tout en Wi-Fi local.
## Stack
Kotlin 2.0.21, Ktor 2.3.13 (CIO, WebSocket), Gradle 8.14.3, web en JS/CSS sans build, Android minSdk 26.
## Commandes
- tests : `./gradlew test`
- lancer sur PC : `./gradlew :server:run` (télé : http://localhost:8765/tv)
- APK : `./gradlew :app:assembleDebug` (demande un SDK Android)
## Arborescence utile
- `engine/` - règles pures, sans réseau ni horloge
- `server/` - serveur embarqué, pages web dans `src/main/resources/web`
- `app/` - appli Android : WebView + serveur ; chargée seulement si un SDK existe
- `dist/petit-bac.apk` - APK publié pour Downloader : à recopier après chaque nouvelle version
## Points d'entrée
- `server/.../Main.kt` (PC), `app/.../MainActivity.kt` (Fire Stick)
- `web/tv.html` + `tv.js` (télé), `web/play.html` + `play.js` (téléphone)
## Modules clés
- `engine/.../Game.kt` - phases, votes, points, `tick(now)` pour les chronos
- `engine/.../Words.kt` - comparaison des réponses (accents, articles, pluriels)
- `engine/.../Settings.kt` - réglages, catégories, lettres
- `engine/.../Leaderboard.kt` - classement général ; `server/.../LeaderboardFile.kt` le garde en JSON (sur PC : `~/.petit-bac/`, ou `PETITBAC_SCORES`)
- `server/.../Room.kt` - messages reçus et vue filtrée par écran (anti-triche dans `view`)
- `server/.../PetitBacServer.kt` - routes, WebSocket, adresse locale, QR code
- `web/common.js` - avatars, `morph` (mise à jour du DOM), reconnexion
## Conventions
- Le serveur envoie toujours l'état complet ; les écrans en déduisent les animations.
- Textes en français standard. Tailles télé en rem (96rem = largeur).
- Tout texte de joueur passe par `esc()`.
## Pièges connus
- Changer de clé de signature oblige à désinstaller, donc efface le classement du Fire Stick.
- Pages servies en http : pas de wake lock ni d'API « contexte sécurisé ».
- `startsWith` existe en Kotlin (fait foi) et en JS (aide à la saisie) : garder les deux d'accord.
- `gradle.properties` et le wrapper : ne pas ajouter `google()` sans filtre, dl.google.com peut être bloqué.
